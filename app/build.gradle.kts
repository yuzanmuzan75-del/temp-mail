// Temp Mail v1.3 — app module. (v1.3: inbox kosong diperbaiki — provider
// utama jadi TempMail.plus yang terbukti hidup, 1secmail diturunkan karena
// tidak merespons; token mail.tm di-refresh saat 401; status "Terakhir
// dicek" + tombol TES INBOX.)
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
        versionCode = 4
        versionName = "0.1.3"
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
