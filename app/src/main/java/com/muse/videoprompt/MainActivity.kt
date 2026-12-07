package com.muse.videoprompt

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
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

/**
 * Video Prompt Maker v1 — HANYA membuat teks prompt video AI nyanyi/nari.
 *
 * JUJUR: app ini TIDAK menghasilkan video dan TIDAK melakukan lip-sync
 * sendiri. AI video generation untuk akun user di negara/region ini
 * persisten tidak tersedia (403), jadi prompt yang dibuat di sini disalin
 * lalu ditempel ke Kling / Veo 3 / Wan / Runway / Seedance di luar app.
 * Tidak ada analisis video otomatis (butuh Gemini API/GPU — itu v2).
 * Tanpa internet, tanpa iklan, tanpa root. 1 layar + hasil.
 */
class MainActivity : Activity() {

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

    private var lastPrompt: String = ""
    private var refVideoName: String = ""
    private var refVideoDurationSec: Int = 0

    companion object {
        private const val REQ_VIDEO = 1001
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

        // Judul + disclaimer jujur.
        root.addView(TextView(this).apply {
            text = "Video Prompt Maker"
            textSize = 24f
            gravity = Gravity.CENTER
        })
        root.addView(TextView(this).apply {
            text = "App ini HANYA membuat teks prompt. App ini TIDAK " +
                "menghasilkan video dan TIDAK melakukan lip-sync sendiri. " +
                "Salin promptnya, lalu tempel ke Kling / Veo 3 / Wan / " +
                "Runway / Seedance. AI video generation untuk akun ini " +
                "di negara/region ini tidak tersedia (403). " +
                "v1: gerakan ditulis manual dari video yang kamu lihat. " +
                "Analisis video otomatis butuh kunci Gemini / PC — itu v2."
            textSize = 14f
            setPadding(0, 12, 0, 12)
        })

        root.addView(label("Video referensi (motion control 1:1)"))
        root.addView(button("PILIH VIDEO REFERENSI") {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "video/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(
                Intent.createChooser(intent, "Pilih video referensi"),
                REQ_VIDEO
            )
        })
        tvRefVideo = TextView(this).apply {
            text = "Belum ada video referensi dipilih. " +
                "v1 hanya mencatat nama file + durasi video, tanpa upload " +
                "dan tanpa analisis AI — gerakan ditulis manual di bawah."
            textSize = 14f
            setPadding(0, 8, 0, 8)
        }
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
                Toast.makeText(this, "Buat prompt dulu.", Toast.LENGTH_SHORT).show()
            } else {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("video prompt", lastPrompt))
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

        setContentView(scroll)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_VIDEO || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        // Hanya mencatat nama file + durasi (MediaMetadataRetriever),
        // tanpa upload dan tanpa analisis AI — itu v2 (butuh kunci Gemini / PC).
        var name = uri.lastPathSegment ?: "video referensi"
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
        refVideoName = name
        refVideoDurationSec = seconds
        tvRefVideo.text = if (seconds > 0) {
            "Video referensi: $name ($seconds detik). " +
                "Tulis gerakan yang kamu lihat di video itu di kolom gerakan 1:1."
        } else {
            "Video referensi: $name. " +
                "Tulis gerakan yang kamu lihat di video itu di kolom gerakan 1:1."
        }
    }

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

        // Siapa yang menyanyi — ditegaskan eksplisit, karena model AI video
        // sering salah menugaskan suara/bibir ke orang yang salah.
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
