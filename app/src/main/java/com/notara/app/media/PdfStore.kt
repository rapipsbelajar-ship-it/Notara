package com.notara.app.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.notara.app.data.PdfDoc
import java.io.File
import java.util.UUID

/**
 * v3.0: dokumen PDF, terenkripsi di files/documents seperti foto dan rekaman. Pembaca PDF Android hanya
 * bisa membuka berkas biasa, jadi selama dibaca isinya disalin sementara ke cache aplikasi (tidak bisa
 * dibuka aplikasi lain) dan dihapus saat pembacanya ditutup.
 */
object PdfStore {
    const val MAX_BYTES = 300L * 1024 * 1024

    /** Pembaca halamannya; diganti di tes, karena pembaca PDF Android hanya ada di HP. */
    @Volatile var pages: (File) -> PageSource = ::RenderedPages

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "documents").apply { mkdirs() }
    private fun temp(context: Context) = File(context.applicationContext.cacheDir, "pdf").apply { mkdirs() }
    fun file(context: Context, name: String) = File(dir(context), name)

    /** Salin PDF dari [uri]. Yang berkata sandi atau rusak ditolak dengan pesan yang jelas. */
    fun import(context: Context, uri: Uri): PdfDoc {
        val tmp = File(temp(context), "in-${System.nanoTime()}.pdf")
        try {
            (context.contentResolver.openInputStream(uri) ?: error("Berkasnya tidak bisa dibuka")).use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var size = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        size += n
                        check(size <= MAX_BYTES) { "PDF-nya terlalu besar (maksimal 300 MB)" }
                        out.write(buf, 0, n)
                    }
                }
            }
            val pages = try {
                pages(tmp).use { it.count }
            } catch (e: SecurityException) {
                error("PDF ini dikunci kata sandi. Buka kuncinya dulu di aplikasi lain.")
            } catch (e: java.io.IOException) {
                error("Itu bukan PDF yang bisa dibaca")
            }
            check(pages > 0) { "PDF ini tidak punya halaman" }
            val name = UUID.randomUUID().toString() + ".enc"
            MediaFiles.write(context, file(context, name)) { out -> tmp.inputStream().use { it.copyTo(out, 64 * 1024) } }
            return PdfDoc(title = title(context, uri), fileName = name, sizeBytes = tmp.length(), pages = pages)
        } finally {
            tmp.delete()
        }
    }

    /** Salinan sementara yang bisa dibaca PdfRenderer; pemanggil menghapusnya. */
    fun open(context: Context, doc: PdfDoc): File {
        val out = File(temp(context), "${doc.id}-${System.nanoTime()}.pdf")
        try {
            (MediaFiles.open(context, file(context, doc.fileName)) ?: error("Berkas PDF-nya tidak ada atau rusak")).use { input -> out.outputStream().use { input.copyTo(it, 64 * 1024) } }
        } catch (e: Throwable) {
            out.delete()
            throw e
        }
        return out
    }

    fun delete(context: Context, name: String) { if (name.isNotBlank()) runCatching { file(context, name).delete() } }

    fun cleanupOrphans(context: Context, names: Set<String>) { dir(context).listFiles()?.forEach { if (it.name !in names) it.delete() } }

    /** Sisa salinan sementara bila aplikasi mati saat PDF terbuka. */
    fun cleanupTemp(context: Context) { val old = System.currentTimeMillis() - 60_000; temp(context).listFiles()?.forEach { if (it.lastModified() < old) it.delete() } }

    /** Berkas asli untuk dibagikan, di folder sementara yang dibersihkan sendiri. */
    fun shareCopy(context: Context, doc: PdfDoc, name: String): File {
        val out = File(File(context.cacheDir, "shared/${System.currentTimeMillis()}").apply { mkdirs() }, "$name.pdf")
        (MediaFiles.open(context, file(context, doc.fileName)) ?: error("Berkas PDF-nya tidak ada atau rusak")).use { input -> out.outputStream().use { input.copyTo(it, 64 * 1024) } }
        return out
    }

    private fun title(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.removeSuffix(".pdf")?.removeSuffix(".PDF")?.take(120)?.ifBlank { null } ?: "Dokumen"
}
