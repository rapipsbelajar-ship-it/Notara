package com.notara.app.media

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.notara.app.data.UserFont
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** v3.0: berkas huruf TTF/OTF milik pengguna di files/fonts. Nama berkasnya = sidik isinya. */
object FontStore {
    private const val MAX_BYTES = 25L * 1024 * 1024
    val MIME_TYPES = arrayOf("font/ttf", "font/otf", "font/sfnt", "application/x-font-ttf", "application/x-font-otf", "application/font-sfnt", "application/vnd.ms-opentype", "application/octet-stream")

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "fonts").apply { mkdirs() }
    fun file(context: Context, key: String) = File(dir(context), "$key.font")

    /** Salin dan periksa huruf dari [uri]. Pesan galatnya siap ditampilkan. */
    fun import(context: Context, uri: Uri): UserFont {
        val tmp = File(dir(context), "in-${System.nanoTime()}.tmp")
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            var size = 0L
            (context.contentResolver.openInputStream(uri) ?: error("Berkasnya tidak bisa dibuka")).use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= MAX_BYTES) { "Berkas hurufnya terlalu besar (maksimal 25 MB)" }
                        hash.update(buf, 0, n)
                        out.write(buf, 0, n)
                    }
                }
            }
            check(isFont(tmp) && runCatching { Typeface.createFromFile(tmp) }.getOrNull().let { it != null && it != Typeface.DEFAULT }) { "Itu bukan berkas huruf TTF atau OTF yang bisa dibaca" }
            val key = hash.digest().joinToString("") { "%02x".format(it) }.take(24)
            val target = file(context, key)
            if (!target.exists()) check(tmp.renameTo(target)) { "Huruf gagal disimpan" }
            return UserFont(key, name(target) ?: displayName(context, uri), target.name, size)
        } finally {
            tmp.delete()
        }
    }

    fun cleanupOrphans(context: Context, keys: Set<String>) {
        dir(context).listFiles()?.forEach { if (it.nameWithoutExtension !in keys) it.delete() }
    }

    private fun displayName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.substringBeforeLast('.')?.take(40) ?: "Huruf pribadi"

    private fun isFont(file: File): Boolean = RandomAccessFile(file, "r").use { f ->
        if (f.length() < 12) false else f.readInt() in setOf(0x00010000, 0x4F54544F, 0x74727565)
    }

    /** Nama keluarga huruf dari tabel "name" di berkasnya. */
    fun name(file: File): String? = runCatching {
        RandomAccessFile(file, "r").use { f ->
            f.seek(4)
            val tables = f.readUnsignedShort()
            var at = -1L
            for (i in 0 until tables) {
                f.seek(12L + i * 16)
                if (f.readInt() == 0x6E616D65) { f.skipBytes(4); at = f.readInt().toLong() and 0xFFFFFFFFL }
            }
            if (at < 0) return@use null
            f.seek(at + 2)
            val count = f.readUnsignedShort()
            val strings = at + f.readUnsignedShort()
            var best: String? = null
            var rank = 0
            for (i in 0 until count) {
                f.seek(at + 6 + i * 12L)
                val platform = f.readUnsignedShort()
                f.readUnsignedShort()
                val language = f.readUnsignedShort()
                val id = f.readUnsignedShort()
                val length = f.readUnsignedShort()
                val offset = f.readUnsignedShort()
                if (id != 1 && id != 16 || platform != 3 && platform != 1 || length > 400) continue
                val score = (if (platform == 3) 2 else 1) + (if (language == 0x409) 2 else 0) + (if (id == 16) 1 else 0)
                if (score <= rank) continue
                f.seek(strings + offset)
                val raw = ByteArray(length).also { f.readFully(it) }
                best = String(raw, if (platform == 3) Charsets.UTF_16BE else Charsets.ISO_8859_1)
                rank = score
            }
            best?.trim()?.take(40)?.ifEmpty { null }
        }
    }.getOrNull()
}
