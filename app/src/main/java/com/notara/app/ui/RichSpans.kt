package com.notara.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.Spanned
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import com.notara.app.data.LineAttr
import com.notara.app.data.LineKind
import com.notara.app.data.RichStyle

/** Huruf halaman catatan. [heading] null = judul memakai huruf isi yang ditebalkan. */
data class RichFonts(val body: Typeface, val bold: Typeface?, val heading: Typeface?)

/**
 * Warna & ukuran yang dipakai [RichEditText] (px). [unit] = satu dp di halaman ini: lebih kecil dari
 * dp layar bila halaman bercoret dari HP yang lebih lebar dikecilkan supaya muat.
 */
data class RichLook(
    val text: Int, val muted: Int, val faint: Int, val accent: Int, val onAccent: Int, val rule: Int, val codeFill: Int,
    val unit: Float, val textPx: Float, val leadingPx: Float, val fonts: RichFonts
)

/** Gaya huruf (tebal, miring, coret, kode) untuk satu potongan teks. */
internal class RunSpan(private val bits: Int, private val look: RichLook) : MetricAffectingSpan() {
    private fun font(p: Paint) {
        val bold = bits and RichStyle.BOLD != 0
        val italic = bits and RichStyle.ITALIC != 0
        val current = p.typeface ?: look.fonts.body
        // Judul sudah punya huruf tebalnya sendiri; isi memakai berkas huruf tebal yang asli, bukan tebal buatan.
        val base = when {
            bits and RichStyle.CODE != 0 -> Typeface.MONOSPACE
            bold && look.fonts.bold != null && current == look.fonts.body -> look.fonts.bold
            else -> current
        }
        var style = current.style
        if (bold && base !== look.fonts.bold && current != look.fonts.heading) style = style or Typeface.BOLD
        if (italic) style = style or Typeface.ITALIC
        p.typeface = Typeface.create(base, style)
        if (bits and RichStyle.CODE != 0) p.textSize *= 0.94f
    }

    override fun updateMeasureState(p: TextPaint) = font(p)
    override fun updateDrawState(p: TextPaint) {
        font(p)
        if (bits and RichStyle.STRIKE != 0) p.isStrikeThruText = true
        if (bits and RichStyle.CODE != 0) p.bgColor = look.codeFill
    }
}

/** Jenis baris: ukuran judul, titik daftar, lingkaran centang, dan garis kutipan. */
internal class BlockSpan(val attr: LineAttr, private val look: RichLook) : MetricAffectingSpan(), LeadingMarginSpan, LineHeightSpan {
    private fun dp(v: Float) = v * look.unit

    private fun size(p: TextPaint) {
        val k = when (attr.kind) {
            LineKind.H1 -> 1.5f
            LineKind.H2 -> 1.26f
            LineKind.H3 -> 1.12f
            else -> return
        }
        p.textSize *= k
        p.typeface = look.fonts.heading ?: Typeface.create(p.typeface, Typeface.BOLD)
    }

    override fun updateMeasureState(p: TextPaint) = size(p)
    override fun updateDrawState(p: TextPaint) {
        size(p)
        when (attr.kind) {
            LineKind.DONE -> { p.color = look.muted; p.isStrikeThruText = true }
            LineKind.QUOTE -> p.color = look.muted
            else -> Unit
        }
    }

    /** Sela kecil: judul terpisah dari paragraf di atasnya, isi daftar tidak berdempetan. */
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val s = text as? Spanned ?: return
        val first = start <= s.getSpanStart(this)
        val last = end >= s.getSpanEnd(this)
        if (attr.kind.isHeading && first && start > 0) {
            val up = dp(8f).toInt()
            fm.ascent -= up
            fm.top -= up
        }
        if (last) {
            val down = dp(if (attr.kind == LineKind.QUOTE) 2f else 4f).toInt()
            fm.descent += down
            fm.bottom += down
        }
    }

    private val inset get() = dp((attr.indent.coerceAtMost(12)) * 9f)

    override fun getLeadingMargin(first: Boolean): Int = when (attr.kind) {
        LineKind.BULLET -> (inset + dp(20f)).toInt()
        LineKind.CHECK, LineKind.DONE -> (inset + dp(CHECK_GUTTER)).toInt()
        LineKind.QUOTE -> (inset + dp(16f)).toInt()
        else -> 0
    }

    override fun drawLeadingMargin(
        c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int,
        text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout?
    ) {
        val color = p.color
        val style = p.style
        val stroke = p.strokeWidth
        val left = x + inset
        // Tengah huruf kecil di baris itu, supaya tanda sejajar dengan tulisannya.
        val mid = baseline - p.textSize * 0.34f
        when (attr.kind) {
            LineKind.QUOTE -> {
                p.style = Paint.Style.FILL
                p.color = look.rule
                c.drawRoundRect(RectF(left + dp(1f), top.toFloat(), left + dp(4f), bottom.toFloat()), dp(1.5f), dp(1.5f), p)
            }
            LineKind.BULLET -> if (first) {
                p.style = Paint.Style.FILL
                p.color = look.accent
                c.drawCircle(left + dp(7f), mid, dp(2.6f), p)
            }
            LineKind.CHECK, LineKind.DONE -> if (first) {
                val r = dp(10f)
                val cx = left + r + dp(1f)
                if (attr.kind == LineKind.DONE) {
                    p.style = Paint.Style.FILL
                    p.color = look.accent
                    c.drawCircle(cx, mid, r, p)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = dp(2f)
                    p.color = look.onAccent
                    c.drawPath(Path().apply {
                        moveTo(cx - r * 0.42f, mid + r * 0.03f)
                        lineTo(cx - r * 0.1f, mid + r * 0.36f)
                        lineTo(cx + r * 0.45f, mid - r * 0.32f)
                    }, p)
                } else {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = dp(1.6f)
                    p.color = look.faint
                    c.drawCircle(cx, mid, r - dp(0.8f), p)
                }
            }
            else -> Unit
        }
        p.color = color
        p.style = style
        p.strokeWidth = stroke
    }

    companion object { const val CHECK_GUTTER = 32f }
}

