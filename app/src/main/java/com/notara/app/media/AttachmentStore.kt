package com.notara.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.notara.app.data.LocalKeys
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * v1.6: penyimpanan foto catatan.
 *
 * Foto diperkecil (sisi terpanjang maks [MAX_SIDE] px, JPEG kualitas 85),
 * diputar sesuai EXIF, lalu disimpan TERENKRIPSI (AES-256-GCM, kunci acak
 * yang dibungkus Android Keystore) di penyimpanan internal aplikasi:
 * files/attachments/<acak>.enc. Galeri dan aplikasi lain tidak bisa melihatnya.
 */
object AttachmentStore {

    const val MAX_SIDE = 1600
    private const val QUALITY = 85
    private const val DIR = "attachments"
    private const val IV_BYTES = 12

    data class Saved(val fileName: String, val width: Int, val height: Int, val sizeBytes: Long)

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, DIR).apply { mkdirs() }

    fun file(context: Context, fileName: String): File = File(dir(context), fileName)

    /**
     * Ambil foto dari [uri] (galeri/kamera), perkecil, putar, enkripsi, simpan. Berat: thread latar.
     *
     * v1.6.2: isi foto LANGSUNG disalin dulu ke penyimpanan internal Notara
     * (files/incoming), lalu diolah dari salinan itu. Beberapa galeri HP
     * (mis. ColorOS) hanya mengizinkan URI dibuka sebentar atau lewat cara
     * tertentu, jadi dicoba beberapa cara membuka file.
     */
    fun importFromUri(context: Context, uri: Uri): Saved {
        val local = copyToInternal(context, uri)
        try {
            return importFromFile(context, local)
        } finally {
            local.delete()
        }
    }

    /** Salin isi [uri] ke files/incoming. Melempar galat pertama yang paling berarti bila semua cara gagal. */
    fun copyToInternal(context: Context, uri: Uri): File {
        val dir = File(context.applicationContext.filesDir, "incoming").apply { mkdirs() }
        val out = File(dir, "in-${System.nanoTime()}.tmp")
        val resolver = context.contentResolver
        val openers: List<() -> java.io.InputStream?> = listOf(
            { resolver.openInputStream(uri) },
            { resolver.openFileDescriptor(uri, "r")?.let { android.os.ParcelFileDescriptor.AutoCloseInputStream(it) } },
            { resolver.openTypedAssetFileDescriptor(uri, "image/*", null)?.createInputStream() },
            { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() },
            { if (uri.scheme == "file") uri.path?.let { java.io.FileInputStream(it) } else null }
        )
        var firstError: Throwable? = null
        for (open in openers) {
            try {
                val input = open() ?: continue
                input.use { ins -> out.outputStream().use { ins.copyTo(it, 64 * 1024) } }
                if (out.length() > 0L) return out
            } catch (e: Throwable) {
                if (e is OutOfMemoryError) throw e
                if (firstError == null || firstError is java.io.FileNotFoundException) firstError = e
            }
        }
        out.delete()
        throw firstError ?: java.io.FileNotFoundException("Foto kosong atau tidak bisa dibuka: ${uri.scheme}://${uri.authority}")
    }

    /** Olah foto dari file lokal (salinan galeri atau hasil kamera). */
    fun importFromFile(context: Context, file: File): Saved {
        require(file.length() > 0L) { "File foto kosong" }
        val decoded = decodeScaled(file)
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val scaled = scaleDown(decoded.bitmap, MAX_SIDE)
        // ImageDecoder sudah memutar gambar sesuai EXIF; BitmapFactory belum.
        val rotated = if (decoded.alreadyRotated) scaled else rotate(scaled, orientation)
        val jpeg = ByteArrayOutputStream().use { out ->
            check(rotated.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)) { "Gagal mengompres foto" }
            out.toByteArray()
        }
        val result = saveJpeg(context, jpeg, rotated.width, rotated.height)
        if (rotated !== decoded.bitmap) rotated.recycle()
        if (scaled !== decoded.bitmap && scaled !== rotated) scaled.recycle()
        decoded.bitmap.recycle()
        return result
    }

    private class Decoded(val bitmap: Bitmap, val alreadyRotated: Boolean)

    /**
     * v1.8: baca foto sebagai bitmap tegak (diputar sesuai EXIF), sisi terpanjang
     * maks [maxSide]. Dipakai untuk membaca teks struk; tidak disimpan.
     */
    fun decodeUpright(file: File, maxSide: Int): Bitmap {
        require(file.length() > 0L) { "File foto kosong" }
        val decoded = decodeScaled(file, maxSide)
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val scaled = scaleDown(decoded.bitmap, maxSide)
        val result = if (decoded.alreadyRotated) scaled else rotate(scaled, orientation)
        if (scaled !== result && scaled !== decoded.bitmap) scaled.recycle()
        if (decoded.bitmap !== result) decoded.bitmap.recycle()
        return result
    }

    /** Pesan galat yang bisa dimengerti pengguna. */
    fun friendlyError(error: Throwable): String = when (error) {
        is SecurityException -> "Notara tidak diberi izin membaca foto itu. Coba lewat Galeri HP di Notara."
        is java.io.FileNotFoundException -> "foto tidak bisa dibuka dari aplikasi pemilih. Coba lewat Galeri HP di Notara."
        is OutOfMemoryError -> "foto terlalu besar untuk memori HP."
        is IllegalArgumentException -> "format foto tidak didukung."
        else -> error.message ?: error.javaClass.simpleName
    }

    /**
     * Baca foto dengan ukuran diperkecil. Coba BitmapFactory dulu; bila gagal
     * (mis. HEIC di sebagian HP), pakai ImageDecoder (Android 9+).
     */
    private fun decodeScaled(file: File, maxSide: Int = MAX_SIDE): Decoded {
        val viaFactory = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "File bukan gambar yang dikenali" }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw IllegalArgumentException("Foto tidak bisa dibaca")
        }
        viaFactory.getOrNull()?.let { return Decoded(it, alreadyRotated = false) }
        val err = viaFactory.exceptionOrNull()
        if (err is OutOfMemoryError) throw err

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val viaDecoder = runCatching {
                val source = android.graphics.ImageDecoder.createSource(file)
                android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = maxOf(w, h)
                    if (longest > maxSide) {
                        val ratio = maxSide.toFloat() / longest
                        decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                    }
                }
            }.getOrNull()
            if (viaDecoder != null) return Decoded(viaDecoder, alreadyRotated = true)
        }
        throw IllegalArgumentException(err?.message ?: "Foto tidak bisa dibaca")
    }

    /** Simpan isi JPEG yang sudah jadi (dipakai saat import backup). */
    fun saveJpeg(context: Context, jpeg: ByteArray, width: Int = 0, height: Int = 0): Saved {
        var w = width
        var h = height
        if (w <= 0 || h <= 0) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, o)
            w = o.outWidth.coerceAtLeast(0)
            h = o.outHeight.coerceAtLeast(0)
        }
        val name = UUID.randomUUID().toString() + ".enc"
        val target = file(context, name)
        val tmp = File(target.parentFile, "$name.tmp")
        tmp.writeBytes(encrypt(context, jpeg))
        check(tmp.renameTo(target)) { "Gagal menyimpan foto" }
        return Saved(name, w, h, jpeg.size.toLong())
    }

    /** Isi JPEG asli (terdekripsi) sebuah lampiran. Berat: thread latar. */
    fun readJpeg(context: Context, fileName: String): ByteArray = decrypt(context, file(context, fileName).readBytes())

    fun delete(context: Context, fileName: String) {
        if (fileName.isBlank()) return
        runCatching { file(context, fileName).delete() }
        cache.snapshot().keys.filter { it.startsWith("$fileName@") }.forEach { cache.remove(it) }
    }

    /** Hapus file foto yang tidak lagi tercatat di database. */
    fun cleanupOrphans(context: Context, referenced: Set<String>) {
        dir(context).listFiles()?.forEach { f ->
            if (f.name !in referenced) runCatching { f.delete() }
        }
    }

    // ------------------------------------------------------------ tampilan

    /** Cache gambar terdekripsi di memori (maks ~1/8 memori aplikasi). */
    private val cache = object : LruCache<String, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(64L * 1024 * 1024).toInt()
    ) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun cached(fileName: String, maxSide: Int): ImageBitmap? = cache.get("$fileName@$maxSide")

    /** Gambar untuk ditampilkan, diperkecil ke sekitar [maxSide] px. Berat: thread latar. */
    fun loadBitmap(context: Context, fileName: String, maxSide: Int): ImageBitmap? {
        val key = "$fileName@$maxSide"
        cache.get(key)?.let { return it }
        return runCatching {
            val jpeg = readJpeg(context, fileName)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            bmp.asImageBitmap().also { cache.put(key, it) }
        }.getOrNull()
    }

    /** Salin foto terdekripsi ke cache/shared untuk dibagikan lewat FileProvider. */
    fun exportForShare(context: Context, fileName: String): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val out = File(dir, "Notara-foto-${System.currentTimeMillis()}.jpg")
        out.writeBytes(readJpeg(context, fileName))
        return out
    }

    /** Bersihkan file sementara (bagikan/kamera) yang lebih tua dari 1 jam. */
    fun cleanupTemp(context: Context) {
        val limit = System.currentTimeMillis() - 60 * 60_000L
        listOf("shared", "camera").forEach { name ->
            File(context.cacheDir, name).listFiles()?.forEach { if (it.lastModified() < limit) runCatching { it.delete() } }
        }
        File(context.filesDir, "incoming").listFiles()?.forEach { if (it.lastModified() < limit) runCatching { it.delete() } }
    }

    // ------------------------------------------------------------ kripto

    internal fun encrypt(context: Context, plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(LocalKeys.attachmentKey(context), "AES"), GCMParameterSpec(128, iv))
        return iv + cipher.doFinal(plain)
    }

    internal fun decrypt(context: Context, data: ByteArray): ByteArray {
        require(data.size > IV_BYTES) { "File foto rusak" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(LocalKeys.attachmentKey(context), "AES"),
            GCMParameterSpec(128, data, 0, IV_BYTES)
        )
        return cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES)
    }

    private fun scaleDown(src: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(src.width, src.height)
        if (longest <= maxSide) return src
        val ratio = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(src, (src.width * ratio).toInt().coerceAtLeast(1), (src.height * ratio).toInt().coerceAtLeast(1), true)
    }

    private fun rotate(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.preScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.preScale(-1f, 1f) }
            else -> return src
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }
}
