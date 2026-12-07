# Video Prompt Maker v1

Aplikasi Android on-phone untuk membuat prompt video AI nyanyi/nari
dengan lip-sync. Pemakaian pribadi user saja sebagai bahan
riset/pembelajaran. HP user: Galaxy A50, Android 11 / API 30, tidak
ada PC.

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

Kotlin, minSdk 26, targetSdk 36, compileSdk 36, AGP 8.9.1,
Gradle 8.11.1, Kotlin 2.0.21, JDK 17 — sama seperti APK Inspector
v1/v2 yang sudah terbukti jalan. Tanpa AndroidX, tanpa internet,
tanpa iklan, tanpa root. 0 permission.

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
