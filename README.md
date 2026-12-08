# Temp Mail — buatan sendiri (v1)

Aplikasi Temp Mail gratis, tanpa iklan, tanpa tracker, tanpa akun, tanpa
premium lock. Dibangun dari API publik gratis **mail.tm**
(https://api.mail.tm) — tanpa API key.

## Fitur v1

- Buat alamat temp mail baru (pilih domain dari `/domains`), tampil besar + tombol SALIN
- Inbox: daftar email masuk, auto-refresh tiap 10 detik + tombol Refresh, buka isi email (teks / HTML sederhana), tandai sudah dibaca
- Pemberitahuan email baru: banner di dalam app (pengirim + subjek + potongan isi, ketuk untuk buka) + notifikasi sistem Android (izin POST_NOTIFICATIONS diminta saat pertama buka) supaya muncul di bar notifikasi meski app tidak dibuka
- Email baru ditandai "🆕 BARU" di daftar, dan jumlah belum dibaca dihitung di atas inbox
- Simpan beberapa alamat, ketuk untuk ganti antar alamat, hapus alamat
- Peringatan di app: inbox temp mail itu publik — jangan dipakai untuk bank / akun utama / OTP sensitif

## Bukan

Ini BUKAN edit dari APK komersial Temp Mail. APK komersial (com.tempmail
v4.09) tidak diutak-atik — fitur berbayarnya dibiarkan apa adanya.
Aplikasi ini ditulis baru dari nol.

## Build

GitHub Actions (`.github/workflows/android.yml`), gratis:
AGP 8.9.1, Gradle 8.11.1, Kotlin 2.0.21, JDK 17, compileSdk/targetSdk 36,
minSdk 26. Package `com.muse.tempmail` v0.1.0.

## Alternatif (belum di v1)

Cloudflare temp mail (dreamhunter2333/cloudflare_temp_email) — butuh
domain + Cloudflare Workers sendiri, jadi tidak dipakai dulu.
