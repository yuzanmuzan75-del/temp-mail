# Temp Mail — Domain Sendiri (v1.7 bersih)

Aplikasi Temp Mail gratis, tanpa iklan, tanpa tracker, tanpa premium
lock. **v1.7 bersih:** semua provider/domain publik lama dihapus total.
Satu-satunya alur adalah **Domain Sendiri** — alamat di domain milik
pengguna (misal `yuzanmuzan.my.id`) dengan backend
`dreamhunter2333/cloudflare_temp_email` (Cloudflare Worker + D1) milik
pengguna sendiri.

## Alur pakai (satu layar, Bahasa Indonesia)

1. **Domain Sendiri** — isi Worker URL (HTTPS wajib) + domain, tekan
   **TES KONEKSI** (`GET /open_api/settings`). APK memeriksa domain
   terdaftar di Worker, pembuatan alamat aktif, Turnstile/PASSWORDS
   mati, dengan pesan perbaikan yang jelas.
2. **Buat alamat** — nama sendiri atau acak (`POST /api/new_address`).
   Alamat + token + Worker URL tersimpan di HP per alamat, bisa dibuka
   lagi sesudah APK ditutup. Awet selama domain + Worker + D1 aktif.
3. **Alamat aktif** — salin alamat/sandi, ganti antar alamat tersimpan,
   hapus alamat (ikut terhapus di server, `DELETE /api/delete_address`).
4. **Inbox** — auto-refresh 5 detik (`GET /api/parsed_mails`, Bearer
   token alamat), buka email, kode OTP diekstrak otomatis + tombol
   **SALIN KODE**, notifikasi email baru.

Alamat lama dari provider publik (versi <= 1.6) dibersihkan dari
penyimpanan saat pertama membuka v1.7.

## Tanpa secret

Tidak ada admin password/API token/JWT_SECRET yang ditanam di APK atau
diminta dari pengguna. Yang diisi hanya Worker URL publik + domain.

## Build

GitHub Actions (`.github/workflows/android.yml`): AGP 8.9.1, Gradle
8.11.1, Kotlin 2.0.21, JDK 17, compileSdk/targetSdk 36, minSdk 26.
Package `com.muse.tempmail`, versionCode 8 / versionName 0.1.7.
