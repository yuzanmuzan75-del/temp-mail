package com.muse.tempmail

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Html
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.text.Editable
import android.text.TextWatcher
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

/**
 * Temp Mail v1.6 — buatan sendiri, 3 provider publik gratis tanpa API
 * key + mode Domain Sendiri (Cloudflare) yang AWET: alamat di domain
 * milik pengguna sendiri (misal nama.eu.org gratis / .my.id), backend
 * dreamhunter2333/cloudflare_temp_email (Worker + D1). Endpoint dan
 * bentuk respons dibuktikan dari kode sumber repo resmi — lihat
 * OwnDomainLogic.kt. JWT alamat dari /api/new_address tidak punya exp,
 * disimpan bersama alamat di HP; alamat bisa dibuka lagi sesudah APK
 * ditutup selama domain + Worker + D1 pengguna masih aktif. APK TIDAK
 * menanam secret/admin password/API token apa pun — pengguna hanya
 * mengisi Worker URL publik + domainnya sendiri.
 * v1.5 — diagnosa inbox kosong + perbaikan bug migrasi v1.3.
 * v1.5: DIAGNOSA inbox kosong + perbaikan bug migrasi v1.3 + daftar
 * domain TempMail.plus diperbaiki (chitthi.in dihapus, fex.in masuk).
 * v1.4: CEPAT + RESPONSIF + OTP. Provider UTAMA tetap TempMail.plus
 * (terbukti hidup di v1.3). JANGAN tambah TempMail.tw — API-nya minta
 * key berbayar (dicek langsung di riset v1.4, lihat progress-v14.md).
 * - Auto-refresh inbox 10 -> 5 detik; network di thread latar, tidak
 *   pernah blok UI; refresh yang sedang jalan tidak ditumpuk.
 * - OTP diekstrak otomatis saat buka email (regex angka 4-8 digit,
 *   diutamakan yang dekat kata code/kode/OTP/verification) dan
 *   ditampilkan BESAR + tombol SALIN KODE; di daftar inbox, kode dari
 *   subjek juga ditampilkan kalau ada.
 * - Timeout HTTP 20 -> 10 detik supaya gagal cepat, bukan beku.
 * v1.3: INBOX KOSONG diperbaiki. Bukti 2026-12-08: user kirim email dari
 * Gmail sendiri ke alamat temp mail, inbox TETAP kosong — jadi bukan situs
 * pendaftar yang memblokir. Hasil uji langsung dari VM:
 * - 1secmail (provider DEFAULT v1.1/v1.2) TIDAK MERESPONS: TLS tersambung
 *   lalu server menutup dengan empty reply (curl exit 52, HTTP 000,
 *   berulang; dengan UA Android juga sama). Laporan publik juga campur:
 *   ada yang dapat 526 / "down". Jadi inbox 1secmail bisa kosong selamanya
 *   meski email sudah sampai di server — app tidak bisa mengambilnya.
 *   v1.3: 1secmail DITURUNKAN dari default; pengguna lama 1secmail
 *   dipindah otomatis ke TempMail.plus saat pertama buka v1.3.
 * - TempMail.plus TERBUKTI HIDUP: GET /api/mails + read mengembalikan
 *   email asli yang masuk hari itu juga (2026-12-08). Jadi provider
 *   UTAMA di v1.3.
 * - mail.tm TERBUKTI HIDUP: POST /accounts 201 + POST /token + GET
 *   /messages 200 (mengembalikan `[]`, array mentah — sudah diparse).
 *   BUG v1.3 yang juga diperbaiki: token mail.tm TIDAK PERNAH di-refresh
 *   — kalau token kedaluwarsa, GET /messages 401 dan inbox kosong
 *   selamanya. v1.3: saat 401, login ulang lalu coba sekali lagi.
 * - v1.3 juga memperbaiki kegagalan DIAM-DIAM: auto-refresh (silent)
 *   dulu menelan semua error, user hanya melihat "Inbox kosong" tanpa
 *   tahu servernya tidak merespons. Sekarang ada status "Terakhir dicek"
 *   + tombol TES INBOX yang menampilkan HTTP code / pesan error.
 *
 * PROVIDER (dipilih di layar, TempMail.plus = utama sejak v1.3):
 * - TempMail.plus (https://tempmail.plus/api/) — UTAMA sejak v1.3.
 *   API publik tanpa key, TERVERIFIKASI HIDUP via curl 2026-12-08:
 *   GET /api/mails?email=... dan GET /api/mails/{id}?email=... keduanya
 *   HTTP 200 + JSON, dan mengembalikan email asli yang masuk hari itu.
 *   Tidak ada endpoint daftar domain, jadi daftar domainnya hardcode
 *   dari sumber publik (mailto.plus, fexpost.com, fexbox.org,
 *   mailbox.in.ua, rover.info, chitthi.in, fextemp.com, any.pink,
 *   merepost.com) — domain-domain itu tidak diverifikasi satu per satu
 *   MX-nya dari VM ini.
 * - 1secmail (https://www.1secmail.com/api/v1/) — DULU utama, sejak v1.3
 *   jadi pilihan kedua karena TIDAK MERESPONS dari VM ini (empty reply,
 *   HTTP 000, berulang) dan laporan publik campur (526 / down). Pool
 *   domain ±15-25; daftar cadangan hardcode dipakai kalau getDomainList
 *   gagal / kosong. Kalau di HP user 1secmail juga tidak merespons,
 *   inbox akan kosong — pindah ke TempMail.plus.
 * - mail.tm (https://api.mail.tm) — CADANGAN, 1 domain aktif saat dicek
 *   (euploading.com, 2026-12-08). BUG v1 DIPERBAIKI: GET /domains kadang
 *   mengembalikan JSONArray mentah, bukan object hydra — v1.1 mem-parse
 *   KEDUA bentuk itu. mail.tm butuh POST /accounts + POST /token, sandi
 *   acaknya adalah sandi akun mail.tm-nya. v1.3: token di-refresh otomatis
 *   saat GET /messages 401.
 *
 * JUJUR SOAL DOMAIN (jangan diklaim lain di app):
 * - @gmail.com TIDAK MUNGKIN jadi domain temp mail — hanya Google yang bisa
 *   membuat alamat @gmail.com (MX gmail.com menunjuk ke server Google).
 *   Yang bisa adalah alias Gmail user sendiri (plus/dot), itu bukan temp mail.
 * - .fun / .my.id: TIDAK ADA provider gratis terverifikasi yang punya domain
 *   itu. Temp mail hanya bisa memakai domain yang dimiliki provider-nya dan
 *   MX-nya diarahkan ke server provider itu. Dicek: mail.tm (1 domain),
 *   mail.gw (tidak merespons dari VM ini), GuerrillaMail (API-nya selalu
 *   memberi @guerrillamailblock.com — cuma 1 domain efektif).
 * - Domain 1secmail yang mudah diingat: 1secmail.com / .net / .org; sisanya
 *   nama pendek .com (wwjmp.com, xojxe.com, yoggm.com, esiix.com, ...).
 *   TempMail.plus punya any.pink (mudah diingat) + mailto.plus.
 *
 * - Tanpa iklan, tanpa tracker, tanpa akun, tanpa premium lock.
 * - Inbox temp mail itu PUBLIK: siapa pun yang tahu alamatnya bisa
 *   membacanya. Jangan dipakai untuk bank / akun utama / OTP sensitif.
 * - Pesan error TIDAK PERNAH menampilkan JSON mentah ke user — selalu pesan
 *   singkat yang mudah dipahami.
 */
class MainActivity : Activity() {

    companion object {
        private const val MAILTM_BASE = "https://api.mail.tm"
        private const val ONESEC_BASE = "https://www.1secmail.com/api/v1/"
        private const val PLUS_BASE = "https://tempmail.plus/api/"
        private const val PREFS = "tempmail"
        private const val KEY_ACCOUNTS = "accounts_json"
        private const val KEY_CURRENT = "current_index"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_READ_IDS = "read_ids_json"
        private const val KEY_WORKER_URL = "own_worker_url"
        private const val KEY_OWN_DOMAIN = "own_domain"
        private const val REFRESH_MS = 5_000L // v1.4: inbox dicek tiap 5 detik
        private const val NOTIF_CHANNEL = "tempmail_baru"
        private const val NOTIF_ID = 1001
        private const val REQ_NOTIF = 2001
        private const val ACCENT = "#0D9488" // teal
        private const val ACCENT_DARK = "#14B8A6"

        const val PROVIDER_ONESEC = "1secmail"
        const val PROVIDER_PLUS = "tempmailplus"
        const val PROVIDER_MAILTM = "mailtm"
        const val PROVIDER_OWN = "domain-sendiri"

        // Daftar cadangan 1secmail — dari client open-source terdokumentasi
        // (tmpmail by Siddharth Dushantha, onesecmail Go) + vrfymail: pool
        // aktif ±15-25 domain, yang permanen: 1secmail.com/.net/.org.
        // Dipakai HANYA kalau getDomainList gagal / kosong.
        private val ONESEC_FALLBACK = listOf(
            "1secmail.com", "1secmail.net", "1secmail.org",
            "esiix.com", "wwjmp.com", "xojxe.com", "yoggm.com",
            "bheps.com", "dcctb.com", "kzccv.com", "qiott.com",
            "wuuvo.com", "vddaz.com"
        )
        // TempMail.plus tidak punya endpoint daftar domain — daftar dari
        // situsnya sendiri (tempmail.plus, dicek 2026-12-08): any.pink,
        // fex.in, fexbox.org, fexpost.com, fextemp.com, mailbox.in.ua,
        // mailto.plus, merepost.com, rover.info, tempmail.plus.
        // v1.5: "chitthi.in" DIHAPUS dari daftar — MX-nya mx.chitthi.in,
        // BUKAN mx.fex.plus, jadi bukan domain TempMail.plus; alamat
        // @chitthi.in yang dibuat di app tidak akan pernah menerima email.
        // Diganti "fex.in" (ada di situs TempMail.plus).
        private val PLUS_DOMAINS = listOf(
            "mailto.plus", "fexpost.com", "fexbox.org", "mailbox.in.ua",
            "rover.info", "fex.in", "fextemp.com", "any.pink",
            "merepost.com"
        )
        private val PROVIDER_LABELS = listOf(
            "TempMail.plus — publik sementara (utama)",
            "Domain Sendiri — AWET (perlu setup Cloudflare sekali)",
            "1secmail — banyak domain (sering tidak merespons)",
            "mail.tm — cadangan"
        )
        private val PROVIDER_VALUES = listOf(
            PROVIDER_PLUS, PROVIDER_OWN, PROVIDER_ONESEC, PROVIDER_MAILTM
        )
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var addressView: TextView
    private lateinit var passwordView: TextView
    private lateinit var statusView: TextView
    private lateinit var providerSpinner: Spinner
    private lateinit var providerInfoView: TextView
    private var ownCard: LinearLayout? = null
    private var workerUrlInput: EditText? = null
    private var ownDomainInput: EditText? = null
    private var ownStatusView: TextView? = null
    private lateinit var domainSpinner: Spinner
    private lateinit var nameInput: EditText
    private lateinit var namePreviewView: TextView
    private lateinit var messagesView: ListView
    private lateinit var accountsView: TextView
    private lateinit var bannerView: TextView
    private lateinit var inboxHeaderView: TextView
    private var knownIds: MutableSet<String> = mutableSetOf()
    private var readIds: MutableSet<String> = mutableSetOf()
    private var lastNewMessage: JSONObject? = null
    private var lastNewPos: Int = -1

    private var lastCheckView: TextView? = null
    private var diagView: TextView? = null // v1.5: provider + domain + alamat yang sedang dicek
    private var lastCheckText: String = "Terakhir dicek: belum pernah"
    private var lastCheckCode: Int = -1
    private var lastCheckError: String = ""
    private var lastRefreshStartMs: Long = 0L // v1.4: cegah refresh menumpuk

    private var provider: String = PROVIDER_PLUS
    private var domains: List<String> = emptyList()
    private var accounts: MutableList<JSONObject> = mutableListOf()
    private var currentIndex: Int = -1
    private var messages: List<JSONObject> = emptyList()
    private var messageAdapter: ArrayAdapter<String>? = null

    private val handler = Handler(Looper.getMainLooper())
    private val autoRefresh = object : Runnable {
        override fun run() {
            if (currentIndex in accounts.indices) refreshInbox(silent = true)
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    private val isDark: Boolean
        get() = (resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private val accent: Int get() = Color.parseColor(if (isDark) ACCENT_DARK else ACCENT)
    private val cardBg: Int get() = if (isDark) Color.parseColor("#1F2937") else Color.WHITE
    private val pageBg: Int get() = if (isDark) Color.parseColor("#111827") else Color.parseColor("#F1F5F9")

    // ---------- lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        provider = prefs.getString(KEY_PROVIDER, PROVIDER_PLUS) ?: PROVIDER_PLUS
        if (provider !in PROVIDER_VALUES) provider = PROVIDER_PLUS
        // v1.3 migrasi: 1secmail terbukti tidak merespons (empty reply dari
        // VM, laporan publik campur) sehingga inbox-nya bisa kosong
        // selamanya. Pengguna lama yang masih di 1secmail dipindah sekali
        // saja ke TempMail.plus (yang terbukti hidup).
        // v1.5 — PERBAIKAN BUG MIGRASI (terbukti di kode): migrasi v1.3
        // hanya mengganti provider GLOBAL (spinner), tapi refreshInbox
        // memakai acc.optString("provider") dari ALAMAT tersimpan — jadi
        // alamat lama @1secmail.com tetap dicek ke server 1secmail yang
        // mati, inbox kosong selamanya, padahal spinner sudah bilang
        // TempMail.plus. Alamat lama tidak bisa diubah providernya
        // (domainnya memang milik 1secmail), jadi: (a) alamat lama
        // ditandai "⚠ 1secmail" di daftar alamat (lihat
        // updateAccountsView), (b) kalau inbox alamat 1secmail kosong,
        // statusnya menyarankan buat alamat baru di TempMail.plus
        // (lihat refreshInbox), (c) pesan di bawah ini menjelaskannya.
        if (provider == PROVIDER_ONESEC &&
            !prefs.getBoolean("migrated_v13", false)
        ) {
            provider = PROVIDER_PLUS
            prefs.edit()
                .putString(KEY_PROVIDER, provider)
                .putBoolean("migrated_v13", true)
                .apply()
            lastCheckText = "Provider diganti ke TempMail.plus — 1secmail tidak merespons, itu sebab inbox kosong. Catatan: alamat LAMA @1secmail.com tetap dicek ke 1secmail — buat alamat BARU di TempMail.plus."
        }
        loadAccounts()
        loadReadIds()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 36)
            setBackgroundColor(pageBg)
        }
        val scroll = ScrollView(this).apply {
            addView(root)
            setBackgroundColor(pageBg)
        }
        setContentView(scroll)

        // Header
        root.addView(TextView(this).apply {
            text = "✉  Temp Mail"
            textSize = 28f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        })
        root.addView(TextView(this).apply {
            text = "Alamat email sementara — gratis, tanpa iklan, tanpa akun, tanpa premium."
            textSize = 14f
            setPadding(0, 4, 0, 0)
        })

        // Kartu peringatan
        root.addView(card().apply {
            addView(TextView(this@MainActivity).apply {
                text = "⚠  Inbox temp mail itu publik — siapa pun yang tahu alamatnya bisa membacanya. JANGAN dipakai untuk bank, akun utama, atau OTP sensitif."
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
            })
        })

        // Kartu alamat + sandi (kartu utama)
        val addressCard = card()
        addressCard.addView(TextView(this).apply {
            text = "ALAMAT EMAIL"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        })
        addressView = TextView(this).apply {
            text = "Belum ada alamat"
            textSize = 19f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 6, 0, 4)
        }
        addressCard.addView(addressView)
        addressCard.addView(TextView(this).apply {
            text = "SANDI AKUN TEMP MAIL  •  Sandi ini hanya untuk akun temp mail-nya, BUKAN sandi situs tempat kamu daftar."
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            setPadding(0, 14, 0, 0)
        })
        passwordView = TextView(this).apply {
            text = "—"
            textSize = 19f
            typeface = Typeface.MONOSPACE
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 6, 0, 4)
        }
        addressCard.addView(passwordView)
        addressCard.addView(TextView(this).apply {
            text = "Sandi dibuat otomatis saat alamat dibuat (12 karakter: huruf besar + kecil + angka + simbol). Tersimpan bersama alamatnya — bisa dilihat & disalin lagi kapan saja. Untuk 1secmail / TempMail.plus, sandi ini BUKAN sandi server (provider itu tidak pakai sandi) — pakai sandi ini saat daftar di situs lain. Untuk mail.tm, sandi ini adalah sandi akun mail.tm-nya."
            textSize = 12f
            setPadding(0, 4, 0, 0)
        })
        root.addView(addressCard)

        statusView = TextView(this).apply { textSize = 14f; setPadding(0, 8, 0, 0) }
        root.addView(statusView)

        // Provider
        root.addView(TextView(this).apply {
            text = "Provider:"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 20, 0, 4)
        })
        providerSpinner = Spinner(this)
        providerSpinner.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, PROVIDER_LABELS
        )
        providerSpinner.setSelection(PROVIDER_VALUES.indexOf(provider))
        providerSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>, view: View?, pos: Int, id: Long
            ) {
                val next = PROVIDER_VALUES[pos]
                if (next != provider) {
                    provider = next
                    prefs.edit().putString(KEY_PROVIDER, provider).apply()
                    updateProviderInfo()
                    fetchDomains()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
        root.addView(providerSpinner)
        providerInfoView = TextView(this).apply {
            textSize = 12f
            setPadding(0, 6, 0, 0)
        }
        root.addView(providerInfoView)

        // v1.6 — kartu pengaturan Domain Sendiri (hanya tampil saat
        // provider Domain Sendiri dipilih). Pengguna mengisi Worker URL
        // publik + domainnya sendiri; TIDAK ada secret yang diminta.
        val ownSettingsCard = card()
        ownSettingsCard.addView(TextView(this).apply {
            text = "DOMAIN SENDIRI (AWET)"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        })
        ownSettingsCard.addView(TextView(this).apply {
            text = "Alamat di domain milikmu sendiri (misal nama.eu.org gratis, atau .my.id) dengan backend Cloudflare Worker + D1 milikmu. Alamatnya awet dan tersimpan di HP — bisa dibuka lagi sesudah APK ditutup, selama domain + Worker kamu aktif. Beda dengan provider publik di atas yang alamat/inbox-nya dibatasi waktu oleh provider.\n\nIsi Worker URL dan domain kamu, lalu tekan TES KONEKSI. Jangan isi password admin / API token / JWT_SECRET di sini — APK tidak membutuhkannya."
            textSize = 13f
            setPadding(0, 6, 0, 6)
        })
        fun ownInput(hintText: String, saved: String?): EditText = EditText(this).apply {
            hint = hintText
            setText(saved ?: "")
            textSize = 15f
            setPadding(24, 24, 24, 24)
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = 40f
                setStroke(3, accent)
            }
        }
        ownSettingsCard.addView(TextView(this).apply {
            text = "Worker URL:"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 10, 0, 4)
        })
        workerUrlInput = ownInput(
            "https://temp-email-api.nama.workers.dev",
            prefs.getString(KEY_WORKER_URL, "")
        )
        ownSettingsCard.addView(workerUrlInput)
        ownSettingsCard.addView(TextView(this).apply {
            text = "Domain kamu:"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 14, 0, 4)
        })
        ownDomainInput = ownInput(
            "misal: nama.eu.org",
            prefs.getString(KEY_OWN_DOMAIN, "")
        )
        ownSettingsCard.addView(ownDomainInput)
        ownSettingsCard.addView(primaryButton("🔌  TES KONEKSI") { testOwnConnection() })
        ownStatusView = TextView(this).apply {
            textSize = 13f
            setPadding(0, 8, 0, 0)
        }
        ownSettingsCard.addView(ownStatusView)
        ownCard = ownSettingsCard
        root.addView(ownSettingsCard)
        updateProviderInfo()

        root.addView(TextView(this).apply {
            text = "Domain:"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 20, 0, 4)
        })
        domainSpinner = Spinner(this)
        root.addView(domainSpinner)

        // Nama alamat (v1.2) — bisa diedit, tidak ngasal/acak saja.
        root.addView(TextView(this).apply {
            text = "Nama alamat:"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 20, 0, 4)
        })
        nameInput = EditText(this).apply {
            hint = "misal: budi123 (kosong = acak)"
            textSize = 16f
            setPadding(24, 24, 24, 24)
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = 40f
                setStroke(3, accent)
            }
        }
        root.addView(nameInput)
        namePreviewView = TextView(this).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 8, 0, 0)
        }
        root.addView(namePreviewView)
        root.addView(button("🎲  ACAK NAMA") {
            nameInput.setText(randomName())
            nameInput.setSelection(nameInput.text.length)
        })
        nameInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { updateNamePreview() }
            override fun afterTextChanged(s: Editable?) {}
        })
        domainSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) { updateNamePreview() }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        root.addView(primaryButton("＋  BUAT ALAMAT BARU") { createAccount() })
        root.addView(button("SALIN ALAMAT") { copyAddress() })
        root.addView(button("SALIN SANDI") { copyPassword() })
        root.addView(button("LIHAT SANDI") { showPasswordDialog() })
        root.addView(button("⟳  REFRESH INBOX") { refreshInbox(silent = false) })
        // v1.3 — TES INBOX: cek ulang paksa + tampilkan hasil mentahnya
        // (HTTP code / jumlah email / pesan error) supaya user bisa lihat
        // app-nya benar-benar mengecek server atau tidak.
        root.addView(button("🔍  TES INBOX") { testInbox() })
        root.addView(button("HAPUS ALAMAT INI") { deleteCurrentAccount() })

        // Kartu daftar alamat
        val accountsCard = card()
        accountsCard.addView(TextView(this).apply {
            text = "ALAMAT SAYA"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        })
        accountsCard.addView(TextView(this).apply {
            text = "Ketuk untuk ganti alamat. Sandi tiap alamat tersimpan dan bisa dilihat lewat tombol LIHAT SANDI."
            textSize = 12f
            setPadding(0, 4, 0, 6)
        })
        accountsView = TextView(this).apply {
            textSize = 15f
            setOnClickListener { cycleAccount() }
        }
        accountsCard.addView(accountsView)
        root.addView(accountsCard)

        // Kartu inbox
        val inboxCard = card()
        inboxCard.addView(TextView(this).apply {
            text = "INBOX"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        })
        inboxCard.addView(TextView(this).apply {
            text = "Otomatis refresh tiap 5 detik — ketuk email untuk membukanya."
            textSize = 12f
            setPadding(0, 4, 0, 8)
        })
        // Banner pemberitahuan email baru di dalam app (di atas daftar inbox)
        bannerView = TextView(this).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setPadding(32, 24, 32, 24)
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 32f
            }
            setTextColor(Color.WHITE)
            setOnClickListener { openNewMessage() }
        }
        inboxCard.addView(bannerView)
        // v1.3 — status cek terakhir: jam + jumlah email / error + HTTP code.
        // v1.5 — diagnosa: provider + alamat yang sedang dicek.
        diagView = TextView(this).apply {
            text = "Dicek: —"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 8, 0, 4)
        }
        inboxCard.addView(diagView)
        lastCheckView = TextView(this).apply {
            text = lastCheckText
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 8, 0, 4)
        }
        inboxCard.addView(lastCheckView)
        inboxHeaderView = TextView(this).apply {
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 12, 0, 4)
        }
        inboxCard.addView(inboxHeaderView)
        messagesView = ListView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 700
            )
            divider = null
            setOnItemClickListener { _, _, pos, _ -> openMessage(pos) }
        }
        inboxCard.addView(messagesView)
        root.addView(inboxCard)

        root.addView(TextView(this).apply {
            text = "Sumber: API publik gratis TempMail.plus, 1secmail, mail.tm, " +
                "dan mode Domain Sendiri (backend Cloudflare Worker + D1 " +
                "milikmu, alamat awet). v1.6: pilih provider Domain " +
                "Sendiri, isi Worker URL + domain kamu, TES KONEKSI, lalu " +
                "buat alamat seperti biasa. " +
                "(tanpa API key). v1.5: baris \"Dicek:\" di atas inbox " +
                "menunjukkan provider + alamat yang sedang dicek; kalau " +
                "server merespons tapi 0 email, ikuti petunjuk di baris itu. " +
                "v1.4: provider utama tetap TempMail.plus, " +
                "refresh 5 detik, OTP diekstrak otomatis saat buka email. v1.3: " +
                "terbukti hidup; 1secmail sering tidak merespons sehingga " +
                "inbox bisa kosong — kalau inbox kosong, tekan TES INBOX " +
                "untuk melihat HTTP code-nya, lalu pindah provider. Email " +
                "temp mail biasanya terhapus otomatis setelah beberapa hari. " +
                "Nama alamat bisa diketik sendiri di kolom " +
                "\"Nama alamat\" (huruf/angka/titik/underscore/dash saja) atau " +
                "tombol ACAK NAMA. Catatan jujur: @gmail.com TIDAK BISA " +
                "jadi domain temp mail — hanya Google yang bisa membuat " +
                "@gmail.com. Domain .fun / .my.id tidak tersedia di provider " +
                "gratis yang terverifikasi."
            textSize = 12f
            setPadding(0, 24, 0, 0)
        })

        updateAccountsView()
        updateAddressView()
        fetchDomains()
        requestNotifPermission()
    }

    /** v1.5 — nama pendek provider untuk baris diagnosa. */
    private fun providerLabel(prov: String): String = when (prov) {
        PROVIDER_PLUS -> "TempMail.plus"
        PROVIDER_OWN -> "Domain Sendiri"
        PROVIDER_ONESEC -> "1secmail"
        else -> "mail.tm"
    }

    private fun updateProviderInfo() {
        ownCard?.visibility = if (provider == PROVIDER_OWN) View.VISIBLE else View.GONE
        providerInfoView.text = when (provider) {
            PROVIDER_OWN -> "Domain Sendiri (awet): alamat di domain milikmu, backend Cloudflare Worker + D1 milikmu. Perlu setup sekali (domain gratis EU.org + Cloudflare), sesudah itu alamat tersimpan di HP dan tidak dibatasi waktu provider publik."

            PROVIDER_PLUS -> "TempMail.plus (utama): terbukti hidup — email asli masuk hari itu juga. 9 domain (mailto.plus, any.pink, fexpost.com, ...). Alamat langsung bisa dipakai, tanpa daftar ke server."
            PROVIDER_ONESEC -> "1secmail: domain paling banyak (±15-25), TAPI sering tidak merespons (server menutup koneksi) sehingga inbox bisa kosong. Kalau inbox kosong, pindah ke TempMail.plus."
            else -> "mail.tm (cadangan): butuh daftar akun ke server. Saat dicek hanya 1 domain aktif (euploading.com)."
        }
    }

    /** Minta izin notifikasi sistem (Android 13+) saat pertama kali dibuka. */
    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    /** Notifikasi sistem Android — muncul di bar notifikasi meski app tidak dibuka. */
    private fun showSystemNotification(from: String, subject: String, snippet: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                NOTIF_CHANNEL, "Email baru", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Pemberitahuan saat ada email baru di Temp Mail" }
            nm.createNotificationChannel(channel)
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = Notification.Builder(this, NOTIF_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("📬 Email baru: $subject")
            .setContentText("$from — $snippet")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, notif)
    }

    private fun openNewMessage() {
        if (lastNewPos in messages.indices) openMessage(lastNewPos)
        bannerView.visibility = View.GONE
    }

    override fun onResume() {
        super.onResume()
        handler.postDelayed(autoRefresh, REFRESH_MS)
        if (currentIndex in accounts.indices) refreshInbox(silent = true)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(autoRefresh)
    }

    // ---------- UI modern ----------

    /** Kartu membulat dengan bayangan halus — isi kartu ditambah ke dalamnya. */
    private fun card(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 32, 40, 32)
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = 48f
                setStroke(2, if (isDark) Color.parseColor("#374151") else Color.parseColor("#E2E8F0"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 28 }
        }
    }

    private fun button(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 16f
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16 }
            setPadding(0, 28, 0, 28)
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = 40f
                setStroke(3, accent)
            }
            setTextColor(accent)
        }
    }

    private fun primaryButton(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 }
            setPadding(0, 32, 0, 32)
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = 40f
            }
            setTextColor(Color.WHITE)
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun setStatus(msg: String) {
        runOnUiThread { statusView.text = msg }
    }

    private fun updateAddressView() {
        val acc = accounts.getOrNull(currentIndex)
        addressView.text = acc?.optString("address") ?: "Belum ada alamat"
        passwordView.text = acc?.optString("password") ?: "—"
    }

    private fun updateAccountsView() {
        accountsView.text = if (accounts.isEmpty()) {
            "— belum ada —"
        } else {
            accounts.mapIndexed { i, a ->
                // v1.5: tandai alamat 1secmail lama — servernya sering tidak
                // merespons, jadi inbox-nya bisa kosong walau provider
                // global sudah TempMail.plus.
                val warn = when (a.optString("provider")) {
                    PROVIDER_ONESEC -> " ⚠ 1secmail"
                    PROVIDER_OWN -> " ★ awet"
                    else -> ""
                }
                (if (i == currentIndex) "▶ " else "    ") + a.optString("address") + warn
            }.joinToString("\n")
        }
    }

    private fun cycleAccount() {
        if (accounts.isEmpty()) return
        currentIndex = (currentIndex + 1) % accounts.size
        saveAccounts()
        knownIds.clear()
        lastNewMessage = null
        lastNewPos = -1
        bannerView.visibility = View.GONE
        updateAddressView()
        updateAccountsView()
        refreshInbox(silent = false)
    }

    // ---------- penyimpanan lokal ----------

    private fun loadAccounts() {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return
        try {
            val arr = JSONArray(raw)
            accounts = MutableList(arr.length()) { arr.getJSONObject(it) }
            // Akun v1 (mail.tm) tidak punya field provider — anggap mailtm.
            accounts.forEach { if (!it.has("provider")) it.put("provider", PROVIDER_MAILTM) }
            currentIndex = prefs.getInt(KEY_CURRENT, -1)
                .coerceIn(-1, accounts.size - 1)
        } catch (_: Exception) {
            accounts = mutableListOf()
            currentIndex = -1
        }
    }

    private fun saveAccounts() {
        val arr = JSONArray()
        accounts.forEach { arr.put(it) }
        prefs.edit()
            .putString(KEY_ACCOUNTS, arr.toString())
            .putInt(KEY_CURRENT, currentIndex)
            .apply()
    }

    private fun loadReadIds() {
        try {
            val raw = prefs.getString(KEY_READ_IDS, null) ?: return
            val arr = JSONArray(raw)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) set.add(arr.getString(i))
            readIds = set
        } catch (_: Exception) {
            readIds = mutableSetOf()
        }
    }

    private fun saveReadIds() {
        val arr = JSONArray()
        readIds.forEach { arr.put(it) }
        prefs.edit().putString(KEY_READ_IDS, arr.toString()).apply()
    }

    // ---------- HTTP (tanpa library tambahan) ----------

    private fun httpFull(
        url: String,
        method: String,
        token: String? = null,
        body: JSONObject? = null
    ): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                OutputStreamWriter(outputStream, Charsets.UTF_8).use {
                    it.write(body.toString())
                }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
        } ?: ""
        conn.disconnect()
        return code to text
    }

    private fun httpMailtm(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null
    ): Pair<Int, String> = httpFull(MAILTM_BASE + path, method, token, body)

    /** Jalankan di thread latar; kalau gagal, tampilkan pesan singkat yang
     *  mudah dipahami — JANGAN PERNAH menampilkan JSON mentah ke user. */
    private fun runBg(block: () -> Unit) {
        Thread {
            try {
                block()
            } catch (_: Exception) {
                setStatus("Gagal memuat — periksa internet lalu tekan Refresh.")
            }
        }.start()
    }

    // ---------- domain ----------

    /** Parse daftar domain mail.tm: bisa object hydra ATAU JSONArray mentah
     *  (bug v1: JSONArray mentah membuat app menampilkan error JSON ke user). */
    private fun parseMailtmDomains(text: String): List<String> {
        val list = mutableListOf<String>()
        val trimmed = text.trim()
        try {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val d = arr.optJSONObject(i) ?: continue
                    if (d.optBoolean("isActive", true)) list.add(d.optString("domain"))
                }
            } else {
                val members = JSONObject(trimmed).optJSONArray("hydra:member") ?: JSONArray()
                for (i in 0 until members.length()) {
                    val d = members.getJSONObject(i)
                    if (d.optBoolean("isActive", true)) list.add(d.optString("domain"))
                }
            }
        } catch (_: Exception) {
            // Gagal parse → kembalikan yang sudah terkumpul (bisa kosong).
        }
        return list.filter { it.isNotEmpty() }
    }

    private fun fetchDomains() {
        when (provider) {
            PROVIDER_OWN -> {
                // Domain Sendiri: domainnya satu, yang diisi pengguna.
                val saved = OwnDomainLogic.validateDomain(
                    prefs.getString(KEY_OWN_DOMAIN, "") ?: ""
                )
                domains = if (saved != null) listOf(saved) else emptyList()
                runOnUiThread {
                    domainSpinner.adapter = ArrayAdapter(
                        this, android.R.layout.simple_spinner_dropdown_item, domains
                    )
                    updateNamePreview()
                    setStatus(
                        if (saved != null) "Domain Sendiri: $saved — tekan TES KONEKSI untuk memastikan Worker siap."
                        else "Domain Sendiri belum diatur — isi Worker URL + domain di kartu DOMAIN SENDIRI, lalu tekan TES KONEKSI."
                    )
                }
                return
            }
            PROVIDER_PLUS -> {
                // TempMail.plus tidak punya endpoint daftar domain.
                domains = PLUS_DOMAINS
                runOnUiThread {
                    domainSpinner.adapter = ArrayAdapter(
                        this, android.R.layout.simple_spinner_dropdown_item, domains
                    )
                    setStatus("Domain tersedia (${domains.size}): ${domains.joinToString(", ")}")
                }
                return
            }
            PROVIDER_MAILTM -> {
                setStatus("Mengambil daftar domain…")
                runBg {
                    val (code, text) = httpMailtm("GET", "/domains")
                    if (code != 200) {
                        setStatus("Gagal ambil domain. Periksa internet lalu tekan Refresh.")
                        return@runBg
                    }
                    val list = parseMailtmDomains(text)
                    domains = list
                    runOnUiThread {
                        domainSpinner.adapter = ArrayAdapter(
                            this, android.R.layout.simple_spinner_dropdown_item, domains
                        )
                        setStatus(
                            if (domains.isEmpty()) "Tidak ada domain aktif di mail.tm."
                            else "Domain tersedia: ${domains.joinToString(", ")}"
                        )
                    }
                }
                return
            }
            else -> { // 1secmail (utama)
                setStatus("Mengambil daftar domain…")
                runBg {
                    var list: List<String> = emptyList()
                    try {
                        val (code, text) = httpFull(
                            ONESEC_BASE + "?action=getDomainList", "GET"
                        )
                        if (code == 200) {
                            val arr = JSONArray(text.trim())
                            val got = mutableListOf<String>()
                            for (i in 0 until arr.length()) {
                                val d = arr.optString(i)
                                if (d.isNotEmpty()) got.add(d)
                            }
                            list = got
                        }
                    } catch (_: Exception) {
                        list = emptyList()
                    }
                    val usedFallback = list.isEmpty()
                    if (usedFallback) list = ONESEC_FALLBACK
                    domains = list
                    runOnUiThread {
                        domainSpinner.adapter = ArrayAdapter(
                            this, android.R.layout.simple_spinner_dropdown_item, domains
                        )
                        setStatus(
                            "Domain tersedia (${domains.size}): ${domains.joinToString(", ")}" +
                                if (usedFallback) " (daftar cadangan — server domain tidak merespons)"
                                else ""
                        )
                    }
                }
                return
            }
        }
    }

    /** v1.2 — bersihkan nama yang diketik user: huruf kecil saja, hanya
     *  huruf/angka/titik/underscore/dash, buang spasi & karakter lain,
     *  buang titik/dash/underscore di awal-akhir, maks 64 karakter.
     *  Hasil kosong = "" (pemanggil memakai nama acak). */
    private fun sanitizeName(raw: String): String {
        val cleaned = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9._-]"), "")
            .trim('.', '-', '_')
        return if (cleaned.length > 64) cleaned.substring(0, 64) else cleaned
    }

    private fun updateNamePreview() {
        val domain = domainSpinner.selectedItem as? String
        if (domain.isNullOrEmpty()) {
            namePreviewView.text = ""
            return
        }
        val typed = sanitizeName(nameInput.text.toString())
        val login = typed.ifEmpty { "(acak)" }
        namePreviewView.text = "Alamat jadinya: $login@$domain"
    }

    private fun randomName(length: Int = 10): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return (1..length).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    /** Sandi kuat 12 karakter: huruf besar + kecil + angka + simbol. */
    private fun randomPassword(length: Int = 12): String {
        val lower = "abcdefghijklmnopqrstuvwxyz"
        val upper = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val digits = "0123456789"
        val symbols = "!@#$%&*?"
        val all = lower + upper + digits + symbols
        val chars = mutableListOf(
            lower[Random.nextInt(lower.length)],
            upper[Random.nextInt(upper.length)],
            digits[Random.nextInt(digits.length)],
            symbols[Random.nextInt(symbols.length)]
        )
        repeat(length - 4) { chars.add(all[Random.nextInt(all.length)]) }
        return chars.shuffled().joinToString("")
    }

    private fun addLocalAccount(address: String, password: String, prov: String) {
        val acc = JSONObject().apply {
            put("address", address)
            put("password", password)
            put("provider", prov)
            put("login", address.substringBefore("@"))
            put("domain", address.substringAfter("@"))
            put("token", "")
        }
        accounts.add(acc)
        currentIndex = accounts.size - 1
        saveAccounts()
        runOnUiThread {
            updateAddressView()
            updateAccountsView()
            setStatus("Alamat baru dibuat: $address")
            toast("Alamat + sandi dibuat — salin keduanya dari kartu di atas.")
        }
        refreshInbox(silent = true)
    }

    private fun createAccount() {
        if (provider == PROVIDER_OWN) {
            createOwnAccount()
            return
        }
        val domain = domainSpinner.selectedItem as? String
        if (domain.isNullOrEmpty()) {
            toast("Domain belum dimuat — tunggu sebentar lalu coba lagi.")
            fetchDomains()
            return
        }
        // v1.2: nama bisa diketik user; kalau kosong / tidak valid setelah
        // dibersihkan, pakai nama acak seperti sebelumnya.
        val typed = sanitizeName(nameInput.text.toString())
        if (nameInput.text.toString().isNotEmpty() && typed.isEmpty()) {
            toast("Nama tidak valid — pakai huruf/angka/titik/underscore/dash saja.")
            return
        }
        val login = typed.ifEmpty { randomName() }
        val address = "$login@$domain"
        val password = randomPassword()
        if (provider != PROVIDER_MAILTM) {
            // 1secmail & TempMail.plus: alamat langsung bisa dipakai, tidak
            // perlu daftar ke server. Tapi nama BISA sudah dipakai orang
            // lain — cek dulu: kalau inbox nama itu sudah berisi email,
            // kemungkinan besar namanya sudah dipakai.
            setStatus("Mengecek nama $address …")
            runBg {
                val taken = isNameTaken(login, domain)
                if (taken == true) {
                    setStatus("Nama sudah dipakai, coba nama lain.")
                    runOnUiThread { toast("Nama sudah dipakai, coba nama lain.") }
                    return@runBg
                }
                if (taken == null) {
                    // Tidak bisa dicek (internet/server gagal) — lanjut saja,
                    // inbox kosong tetap bisa dipakai.
                    setStatus("Tidak bisa mengecek nama (internet?) — lanjut membuat $address …")
                }
                addLocalAccount(address, password, provider)
            }
            return
        }
        // mail.tm: butuh POST /accounts + POST /token.
        setStatus("Membuat $address …")
        runBg {
            val (code, _) = httpMailtm(
                "POST", "/accounts",
                body = JSONObject().apply {
                    put("address", address)
                    put("password", password)
                }
            )
            if (code == 422 || code == 409 || code == 400) {
                // 422 = validasi / alamat sudah ada, 409 = konflik.
                setStatus("Nama sudah dipakai, coba nama lain.")
                runOnUiThread { toast("Nama sudah dipakai, coba nama lain.") }
                return@runBg
            }
            if (code !in 200..299) {
                setStatus("Gagal buat alamat. Periksa internet lalu coba lagi.")
                return@runBg
            }
            val (code2, text2) = httpMailtm(
                "POST", "/token",
                body = JSONObject().apply {
                    put("address", address)
                    put("password", password)
                }
            )
            if (code2 != 200) {
                setStatus("Alamat dibuat tapi login gagal. Coba lagi.")
                return@runBg
            }
            val token = JSONObject(text2).optString("token")
            val acc = JSONObject().apply {
                put("address", address)
                put("password", password)
                put("provider", PROVIDER_MAILTM)
                put("login", address.substringBefore("@"))
                put("domain", domain)
                put("token", token)
            }
            accounts.add(acc)
            currentIndex = accounts.size - 1
            saveAccounts()
            runOnUiThread {
                updateAddressView()
                updateAccountsView()
                setStatus("Alamat baru dibuat: $address")
                toast("Alamat + sandi dibuat — salin keduanya dari kartu di atas.")
            }
            refreshInbox(silent = true)
        }
    }

    // ---------- Domain Sendiri (v1.6, Cloudflare) ----------

    /** Baca + validasi Worker URL & domain dari kartu pengaturan.
     *  Mengembalikan pasangan (workerUrl, domain) atau null + pesan
     *  error sudah ditampilkan. Pengaturan valid langsung disimpan. */
    private fun ownSettingsFromInputs(): Pair<String, String>? {
        val urlResult = OwnDomainLogic.validateWorkerUrl(
            workerUrlInput?.text?.toString() ?: ""
        )
        if (urlResult.url == null) {
            ownStatusView?.text = urlResult.error
            toast("Worker URL belum benar — lihat kartu DOMAIN SENDIRI.")
            return null
        }
        val domain = OwnDomainLogic.validateDomain(
            ownDomainInput?.text?.toString() ?: ""
        )
        if (domain == null) {
            ownStatusView?.text =
                "Domain belum benar. Isi domain kamu saja, misal nama.eu.org atau nama.my.id (tanpa https:// dan tanpa @)."
            toast("Domain belum benar — lihat kartu DOMAIN SENDIRI.")
            return null
        }
        prefs.edit()
            .putString(KEY_WORKER_URL, urlResult.url)
            .putString(KEY_OWN_DOMAIN, domain)
            .apply()
        return urlResult.url to domain
    }

    /** TES KONEKSI: GET /open_api/settings (tanpa auth) lalu nilai
     *  apakah Worker siap dipakai APK untuk domain pengguna. */
    private fun testOwnConnection() {
        val (workerUrl, domain) = ownSettingsFromInputs() ?: return
        ownStatusView?.text = "Mengecek Worker $workerUrl …"
        setStatus("TES KONEKSI Domain Sendiri…")
        runBg {
            val (code, text) = try {
                httpFull("$workerUrl/open_api/settings", "GET")
            } catch (_: Exception) {
                -1 to ""
            }
            if (code != 200) {
                val msg = OwnDomainLogic.friendlyError(code, text, "tes koneksi")
                runOnUiThread {
                    ownStatusView?.text = msg
                    setStatus("TES KONEKSI gagal (HTTP $code).")
                }
                return@runBg
            }
            val obj = try {
                JSONObject(text.trim())
            } catch (_: Exception) {
                runOnUiThread {
                    ownStatusView?.text =
                        "Worker merespons, tapi balasannya bukan JSON settings. Pastikan Worker URL adalah URL Worker temp email (cloudflare_temp_email), bukan URL frontend/Pages."
                    setStatus("TES KONEKSI gagal — balasan bukan settings.")
                }
                return@runBg
            }
            val domainsArr = obj.optJSONArray("domains") ?: JSONArray()
            val workerDomains = (0 until domainsArr.length())
                .map { domainsArr.optString(it) }
                .filter { it.isNotEmpty() }
            val verdict = OwnDomainLogic.assessSettings(
                domains = workerDomains,
                needAuth = obj.optBoolean("needAuth", false),
                enableUserCreateEmail = obj.optBoolean("enableUserCreateEmail", false),
                turnstileSiteKey = obj.optString("cfTurnstileSiteKey", ""),
                userDomain = domain
            )
            runOnUiThread {
                ownStatusView?.text = verdict.message
                setStatus(
                    if (verdict.ok) "TES KONEKSI OK — Domain Sendiri siap, buat alamat seperti biasa."
                    else "TES KONEKSI: Worker terhubung tapi belum siap — lihat kartu DOMAIN SENDIRI."
                )
                if (verdict.ok) fetchDomains()
            }
        }
    }

    /** Buat alamat awet: POST /api/new_address {name, domain}.
     *  Respons {address, jwt, address_id}; address bisa berprefix
     *  (variabel PREFIX Worker, misal tmp) — yang disimpan alamat
     *  PERSIS dari server beserta JWT-nya. Worker URL ikut disimpan
     *  per alamat supaya alamat lama tetap bisa dibuka walau
     *  pengaturan global diganti. */
    private fun createOwnAccount() {
        val (workerUrl, domain) = ownSettingsFromInputs() ?: return
        val typed = sanitizeName(nameInput.text.toString())
        if (nameInput.text.toString().isNotEmpty() && typed.isEmpty()) {
            toast("Nama tidak valid — pakai huruf/angka/titik/underscore/dash saja.")
            return
        }
        val login = typed.ifEmpty { randomName() }
        val password = randomPassword()
        setStatus("Membuat alamat $login@$domain di Worker kamu…")
        runBg {
            val (code, text) = try {
                httpFull(
                    "$workerUrl/api/new_address", "POST",
                    body = JSONObject().apply {
                        put("name", login)
                        put("domain", domain)
                    }
                )
            } catch (_: Exception) {
                -1 to ""
            }
            if (code !in 200..299) {
                val msg = OwnDomainLogic.friendlyError(code, text, "membuat alamat")
                setStatus(msg)
                runOnUiThread {
                    ownStatusView?.text = msg
                    toast("Gagal buat alamat Domain Sendiri (HTTP $code).")
                }
                return@runBg
            }
            val obj = try {
                JSONObject(text.trim())
            } catch (_: Exception) {
                setStatus("Server membalas bukan JSON saat membuat alamat. Tekan TES KONEKSI untuk memeriksa Worker.")
                return@runBg
            }
            val address = obj.optString("address")
            val jwt = obj.optString("jwt")
            val parts = OwnDomainLogic.splitAddress(address)
            if (address.isEmpty() || jwt.isEmpty() || parts == null) {
                setStatus("Server tidak mengembalikan alamat/token yang valid. Tekan TES KONEKSI untuk memeriksa Worker.")
                return@runBg
            }
            val acc = JSONObject().apply {
                put("address", address)
                put("password", password)
                put("provider", PROVIDER_OWN)
                put("login", parts.first)
                put("domain", parts.second)
                put("token", jwt)
                put("worker_url", workerUrl)
            }
            accounts.add(acc)
            currentIndex = accounts.size - 1
            saveAccounts()
            runOnUiThread {
                updateAddressView()
                updateAccountsView()
                setStatus("Alamat awet dibuat: $address — tersimpan di HP, bisa dibuka lagi kapan saja.")
                toast("Alamat Domain Sendiri dibuat — salin dari kartu di atas.")
            }
            refreshInbox(silent = true)
        }
    }

    /** v1.2 — cek apakah nama sudah dipakai (1secmail / TempMail.plus).
     *  true = inbox nama itu sudah berisi email (sudah dipakai orang lain),
     *  false = inbox kosong (kemungkinan besar belum dipakai),
     *  null = tidak bisa dicek (internet/server gagal). Jujur: untuk
     *  provider ini tidak ada API "cek nama" — inbox berisi adalah satu-
     *  satunya sinyal yang bisa dicek, dan nama yang inbox-nya masih kosong
     *  tetap BISA dipakai orang lain di saat yang sama. */
    private fun isNameTaken(login: String, domain: String): Boolean? {
        return try {
            when (provider) {
                PROVIDER_ONESEC -> {
                    val (code, text) = httpFull(
                        ONESEC_BASE + "?action=getMessages&login=$login&domain=$domain", "GET"
                    )
                    if (code != 200) return null
                    JSONArray(text.trim()).length() > 0
                }
                PROVIDER_PLUS -> {
                    val enc = URLEncoder.encode("$login@$domain", "UTF-8")
                    val (code, text) = httpFull(PLUS_BASE + "mails?email=$enc", "GET")
                    if (code != 200) return null
                    // v1.5: result:false (misal mailbox diproteksi / minta
                    // verifikasi) bukan berarti inbox kosong — tidak bisa dicek.
                    val obj = JSONObject(text.trim())
                    if (!obj.optBoolean("result", true)) return null
                    val list = obj.optJSONArray("mail_list") ?: JSONArray()
                    list.length() > 0
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun copyAddress() {
        val acc = accounts.getOrNull(currentIndex) ?: run {
            toast("Belum ada alamat — buat dulu.")
            return
        }
        copyToClipboard("alamat temp mail", acc.optString("address"))
        toast("Alamat disalin: ${acc.optString("address")}")
    }

    private fun copyPassword() {
        val acc = accounts.getOrNull(currentIndex) ?: run {
            toast("Belum ada alamat — buat dulu.")
            return
        }
        copyToClipboard("sandi temp mail", acc.optString("password"))
        toast("Sandi disalin.")
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /** Dialog alamat + sandi alamat aktif, dengan tombol salin masing-masing. */
    private fun showPasswordDialog() {
        val acc = accounts.getOrNull(currentIndex) ?: run {
            toast("Belum ada alamat — buat dulu.")
            return
        }
        val address = acc.optString("address")
        val password = acc.optString("password")
        val view = TextView(this).apply {
            text = "Alamat:\n$address\n\nSandi akun temp mail:\n$password\n\n" +
                "Sandi ini hanya untuk akun temp mail-nya — pakai saat situs " +
                "meminta sandi untuk alamat ini. BUKAN sandi situs tempat kamu daftar."
            textSize = 16f
            typeface = Typeface.MONOSPACE
            setPadding(32, 24, 32, 24)
        }
        val scroll = ScrollView(this).apply { addView(view) }
        AlertDialog.Builder(this)
            .setTitle("Alamat & Sandi")
            .setView(scroll)
            .setPositiveButton("SALIN ALAMAT") { _, _ -> copyAddress() }
            .setNeutralButton("SALIN SANDI") { _, _ -> copyPassword() }
            .setNegativeButton("Tutup", null)
            .show()
    }


    // ---------- OTP (v1.4) ----------

    /** Bersihkan HTML jadi teks polos sebelum cari kode OTP. */
    private fun stripHtml(text: String): String {
        return text
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
    }

    /** Ekstrak kode OTP dari teks email.
     *  Prioritas: (1) angka 4-8 digit di dekat kata code/kode/OTP/
     *  verification/verifikasi/pin; (2) angka 6 digit berdiri sendiri;
     *  (3) angka 5 / 7-8 digit berdiri sendiri. Angka 4 digit hanya
     *  diterima kalau dekat kata kunci — supaya tahun (2026) atau
     *  potongan nomor lain tidak salah dianggap OTP. Mengembalikan
     *  null kalau tidak ada kandidat yang meyakinkan. */
    private fun extractOtp(raw: String): String? {
        val text = stripHtml(raw)
        // (1) dekat kata kunci — jarak maks ~30 karakter non-digit.
        val nearKeyword = Regex(
            "(?i)(?:otp|kode|code|verification|verifikasi|pin)[^0-9]{0,30}(\\d{4,8})"
        ).find(text)?.groupValues?.getOrNull(1)
        if (nearKeyword != null) return nearKeyword
        // (2) 6 digit berdiri sendiri (paling umum untuk OTP) — tapi
        // lewati angka yang jelas-jelas harga/total (misal "total 150000").
        Regex("(?<!\\d)(\\d{6})(?!\\d)").findAll(text).forEach { m ->
            val before = text.substring(0, m.range.first).takeLast(20).lowercase()
            if (!before.contains("total") && !before.contains("harga") &&
                !before.contains("price") && !before.contains("amount") &&
                !before.contains("rp") && !before.contains("$")
            ) return m.groupValues[1]
        }
        // (3) 5 atau 7-8 digit berdiri sendiri (aturan harga yang sama).
        Regex("(?<!\\d)(\\d{5}|\\d{7,8})(?!\\d)").findAll(text).forEach { m ->
            val before = text.substring(0, m.range.first).takeLast(20).lowercase()
            if (!before.contains("total") && !before.contains("harga") &&
                !before.contains("price") && !before.contains("amount") &&
                !before.contains("rp") && !before.contains("$")
            ) return m.groupValues[1]
        }
        return null
    }

    // ---------- inbox ----------

    /** Normalisasi satu email ke bentuk umum: id, from, subject, date, seen. */
    private fun normMessage(id: String, from: String, subject: String, date: String, seen: Boolean): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("from", from)
            put("subject", subject)
            put("date", date)
            put("seen", seen)
        }
    }

    /** v1.3 — cek inbox secara paksa dan laporkan hasilnya dengan jujur:
     *  provider, alamat, HTTP code, jumlah email, atau pesan error.
     *  Dipakai tombol TES INBOX supaya user bisa lihat app-nya benar-benar
     *  mengecek server atau tidak. */
    private fun testInbox() {
        val acc = accounts.getOrNull(currentIndex) ?: run {
            toast("Belum ada alamat — buat dulu.")
            return
        }
        setStatus("TES INBOX: mengecek ${acc.optString("provider")} untuk ${acc.optString("address")} …")
        refreshInbox(silent = false, isTest = true)
    }

    /** v1.3 — catat hasil cek terakhir (jam + jumlah / error + HTTP code)
     *  dan tampilkan di atas inbox. Dipanggil dari thread UI. */
    private fun updateLastCheck(count: Int?, httpCode: Int, error: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale("id")).format(Date())
        lastCheckText = if (error.isNotEmpty()) {
            "Terakhir dicek: $time • GAGAL ($error)" +
                if (httpCode >= 0) " • HTTP $httpCode" else ""
        } else {
            "Terakhir dicek: $time • ${count ?: 0} email" +
                if (httpCode >= 0) " • HTTP $httpCode" else ""
        }
        lastCheckView?.text = lastCheckText
        lastCheckCode = httpCode
        lastCheckError = error
    }

    /** v1.3 — versi updateLastCheck yang aman dipanggil dari thread latar. */
    private fun updateLastCheckUi(httpCode: Int, error: String) {
        runOnUiThread { updateLastCheck(null, httpCode, error) }
    }

    private fun refreshInbox(silent: Boolean, isTest: Boolean = false) {
        val acc = accounts.getOrNull(currentIndex) ?: run {
            if (!silent) toast("Belum ada alamat — buat dulu.")
            return
        }
        // v1.4: jangan tumpuk refresh — auto-refresh 5 detik bisa
        // bertabrakan dengan refresh manual / TES INBOX kalau server lambat.
        // Pakai timestamp (bukan boolean) supaya tidak pernah macet kalau
        // sebuah refresh gagal di tengah jalan.
        val nowMs = System.currentTimeMillis()
        if (!isTest && nowMs - lastRefreshStartMs < REFRESH_MS) return
        lastRefreshStartMs = nowMs
        if (!silent) setStatus("Memuat inbox…")
        val prov = acc.optString("provider", PROVIDER_MAILTM)
        val login = acc.optString("login")
        val domain = acc.optString("domain")
        val address = acc.optString("address")
        // v1.5 — diagnosa: tampilkan provider + alamat yang sedang dicek,
        // supaya user bisa lihat app-nya mengecek alamat yang benar.
        runOnUiThread {
            diagView?.text = "Dicek: ${providerLabel(prov)} • $address"
        }
        runBg {
            val list = mutableListOf<JSONObject>()
            // v1.3 — catat HTTP code + error supaya kegagalan tidak lagi
            // diam-diam (dulu auto-refresh silent menelan semua error dan
            // user hanya melihat "Inbox kosong" selamanya).
            var httpCode = -1
            var fetchError = ""
            try {
                when (prov) {
                    PROVIDER_ONESEC -> {
                        val (code, text) = httpFull(
                            ONESEC_BASE + "?action=getMessages&login=$login&domain=$domain", "GET"
                        )
                        httpCode = code
                        if (code != 200) {
                            fetchError = "server 1secmail tidak merespons"
                            if (!silent) setStatus("Gagal muat inbox ($fetchError, HTTP $code). Coba pindah provider ke TempMail.plus.")
                            updateLastCheckUi(httpCode, fetchError)
                            return@runBg
                        }
                        // v1.3 guard: 1secmail kadang menutup koneksi dan
                        // mengembalikan balasan kosong / bukan JSON — itu
                        // dulu membuat JSONArray(...) melempar dan inbox
                        // kosong tanpa penjelasan.
                        if (!text.trim().startsWith("[")) {
                            fetchError = "server 1secmail tidak merespons (balasan bukan JSON)"
                            if (!silent) setStatus("Gagal muat inbox ($fetchError). Coba pindah provider ke TempMail.plus.")
                            updateLastCheckUi(httpCode, fetchError)
                            return@runBg
                        }
                        val arr = JSONArray(text.trim())
                        for (i in 0 until arr.length()) {
                            val m = arr.getJSONObject(i)
                            val id = m.optString("id")
                            list.add(normMessage(
                                id,
                                m.optString("from", "?"),
                                m.optString("subject", "(tanpa subjek)"),
                                m.optString("date", ""),
                                readIds.contains(id)
                            ))
                        }
                    }
                    PROVIDER_PLUS -> {
                        val enc = URLEncoder.encode(address, "UTF-8")
                        val (code, text) = httpFull(PLUS_BASE + "mails?email=$enc", "GET")
                        httpCode = code
                        if (code != 200) {
                            fetchError = "server TempMail.plus tidak merespons"
                            if (!silent) setStatus("Gagal muat inbox ($fetchError, HTTP $code). Periksa internet lalu tekan Refresh.")
                            updateLastCheckUi(httpCode, fetchError)
                            runOnUiThread {
                                diagView?.text = "Dicek: TempMail.plus • $address • GAGAL ($fetchError, HTTP $code)"
                            }
                            return@runBg
                        }
                        // v1.5: TempMail.plus bisa mengembalikan HTTP 200
                        // dengan result:false (misal mailbox diproteksi
                        // PIN / diminta verifikasi robot, err 1021/1022)
                        // — itu BUKAN inbox kosong, itu error. Dulu:
                        // mail_list tidak ada → dianggap 0 email diam-diam.
                        val plusObj = JSONObject(text.trim())
                        if (!plusObj.optBoolean("result", true)) {
                            val errCode = plusObj.optJSONObject("err")?.optInt("code", -1) ?: -1
                            fetchError = "server meminta verifikasi (kode $errCode) — buka tempmail.plus di browser sekali, lalu coba lagi"
                            if (!silent) setStatus("Gagal muat inbox ($fetchError).")
                            updateLastCheckUi(httpCode, fetchError)
                            runOnUiThread {
                                diagView?.text = "Dicek: TempMail.plus • $address • GAGAL ($fetchError)"
                            }
                            return@runBg
                        }
                        val mailList = plusObj.optJSONArray("mail_list") ?: JSONArray()
                        for (i in 0 until mailList.length()) {
                            val m = mailList.getJSONObject(i)
                            val id = m.optString("mail_id")
                            list.add(normMessage(
                                id,
                                m.optString("from_mail", "?"),
                                m.optString("subject", "(tanpa subjek)"),
                                m.optString("time", ""),
                                !m.optBoolean("is_new", false)
                            ))
                        }
                    }
                    PROVIDER_OWN -> {
                        // v1.6 — GET /api/parsed_mails?limit=20&offset=0
                        // dengan Bearer JWT alamat (tersimpan per alamat).
                        val workerUrl = acc.optString("worker_url")
                            .ifEmpty { prefs.getString(KEY_WORKER_URL, "") ?: "" }
                        if (workerUrl.isEmpty() || acc.optString("token").isEmpty()) {
                            fetchError = "pengaturan Domain Sendiri belum lengkap"
                            if (!silent) setStatus("Gagal muat inbox ($fetchError). Isi Worker URL di kartu DOMAIN SENDIRI lalu TES KONEKSI.")
                            updateLastCheckUi(-1, fetchError)
                            return@runBg
                        }
                        val (code, text) = httpFull(
                            "$workerUrl/api/parsed_mails?limit=20&offset=0", "GET",
                            token = acc.optString("token")
                        )
                        httpCode = code
                        if (code != 200) {
                            fetchError = OwnDomainLogic.friendlyError(code, text, "memuat inbox")
                            if (!silent) setStatus("Gagal muat inbox Domain Sendiri (HTTP $code). $fetchError")
                            updateLastCheckUi(httpCode, fetchError)
                            runOnUiThread {
                                diagView?.text = "Dicek: Domain Sendiri • $address • GAGAL (HTTP $code)"
                            }
                            return@runBg
                        }
                        val results = JSONObject(text.trim())
                            .optJSONArray("results") ?: JSONArray()
                        for (i in 0 until results.length()) {
                            val m = results.getJSONObject(i)
                            val id = m.optString("id")
                            list.add(normMessage(
                                id,
                                m.optString("sender").ifEmpty { m.optString("source", "?") },
                                m.optString("subject", "(tanpa subjek)"),
                                m.optString("created_at", ""),
                                readIds.contains(id)
                            ))
                        }
                    }
                    else -> { // mail.tm
                        var (code, text) = httpMailtm(
                            "GET", "/messages", token = acc.optString("token")
                        )
                        httpCode = code
                        if (code == 401) {
                            // v1.3 — token mail.tm kedaluwarsa: login ulang
                            // dengan alamat + sandi tersimpan, lalu coba
                            // sekali lagi. Dulu: 401 langsung gagal dan
                            // inbox kosong selamanya sampai alamat dibuat
                            // ulang.
                            val (code2, text2) = httpMailtm(
                                "POST", "/token",
                                body = JSONObject().apply {
                                    put("address", address)
                                    put("password", acc.optString("password"))
                                }
                            )
                            if (code2 == 200) {
                                val newToken = JSONObject(text2).optString("token")
                                if (newToken.isNotEmpty()) {
                                    acc.put("token", newToken)
                                    saveAccounts()
                                    val retry = httpMailtm(
                                        "GET", "/messages", token = newToken
                                    )
                                    code = retry.first
                                    text = retry.second
                                    httpCode = code
                                }
                            }
                        }
                        if (code != 200) {
                            fetchError = "server mail.tm tidak merespons"
                            if (!silent) setStatus("Gagal muat inbox ($fetchError, HTTP $code). Periksa internet lalu tekan Refresh.")
                            updateLastCheckUi(httpCode, fetchError)
                            return@runBg
                        }
                        val members = parseMailtmMessages(text)
                        for (i in 0 until members.length()) {
                            val m = members.getJSONObject(i)
                            list.add(normMessage(
                                m.optString("id"),
                                m.optJSONObject("from")?.optString("address") ?: "?",
                                m.optString("subject", "(tanpa subjek)"),
                                m.optString("createdAt", ""),
                                m.optBoolean("seen", false)
                            ))
                        }
                    }
                }
            } catch (_: Exception) {
                fetchError = "tidak bisa terhubung ke server"
                if (!silent) setStatus("Gagal muat inbox ($fetchError). Periksa internet lalu tekan Refresh.")
                updateLastCheckUi(httpCode, fetchError)
                return@runBg
            }
            // Deteksi email baru: id yang belum pernah terlihat sebelumnya.
            // Muat pertama kali tidak dianggap "baru" (supaya tidak bunyi terus).
            val newOnes = list.filter { !knownIds.contains(it.optString("id")) }
            val isFirstLoad = knownIds.isEmpty()
            messages = list
            runOnUiThread {
                // v1.3 — catat hasil cek terakhir (jam + jumlah email).
                updateLastCheck(list.size, httpCode, "")
                if (isTest) {
                    toast("TES INBOX: server merespons (HTTP $httpCode), ${list.size} email di $address.")
                }
                val unread = messages.count { !it.optBoolean("seen", false) }
                inboxHeaderView.text = if (messages.isEmpty()) {
                    "Inbox kosong"
                } else {
                    "${messages.size} email  •  $unread belum dibaca"
                }
                // v1.5 — diagnosa HTTP 200 + 0 email: server merespons,
                // tapi memang tidak ada email untuk alamat ini. Bukan bug
                // parsing — emailnya tidak pernah sampai ke server (cek
                // folder Terkirim Gmail, pastikan alamat persis, coba
                // domain lain seperti mailto.plus).
                if (messages.isEmpty()) {
                    diagView?.text = if (prov == PROVIDER_OWN) {
                        "Dicek: Domain Sendiri • $address • 0 email (HTTP $httpCode) — Worker merespons, tapi belum ada email untuk alamat ini. Tes kirim dari Gmail ke alamat ini; kalau tidak masuk, cek Email Routing catch-all di Cloudflare sudah mengarah ke Worker dan record MX domain sudah aktif."
                    } else {
                        "Dicek: ${providerLabel(prov)} • $address • 0 email (HTTP $httpCode) — server merespons, tapi belum ada email untuk alamat ini. Kirim ulang dari Gmail, cek folder Terkirim di Gmail (ada pesan gagal terkirim?), pastikan alamatnya persis sama seperti di kartu atas. Kalau tetap kosong, coba buat alamat baru di domain mailto.plus."
                    }
                    if (prov == PROVIDER_ONESEC) {
                        setStatus("Inbox kosong — alamat ini masih di 1secmail (servernya sering tidak merespons). Buat alamat BARU di TempMail.plus.")
                    }
                } else {
                    diagView?.text = "Dicek: ${providerLabel(prov)} • $address • ${messages.size} email (HTTP $httpCode)"
                }
                messageAdapter = ArrayAdapter(
                    this, android.R.layout.simple_list_item_1,
                    messages.map { m ->
                        val badge = if (m.optBoolean("seen", false)) "✓ " else "🆕 BARU  "
                        // v1.4: kode OTP dari subjek langsung terlihat di daftar.
                        val otpInSubject = extractOtp(m.optString("subject", ""))
                        val otpLine = if (otpInSubject != null) "\n🔑 Kode OTP: $otpInSubject" else ""
                        "$badge${m.optString("subject", "(tanpa subjek)")}\n${m.optString("from", "?")} • ${formatDate(m.optString("date"))}$otpLine"
                    }
                )
                messagesView.adapter = messageAdapter
                setStatus(
                    if (messages.isEmpty()) "Inbox kosong — belum ada email masuk."
                    else "${messages.size} email di inbox, $unread belum dibaca."
                )
                // Banner + notifikasi sistem hanya untuk email yang benar-benar baru.
                if (!isFirstLoad && newOnes.isNotEmpty()) {
                    val newest = newOnes.first()
                    val from = newest.optString("from", "?")
                    val subject = newest.optString("subject", "(tanpa subjek)")
                    // v1.4: kalau subjek mengandung kode, tampilkan di banner.
                    val otpInSubject = extractOtp(subject)
                    val otpLine = if (otpInSubject != null) "\n🔑 Kode OTP: $otpInSubject" else ""
                    lastNewMessage = newest
                    lastNewPos = messages.indexOfFirst { it.optString("id") == newest.optString("id") }
                    bannerView.text = "📬 Email baru!\n$from\n$subject$otpLine\n(Ketuk untuk buka)"
                    bannerView.visibility = View.VISIBLE
                    showSystemNotification(from, subject, if (otpInSubject != null) "Kode OTP: $otpInSubject" else "")
                    toast("Email baru: $subject" + if (otpInSubject != null) " — kode $otpInSubject" else "")
                }
                // Catat semua id yang sudah terlihat.
                knownIds.addAll(list.map { it.optString("id") })
            }
        }
    }

    /** Parse daftar pesan mail.tm: object hydra ATAU JSONArray mentah. */
    private fun parseMailtmMessages(text: String): JSONArray {
        val trimmed = text.trim()
        return try {
            if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).optJSONArray("hydra:member") ?: JSONArray()
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun openMessage(pos: Int) {
        val msg = messages.getOrNull(pos) ?: return
        val acc = accounts.getOrNull(currentIndex) ?: return
        val id = msg.optString("id")
        val prov = acc.optString("provider", PROVIDER_MAILTM)
        setStatus("Membuka email…")
        runBg {
            var from = msg.optString("from", "?")
            var subject = msg.optString("subject", "(tanpa subjek)")
            var bodyText: String
            try {
                when (prov) {
                    PROVIDER_ONESEC -> {
                        val login = acc.optString("login")
                        val domain = acc.optString("domain")
                        val (code, text) = httpFull(
                            ONESEC_BASE + "?action=readMessage&login=$login&domain=$domain&id=$id", "GET"
                        )
                        if (code != 200) {
                            setStatus("Gagal buka email. Periksa internet lalu coba lagi.")
                            return@runBg
                        }
                        val obj = JSONObject(text.trim())
                        from = obj.optString("from", from)
                        subject = obj.optString("subject", subject)
                        bodyText = obj.optString("textBody").ifEmpty {
                            obj.optString("body").ifEmpty {
                                val html = obj.optString("htmlBody")
                                if (html.isEmpty()) "(isi kosong)"
                                else Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
                            }
                        }
                    }
                    PROVIDER_PLUS -> {
                        val enc = URLEncoder.encode(acc.optString("address"), "UTF-8")
                        val (code, text) = httpFull(PLUS_BASE + "mails/$id?email=$enc", "GET")
                        if (code != 200) {
                            setStatus("Gagal buka email. Periksa internet lalu coba lagi.")
                            return@runBg
                        }
                        val obj = JSONObject(text.trim())
                        from = obj.optString("from", from)
                        subject = obj.optString("subject", subject)
                        bodyText = obj.optString("text").ifEmpty {
                            val html = obj.optString("html")
                            if (html.isEmpty()) "(isi kosong)"
                            else Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
                        }
                    }
                    PROVIDER_OWN -> {
                        // v1.6 — GET /api/parsed_mail/{id} Bearer JWT.
                        val workerUrl = acc.optString("worker_url")
                            .ifEmpty { prefs.getString(KEY_WORKER_URL, "") ?: "" }
                        val (code, resp) = httpFull(
                            "$workerUrl/api/parsed_mail/$id", "GET",
                            token = acc.optString("token")
                        )
                        if (code != 200) {
                            setStatus("Gagal buka email (HTTP $code). " +
                                OwnDomainLogic.friendlyError(code, resp, "membuka email"))
                            return@runBg
                        }
                        val obj = JSONObject(resp.trim())
                        from = obj.optString("sender").ifEmpty { obj.optString("source", from) }
                        subject = obj.optString("subject", subject)
                        bodyText = obj.optString("text").ifEmpty {
                            val html = obj.optString("html")
                            if (html.isEmpty()) "(isi kosong)"
                            else Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
                        }
                    }
                    else -> { // mail.tm
                        val (code, resp) = httpMailtm(
                            "GET", "/messages/$id", token = acc.optString("token")
                        )
                        if (code != 200) {
                            setStatus("Gagal buka email. Periksa internet lalu coba lagi.")
                            return@runBg
                        }
                        val obj = JSONObject(resp)
                        bodyText = obj.optString("text").ifEmpty {
                            val html = obj.optString("html")
                            if (html.isEmpty()) "(isi kosong)"
                            else Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
                        }
                        from = obj.optJSONObject("from")?.optString("address") ?: from
                        subject = obj.optString("subject", subject)
                    }
                }
            } catch (_: Exception) {
                setStatus("Gagal buka email. Periksa internet lalu coba lagi.")
                return@runBg
            }
            runOnUiThread {
                msg.put("seen", true)
                readIds.add(id)
                saveReadIds()
                if (lastNewMessage?.optString("id") == id) bannerView.visibility = View.GONE
                // v1.4: ekstrak kode OTP dari isi email, tampilkan BESAR.
                val otp = extractOtp(bodyText) ?: extractOtp(subject)
                val body = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(32, 24, 32, 24)
                }
                if (otp != null) {
                    body.addView(TextView(this).apply {
                        text = "🔑 KODE OTP"
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(accent)
                    })
                    body.addView(TextView(this).apply {
                        text = otp
                        textSize = 34f
                        typeface = Typeface.MONOSPACE
                        setTypeface(null, Typeface.BOLD)
                        setPadding(0, 4, 0, 4)
                    })
                    body.addView(TextView(this).apply {
                        text = "Ketuk SALIN KODE di bawah untuk menyalin kode ini."
                        textSize = 13f
                        setPadding(0, 0, 0, 16)
                    })
                }
                body.addView(TextView(this).apply {
                    text = "Dari: $from\nSubjek: $subject\n\n$bodyText"
                    textSize = 15f
                })
                val scroll = ScrollView(this).apply { addView(body) }
                val dialogBuilder = AlertDialog.Builder(this)
                    .setTitle(subject)
                    .setView(scroll)
                    .setPositiveButton("Tutup", null)
                if (otp != null) {
                    dialogBuilder.setNeutralButton("SALIN KODE") { _, _ ->
                        copyToClipboard("kode OTP", otp)
                        toast("Kode OTP disalin: $otp")
                    }
                }
                dialogBuilder.show()
                messageAdapter?.notifyDataSetChanged()
                if (prov == PROVIDER_MAILTM) {
                    runBg {
                        httpMailtm("PATCH", "/messages/$id", token = acc.optString("token"),
                            body = JSONObject().apply { put("seen", true) })
                    }
                }
            }
        }
    }

    private fun deleteCurrentAccount() {
        val acc = accounts.getOrNull(currentIndex) ?: run {
            toast("Belum ada alamat.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Hapus alamat ini?")
            .setMessage("${acc.optString("address")}\n\nEmail di alamat ini akan hilang. Lanjutkan?")
            .setPositiveButton("Hapus") { _, _ ->
                if (acc.optString("provider") == PROVIDER_MAILTM) {
                    val token = acc.optString("token")
                    runBg { httpMailtm("DELETE", "/accounts/me", token = token) }
                }
                if (acc.optString("provider") == PROVIDER_OWN) {
                    // v1.6 — DELETE /api/delete_address Bearer JWT:
                    // alamat + emailnya dihapus dari D1 pengguna.
                    val workerUrl = acc.optString("worker_url")
                        .ifEmpty { prefs.getString(KEY_WORKER_URL, "") ?: "" }
                    val token = acc.optString("token")
                    if (workerUrl.isNotEmpty() && token.isNotEmpty()) {
                        runBg { httpFull("$workerUrl/api/delete_address", "DELETE", token = token) }
                    }
                }
                // 1secmail & TempMail.plus: tidak ada API hapus — hapus lokal saja.
                accounts.removeAt(currentIndex)
                currentIndex = if (accounts.isEmpty()) -1 else 0
                saveAccounts()
                messages = emptyList()
                messagesView.adapter = null
                updateAddressView()
                updateAccountsView()
                setStatus("Alamat dihapus.")
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun formatDate(raw: String): String {
        if (raw.isEmpty()) return ""
        // ISO: potong ke 19 karakter pertama ("2026-12-08T10:00:00").
        val iso = if (raw.length >= 19 && raw[10] == 'T') raw.substring(0, 19) else raw
        val attempts = listOf(
            "yyyy-MM-dd'T'HH:mm:ss" to iso,
            "yyyy-MM-dd HH:mm:ss" to raw,
            "EEE, dd MMM yyyy HH:mm:ss Z" to raw
        )
        for ((pattern, input) in attempts) {
            try {
                val parser = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date: Date = parser.parse(input) ?: continue
                return SimpleDateFormat("dd MMM HH:mm", Locale("id")).format(date)
            } catch (_: Exception) {
                continue
            }
        }
        return raw
    }
}
