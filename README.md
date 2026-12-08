# Temp Mail — buatan sendiri (v1.1)

Aplikasi Temp Mail gratis, tanpa iklan, tanpa tracker, tanpa akun, tanpa
premium lock. Dibangun dari API publik gratis **1secmail** (utama),
**TempMail.plus**, dan **mail.tm** (cadangan) — tanpa API key.

## Fitur v1.1

- Pilih PROVIDER: 1secmail (domain paling banyak, ±15-25), TempMail.plus
  (9 domain, termasuk any.pink), mail.tm (cadangan, 1 domain aktif)
- Pilih DOMAIN dari dropdown — semua domain provider ditampilkan, bukan acak saja
- Buat alamat temp mail baru, tampil besar + tombol SALIN
- SANDI acak 12 karakter tiap alamat (huruf besar + kecil + angka + simbol),
  tampil bersama alamatnya, tombol SALIN ALAMAT dan SALIN SANDI terpisah.
  Untuk 1secmail / TempMail.plus sandi ini BUKAN sandi server (provider itu
  tidak pakai sandi) — pakai saat daftar di situs lain. Untuk mail.tm, sandi
  ini adalah sandi akun mail.tm-nya.
- Inbox: daftar email masuk, auto-refresh tiap 10 detik + tombol Refresh, buka isi email (teks / HTML sederhana), tandai sudah dibaca
- Pemberitahuan email baru: banner di dalam app (pengirim + subjek, ketuk untuk buka) + notifikasi sistem Android (izin POST_NOTIFICATIONS diminta saat pertama buka)
- Email baru ditandai "🆕 BARU" di daftar, dan jumlah belum dibaca dihitung di atas inbox
- Simpan beberapa alamat, ketuk untuk ganti antar alamat, hapus alamat
- Pesan error ramah — tidak pernah menampilkan JSON mentah
- Peringatan di app: inbox temp mail itu publik — jangan dipakai untuk bank / akun utama / OTP sensitif

## Jujur soal domain

- @gmail.com TIDAK BISA jadi domain temp mail — hanya Google yang bisa
  membuat alamat @gmail.com.
- Domain .fun / .my.id tidak tersedia di provider gratis yang terverifikasi.
  Temp mail hanya bisa memakai domain yang dimiliki provider-nya.
- Yang paling mudah diingat di v1.1: 1secmail.com / .net / .org, any.pink,
  mailto.plus, dan nama pendek .com (wwjmp.com, xojxe.com, yoggm.com).

## Bukan

Ini BUKAN edit dari APK komersial Temp Mail. APK komersial (com.tempmail
v4.09) tidak diutak-atik — fitur berbayarnya dibiarkan apa adanya.
Aplikasi ini ditulis baru dari nol.

## Build

GitHub Actions (`.github/workflows/android.yml`), gratis:
AGP 8.9.1, Gradle 8.11.1, Kotlin 2.0.21, JDK 17, compileSdk/targetSdk 36,
minSdk 26. Package `com.muse.tempmail` v0.1.1.

## Alternatif (belum dipakai)

Cloudflare temp mail (dreamhunter2333/cloudflare_temp_email) — butuh
domain + Workers sendiri.
