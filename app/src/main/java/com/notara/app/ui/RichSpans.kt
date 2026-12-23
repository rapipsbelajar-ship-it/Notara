package com.notara.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.Spanned
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.text.style.UpdateLayout
import com.notara.app.data.LineAttr
import com.notara.app.data.LineKind
import com.notara.app.data.RichStyle
import com.notara.app.data.TextAlign
import com.notara.app.data.TextBase
import kotlin.math.ceil

/**
 * Warna & ukuran yang dipakai [RichEditText] (px). [unit] = satu dp di halaman ini: lebih kecil dari
 * dp layar bila halaman bercoret dari HP yang lebih lebar dikecilkan supaya muat.
 */
data class RichLook(
    val text: Int, val muted: Int, val faint: Int, val accent: Int, val onAccent: Int, val rule: Int, val codeFill: Int,
    val unit: Float, val textPx: Float, val leadingPx: Float,
    /** Px untuk satu satuan ukuran huruf (sudah termasuk pengaturan ukuran huruf HP). */
    val sizeUnit: Float,
    val base: TextBase,
    /** Catatan bercoret dari 2.8: huruf bawaan HP. */
    val legacy: Boolean,
    /** Warna 0..7 di halaman ini. */
    val palette: List<Int>,
    /** Warna stabilo 0..7. */
    val marks: List<Int>,
    /** Jarak garis kertas bila tulisan duduk di atasnya; 0 = bebas. */
    val snapPx: Float = 0f
) {
    val fontKey: String get() = base.font.ifEmpty { if (legacy) "system" else "" }
    fun color(c: Int): Int = if (c in palette.indices) palette[c] else c
    fun markColor(c: Int): Int = if (c in marks.indices) marks[c] else c
    val body: Typeface get() = NoteFonts.get(fontKey, if (base.weight > 0) base.weight else 400, false)
}

/** Gaya huruf untuk satu potongan teks: tebal, miring, dan sejak v3.0 jenis huruf, ukuran, warna, tautan. */
internal class RunSpan(val style: Int, private val look: RichLook, private val heading: Boolean) : MetricAffectingSpan() {
    private val own = RichStyle.look(style)
    private val bold = style and RichStyle.BOLD != 0
    val isCode get() = style and RichStyle.CODE != 0
    val isLink get() = own.link.isNotEmpty()
    /** Warna stabilo teks, 0 = tidak ada. */
    val mark: Int get() = if (own.mark == 0) 0 else (look.markColor(own.mark) and 0x00FFFFFF) or (if (own.mark in 0..7) 0x5C000000 else 0x80000000.toInt())

    private fun font(p: Paint) {
        val italic = style and RichStyle.ITALIC != 0
        val key = own.font.ifEmpty { if (heading && look.fontKey.isEmpty()) NoteFonts.HEADING else look.fontKey }
        val weight = when {
            own.weight > 0 -> if (bold) maxOf(own.weight, 700) else own.weight
            bold || heading -> 700
            look.base.weight > 0 -> look.base.weight
            else -> 400
        }
        p.typeface = when {
            isCode -> Typeface.create(Typeface.MONOSPACE, (if (bold) Typeface.BOLD else 0) or (if (italic) Typeface.ITALIC else 0))
            // Hanya warna atau garis: hurufnya dibiarkan, jadi baris bergaya sama lebarnya tidak bergeser.
            own.font.isEmpty() && own.weight == 0 && !bold && !italic -> p.typeface
            else -> NoteFonts.get(key, weight, italic)
        }
        if (own.size > 0) p.textSize = own.size * look.sizeUnit
        if (isCode) p.textSize *= 0.94f
        if (own.spacing != 0) p.letterSpacing = own.spacing / 100f
    }

    override fun updateMeasureState(p: TextPaint) = font(p)
    override fun updateDrawState(p: TextPaint) {
        font(p)
        if (own.color != 0) p.color = look.color(own.color)
        if (isLink) p.color = look.accent
        if (style and RichStyle.STRIKE != 0) p.isStrikeThruText = true
        if (isLink || style and RichStyle.UNDERLINE != 0) p.isUnderlineText = true
    }
}

/**
 * Alas kode, stabilo teks, hasil pencarian, dan blok kode. Latar bawaan Android mengisi seluruh tinggi
 * baris, jadi kotaknya menjuntai ke jarak antarbaris.
 */
internal class TextBackground {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    fun draw(canvas: Canvas, layout: Layout, text: Spanned, look: RichLook, clipTop: Int, clipBottom: Int, found: List<IntRange>, current: Int) {
        val first = layout.getLineForVertical(clipTop)
        val last = layout.getLineForVertical(clipBottom)
        val from = layout.getLineStart(first)
        val to = layout.getLineEnd(last)
        blocks(canvas, layout, text, look, from, to)
        for (span in text.getSpans(from, to, RunSpan::class.java)) {
            val start = text.getSpanStart(span)
            val end = text.getSpanEnd(span)
            if (span.mark != 0) range(canvas, layout, look, start, end, span.mark, first, last)
            if (span.isCode) range(canvas, layout, look, start, end, look.codeFill, first, last)
        }
        found.forEachIndexed { i, r ->
            if (r.last < from || r.first > to) return@forEachIndexed
            range(canvas, layout, look, r.first, r.last + 1, (look.accent and 0x00FFFFFF) or (if (i == current) 0x80000000.toInt() else 0x38000000), first, last)
        }
    }

    private fun range(canvas: Canvas, layout: Layout, look: RichLook, start: Int, end: Int, color: Int, firstLine: Int, lastLine: Int) {
        if (start >= end) return
        paint.color = color
        val last = layout.getLineForOffset(end)
        for (line in maxOf(layout.getLineForOffset(start), firstLine)..minOf(last, lastLine)) {
            val a = if (start > layout.getLineStart(line)) layout.getPrimaryHorizontal(start) else edge(layout, line, true)
            val b = if (line == last) layout.getPrimaryHorizontal(end) else edge(layout, line, false)
            val left = minOf(a, b)
            val right = maxOf(a, b)
            if (right <= left) continue
            val base = layout.getLineBaseline(line)
            // Tinggi alas mengikuti huruf terbesar di baris itu, tanpa ruang gambar di bawahnya.
            val size = minOf(-layout.getLineAscent(line).toFloat(), look.textPx * 6)
            box.set(left - look.unit, base - maxOf(size * 0.92f, look.textPx * 0.98f), right + look.unit, base + maxOf(size, look.textPx) * 0.3f)
            canvas.drawRoundRect(box, 4 * look.unit, 4 * look.unit, paint)
        }
    }

    private fun edge(layout: Layout, line: Int, start: Boolean): Float =
        if (start == (layout.getParagraphDirection(line) == Layout.DIR_LEFT_TO_RIGHT)) layout.getLineLeft(line) else layout.getLineRight(line)

    /** Baris-baris blok kode yang berurutan jadi satu panel. */
    private fun blocks(canvas: Canvas, layout: Layout, text: Spanned, look: RichLook, from: Int, to: Int) {
        val rows = text.getSpans(from, to, BlockSpan::class.java).filter { it.attr.kind == LineKind.CODE }.sortedBy { text.getSpanStart(it) }
        if (rows.isEmpty()) return
        paint.color = look.codeFill
        var i = 0
        while (i < rows.size) {
            var j = i
            while (j + 1 < rows.size && text.getSpanStart(rows[j + 1]) <= text.getSpanEnd(rows[j]) && rows[j + 1].attr.tag.isEmpty()) j++
            val a = text.getSpanStart(rows[i])
            val b = text.getSpanEnd(rows[j])
            // Panel yang menyambung ke luar layar tidak diberi sudut di sana.
            val above = if (a <= from) 20 * look.unit else 0f
            val lastLine = layout.getLineForOffset((b - 1).coerceAtLeast(a))
            val below = if (b >= to) 20 * look.unit else 0f
            box.set(0f, layout.getLineTop(layout.getLineForOffset(a)) + look.unit - above, layout.width.toFloat(), layout.getLineBaseline(lastLine) + look.textPx * 0.5f + below)
            canvas.drawRoundRect(box, 8 * look.unit, 8 * look.unit, paint)
            i = j + 1
        }
    }
}

/** Jenis baris: ukuran judul, tanda daftar, garis kutipan, rata paragraf, dan jarak baris. */
internal class BlockSpan(val attr: LineAttr, private val look: RichLook, var number: Int) :
    MetricAffectingSpan(), LeadingMarginSpan, LineHeightSpan, AlignmentSpan {
    private fun dp(v: Float) = v * look.unit

    private fun size(p: TextPaint) {
        val k = when (attr.kind) {
            LineKind.H1 -> 1.5f
            LineKind.H2 -> 1.26f
            LineKind.H3 -> 1.12f
            LineKind.CODE -> {
                p.typeface = NoteFonts.get("jetbrains", 400, false)
                p.textSize *= 0.86f
                p.letterSpacing = 0f
                return
            }
            else -> return
        }
        p.textSize *= k
        p.typeface = if (look.legacy && look.base.font.isEmpty()) Typeface.create(p.typeface, Typeface.BOLD)
        else NoteFonts.get(look.fontKey.ifEmpty { NoteFonts.HEADING }, 700, false)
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

    override fun getAlignment(): Layout.Alignment = when (attr.para.align) {
        TextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
        TextAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
        TextAlign.START -> Layout.Alignment.ALIGN_NORMAL
    }

    /** Sela kecil: judul terpisah dari paragraf di atasnya, isi daftar tidak berdempetan. */
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val s = text as? Spanned ?: return
        LineMetrics.begin(fm, start, end)
        measure(s, start, end, fm)
        // Ruang gambar ditambahkan terakhir, apa pun urutan span-nya dipasang.
        s.getSpans(start, end, ReserveSpan::class.java).forEach { it.add(s, start, end, fm) }
        LineMetrics.wrote(fm)
    }

    private fun measure(s: Spanned, start: Int, end: Int, fm: Paint.FontMetricsInt) {
        if (look.snapPx > 0f) {
            // Buku bergaris: setiap baris setinggi kelipatan jarak garis, hurufnya duduk di garisnya.
            val rows = ceil((fm.descent - fm.ascent) / look.snapPx - 0.12f).toInt().coerceAtLeast(1)
            val total = rows * look.snapPx
            // Dibulatkan dari awal paragraf supaya selisih pembulatan tidak menumpuk di catatan panjang.
            fm.descent = (look.snapPx * SIT).toInt()
            fm.ascent = fm.descent - total.toInt()
            fm.top = fm.ascent
            fm.bottom = fm.descent
            return
        }
        val gap = if (attr.para.lineGap > 0) attr.para.lineGap else look.base.lineGap
        if (gap > 0 && gap != 100) {
            val extra = ((fm.descent - fm.ascent) * (gap - 100) / 100f).toInt()
            if (extra > 0) { fm.descent += extra; fm.bottom += extra } else { fm.ascent -= extra; fm.top = fm.ascent }
        }
        val first = start <= s.getSpanStart(this)
        val last = end >= s.getSpanEnd(this)
        if (first && start > 0 && attr.kind.isHeading || first && attr.kind == LineKind.CODE && attr.tag.isNotEmpty()) {
            val up = dp(8f).toInt()
            fm.ascent -= up
            fm.top -= up
        }
        if (last) {
            val own = when (attr.kind) { LineKind.TEXT, LineKind.CODE -> 0f; LineKind.QUOTE -> 2f; else -> 4f }
            val space = if (attr.para.space > 0) attr.para.space else look.base.space
            val down = dp(own + space).toInt()
            fm.descent += down
            fm.bottom += down
        }
    }

    private val inset get() = dp((attr.indent.coerceAtMost(12)) * 9f)

    override fun getLeadingMargin(first: Boolean): Int = when (attr.kind) {
        LineKind.BULLET -> (inset + dp(20f)).toInt()
        LineKind.NUMBER -> (inset + dp(if (number > 99) 38f else 28f)).toInt()
        LineKind.CHECK, LineKind.DONE -> (inset + dp(CHECK_GUTTER)).toInt()
        LineKind.QUOTE -> (inset + dp(16f)).toInt()
        LineKind.CODE -> dp(12f).toInt()
        else -> 0
    }

    override fun drawLeadingMargin(
        c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int,
        text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout?
    ) {
        if (attr.kind == LineKind.TEXT || attr.kind.isHeading || attr.kind == LineKind.CODE) return
        val color = p.color
        val style = p.style
        val stroke = p.strokeWidth
        // Tulisan Arab: tandanya di sisi kanan, dihitung ke arah kiri.
        fun at(v: Float) = x + dir * v
        // Tengah huruf kecil di baris itu, supaya tanda sejajar dengan tulisannya.
        val mid = baseline - p.textSize * 0.34f
        when (attr.kind) {
            LineKind.QUOTE -> {
                p.style = Paint.Style.FILL
                p.color = look.rule
                val a = at(inset + dp(1f))
                val b = at(inset + dp(4f))
                c.drawRoundRect(RectF(minOf(a, b), top.toFloat(), maxOf(a, b), bottom.toFloat()), dp(1.5f), dp(1.5f), p)
            }
            LineKind.DIVIDER -> {
                p.style = Paint.Style.FILL
                p.color = look.faint
                val w = layout?.width?.toFloat() ?: dp(200f)
                val a = at(0f)
                val b = at(w)
                c.drawRect(minOf(a, b), mid - dp(0.6f), maxOf(a, b), mid + dp(0.6f), p)
            }
            LineKind.BULLET -> if (first) {
                p.color = look.accent
                // Tiap tingkat punya bentuk sendiri: titik, lingkaran, garis pendek.
                when (attr.indent / 2 % 3) {
                    0 -> { p.style = Paint.Style.FILL; c.drawCircle(at(inset + dp(7f)), mid, dp(2.6f), p) }
                    1 -> { p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.3f); c.drawCircle(at(inset + dp(7f)), mid, dp(2.5f), p) }
                    else -> { p.style = Paint.Style.STROKE; p.strokeWidth = dp(1.6f); c.drawLine(at(inset + dp(4f)), mid, at(inset + dp(10f)), mid, p) }
                }
            }
            LineKind.NUMBER -> if (first) {
                p.style = Paint.Style.FILL
                p.color = look.accent
                val label = "$number."
                val align = p.textAlign
                p.textAlign = if (dir > 0) Paint.Align.RIGHT else Paint.Align.LEFT
                c.drawText(label, at(inset + dp(if (number > 99) 32f else 22f)), baseline.toFloat(), p)
                p.textAlign = align
            }
            LineKind.CHECK, LineKind.DONE -> if (first) {
                val r = dp(10f)
                val cx = at(inset + r + dp(1f))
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

    companion object {
        const val CHECK_GUTTER = 32f
        /** Bagian jarak garis di bawah garis dasar huruf. */
        const val SIT = 0.17f
    }
}

/**
 * Android meneruskan ukuran baris yang sudah diubah ke baris berikutnya di paragraf yang sama, jadi
 * tambahan jarak menumpuk di paragraf panjang. Ukuran aslinya dicatat di sini dan dikembalikan
 * sebelum baris berikutnya dihitung.
 */
internal class LineMetrics private constructor() {
    private var fm: Paint.FontMetricsInt? = null
    private var start = -1
    private var end = -1
    private val raw = IntArray(4)
    private val out = IntArray(4)

    companion object {
        private val local = object : ThreadLocal<LineMetrics>() { override fun initialValue() = LineMetrics() }

        fun begin(fm: Paint.FontMetricsInt, start: Int, lineEnd: Int) {
            val m = local.get()!!
            // Span lain di baris yang sama sudah mulai duluan: ukuran aslinya tidak ditimpa.
            if (m.fm === fm && m.start == start && m.end == lineEnd && fm.ascent == m.out[0] && fm.descent == m.out[1] && fm.top == m.out[2] && fm.bottom == m.out[3]) return
            if (m.fm === fm && m.end == start) {
                if (fm.ascent == m.out[0]) fm.ascent = m.raw[0]
                if (fm.descent == m.out[1]) fm.descent = m.raw[1]
                if (fm.top == m.out[2]) fm.top = m.raw[2]
                if (fm.bottom == m.out[3]) fm.bottom = m.raw[3]
            }
            m.fm = fm; m.start = start; m.end = lineEnd
            m.raw[0] = fm.ascent; m.raw[1] = fm.descent; m.raw[2] = fm.top; m.raw[3] = fm.bottom
        }

        fun wrote(fm: Paint.FontMetricsInt) {
            val m = local.get()!!
            if (m.fm === fm) { m.out[0] = fm.ascent; m.out[1] = fm.descent; m.out[2] = fm.top; m.out[3] = fm.bottom }
        }
    }
}

/** v3.0: ruang kosong untuk gambar, tabel, atau rumus di bawah satu paragraf ([above] = di atas baris pertama). */
internal class ReserveSpan(val px: Int, val above: Boolean) : LineHeightSpan, UpdateLayout {
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val s = text as? Spanned ?: return
        // Paragraf berformat menambahkannya sendiri, setelah tinggi barisnya pasti.
        if (s.getSpans(start, end, BlockSpan::class.java).any { s.getSpanStart(it) <= start && s.getSpanEnd(it) > start }) return
        LineMetrics.begin(fm, start, end)
        add(s, start, end, fm)
        LineMetrics.wrote(fm)
    }

    fun add(s: Spanned, start: Int, end: Int, fm: Paint.FontMetricsInt) {
        if (above) {
            if (start <= s.getSpanStart(this)) { fm.ascent -= px; fm.top = fm.ascent }
        } else if (end >= s.getSpanEnd(this)) { fm.descent += px; fm.bottom = fm.descent }
    }
}

/** Seluruh isi [rich] siap ditata, dengan ruang gambar [spaces] (px per baris). Untuk halaman cetak. */
internal fun richSpannable(rich: com.notara.app.data.RichText, look: RichLook, spaces: Map<Int, Int>): android.text.SpannableStringBuilder {
    val s = android.text.SpannableStringBuilder(rich.text + "\n")
    val starts = rich.starts()
    val numbers = rich.numbers
    val flag = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    fun end(l: Int) = if (l + 1 < starts.size) starts[l + 1] - 1 else rich.text.length
    rich.lines.forEachIndexed { l, attr ->
        s.setSpan(BlockSpan(attr, look, numbers[l]), starts[l], end(l) + 1, flag)
        if (attr.kind == LineKind.CODE) return@forEachIndexed
        var i = starts[l]
        while (i < end(l)) {
            var j = i + 1
            while (j < end(l) && rich.styles[j] == rich.styles[i]) j++
            if (rich.styles[i] != 0) s.setSpan(RunSpan(rich.styles[i], look, attr.kind.isHeading), i, j, flag)
            i = j
        }
    }
    spaces.forEach { (para, px) ->
        val p = para.coerceIn(0, rich.lines.size - 1)
        s.setSpan(ReserveSpan(px, above = para < 0), starts[p], end(p) + 1, flag)
    }
    return s
}
