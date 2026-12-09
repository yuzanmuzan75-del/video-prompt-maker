# Video Prompt Maker v2.1

Aplikasi Android on-phone untuk membuat prompt video AI nyanyi/nari
dengan lip-sync. Pemakaian pribadi user saja sebagai bahan
riset/pembelajaran. HP user: Galaxy A50, Android 11 / API 30, tidak
ada PC.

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
   (aistudio.google.com → Get API key), lalu masukkan di Settings
   dalam app dan tekan SIMPAN PENGATURAN.
2. Pilih akun Google di app (pemilih akun sistem).
3. Untuk generate video: salin prompt + first/last frame, lalu pakai
   di Flow/Veo di luar app.

## JUJUR — apa yang app ini lakukan dan TIDAK lakukan

- App ini HANYA membuat **teks prompt** (Bahasa Inggris + Bahasa
  Indonesia) yang bisa disalin lalu ditempel ke Kling / Veo 3 / Wan /
  Runway / Seedance.
- App ini **TIDAK menghasilkan video** dan **TIDAK melakukan lip-sync
  sendiri**. AI video generation untuk akun user di negara/region ini
  persisten tidak tersedia (403).
- Tidak ada analisis video otomatis (butuh Gemini API/GPU — itu v2).

## Alur v1 (jujur)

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
form prompt manual v1 tetap bisa dipakai offline).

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
