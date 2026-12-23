package com.notara.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.notara.app.data.TableData

/** v3.0: menata dan menggambar tabel. Lebar kolom mengikuti isinya, tinggi baris mengikuti teks terpanjang. */
class TablePainter(
    private val data: TableData, private val width: Float, private val unit: Float, fontKey: String,
    private val text: Int, private val line: Int, private val head: Int
) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = SIZE * unit; color = text; typeface = NoteFonts.get(fontKey, 400, false) }
    private val bold = TextPaint(paint).apply { typeface = NoteFonts.get(fontKey, 600, false) }
    private val pad = 9 * unit
    private val columns: FloatArray
    private val cells: List<List<StaticLayout>>
    private val rows: FloatArray

    init {
        val n = data.columns.coerceAtLeast(1)
        // Kolom berisi panjang mendapat bagian lebih, tetapi tidak ada yang sampai tidak terbaca.
        val want = FloatArray(n) { c -> data.rows.maxOf { r -> (r.getOrNull(c).orEmpty().lines().maxOf { paint.measureText(it) } + pad * 2).coerceIn(44 * unit, width) } }
        val least = minOf(width / n, 56 * unit)
        val spare = (width - least * n).coerceAtLeast(0f)
        val sum = want.sumOf { (it - least).coerceAtLeast(1f).toDouble() }.toFloat()
        columns = FloatArray(n) { least + spare * (want[it] - least).coerceAtLeast(1f) / sum }
        cells = data.rows.mapIndexed { r, row ->
            List(n) { c ->
                val t = row.getOrNull(c).orEmpty()
                val w = (columns[c] - pad * 2).toInt().coerceAtLeast(1)
                @Suppress("DEPRECATION")
                StaticLayout(t, if (r == 0 && data.header) bold else paint, w, Layout.Alignment.ALIGN_NORMAL, 1.12f, 0f, false)
            }
        }
        rows = FloatArray(cells.size) { r -> cells[r].maxOf { it.height } + pad * 1.5f }
    }

    val height: Float get() = rows.sum()

    fun draw(canvas: Canvas) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = 7 * unit
        val w = columns.sum()
        val h = height
        if (data.header) {
            p.color = head
            canvas.save()
            canvas.clipRect(0f, 0f, w, rows[0])
            canvas.drawRoundRect(RectF(0f, 0f, w, h + r), r, r, p)
            canvas.restore()
        }
        var y = 0f
        cells.forEachIndexed { i, row ->
            var x = 0f
            row.forEachIndexed { c, l ->
                canvas.save()
                canvas.translate(x + pad, y + pad * 0.75f)
                l.draw(canvas)
                canvas.restore()
                x += columns[c]
            }
            y += rows[i]
        }
        p.color = line
        p.style = Paint.Style.STROKE
        p.strokeWidth = unit
        val o = unit / 2
        canvas.drawRoundRect(RectF(o, o, w - o, h - o), r, r, p)
        var at = 0f
        for (i in 0 until rows.size - 1) { at += rows[i]; canvas.drawLine(o, at, w - o, at, p) }
        at = 0f
        for (i in 0 until columns.size - 1) { at += columns[i]; canvas.drawLine(at, o, at, h - o, p) }
    }

    companion object {
        /** Ukuran huruf isi tabel (dp) saat tabelnya selebar kolom acuan. */
        const val SIZE = 14.5f
        /** Bentuk tabel (lebar dibagi tinggi) bila ditata selebar [reference] dp. */
        fun aspect(data: TableData, fontKey: String, reference: Float): Float {
            // Dihitung pada kerapatan 2 supaya pembulatan hurufnya tidak terasa.
            val p = TablePainter(data, reference * 2, 2f, fontKey, 0, 0, 0)
            return reference * 2 / p.height.coerceAtLeast(1f)
        }
    }
}
