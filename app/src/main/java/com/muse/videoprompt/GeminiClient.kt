package com.muse.videoprompt

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * GeminiClient — panggilan HTTP langsung ke Gemini API, tanpa SDK tambahan.
 *
 * Endpoint yang dipakai (docs resmi ai.google.dev, diverifikasi 2026-12-09):
 * - POST /v1beta/models/{model}:generateContent  (teks + fileData / inlineData)
 * - POST /upload/v1beta/files                    (Files API, upload video)
 * - GET  /v1beta/files/{name}                    (cek state PROCESSING -> ACTIVE)
 * - DELETE /v1beta/files/{name}                  (hapus file setelah dipakai)
 *
 * Model default: gemini-3.8-flash (badge "Stable" di ai.google.dev/gemini-api/
 * docs/models, dicek 2026-12-09). Nama model BISA diubah user di Settings.
 * Model preview Veo 3.1 (veo-*-generate-preview) SUDAH TUTUP 22 Okt 2026 dan
 * TIDAK dipakai di sini. App ini TIDAK generate video — semua generate video
 * dilakukan di luar app (Flow/Veo), app ini hanya ANALISIS + PROMPT + FRAME.
 *
 * Semua method di sini BLOCKING (panggil dari thread latar, bukan UI thread).
 * API key TIDAK PERNAH ditulis di kode/repo/log — key hanya dibaca dari
 * SharedPreferences yang diisi user di Settings.
 */
object GeminiClient {

    private const val BASE = "https://generativelanguage.googleapis.com"
    const val DEFAULT_MODEL = "gemini-3.8-flash"

    // v2.3 — batas tunggu pemrosesan video Gemini (Files API).
    // Alasan angka: video referensi maks 30 detik (workflow Salman,
    // 15fps) — pemrosesan di server Gemini untuk klip sepanjang itu
    // umumnya 1-2 menit, tapi file besar / koneksi lambat bisa lebih.
    // 36 polling x 5 detik = 3 menit per percobaan, 2 percobaan = ~6 menit.
    private const val POLL_INTERVAL_SEC = 5
    private const val POLL_INTERVAL_MS = 5000L
    private const val MAX_POLLS_PER_ATTEMPT = 36
    private const val MAX_WAIT_ATTEMPTS = 2
    private const val MAX_CONSECUTIVE_NET_ERRORS = 3

    sealed class Result {
        data class Ok(val text: String) : Result()
        data class Err(val message: String) : Result()
    }

    // ---------- util ----------

    private fun readBody(conn: HttpURLConnection): String {
        val stream: InputStream? = try {
            if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        } catch (e: Exception) {
            null
        }
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }

    private fun errFrom(body: String, code: Int): String {
        return try {
            val msg = JSONObject(body).optJSONObject("error")?.optString("message")
            if (!msg.isNullOrEmpty()) "HTTP $code: $msg" else "HTTP $code: $body"
        } catch (e: Exception) {
            "HTTP $code: $body"
        }
    }

    /** Ambil semua teks jawaban dari JSON generateContent. */
    fun extractText(body: String): String {
        return try {
            val sb = StringBuilder()
            val candidates = JSONObject(body).optJSONArray("candidates") ?: return ""
            for (i in 0 until candidates.length()) {
                val parts = candidates.optJSONObject(i)
                    ?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                for (j in 0 until parts.length()) {
                    sb.append(parts.optJSONObject(j)?.optString("text") ?: "")
                }
            }
            sb.toString().trim()
        } catch (e: Exception) {
            ""
        }
    }

    private fun postJson(urlStr: String, jsonBody: String, readTimeoutMs: Int): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            connectTimeout = 30000
            readTimeout = readTimeoutMs
            doOutput = true
        }
        conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val body = readBody(conn)
        conn.disconnect()
        return code to body
    }

    private fun generateContent(
        model: String,
        apiKey: String,
        parts: JSONArray
    ): Result {
        return try {
            val url = "$BASE/v1beta/models/$model:generateContent" +
                "?key=${URLEncoder.encode(apiKey, "UTF-8")}"
            val body = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            }.toString()
            val (code, resp) = postJson(url, body, 300000)
            if (code in 200..299) {
                val text = extractText(resp)
                if (text.isEmpty()) Result.Err("Gemini mengembalikan jawaban kosong.")
                else Result.Ok(text)
            } else {
                Result.Err(errFrom(resp, code))
            }
        } catch (e: Exception) {
            Result.Err("Koneksi gagal: ${e.message}")
        }
    }

    // ---------- panggilan sederhana (teks saja) ----------

    fun generateText(model: String, apiKey: String, prompt: String): Result {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        return generateContent(model, apiKey, parts)
    }

    // ---------- Files API: upload video ----------

    /** Upload video ke Files API. Sukses -> Ok("files/xxx"). */
    fun uploadVideo(ctx: Context, apiKey: String, uri: Uri, displayName: String): Result {
        return try {
            val mime = ctx.contentResolver.getType(uri) ?: "video/mp4"
            val input = ctx.contentResolver.openInputStream(uri)
                ?: return Result.Err("Tidak bisa membaca video.")
            val boundary = "----vpm" + UUID.randomUUID().toString().replace("-", "")
            val url = "$BASE/upload/v1beta/files?key=${URLEncoder.encode(apiKey, "UTF-8")}"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
                connectTimeout = 30000
                readTimeout = 300000
                doOutput = true
                setChunkedStreamingMode(0)
            }
            conn.outputStream.buffered().use { out ->
                val meta = "{\"file\":{\"displayName\":" +
                    JSONObject.quote(displayName) + "}}"
                out.write(("--$boundary\r\n").toByteArray(Charsets.UTF_8))
                out.write("Content-Disposition: form-data; name=\"metadata\"\r\n".toByteArray(Charsets.UTF_8))
                out.write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
                out.write(meta.toByteArray(Charsets.UTF_8))
                out.write("\r\n".toByteArray(Charsets.UTF_8))
                out.write(("--$boundary\r\n").toByteArray(Charsets.UTF_8))
                out.write("Content-Disposition: form-data; name=\"file\"; filename=\"video.mp4\"\r\n".toByteArray(Charsets.UTF_8))
                out.write("Content-Type: $mime\r\n\r\n".toByteArray(Charsets.UTF_8))
                val buf = ByteArray(65536)
                var n: Int
                while (input.read(buf).also { n = it } != -1) {
                    out.write(buf, 0, n)
                }
                input.close()
                out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            val resp = readBody(conn)
            conn.disconnect()
            if (code !in 200..299) return Result.Err(errFrom(resp, code))
            val name = JSONObject(resp).optJSONObject("file")?.optString("name") ?: ""
            if (name.isEmpty()) Result.Err("Upload berhasil tapi nama file tidak ditemukan.")
            else Result.Ok(name)
        } catch (e: Exception) {
            Result.Err("Upload gagal: ${e.message}")
        }
    }

    /**
     * Tunggu sampai file state ACTIVE.
     *
     * v2.3 — perbaikan penyebab ASLI gagal node 1 (laporan HP 2026-12-10:
     * video referensi HANYA 4 DETIK tetap gagal "timeout" meski dicoba
     * ulang — jadi durasi BUKAN penyebabnya).
     *
     * BUG yang ditemukan: respons GET files/{name} mengembalikan objek
     * File LANGSUNG (state di level atas: {"name": "files/xxx", ...,
     * "state": "PROCESSING", "uri": "..."}), BUKAN dibungkus
     * {"file": {...}} seperti respons upload. Kode lama membaca
     * optJSONObject("file")?.optString("state") -> selalu "" -> tidak
     * pernah melihat ACTIVE -> selalu timeout, di video berapa pun
     * panjangnya. (Sumber: ai.google.dev/api/files — Resource: File,
     * Method files.get: "Response body: File".)
     *
     * Perbaikan: baca state dari level atas dulu, fallback ke
     * {"file": {...}} bila ada. Kembalikan URI LENGKAP file (bukan
     * "files/xxx") karena generateContent fileData.fileUri wajib URI
     * lengkap menurut dokumentasi. Pesan gagal kini menampilkan status
     * terakhir dari Gemini (bukan "timeout" generik).
     *
     * Timeout tetap diperpanjang: polling tiap 5 detik, maks 36x
     * (3 menit) per percobaan, maks 2 percobaan terhadap file YANG
     * SAMA (tanpa upload ulang) = total ~6 menit. Error jaringan
     * sesaat ditoleransi (maks 3x berturut-turut); error auth
     * (400/401/403) langsung gagal.
     */
    fun waitForActive(
        apiKey: String,
        fileName: String,
        onProgress: ((elapsedSec: Int) -> Unit)? = null
    ): Result {
        var consecutiveNetErrors = 0
        var lastState = "(tidak ada status)"
        var lastCode = 0
        for (attempt in 1..MAX_WAIT_ATTEMPTS) {
            for (poll in 1..MAX_POLLS_PER_ATTEMPT) {
                val elapsedSec = (attempt - 1) * (MAX_POLLS_PER_ATTEMPT * POLL_INTERVAL_SEC) +
                    poll * POLL_INTERVAL_SEC
                try {
                    onProgress?.invoke(elapsedSec)
                    val url = "$BASE/v1beta/$fileName?key=${URLEncoder.encode(apiKey, "UTF-8")}"
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 30000
                        readTimeout = 60000
                    }
                    val code = conn.responseCode
                    val resp = readBody(conn)
                    conn.disconnect()
                    lastCode = code
                    if (code == 400 || code == 401 || code == 403) {
                        return Result.Err(errFrom(resp, code))
                    }
                    if (code !in 200..299) {
                        // Error server sesaat (500/503/429): toleransi, polling lanjut.
                        consecutiveNetErrors++
                        if (consecutiveNetErrors > MAX_CONSECUTIVE_NET_ERRORS) {
                            return Result.Err(errFrom(resp, code))
                        }
                        Thread.sleep(POLL_INTERVAL_MS)
                        continue
                    }
                    consecutiveNetErrors = 0
                    val obj = JSONObject(resp)
                    // state ada di level atas (files.get); fallback ke {"file": {...}}.
                    val state = obj.optString("state").ifEmpty {
                        obj.optJSONObject("file")?.optString("state") ?: ""
                    }
                    lastState = state.ifEmpty { "(tidak ada status di respons)" }
                    if (state == "ACTIVE") {
                        // fileData.fileUri wajib URI lengkap (bukan "files/xxx").
                        val uri = obj.optString("uri").ifEmpty {
                            obj.optJSONObject("file")?.optString("uri") ?: ""
                        }
                        return Result.Ok(uri.ifEmpty { fileName })
                    }
                    if (state == "FAILED") {
                        val errMsg = obj.optJSONObject("error")?.optString("message")
                            ?: obj.optJSONObject("file")
                                ?.optJSONObject("error")?.optString("message")
                            ?: ""
                        return Result.Err(
                            "Gemini gagal memproses video." +
                                if (errMsg.isNotEmpty()) " ($errMsg)" else ""
                        )
                    }
                    Thread.sleep(POLL_INTERVAL_MS)
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    // Gagal jaringan sesaat saat cek status: jangan langsung
                    // gagal — toleransi beberapa kali, lalu baru menyerah.
                    consecutiveNetErrors++
                    if (consecutiveNetErrors > MAX_CONSECUTIVE_NET_ERRORS) {
                        return Result.Err("Cek status file gagal: ${e.message}")
                    }
                    Thread.sleep(POLL_INTERVAL_MS)
                }
            }
            // Satu percobaan habis (3 menit) tapi file masih PROCESSING:
            // jeda sebentar lalu polling lagi file yang sama (tanpa upload ulang).
            if (attempt < MAX_WAIT_ATTEMPTS) Thread.sleep(5000)
        }
        return Result.Err(
            "Video belum selesai diproses Gemini setelah ~6 menit. " +
                "Status terakhir dari Gemini: $lastState (HTTP $lastCode). " +
                "Coba tekan GENERATE lagi, atau potong video ke ≤30 detik."
        )
    }

    fun deleteFile(apiKey: String, fileName: String) {
        try {
            val url = "$BASE/v1beta/$fileName?key=${URLEncoder.encode(apiKey, "UTF-8")}"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 15000
                readTimeout = 30000
            }
            conn.responseCode
            conn.disconnect()
        } catch (e: Exception) {
            // Hapus file hanya bersih-bersih; gagal hapus bukan error fatal.
        }
    }

    // ---------- analisis video (Files API) ----------

    /**
     * Analisis 1 video: upload -> tunggu ACTIVE -> generateContent -> hapus file.
     * uploaded berisi (mimeType, nama "files/xxx" untuk hapus, URI lengkap
     * untuk fileData). URI lengkap dipakai karena generateContent
     * fileData.fileUri wajib URI lengkap (v2.3 — sebelumnya memakai nama
     * "files/xxx", belum tentu diterima API).
     * onWaitProgress (v2.3): dipanggil tiap polling saat menunggu Gemini
     * memproses video, dengan detik yang sudah berlalu — dipakai UI untuk
     * menampilkan "Gemini masih memproses video…" (bukan gagal).
     */
    fun analyzeVideos(
        ctx: Context,
        model: String,
        apiKey: String,
        videos: List<Uri>,
        prompt: String,
        onWaitProgress: ((elapsedSec: Int) -> Unit)? = null
    ): Result {
        val uploaded = mutableListOf<Triple<String, String, String>>()
        try {
            for ((i, uri) in videos.withIndex()) {
                val up = uploadVideo(ctx, apiKey, uri, "video-${i + 1}")
                if (up is Result.Err) return up
                val name = (up as Result.Ok).text
                val mime = ctx.contentResolver.getType(uri) ?: "video/mp4"
                val active = waitForActive(apiKey, name, onWaitProgress)
                if (active is Result.Err) {
                    deleteFile(apiKey, name)
                    return active
                }
                val fileUri = (active as Result.Ok).text
                uploaded.add(Triple(mime, name, fileUri))
            }
            val parts = JSONArray()
            parts.put(JSONObject().put("text", prompt))
            for ((mime, _, fileUri) in uploaded) {
                parts.put(
                    JSONObject().put(
                        "fileData",
                        JSONObject().put("mimeType", mime).put("fileUri", fileUri)
                    )
                )
            }
            return generateContent(model, apiKey, parts)
        } finally {
            for ((_, name, _) in uploaded) deleteFile(apiKey, name)
        }
    }

    // ---------- analisis gambar (inline base64, untuk foto/frame) ----------

    /**
     * Analisis gambar-gambar (JPEG/PNG bytes) + teks. Gambar dikirim inline
     * base64 — cocok untuk foto karakter & frame video yang sudah dikecilkan.
     */
    fun analyzeImages(
        model: String,
        apiKey: String,
        images: List<Pair<String, ByteArray>>,
        prompt: String
    ): Result {
        val parts = JSONArray()
        parts.put(JSONObject().put("text", prompt))
        for ((mime, bytes) in images) {
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", mime)
                        .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
                )
            )
        }
        return generateContent(model, apiKey, parts)
    }
}
