# Flow Motion v2.3 (dulu "Video Prompt Maker")

Aplikasi Android on-phone untuk membuat prompt video AI motion control
(tari/gerakan) untuk Flow / Veo 3.1. Pemakaian pribadi user saja sebagai
bahan riset/pembelajaran. HP user: Galaxy A50, Android 11 / API 30, tidak
ada PC. Package tetap `com.muse.videoprompt` supaya tetap satu aplikasi
yang sama dengan versi lama.

## Yang baru di v2.3 (0.2.3) — perbaikan node 1, SILENT, tanpa menu manual, ganti nama

- **PERBAIKAN BUG ASLI node 1 (penyebab gagal pada video 4 detik)**:
  `waitForActive` di `GeminiClient.kt` membaca status pemrosesan dari
  `{"file": {"state": ...}}` — tapi respons GET `files/{name}` dari
  Files API mengembalikan objek File LANGSUNG (`state` di level atas),
  bukan dibungkus `{"file": ...}` seperti respons upload. Akibatnya
  `state` selalu `""`, status ACTIVE tidak pernah terlihat, dan node 1
  SELALU timeout — video berapa pun durasinya. v2.3 membaca `state`
  dari level atas dulu (fallback ke bentuk bersarang), mengembalikan
  URI lengkap file saat ACTIVE, dan pesan timeout kini menyebut status
  terakhir + kode HTTP terakhir supaya bisa didiagnosis dari HP.
  **Bug kedua di jalur yang sama**: `fileData.fileUri` di
  `generateContent` dulu diisi nama `"files/xxx"`; dokumentasi Files
  API mewajibkan URI lengkap file — sekarang memakai URI lengkap.
- **Timeout pemrosesan video Gemini dinaikkan besar**: dari maks ~60
  detik (20x polling @3 detik) menjadi maks ~6 menit — polling tiap
  5 detik, maks 36x (3 menit) per percobaan, maks 2 percobaan
  terhadap file YANG SAMA (tanpa upload ulang). Alasan: video
  referensi sampai 30 detik sering butuh >60 detik diproses Gemini,
  apalagi file besar / koneksi lambat.
- **Retry otomatis**: error jaringan sesaat saat cek status
  ditoleransi (maks 3x berturut-turut) sebelum dinyatakan gagal;
  error auth (400/401/403) langsung gagal — retry tidak ada gunanya.
- **Status "masih memproses"**: selama menunggu Gemini, langkah yang
  berjalan menampilkan "Gemini masih memproses video… (N dtk)" —
  bukan gagal. Berlaku di node 1 (Cek Referensi), node 3 (Enhance
  Prompt), dan node 6 (Cek Miss).
- **Validasi awal sebelum node 1**: durasi video referensi dicek
  (MediaMetadataRetriever) dan ukuran file dicek (ContentResolver).
  Batas acuan workflow Salman (MOTION-SIMPLE-V2): maks 30 detik,
  file maks 100 MB. Kalau melebihi, proses berhenti SEBELUM node 1
  dengan pesan jelas ("Video X detik — potong dulu ke ≤30 detik…"),
  bukan gagal timeout tanpa penjelasan. Kalau durasi/ukuran tidak
  bisa dibaca, tidak diblokir — node 1 tetap mencoba.
- **Pesan error diperbaiki**: "tekan PROSES OTOMATIS lagi" → "tekan
  GENERATE lagi" (tombol utama di layar adalah GENERATE). Pesan
  timeout menyebut penyebab + yang harus dilakukan user (coba lagi /
  video lebih pendek / cek koneksi).
- **SILENT OUTPUT (jalur Flow)**: prompt Enhance Prompt sekarang
  mewajibkan video hasil TANPA SUARA — "SILENT OUTPUT — no audio, no
  music, no dialogue". Lagu ditambah belakangan di editing supaya
  sinkron sempurna. Layar hasil juga mencatat video Flow tanpa suara.
  (Workflow ComfyUI user di RunningHub TIDAK diubah — tetap pakai
  audio asli.)
- **TIDAK ADA lagi menu/tools manual**: tombol MENU besar, 5 tools
  manual Genjutsu-recipe, form manual v1, dan input lirik manual
  DIHAPUS. Layar utama hanya Upload Foto, Upload Video, GENERATE
  (6 node otomatis). Pengaturan API key Gemini tetap ada di balik ikon
  ⚙ PENGATURAN di atas layar (dengan Tes Koneksi). Lirik tidak dipakai
  di alur otomatis — GENERATE tidak gagal karena lirik kosong.
- **Ganti nama jadi "Flow Motion"**: label aplikasi di HP dan judul di
  dalam app berubah dari "Video Prompt Maker" menjadi "Flow Motion".
  Package name tetap `com.muse.videoprompt`, repo tetap sama.

## Yang baru di v2.2 (0.2.2)

- **Layar utama SIMPEL** — hanya: Upload Foto, Upload Video, tombol
  GENERATE (+ progres & hasil yang muncul setelah Generate). Semua
  tools lain (form manual v1, Settings, 5 tools manual, template)
  ada di balik tombol ☰ MENU (default tertutup).
- **GENERATE menjalankan 6 node berurutan tanpa dilewati**: (1) Cek
  Referensi · Deteksi Subjek Otomatis, (2) Samakan Framing ·
  Ingredients, (3) Enhance Prompt · Prompt Flow (+ Template Ganti
  Karakter), (4) Export Frame · Ingredients, (5) Buka Flow ·
  Ingredients to Video (Veo 3.1), (6) Cek Miss · Output 24fps (Veo).
  Tiap node tampil progresnya; kalau satu node gagal, proses BERHENTI
  dengan pesan perbaikan yang jelas — jangan lanjut diam-diam. Lirik
  opsional: tanpa lirik, prompt dibuat tanpa bagian lirik (isi lirik di
  Menu → Form & Lirik untuk video nyanyi).
- **Mode Flow In-App (WebView)** — Flow / Gemini terbuka di WebView
  dalam APK (pola NunoDrama di Moyejuluk): JavaScript + DOM storage +
  cookie dipertahankan (login Google tersimpan), file chooser untuk
  upload video/foto/frame. Tombol BUKA DI CHROME sebagai fallback
  kalau login Google diblokir di WebView. Tombol Situs Desktop untuk
  editor Flow yang desktop-oriented. App TIDAK mengklik/mengisi apa
  pun di halaman Google — upload frame + tekan Generate tetap manual
  oleh user. Generate pakai kredit Google AI Pro user di situs Google.
- **Prompt dengan aturan workflow eksplisit** — Enhance Prompt dan
  Template Ganti Karakter memuat: MOTION TIMELINE beat-by-beat dengan
  segmen waktu ([00:00–00:03] dst), CAMERA LOCK, FRAMING LOCK,
  larangan tambah/ubah gerakan. JUJUR: aturan ini membuat Gemini/Veo
  lebih teliti mengikuti gerakan, tapi TIDAK menjamin 1:1 seperti Wan
  Animate — Veo tetap mengimprovisasi gerakan di antara instruksi.
  TIDAK ada klaim "100% sama seperti Genjutsu" di app ini.
- **Workflow Salman → nama Flow** — aturan & prompt mengikuti
  workflow Motion Control Salman user (prompt positif kata-per-kata +
  daftar hindari anti color-drift, 720x1280). Nama node dipetakan ke
  fitur Flow: Deteksi Subjek Otomatis, Ingredients (maks 3 gambar
  referensi), Prompt Flow, Larangan (di dalam Prompt Flow), Ingredients
  to Video (Veo 3.1), Klip 8 detik + Extend, Output 24fps (Veo), Tier
  Quality/Fast/Lite, Audio asli dipertahankan (v2.2; di v2.3 diubah
  jadi SILENT — lihat di atas). Veo 3.1 mengisi peran
  yang sama dengan Wan 14B + SCAIL-2 di workflow ComfyUI (model dasar
  + motion transfer) — mesinnya tetap Veo. Node ComfyUI tidak berjalan
  di APK (butuh GPU).
- **Frame ke Downloads** — first & last frame juga disalin ke
  Downloads/VideoPromptMaker/ supaya mudah dipilih dari pemilih file
  WebView Flow.
- Checkbox "Buka Flow otomatis setelah proses" (default ON) di layar
  utama; kalau dimatikan, node 5 dilewati dan Flow tidak dibuka otomatis.

## Yang baru di v2.1 (0.2.1)

- **PROSES OTOMATIS (gratis)** — satu tombol besar di Toolkit:
  upload video referensi + foto karakter + tulis lirik, lalu satu tap
  menjalankan Cek Referensi → Samakan Framing → Enhance Prompt →
  Export Frame berurutan, dengan indikator progres tiap langkah
  (Menunggu → Proses → Selesai/Gagal). Berhenti di prompt + frame;
  generate video tetap di Flow/Veo di luar app. Kalau satu langkah
  gagal, proses BERHENTI dengan pesan jelas dan apa yang harus
  diperbaiki — tidak lanjut diam-diam. Semua hasil tersimpan lokal.
- **Layar hasil akhir** — ringkasan (video referensi bersih?,
  framing cocok?), prompt lengkap dalam kartu + tombol SALIN,
  thumbnail first & last frame dalam kartu + tombol BAGIKAN.
- **UI modern** — tema gelap Material 3, kartu-kartu membulat,
  tombol utama besar, tipografi bersih, warna aksen ungu konsisten.
  Tetap tanpa AndroidX/dependensi tambahan, tetap minSdk 28.
- Kelima tombol tools manual v2 tetap ada dan tetap berfungsi; mode
  otomatis hanya merangkai pemanggilan yang sama.

## Yang baru di v2 (0.2.0)

Aplikasi Android on-phone untuk membuat prompt video AI nyanyi/nari
dengan lip-sync. Pemakaian pribadi user saja sebagai bahan
riset/pembelajaran. HP user: Galaxy A50, Android 11 / API 30, tidak
ada PC.

## Yang baru di v2 (0.2.0)

- **Login Google (pemilih akun di HP)** — pilih akun Google yang sudah
  ada di HP lewat pemilih akun sistem. JUJUR: ini BUKAN SSO OAuth
  penuh. True Google Sign-In butuh OAuth client di Google Cloud
  Console yang harus user buat sendiri; app ini TIDAK meminta
  password/token Google apa pun. Nama akun hanya disimpan di HP.
- **Settings Gemini** — field API key gratis dari Google AI Studio
  (user yang buat dan masukkan sendiri) + nama model yang bisa diubah.
  Key hanya tersimpan di HP (SharedPreferences privat), tidak pernah
  ditulis di kode/repo/log. Tombol TES KONEKSI untuk memeriksa key +
  model.
- **Toolkit motion control (resep Genjutsu, mesin Gemini)** — semua
  hasil tersimpan di HP:
  - **A. Cek Referensi** — Gemini menganalisis video referensi:
    bersih/tidak (1 subjek, badan penuh terlihat, kamera stabil, ada
    cut atau tidak) + daftar gerakan dengan timestamp.
  - **B. Samakan Framing** — Gemini membandingkan foto karakter
    dengan frame pertama video referensi; verdict COCOK/TIDAK COCOK +
    saran perbaikan.
  - **C. Enhance Prompt** — Gemini membaca klip + konteks form lalu
    menulis prompt motion control 1:1 yang detail (badan, langkah
    tari, tangan, kepala, timing frame by frame; lip-sync per suku
    kata; lirik persis).
  - **D. Export Generate** — ekstrak first frame & last frame dari
    video referensi (MediaMetadataRetriever, tanpa ffmpeg) untuk
    dipakai di mode Frames (first + last frame) di Flow/Veo.
  - **E. Cek Miss** — Gemini membandingkan video hasil vs video
    referensi berdampingan; daftar miss dengan timestamp + prompt
    perbaikan tiap miss.
- Model default: **gemini-3.8-flash** (badge "Stable" di
  ai.google.dev/gemini-api/docs/models, diverifikasi 2026-12-09).
  Alternatif: gemini-4-hydrogen, gemini-3.6-flash. Model preview
  Veo 3.1 (veo-*-generate-preview) SUDAH TUTUP 22 Okt 2026 dan TIDAK
  dipakai. App ini TIDAK generate video — generate tetap di Flow/Veo
  di luar app.

## Yang harus user lakukan sendiri

1. Buat API key Gemini gratis di Google AI Studio
   (aistudio.google.com → Get API key), lalu masukkan di ⚙ PENGATURAN
   dalam app dan tekan SIMPAN PENGATURAN.
2. Pilih akun Google di app (pemilih akun sistem).
3. Untuk generate video: tekan GENERATE — prompt tersalin otomatis
   dan Flow terbuka di dalam APK; tempel prompt, upload frame dari
   Downloads/VideoPromptMaker, tekan Generate di Flow.

## JUJUR — apa yang app ini lakukan dan TIDAK lakukan

- App ini HANYA membuat **teks prompt** (Bahasa Inggris + Bahasa
  Indonesia) yang bisa disalin lalu ditempel ke Kling / Veo 3 / Wan /
  Runway / Seedance.
- App ini **TIDAK menghasilkan video** dan **TIDAK melakukan lip-sync
  sendiri**. AI video generation untuk akun user di negara/region ini
  persisten tidak tersedia (403).
- Tidak ada analisis video otomatis (butuh Gemini API/GPU — itu v2).

## Alur v1 (jujur) — DIHAPUS di v2.3, hanya riwayat

> Form manual v1, 5 tools manual, dan menu manual DIHAPUS di v2.3.
> Bagian di bawah ini hanya riwayat cara kerja v1–v2.2.

Pilih video referensi → isi penyanyi/lirik/gerakan → BUAT PROMPT →
SALIN PROMPT. Tombol "PILIH VIDEO REFERENSI" hanya mencatat nama file
+ durasi video (MediaMetadataRetriever, tanpa upload, tanpa analisis
AI) sebagai label referensi. Gerakan ditulis manual di kolom
"Gerakan di video itu (tulis yang kamu lihat)" — analisis video
otomatis butuh kunci Gemini / PC, itu v2.

- Form: jumlah orang (1/2), penyanyi (Pria/Wanita/Duet), bahasa lagu
  (Hindi/Indonesia/Inggris), lirik (teks bebas), gerakan badan/tari,
  pakaian/setting, durasi, rasio (9:16 default, 16:9, 1:1), model
  target (Kling, Veo 3, Wan, Runway, Seedance), gaya kamera.
- **Motion Control: 1:1 (salin gerakan persis)** — default. Kolom
  "Gerakan yang harus disalin 1:1" (teks bebas). Prompt menegaskan
  recreation 1:1 dari video referensi: gerakan badan, pose, arah
  kepala, gerakan tangan, langkah tari dan timing sama persis
  frame-by-frame; kamera, sudut, jarak dan tempo juga sama persis;
  lip-sync sinkron 1:1 dengan lirik/audio; tidak boleh ada gerakan
  tambahan, tidak boleh ubah koreografi, tidak boleh ubah siapa yang
  menyanyi.
- Prompt Bahasa Inggris menegaskan siapa yang menyanyi (misal
  "the male singer sings exactly these lyrics"), lirik dikutip persis
  di dalam tanda kutip, bibir sinkron suku kata demi suku kata,
  plus negative prompt (no extra fingers, no distorted face,
  no lip mismatch, no wrong singer, no changed choreography,
  no extra motion).
- Tombol SALIN PROMPT dan template siap pakai:
  "Duet India — pria menyanyi" (2 orang, lagu Hindi, pria menyanyi).

## Toolchain

Kotlin, minSdk 28, targetSdk 36, compileSdk 36, AGP 8.9.1,
Gradle 8.11.1, Kotlin 2.0.21, JDK 17 — sama seperti APK Inspector
v1/v2 yang sudah terbukti jalan. Tanpa AndroidX, tanpa iklan, tanpa
root. 1 permission: INTERNET (hanya untuk panggilan Gemini API;
app butuh internet untuk GENERATE — tidak ada lagi jalur offline
di v2.3).

## Build

GitHub Actions gratis (`.github/workflows/android.yml`):
checkout, JDK 17, sdkmanager platform-tools + platforms;android-36 +
build-tools;36.0.0, setup-gradle 8.11.1, `gradle assembleDebug`,
verifikasi aapt2 + apksigner + SHA256, upload artifact
`video-prompt-maker-debug`.

## Riset (belum diuji)

- video-to-prompt: imooooc/video-to-prompt (MIT, Gemini API, prompt
  time-coded untuk Veo/Sora/Seedance/Kling/Runway)
- video-director: uniqaiapp/video-director (MIT, Kling 3.0, Veo 3,
  Wan, Seedance, Runway)
- video-to-superprompt: MengTo/Skills
- Lip-sync (butuh GPU/PC, BUKAN di HP): SadTalker
  OpenTalker/SadTalker, Wav2Lip Rudrabha/Wav2Lip, MuseTalk
  TMElyralab/MuseTalk (MIT), LatentSync bytedance/LatentSync
