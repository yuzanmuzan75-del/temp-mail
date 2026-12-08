// Temp Mail v1.1 — app module.
// API publik gratis 1secmail (utama), TempMail.plus, mail.tm (cadangan),
// tanpa API key. Tanpa library jaringan tambahan: HttpURLConnection +
// org.json (bawaan Android). Tanpa iklan, tanpa tracker, tanpa root.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.muse.tempmail"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.muse.tempmail"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
}
