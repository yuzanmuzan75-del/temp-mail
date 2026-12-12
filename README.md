# Temp Mail — buatan sendiri (v1.6)

Aplikasi Temp Mail gratis, tanpa iklan, tanpa tracker, tanpa akun, tanpa
premium lock. Dibangun dari API publik gratis **TempMail.plus** (utama),
**1secmail**, dan **mail.tm** (cadangan) — tanpa API key. Sejak v1.6 ada
mode **Domain Sendiri** yang awet (backend Cloudflare milik pengguna).

## Fitur v1.6 — mode Domain Sendiri (awet)

- Provider baru **Domain Sendiri — AWET**: alamat di domain milik
  pengguna sendiri (misal subdomain gratis `nama.eu.org`, atau `.my.id`)
  dengan backend `dreamhunter2333/cloudflare_temp_email` (Cloudflare
  Worker + D1) milik pengguna. Berbeda dengan provider publik yang
  alamat/inbox-nya dibatasi waktu, alamat Domain Sendiri tersimpan di HP
  beserta tokennya dan bisa dibuka lagi sesudah APK ditutup, selama
  domain + Worker + D1 pengguna masih aktif.
- Di kartu **DOMAIN SENDIRI**, pengguna mengisi **Worker URL** (HTTPS
  wajib; HTTP hanya localhost untuk tes) dan **domain**, lalu menekan
  **TES KONEKSI** (`GET /open_api/settings`). APK memeriksa domain
  terdaftar di Worker, pembuatan alamat aktif, dan Turnstile/PASSWORDS
  mati — dengan pesan perbaikan yang jelas kalau belum siap.
- Buat alamat lewat `POST /api/new_address`, inbox auto-refresh lewat
  `GET /api/parsed_mails` (Bearer JWT alamat), buka email
  `GET /api/parsed_mail/{id}`, hapus alamat `DELETE /api/delete_address`.
  Endpoint dibuktikan dari kode sumber repo resmi; logika validasi ada di
  `OwnDomainLogic.kt` dan di-unit-test (25 kasus).
- **Tanpa secret di APK:** tidak ada admin password/API token/JWT_SECRET
  yang ditanam atau diminta. Yang diisi pengguna hanya Worker URL publik
  dan domainnya. Panduan setup: `cloudflare-deploy/LANGKAH-SETUP.md` di
  workspace proyek (EU.org gratis + Cloudflare).
- Provider publik lama tetap ada sebagai pilihan cadangan.

## Fitur v1.5 — diagnosa inbox kosong

- **Baris "Dicek:" di atas inbox** menunjukkan provider + alamat yang
  sedang dicek (misal `Dicek: TempMail.plus • mawar123@fextemp.com`) dan
  hasil cek terakhir. Kalau server merespons tapi 0 email, baris itu
  menampilkan petunjuk: kirim ulang dari Gmail, cek folder Terkirim di
  Gmail, pastikan alamat persis, coba domain mailto.plus.
- **Perbaikan bug migrasi v1.3 (terbukti di kode):** migrasi hanya mengganti
  provider global, tapi alamat lama @1secmail.com tetap dicek ke server
  1secmail yang mati. Sekarang alamat 1secmail lama ditandai
  "⚠ 1secmail" di daftar alamat, dan inbox kosong untuk alamat itu
  menyarankan buat alamat baru di TempMail.plus.
- **Domain TempMail.plus diperbaiki:** `chitthi.in` dihapus (MX-nya
  mx.chitthi.in, bukan TempMail.plus — alamat @chitthi.in tidak akan
  pernah menerima email), diganti `fex.in` (ada di situs tempmail.plus).
- **Respons result:false TempMail.plus** (mailbox diproteksi PIN / diminta
  verifikasi robot, err 1021/1022) sekarang ditampilkan sebagai error,
  bukan diam-diam 0 email.

## Fitur v1.4 — cepat, responsif, OTP

- **Provider utama tetap TempMail.plus** (terbukti hidup di v1.3).
  TempMail.tw TIDAK dipakai — API-nya minta key berbayar (dicek langsung).
- **Lebih cepat + responsif:** auto-refresh inbox tiap **5 detik** (dari
  10 detik), timeout HTTP 10 detik supaya gagal cepat, refresh yang
  sedang jalan tidak ditumpuk, semua network di thread latar (UI tidak
  pernah beku).
- **OTP otomatis:** saat buka email, kode OTP (4-8 digit, diutamakan yang
  dekat kata code/kode/OTP/verification) diekstrak dan ditampilkan BESAR
  di atas isi email dengan tombol **SALIN KODE**. Di daftar inbox, kode
  dari subjek juga ditampilkan. Diuji dengan 9 contoh isi email
  (teks biasa + HTML): 9/9 lolos, termasuk tidak salah mengira harga
  "total 150000" sebagai OTP.

## Fitur v1.3 — inbox kosong diperbaiki

Bukti: user kirim email dari Gmail sendiri ke alamat temp mail, inbox
TETAP kosong. Uji langsung: **1secmail (provider default v1.1/v1.2) tidak
merespons** — TLS tersambung lalu server menutup dengan empty reply
(HTTP 000, berulang). TempMail.plus dan mail.tm terbukti hidup.

- **Provider utama jadi TempMail.plus** (terbukti hidup: list + read
  mengembalikan email asli yang masuk hari itu). 1secmail diturunkan
  jadi pilihan kedua; pengguna lama 1secmail dipindah otomatis ke
  TempMail.plus saat pertama buka v1.3 (alamat lama tetap tersimpan).
- **Status "Terakhir dicek" di atas inbox:** jam + jumlah email, atau
  GAGAL + pesan error + HTTP code — kegagalan tidak lagi diam-diam.
- **Tombol TES INBOX:** cek paksa + laporkan provider, alamat, HTTP
  code, dan jumlah email.
- **Token mail.tm di-refresh otomatis** saat GET /messages 401 (dulu:
  token kedaluwarsa = inbox kosong selamanya).
- Guard parse 1secmail: balasan kosong / bukan JSON dilaporkan sebagai
  "server tidak merespons", bukan inbox kosong.

## Fitur v1.2

- **Nama alamat bisa diedit (v1.2):** ketik nama sendiri di kolom "Nama alamat" (misal `budi123`), alamat jadinya `budi123@domain-yang-dipilih`. Hanya huruf/angka/titik/underscore/dash, otomatis huruf kecil. Kosong = nama acak seperti sebelumnya. Tombol "ACAK NAMA" untuk nama acak. Kalau nama sudah dipakai orang lain, app menampilkan "Nama sudah dipakai, coba nama lain" (mail.tm: error 422/409 dari server; 1secmail/TempMail.plus: inbox nama itu sudah berisi email).

## Fitur v1.1

- Pilih PROVIDER: TempMail.plus (utama, terbukti hidup), 1secmail
  (domain paling banyak, ±15-25, tapi sering tidak merespons), mail.tm
  (cadangan, 1 domain aktif)
- Pilih DOMAIN dari dropdown — semua domain provider ditampilkan, bukan acak saja
- Buat alamat temp mail baru, tampil besar + tombol SALIN
- SANDI acak 12 karakter tiap alamat (huruf besar + kecil + angka + simbol),
  tampil bersama alamatnya, tombol SALIN ALAMAT dan SALIN SANDI terpisah.
  Untuk 1secmail / TempMail.plus sandi ini BUKAN sandi server (provider itu
  tidak pakai sandi) — pakai saat daftar di situs lain. Untuk mail.tm, sandi
  ini adalah sandi akun mail.tm-nya.
- Inbox: daftar email masuk, auto-refresh tiap 5 detik + tombol Refresh, buka isi email (teks / HTML sederhana), tandai sudah dibaca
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
minSdk 26. Package `com.muse.tempmail` v0.1.4.

## Alternatif (belum dipakai)

Cloudflare temp mail (dreamhunter2333/cloudflare_temp_email) — butuh
domain + Workers sendiri.
