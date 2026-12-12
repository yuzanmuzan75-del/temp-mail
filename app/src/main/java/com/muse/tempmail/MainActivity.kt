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
import android.text.Editable
import android.text.Html
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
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
 * Temp Mail v1.7 — BERSIH, hanya Domain Sendiri.
 *
 * Semua provider/domain publik lama DIHAPUS total atas permintaan
 * pengguna (2026-12-12). Satu-satunya alur: domain milik pengguna
 * sendiri (misal yuzanmuzan.my.id) + backend
 * dreamhunter2333/cloudflare_temp_email (Cloudflare Worker + D1).
 * Endpoint terbukti dari kode sumber repo resmi — lihat
 * OwnDomainLogic.kt:
 * - GET    /open_api/settings          (TES KONEKSI, tanpa auth)
 * - POST   /api/new_address            {name, domain} -> {address, jwt}
 * - GET    /api/parsed_mails           Bearer JWT alamat
 * - DELETE /api/delete_address         Bearer JWT alamat
 * JWT alamat tidak punya exp, disimpan bersama alamat di HP, jadi
 * alamat awet dan bisa dibuka lagi sesudah APK ditutup selama
 * domain + Worker + D1 pengguna aktif. APK tidak menanam secret /
 * admin password / API token apa pun dan tidak memintanya — pengguna
 * hanya mengisi Worker URL publik + domainnya sendiri.
 * Alamat lama dari provider publik (versi <= 1.6) dibersihkan dari
 * penyimpanan saat pertama membuka v1.7.
 */
class MainActivity : Activity() {

    companion object {
        private const val PREFS = "tempmail"
        private const val KEY_ACCOUNTS = "accounts_json"
        private const val KEY_CURRENT = "current_index"
        private const val KEY_READ_IDS = "read_ids_json"
        private const val KEY_WORKER_URL = "own_worker_url"
        private const val KEY_OWN_DOMAIN = "own_domain"
        private const val REFRESH_MS = 5_000L
        private const val NOTIF_CHANNEL = "tempmail_baru"
        private const val NOTIF_ID = 1001
        private const val REQ_NOTIF = 2001
        private const val ACCENT = "#0D9488"
        private const val ACCENT_DARK = "#14B8A6"
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var workerUrlInput: EditText
    private lateinit var ownDomainInput: EditText
    private lateinit var ownStatusView: TextView
    private lateinit var nameInput: EditText
    private lateinit var namePreviewView: TextView
    private lateinit var addressView: TextView
    private lateinit var passwordView: TextView
    private lateinit var accountsView: TextView
    private lateinit var statusView: TextView
    private lateinit var lastCheckView: TextView
    private lateinit var inboxHeaderView: TextView
    private lateinit var messagesView: ListView

    private var accounts: MutableList<JSONObject> = mutableListOf()
    private var currentIndex: Int = -1
    private var messages: List<JSONObject> = emptyList()
    private var messageAdapter: ArrayAdapter<String>? = null
    private var knownIds: MutableSet<String> = mutableSetOf()
    private var readIds: MutableSet<String> = mutableSetOf()
    private var lastRefreshStartMs: Long = 0L
    private var cleanedOldCount: Int = 0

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
    private val textMain: Int get() = if (isDark) Color.parseColor("#F9FAFB") else Color.parseColor("#111827")
    private val textMuted: Int get() = if (isDark) Color.parseColor("#9CA3AF") else Color.parseColor("#6B7280")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        loadAccounts()
        loadReadIds()
        buildUi()
        updateAddressView()
        updateAccountsView()
        updateNamePreview()
        requestNotifPermission()
        if (cleanedOldCount > 0) {
            setStatus("Versi bersih: $cleanedOldCount alamat lama dari domain publik sudah dibersihkan. Sekarang hanya Domain Sendiri.")
        } else if (accounts.isEmpty()) {
            setStatus("Isi Worker URL + domain kamu, tekan TES KONEKSI, lalu buat alamat.")
        }
        if (currentIndex in accounts.indices) refreshInbox(silent = true)
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(autoRefresh)
        handler.postDelayed(autoRefresh, REFRESH_MS)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(autoRefresh)
    }

    // ---------- UI ----------

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(cardBg); cornerRadius = dp(14).toFloat()
        }
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    private fun label(text: String, size: Float = 13f, bold: Boolean = false, muted: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(if (muted) textMuted else textMain)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(4))
        }

    private fun input(hintText: String, saved: String?): EditText = EditText(this).apply {
        hint = hintText
        setText(saved ?: "")
        textSize = 15f
        setTextColor(textMain)
        setHintTextColor(textMuted)
        setSingleLine(true)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) }
    }

    private fun button(text: String, primary: Boolean = false, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 14f
            isAllCaps = false
            if (primary) {
                background = GradientDrawable().apply {
                    setColor(accent); cornerRadius = dp(10).toFloat()
                }
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            } else {
                setTextColor(accent)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener { onClick() }
        }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBg)
            setPadding(dp(16), dp(20), dp(16), dp(24))
        }

        root.addView(label("Temp Mail — Domain Sendiri", 22f, bold = true))
        root.addView(label(
            "Hanya domain kamu sendiri. Alamat awet selama domain + Worker Cloudflare kamu aktif.",
            13f, muted = true
        ))

        // Kartu pengaturan domain sendiri
        val setup = card()
        setup.addView(label("1. DOMAIN SENDIRI", 14f, bold = true))
        setup.addView(label("Worker URL (URL Worker temp email kamu):", 13f, muted = true))
        workerUrlInput = input(
            "https://temp-email-api.nama.workers.dev",
            prefs.getString(KEY_WORKER_URL, "")
        )
        setup.addView(workerUrlInput)
        setup.addView(label("Domain kamu:", 13f, muted = true))
        ownDomainInput = input(
            "yuzanmuzan.my.id",
            prefs.getString(KEY_OWN_DOMAIN, "")?.ifEmpty { "yuzanmuzan.my.id" }
        )
        setup.addView(ownDomainInput)
        ownStatusView = label(
            "Belum dites. Isi dua kolom di atas lalu tekan TES KONEKSI.",
            13f, muted = true
        )
        setup.addView(ownStatusView)
        setup.addView(button("TES KONEKSI", primary = true) { testConnection() })
        root.addView(setup)

        // Kartu buat alamat
        val create = card()
        create.addView(label("2. BUAT ALAMAT", 14f, bold = true))
        create.addView(label("Nama alamat (kosongkan = acak):", 13f, muted = true))
        nameInput = input("misal: yuzan", "")
        nameInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { updateNamePreview() }
            override fun afterTextChanged(s: Editable?) {}
        })
        create.addView(nameInput)
        namePreviewView = label("", 13f, muted = true)
        create.addView(namePreviewView)
        create.addView(button("BUAT ALAMAT BARU", primary = true) { createAccount() })
        root.addView(create)

        // Kartu alamat aktif
        val current = card()
        current.addView(label("3. ALAMAT AKTIF", 14f, bold = true))
        addressView = label("Belum ada alamat", 17f, bold = true)
        current.addView(addressView)
        passwordView = label("", 13f, muted = true)
        current.addView(passwordView)
        current.addView(button("SALIN ALAMAT") { copyAddress() })
        current.addView(button("SALIN SANDI") { copyPassword() })
        accountsView = label("", 13f, muted = true)
        current.addView(accountsView)
        current.addView(button("GANTI ALAMAT") { cycleAccount() })
        current.addView(button("HAPUS ALAMAT INI") { confirmDeleteCurrent() })
        root.addView(current)

        // Kartu inbox
        val inbox = card()
        inboxHeaderView = label("4. INBOX", 14f, bold = true)
        inbox.addView(inboxHeaderView)
        lastCheckView = label("Terakhir dicek: belum pernah", 12f, muted = true)
        inbox.addView(lastCheckView)
        messagesView = ListView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)
            )
            setOnItemClickListener { _, _, pos, _ -> openMessage(pos) }
        }
        inbox.addView(messagesView)
        inbox.addView(button("CEK INBOX SEKARANG") { refreshInbox(silent = false) })
        root.addView(inbox)

        statusView = label("", 13f, muted = true)
        root.addView(statusView)
        root.addView(label(
            "Catatan: jangan pakai alamat ini untuk bank/akun utama. " +
                "Sandi di atas dibuat otomatis untuk dipakai saat daftar di situs lain, bukan sandi server.",
            12f, muted = true
        ))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(pageBg)
            addView(root)
        })
    }

    // ---------- penyimpanan ----------

    private fun loadAccounts() {
        accounts = mutableListOf()
        cleanedOldCount = 0
        try {
            val raw = prefs.getString(KEY_ACCOUNTS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val acc = arr.optJSONObject(i) ?: continue
                // v1.7 bersih: hanya alamat Domain Sendiri yang disimpan.
                // Alamat provider publik lama dibuang dari penyimpanan.
                if (acc.optString("provider") == "domain-sendiri" &&
                    acc.optString("address").isNotEmpty() &&
                    acc.optString("token").isNotEmpty() &&
                    acc.optString("worker_url").isNotEmpty()
                ) {
                    accounts.add(acc)
                } else {
                    cleanedOldCount++
                }
            }
        } catch (_: Exception) {
            accounts = mutableListOf()
        }
        currentIndex = prefs.getInt(KEY_CURRENT, -1)
        if (currentIndex !in accounts.indices) {
            currentIndex = if (accounts.isEmpty()) -1 else accounts.size - 1
        }
        if (cleanedOldCount > 0) saveAccounts()
    }

    private fun saveAccounts() {
        val arr = JSONArray()
        for (acc in accounts) arr.put(acc)
        prefs.edit()
            .putString(KEY_ACCOUNTS, arr.toString())
            .putInt(KEY_CURRENT, currentIndex)
            .apply()
    }

    private fun loadReadIds() {
        readIds = mutableSetOf()
        try {
            val arr = JSONArray(prefs.getString(KEY_READ_IDS, "[]") ?: "[]")
            for (i in 0 until arr.length()) readIds.add(arr.optString(i))
        } catch (_: Exception) {
        }
    }

    private fun saveReadIds() {
        val arr = JSONArray()
        for (id in readIds) arr.put(id)
        prefs.edit().putString(KEY_READ_IDS, arr.toString()).apply()
    }

    private fun currentAccount(): JSONObject? =
        if (currentIndex in accounts.indices) accounts[currentIndex] else null

    // ---------- tampilan ----------

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun setStatus(msg: String) {
        runOnUiThread { if (::statusView.isInitialized) statusView.text = msg }
    }

    private fun updateAddressView() {
        val acc = currentAccount()
        if (acc == null) {
            addressView.text = "Belum ada alamat"
            passwordView.text = "Buat alamat di langkah 2 setelah TES KONEKSI OK."
        } else {
            addressView.text = acc.optString("address")
            passwordView.text = "Sandi: ${acc.optString("password")}"
        }
    }

    private fun updateAccountsView() {
        accountsView.text = if (accounts.isEmpty()) {
            "Alamat tersimpan: 0"
        } else {
            val lines = accounts.mapIndexed { i, acc ->
                val mark = if (i == currentIndex) "▶" else "•"
                "$mark ${acc.optString("address")}"
            }
            "Alamat tersimpan (${accounts.size}):\n" + lines.joinToString("\n")
        }
    }

    private fun updateNamePreview() {
        if (!::namePreviewView.isInitialized) return
        val domain = OwnDomainLogic.validateDomain(ownDomainInput.text.toString())
            ?: ownDomainInput.text.toString().trim().ifEmpty { "domain-kamu" }
        val name = sanitizeName(nameInput.text.toString())
        namePreviewView.text = if (name.isEmpty()) {
            "Alamat acak akan dibuat, misal: ${randomName(6)}@$domain"
        } else {
            "Alamat yang dibuat: $name@$domain"
        }
    }

    private fun cycleAccount() {
        if (accounts.size < 2) {
            toast("Baru ada ${accounts.size} alamat tersimpan.")
            return
        }
        currentIndex = (currentIndex + 1) % accounts.size
        saveAccounts()
        messages = emptyList()
        knownIds = mutableSetOf()
        renderMessages()
        updateAddressView()
        updateAccountsView()
        setStatus("Alamat aktif: ${currentAccount()?.optString("address")}")
        refreshInbox(silent = true)
    }

    // ---------- HTTP ----------

    private fun httpFull(
        url: String,
        method: String,
        body: JSONObject? = null,
        bearer: String? = null
    ): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "TempMail/1.7 Android")
            if (!bearer.isNullOrEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer $bearer")
            }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(body.toString())
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream == null) "" else
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            return code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun runBg(block: () -> Unit) {
        Thread {
            try {
                block()
            } catch (e: Exception) {
                setStatus("Terjadi kesalahan: ${e.message ?: "tidak diketahui"}")
            }
        }.start()
    }

    // ---------- domain sendiri ----------

    private fun settingsFromInputs(): Pair<String, String>? {
        val urlResult = OwnDomainLogic.validateWorkerUrl(workerUrlInput.text.toString())
        if (urlResult.url == null) {
            ownStatusView.text = urlResult.error
            toast("Worker URL belum benar — lihat langkah 1.")
            return null
        }
        val domain = OwnDomainLogic.validateDomain(ownDomainInput.text.toString())
        if (domain == null) {
            ownStatusView.text =
                "Domain belum benar. Isi domain kamu saja, misal yuzanmuzan.my.id (tanpa https:// dan tanpa @)."
            toast("Domain belum benar — lihat langkah 1.")
            return null
        }
        prefs.edit()
            .putString(KEY_WORKER_URL, urlResult.url)
            .putString(KEY_OWN_DOMAIN, domain)
            .apply()
        return urlResult.url to domain
    }

    private fun testConnection() {
        val (workerUrl, domain) = settingsFromInputs() ?: return
        ownStatusView.text = "Mengecek Worker $workerUrl …"
        setStatus("TES KONEKSI…")
        runBg {
            val (code, text) = try {
                httpFull("$workerUrl/open_api/settings", "GET")
            } catch (_: Exception) {
                -1 to ""
            }
            if (code != 200) {
                val msg = OwnDomainLogic.friendlyError(code, text, "tes koneksi")
                runOnUiThread {
                    ownStatusView.text = msg
                    setStatus("TES KONEKSI gagal (HTTP $code).")
                }
                return@runBg
            }
            val obj = try {
                JSONObject(text.trim())
            } catch (_: Exception) {
                runOnUiThread {
                    ownStatusView.text =
                        "Worker merespons, tapi balasannya bukan JSON settings. Pastikan Worker URL adalah URL Worker temp email kamu, bukan URL frontend/Pages."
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
                ownStatusView.text = verdict.message
                setStatus(
                    if (verdict.ok) "TES KONEKSI OK — lanjut buat alamat di langkah 2."
                    else "Worker terhubung tapi belum siap — lihat langkah 1."
                )
            }
        }
    }

    private fun createAccount() {
        val (workerUrl, domain) = settingsFromInputs() ?: return
        val rawName = nameInput.text.toString()
        val typed = sanitizeName(rawName)
        if (rawName.isNotBlank() && typed.isEmpty()) {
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
                runOnUiThread {
                    ownStatusView.text = msg
                    setStatus(msg)
                    toast("Gagal buat alamat (HTTP $code).")
                }
                return@runBg
            }
            val obj = try {
                JSONObject(text.trim())
            } catch (_: Exception) {
                setStatus("Server membalas bukan JSON saat membuat alamat. Tekan TES KONEKSI.")
                return@runBg
            }
            val address = obj.optString("address")
            val jwt = obj.optString("jwt")
            val parts = OwnDomainLogic.splitAddress(address)
            if (address.isEmpty() || jwt.isEmpty() || parts == null) {
                setStatus("Server tidak mengembalikan alamat/token yang valid. Tekan TES KONEKSI.")
                return@runBg
            }
            val acc = JSONObject().apply {
                put("address", address)
                put("password", password)
                put("provider", "domain-sendiri")
                put("login", parts.first)
                put("domain", parts.second)
                put("token", jwt)
                put("worker_url", workerUrl)
            }
            accounts.add(acc)
            currentIndex = accounts.size - 1
            saveAccounts()
            messages = emptyList()
            knownIds = mutableSetOf()
            runOnUiThread {
                renderMessages()
                updateAddressView()
                updateAccountsView()
                setStatus("Alamat dibuat: $address — tersimpan di HP, bisa dibuka lagi kapan saja.")
                toast("Alamat dibuat — salin dari langkah 3.")
            }
            refreshInbox(silent = true)
        }
    }

    private fun confirmDeleteCurrent() {
        val acc = currentAccount()
        if (acc == null) {
            toast("Belum ada alamat yang bisa dihapus.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Hapus alamat ini?")
            .setMessage(
                "${acc.optString("address")} akan dihapus dari HP dan dari server Worker kamu. " +
                    "Email di alamat ini tidak bisa dibuka lagi."
            )
            .setPositiveButton("HAPUS") { _, _ -> deleteCurrentAccount() }
            .setNegativeButton("BATAL", null)
            .show()
    }

    private fun deleteCurrentAccount() {
        val acc = currentAccount() ?: return
        val workerUrl = acc.optString("worker_url")
        val token = acc.optString("token")
        val address = acc.optString("address")
        setStatus("Menghapus $address di server…")
        runBg {
            val (code, text) = try {
                httpFull("$workerUrl/api/delete_address", "DELETE", bearer = token)
            } catch (_: Exception) {
                -1 to ""
            }
            // Alamat tetap dibersihkan dari HP walau server gagal
            // (misal token sudah ditolak karena alamat sudah terhapus).
            accounts.removeAt(currentIndex)
            if (currentIndex >= accounts.size) currentIndex = accounts.size - 1
            saveAccounts()
            messages = emptyList()
            knownIds = mutableSetOf()
            runOnUiThread {
                renderMessages()
                updateAddressView()
                updateAccountsView()
                setStatus(
                    if (code in 200..299) "Alamat $address terhapus dari HP dan server."
                    else "Alamat $address dibersihkan dari HP. Server menjawab HTTP $code: " +
                        OwnDomainLogic.friendlyError(code, text, "menghapus alamat")
                )
            }
            if (currentIndex in accounts.indices) refreshInbox(silent = true)
        }
    }

    // ---------- inbox ----------

    private fun refreshInbox(silent: Boolean) {
        val acc = currentAccount()
        if (acc == null) {
            if (!silent) toast("Buat alamat dulu di langkah 2.")
            return
        }
        val now = System.currentTimeMillis()
        if (silent && now - lastRefreshStartMs < 3_000) return
        lastRefreshStartMs = now
        val workerUrl = acc.optString("worker_url")
        val token = acc.optString("token")
        val address = acc.optString("address")
        if (!silent) setStatus("Mengecek inbox $address…")
        runBg {
            val (code, text) = try {
                httpFull("$workerUrl/api/parsed_mails?limit=20&offset=0", "GET", bearer = token)
            } catch (_: Exception) {
                -1 to ""
            }
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            if (code != 200) {
                val msg = OwnDomainLogic.friendlyError(code, text, "mengecek inbox")
                runOnUiThread {
                    lastCheckView.text = "Terakhir dicek $time — gagal (HTTP $code)"
                    if (!silent) setStatus(msg)
                }
                return@runBg
            }
            val parsed = try {
                val obj = JSONObject(text.trim())
                val results = obj.optJSONArray("results") ?: JSONArray()
                (0 until results.length()).mapNotNull { results.optJSONObject(it) }
            } catch (_: Exception) {
                runOnUiThread {
                    lastCheckView.text = "Terakhir dicek $time — balasan server tidak terbaca"
                    if (!silent) setStatus("Balasan inbox tidak terbaca. Tekan TES KONEKSI.")
                }
                return@runBg
            }
            val newOnes = parsed.filter { it.optString("id") !in knownIds }
            val firstLoad = knownIds.isEmpty() && messages.isEmpty()
            messages = parsed
            knownIds = parsed.map { it.optString("id") }.toMutableSet()
            runOnUiThread {
                lastCheckView.text = "Terakhir dicek $time — ${parsed.size} email"
                inboxHeaderView.text = "4. INBOX (${parsed.size})"
                renderMessages()
                if (!silent) {
                    setStatus(
                        if (parsed.isEmpty()) "Inbox $address masih kosong."
                        else "Inbox $address: ${parsed.size} email."
                    )
                }
            }
            if (!firstLoad && newOnes.isNotEmpty()) {
                val newest = newOnes.first()
                showSystemNotification(
                    newest.optString("sender"),
                    newest.optString("subject"),
                    stripHtml(newest.optString("text")).take(120)
                )
            }
        }
    }

    private fun renderMessages() {
        val rows = messages.map { msg ->
            val id = msg.optString("id")
            val unread = if (id in readIds) "" else "● "
            val subject = msg.optString("subject").ifEmpty { "(tanpa subjek)" }
            val otp = extractOtp(subject + " " + stripHtml(msg.optString("text")))
            val otpLine = if (otp != null) "\nKode: $otp" else ""
            "$unread${msg.optString("sender")}\n$subject\n${formatDate(msg.optString("created_at"))}$otpLine"
        }
        messageAdapter = ArrayAdapter(
            this, android.R.layout.simple_list_item_1,
            if (rows.isEmpty()) listOf("Inbox kosong — email yang masuk akan tampil di sini.") else rows
        )
        messagesView.adapter = messageAdapter
    }

    private fun openMessage(pos: Int) {
        if (pos !in messages.indices) return
        val msg = messages[pos]
        val id = msg.optString("id")
        readIds.add(id)
        saveReadIds()
        renderMessages()
        val body = stripHtml(
            msg.optString("text").ifEmpty { msg.optString("html") }
        ).ifEmpty { "(isi email kosong)" }
        val otp = extractOtp(msg.optString("subject") + "\n" + body)
        val text = buildString {
            append("Dari: ${msg.optString("sender")}\n")
            append("Subjek: ${msg.optString("subject")}\n")
            append("Tanggal: ${formatDate(msg.optString("created_at"))}\n")
            if (otp != null) append("\nKODE: $otp\n")
            append("\n$body")
        }
        val builder = AlertDialog.Builder(this)
            .setTitle(msg.optString("subject").ifEmpty { "Email" })
            .setMessage(text)
            .setPositiveButton("TUTUP", null)
        if (otp != null) {
            builder.setNeutralButton("SALIN KODE") { _, _ ->
                copyToClipboard("kode", otp)
                toast("Kode $otp tersalin.")
            }
        }
        builder.show()
    }

    // ---------- bantuan ----------

    private fun copyAddress() {
        val acc = currentAccount()
        if (acc == null) { toast("Belum ada alamat."); return }
        copyToClipboard("alamat", acc.optString("address"))
        toast("Alamat tersalin: ${acc.optString("address")}")
    }

    private fun copyPassword() {
        val acc = currentAccount()
        if (acc == null) { toast("Belum ada alamat."); return }
        copyToClipboard("sandi", acc.optString("password"))
        toast("Sandi tersalin.")
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun sanitizeName(raw: String): String =
        raw.trim().lowercase()
            .substringBefore("@")
            .replace(Regex("[^a-z0-9._-]"), "")
            .trim('.', '-', '_')
            .take(40)

    private fun randomName(length: Int = 10): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return (1..length).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    private fun randomPassword(length: Int = 12): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#%*"
        return (1..length).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    private fun stripHtml(text: String): String {
        if (text.isEmpty()) return ""
        val noTags = text
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n\n")
            .replace(Regex("<[^>]+>"), " ")
        return try {
            Html.fromHtml(noTags, Html.FROM_HTML_MODE_LEGACY).toString()
        } catch (_: Exception) {
            noTags
        }.replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    /** Ekstrak kode OTP 4-8 digit; utamakan yang dekat kata kunci. */
    private fun extractOtp(raw: String): String? {
        if (raw.isEmpty()) return null
        val keyword = Regex(
            "(?i)(otp|kode|code|verification|verifikasi|pin)[^0-9]{0,40}([0-9]{4,8})"
        ).find(raw)
        if (keyword != null) return keyword.groupValues[2]
        val spaced = Regex("\\b([0-9]{3})[ -]([0-9]{3})\\b").find(raw)
        if (spaced != null && raw.contains(Regex("(?i)otp|kode|code|verif"))) {
            return spaced.groupValues[1] + spaced.groupValues[2]
        }
        return Regex("\\b([0-9]{4,8})\\b").findAll(raw)
            .map { it.groupValues[1] }
            .firstOrNull { it.length in 4..8 && !it.startsWith("20") }
    }

    private fun formatDate(raw: String): String {
        if (raw.isEmpty()) return ""
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss"
        )
        for (p in patterns) {
            try {
                val parser = SimpleDateFormat(p, Locale.US)
                parser.timeZone = TimeZone.getTimeZone("UTC")
                val date = parser.parse(raw) ?: continue
                return SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")).format(date)
            } catch (_: Exception) {
            }
        }
        // created_at bisa epoch detik/milidetik dari D1
        raw.toLongOrNull()?.let { v ->
            val ms = if (v > 10_000_000_000L) v else v * 1000
            return SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")).format(Date(ms))
        }
        return raw
    }

    private fun requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
    }

    private fun showSystemNotification(from: String, subject: String, snippet: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        NOTIF_CHANNEL, "Email baru", NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }
            val intent = Intent(this, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, NOTIF_CHANNEL)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }
            val notif = builder
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(subject.ifEmpty { "Email baru" })
                .setContentText("$from — $snippet")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_ID, notif)
        } catch (_: Exception) {
        }
    }
}
