package com.notara.app.backup

import com.notara.app.data.Backup
import com.notara.app.data.BackupCrypto
import com.notara.app.data.StreamGcm
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedWriter
import java.io.EOFException
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Sumber isi media di HP: aliran isi asli yang sudah dipastikan utuh, atau null bila tidak terbaca. */
fun interface MediaSource { fun open(kind: MediaKind, id: String): InputStream? }

/**
 * v2.9: isi file .ntbak. Bentuknya ZIP biasa di dalam [BackupCrypto.sealing]:
 *   data.json            semua baris data (media ditunjuk lewat "file")
 *   foto/ID, suara/ID, stiker/ID   isi media apa adanya
 *   manifest.json        ditulis terakhir: jumlah, ukuran & SHA-256 tiap file, dan media yang
 *                        tidak bisa disertakan. Tanpa manifest, backup dianggap terpotong.
 */
object BackupArchive {
    private const val DATA = "data.json"
    private const val MANIFEST = "manifest.json"

    /** Tulis arsip ke [out] (tidak ditutup). [progress] menerima jumlah byte media yang sudah ditulis. */
    fun write(
        out: OutputStream,
        content: Backup.Content,
        source: MediaSource,
        owner: (MediaKind, String) -> String = { _, _ -> "" },
        progress: (Long) -> Unit = {}
    ): List<MissingMedia> {
        val zip = ZipOutputStream(out)
        val files = JSONArray()
        val missing = mutableListOf<MissingMedia>()

        fun entry(name: String, level: Int, write: (OutputStream) -> Unit) {
            zip.setLevel(level)
            zip.putNextEntry(ZipEntry(name))
            val sink = Measured(zip)
            write(sink)
            zip.closeEntry()
            files.put(JSONObject().put("name", name).put("size", sink.size).put("sha256", hex(sink.hash.digest())))
        }

        val media = mutableListOf<Pair<MediaKind, String>>()
        entry(DATA, Deflater.DEFAULT_COMPRESSION) { sink ->
            val writer = BufferedWriter(sink.writer(Charsets.UTF_8), 32 * 1024)
            val s = Backup.Sections(writer, Backup.NEWEST_VERSION)
            Backup.writeRows(s, content)
            Backup.writeMedia(s, content) { kind, id, meta ->
                media += kind to id
                meta.put("file", name(kind, id)) to {}
            }
            s.end()
        }
        var written = 0L
        for ((kind, id) in media) {
            val input = source.open(kind, id)
            if (input == null) { missing += MissingMedia(kind, id, owner(kind, id)); continue }
            // Foto, AAC, dan WebP sudah terkompres: mengompres lagi hanya membuang baterai.
            entry(name(kind, id), Deflater.NO_COMPRESSION) { sink ->
                input.use { written += it.copyTo(sink, BUFFER) }
            }
            progress(written)
        }
        zip.setLevel(Deflater.DEFAULT_COMPRESSION)
        zip.putNextEntry(ZipEntry(MANIFEST))
        zip.write(
            JSONObject().put("app", "Notara").put("version", Backup.NEWEST_VERSION).put("at", System.currentTimeMillis())
                .put("files", files).put("missing", missingJson(missing)).toString().toByteArray()
        )
        zip.closeEntry()
        zip.finish()
        return missing
    }

    private fun name(kind: MediaKind, id: String) = "${kind.folder}/$id"

    /** Isi arsip. [stage] menampung satu media dan mengembalikan nama tampungannya. */
    internal fun read(input: InputStream, stage: (MediaKind, InputStream) -> String): BackupContents {
        val zip = ZipInputStream(input)
        val first = zip.nextEntry
        if (first?.name != DATA) throw BackupCrypto.DamagedException("Isi backup tidak dikenali")
        val seen = HashMap<String, Pair<Long, String>>()
        val staged = HashMap<String, String>()

        fun <T> measured(name: String, read: (InputStream) -> T): T {
            val source = MeasuredInput(zip)
            val result = read(source)
            val rest = ByteArray(8192)
            while (source.read(rest) >= 0) Unit
            seen[name] = source.size to hex(source.hash.digest())
            return result
        }

        val root = measured(DATA) { BackupJson(it.reader(Charsets.UTF_8)) { _, _ -> throw BackupCrypto.DamagedException() }.read() }
        var manifest: JSONObject? = null
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name == MANIFEST) {
                manifest = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                break
            }
            val kind = MediaKind.entries.firstOrNull { entry.name.startsWith(it.folder + "/") } ?: continue
            measured(entry.name) { staged[entry.name] = stage(kind, it) }
        }
        // Sisa aliran dibaca sampai habis supaya potongan terakhir ikut dibuktikan.
        val rest = ByteArray(8192)
        while (input.read(rest) >= 0) Unit

        val listed = manifest?.optJSONArray("files") ?: throw BackupCrypto.DamagedException()
        for (i in 0 until listed.length()) {
            val f = listed.getJSONObject(i)
            if (seen[f.getString("name")] != f.getLong("size") to f.getString("sha256")) {
                throw BackupCrypto.DamagedException("Isi backup tidak cocok dengan daftarnya")
            }
        }
        val missing = missingFrom(manifest!!.optJSONArray("missing"))
        val gone = missing.map { name(it.kind, it.id) }.toSet()
        for (kind in MediaKind.entries) {
            val rows = root.optJSONArray(kind.section) ?: continue
            val kept = JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val file = row.optString("file")
                if (file in gone) continue
                kept.put(row.put("data", staged[file] ?: throw BackupCrypto.DamagedException("Media di backup tidak lengkap")))
            }
            root.put(kind.section, kept)
        }
        return BackupContents(Backup.parse(root), root.optLong("exportedAt"), missing, encrypted = true)
    }

    private const val BUFFER = 64 * 1024
    private fun sha() = MessageDigest.getInstance("SHA-256")
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    /** Tidak ikut menutup [out], jadi aman dipakai untuk satu isi ZIP. */
    private class Measured(private val out: OutputStream) : OutputStream() {
        val hash = sha()
        var size = 0L
        override fun write(b: Int) { hash.update(b.toByte()); size++; out.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { hash.update(b, off, len); size += len; out.write(b, off, len) }
    }

    private class MeasuredInput(input: InputStream) : FilterInputStream(input) {
        val hash = sha()
        var size = 0L
        override fun read(): Int = super.read().also { if (it >= 0) { hash.update(it.toByte()); size++ } }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) { hash.update(b, off, it); size += it } }
        override fun close() = Unit
    }
}

/** Isi backup yang sudah terbukti utuh. Media masih di tempat singgah, belum menyentuh data di HP. */
class BackupContents(
    val parsed: Backup.Parsed,
    /** Kapan dibuat (0 = tidak tercatat). */
    val at: Long,
    /** Media yang memang tidak sempat ikut saat backup dibuat. */
    val missing: List<MissingMedia>,
    val encrypted: Boolean
) {
    val counts = BackupCounts.of(parsed)
}

/** v2.9: baca semua jenis file backup Notara (JSON 1.0 sampai .ntbak terbaru) satu arah tanpa menahannya di memori. */
object BackupReader {
    /**
     * [keyFor] dipanggil untuk file terenkripsi; null = belum punya kuncinya, dan hasil fungsi ini null.
     * Galat: [NotBackupException], [BackupCrypto.WrongPasswordException], [BackupCrypto.DamagedException],
     * atau IOException lain bila filenya sendiri tidak bisa dibaca.
     */
    fun read(
        raw: InputStream,
        keyFor: (salt: ByteArray, iterations: Int) -> ByteArray?,
        stage: (MediaKind, InputStream) -> String
    ): BackupContents? {
        val input = BufferedInputStream(raw, 64 * 1024)
        input.mark(64)
        val head = ByteArray(BackupCrypto.MAGIC_BYTES)
        val got = StreamGcm.readFully(input, head, head.size)
        if (got == 0) throw NotBackupException("File itu kosong")
        input.reset()
        return try {
            if (BackupCrypto.isEncryptedBackup(head)) {
                val plain = BackupCrypto.opening(input, keyFor) ?: return null
                val inner = BufferedInputStream(plain, 64 * 1024)
                inner.mark(4)
                val isZip = inner.read() == 'P'.code && inner.read() == 'K'.code
                inner.reset()
                if (isZip) BackupArchive.read(inner, stage) else json(inner, stage, encrypted = true)
            } else json(input, stage, encrypted = false)
        } catch (e: IOException) {
            if (e is ZipException || e is EOFException || e is StreamGcm.BadTagException) throw BackupCrypto.DamagedException(cause = e)
            throw e
        } catch (e: JSONException) {
            throw BackupCrypto.DamagedException(cause = e)
        }
    }

    private fun json(input: InputStream, stage: (MediaKind, InputStream) -> String, encrypted: Boolean): BackupContents {
        val root = BackupJson(input.reader(Charsets.UTF_8), stage).read()
        // File JSON lain (bukan dari Notara) dulu lolos dan mengosongkan semua data.
        if (root.optJSONArray("notes") == null || root.optString("app", "Notara") != "Notara") throw NotBackupException()
        if (root.optInt("version", 1) > Backup.NEWEST_VERSION) throw NotBackupException("Backup ini dibuat Notara yang lebih baru. Perbarui Notara dulu")
        return BackupContents(Backup.parse(root), root.optLong("exportedAt"), emptyList(), encrypted)
    }
}
