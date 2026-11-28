// Location: app/build.gradle.kts
// AGP 9.1 FIX (2026-11-27): AGP 9.0+ has built-in Kotlin —
// do NOT apply org.jetbrains.kotlin.android here. That line
// was the build failure: "Cannot add extension with name
// 'kotlin', as there is an extension already registered".
// Keep only the Compose compiler plugin. kotlinOptions is
// also gone — JVM target now lives in kotlin.compilerOptions.
import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// RELEASE SIGNING (2026-11-29 fix43 — `skoll release 1.0.1`
// built OK but failed with "APK is NOT signed"): the release
// keystore lives outside the repo (~/.skoll/keystore/
// release.keystore); skoll writes its path + passwords into
// local.properties (gitignored) as releaseStoreFile /
// releaseStorePassword / releaseKeyAlias / releaseKeyPassword.
// This project was generated before the skoll template grew
// this block, so Gradle built the release APK UNSIGNED and
// skoll refused it. NOTE: do NOT use java.util.Properties()
// here — in a Gradle Kotlin DSL script `java` resolves to the
// Java plugin extension, so `java.util` fails with
// "Unresolved reference 'util'". Import the class and use the
// simple name.
val releaseKeystoreProps = Properties()
val localPropsFile = rootProject.file("local.properties")
if (localPropsFile.exists()) {
    releaseKeystoreProps.load(FileInputStream(localPropsFile))
}
val hasReleaseKey = listOf(
    "releaseStoreFile", "releaseStorePassword",
    "releaseKeyAlias", "releaseKeyPassword"
).all { releaseKeystoreProps.containsKey(it) }

android {
    namespace = "com.masud.moan"
    compileSdk = 36

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseKeystoreProps.getProperty("releaseStoreFile"))
                storePassword = releaseKeystoreProps.getProperty("releaseStorePassword")
                keyAlias = releaseKeystoreProps.getProperty("releaseKeyAlias")
                keyPassword = releaseKeystoreProps.getProperty("releaseKeyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "com.masud.moan"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.0.3"
    }

    buildTypes {
        release {
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
            // Smaller APK (2026-11-27, user: lightweight app):
            // R8 strips unused code + unused resources (the big
            // win is the unused icon / CameraX leftovers).
            // Debug stays unminified so skoll run stays fast.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    androidResources {
        // English-only UI: keep only the "en" locale from
        // the support libraries — smaller APK.
        localeFilters += "en"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // Nothing reads BuildConfig — skip generating it.
        buildConfig = false
    }
}

// Built-in Kotlin (AGP 9) still registers the kotlin extension,
// so compilerOptions works without the kotlin-android plugin.
kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")

    // Material Icons (extended) — Alarm, MusicNote, Videocam,
    // PowerSettingsNew, etc. live here, NOT in material3.
    // Without this line every Icons.Default.* above fails with
    // "Unresolved reference". BOM manages the version.
    implementation("androidx.compose.material:material-icons-extended")

    // NO CameraX: Spy + Camera Live use android.hardware
    // camera2 directly (framework), so all five camera-*
    // deps were dead weight in the APK. Removed 2026-11-27.
    // No Room/KSP needed: Clipboard uses plain SQLite.

    // OkHttp — relay client for Screen Share / Camera Live
    // (ScreenStreamService + CameraLiveService, okhttp3 + okio).
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
