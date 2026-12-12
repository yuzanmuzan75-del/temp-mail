// Temp Mail v1.6 — app module. (v1.6: mode Domain Sendiri Cloudflare
// yang awet — OwnDomainLogic.kt; provider publik lama tetap ada.)
// Temp Mail v1.5 — app module. (v1.4: cepat + responsif + OTP — provider
// utama TETAP TempMail.plus yang terbukti hidup; auto-refresh 5 detik;
// OTP diekstrak otomatis saat buka email + tombol SALIN KODE.
// TempMail.tw TIDAK dipakai — API-nya minta key berbayar.)
// API publik gratis TempMail.plus (utama), 1secmail, mail.tm (cadangan),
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
        versionCode = 7
        versionName = "0.1.6"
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
