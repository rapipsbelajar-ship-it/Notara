package com.notara.app.media

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.util.Locale
import kotlin.math.roundToInt

/** Halaman-halaman dokumen. Dipakai dari satu thread bergantian. */
interface PageSource : Closeable {
    val count: Int
    /** Lebar dan tinggi halaman (poin, 1/72 inci). */
    fun size(index: Int): Pair<Int, Int>
    fun render(index: Int, width: Int): Bitmap
}

/** Pembaca PDF bawaan Android: satu halaman dibuka, digambar, lalu ditutup lagi. */
class RenderedPages(file: File) : PageSource {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try { PdfRenderer(fd) } catch (e: Throwable) { fd.close(); throw e }
    override val count: Int get() = renderer.pageCount

    override fun size(index: Int): Pair<Int, Int> = renderer.openPage(index).use { it.width.coerceAtLeast(1) to it.height.coerceAtLeast(1) }

    override fun render(index: Int, width: Int): Bitmap = renderer.openPage(index).use { page ->
        // Halaman yang luar biasa panjang dikecilkan supaya gambarnya tidak menghabiskan memori.
        val height = (width.toLong() * page.height / page.width.coerceAtLeast(1)).coerceIn(1, 8_000).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        // PDF tidak punya warna kertas sendiri: tanpa ini halamannya tembus pandang.
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }

    override fun close() { runCatching { renderer.close() }; runCatching { fd.close() } }
}

/**
 * Penulis PDF bergambar. Tiap halaman satu JPEG yang langsung ditulis ke berkas, jadi mengekspor ratusan halaman
 * tidak menumpuk gambarnya di memori (PdfDocument Android menahan semuanya sampai selesai).
 */
class JpegPdf(out: OutputStream) : Closeable {
    private val out = out.buffered()
    private var at = 0L
    private val offsets = ArrayList<Long>()
    private val pages = ArrayList<Int>()
    private val head = "%PDF-1.4\n"

    init {
        write(head.toByteArray(Charsets.US_ASCII))
        // Penanda berkas biner, dan dua nomor pertama disisihkan untuk katalog dan daftar halaman.
        write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))
        repeat(2) { offsets += 0L }
    }

    private fun write(bytes: ByteArray) { out.write(bytes); at += bytes.size }
    private fun text(s: String) = write(s.toByteArray(Charsets.ISO_8859_1))
    private fun begin(): Int { offsets += at; text("${offsets.size} 0 obj\n"); return offsets.size }
    private fun begin(id: Int) { offsets[id - 1] = at; text("$id 0 obj\n") }

    /** Satu halaman berukuran [w] x [h] poin berisi [jpeg] ([pw] x [ph] piksel, berwarna). */
    fun page(jpeg: ByteArray, pw: Int, ph: Int, w: Int, h: Int) {
        val image = begin()
        text("<< /Type /XObject /Subtype /Image /Width $pw /Height $ph /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n")
        write(jpeg)
        text("\nendstream\nendobj\n")
        val draw = "q $w 0 0 $h 0 0 cm /I Do Q"
        val body = begin()
        text("<< /Length ${draw.length} >>\nstream\n$draw\nendstream\nendobj\n")
        pages += begin()
        text("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] /Resources << /XObject << /I $image 0 R >> >> /Contents $body 0 R >>\nendobj\n")
    }

    override fun close() {
        begin(1); text("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        begin(2); text("<< /Type /Pages /Count ${pages.size} /Kids [${pages.joinToString(" ") { "$it 0 R" }}] >>\nendobj\n")
        val table = at
        text("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { text(String.format(Locale.US, "%010d 00000 n \n", it)) }
        text("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$table\n%%EOF\n")
        out.close()
    }

    companion object {
        /** Lebar gambar halaman saat diekspor: sekitar 200 titik per inci, paling besar 2000 px. */
        fun exportWidth(points: Int): Int = (points * 200f / 72).roundToInt().coerceIn(600, 2_000)
    }
}
