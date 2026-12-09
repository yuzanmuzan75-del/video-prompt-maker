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

    /** Tunggu sampai file state ACTIVE (max ~60 detik). */
    fun waitForActive(apiKey: String, fileName: String): Result {
        return try {
            repeat(20) {
                val url = "$BASE/v1beta/$fileName?key=${URLEncoder.encode(apiKey, "UTF-8")}"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 30000
                    readTimeout = 60000
                }
                val code = conn.responseCode
                val resp = readBody(conn)
                conn.disconnect()
                if (code !in 200..299) return Result.Err(errFrom(resp, code))
                val state = JSONObject(resp).optJSONObject("file")?.optString("state") ?: ""
                if (state == "ACTIVE") return Result.Ok(fileName)
                if (state == "FAILED") return Result.Err("Gemini gagal memproses video.")
                Thread.sleep(3000)
            }
            Result.Err("Video belum selesai diproses Gemini (timeout). Coba lagi.")
        } catch (e: Exception) {
            Result.Err("Cek status file gagal: ${e.message}")
        }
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
     * fileUris berisi (mimeType, "files/xxx") untuk tiap video.
     */
    fun analyzeVideos(
        ctx: Context,
        model: String,
        apiKey: String,
        videos: List<Uri>,
        prompt: String
    ): Result {
        val uploaded = mutableListOf<Pair<String, String>>()
        try {
            for ((i, uri) in videos.withIndex()) {
                val up = uploadVideo(ctx, apiKey, uri, "video-${i + 1}")
                if (up is Result.Err) return up
                val name = (up as Result.Ok).text
                val mime = ctx.contentResolver.getType(uri) ?: "video/mp4"
                val active = waitForActive(apiKey, name)
                if (active is Result.Err) {
                    deleteFile(apiKey, name)
                    return active
                }
                uploaded.add(mime to name)
            }
            val parts = JSONArray()
            parts.put(JSONObject().put("text", prompt))
            for ((mime, name) in uploaded) {
                parts.put(
                    JSONObject().put(
                        "fileData",
                        JSONObject().put("mimeType", mime).put("fileUri", name)
                    )
                )
            }
            return generateContent(model, apiKey, parts)
        } finally {
            for ((_, name) in uploaded) deleteFile(apiKey, name)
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
