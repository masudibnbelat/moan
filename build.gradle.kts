// Location: build.gradle.kts (project root)
// AGP 9.1 FIX (2026-11-27): the kotlin-android plugin line is
// REMOVED here too. AGP 9.0+ ships built-in Kotlin (KGP 2.2.10)
// and registers the 'kotlin' extension itself — declaring the
// plugin anywhere, even with apply false, breaks the build.
// Only the Compose compiler plugin version stays declared.
plugins {
    id("com.android.application") version "9.1.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}
