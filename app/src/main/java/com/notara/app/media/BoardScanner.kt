package com.notara.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.notara.app.data.BoardMath
import java.io.File
import kotlin.math.roundToInt

/** v3.2: luruskan dan jelaskan foto papan tulis di HP, tanpa internet dan tanpa pustaka tambahan. Berat: thread latar. */
object BoardScanner {
    private const val ROWS = 48
    private const val TRIM = 0.008f

    fun load(file: File): Bitmap = AttachmentStore.decodeUpright(file, AttachmentStore.MAX_SIDE)

    /** Tebakan sudut papannya, atau null bila tidak ketemu. */
    fun detect(photo: Bitmap): BoardMath.Quad? {
        val k = minOf(1f, BoardMath.DETECT_SIDE.toFloat() / maxOf(photo.width, photo.height))
        val small = Bitmap.createScaledBitmap(photo, (photo.width * k).roundToInt().coerceAtLeast(1), (photo.height * k).roundToInt().coerceAtLeast(1), true)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        val luma = IntArray(pixels.size) { BoardMath.luma(pixels[it]) }
        val quad = BoardMath.detect(luma, small.width, small.height)
        if (small !== photo) small.recycle()
        return quad
    }

    /** Papan di dalam [quad] dilihat lurus dari depan. */
    fun straighten(photo: Bitmap, quad: BoardMath.Quad): Bitmap {
        val (w, h) = BoardMath.outputSize(quad, photo.width, photo.height, AttachmentStore.MAX_SIDE)
        val from = FloatArray(8) { i -> quad.points[i / 2].let { if (i % 2 == 0) it.x * photo.width else it.y * photo.height } }
        // Dilebihkan sedikit ke luar, supaya bingkai papannya tidak tersisa sebagai garis tipis di tepi.
        val t = if (quad == BoardMath.Quad.FULL) 0f else TRIM * minOf(w, h)
        val to = floatArrayOf(-t, -t, w + t, -t, w + t, h + t, -t, h + t)
        val matrix = Matrix()
        check(matrix.setPolyToPoly(from, 0, to, 0, 4)) { "Sudutnya tidak bisa diluruskan" }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawColor(Color.WHITE); drawBitmap(photo, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
        return out
    }

    /** Salinan [board] yang cahayanya sudah rata. Bayangan dan pantulan lampu dibuang, tulisannya dipertegas. */
    fun clean(board: Bitmap, look: BoardMath.Look): Bitmap {
        if (look == BoardMath.Look.ORIGINAL) return board
        val w = board.width
        val h = board.height
        val cleaner = BoardMath.Cleaner(w, h)
        val block = IntArray(w * ROWS)
        val row = IntArray(w)
        fun each(run: (y: Int, n: Int) -> Unit) { var y = 0; while (y < h) { val n = minOf(ROWS, h - y); board.getPixels(block, 0, w, 0, y, w, n); run(y, n); y += n } }
        each { y, n -> for (r in 0 until n) { System.arraycopy(block, r * w, row, 0, w); cleaner.read(y + r, row) } }
        cleaner.finish()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        each { y, n ->
            for (r in 0 until n) { System.arraycopy(block, r * w, row, 0, w); cleaner.apply(y + r, row, look); System.arraycopy(row, 0, block, r * w, w) }
            out.setPixels(block, 0, w, 0, y, w, n)
        }
        return out
    }

    /** Simpan sementara sebagai JPEG; pemanggil yang menghapusnya. */
    fun write(context: Context, board: Bitmap): File {
        val dir = File(context.filesDir, "incoming").apply { mkdirs() }
        val file = File(dir, "papan-${System.nanoTime()}.jpg")
        file.outputStream().use { check(board.compress(Bitmap.CompressFormat.JPEG, 92, it)) { "Foto papan gagal ditulis" } }
        return file
    }
}
