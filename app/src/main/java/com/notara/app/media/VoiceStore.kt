package com.notara.app.media

import android.content.Context
import com.notara.app.data.LocalKeys
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * v2.0: penyimpanan rekaman suara catatan. Audio (AAC .m4a) direkam ke cache,
 * lalu disimpan TERENKRIPSI (AES-256-GCM, kunci Keystore yang sama dengan foto)
 * di penyimpanan internal aplikasi: files/voice/<acak>.enc. Salinan polos
 * hanya dibuat sebentar di cache saat diputar, lalu dihapus.
 */
object VoiceStore {

    private const val DIR = "voice"
    private const val PLAY_DIR = "voice_play"
    private const val REC_DIR = "voice_rec"
    private const val IV_BYTES = 12
    /** Rekaman terpanjang yang diterima (sekitar 60 menit AAC 64 kbps). */
    const val MAX_BYTES = 40L * 1024 * 1024
    const val MAX_DURATION_MS = 30 * 60_000

    private fun dir(context: Context): File = File(context.applicationContext.filesDir, DIR).apply { mkdirs() }

    fun file(context: Context, fileName: String): File = File(dir(context), fileName)

    /** File sementara tujuan perekaman. */
    fun newRecordingFile(context: Context): File {
        val d = File(context.applicationContext.cacheDir, REC_DIR).apply { mkdirs() }
        return File(d, "REC_${System.currentTimeMillis()}.m4a")
    }

    /** Enkripsi [plain] (hasil rekaman) ke files/voice. Mengembalikan nama file. */
    fun saveFromFile(context: Context, plain: File): Pair<String, Long> {
        require(plain.exists() && plain.length() > 0) { "Rekaman kosong" }
        require(plain.length() <= MAX_BYTES) { "Rekaman terlalu besar" }
        return saveBytes(context, plain.readBytes())
    }

    fun saveBytes(context: Context, audio: ByteArray): Pair<String, Long> {
        val name = UUID.randomUUID().toString().replace("-", "") + ".enc"
        val target = file(context, name)
        val tmp = File(target.parentFile, "$name.tmp")
        tmp.writeBytes(encrypt(context, audio))
        if (!tmp.renameTo(target)) {
            tmp.delete()
            error("Rekaman gagal disimpan")
        }
        return name to target.length()
    }

    fun readBytes(context: Context, fileName: String): ByteArray = decrypt(context, file(context, fileName).readBytes())

    /** Salinan polos sementara untuk diputar (dihapus oleh [cleanupPlayback]). */
    fun decryptForPlayback(context: Context, fileName: String): File {
        val d = File(context.applicationContext.cacheDir, PLAY_DIR).apply { mkdirs() }
        val out = File(d, "play_${System.nanoTime()}.m4a")
        out.writeBytes(readBytes(context, fileName))
        return out
    }

    fun cleanupPlayback(context: Context) {
        File(context.applicationContext.cacheDir, PLAY_DIR).listFiles()?.forEach { runCatching { it.delete() } }
    }

    /** Hapus rekaman sementara yang tertinggal (mis. aplikasi ditutup saat merekam). */
    fun cleanupRecordings(context: Context) {
        File(context.applicationContext.cacheDir, REC_DIR).listFiles()?.forEach { runCatching { it.delete() } }
    }

    fun delete(context: Context, fileName: String) {
        runCatching { file(context, fileName).delete() }
    }

    fun cleanupOrphans(context: Context, referenced: Set<String>) {
        dir(context).listFiles()?.forEach { f ->
            if (f.name !in referenced) runCatching { f.delete() }
        }
    }

    private fun encrypt(context: Context, plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(LocalKeys.attachmentKey(context), "AES"), GCMParameterSpec(128, iv))
        return iv + cipher.doFinal(plain)
    }

    private fun decrypt(context: Context, data: ByteArray): ByteArray {
        require(data.size > IV_BYTES) { "File rekaman rusak" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(LocalKeys.attachmentKey(context), "AES"),
            GCMParameterSpec(128, data, 0, IV_BYTES)
        )
        return cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES)
    }
}
