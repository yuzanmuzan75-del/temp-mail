package com.muse.tempmail

/**
 * Temp Mail v1.6 — logika murni mode Domain Sendiri (Cloudflare).
 *
 * Backend: dreamhunter2333/cloudflare_temp_email (Worker + D1).
 * Endpoint terbukti dari kode sumber repo resmi (worker/src):
 * - GET  /open_api/settings        (commom_api.ts) — tanpa auth;
 *   respons: domains[], defaultDomains[], needAuth,
 *   enableUserCreateEmail, cfTurnstileSiteKey, prefix, ...
 * - POST /api/new_address          (mails_api/new_address.ts) —
 *   body {name, domain}; TANPA JWT alamat (dikecualikan di worker.ts);
 *   respons {address, jwt, address_id}. JWT alamat tidak punya exp
 *   (address_auth.ts createAddressToken) sehingga alamat awet selama
 *   backend + domain aktif dan JWT tersimpan di HP.
 * - GET  /api/parsed_mails?limit=&offset=  (mails_api/parsed_mail_api.ts)
 *   header Authorization: Bearer <jwt>; respons {results[], count},
 *   tiap hasil: id, address, source, created_at, sender, subject,
 *   text, html, attachments[].
 * - GET  /api/parsed_mail/{id}     — satu email terparse.
 * - DELETE /api/mails/{id}         — hapus satu email
 *   (butuh ENABLE_USER_DELETE_EMAIL).
 * - DELETE /api/delete_address     — hapus alamat + datanya.
 *
 * File ini SENGAJA tanpa dependensi Android/org.json supaya bisa
 * di-unit-test di JVM biasa. Parsing JSON dilakukan MainActivity,
 * penilaian/validasinya di sini.
 */
object OwnDomainLogic {

    /** Hasil validasi Worker URL: url ternormalisasi atau pesan error. */
    data class UrlResult(val url: String?, val error: String?)

    /**
     * Normalisasi + validasi Worker URL yang diisi pengguna.
     * HTTPS wajib; HTTP hanya boleh untuk localhost/127.0.0.1 (tes lokal).
     * Trailing slash dibuang. Path selain "/" ditolak supaya tidak salah
     * tempel URL halaman admin/frontend.
     */
    fun validateWorkerUrl(raw: String): UrlResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return UrlResult(null, "Worker URL masih kosong. Isi URL Worker Cloudflare kamu, misal https://temp-email-api.nama.workers.dev")
        }
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val scheme = withScheme.substringBefore("://").lowercase()
        val rest = withScheme.substringAfter("://")
        val hostPort = rest.substringBefore("/").substringBefore("?").substringBefore("#")
        val path = rest.substringAfter("/", "").substringBefore("?").substringBefore("#")
        if (hostPort.isEmpty() || hostPort.contains(" ") || hostPort.contains("@")) {
            return UrlResult(null, "Worker URL tidak valid. Contoh yang benar: https://temp-email-api.nama.workers.dev")
        }
        val host = hostPort.substringBefore(":").lowercase()
        val isLocal = host == "localhost" || host == "127.0.0.1"
        if (scheme != "https" && !(scheme == "http" && isLocal)) {
            return UrlResult(null, "Worker URL harus memakai HTTPS (HTTP hanya boleh untuk localhost saat tes).")
        }
        if (!isLocal && !host.contains(".")) {
            return UrlResult(null, "Worker URL tidak valid — host-nya harus nama domain lengkap, misal temp-email-api.nama.workers.dev")
        }
        if (path.isNotEmpty()) {
            return UrlResult(null, "Worker URL cukup alamat dasarnya saja tanpa path, misal https://temp-email-api.nama.workers.dev (tanpa /admin dan sejenisnya).")
        }
        return UrlResult("$scheme://$hostPort", null)
    }

    /**
     * Validasi domain sendiri, misal nama.eu.org atau nama.my.id.
     * Mengembalikan domain ternormalisasi (huruf kecil, tanpa @/skema/
     * trailing dot) atau null kalau tidak valid.
     */
    fun validateDomain(raw: String): String? {
        var d = raw.trim().lowercase()
        if (d.startsWith("@")) d = d.substring(1)
        if (d.contains("://")) d = d.substringAfter("://")
        d = d.substringBefore("/").substringBefore("?").substringBefore("#")
        if (d.endsWith(".")) d = d.dropLast(1)
        if (d.isEmpty() || d.length > 253) return null
        if (!d.contains(".")) return null
        val labels = d.split(".")
        if (labels.size < 2) return null
        for (label in labels) {
            if (label.isEmpty() || label.length > 63) return null
            if (!label.matches(Regex("[a-z0-9]([a-z0-9-]*[a-z0-9])?"))) return null
        }
        // TLD tidak boleh murni angka (itu alamat IP, bukan domain email).
        if (labels.last().all { it.isDigit() }) return null
        return d
    }

    /** Penilaian hasil Tes Koneksi dari /open_api/settings. */
    data class SettingsVerdict(val ok: Boolean, val message: String)

    /**
     * Nilai respons /open_api/settings terhadap domain yang diisi pengguna.
     * Syarat APK bisa membuat alamat tanpa login:
     * - needAuth false (PASSWORDS tidak diisi di Worker),
     * - enableUserCreateEmail true,
     * - cfTurnstileSiteKey kosong (Turnstile mati),
     * - domain pengguna ada di domains[] Worker.
     */
    fun assessSettings(
        domains: List<String>,
        needAuth: Boolean,
        enableUserCreateEmail: Boolean,
        turnstileSiteKey: String,
        userDomain: String
    ): SettingsVerdict {
        if (needAuth) {
            return SettingsVerdict(false,
                "Worker ini dilindungi kata sandi situs (PASSWORDS terisi), jadi APK tidak bisa membuat alamat. Kosongkan variabel PASSWORDS di Worker, lalu tes lagi.")
        }
        if (!enableUserCreateEmail) {
            return SettingsVerdict(false,
                "Pembuatan alamat dimatikan di Worker. Set variabel ENABLE_USER_CREATE_EMAIL = true di Worker, lalu tes lagi.")
        }
        if (turnstileSiteKey.isNotBlank()) {
            return SettingsVerdict(false,
                "Turnstile aktif di Worker, jadi pembuatan alamat dari APK akan ditolak. Kosongkan CF_TURNSTILE_SITE_KEY dan CF_TURNSTILE_SECRET_KEY di Worker, lalu tes lagi.")
        }
        val normalized = domains.mapNotNull { validateDomain(it) }
        if (normalized.isEmpty()) {
            return SettingsVerdict(false,
                "Worker terhubung, tapi belum ada domain di variabel DOMAINS. Isi DOMAINS dan DEFAULT_DOMAINS dengan domain kamu, lalu tes lagi.")
        }
        if (userDomain !in normalized) {
            return SettingsVerdict(false,
                "Worker terhubung, tapi domain $userDomain belum ada di DOMAINS Worker (yang terdaftar: ${normalized.joinToString(", ")}). Samakan isi DOMAINS/DEFAULT_DOMAINS dengan domain kamu.")
        }
        return SettingsVerdict(true,
            "Koneksi OK — Worker siap, domain $userDomain terdaftar. Alamat di domain ini awet selama domain + Worker + database D1 kamu aktif.")
    }

    /** Pesan error ramah untuk kegagalan API Domain Sendiri. */
    fun friendlyError(httpCode: Int, body: String, action: String): String {
        val b = body.lowercase()
        return when {
            httpCode == 401 ->
                "Token alamat ditolak server (HTTP 401). Alamat mungkin sudah dihapus di server, atau JWT_SECRET Worker berubah. Buat alamat baru di Domain Sendiri."
            httpCode == 403 && (b.contains("turnstile") || b.contains("cf_token")) ->
                "Ditolak Turnstile (HTTP 403). Kosongkan CF_TURNSTILE_SITE_KEY dan CF_TURNSTILE_SECRET_KEY di Worker."
            httpCode == 403 ->
                "Ditolak server (HTTP 403) saat $action. Cek variabel Worker: ENABLE_USER_CREATE_EMAIL harus true dan PASSWORDS harus kosong."
            httpCode == 400 && b.contains("already") ->
                "Nama alamat sudah dipakai di domain kamu. Coba nama lain."
            httpCode == 400 ->
                "Server menolak permintaan (HTTP 400) saat $action. Cek nama alamat dan domainnya, lalu coba lagi."
            httpCode == 404 ->
                "Endpoint tidak ditemukan (HTTP 404). Pastikan Worker URL adalah URL Worker temp email kamu, bukan URL frontend/Pages."
            httpCode == 429 ->
                "Terlalu sering mencoba (HTTP 429). Tunggu sebentar lalu coba lagi."
            httpCode >= 500 ->
                "Server Worker error (HTTP $httpCode) saat $action. Cek binding D1 bernama DB dan variabel DOMAINS/JWT_SECRET di Worker."
            httpCode <= 0 ->
                "Tidak bisa terhubung ke Worker. Periksa internet dan Worker URL-nya."
            else ->
                "Gagal $action (HTTP $httpCode). Coba lagi; kalau tetap gagal, tekan TES KONEKSI."
        }
    }

    /** Pisah alamat jadi login + domain; null kalau bukan alamat valid. */
    fun splitAddress(address: String): Pair<String, String>? {
        val a = address.trim().lowercase()
        val at = a.lastIndexOf("@")
        if (at <= 0 || at == a.length - 1) return null
        val domain = validateDomain(a.substring(at + 1)) ?: return null
        return a.substring(0, at) to domain
    }
}
