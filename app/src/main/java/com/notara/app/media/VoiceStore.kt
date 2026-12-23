package com.notara.app.media

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * v2.0: penyimpanan rekaman suara catatan. Audio (AAC .m4a) direkam ke cache,
 * lalu disimpan TERENKRIPSI (AES-256-GCM, lihat [MediaFiles], kunci sama dengan foto)
 * di penyimpanan internal aplikasi: files/voice/<acak>.enc. Salinan polos
 * hanya dibuat sebentar di cache saat diputar, lalu dihapus.
 */
object VoiceStore {

    private const val DIR = "voice"
    private const val PLAY_DIR = "voice_play"
    private const val REC_DIR = "voice_rec"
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

    /** Enkripsi [plain] (hasil rekaman) ke files/voice. Mengembalikan nama file dan ukurannya. */
    fun saveFromFile(context: Context, plain: File): Pair<String, Long> {
        require(plain.exists() && plain.length() > 0) { "Rekaman kosong" }
        require(plain.length() <= MAX_BYTES) { "Rekaman terlalu besar" }
        val name = UUID.randomUUID().toString().replace("-", "") + ".enc"
        val target = file(context, name)
        MediaFiles.write(context, target) { out -> plain.inputStream().use { it.copyTo(out, 64 * 1024) } }
        return name to target.length()
    }

    /** Salinan polos sementara untuk diputar (dihapus oleh [cleanupPlayback]). */
    fun decryptForPlayback(context: Context, fileName: String): File {
        val d = File(context.applicationContext.cacheDir, PLAY_DIR).apply { mkdirs() }
        val out = File(d, "play_${System.nanoTime()}.m4a")
        val input = MediaFiles.open(context, file(context, fileName)) ?: error("File rekaman rusak")
        input.use { ins -> out.outputStream().use { ins.copyTo(it, 64 * 1024) } }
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
}
