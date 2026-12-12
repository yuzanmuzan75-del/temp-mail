// Temp Mail v1.7 — BERSIH, hanya Domain Sendiri (Cloudflare Worker + D1
// milik pengguna). Semua provider/domain publik lama dihapus total.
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
        versionCode = 8
        versionName = "0.1.7"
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
