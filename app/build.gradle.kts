// Temp Mail v1 — app module.
// API publik gratis mail.tm (https://api.mail.tm), tanpa API key.
// Tanpa library jaringan tambahan: HttpURLConnection + org.json
// (bawaan Android). Tanpa iklan, tanpa tracker, tanpa root.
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
        versionCode = 1
        versionName = "0.1.0"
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
