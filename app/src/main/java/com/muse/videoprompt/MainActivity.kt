package com.muse.videoprompt

import android.accounts.AccountManager
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Video Prompt Maker v2 — prompt maker + toolkit motion control resep Genjutsu,
 * mesin analisis Gemini API.
 *
 * JUJUR — baca sebelum memakai:
 * 1. App ini TIDAK menghasilkan video dan TIDAK melakukan lip-sync sendiri.
 *    Prompt dibuat di sini, disalin, lalu ditempel ke Kling / Veo / Flow /
 *    Wan / Runway / Seedance di luar app. Generate video di app TIDAK ADA.
 * 2. "Login Google" di sini = PEMILIH AKUN Google yang sudah ada di HP
 *    (AccountManager). Ini BUKAN SSO OAuth penuh: true Google Sign-In butuh
 *    OAuth client di Google Cloud Console yang harus user buat sendiri, dan
 *    app ini TIDAK meminta token/password Google apa pun.
 * 3. Analisis video (Cek Referensi / Enhance / Cek Miss) memakai Gemini API
 *    dengan API key GRATIS dari Google AI Studio yang user buat dan masukkan
 *    sendiri di Settings. Key hanya tersimpan di HP ini, tidak dikirim ke
 *    mana pun kecuali ke Gemini API saat tombol analisis ditekan.
 * 4. Model default gemini-3.8-flash (badge "Stable" di ai.google.dev,
 *    diverifikasi 2026-12-09). Nama model bisa diubah di Settings. Model
 *    preview Veo 3.1 (veo-*-generate-preview) SUDAH TUTUP 22 Okt 2026 dan
 *    TIDAK dipakai.
 * 5. Resep Genjutsu yang dipakai toolkit: video referensi bersih (1 subjek,
 *    badan penuh terlihat, kamera stabil, tanpa cut), foto karakter yang
 *    framing-nya sama dengan frame pertama video, dan prompt yang di-enhance
 *    dari klip + foto. Mesin motion transfer-nya (Wan 2.2 Animate / Kling
 *    Motion Control) tetap di platform video di luar app.
 *
 * Tanpa iklan, tanpa root. Butuh internet HANYA untuk panggilan Gemini API.
 */
class MainActivity : Activity() {

    // --- form v1 ---
    private lateinit var spPeople: Spinner
    private lateinit var spSinger: Spinner
    private lateinit var spLanguage: Spinner
    private lateinit var spRatio: Spinner
    private lateinit var spModel: Spinner
    private lateinit var spCamera: Spinner
    private lateinit var spMotion: Spinner
    private lateinit var etMotion11: EditText
    private lateinit var tvRefVideo: TextView
    private lateinit var etLyrics: EditText
    private lateinit var etMovement: EditText
    private lateinit var etWardrobe: EditText
    private lateinit var etDuration: EditText
    private lateinit var tvOutput: TextView

    // --- v2: akun + settings ---
    private lateinit var tvAccount: TextView
    private lateinit var etApiKey: EditText
    private lateinit var etModel: EditText
    private lateinit var tvGeminiStatus: TextView

    // --- v2: toolkit ---
    private lateinit var tvPhoto: TextView
    private lateinit var tvResultVideo: TextView
    private lateinit var tvFrames: TextView
    private lateinit var tvResult: TextView
    private lateinit var tvStatus: TextView

    private var lastPrompt: String = ""
    private var refVideoName: String = ""
    private var refVideoDurationSec: Int = 0
    private var refVideoUri: Uri? = null
    private var photoUri: Uri? = null
    private var photoName: String = ""
    private var resultVideoUri: Uri? = null
    private var resultVideoName: String = ""
    private var busy: Boolean = false

    companion object {
        private const val REQ_VIDEO = 1001
        private const val REQ_PHOTO = 1002
        private const val REQ_RESULT_VIDEO = 1003
        private const val REQ_ACCOUNT = 1004
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(32, 32, 32, 32)
        }
        val scroll = ScrollView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(root)
        }

        fun label(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 16f
            setPadding(0, 20, 0, 6)
        }

        fun section(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 28, 0, 6)
        }

        fun note(text: String): TextView = TextView(this).apply {
            this.text = text
            textSize = 14f
            setPadding(0, 8, 0, 8)
        }

        fun spinner(items: Array<String>): Spinner {
            val adapter = ArrayAdapter(
                this, android.R.layout.simple_spinner_item, items
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            return Spinner(this).apply {
                this.adapter = adapter
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        }

        fun edit(hint: String, lines: Int): EditText = EditText(this).apply {
            this.hint = hint
            minLines = lines
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        fun button(text: String, onClick: () -> Unit): Button =
            Button(this).apply {
                this.text = text
                textSize = 16f
                setPadding(0, 16, 0, 16)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 20 }
                setOnClickListener { onClick() }
            }

        // ================= Judul =================
        root.addView(TextView(this).apply {
            text = "Video Prompt Maker v2"
            textSize = 24f
            gravity = Gravity.CENTER
        })
        root.addView(note(
            "App ini HANYA membuat teks prompt + analisis motion control. " +
                "App ini TIDAK menghasilkan video dan TIDAK melakukan lip-sync " +
                "sendiri. Salin promptnya, lalu tempel ke Kling / Veo / Flow / " +
                "Wan / Runway / Seedance. Generate video tetap di luar app."
        ))

        // ================= 1. Akun Google =================
        root.addView(section("1. Akun Google"))
        root.addView(note(
            "Pilih akun Google yang sudah ada di HP ini (pemilih akun sistem). " +
                "Ini BUKAN SSO OAuth penuh dan app TIDAK meminta password/token " +
                "Google apa pun — nama akun hanya disimpan di HP sebagai penanda."
        ))
        tvAccount = note("Belum ada akun dipilih.")
        root.addView(tvAccount)
        root.addView(button("PILIH AKUN GOOGLE") { pickGoogleAccount() })

        // ================= 2. Settings Gemini =================
        root.addView(section("2. Pengaturan Gemini"))
        root.addView(note(
            "Masukkan API key GRATIS dari Google AI Studio " +
                "(aistudio.google.com — buat sendiri, gratis). Key hanya " +
                "tersimpan di HP ini. Tanpa key, tombol analisis toolkit " +
                "tidak bisa dipakai; form prompt manual v1 tetap bisa dipakai."
        ))
        root.addView(label("Gemini API key"))
        etApiKey = edit("Tempel API key Gemini di sini...", 1).apply {
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        etApiKey.setText(Store.get(this, Store.KEY_API_KEY))
        root.addView(etApiKey)
        root.addView(label("Nama model Gemini (bisa diubah)"))
        etModel = edit("gemini-3.8-flash", 1)
        etModel.setText(
            Store.get(this, Store.KEY_MODEL, GeminiClient.DEFAULT_MODEL)
        )
        root.addView(etModel)
        root.addView(note(
            "Default: gemini-3.8-flash (Stable, ai.google.dev, 2026-12-09). " +
                "Alternatif bila model gagal: gemini-4-hydrogen, " +
                "gemini-3.6-flash. JANGAN pakai veo-*-generate-preview " +
                "(sudah tutup 22 Okt 2026)."
        ))
        tvGeminiStatus = note("Status Gemini: belum dites.")
        root.addView(tvGeminiStatus)
        root.addView(button("SIMPAN PENGATURAN") {
            Store.put(this, Store.KEY_API_KEY, etApiKey.text.toString().trim())
            Store.put(this, Store.KEY_MODEL, etModel.text.toString().trim())
            Toast.makeText(this, "Pengaturan disimpan di HP ini.", Toast.LENGTH_SHORT).show()
        })
        root.addView(button("TES KONEKSI GEMINI") {
            val key = etApiKey.text.toString().trim()
            val model = etModel.text.toString().trim()
                .ifEmpty { GeminiClient.DEFAULT_MODEL }
            if (key.isEmpty()) {
                Toast.makeText(this, "Isi API key dulu.", Toast.LENGTH_SHORT).show()
                return@button
            }
            runGemini("Tes koneksi") {
                GeminiClient.generateText(model, key, "Balas hanya dengan kata: OK")
            }
        })

        // ================= 3. Form v1 =================
        root.addView(section("3. Form prompt (v1 — manual)"))
        root.addView(label("Video referensi (motion control 1:1)"))
        root.addView(button("PILIH VIDEO REFERENSI") {
            pickMedia("video/*", REQ_VIDEO, "Pilih video referensi")
        })
        tvRefVideo = note(
            "Belum ada video referensi dipilih. v2: video ini dipakai " +
                "toolkit di bawah (Cek Referensi / Enhance / Cek Miss)."
        )
        root.addView(tvRefVideo)

        root.addView(label("Jumlah orang"))
        spPeople = spinner(arrayOf("1 orang", "2 orang"))
        root.addView(spPeople)

        root.addView(label("Siapa yang menyanyi"))
        spSinger = spinner(arrayOf("Pria", "Wanita", "Duet (pria + wanita)"))
        root.addView(spSinger)

        root.addView(label("Bahasa lagu"))
        spLanguage = spinner(arrayOf("Hindi (India)", "Indonesia", "Inggris"))
        root.addView(spLanguage)

        root.addView(label("Motion Control"))
        spMotion = spinner(
            arrayOf(
                "1:1 (salin gerakan persis) — default",
                "Bebas (gerakan baru)"
            )
        )
        root.addView(spMotion)

        root.addView(label("Gerakan yang harus disalin 1:1 (dari video referensi)"))
        etMotion11 = edit("Tulis gerakan yang kamu lihat di video itu...", 3)
        root.addView(etMotion11)

        root.addView(label("Lirik lagu (tulis persis seperti yang harus dinyanyikan)"))
        etLyrics = edit("Tulis liriknya di sini...", 4)
        root.addView(etLyrics)

        root.addView(label("Gerakan di video itu (tulis yang kamu lihat)"))
        etMovement = edit("Contoh: graceful Indian dance, expressive hand gestures, spinning slowly...", 3)
        root.addView(etMovement)

        root.addView(label("Pakaian / setting"))
        etWardrobe = edit("Contoh: colorful traditional Indian attire, festive stage, warm evening lights...", 3)
        root.addView(etWardrobe)

        root.addView(label("Durasi (detik)"))
        etDuration = edit("10", 1).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        etDuration.setText("10")
        root.addView(etDuration)

        root.addView(label("Rasio video"))
        spRatio = spinner(arrayOf("9:16 (vertikal, default)", "16:9 (horizontal)", "1:1 (persegi)"))
        root.addView(spRatio)

        root.addView(label("Model target"))
        spModel = spinner(arrayOf("Kling", "Veo 3", "Wan", "Runway", "Seedance"))
        root.addView(spModel)

        root.addView(label("Gaya kamera"))
        spCamera = spinner(
            arrayOf(
                "Static (diam)",
                "Slow push-in (mendekat perlahan)",
                "Slow orbit (mengelilingi perlahan)",
                "Handheld (goyang natural)",
                "Close-up lalu wide"
            )
        )
        root.addView(spCamera)

        root.addView(button("BUAT PROMPT") { buildPrompt() })

        root.addView(button("SALIN PROMPT") {
            if (lastPrompt.isEmpty()) {
                Toast.makeText(this, "Buat prompt dulu (manual atau Enhance).", Toast.LENGTH_SHORT).show()
            } else {
                copyText("video prompt", lastPrompt)
                Toast.makeText(this, "Prompt disalin.", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(button("Contoh: Duet India — pria menyanyi") {
            spPeople.setSelection(1)
            spSinger.setSelection(0)
            spLanguage.setSelection(0)
            spMotion.setSelection(0)
            spRatio.setSelection(0)
            spCamera.setSelection(1)
            etMotion11.setText(
                "exact dance steps, hand gestures, head turns and timing " +
                    "from the reference video, frame by frame"
            )
            etMovement.setText(
                "graceful Indian dance, expressive hand gestures, " +
                    "spinning slowly to the rhythm, smiling at the camera"
            )
            etWardrobe.setText(
                "colorful traditional Indian attire, festive stage, " +
                    "warm evening lights, cinematic Bollywood look"
            )
            etDuration.setText("10")
            Toast.makeText(
                this,
                "Template diisi. Tulis liriknya, lalu tekan BUAT PROMPT.",
                Toast.LENGTH_LONG
            ).show()
        })

        root.addView(label("Hasil prompt"))
        tvOutput = TextView(this).apply {
            text = "Belum ada prompt. Isi form di atas, lalu tekan BUAT PROMPT."
            textSize = 15f
            setTextIsSelectable(true)
            setPadding(0, 12, 0, 12)
        }
        root.addView(tvOutput)

        // ================= 4. Toolkit motion control =================
        root.addView(section("4. Toolkit motion control (resep Genjutsu, mesin Gemini)"))
        root.addView(note(
            "Resep Genjutsu: video referensi bersih (1 subjek, badan penuh, " +
                "kamera stabil, tanpa cut) + foto karakter yang framing-nya " +
                "sama dengan frame pertama + prompt yang di-enhance dari klip. " +
                "Semua hasil analisis tersimpan di HP ini."
        ))

        root.addView(label("Foto karakter (untuk Samakan Framing)"))
        root.addView(button("PILIH FOTO KARAKTER") {
            pickMedia("image/*", REQ_PHOTO, "Pilih foto karakter")
        })
        tvPhoto = note("Belum ada foto karakter dipilih.")
        root.addView(tvPhoto)

        root.addView(label("Video hasil (untuk Cek Miss)"))
        root.addView(button("PILIH VIDEO HASIL") {
            pickMedia("video/*", REQ_RESULT_VIDEO, "Pilih video hasil")
        })
        tvResultVideo = note("Belum ada video hasil dipilih.")
        root.addView(tvResultVideo)

        tvStatus = note("Status toolkit: siap.")
        root.addView(tvStatus)

        root.addView(button("A. CEK REFERENSI (Gemini)") {
            val uri = refVideoUri
            if (uri == null) {
                Toast.makeText(this, "Pilih video referensi dulu.", Toast.LENGTH_SHORT).show()
                return@button
            }
            val prompt = "Kamu adalah analis video motion control. Analisis " +
                "video referensi ini dan jawab DALAM BAHASA INDONESIA dengan " +
                "format ini:\n" +
                "1) Jumlah subjek/orang yang terlihat.\n" +
                "2) Apakah badan penuh terlihat sepanjang video? Sebutkan " +
                "bagian yang terpotong bila ada, dengan timestamp.\n" +
                "3) Apakah kamera stabil, bergerak, atau goyang? Jelaskan.\n" +
                "4) Apakah ada cut/potongan adegan? Sebutkan timestamp tiap cut.\n" +
                "5) Daftar gerakan utama dengan timestamp (MM:SS) — gerakan " +
                "badan, langkah tari, tangan, kepala.\n" +
                "6) VERDICT: BERSIH (siap dipakai motion control) atau " +
                "PERLU DIPERBAIKI, plus apa yang harus diperbaiki."
            runGeminiTool("Cek Referensi", Store.KEY_RES_CHECK) { key, model ->
                GeminiClient.analyzeVideos(this, model, key, listOf(uri), prompt)
            }
        })

        root.addView(button("B. SAMAKAN FRAMING (Gemini)") {
            val uri = refVideoUri
            val photo = photoUri
            if (uri == null || photo == null) {
                Toast.makeText(
                    this, "Pilih video referensi DAN foto karakter dulu.",
                    Toast.LENGTH_SHORT
                ).show()
                return@button
            }
            val prompt = "Kamu adalah analis framing motion control. Gambar " +
                "pertama adalah frame PERTAMA video referensi, gambar kedua " +
                "adalah foto karakter yang akan dipakai. Bandingkan keduanya " +
                "dan jawab DALAM BAHASA INDONESIA:\n" +
                "1) Apakah pose badan karakter di foto sama dengan pose di " +
                "frame pertama video?\n" +
                "2) Apakah jarak kamera, sudut, dan posisi badan dalam frame " +
                "sama? Sebutkan bedanya.\n" +
                "3) VERDICT: COCOK atau TIDAK COCOK.\n" +
                "4) Saran konkret apa yang harus diubah dari foto/pose " +
                "supaya framing sama persis (resep Genjutsu: framing foto " +
                "harus sama dengan frame pertama)."
            runGeminiTool("Samakan Framing", Store.KEY_RES_FRAME) { key, model ->
                val firstFrame = extractFrameBytes(uri, 0L)
                    ?: return@runGeminiTool GeminiClient.Result.Err(
                        "Gagal mengambil frame pertama video referensi."
                    )
                val photoBytes = downscaleImage(photo)
                    ?: return@runGeminiTool GeminiClient.Result.Err(
                        "Gagal membaca foto karakter."
                    )
                GeminiClient.analyzeImages(
                    model, key,
                    listOf("image/jpeg" to firstFrame, "image/jpeg" to photoBytes),
                    prompt
                )
            }
        })

        root.addView(button("C. ENHANCE PROMPT (Gemini)") {
            val uri = refVideoUri
            if (uri == null) {
                Toast.makeText(this, "Pilih video referensi dulu.", Toast.LENGTH_SHORT).show()
                return@button
            }
            val lyrics = etLyrics.text.toString().trim()
            if (lyrics.isEmpty()) {
                Toast.makeText(this, "Tulis liriknya dulu di form.", Toast.LENGTH_SHORT).show()
                return@button
            }
            val singer = spSinger.selectedItem.toString()
            val language = spLanguage.selectedItem.toString()
            val duration = etDuration.text.toString().trim().toIntOrNull() ?: 10
            val ratio = spRatio.selectedItem.toString()
            val camera = spCamera.selectedItem.toString()
            val modelTarget = spModel.selectedItem.toString()
            val prompt = "Kamu adalah penulis prompt motion control 1:1. " +
                "Tonton video referensi ini, lalu tulis prompt video AI " +
                "dalam BAHASA INGGRIS yang detail dan presisi, memakai " +
                "konteks berikut:\n" +
                "- Penyanyi: $singer, bahasa lagu: $language, durasi: $duration detik, " +
                "rasio: $ratio, gaya kamera: $camera, model target: $modelTarget.\n" +
                "- Lirik yang HARUS dinyanyikan persis kata per kata: \"$lyrics\"\n" +
                "Prompt harus berisi: gerakan badan, langkah tari, gerakan " +
                "tangan, arah kepala, dan TIMING frame by frame dari video " +
                "referensi (salin persis, tanpa gerakan tambahan); lip-sync " +
                "harus sinkron dengan lirik suku kata demi suku kata; hanya " +
                "penyanyi yang menyanyi; kamera/sudut/jarak/tempo sama persis " +
                "dengan video referensi; wajah dan pakaian konsisten; lalu " +
                "tambahkan negative prompt. Setelah prompt Inggris, tulis " +
                "juga versi Bahasa Indonesia singkat (arti). " +
                "Prompt ini untuk ditempel ke $modelTarget di luar app."
            runGeminiTool("Enhance Prompt", Store.KEY_RES_ENHANCE) { key, model ->
                val res = GeminiClient.analyzeVideos(this, model, key, listOf(uri), prompt)
                if (res is GeminiClient.Result.Ok) {
                    lastPrompt = res.text
                    Store.put(this, Store.KEY_LAST_PROMPT, res.text)
                    runOnUiThread { tvOutput.text = res.text }
                }
                res
            }
        })

        root.addView(button("D. EXPORT GENERATE — FIRST & LAST FRAME") {
            val uri = refVideoUri
            if (uri == null) {
                Toast.makeText(this, "Pilih video referensi dulu.", Toast.LENGTH_SHORT).show()
                return@button
            }
            exportFrames(uri)
        })
        tvFrames = note("Frame belum diekstrak.")
        root.addView(tvFrames)
        root.addView(note(
            "Pakai kedua frame ini di mode Frames (first + last frame) di " +
                "Flow/Veo: frame pertama mengunci awal, frame terakhir " +
                "mengunci akhir gerakan. Tempel prompt dari tombol SALIN PROMPT."
        ))

        root.addView(button("E. CEK MISS (Gemini)") {
            val ref = refVideoUri
            val res = resultVideoUri
            if (ref == null || res == null) {
                Toast.makeText(
                    this, "Pilih video referensi DAN video hasil dulu.",
                    Toast.LENGTH_SHORT
                ).show()
                return@button
            }
            val prompt = "Kamu adalah pemeriksa kualitas motion control. " +
                "Video PERTAMA adalah video referensi, video KEDUA adalah " +
                "video hasil generate. Bandingkan keduanya berdampingan dan " +
                "jawab DALAM BAHASA INDONESIA:\n" +
                "1) Daftar setiap MISS (gerakan yang meleset) dengan " +
                "timestamp di video hasil (MM:SS): apa yang seharusnya " +
                "terjadi menurut referensi, dan apa yang terjadi di hasil.\n" +
                "2) Periksa juga: lip-sync, tangan, kepala, dan kamera.\n" +
                "3) Untuk tiap miss, tulis PROMPT PERBAIKAN singkat yang " +
                "bisa ditempel saat generate ulang.\n" +
                "4) VERDICT: BAGUS (siap pakai) atau PERLU GENERATE ULANG."
            runGeminiTool("Cek Miss", Store.KEY_RES_MISS) { key, model ->
                GeminiClient.analyzeVideos(this, model, key, listOf(ref, res), prompt)
            }
        })

        root.addView(label("Hasil analisis toolkit"))
        tvResult = TextView(this).apply {
            text = "Belum ada hasil analisis. Hasil tiap tool tersimpan di HP " +
                "ini dan bisa dibuka lagi di bawah."
            textSize = 15f
            setTextIsSelectable(true)
            setPadding(0, 12, 0, 12)
        }
        root.addView(tvResult)
        root.addView(button("SALIN HASIL ANALISIS") {
            val t = tvResult.text.toString()
            if (t.isEmpty()) {
                Toast.makeText(this, "Belum ada hasil.", Toast.LENGTH_SHORT).show()
            } else {
                copyText("hasil analisis", t)
                Toast.makeText(this, "Hasil disalin.", Toast.LENGTH_SHORT).show()
            }
        })

        root.addView(label("Lihat hasil tersimpan"))
        root.addView(button("Lihat: Cek Referensi") {
            showSaved(Store.KEY_RES_CHECK, "Cek Referensi")
        })
        root.addView(button("Lihat: Samakan Framing") {
            showSaved(Store.KEY_RES_FRAME, "Samakan Framing")
        })
        root.addView(button("Lihat: Enhance Prompt") {
            showSaved(Store.KEY_RES_ENHANCE, "Enhance Prompt")
        })
        root.addView(button("Lihat: Cek Miss") {
            showSaved(Store.KEY_RES_MISS, "Cek Miss")
        })

        // Tampilkan akun tersimpan bila ada.
        val savedAccount = Store.get(this, Store.KEY_ACCOUNT)
        if (savedAccount.isNotEmpty()) {
            tvAccount.text = "Akun Google: $savedAccount"
        }

        setContentView(scroll)
    }

    // ================= Akun Google (pemilih akun, bukan SSO penuh) =================

    private fun pickGoogleAccount() {
        try {
            // Pemilih akun sistem: user memilih salah satu akun Google yang
            // sudah login di HP. TIDAK meminta password/token. API 26+.
            // (static — di Kotlin harus dipanggil lewat class, bukan instance.)
            val intent = AccountManager.newChooseAccountIntent(
                null, null, arrayOf("com.google"), null, null, null, null
            )
            startActivityForResult(intent, REQ_ACCOUNT)
        } catch (e: Exception) {
            Toast.makeText(
                this, "Pemilih akun gagal dibuka: ${e.message}", Toast.LENGTH_LONG
            ).show()
        }
    }

    // ================= Pemilih media =================

    private fun pickMedia(type: String, req: Int, title: String) {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            this.type = type
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        startActivityForResult(Intent.createChooser(intent, title), req)
    }

    // ================= Jalankan panggilan Gemini di thread latar =================

    private fun keyAndModel(): Pair<String, String>? {
        val key = Store.get(this, Store.KEY_API_KEY).ifEmpty {
            etApiKey.text.toString().trim()
        }
        if (key.isEmpty()) {
            Toast.makeText(
                this, "Isi API key Gemini di Settings dulu.", Toast.LENGTH_SHORT
            ).show()
            return null
        }
        val model = Store.get(this, Store.KEY_MODEL, GeminiClient.DEFAULT_MODEL)
            .ifEmpty { GeminiClient.DEFAULT_MODEL }
        return key to model
    }

    /** Panggilan teks sederhana (Tes Koneksi). */
    private fun runGemini(label: String, work: () -> GeminiClient.Result) {
        if (busy) {
            Toast.makeText(this, "Masih memproses, tunggu sebentar.", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        tvGeminiStatus.text = "Status Gemini: $label — memproses..."
        Thread {
            val res = work()
            runOnUiThread {
                busy = false
                when (res) {
                    is GeminiClient.Result.Ok -> {
                        tvGeminiStatus.text = "Status Gemini: $label BERHASIL.\n${res.text}"
                    }
                    is GeminiClient.Result.Err -> {
                        tvGeminiStatus.text = "Status Gemini: $label GAGAL.\n${res.message}"
                    }
                }
            }
        }.start()
    }

    /** Panggilan tool toolkit: hasil disimpan + ditampilkan. */
    private fun runGeminiTool(
        label: String,
        saveKey: String,
        work: (String, String) -> GeminiClient.Result
    ) {
        val km = keyAndModel() ?: return
        if (busy) {
            Toast.makeText(this, "Masih memproses, tunggu sebentar.", Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        tvStatus.text = "Status toolkit: $label — memproses (upload + analisis, bisa 1-2 menit)..."
        Thread {
            val res = work(km.first, km.second)
            runOnUiThread {
                busy = false
                when (res) {
                    is GeminiClient.Result.Ok -> {
                        Store.put(this, saveKey, res.text)
                        tvResult.text = res.text
                        tvStatus.text = "Status toolkit: $label selesai dan tersimpan."
                    }
                    is GeminiClient.Result.Err -> {
                        tvResult.text = "$label GAGAL:\n${res.message}"
                        tvStatus.text = "Status toolkit: $label gagal. Cek API key / model di Settings."
                    }
                }
            }
        }.start()
    }

    private fun showSaved(key: String, label: String) {
        val saved = Store.get(this, key)
        tvResult.text = if (saved.isEmpty()) {
            "Belum ada hasil tersimpan untuk $label."
        } else {
            saved
        }
    }

    private fun copyText(labelText: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(labelText, text))
    }

    // ================= Frame video (MediaMetadataRetriever, tanpa ffmpeg) =================

    /** Ambil frame video sebagai JPEG bytes (max 1024px) untuk dikirim ke Gemini. */
    private fun extractFrameBytes(uri: Uri, timeUs: Long): ByteArray? {
        return try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            val bmp = retriever.getFrameAtTime(timeUs) ?: return null
            retriever.release()
            val scaled = scaleDown(bmp, 1024)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            if (scaled != bmp) bmp.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    /** Ekstrak first + last frame ke file PNG di folder app, untuk mode Frames. */
    private fun exportFrames(uri: Uri) {
        Thread {
            try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(this, uri)
                val durMs = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: 0L
                val first = retriever.getFrameAtTime(0L)
                val lastUs = if (durMs > 1000) (durMs - 500) * 1000 else 0L
                val last = retriever.getFrameAtTime(
                    lastUs, MediaMetadataRetriever.OPTION_CLOSEST
                )
                retriever.release()
                val dir = File(
                    getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "VideoPromptMaker"
                ).apply { mkdirs() }
                var msg = ""
                if (first != null) {
                    val f = File(dir, "first_frame.png")
                    FileOutputStream(f).use {
                        first.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    msg += "First frame: ${f.absolutePath}\n"
                } else {
                    msg += "First frame: GAGAL diambil.\n"
                }
                if (last != null) {
                    val f = File(dir, "last_frame.png")
                    FileOutputStream(f).use {
                        last.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    msg += "Last frame: ${f.absolutePath}\n"
                } else {
                    msg += "Last frame: GAGAL diambil.\n"
                }
                msg += "Pakai kedua file ini di mode Frames (first + last frame) " +
                    "di Flow/Veo, lalu tempel prompt dari SALIN PROMPT."
                runOnUiThread { tvFrames.text = msg }
            } catch (e: Exception) {
                runOnUiThread {
                    tvFrames.text = "Ekstrak frame gagal: ${e.message}"
                }
            }
        }.start()
    }

    /** Kecilkan bitmap ke maxDim px (sisi terpanjang), jaga rasio. */
    private fun scaleDown(bmp: Bitmap, maxDim: Int): Bitmap {
        val w = bmp.width
        val h = bmp.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bmp
        val scale = maxDim.toFloat() / longest
        return Bitmap.createScaledBitmap(
            bmp, (w * scale).toInt(), (h * scale).toInt(), true
        )
    }

    /** Baca gambar dari URI, kecilkan ke max 1024px, kembalikan JPEG bytes. */
    private fun downscaleImage(uri: Uri): ByteArray? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sample > 1024) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
            val scaled = scaleDown(bmp, 1024)
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            if (scaled != bmp) bmp.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            null
        }
    }

    // ================= Hasil pemilih =================

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            REQ_ACCOUNT -> {
                val name = data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
                if (!name.isNullOrEmpty()) {
                    Store.put(this, Store.KEY_ACCOUNT, name)
                    tvAccount.text = "Akun Google: $name"
                    Toast.makeText(this, "Akun dipilih: $name", Toast.LENGTH_SHORT).show()
                }
            }
            REQ_VIDEO -> {
                val uri: Uri = data?.data ?: return
                refVideoUri = uri
                readVideoMeta(uri, isRef = true)
            }
            REQ_PHOTO -> {
                val uri: Uri = data?.data ?: return
                photoUri = uri
                var name = uri.lastPathSegment ?: "foto karakter"
                contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val idx = cursor.getColumnIndex("_display_name")
                    if (idx >= 0 && cursor.moveToFirst()) {
                        cursor.getString(idx)?.let { if (it.isNotEmpty()) name = it }
                    }
                }
                photoName = name
                tvPhoto.text = "Foto karakter: $name. Dipakai untuk Samakan Framing."
            }
            REQ_RESULT_VIDEO -> {
                val uri: Uri = data?.data ?: return
                resultVideoUri = uri
                readVideoMeta(uri, isRef = false)
            }
        }
    }

    private fun readVideoMeta(uri: Uri, isRef: Boolean) {
        var name = uri.lastPathSegment ?: "video"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex("_display_name")
            if (idx >= 0 && cursor.moveToFirst()) {
                cursor.getString(idx)?.let { if (it.isNotEmpty()) name = it }
            }
        }
        var seconds: Int
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            val ms = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            seconds = (ms / 1000).toInt()
            retriever.release()
        } catch (e: Exception) {
            seconds = 0
        }
        if (isRef) {
            refVideoName = name
            refVideoDurationSec = seconds
            tvRefVideo.text = if (seconds > 0) {
                "Video referensi: $name ($seconds detik). Dipakai toolkit " +
                    "Cek Referensi / Enhance / Cek Miss / Export Frame."
            } else {
                "Video referensi: $name. Dipakai toolkit di bawah."
            }
        } else {
            resultVideoName = name
            tvResultVideo.text = if (seconds > 0) {
                "Video hasil: $name ($seconds detik). Dipakai Cek Miss."
            } else {
                "Video hasil: $name. Dipakai Cek Miss."
            }
        }
    }

    // ================= Prompt manual v1 (dipertahankan) =================

    private fun buildPrompt() {
        val people = spPeople.selectedItem.toString()
        val singer = spSinger.selectedItem.toString()
        val language = spLanguage.selectedItem.toString()
        val ratio = spRatio.selectedItem.toString()
        val model = spModel.selectedItem.toString()
        val camera = spCamera.selectedItem.toString()
        val lyrics = etLyrics.text.toString().trim()
        val motion11 = etMotion11.text.toString().trim()
        val is11 = spMotion.selectedItem.toString().startsWith("1:1")
        val movement = etMovement.text.toString().trim()
        val wardrobe = etWardrobe.text.toString().trim()
        val durationRaw = etDuration.text.toString().trim().toIntOrNull() ?: 10
        val duration = durationRaw.coerceIn(5, 60)

        if (lyrics.isEmpty()) {
            Toast.makeText(this, "Lirik masih kosong — tulis liriknya dulu.", Toast.LENGTH_SHORT).show()
            return
        }

        val singerEn: String
        val singerAction: String
        val singerId: String
        when {
            singer.startsWith("Duet") -> {
                singerEn = "the male and female singers"
                singerAction = "They sing together in duet, taking turns on their own lines"
                singerId = "Duet (pria + wanita)"
            }
            singer == "Wanita" -> {
                singerEn = "the female singer"
                singerAction = "She sings"
                singerId = "Wanita"
            }
            else -> {
                singerEn = "the male singer"
                singerAction = "He sings"
                singerId = "Pria"
            }
        }
        val peopleEn = if (people.startsWith("2")) "two people" else "one person"
        val langEn = when {
            language.startsWith("Hindi") -> "Hindi"
            language.startsWith("Indonesia") -> "Indonesian"
            else -> "English"
        }
        val ratioEn = when {
            ratio.startsWith("16:9") -> "16:9 horizontal"
            ratio.startsWith("1:1") -> "1:1 square"
            else -> "9:16 vertical"
        }
        val movementEn = movement.ifEmpty { "gentle rhythmic body movement" }
        val wardrobeEn = wardrobe.ifEmpty { "elegant outfit, clean stage" }

        val promptEn = StringBuilder()
        if (refVideoName.isNotEmpty()) {
            promptEn.append("Reference video: \"$refVideoName\"")
            if (refVideoDurationSec > 0) {
                promptEn.append(" (${refVideoDurationSec}s)")
            }
            promptEn.append(" — recreate its motion 1:1. ")
        }
        promptEn.append("A $ratioEn music video, $duration seconds, for $model. ")
        promptEn.append("Scene with $peopleEn. ")
        promptEn.append("The singer is $singerEn — ONLY $singerEn sings, ")
        promptEn.append("no one else sings or moves their lips. ")
        promptEn.append("$singerAction exactly these $langEn lyrics, word for word:\n\"$lyrics\"\n")
        promptEn.append("Lip-sync must match the lyrics exactly, syllable by syllable: ")
        promptEn.append("the singer's lips move in perfect sync with every word, ")
        promptEn.append("mouth shapes match the sounds, no lip mismatch, ")
        promptEn.append("no singing from the wrong person. ")
        if (is11) {
            val m11 = motion11.ifEmpty {
                "the exact body movements, dance steps, hand gestures, " +
                    "head turns and timing from the reference video"
            }
            promptEn.append("Motion control 1:1 — replicate $m11, frame by frame, ")
            promptEn.append("with no added or changed motion. ")
            promptEn.append("Camera angle, distance and tempo must also match the ")
            promptEn.append("reference video exactly. Do not change the choreography, ")
            promptEn.append("do not add extra motion, do not change who sings. ")
        }
        promptEn.append("Body movement: $movementEn, following the rhythm of the song. ")
        promptEn.append("Wardrobe and setting: $wardrobeEn. ")
        promptEn.append("Camera: $camera. ")
        promptEn.append("Keep the same face, same outfit and same character throughout ")
        promptEn.append("the whole video, consistent identity, no face change. ")
        promptEn.append("Cinematic lighting, sharp focus, natural skin, realistic motion.\n\n")
        promptEn.append("Negative prompt: no extra fingers, no distorted face, ")
        promptEn.append("no lip mismatch, no wrong singer, no muted lips while singing, ")
        promptEn.append("no gibberish lyrics, no changing face, no blurry motion, ")
        promptEn.append("no extra people, no watermark, no text on screen, ")
        promptEn.append("no changed choreography, no extra motion.")

        val promptId = StringBuilder()
        promptId.append("Video musik $ratioEn, $duration detik, untuk $model. ")
        promptId.append("Adegan dengan $people. ")
        promptId.append("Yang menyanyi adalah $singerId — HANYA dia yang menyanyi, ")
        promptId.append("tidak ada orang lain yang menyanyi atau menggerakkan bibir. ")
        promptId.append("Dia menyanyikan lirik $language ini persis kata per kata:\n\"$lyrics\"\n")
        promptId.append("Gerakan bibir harus sinkron persis dengan lirik, ")
        promptId.append("suku kata demi suku kata, bentuk mulut mengikuti bunyi tiap kata. ")
        if (is11) {
            promptId.append("Motion control 1:1 — salin gerakan badan, langkah tari, ")
            promptId.append("gerakan tangan, arah kepala dan timing dari video referensi ")
            promptId.append("sama persis frame-by-frame, tanpa gerakan tambahan dan ")
            promptId.append("tanpa mengubah koreografi atau siapa yang menyanyi. ")
            promptId.append("Kamera, sudut, jarak dan tempo juga sama persis. ")
        }
        promptId.append("Gerakan badan: $movementEn, mengikuti irama lagu. ")
        promptId.append("Pakaian dan setting: $wardrobeEn. ")
        promptId.append("Kamera: $camera. ")
        promptId.append("Wajah, pakaian dan karakter harus konsisten sepanjang video, ")
        promptId.append("tidak berubah-ubah.")

        lastPrompt = "PROMPT (ENGLISH — tempel ke $model):\n\n" +
            promptEn.toString() +
            "\n\n---\n\nPROMPT (BAHASA INDONESIA — arti):\n\n" +
            promptId.toString()
        tvOutput.text = lastPrompt
        Toast.makeText(this, "Prompt dibuat.", Toast.LENGTH_SHORT).show()
    }
}
