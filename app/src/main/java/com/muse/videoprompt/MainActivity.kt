package com.muse.videoprompt

import android.accounts.AccountManager
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Video Prompt Maker v2.1 — prompt maker + toolkit motion control resep
 * Genjutsu, mesin analisis Gemini API, dengan MODE OTOMATIS satu tap.
 *
 * JUJUR — baca sebelum memakai:
 * 1. App ini TIDAK menghasilkan video dan TIDAK melakukan lip-sync sendiri.
 *    Prompt dibuat di sini, disalin, lalu ditempel ke Kling / Veo / Flow /
 *    Wan / Runway / Seedance di luar app. Generate video di app TIDAK ADA.
 *    Mode PROSES OTOMATIS berhenti di prompt + frame (gratis); generate
 *    video tetap di Flow/Veo, atau di platform berbayar lain.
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
 * UI v2.1: Material 3 gelap, kartu membulat, tanpa AndroidX/dependensi.
 */
class MainActivity : Activity() {

    // --- warna tema gelap Material 3 ---
    private val COLOR_BG = 0xFF121212.toInt()
    private val COLOR_CARD = 0xFF1E1E1E.toInt()
    private val COLOR_FIELD = 0xFF2A2A2A.toInt()
    private val COLOR_STROKE = 0xFF3A3A3A.toInt()
    private val COLOR_TEXT = 0xFFFFFFFF.toInt()
    private val COLOR_DIM = 0xFFB3B3B3.toInt()
    private val COLOR_ACCENT = 0xFFBB86FC.toInt()
    private val COLOR_OK = 0xFF66BB6A.toInt()
    private val COLOR_ERR = 0xFFCF6679.toInt()
    private val COLOR_HINT = 0xFF888888.toInt()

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

    // --- v2: toolkit manual ---
    private lateinit var tvPhoto: TextView
    private lateinit var tvResultVideo: TextView
    private lateinit var tvFrames: TextView
    private lateinit var tvResult: TextView
    private lateinit var tvStatus: TextView

    // --- v2.1: mode otomatis ---
    private lateinit var autoCard: LinearLayout
    private lateinit var autoResultCard: LinearLayout
    private lateinit var tvAutoStatus: TextView
    private lateinit var tvAutoSummary: TextView
    private lateinit var tvAutoPrompt: TextView
    private lateinit var tvAutoFrames: TextView
    private lateinit var ivFrameFirst: ImageView
    private lateinit var ivFrameLast: ImageView
    private val autoStepViews = mutableListOf<TextView>()
    private val autoStepNames = arrayOf(
        "1. Cek Referensi", "2. Samakan Framing",
        "3. Enhance Prompt", "4. Export Frame"
    )
    private var autoFirstFile: File? = null
    private var autoLastFile: File? = null
    private var autoPrompt: String = ""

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

    // ================= helper tampilan (Material 3 gelap, programatik) =================

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    private fun roundedBg(color: Int, radiusDp: Int, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != 0) setStroke(dp(1), strokeColor)
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBg(COLOR_CARD, 16, COLOR_STROKE)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(12) }
    }

    private fun cardTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTypeface(null, Typeface.BOLD)
        setTextColor(COLOR_TEXT)
        setPadding(0, 0, 0, dp(4))
    }

    private fun sectionLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTypeface(null, Typeface.BOLD)
        setTextColor(COLOR_ACCENT)
        letterSpacing = 0.08f
        setPadding(0, dp(20), 0, dp(2))
    }

    private fun label(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTypeface(null, Typeface.BOLD)
        setTextColor(COLOR_TEXT)
        setPadding(0, dp(14), 0, dp(4))
    }

    private fun note(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(COLOR_DIM)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun spinner(items: Array<String>): Spinner {
        val adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_item, items
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        return Spinner(this).apply {
            this.adapter = adapter
            setPadding(0, dp(4), 0, dp(4))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun edit(hint: String, lines: Int): EditText = EditText(this).apply {
        this.hint = hint
        minLines = lines
        setHintTextColor(COLOR_HINT)
        setTextColor(COLOR_TEXT)
        background = roundedBg(COLOR_FIELD, 12, COLOR_STROKE)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun primaryButton(text: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.BLACK)
            background = roundedBg(COLOR_ACCENT, 28)
            setPadding(0, dp(18), 0, dp(18))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            setOnClickListener { onClick() }
        }

    private fun secondaryButton(text: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(COLOR_ACCENT)
            background = roundedBg(Color.TRANSPARENT, 24, COLOR_ACCENT)
            setPadding(0, dp(12), 0, dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener { onClick() }
        }

    // ================= onCreate: bangun UI =================

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(COLOR_BG)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(root)
        }

        // ================= Header =================
        root.addView(TextView(this).apply {
            text = "Video Prompt Maker"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(COLOR_TEXT)
        })
        root.addView(TextView(this).apply {
            text = "v2.1  •  Mode Otomatis  •  Resep Genjutsu, mesin Gemini"
            textSize = 14f
            setTextColor(COLOR_ACCENT)
            setPadding(0, dp(4), 0, dp(8))
        })
        root.addView(note(
            "App ini HANYA membuat teks prompt + analisis motion control. " +
                "App ini TIDAK menghasilkan video dan TIDAK melakukan lip-sync " +
                "sendiri. Salin promptnya, lalu tempel ke Kling / Veo / Flow / " +
                "Wan / Runway / Seedance. Generate video tetap di luar app."
        ))

        // ================= 1. Akun Google =================
        root.addView(sectionLabel("AKUN GOOGLE"))
        val accountCard = card()
        accountCard.addView(cardTitle("Akun Google"))
        accountCard.addView(note(
            "Pilih akun Google yang sudah ada di HP ini (pemilih akun sistem). " +
                "Ini BUKAN SSO OAuth penuh dan app TIDAK meminta password/token " +
                "Google apa pun — nama akun hanya disimpan di HP sebagai penanda."
        ))
        tvAccount = note("Belum ada akun dipilih.")
        accountCard.addView(tvAccount)
        accountCard.addView(secondaryButton("PILIH AKUN GOOGLE") { pickGoogleAccount() })
        root.addView(accountCard)

        // ================= 2. Settings Gemini =================
        root.addView(sectionLabel("PENGATURAN GEMINI"))
        val settingsCard = card()
        settingsCard.addView(cardTitle("Pengaturan Gemini"))
        settingsCard.addView(note(
            "Masukkan API key GRATIS dari Google AI Studio " +
                "(aistudio.google.com — buat sendiri, gratis). Key hanya " +
                "tersimpan di HP ini. Tanpa key, tombol analisis toolkit " +
                "tidak bisa dipakai; form prompt manual v1 tetap bisa dipakai."
        ))
        settingsCard.addView(label("Gemini API key"))
        etApiKey = edit("Tempel API key Gemini di sini...", 1).apply {
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        etApiKey.setText(Store.get(this, Store.KEY_API_KEY))
        settingsCard.addView(etApiKey)
        settingsCard.addView(label("Nama model Gemini (bisa diubah)"))
        etModel = edit("gemini-3.8-flash", 1)
        etModel.setText(
            Store.get(this, Store.KEY_MODEL, GeminiClient.DEFAULT_MODEL)
        )
        settingsCard.addView(etModel)
        settingsCard.addView(note(
            "Default: gemini-3.8-flash (Stable, ai.google.dev, 2026-12-09). " +
                "Alternatif bila model gagal: gemini-4-hydrogen, " +
                "gemini-3.6-flash. JANGAN pakai veo-*-generate-preview " +
                "(sudah tutup 22 Okt 2026)."
        ))
        tvGeminiStatus = note("Status Gemini: belum dites.")
        settingsCard.addView(tvGeminiStatus)
        settingsCard.addView(secondaryButton("SIMPAN PENGATURAN") {
            Store.put(this, Store.KEY_API_KEY, etApiKey.text.toString().trim())
            Store.put(this, Store.KEY_MODEL, etModel.text.toString().trim())
            Toast.makeText(this, "Pengaturan disimpan di HP ini.", Toast.LENGTH_SHORT).show()
        })
        settingsCard.addView(secondaryButton("TES KONEKSI GEMINI") {
            val key = etApiKey.text.toString().trim()
            val model = etModel.text.toString().trim()
                .ifEmpty { GeminiClient.DEFAULT_MODEL }
            if (key.isEmpty()) {
                Toast.makeText(this, "Isi API key dulu.", Toast.LENGTH_SHORT).show()
                return@secondaryButton
            }
            runGemini("Tes koneksi") {
                GeminiClient.generateText(model, key, "Balas hanya dengan kata: OK")
            }
        })
        root.addView(settingsCard)

        // ================= 3. Form v1 =================
        root.addView(sectionLabel("FORM PROMPT  •  MANUAL"))
        val formCard = card()
        formCard.addView(cardTitle("Form prompt (v1 — manual)"))
        formCard.addView(label("Video referensi (motion control 1:1)"))
        formCard.addView(secondaryButton("PILIH VIDEO REFERENSI") {
            pickMedia("video/*", REQ_VIDEO, "Pilih video referensi")
        })
        tvRefVideo = note(
            "Belum ada video referensi dipilih. v2: video ini dipakai " +
                "toolkit di bawah (Cek Referensi / Enhance / Cek Miss)."
        )
        formCard.addView(tvRefVideo)

        formCard.addView(label("Jumlah orang"))
        spPeople = spinner(arrayOf("1 orang", "2 orang"))
        formCard.addView(spPeople)

        formCard.addView(label("Siapa yang menyanyi"))
        spSinger = spinner(arrayOf("Pria", "Wanita", "Duet (pria + wanita)"))
        formCard.addView(spSinger)

        formCard.addView(label("Bahasa lagu"))
        spLanguage = spinner(arrayOf("Hindi (India)", "Indonesia", "Inggris"))
        formCard.addView(spLanguage)

        formCard.addView(label("Motion Control"))
        spMotion = spinner(
            arrayOf(
                "1:1 (salin gerakan persis) — default",
                "Bebas (gerakan baru)"
            )
        )
        formCard.addView(spMotion)

        formCard.addView(label("Gerakan yang harus disalin 1:1 (dari video referensi)"))
        etMotion11 = edit("Tulis gerakan yang kamu lihat di video itu...", 3)
        formCard.addView(etMotion11)

        formCard.addView(label("Lirik lagu (tulis persis seperti yang harus dinyanyikan)"))
        etLyrics = edit("Tulis liriknya di sini...", 4)
        formCard.addView(etLyrics)

        formCard.addView(label("Gerakan di video itu (tulis yang kamu lihat)"))
        etMovement = edit("Contoh: graceful Indian dance, expressive hand gestures, spinning slowly...", 3)
        formCard.addView(etMovement)

        formCard.addView(label("Pakaian / setting"))
        etWardrobe = edit("Contoh: colorful traditional Indian attire, festive stage, warm evening lights...", 3)
        formCard.addView(etWardrobe)

        formCard.addView(label("Durasi (detik)"))
        etDuration = edit("10", 1).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        etDuration.setText("10")
        formCard.addView(etDuration)

        formCard.addView(label("Rasio video"))
        spRatio = spinner(arrayOf("9:16 (vertikal, default)", "16:9 (horizontal)", "1:1 (persegi)"))
        formCard.addView(spRatio)

        formCard.addView(label("Model target"))
        spModel = spinner(arrayOf("Kling", "Veo 3", "Wan", "Runway", "Seedance"))
        formCard.addView(spModel)

        formCard.addView(label("Gaya kamera"))
        spCamera = spinner(
            arrayOf(
                "Static (diam)",
                "Slow push-in (mendekat perlahan)",
                "Slow orbit (mengelilingi perlahan)",
                "Handheld (goyang natural)",
                "Close-up lalu wide"
            )
        )
        formCard.addView(spCamera)

        formCard.addView(secondaryButton("BUAT PROMPT") { buildPrompt() })

        formCard.addView(secondaryButton("SALIN PROMPT") {
            if (lastPrompt.isEmpty()) {
                Toast.makeText(this, "Buat prompt dulu (manual atau Enhance).", Toast.LENGTH_SHORT).show()
            } else {
                copyText("video prompt", lastPrompt)
                Toast.makeText(this, "Prompt disalin.", Toast.LENGTH_SHORT).show()
            }
        })

        formCard.addView(secondaryButton("Contoh: Duet India — pria menyanyi") {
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

        formCard.addView(label("Hasil prompt"))
        tvOutput = TextView(this).apply {
            text = "Belum ada prompt. Isi form di atas, lalu tekan BUAT PROMPT."
            textSize = 15f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            background = roundedBg(COLOR_FIELD, 12, COLOR_STROKE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        formCard.addView(tvOutput)
        root.addView(formCard)

        // ================= 4. Toolkit motion control =================
        root.addView(sectionLabel("TOOLKIT MOTION CONTROL"))
        val toolCard = card()
        toolCard.addView(cardTitle("Toolkit motion control"))
        toolCard.addView(note(
            "Resep Genjutsu: video referensi bersih (1 subjek, badan penuh, " +
                "kamera stabil, tanpa cut) + foto karakter yang framing-nya " +
                "sama dengan frame pertama + prompt yang di-enhance dari klip. " +
                "Semua hasil analisis tersimpan di HP ini."
        ))

        // ---------- v2.1: PROSES OTOMATIS ----------
        toolCard.addView(secondaryButton("▶  PROSES OTOMATIS") { runAuto() })
        toolCard.addView(note(
            "Satu tap: Cek Referensi → Samakan Framing → Enhance Prompt → " +
                "Export Frame. Gratis, berhenti di prompt + frame. " +
                "Butuh: video referensi + foto karakter + lirik + API key."
        ))

        autoCard = card().apply { visibility = View.GONE }
        autoCard.addView(cardTitle("Progres Otomatis"))
        for (name in autoStepNames) {
            val tv = TextView(this).apply {
                text = "○  $name — Menunggu"
                textSize = 15f
                setTextColor(COLOR_DIM)
                setPadding(0, dp(6), 0, dp(6))
            }
            autoStepViews.add(tv)
            autoCard.addView(tv)
        }
        tvAutoStatus = note("")
        autoCard.addView(tvAutoStatus)
        toolCard.addView(autoCard)

        // ---------- v2.1: kartu hasil otomatis ----------
        autoResultCard = card().apply { visibility = View.GONE }
        autoResultCard.addView(cardTitle("Hasil Otomatis — Siap ke Flow/Veo"))
        autoResultCard.addView(label("Ringkasan"))
        tvAutoSummary = TextView(this).apply {
            text = ""
            textSize = 15f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            setPadding(0, dp(4), 0, dp(4))
        }
        autoResultCard.addView(tvAutoSummary)
        autoResultCard.addView(label("Prompt lengkap"))
        tvAutoPrompt = TextView(this).apply {
            text = ""
            textSize = 15f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            background = roundedBg(COLOR_FIELD, 12, COLOR_STROKE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        autoResultCard.addView(tvAutoPrompt)
        autoResultCard.addView(secondaryButton("SALIN PROMPT HASIL") {
            if (autoPrompt.isEmpty()) {
                Toast.makeText(this, "Belum ada prompt hasil.", Toast.LENGTH_SHORT).show()
            } else {
                copyText("prompt hasil otomatis", autoPrompt)
                Toast.makeText(this, "Prompt hasil disalin.", Toast.LENGTH_SHORT).show()
            }
        })
        autoResultCard.addView(label("Frame — first & last"))
        val thumbsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        ivFrameFirst = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = roundedBg(COLOR_FIELD, 12, COLOR_STROKE)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, dp(170), 1f).apply {
                marginEnd = dp(6)
            }
        }
        ivFrameLast = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = roundedBg(COLOR_FIELD, 12, COLOR_STROKE)
            setPadding(dp(4), dp(4), dp(4), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, dp(170), 1f).apply {
                marginStart = dp(6)
            }
        }
        thumbsRow.addView(ivFrameFirst)
        thumbsRow.addView(ivFrameLast)
        autoResultCard.addView(thumbsRow)
        tvAutoFrames = note("")
        autoResultCard.addView(tvAutoFrames)
        autoResultCard.addView(secondaryButton("BAGIKAN FRAME") { shareFrames() })
        autoResultCard.addView(note(
            "Tempel prompt + kedua frame ini di mode Frames " +
                "(first + last frame) di Flow/Veo."
        ))
        toolCard.addView(autoResultCard)

        // ---------- pemilih foto & video hasil (manual) ----------
        toolCard.addView(label("Foto karakter (untuk Samakan Framing)"))
        toolCard.addView(secondaryButton("PILIH FOTO KARAKTER") {
            pickMedia("image/*", REQ_PHOTO, "Pilih foto karakter")
        })
        tvPhoto = note("Belum ada foto karakter dipilih.")
        toolCard.addView(tvPhoto)

        toolCard.addView(label("Video hasil (untuk Cek Miss)"))
        toolCard.addView(secondaryButton("PILIH VIDEO HASIL") {
            pickMedia("video/*", REQ_RESULT_VIDEO, "Pilih video hasil")
        })
        tvResultVideo = note("Belum ada video hasil dipilih.")
        toolCard.addView(tvResultVideo)

        tvStatus = note("Status toolkit: siap.")
        toolCard.addView(tvStatus)

        toolCard.addView(secondaryButton("A. CEK REFERENSI (Gemini)") {
            val uri = refVideoUri
            if (uri == null) {
                Toast.makeText(this, "Pilih video referensi dulu.", Toast.LENGTH_SHORT).show()
                return@secondaryButton
            }
            runGeminiTool(
                "Cek Referensi", Store.KEY_RES_CHECK,
                work = { key, model -> doCheckReference(key, model) }
            )
        })

        toolCard.addView(secondaryButton("B. SAMAKAN FRAMING (Gemini)") {
            if (refVideoUri == null || photoUri == null) {
                Toast.makeText(
                    this, "Pilih video referensi DAN foto karakter dulu.",
                    Toast.LENGTH_SHORT
                ).show()
                return@secondaryButton
            }
            runGeminiTool(
                "Samakan Framing", Store.KEY_RES_FRAME,
                work = { key, model -> doCheckFraming(key, model) }
            )
        })

        toolCard.addView(secondaryButton("C. ENHANCE PROMPT (Gemini)") {
            if (refVideoUri == null) {
                Toast.makeText(this, "Pilih video referensi dulu.", Toast.LENGTH_SHORT).show()
                return@secondaryButton
            }
            if (etLyrics.text.toString().trim().isEmpty()) {
                Toast.makeText(this, "Tulis liriknya dulu di form.", Toast.LENGTH_SHORT).show()
                return@secondaryButton
            }
            runGeminiTool(
                "Enhance Prompt", Store.KEY_RES_ENHANCE,
                { key, model -> doEnhancePrompt(key, model) },
                { text ->
                    lastPrompt = text
                    Store.put(this, Store.KEY_LAST_PROMPT, text)
                    tvOutput.text = text
                }
            )
        })

        toolCard.addView(secondaryButton("D. EXPORT GENERATE — FIRST & LAST FRAME") {
            val uri = refVideoUri
            if (uri == null) {
                Toast.makeText(this, "Pilih video referensi dulu.", Toast.LENGTH_SHORT).show()
                return@secondaryButton
            }
            exportFrames(uri)
        })
        tvFrames = note("Frame belum diekstrak.")
        toolCard.addView(tvFrames)
        toolCard.addView(note(
            "Pakai kedua frame ini di mode Frames (first + last frame) di " +
                "Flow/Veo: frame pertama mengunci awal, frame terakhir " +
                "mengunci akhir gerakan. Tempel prompt dari tombol SALIN PROMPT."
        ))

        toolCard.addView(secondaryButton("E. CEK MISS (Gemini)") {
            val ref = refVideoUri
            val res = resultVideoUri
            if (ref == null || res == null) {
                Toast.makeText(
                    this, "Pilih video referensi DAN video hasil dulu.",
                    Toast.LENGTH_SHORT
                ).show()
                return@secondaryButton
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
            runGeminiTool(
                "Cek Miss", Store.KEY_RES_MISS,
                work = { key, model ->
                    GeminiClient.analyzeVideos(this, model, key, listOf(ref, res), prompt)
                }
            )
        })

        toolCard.addView(label("Hasil analisis toolkit"))
        tvResult = TextView(this).apply {
            text = "Belum ada hasil analisis. Hasil tiap tool tersimpan di HP " +
                "ini dan bisa dibuka lagi di bawah."
            textSize = 15f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            background = roundedBg(COLOR_FIELD, 12, COLOR_STROKE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        toolCard.addView(tvResult)
        toolCard.addView(secondaryButton("SALIN HASIL ANALISIS") {
            val t = tvResult.text.toString()
            if (t.isEmpty()) {
                Toast.makeText(this, "Belum ada hasil.", Toast.LENGTH_SHORT).show()
            } else {
                copyText("hasil analisis", t)
                Toast.makeText(this, "Hasil disalin.", Toast.LENGTH_SHORT).show()
            }
        })

        toolCard.addView(label("Lihat hasil tersimpan"))
        toolCard.addView(secondaryButton("Lihat: Cek Referensi") {
            showSaved(Store.KEY_RES_CHECK, "Cek Referensi")
        })
        toolCard.addView(secondaryButton("Lihat: Samakan Framing") {
            showSaved(Store.KEY_RES_FRAME, "Samakan Framing")
        })
        toolCard.addView(secondaryButton("Lihat: Enhance Prompt") {
            showSaved(Store.KEY_RES_ENHANCE, "Enhance Prompt")
        })
        toolCard.addView(secondaryButton("Lihat: Cek Miss") {
            showSaved(Store.KEY_RES_MISS, "Cek Miss")
        })
        toolCard.addView(secondaryButton("Lihat: Ringkasan Otomatis") {
            showSaved(Store.KEY_AUTO_SUMMARY, "Ringkasan Otomatis")
        })
        root.addView(toolCard)

        // Tampilkan akun tersimpan bila ada.
        val savedAccount = Store.get(this, Store.KEY_ACCOUNT)
        if (savedAccount.isNotEmpty()) {
            tvAccount.text = "Akun Google: $savedAccount"
        }
        val savedAuto = Store.get(this, Store.KEY_AUTO_SUMMARY)
        if (savedAuto.isNotEmpty()) {
            autoResultCard.visibility = View.VISIBLE
            tvAutoSummary.text = savedAuto
            val savedPrompt = Store.get(this, Store.KEY_LAST_PROMPT)
            if (savedPrompt.isNotEmpty()) {
                autoPrompt = savedPrompt
                lastPrompt = savedPrompt
                tvAutoPrompt.text = savedPrompt
                tvOutput.text = savedPrompt
            }
        }

        setContentView(scroll)
    }

    // ================= Akun Google (pemilih akun, bukan SSO penuh) =================

    private fun pickGoogleAccount() {
        try {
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

    /** Panggilan tool toolkit manual: hasil disimpan + ditampilkan. */
    private fun runGeminiTool(
        label: String,
        saveKey: String,
        work: (String, String) -> GeminiClient.Result,
        onOk: ((String) -> Unit)? = null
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
                        onOk?.invoke(res.text)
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

    // ================= Logika tool bersama (dipakai tombol manual DAN mode otomatis) =================

    private fun promptCheckReference(): String =
        "Kamu adalah analis video motion control. Analisis video referensi " +
            "ini dan jawab DALAM BAHASA INDONESIA dengan format ini:\n" +
            "1) Jumlah subjek/orang yang terlihat.\n" +
            "2) Apakah badan penuh terlihat sepanjang video? Sebutkan " +
            "bagian yang terpotong bila ada, dengan timestamp.\n" +
            "3) Apakah kamera stabil, bergerak, atau goyang? Jelaskan.\n" +
            "4) Apakah ada cut/potongan adegan? Sebutkan timestamp tiap cut.\n" +
            "5) Daftar gerakan utama dengan timestamp (MM:SS) — gerakan " +
            "badan, langkah tari, tangan, kepala.\n" +
            "6) VERDICT: BERSIH (siap dipakai motion control) atau " +
            "PERLU DIPERBAIKI, plus apa yang harus diperbaiki."

    private fun promptFraming(): String =
        "Kamu adalah analis framing motion control. Gambar pertama adalah " +
            "frame PERTAMA video referensi, gambar kedua adalah foto karakter " +
            "yang akan dipakai. Bandingkan keduanya dan jawab DALAM BAHASA " +
            "INDONESIA:\n" +
            "1) Apakah pose badan karakter di foto sama dengan pose di " +
            "frame pertama video?\n" +
            "2) Apakah jarak kamera, sudut, dan posisi badan dalam frame " +
            "sama? Sebutkan bedanya.\n" +
            "3) VERDICT: COCOK atau TIDAK COCOK.\n" +
            "4) Saran konkret apa yang harus diubah dari foto/pose " +
            "supaya framing sama persis (resep Genjutsu: framing foto " +
            "harus sama dengan frame pertama)."

    private fun promptEnhance(): String {
        val lyrics = etLyrics.text.toString().trim()
        val singer = spSinger.selectedItem.toString()
        val language = spLanguage.selectedItem.toString()
        val duration = etDuration.text.toString().trim().toIntOrNull() ?: 10
        val ratio = spRatio.selectedItem.toString()
        val camera = spCamera.selectedItem.toString()
        val modelTarget = spModel.selectedItem.toString()
        return "Kamu adalah penulis prompt motion control 1:1. " +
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
    }

    private fun doCheckReference(key: String, model: String): GeminiClient.Result {
        val uri = refVideoUri
            ?: return GeminiClient.Result.Err("Video referensi belum dipilih.")
        return GeminiClient.analyzeVideos(
            this, model, key, listOf(uri), promptCheckReference()
        )
    }

    private fun doCheckFraming(key: String, model: String): GeminiClient.Result {
        val uri = refVideoUri
            ?: return GeminiClient.Result.Err("Video referensi belum dipilih.")
        val photo = photoUri
            ?: return GeminiClient.Result.Err("Foto karakter belum dipilih.")
        val firstFrame = extractFrameBytes(uri, 0L)
            ?: return GeminiClient.Result.Err(
                "Gagal mengambil frame pertama video referensi."
            )
        val photoBytes = downscaleImage(photo)
            ?: return GeminiClient.Result.Err("Gagal membaca foto karakter.")
        return GeminiClient.analyzeImages(
            model, key,
            listOf("image/jpeg" to firstFrame, "image/jpeg" to photoBytes),
            promptFraming()
        )
    }

    private fun doEnhancePrompt(key: String, model: String): GeminiClient.Result {
        val uri = refVideoUri
            ?: return GeminiClient.Result.Err("Video referensi belum dipilih.")
        return GeminiClient.analyzeVideos(
            this, model, key, listOf(uri), promptEnhance()
        )
    }

    // ================= v2.1: MODE OTOMATIS =================

    /** Satu tap: Cek Referensi → Samakan Framing → Enhance → Export Frame. */
    private fun runAuto() {
        if (busy) {
            Toast.makeText(this, "Masih memproses, tunggu sebentar.", Toast.LENGTH_SHORT).show()
            return
        }
        val key = Store.get(this, Store.KEY_API_KEY).ifEmpty {
            etApiKey.text.toString().trim()
        }
        val missing = ArrayList<String>()
        if (key.isEmpty()) missing.add("API key Gemini — isi di Pengaturan Gemini (bagian 2)")
        if (refVideoUri == null) missing.add("Video referensi — pilih di Form (bagian 3)")
        if (photoUri == null) missing.add("Foto karakter — pilih di Toolkit (bagian 4)")
        if (etLyrics.text.toString().trim().isEmpty()) missing.add("Lirik — tulis di Form (bagian 3)")
        autoCard.visibility = View.VISIBLE
        autoResultCard.visibility = View.GONE
        if (missing.isNotEmpty()) {
            tvAutoStatus.text = "Belum bisa proses otomatis, masih kurang:\n" +
                missing.joinToString("\n") { "• $it" }
            tvAutoStatus.setTextColor(COLOR_ERR)
            Toast.makeText(
                this, "Lengkapi dulu: ${missing.size} hal.", Toast.LENGTH_LONG
            ).show()
            return
        }
        val model = Store.get(this, Store.KEY_MODEL, GeminiClient.DEFAULT_MODEL)
            .ifEmpty { GeminiClient.DEFAULT_MODEL }
        busy = true
        for (i in autoStepNames.indices) setAutoStep(i, 0)
        tvAutoStatus.text = "Memulai proses otomatis…"
        tvAutoStatus.setTextColor(COLOR_DIM)
        Thread {
            // Langkah 1 — Cek Referensi
            setAutoStep(0, 1)
            val r1 = doCheckReference(key, model)
            if (r1 is GeminiClient.Result.Err) {
                autoFail(0, r1.message)
                return@Thread
            }
            val checkText = (r1 as GeminiClient.Result.Ok).text
            Store.put(this, Store.KEY_RES_CHECK, checkText)
            setAutoStep(0, 2)
            // Langkah 2 — Samakan Framing
            setAutoStep(1, 1)
            val r2 = doCheckFraming(key, model)
            if (r2 is GeminiClient.Result.Err) {
                autoFail(1, r2.message)
                return@Thread
            }
            val frameText = (r2 as GeminiClient.Result.Ok).text
            Store.put(this, Store.KEY_RES_FRAME, frameText)
            setAutoStep(1, 2)
            // Langkah 3 — Enhance Prompt
            setAutoStep(2, 1)
            val r3 = doEnhancePrompt(key, model)
            if (r3 is GeminiClient.Result.Err) {
                autoFail(2, r3.message)
                return@Thread
            }
            val promptText = (r3 as GeminiClient.Result.Ok).text
            autoPrompt = promptText
            lastPrompt = promptText
            Store.put(this, Store.KEY_RES_ENHANCE, promptText)
            Store.put(this, Store.KEY_LAST_PROMPT, promptText)
            runOnUiThread { tvOutput.text = promptText }
            setAutoStep(2, 2)
            // Langkah 4 — Export Frame
            setAutoStep(3, 1)
            val uri = refVideoUri
            if (uri == null) {
                autoFail(3, "Video referensi hilang.")
                return@Thread
            }
            val exp = doExportFrames(uri)
            autoFirstFile = exp.first
            autoLastFile = exp.last
            if (exp.first == null && exp.last == null) {
                autoFail(3, "Gagal mengambil frame dari video referensi.")
                return@Thread
            }
            setAutoStep(3, 2)
            // Selesai — tampilkan hasil akhir
            val summary = buildAutoSummary(checkText, frameText, exp)
            Store.put(this, Store.KEY_AUTO_SUMMARY, summary)
            runOnUiThread {
                busy = false
                tvAutoStatus.text = "Selesai — prompt + frame siap dipakai ke Flow/Veo."
                tvAutoStatus.setTextColor(COLOR_OK)
                tvAutoSummary.text = summary
                tvAutoPrompt.text = promptText
                tvAutoFrames.text = exp.message
                loadFrameThumbs()
                autoResultCard.visibility = View.VISIBLE
                Toast.makeText(this, "Proses otomatis selesai.", Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    /** Berhenti di langkah yang gagal: tandai, beri pesan jelas, jangan lanjut. */
    private fun autoFail(step: Int, msg: String) {
        setAutoStep(step, 3)
        runOnUiThread {
            busy = false
            tvAutoStatus.text = "Berhenti di langkah ${step + 1} " +
                "(${autoStepNames[step]}): $msg\n" +
                "Perbaiki dulu, lalu tekan PROSES OTOMATIS lagi."
            tvAutoStatus.setTextColor(COLOR_ERR)
            Toast.makeText(
                this, "Gagal di langkah ${step + 1}.", Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun setAutoStep(i: Int, state: Int) {
        runOnUiThread {
            if (i !in autoStepViews.indices) return@runOnUiThread
            val tv = autoStepViews[i]
            when (state) {
                1 -> {
                    tv.text = "…  ${autoStepNames[i]} — Proses…"
                    tv.setTextColor(COLOR_ACCENT)
                }
                2 -> {
                    tv.text = "✓  ${autoStepNames[i]} — Selesai"
                    tv.setTextColor(COLOR_OK)
                }
                3 -> {
                    tv.text = "✗  ${autoStepNames[i]} — Gagal"
                    tv.setTextColor(COLOR_ERR)
                }
                else -> {
                    tv.text = "○  ${autoStepNames[i]} — Menunggu"
                    tv.setTextColor(COLOR_DIM)
                }
            }
        }
    }

    private fun verdictCheck(text: String): String {
        return when {
            text.contains("PERLU DIPERBAIKI") -> "Perlu diperbaiki — baca detail Cek Referensi"
            text.contains("BERSIH") -> "Bersih — siap dipakai motion control"
            else -> "Lihat detail Cek Referensi"
        }
    }

    private fun verdictFrame(text: String): String {
        return when {
            text.contains("TIDAK COCOK") -> "Tidak cocok — baca saran Samakan Framing"
            text.contains("COCOK") -> "Cocok"
            else -> "Lihat detail Samakan Framing"
        }
    }

    private fun buildAutoSummary(
        checkText: String, frameText: String, exp: FrameExport
    ): String {
        val sb = StringBuilder()
        sb.append("Video referensi: ${verdictCheck(checkText)}\n")
        sb.append("Framing foto: ${verdictFrame(frameText)}\n")
        sb.append("Prompt: sudah dibuat Gemini (lihat di bawah).\n")
        sb.append(
            if (exp.first != null && exp.last != null) {
                "Frame: first & last berhasil diekstrak."
            } else {
                "Frame: hanya sebagian berhasil — ${exp.message}"
            }
        )
        return sb.toString()
    }

    /** Tampilkan thumbnail first & last frame di kartu hasil. */
    private fun loadFrameThumbs() {
        fun load(file: File?, iv: ImageView) {
            if (file == null || !file.exists()) {
                iv.setImageDrawable(null)
                return
            }
            try {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bmp = BitmapFactory.decodeFile(file.absolutePath, opts)
                iv.setImageBitmap(bmp)
            } catch (e: Exception) {
                iv.setImageDrawable(null)
            }
        }
        load(autoFirstFile, ivFrameFirst)
        load(autoLastFile, ivFrameLast)
    }

    /** Bagikan kedua frame via ContentProvider lokal (tanpa izin storage). */
    private fun shareFrames() {
        val uris = ArrayList<Uri>()
        autoFirstFile?.let {
            uris.add(Uri.parse("content://com.muse.videoprompt.frames/${it.name}"))
        }
        autoLastFile?.let {
            uris.add(Uri.parse("content://com.muse.videoprompt.frames/${it.name}"))
        }
        if (uris.isEmpty()) {
            Toast.makeText(this, "Belum ada frame untuk dibagikan.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/png"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_TEXT, "Frame first & last — Video Prompt Maker")
        }
        startActivity(Intent.createChooser(intent, "Bagikan frame"))
    }

    // ================= Frame video (MediaMetadataRetriever, tanpa ffmpeg) =================

    private data class FrameExport(
        val first: File?, val last: File?, val message: String
    )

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

    /** Ekstrak first + last frame ke file PNG di folder app (sinkron, dipakai manual + otomatis). */
    private fun doExportFrames(uri: Uri): FrameExport {
        return try {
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
            var firstFile: File? = null
            var lastFile: File? = null
            val msg = StringBuilder()
            if (first != null) {
                val f = File(dir, "first_frame.png")
                FileOutputStream(f).use {
                    first.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                firstFile = f
                msg.append("First frame: ${f.absolutePath}\n")
            } else {
                msg.append("First frame: GAGAL diambil.\n")
            }
            if (last != null) {
                val f = File(dir, "last_frame.png")
                FileOutputStream(f).use {
                    last.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
                lastFile = f
                msg.append("Last frame: ${f.absolutePath}\n")
            } else {
                msg.append("Last frame: GAGAL diambil.\n")
            }
            msg.append("Pakai kedua file ini di mode Frames (first + last frame) " +
                "di Flow/Veo, lalu tempel prompt dari SALIN PROMPT.")
            FrameExport(firstFile, lastFile, msg.toString())
        } catch (e: Exception) {
            FrameExport(null, null, "Ekstrak frame gagal: ${e.message}")
        }
    }

    /** Tombol manual D: ekstrak frame di thread latar. */
    private fun exportFrames(uri: Uri) {
        Thread {
            val exp = doExportFrames(uri)
            runOnUiThread { tvFrames.text = exp.message }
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
