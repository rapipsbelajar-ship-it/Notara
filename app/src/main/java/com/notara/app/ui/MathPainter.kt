package com.notara.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.notara.app.data.MathNode
import com.notara.app.data.MathNode.Kind
import com.notara.app.data.MathTex

/** Rumus yang sudah diukur (px), siap digambar di mana saja. */
class MathBox(val width: Float, val ascent: Float, val descent: Float, private val paint: (Canvas, Float, Float) -> Unit) {
    val height: Float get() = ascent + descent
    /** [y] = garis dasar tulisan. */
    fun draw(canvas: Canvas, x: Float, y: Float) = paint(canvas, x, y)

    companion object { val EMPTY = MathBox(0f, 0f, 0f) { _, _, _ -> } }
}

/** v3.0: menata [MathNode] seperti buku cetak: pangkat mengecil, pecahan bertumpuk, kurung setinggi isinya. */
class MathPainter(private val color: Int) {
    private val roman: Typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    private val italic: Typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    private val romanBold: Typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)

    fun layout(tex: String, size: Float): MathBox = box(MathTex.parse(tex).node, size, size, true)

    private fun paint(size: Float, face: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).also { it.textSize = size; it.typeface = face; it.color = color }

    private fun text(t: String, size: Float, face: Typeface, tight: Boolean = false): MathBox {
        val p = paint(size, face)
        val r = android.graphics.Rect()
        p.getTextBounds(t, 0, t.length, r)
        val up = if (tight) -r.top.toFloat() else maxOf(-r.top.toFloat(), size * 0.46f)
        return MathBox(p.measureText(t), up, maxOf(r.bottom.toFloat(), 0f)) { c, x, y -> c.drawText(t, x, y, p) }
    }

    /** [full] = gaya berdiri sendiri (batas di atas-bawah), kalau tidak gaya kecil di dalam pangkat. */
    private fun box(n: MathNode, size: Float, base: Float, full: Boolean): MathBox = when (n) {
        is MathNode.Row -> row(n.items, size, base, full)
        is MathNode.Sym -> sym(n, size, full)
        is MathNode.Space -> MathBox((n.mu * size / 18f), 0f, 0f) { _, _, _ -> }
        is MathNode.Frac -> frac(n, size, base, full)
        is MathNode.Root -> root(n, size, base, full)
        is MathNode.Script -> script(n, size, base, full)
        is MathNode.Fence -> fence(n, size, base, full)
        is MathNode.Accent -> accent(n, size, base, full)
        is MathNode.Grid -> grid(n, size, base)
    }

    private fun small(size: Float, base: Float) = (size * 0.7f).coerceAtLeast(base * 0.5f)

    private fun sym(s: MathNode.Sym, size: Float, full: Boolean): MathBox = when (s.kind) {
        Kind.BIG -> {
            val big = size * if (full) 1.55f else 1.15f
            val b = text(s.text, big, roman, tight = true)
            // Lambang besar berpusat di sumbu rumus, bukan duduk di garis dasar.
            val axis = size * AXIS
            val mid = (b.ascent - b.descent) / 2
            MathBox(b.width, b.ascent - mid + axis, b.descent + mid - axis) { c, x, y -> b.draw(c, x, y - axis + mid) }
        }
        Kind.VAR -> text(s.text, size, if (s.bold) romanBold else italic)
        else -> text(s.text, size, if (s.bold) romanBold else roman)
    }

    private fun kind(n: MathNode): Kind = when (n) {
        is MathNode.Sym -> n.kind
        is MathNode.Script -> kind(n.base)
        is MathNode.Accent -> Kind.VAR
        else -> Kind.ORD
    }

    private fun row(items: List<MathNode>, size: Float, base: Float, full: Boolean): MathBox {
        if (items.isEmpty()) return MathBox.EMPTY
        val boxes = items.map { box(it, size, base, full) }
        val xs = FloatArray(items.size)
        var x = 0f
        val inScript = size < base * 0.95f
        for (i in items.indices) {
            val k = kind(items[i])
            val before = items.getOrNull(i - 1)?.let { kind(it) }
            // Tanda minus di depan bilangan bukan pengurangan, jadi tidak diberi jarak.
            fun operand(b: Kind?) = b != null && b != Kind.BIN && b != Kind.REL && b != Kind.OPEN && b != Kind.PUNCT
            val gap = when {
                items[i] is MathNode.Space || items.getOrNull(i - 1) is MathNode.Space -> 0f
                k == Kind.REL && before != null || before == Kind.REL -> if (inScript) 0.06f else 0.28f
                k == Kind.BIN && operand(before) || before == Kind.BIN && operand(items.getOrNull(i - 2)?.let { kind(it) }) -> if (inScript) 0.04f else 0.22f
                before == Kind.PUNCT -> 0.17f
                (before == Kind.FN || before == Kind.BIG) && k != Kind.OPEN || k == Kind.FN && operand(before) || k == Kind.BIG && operand(before) -> 0.17f
                k == Kind.TEXT && before != null || before == Kind.TEXT -> 0.05f
                else -> 0f
            }
            x += gap * size
            xs[i] = x
            x += boxes[i].width
        }
        return MathBox(x, boxes.maxOf { it.ascent }, boxes.maxOf { it.descent }) { c, ox, y -> boxes.forEachIndexed { i, b -> b.draw(c, ox + xs[i], y) } }
    }

    private fun frac(f: MathNode.Frac, size: Float, base: Float, full: Boolean): MathBox {
        val s = if (full) size * 0.94f else small(size, base)
        val a = box(f.top, s, base, false)
        val b = box(f.bottom, s, base, false)
        val rule = size * 0.055f
        val gap = size * 0.16f
        val axis = size * AXIS
        val w = maxOf(a.width, b.width) + size * 0.24f
        val p = paint(size, roman).apply { strokeWidth = rule }
        return MathBox(w + size * 0.1f, axis + gap + a.height, b.height + gap - axis) { c, x, y ->
            val left = x + size * 0.05f
            if (f.line) c.drawLine(left, y - axis, left + w, y - axis, p)
            a.draw(c, left + (w - a.width) / 2, y - axis - gap - a.descent)
            b.draw(c, left + (w - b.width) / 2, y - axis + gap + b.ascent)
        }
    }

    private fun root(r: MathNode.Root, size: Float, base: Float, full: Boolean): MathBox {
        val b = box(r.body, size, base, full)
        val i = r.index?.let { box(it, small(size, base) * 0.8f, base, false) }
        val gap = size * 0.14f
        val hook = size * 0.55f
        val lead = maxOf(0f, (i?.width ?: 0f) - hook * 0.45f)
        val p = paint(size, roman).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.055f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
        val up = maxOf(b.ascent, size * 0.5f) + gap
        return MathBox(lead + hook + b.width + size * 0.12f, maxOf(up + size * 0.06f, (i?.height ?: 0f) + size * 0.34f), b.descent + size * 0.05f) { c, x, y ->
            val l = x + lead
            c.drawPath(Path().apply {
                moveTo(l + size * 0.02f, y - size * 0.22f)
                lineTo(l + hook * 0.28f, y - size * 0.3f)
                lineTo(l + hook * 0.55f, y + b.descent)
                lineTo(l + hook * 0.94f, y - up)
                lineTo(l + hook + b.width + size * 0.08f, y - up)
            }, p)
            i?.draw(c, l + hook * 0.45f - i.width, y - size * 0.4f)
            b.draw(c, l + hook, y)
        }
    }

    private fun script(n: MathNode.Script, size: Float, base: Float, full: Boolean): MathBox {
        val b = box(n.base, size, base, full)
        val s = small(size, base)
        val up = n.sup?.let { box(it, s, base, false) }
        val low = n.sub?.let { box(it, s, base, false) }
        if (full && (n.base as? MathNode.Sym)?.limits == true) {
            // Batas jumlah dan limit ditaruh di atas dan bawahnya.
            val gap = size * 0.12f
            val w = maxOf(b.width, up?.width ?: 0f, low?.width ?: 0f)
            return MathBox(w, b.ascent + (up?.let { it.height + gap } ?: 0f), b.descent + (low?.let { it.height + gap } ?: 0f)) { c, x, y ->
                b.draw(c, x + (w - b.width) / 2, y)
                up?.draw(c, x + (w - up.width) / 2, y - b.ascent - gap - up.descent)
                low?.draw(c, x + (w - low.width) / 2, y + b.descent + gap + low.ascent)
            }
        }
        val tall = b.ascent > size * 1.1f
        val rise = if (tall) b.ascent - s * 0.35f else maxOf(size * 0.36f, b.ascent - s * 0.42f)
        val drop = if (tall) b.descent + s * 0.1f else maxOf(size * 0.18f, b.descent * 0.8f)
        val pad = size * 0.04f
        return MathBox(
            b.width + pad + maxOf(up?.width ?: 0f, low?.width ?: 0f) + pad,
            maxOf(b.ascent, up?.let { rise + it.ascent } ?: 0f), maxOf(b.descent, low?.let { drop + it.descent } ?: 0f)
        ) { c, x, y ->
            b.draw(c, x, y)
            up?.draw(c, x + b.width + pad, y - rise)
            low?.draw(c, x + b.width + pad, y + drop)
        }
    }

    private fun fence(f: MathNode.Fence, size: Float, base: Float, full: Boolean): MathBox {
        val b = box(f.body, size, base, full)
        val axis = size * AXIS
        val half = maxOf(b.ascent - axis, b.descent + axis, size * 0.5f) + size * 0.06f
        fun w(t: String) = when (t) { "" -> 0f; "|", "‖" -> size * 0.3f; "{", "}" -> size * 0.46f; else -> size * 0.36f }
        val l = w(f.open)
        val r = w(f.close)
        return MathBox(l + b.width + r, half + axis, half - axis) { c, x, y ->
            bracket(c, f.open, x, y - axis, half, l, size)
            b.draw(c, x + l, y)
            bracket(c, f.close, x + l + b.width, y - axis, half, r, size)
        }
    }

    /** Kurung digambar sebagai garis supaya tingginya bebas tanpa hurufnya ikut gepeng. */
    private fun bracket(c: Canvas, t: String, x: Float, mid: Float, half: Float, w: Float, size: Float) {
        if (t.isEmpty()) return
        val p = paint(size, roman).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.06f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val top = mid - half
        val bot = mid + half
        val a = x + w * 0.24f
        val z = x + w * 0.78f
        val path = Path()
        when (t) {
            "(" -> { path.moveTo(z, top); path.quadTo(a - w * 0.18f, mid, z, bot) }
            ")" -> { path.moveTo(a, top); path.quadTo(z + w * 0.18f, mid, a, bot) }
            "[" -> { path.moveTo(z, top); path.lineTo(a, top); path.lineTo(a, bot); path.lineTo(z, bot) }
            "]" -> { path.moveTo(a, top); path.lineTo(z, top); path.lineTo(z, bot); path.lineTo(a, bot) }
            "⌊" -> { path.moveTo(a, top); path.lineTo(a, bot); path.lineTo(z, bot) }
            "⌋" -> { path.moveTo(z, top); path.lineTo(z, bot); path.lineTo(a, bot) }
            "⌈" -> { path.moveTo(z, top); path.lineTo(a, top); path.lineTo(a, bot) }
            "⌉" -> { path.moveTo(a, top); path.lineTo(z, top); path.lineTo(z, bot) }
            "⟨" -> { path.moveTo(z, top); path.lineTo(a, mid); path.lineTo(z, bot) }
            "⟩" -> { path.moveTo(a, top); path.lineTo(z, mid); path.lineTo(a, bot) }
            "|" -> { path.moveTo(x + w / 2, top); path.lineTo(x + w / 2, bot) }
            "‖" -> { path.moveTo(x + w * 0.36f, top); path.lineTo(x + w * 0.36f, bot); path.moveTo(x + w * 0.64f, top); path.lineTo(x + w * 0.64f, bot) }
            "{", "}" -> {
                val flip = t == "}"
                fun h(v: Float) = x + if (flip) w - v else v
                val r = minOf(w * 0.26f, half * 0.4f)
                val m = w * 0.5f
                path.moveTo(h(w * 0.8f), top)
                path.quadTo(h(m), top, h(m), top + r)
                path.lineTo(h(m), mid - r)
                path.quadTo(h(m), mid, h(w * 0.2f), mid)
                path.quadTo(h(m), mid, h(m), mid + r)
                path.lineTo(h(m), bot - r)
                path.quadTo(h(m), bot, h(w * 0.8f), bot)
            }
            else -> { val f = paint(size, roman); c.drawText(t, x, mid + size * 0.3f, f); return }
        }
        c.drawPath(path, p)
    }

    private fun accent(a: MathNode.Accent, size: Float, base: Float, full: Boolean): MathBox {
        val b = box(a.body, size, base, full)
        val p = paint(size, roman).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.05f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val gap = size * 0.1f
        val h = size * 0.14f
        if (a.mark == "_") return MathBox(b.width, b.ascent, b.descent + gap * 1.6f) { c, x, y -> b.draw(c, x, y); c.drawLine(x, y + b.descent + gap, x + b.width, y + b.descent + gap, p) }
        return MathBox(b.width, b.ascent + gap + h, b.descent) { c, x, y ->
            b.draw(c, x, y)
            val at = y - b.ascent - gap
            val m = x + b.width / 2
            val dot = Paint(p).apply { style = Paint.Style.FILL }
            when (a.mark) {
                "¯", "‾" -> { val w = if (a.mark == "‾") b.width else minOf(b.width, size * 0.5f); c.drawLine(m - w / 2, at - h * 0.2f, m + w / 2, at - h * 0.2f, p) }
                "→" -> {
                    val w = maxOf(b.width, size * 0.42f)
                    val r = m + w / 2
                    c.drawPath(Path().apply { moveTo(m - w / 2, at - h * 0.4f); lineTo(r, at - h * 0.4f); moveTo(r - h, at - h); lineTo(r, at - h * 0.4f); lineTo(r - h, at + h * 0.2f) }, p)
                }
                "ˆ" -> c.drawPath(Path().apply { moveTo(m - size * 0.16f, at); lineTo(m, at - h); lineTo(m + size * 0.16f, at) }, p)
                "˜" -> c.drawPath(Path().apply { moveTo(m - size * 0.18f, at - h * 0.2f); quadTo(m - size * 0.09f, at - h, m, at - h * 0.45f); quadTo(m + size * 0.09f, at, m + size * 0.18f, at - h * 0.7f) }, p)
                "˙" -> c.drawCircle(m, at - h * 0.3f, size * 0.05f, dot)
                "¨" -> { c.drawCircle(m - size * 0.09f, at - h * 0.3f, size * 0.05f, dot); c.drawCircle(m + size * 0.09f, at - h * 0.3f, size * 0.05f, dot) }
            }
        }
    }

    private fun grid(g: MathNode.Grid, size: Float, base: Float): MathBox {
        val cells = g.rows.map { r -> r.map { box(it, size * 0.96f, base, false) } }
        val cols = cells[0].indices.map { i -> cells.maxOf { it[i].width } }
        val up = cells.map { r -> maxOf(r.maxOf { it.ascent }, size * 0.6f) }
        val down = cells.map { r -> maxOf(r.maxOf { it.descent }, size * 0.18f) }
        val gapX = size * 0.8f
        val gapY = size * 0.32f
        val w = cols.sum() + gapX * (cols.size - 1)
        val h = up.sum() + down.sum() + gapY * (cells.size - 1)
        val axis = size * AXIS
        return MathBox(w, h / 2 + axis, h / 2 - axis) { c, x, y ->
            var top = y - axis - h / 2
            cells.forEachIndexed { r, row ->
                var left = x
                row.forEachIndexed { i, b -> b.draw(c, left + if (g.left) 0f else (cols[i] - b.width) / 2, top + up[r]); left += cols[i] + gapX }
                top += up[r] + down[r] + gapY
            }
        }
    }

    private companion object {
        /** Tinggi sumbu rumus (garis pecahan, tengah kurung) di atas garis dasar. */
        const val AXIS = 0.27f
    }
}
