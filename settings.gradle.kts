// Video Prompt Maker v1 — root build file.
// AGP 8.9.1 = minimum untuk compileSdk 36 (developer.android.com).
// Gradle 8.11.1, Kotlin 2.0.21, JDK 17. Tanpa AndroidX, tanpa iklan.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "video-prompt-maker"
include(":app")
