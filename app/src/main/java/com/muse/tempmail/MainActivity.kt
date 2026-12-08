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
import android.widget.ArrayAdapter
import android.widget.Button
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

/**
 * Temp Mail v1 — buatan sendiri dari API publik gratis mail.tm.
 *
 * Tampilan modern: kartu membulat, aksen teal, tombol besar, ikut mode
 * gelap/terang sistem (Theme.Material.DayNight).
 *
 * - Tanpa iklan, tanpa tracker, tanpa akun, tanpa premium lock.
 * - Alamat temp mail itu PUBLIK: siapa pun yang tahu alamatnya bisa
 *   membaca inbox-nya. Jangan dipakai untuk bank / akun utama / OTP sensitif.
 * - API mail.tm gratis, tanpa API key: GET /domains, POST /accounts,
 *   POST /token, GET /messages, GET /messages/{id}.
 * - Tiap alamat dibuat dengan SANDI ACAK YANG KUAT (12 karakter:
 *   huruf besar + kecil + angka + simbol) untuk akun mail.tm-nya.
 *   Sandi itu DITAMPILKAN di layar bersama alamatnya, bisa disalin
 *   (SALIN SANDI), dan tersimpan bersama alamatnya — jadi user bisa
 *   memakai alamat + sandi itu saat daftar di situs lain.
 *   Sandi ini HANYA untuk akun temp mail-nya, BUKAN sandi situs tempat daftar.
 * - Alamat, sandi & token disimpan lokal di SharedPreferences (private) di HP.
 *
 * Alternatif yang dicatat (belum dipakai di v1): Cloudflare temp mail
 * (dreamhunter2333/cloudflare_temp_email) — butuh domain + Workers sendiri.
 */
class MainActivity : Activity() {

    companion object {
        private const val BASE = "https://api.mail.tm"
        private const val PREFS = "tempmail"
        private const val KEY_ACCOUNTS = "accounts_json"
        private const val KEY_CURRENT = "current_index"
        private const val REFRESH_MS = 10_000L // inbox dicek tiap 10 detik
        private const val NOTIF_CHANNEL = "tempmail_baru"
        private const val NOTIF_ID = 1001
        private const val REQ_NOTIF = 2001
        private const val ACCENT = "#0D9488" // teal
        private const val ACCENT_DARK = "#14B8A6"
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var addressView: TextView
    private lateinit var passwordView: TextView
    private lateinit var statusView: TextView
    private lateinit var domainSpinner: Spinner
    private lateinit var messagesView: ListView
    private lateinit var accountsView: TextView
    private lateinit var bannerView: TextView
    private lateinit var inboxHeaderView: TextView
    private var knownIds: MutableSet<String> = mutableSetOf()
    private var lastNewMessage: JSONObject? = null
    private var lastNewPos: Int = -1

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
        loadAccounts()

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
            text = "Sandi dibuat otomatis saat alamat dibuat (12 karakter: huruf besar + kecil + angka + simbol). Tersimpan bersama alamatnya — bisa dilihat & disalin lagi kapan saja."
            textSize = 12f
            setPadding(0, 4, 0, 0)
        })
        root.addView(addressCard)

        statusView = TextView(this).apply { textSize = 14f; setPadding(0, 8, 0, 0) }
        root.addView(statusView)

        root.addView(TextView(this).apply {
            text = "Domain:"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 20, 0, 4)
        })
        domainSpinner = Spinner(this)
        root.addView(domainSpinner)

        root.addView(primaryButton("＋  BUAT ALAMAT BARU") { createAccount() })
        root.addView(button("SALIN ALAMAT") { copyAddress() })
        root.addView(button("SALIN SANDI") { copyPassword() })
        root.addView(button("LIHAT SANDI") { showPasswordDialog() })
        root.addView(button("⟳  REFRESH INBOX") { refreshInbox(silent = false) })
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
            text = "Otomatis refresh tiap 10 detik — ketuk email untuk membukanya."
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
            text = "Sumber: API publik gratis mail.tm (api.mail.tm). " +
                "Email di mail.tm biasanya terhapus otomatis setelah beberapa hari. " +
                "Alternatif: Cloudflare temp mail (butuh domain sendiri) — belum di v1."
            textSize = 12f
            setPadding(0, 24, 0, 0)
        })

        updateAccountsView()
        updateAddressView()
        fetchDomains()
        requestNotifPermission()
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
                (if (i == currentIndex) "▶ " else "    ") + a.optString("address")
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

    // ---------- HTTP (tanpa library tambahan) ----------

    private fun http(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null
    ): Pair<Int, String> {
        val conn = (URL(BASE + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 20_000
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

    private fun runBg(block: () -> Unit) {
        Thread {
            try {
                block()
            } catch (e: Exception) {
                setStatus("Gagal: ${e.message ?: e.javaClass.simpleName} — periksa internet.")
            }
        }.start()
    }

    // ---------- mail.tm ----------

    private fun fetchDomains() {
        setStatus("Mengambil daftar domain…")
        runBg {
            val (code, text) = http("GET", "/domains")
            if (code != 200) {
                setStatus("Gagal ambil domain (HTTP $code). Coba Refresh.")
                return@runBg
            }
            val members = JSONObject(text).optJSONArray("hydra:member") ?: JSONArray()
            val list = mutableListOf<String>()
            for (i in 0 until members.length()) {
                val d = members.getJSONObject(i)
                if (d.optBoolean("isActive", true)) list.add(d.optString("domain"))
            }
            domains = list
            runOnUiThread {
                domainSpinner.adapter = ArrayAdapter(
                    this, android.R.layout.simple_spinner_dropdown_item, domains
                )
                setStatus(
                    if (domains.isEmpty()) "Tidak ada domain aktif."
                    else "Domain tersedia: ${domains.joinToString(", ")}"
                )
            }
        }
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

    private fun createAccount() {
        val domain = domainSpinner.selectedItem as? String
        if (domain.isNullOrEmpty()) {
            toast("Domain belum dimuat — tunggu sebentar lalu coba lagi.")
            fetchDomains()
            return
        }
        val address = "${randomName()}@$domain"
        val password = randomPassword()
        setStatus("Membuat $address …")
        runBg {
            val (code, _) = http(
                "POST", "/accounts",
                body = JSONObject().apply {
                    put("address", address)
                    put("password", password)
                }
            )
            if (code !in 200..299) {
                setStatus("Gagal buat alamat (HTTP $code). Coba lagi.")
                return@runBg
            }
            val (code2, text2) = http(
                "POST", "/token",
                body = JSONObject().apply {
                    put("address", address)
                    put("password", password)
                }
            )
            if (code2 != 200) {
                setStatus("Alamat dibuat tapi login gagal (HTTP $code2).")
                return@runBg
            }
            val token = JSONObject(text2).optString("token")
            val acc = JSONObject().apply {
                put("address", address)
                put("password", password)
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

    private fun refreshInbox(silent: Boolean) {
        val acc = accounts.getOrNull(currentIndex) ?: run {
            if (!silent) toast("Belum ada alamat — buat dulu.")
            return
        }
        if (!silent) setStatus("Memuat inbox…")
        runBg {
            val (code, text) = http("GET", "/messages", token = acc.optString("token"))
            if (code != 200) {
                if (!silent) setStatus("Gagal muat inbox (HTTP $code).")
                return@runBg
            }
            val members = JSONObject(text).optJSONArray("hydra:member") ?: JSONArray()
            val list = mutableListOf<JSONObject>()
            for (i in 0 until members.length()) list.add(members.getJSONObject(i))
            // Deteksi email baru: id yang belum pernah terlihat sebelumnya.
            // Muat pertama kali tidak dianggap "baru" (supaya tidak bunyi terus).
            val newOnes = list.filter { !knownIds.contains(it.optString("id")) }
            val isFirstLoad = knownIds.isEmpty()
            val previousCount = messages.size
            messages = list
            runOnUiThread {
                val unread = messages.count { !it.optBoolean("seen", false) }
                inboxHeaderView.text = if (messages.isEmpty()) {
                    "Inbox kosong"
                } else {
                    "${messages.size} email  •  $unread belum dibaca"
                }
                messageAdapter = ArrayAdapter(
                    this, android.R.layout.simple_list_item_1,
                    messages.map { m ->
                        val from = m.optJSONObject("from")?.optString("address") ?: "?"
                        val badge = if (m.optBoolean("seen", false)) "✓ " else "🆕 BARU  "
                        "$badge${m.optString("subject", "(tanpa subjek)")}\n$from • ${formatDate(m.optString("createdAt"))}"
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
                    val from = newest.optJSONObject("from")?.optString("address") ?: "?"
                    val subject = newest.optString("subject", "(tanpa subjek)")
                    val snippet = newest.optString("intro", "").take(80)
                    lastNewMessage = newest
                    lastNewPos = messages.indexOfFirst { it.optString("id") == newest.optString("id") }
                    bannerView.text = "📬 Email baru!\n$from\n$subject\n$snippet\n(Ketuk untuk buka)"
                    bannerView.visibility = View.VISIBLE
                    showSystemNotification(from, subject, snippet)
                    toast("Email baru: $subject")
                }
                // Catat semua id yang sudah terlihat.
                knownIds.addAll(list.map { it.optString("id") })
                // Ganti alamat → reset penanda supaya inbox alamat baru dimuat bersih.
                if (previousCount == 0 && isFirstLoad) knownIds.addAll(list.map { it.optString("id") })
            }
        }
    }

    private fun openMessage(pos: Int) {
        val msg = messages.getOrNull(pos) ?: return
        val acc = accounts.getOrNull(currentIndex) ?: return
        val id = msg.optString("id")
        setStatus("Membuka email…")
        runBg {
            val (code, resp) = http("GET", "/messages/$id", token = acc.optString("token"))
            if (code != 200) {
                setStatus("Gagal buka email (HTTP $code).")
                return@runBg
            }
            val obj = JSONObject(resp)
            val bodyText = obj.optString("text").ifEmpty {
                val html = obj.optString("html")
                if (html.isEmpty()) "(isi kosong)"
                else Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
            }
            val from = obj.optJSONObject("from")?.optString("address") ?: "?"
            val subject = obj.optString("subject", "(tanpa subjek)")
            runOnUiThread {
                msg.put("seen", true)
                if (lastNewMessage?.optString("id") == id) bannerView.visibility = View.GONE
                val view = TextView(this).apply {
                    text = "Dari: $from\nSubjek: $subject\n\n$bodyText"
                    textSize = 15f
                    setPadding(32, 24, 32, 24)
                }
                val scroll = ScrollView(this).apply { addView(view) }
                AlertDialog.Builder(this)
                    .setTitle(subject)
                    .setView(scroll)
                    .setPositiveButton("Tutup", null)
                    .show()
                runBg {
                    http("PATCH", "/messages/$id", token = acc.optString("token"),
                        body = JSONObject().apply { put("seen", true) })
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
                val token = acc.optString("token")
                runBg { http("DELETE", "/accounts/me", token = token) }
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

    private fun formatDate(iso: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date: Date = parser.parse(iso.substring(0, 19)) ?: return iso
            SimpleDateFormat("dd MMM HH:mm", Locale("id")).format(date)
        } catch (_: Exception) {
            iso
        }
    }
}
