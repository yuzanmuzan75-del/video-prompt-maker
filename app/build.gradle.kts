// Video Prompt Maker v2.3 — app module. Sengaja tanpa dependensi tambahan:
// hanya framework Android + Kotlin stdlib, supaya build paling minim gagal.
// Butuh internet HANYA untuk panggilan Gemini API (analisis toolkit).
// Tanpa iklan, tanpa root.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.muse.videoprompt"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.muse.videoprompt"
        minSdk = 28
        targetSdk = 36
        versionCode = 5
        versionName = "0.2.3"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        // Java 11, bukan 17: bytecode Java 17 membuat DEX 038 yang tidak
        // bisa dimuat Android 11 (Galaxy A50) — pelajaran BrandEmu v1.0.
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}
