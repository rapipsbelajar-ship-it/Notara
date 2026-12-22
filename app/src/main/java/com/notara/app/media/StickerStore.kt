package com.notara.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.notara.app.CrashReporter
import com.notara.app.data.Sticker
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * v2.8: file stiker, terenkripsi seperti foto catatan (files/stickers/<kunci>.enc). Isinya
 * disimpan apa adanya (webp/png), jadi transparan & gerakannya tetap ada.
 */
object StickerStore {
    private const val DIR = "stickers"
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val MAX_SIDE = 1024
    private const val SMALL_SIDE = 512

    /** Jenis gambar yang diterima dari papan ketik. GIF sengaja tidak ada. */
    val MIME_TYPES = arrayOf("image/webp.wasticker", "image/webp", "image/png")

    private fun dir(context: Context) = File(context.applicationContext.filesDir, DIR).apply { mkdirs() }
    private fun file(context: Context, key: String) = File(dir(context), "$key.enc")

    fun exists(context: Context, key: String): Boolean = file(context, key).exists()

    /** Simpan stiker dari isi file. Berat: thread latar. */
    fun save(context: Context, raw: ByteArray): Sticker {
        require(raw.isNotEmpty()) { "Stiker kosong" }
        require(!(raw.size > 3 && raw[0] == 'G'.code.toByte() && raw[1] == 'I'.code.toByte() && raw[2] == 'F'.code.toByte())) { "GIF belum didukung, pilih stiker" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Gambar stiker tidak dikenali" }
        var bytes = raw
        var width = bounds.outWidth
        var height = bounds.outHeight
        var mime = bounds.outMimeType ?: "image/webp"
        val moving = isAnimatedWebp(raw)
        if (moving) require(raw.size <= 4 * MAX_BYTES) { "Stiker terlalu besar" }
        if (!moving && (raw.size > MAX_BYTES || maxOf(width, height) > MAX_SIDE)) {
            var sample = 1
            while (maxOf(width, height) / (sample * 2) >= SMALL_SIDE) sample *= 2
            val bmp = requireNotNull(BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample }))
            val k = SMALL_SIDE.toFloat() / maxOf(bmp.width, bmp.height)
            val small = if (k < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true) else bmp
            bytes = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            width = small.width; height = small.height; mime = "image/png"
        }
        val key = keyOf(bytes)
        write(context, key, bytes)
        return Sticker(key = key, mimeType = mime, width = width, height = height, sizeBytes = bytes.size.toLong(), animated = moving)
    }

    /** Dari backup: kuncinya harus cocok dengan isinya. */
    fun restore(context: Context, key: String, bytes: ByteArray) {
        require(keyOf(bytes) == key) { "Isi stiker tidak cocok" }
        write(context, key, bytes)
    }

    private fun write(context: Context, key: String, bytes: ByteArray) {
        val target = file(context, key)
        if (target.exists()) return
        val tmp = File(target.parentFile, "$key.tmp")
        tmp.writeBytes(AttachmentStore.encrypt(context, bytes))
        check(tmp.renameTo(target)) { "Gagal menyimpan stiker" }
    }

    fun read(context: Context, key: String): ByteArray = AttachmentStore.decrypt(context, file(context, key).readBytes())

    fun delete(context: Context, key: String) {
        runCatching { file(context, key).delete() }
        cache.remove(key)
    }

    fun cleanupOrphans(context: Context, keys: Set<String>) {
        dir(context).listFiles()?.forEach { if (it.name.removeSuffix(".enc") !in keys) runCatching { it.delete() } }
    }

    fun keyOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).take(16).joinToString("") { "%02x".format(it) }

    /** WebP bergerak: penanda animasi di kepala VP8X. */
    fun isAnimatedWebp(b: ByteArray): Boolean =
        b.size > 21 && String(b, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(b, 8, 8, Charsets.ISO_8859_1) == "WEBPVP8X" && (b[20].toInt() and 0x02) != 0

    // ------------------------------------------------------------ tampilan

    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun cached(key: String): ImageBitmap? = cache.get(key)

    /** Hanya untuk tes gambar layar (tanpa Keystore). */
    @androidx.annotation.VisibleForTesting
    fun prime(key: String, bitmap: ImageBitmap) { cache.put(key, bitmap) }

    /** Gambar diam stiker (gerakan pertama bila bergerak). Berat: thread latar. */
    fun bitmap(context: Context, key: String): ImageBitmap? = cache.get(key) ?: runCatching {
        val raw = read(context, key)
        BitmapFactory.decodeByteArray(raw, 0, raw.size)?.asImageBitmap()?.also { cache.put(key, it) }
    }.getOrNull()

    /** Stiker bergerak (Android 9+). Berat: thread latar. */
    fun animated(context: Context, key: String): Drawable? {
        if (Build.VERSION.SDK_INT < 28) return null
        return runCatching {
            android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(ByteBuffer.wrap(read(context, key))))
        }.getOrNull()
    }
}

/**
 * v2.8: folder stiker WhatsApp. WhatsApp menyimpan stiker sebagai file webp di penyimpanan HP;
 * pengguna memilih foldernya sekali lewat pemilih folder Android (izin baca hanya untuk folder
 * itu), lalu Notara menampilkan isinya. Yang dipakai disalin ke [StickerStore].
 */
object StickerFolder {
    data class Item(val uri: Uri, val modified: Long)

    /** Naik setiap folder dipilih ulang. */
    val version = kotlinx.coroutines.flow.MutableStateFlow(0)

    private const val PREFS = "notara_stickers"
    private const val KEY_URI = "folder"
    private const val MAX_ITEMS = 1500
    private const val AUTHORITY = "com.android.externalstorage.documents"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): Uri? {
        val saved = prefs(context).getString(KEY_URI, null)?.let { Uri.parse(it) } ?: return null
        // Izin bisa dicabut sistem (mis. folder dihapus): anggap belum dipilih.
        return saved.takeIf { u -> context.contentResolver.persistedUriPermissions.any { it.uri == u && it.isReadPermission } }
    }

    fun set(context: Context, uri: Uri?) {
        prefs(context).edit().apply { if (uri == null) remove(KEY_URI) else putString(KEY_URI, uri.toString()) }.apply()
        version.value++
    }

    /** Tempat pemilih folder dibuka pertama kali: langsung di folder stiker WhatsApp. */
    fun startUri(): Uri = DocumentsContract.buildDocumentUri(
        AUTHORITY,
        if (Build.VERSION.SDK_INT >= 30) "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers"
        else "primary:WhatsApp/Media/WhatsApp Stickers"
    )

    private class Row(val id: String, val name: String, val mime: String, val modified: Long) {
        val isDir get() = mime == DocumentsContract.Document.MIME_TYPE_DIR
        val isSticker get() = !isDir && (mime == "image/webp" || mime == "image/png" || name.endsWith(".webp", ignoreCase = true))
    }

    private fun children(context: Context, tree: Uri, docId: String): List<Row> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val out = ArrayList<Row>()
        context.contentResolver.query(
            uri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_LAST_MODIFIED
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) out += Row(c.getString(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), if (c.isNull(3)) 0L else c.getLong(3))
        }
        return out
    }

    /** Stiker di folder pilihan, terbaru dulu. Folder induknya (mis. "WhatsApp") juga dikenali. Berat. */
    fun list(context: Context): Result<List<Item>> = runCatching {
        val tree = current(context) ?: return@runCatching emptyList()
        var level = listOf(DocumentsContract.getTreeDocumentId(tree))
        repeat(5) {
            val found = ArrayList<Row>()
            val dirs = ArrayList<Row>()
            level.forEach { id ->
                val rows = children(context, tree, id)
                found += rows.filter { it.isSticker }
                dirs += rows.filter { it.isDir }
            }
            if (found.isNotEmpty()) {
                return@runCatching found.sortedByDescending { it.modified }.take(MAX_ITEMS)
                    .map { Item(DocumentsContract.buildDocumentUriUsingTree(tree, it.id), it.modified) }
            }
            // Turun satu tingkat; utamakan yang namanya menuju folder stiker.
            val hinted = dirs.filter { d -> HINTS.any { d.name.contains(it, ignoreCase = true) } }
            level = hinted.ifEmpty { dirs }.take(12).map { it.id }
            if (level.isEmpty()) return@runCatching emptyList()
        }
        emptyList()
    }.onFailure { CrashReporter.logError(context, "Folder stiker tidak bisa dibaca", it) }

    private val HINTS = listOf("sticker", "com.whatsapp", "whatsapp", "media")

    private val cache = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun cachedThumb(uri: Uri): ImageBitmap? = cache.get(uri.toString())

    fun thumb(context: Context, uri: Uri): ImageBitmap? = cache.get(uri.toString()) ?: runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = 2 })
        }?.asImageBitmap()?.also { cache.put(uri.toString(), it) }
    }.getOrNull()

    fun bytes(context: Context, uri: Uri): ByteArray =
        requireNotNull(context.contentResolver.openInputStream(uri)) { "Stiker tidak bisa dibuka" }.use { it.readBytes() }
}
