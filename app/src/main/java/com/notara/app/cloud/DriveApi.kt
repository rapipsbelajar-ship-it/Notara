package com.notara.app.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/** Satu file backup di folder aplikasi Google Drive. */
data class CloudFile(val id: String, val name: String, val size: Long, val md5: String, val createdAt: Long, val counts: String = "", val device: String = "", val app: String = "")

/** Ruang Google pengguna. [limit] 0 = tanpa batas. */
data class CloudQuota(val used: Long, val limit: Long)

/** Jawaban Google yang bukan sukses. [reason] = kode dari Google, mis. "storageQuotaExceeded". */
class DriveException(val status: Int, val reason: String, message: String) : IOException(message) {
    /** Layak dicoba lagi sebentar lagi. */
    val temporary: Boolean get() = status >= 500 || status == 429 || reason == "rateLimitExceeded" || reason == "userRateLimitExceeded"
    val expired: Boolean get() = status == 401
}

/**
 * v3.0: potongan kecil Drive API v3 yang dipakai Notara, langsung lewat HTTPS tanpa pustaka tambahan.
 * Semua file ada di appDataFolder: hanya Notara yang bisa melihatnya, dan izinnya (drive.appdata) tidak
 * memberi akses ke file lain di Drive pengguna.
 *
 * [token] dipanggil tiap permintaan; [base] diganti di tes.
 */
class DriveApi(
    private val base: String = "https://www.googleapis.com",
    private val chunk: Int = 4 * GRAIN,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    private val token: () -> String
) {
    companion object {
        /** Ukuran potongan unggahan harus kelipatan 256 KB. */
        const val GRAIN = 256 * 1024
        const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        private const val FIELDS = "id,name,size,md5Checksum,createdTime,appProperties"
        private const val TRIES = 5

        fun md5(file: File): String {
            val d = MessageDigest.getInstance("MD5")
            file.inputStream().use { input -> val buf = ByteArray(64 * 1024); while (true) { val n = input.read(buf); if (n < 0) break; d.update(buf, 0, n) } }
            return d.digest().joinToString("") { "%02x".format(it) }
        }
    }

    private class Reply(val status: Int, val body: String, val header: (String) -> String?)

    private fun open(url: String, method: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 20_000
        readTimeout = 60_000
        instanceFollowRedirects = false
        setRequestProperty("Authorization", "Bearer ${token()}")
        setRequestProperty("Accept", "application/json")
    }

    private fun HttpURLConnection.reply(): Reply {
        val code = responseCode
        val text = runCatching { (if (code in 200..399) inputStream else errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull().orEmpty()
        return Reply(code, text) { getHeaderField(it) }
    }

    private fun Reply.check(): Reply {
        if (status in 200..299) return this
        val error = runCatching { JSONObject(body).optJSONObject("error") }.getOrNull()
        val reason = error?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason").orEmpty()
        throw DriveException(status, reason, error?.optString("message").orEmpty().ifEmpty { "HTTP $status" })
    }

    /** Coba lagi saat jaringan putus atau server Google sibuk, dengan jeda yang makin panjang. */
    private fun <T> patient(block: () -> T): T {
        var wait = 1_000L
        repeat(TRIES - 1) {
            try { return block() } catch (e: DriveException) { if (!e.temporary) throw e } catch (_: IOException) { }
            pause(wait); wait *= 2
        }
        return block()
    }

    private fun get(path: String): JSONObject = patient { val c = open(base + path, "GET"); try { JSONObject(c.reply().check().body) } finally { c.disconnect() } }

    /** Semua backup, yang terbaru dulu. */
    fun list(): List<CloudFile> {
        val out = mutableListOf<CloudFile>()
        var page = ""
        do {
            val o = get("/drive/v3/files?spaces=appDataFolder&pageSize=100&orderBy=createdTime%20desc&fields=" + enc("nextPageToken,files($FIELDS)") + if (page.isEmpty()) "" else "&pageToken=${enc(page)}")
            val files = o.optJSONArray("files") ?: JSONArray()
            for (i in 0 until files.length()) out += file(files.getJSONObject(i))
            page = o.optString("nextPageToken")
        } while (page.isNotEmpty())
        return out.sortedByDescending { it.createdAt }
    }

    fun quota(): CloudQuota {
        val q = get("/drive/v3/about?fields=storageQuota").optJSONObject("storageQuota") ?: JSONObject()
        return CloudQuota(q.optString("usage").toLongOrNull() ?: 0L, q.optString("limit").toLongOrNull() ?: 0L)
    }

    fun delete(id: String) = patient {
        val c = open("$base/drive/v3/files/${enc(id)}", "DELETE")
        try { val r = c.reply(); if (r.status != 404) r.check(); Unit } finally { c.disconnect() }
    }

    /**
     * Unggah [file] sebagai file baru. File lama tidak pernah ditimpa. Bila putus di tengah, sisanya
     * dilanjutkan dari byte terakhir yang diterima Google. Hasilnya dicocokkan ukuran dan sidik MD5-nya;
     * yang tidak cocok dihapus lagi dan dianggap gagal.
     *
     * [resume] = alamat unggahan dari percobaan sebelumnya untuk file yang sama (berlaku sepekan di Google);
     * [onSession] menerima alamat baru supaya bisa disimpan.
     */
    fun upload(file: File, name: String, properties: Map<String, String>, resume: String? = null, onSession: (String) -> Unit = {}, progress: (Float) -> Unit = {}): CloudFile {
        val total = file.length()
        val expected = md5(file)
        var sent = 0L
        var failures = 0
        var done: CloudFile? = null
        var session = ""
        if (resume != null) try {
            val (next, result) = patient { received(resume, total) }
            session = resume; sent = next; done = result
        } catch (e: DriveException) { if (e.expired) throw e }
        if (session.isEmpty()) session = patient { startSession(name, total, properties) }.also(onSession)
        while (done == null) {
            try {
                val (next, result) = send(session, file, sent, total)
                sent = next; done = result; failures = 0
                progress(if (total == 0L) 1f else sent.toFloat() / total)
            } catch (e: IOException) {
                if (e is DriveException && !e.temporary) throw e
                if (++failures >= TRIES) throw e
                pause(1_000L shl (failures - 1))
                val (next, result) = patient { received(session, total) }
                sent = next; done = result
            }
        }
        if (done.size != total || !done.md5.equals(expected, ignoreCase = true)) {
            runCatching { delete(done.id) }
            throw IOException("Isi yang diterima Google Drive tidak sama")
        }
        return done
    }

    private fun startSession(name: String, total: Long, properties: Map<String, String>): String {
        val meta = JSONObject().put("name", name).put("parents", JSONArray().put("appDataFolder")).put("appProperties", JSONObject(properties)).toString().toByteArray()
        val c = open("$base/upload/drive/v3/files?uploadType=resumable&fields=${enc(FIELDS)}", "POST")
        try {
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            c.setRequestProperty("X-Upload-Content-Type", "application/octet-stream")
            c.setRequestProperty("X-Upload-Content-Length", "$total")
            c.doOutput = true
            c.setFixedLengthStreamingMode(meta.size)
            c.outputStream.use { it.write(meta) }
            return c.reply().check().header("Location") ?: throw IOException("Google tidak memberi alamat unggahan")
        } finally { c.disconnect() }
    }

    /** Kirim satu potongan mulai [from]. Hasil: byte berikutnya, dan filenya bila sudah lengkap. */
    private fun send(session: String, file: File, from: Long, total: Long): Pair<Long, CloudFile?> {
        val size = minOf(chunk.toLong(), total - from).toInt()
        val c = open(session, "PUT")
        try {
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.setRequestProperty("Content-Range", if (total == 0L) "bytes */0" else "bytes $from-${from + size - 1}/$total")
            c.doOutput = true
            c.setFixedLengthStreamingMode(size)
            RandomAccessFile(file, "r").use { input ->
                input.seek(from)
                val buf = ByteArray(32 * 1024)
                var left = size
                c.outputStream.use { out -> while (left > 0) { val n = input.read(buf, 0, minOf(buf.size, left)); if (n < 0) throw IOException("File backup berubah saat diunggah"); out.write(buf, 0, n); left -= n } }
            }
            return progressOf(c.reply(), total)
        } finally { c.disconnect() }
    }

    /** Tanya berapa yang sudah diterima setelah putus. */
    private fun received(session: String, total: Long): Pair<Long, CloudFile?> {
        val c = open(session, "PUT")
        try {
            c.setRequestProperty("Content-Range", "bytes */$total")
            c.doOutput = true
            c.setFixedLengthStreamingMode(0)
            c.outputStream.close()
            return progressOf(c.reply(), total)
        } finally { c.disconnect() }
    }

    private fun progressOf(r: Reply, total: Long): Pair<Long, CloudFile?> {
        // 308 = potongan diterima; "Range: bytes=0-N" menyebut byte terakhir yang benar-benar masuk.
        if (r.status == 308) return ((r.header("Range")?.substringAfterLast('-')?.toLongOrNull() ?: -1L) + 1) to null
        return total to file(JSONObject(r.check().body))
    }

    /** Unduh ke [target]; yang terputus dilanjutkan. Isi akhirnya dicocokkan dengan [from]. */
    fun download(from: CloudFile, target: File, progress: (Float) -> Unit = {}) {
        target.delete()
        patient {
            val have = target.length()
            if (have < from.size || from.size == 0L) {
                val c = open("$base/drive/v3/files/${enc(from.id)}?alt=media", "GET")
                try {
                    if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                    val code = c.responseCode
                    if (code !in 200..299) c.reply().check()
                    // Tanpa dukungan Range, Google mengirim dari awal lagi.
                    val append = code == 206
                    java.io.FileOutputStream(target, append).use { out ->
                        c.inputStream.use { input ->
                            val buf = ByteArray(64 * 1024)
                            var got = if (append) have else 0L
                            while (true) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n); got += n; if (from.size > 0) progress((got.toFloat() / from.size).coerceAtMost(1f)) }
                        }
                    }
                    if (target.length() < from.size) throw IOException("Unduhan terputus")
                } finally { c.disconnect() }
            }
        }
        if (target.length() != from.size || !md5(target).equals(from.md5, ignoreCase = true)) { target.delete(); throw IOException("Unduhan tidak cocok dengan aslinya") }
    }

    private fun file(o: JSONObject): CloudFile {
        val p = o.optJSONObject("appProperties") ?: JSONObject()
        return CloudFile(o.getString("id"), o.optString("name"), o.optString("size").toLongOrNull() ?: 0L, o.optString("md5Checksum"), time(o.optString("createdTime")), p.optString("counts"), p.optString("device"), p.optString("app"))
    }

    /** "2026-12-23T03:04:05.678Z" */
    private fun time(text: String): Long = runCatching {
        java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.parse(text.take(19))!!.time
    }.getOrDefault(0L)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

/** Urutan aman satu kali backup: buat, unggah, cocokkan, baru rapikan yang lama. Dipisah supaya bisa diuji tanpa HP. */
object CloudFlow {
    /** Hapus versi di luar [keep] terbaru. [fresh] (yang baru diunggah) tidak pernah dihapus. */
    fun prune(api: DriveApi, keep: Int, fresh: CloudFile) {
        api.list().filter { it.id != fresh.id }.drop((keep - 1).coerceAtLeast(1)).forEach { api.delete(it.id) }
    }

    fun run(api: DriveApi, file: File, name: String, properties: Map<String, String>, keep: Int, resume: String? = null, onSession: (String) -> Unit = {}, progress: (Float) -> Unit = {}): CloudFile {
        val saved = api.upload(file, name, properties, resume, onSession, progress)
        // Gagal merapikan tidak menggagalkan backup yang sudah jadi.
        runCatching { prune(api, keep, saved) }
        return saved
    }
}
