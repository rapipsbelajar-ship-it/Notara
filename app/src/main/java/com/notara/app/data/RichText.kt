package com.notara.app.data

/** Gaya huruf (bit per huruf) di [RichText]. */
object RichStyle {
    const val BOLD = 1
    const val ITALIC = 2
    const val STRIKE = 4
    const val CODE = 8
}

/** Jenis satu baris catatan. */
enum class LineKind {
    TEXT, H1, H2, H3, BULLET, CHECK, DONE, QUOTE;

    val isHeading: Boolean get() = this == H1 || this == H2 || this == H3
    val isCheck: Boolean get() = this == CHECK || this == DONE

    /** Jenis baris baru setelah menekan Enter di baris ini. */
    val next: LineKind get() = when (this) {
        BULLET -> BULLET
        CHECK, DONE -> CHECK
        QUOTE -> QUOTE
        else -> TEXT
    }
}

/** Sifat satu baris: jenis + spasi menjorok yang dipertahankan dari catatan lama. */
data class LineAttr(val kind: LineKind = LineKind.TEXT, val indent: Int = 0)

/**
 * v2.8: isi catatan "langsung jadi". Yang disunting adalah teks polos + gaya per huruf +
 * jenis per baris; simbol markdown tidak pernah tampil. Yang DISIMPAN tetap markdown
 * sederhana seperti versi sebelumnya ([toMarkdown]/[parse]), jadi catatan lama, backup,
 * dan sinkron laptop tetap cocok.
 *
 * Simbol yang memang diketik sebagai huruf (mis. "2*3*4") dilindungi satu huruf tak terlihat
 * ([GUARD]) di depannya, hanya bila tanpa itu artinya akan berubah.
 *
 * Tidak bisa diubah: setiap suntingan membuat salinan baru (dipakai langsung oleh urungkan).
 */
class RichText(val text: String, val styles: ByteArray, val lines: List<LineAttr>) {

    init {
        require(styles.size == text.length) { "gaya ${styles.size} != teks ${text.length}" }
        require(lines.size == text.count { it == '\n' } + 1) { "jumlah baris tidak cocok" }
    }

    val isBlank: Boolean get() = text.isBlank() && lines.all { it.kind == LineKind.TEXT }

    override fun equals(other: Any?): Boolean =
        other is RichText && text == other.text && lines == other.lines && styles.contentEquals(other.styles)

    override fun hashCode(): Int = text.hashCode() * 31 + lines.hashCode()

    /** Nomor baris pada posisi [offset]. */
    fun lineAt(offset: Int): Int {
        var n = 0
        for (i in 0 until offset.coerceIn(0, text.length)) if (text[i] == '\n') n++
        return n
    }

    fun lineStart(offset: Int): Int = if (offset <= 0) 0 else text.lastIndexOf('\n', offset - 1) + 1
    fun lineEnd(offset: Int): Int = text.indexOf('\n', offset.coerceIn(0, text.length)).let { if (it < 0) text.length else it }

    /** Posisi awal tiap baris. */
    fun starts(): IntArray {
        val out = IntArray(lines.size)
        var n = 1
        for (i in text.indices) if (text[i] == '\n') out[n++] = i + 1
        return out
    }

    /** Gaya yang akan dipakai huruf baru di [offset] (ikut huruf sebelumnya di baris yang sama). */
    fun styleBefore(offset: Int): Int =
        if (offset <= 0 || offset > text.length || text[offset - 1] == '\n') 0 else styles[offset - 1].toInt()

    /** Hasil [replace]: isi baru + pergeseran baris (untuk coretan yang ditambatkan ke baris). */
    class Edit(val text: RichText, val line: Int, val removedLines: Int, val insertedLines: Int, val atLineStart: Boolean)

    /**
     * Ganti [count] huruf mulai [start] dengan [inserted]. Papan ketik sering mengganti seluruh
     * kata setiap ketukan, jadi huruf yang sama di awal/akhir mempertahankan gayanya.
     * [style] = gaya paksa untuk huruf baru (tombol B baru ditekan), null = ikut sekitarnya.
     */
    fun replace(start: Int, count: Int, inserted: String, style: Int? = null): Edit {
        val old = text.substring(start, start + count)
        var pre = 0
        while (pre < old.length && pre < inserted.length && old[pre] == inserted[pre]) pre++
        var suf = 0
        while (suf < old.length - pre && suf < inserted.length - pre && old[old.length - 1 - suf] == inserted[inserted.length - 1 - suf]) suf++
        val at = start + pre
        val cut = count - pre - suf
        val add = inserted.substring(pre, inserted.length - suf)

        val fill = style ?: if (cut > 0 && old[pre] != '\n') styles[at].toInt() else styleBefore(at)
        val newText = StringBuilder(text.length - cut + add.length).append(text, 0, at).append(add).append(text, at + cut, text.length).toString()
        val newStyles = ByteArray(newText.length)
        System.arraycopy(styles, 0, newStyles, 0, at)
        for (i in add.indices) newStyles[at + i] = if (add[i] == '\n') 0 else fill.toByte()
        System.arraycopy(styles, at + cut, newStyles, at + add.length, text.length - at - cut)

        val line = lineAt(at)
        val lineBegin = lineStart(at)
        val gone = text.substring(at, at + cut).count { it == '\n' }
        val fresh = add.count { it == '\n' }
        val atStart = at == lineBegin
        val attrs = ArrayList<LineAttr>(lines.size - gone + fresh)
        attrs.addAll(lines.subList(0, line))
        val first = lines[line]
        val last = lines[line + gone]
        // Baris yang teksnya masih ada menentukan jenis hasil gabungan.
        val keep = if (gone > 0 && atStart) last else first
        if (fresh == 0) {
            attrs += keep
        } else {
            val carry = LineAttr(keep.kind.next, keep.indent)
            if (atStart && cut == 0) {
                // Enter di awal baris: baris aslinya turun, baris kosong baru di atasnya.
                repeat(fresh) { attrs += carry }
                attrs += keep
            } else {
                attrs += first
                repeat(fresh) { attrs += carry }
            }
        }
        attrs.addAll(lines.subList(line + gone + 1, lines.size))
        return Edit(RichText(newText, newStyles, attrs), line, gone, fresh, atStart && cut == 0)
    }

    fun withLines(range: IntRange, change: (LineAttr) -> LineAttr): RichText =
        RichText(text, styles, lines.mapIndexed { i, a -> if (i in range) change(a) else a })

    /** True bila semua huruf (selain ganti baris) di [start, end) punya [bit]. */
    fun hasStyle(start: Int, end: Int, bit: Int): Boolean {
        var any = false
        for (i in start until end) {
            if (text[i] == '\n') continue
            if (styles[i].toInt() and bit == 0) return false
            any = true
        }
        return any
    }

    fun setStyle(start: Int, end: Int, bit: Int, on: Boolean): RichText {
        val s = styles.copyOf()
        for (i in start until end) if (text[i] != '\n') {
            s[i] = (if (on) s[i].toInt() or bit else s[i].toInt() and bit.inv()).toByte()
        }
        return RichText(text, s, lines)
    }

    /** Gabungkan isi lain di posisi [start] mengganti [count] huruf (tempel teks berformat). */
    fun insert(start: Int, count: Int, other: RichText): Edit {
        val edit = replace(start, count, "\u0000".repeat(other.text.length.coerceAtMost(1)), 0)
        if (other.text.isEmpty()) return edit
        val base = edit.text
        val s = ByteArray(base.text.length - 1 + other.text.length)
        System.arraycopy(base.styles, 0, s, 0, start)
        System.arraycopy(other.styles, 0, s, start, other.styles.size)
        System.arraycopy(base.styles, start + 1, s, start + other.styles.size, base.styles.size - start - 1)
        val t = base.text.substring(0, start) + other.text + base.text.substring(start + 1)
        val line = base.lineAt(start)
        val own = base.lines[line]
        // Baris pertama memakai jenis tempelan bila ditempel di baris yang masih polos dan kosong.
        val emptyBefore = start == base.lineStart(start) && own.kind == LineKind.TEXT
        val attrs = base.lines.toMutableList()
        attrs.removeAt(line)
        attrs.addAll(line, other.lines.mapIndexed { i, a -> if (i == 0 && !emptyBefore) own else a })
        return Edit(RichText(t, s, attrs), line, edit.removedLines, other.lines.size - 1, edit.atLineStart)
    }

    fun slice(start: Int, end: Int): RichText {
        val first = lineAt(start)
        val last = lineAt(end)
        return RichText(text.substring(start, end), styles.copyOfRange(start, end), lines.subList(first, last + 1).toList())
    }

    // ------------------------------------------------------------ simpan & baca

    fun toMarkdown(): String {
        val out = StringBuilder(text.length + 16)
        val starts = starts()
        for (i in lines.indices) {
            val s = starts[i]
            val e = if (i + 1 < starts.size) starts[i + 1] - 1 else text.length
            if (i > 0) out.append('\n')
            out.append(lineMarkdown(lines[i], text.substring(s, e), styles.copyOfRange(s, e)))
        }
        return out.toString()
    }

    /** Teks polos yang enak dibaca (dibagikan ke aplikasi lain, pratinjau). */
    fun toPlain(): String {
        val rows = text.split('\n')
        return rows.mapIndexed { i, row ->
            val pad = " ".repeat(lines[i].indent)
            when (lines[i].kind) {
                LineKind.BULLET -> "$pad• $row"
                LineKind.CHECK -> "$pad☐ $row"
                LineKind.DONE -> "$pad☑ $row"
                else -> row
            }
        }.joinToString("\n")
    }

    companion object {
        /** Huruf tak terlihat (word joiner) di depan simbol yang harus dibaca sebagai huruf biasa. */
        const val GUARD = '\u2060'
        val EMPTY = RichText("", ByteArray(0), listOf(LineAttr()))

        fun parse(markdown: String): RichText {
            val text = StringBuilder(markdown.length)
            val styles = java.io.ByteArrayOutputStream(markdown.length)
            val attrs = ArrayList<LineAttr>()
            markdown.lines().forEachIndexed { i, raw ->
                if (i > 0) { text.append('\n'); styles.write(0) }
                val (attr, body) = parseLine(raw)
                attrs += attr
                val (t, s) = parseInline(body)
                text.append(t)
                styles.write(s, 0, s.size)
            }
            return RichText(text.toString(), styles.toByteArray(), attrs)
        }

        fun plain(markdown: String): String = parse(markdown).toPlain()

        /** Jenis baris + sisa teksnya, dengan aturan yang sama seperti Notara sebelumnya. */
        fun parseLine(raw: String): Pair<LineAttr, String> {
            when {
                raw.startsWith("### ") -> return LineAttr(LineKind.H3) to raw.substring(4)
                raw.startsWith("## ") -> return LineAttr(LineKind.H2) to raw.substring(3)
                raw.startsWith("# ") -> return LineAttr(LineKind.H1) to raw.substring(2)
            }
            val t = raw.trimStart()
            val indent = raw.length - t.length
            fun rest(n: Int) = t.substring(n).let { if (it.startsWith(" ")) it.substring(1) else it }
            return when {
                t.startsWith("- [ ]") -> LineAttr(LineKind.CHECK, indent) to rest(5)
                t.startsWith("- [x]", ignoreCase = true) -> LineAttr(LineKind.DONE, indent) to rest(5)
                t.startsWith("- ") || t.startsWith("* ") -> LineAttr(LineKind.BULLET, indent) to t.substring(2)
                t.startsWith("> ") -> LineAttr(LineKind.QUOTE, indent) to t.substring(2)
                else -> LineAttr() to raw
            }
        }

        private fun prefix(a: LineAttr): String = when (a.kind) {
            LineKind.TEXT -> ""
            LineKind.H1 -> "# "
            LineKind.H2 -> "## "
            LineKind.H3 -> "### "
            LineKind.BULLET -> " ".repeat(a.indent) + "- "
            LineKind.CHECK -> " ".repeat(a.indent) + "- [ ] "
            LineKind.DONE -> " ".repeat(a.indent) + "- [x] "
            LineKind.QUOTE -> " ".repeat(a.indent) + "> "
        }

        private fun lineMarkdown(attr: LineAttr, text: String, styles: ByteArray): String {
            fun fits(candidate: String): Boolean {
                val (a, body) = parseLine(candidate)
                if (a.kind != attr.kind || (a.kind != LineKind.TEXT && !a.kind.isHeading && a.indent != attr.indent)) return false
                val (t, s) = parseInline(body)
                return t == text && s.contentEquals(styles)
            }
            val p = prefix(attr)
            val simple = p + inlineMarkdown(text, styles, guard = false)
            if (fits(simple)) return simple
            val guarded = p + inlineMarkdown(text, styles, guard = true)
            if (fits(guarded)) return guarded
            // Baris biasa yang kebetulan diawali "- ", "# ", dan sejenisnya.
            return p + GUARD + GUARD + inlineMarkdown(text, styles, guard = true)
        }

        private fun marks(diff: Int): String = buildString {
            if (diff and RichStyle.STRIKE != 0) append("~~")
            if (diff and RichStyle.BOLD != 0) append("**")
            if (diff and RichStyle.ITALIC != 0) append('*')
        }

        private fun inlineMarkdown(text: String, styles: ByteArray, guard: Boolean): String {
            val out = StringBuilder(text.length + 8)
            var current = 0
            for (i in 0..text.length) {
                var next = if (i < text.length) styles[i].toInt() else 0
                val ch = if (i < text.length) text[i] else ' '
                // Kode tidak bisa memuat tanda kode itu sendiri.
                if (ch == '`') next = next and RichStyle.CODE.inv()
                if (next != current) {
                    if (current and RichStyle.CODE != 0 && (next and RichStyle.CODE == 0 || (next xor current) != 0)) out.append('`')
                    val diff = (next xor current) and RichStyle.CODE.inv()
                    out.append(marks(diff))
                    if (next and RichStyle.CODE != 0) out.append('`')
                    current = next
                }
                if (i == text.length) break
                if (guard && current and RichStyle.CODE == 0 && (ch == '*' || ch == '`' || ch == '~')) out.append(GUARD)
                out.append(ch)
            }
            return out.toString()
        }

        /**
         * Baca gaya dalam satu baris. Tanda dibaca sebagai saklar (nyala/mati) yang hanya
         * berlaku bila ada pasangannya; tanda tanpa pasangan tetap huruf biasa.
         */
        fun parseInline(line: String): Pair<String, ByteArray> {
            // 1. Pecah jadi potongan: huruf biasa, kode, atau tanda.
            class Token(val text: String, val code: Boolean, val bold: Boolean, val italic: Boolean, val strike: Boolean) {
                val mark get() = bold || italic || strike
            }
            if (line.none { it == '*' || it == '`' || it == '~' || it == GUARD }) return line to ByteArray(line.length)
            val tokens = ArrayList<Token>()
            val plain = StringBuilder()
            fun flush() { if (plain.isNotEmpty()) { tokens += Token(plain.toString(), false, false, false, false); plain.clear() } }
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == GUARD -> {
                        // Dua pelindung berurutan = hanya pemisah di awal baris, tanpa huruf.
                        if (i + 1 < line.length && line[i + 1] != GUARD) plain.append(line[i + 1])
                        i += 2
                    }
                    ch == '`' -> {
                        val end = line.indexOf('`', i + 1)
                        if (end > i + 1) {
                            flush(); tokens += Token(line.substring(i + 1, end), true, false, false, false); i = end + 1
                        } else { plain.append(ch); i++ }
                    }
                    ch == '*' || ch == '~' -> {
                        var n = 1
                        while (i + n < line.length && line[i + n] == ch) n++
                        val run = line.substring(i, i + n)
                        if ((ch == '*' && n <= 3) || (ch == '~' && n == 2)) {
                            flush()
                            tokens += Token(run, false, ch == '*' && n >= 2, ch == '*' && n != 2, ch == '~')
                        } else plain.append(run)
                        i += n
                    }
                    else -> { plain.append(ch); i++ }
                }
            }
            flush()
            // 2. Saklar tanpa pasangan (terakhir, bila jumlahnya ganjil) dibaca sebagai huruf.
            fun oddLast(pick: (Token) -> Boolean): Token? = tokens.filter(pick).let { if (it.size % 2 == 1) it.last() else null }
            val loneBold = oddLast { it.bold }
            val loneItalic = oddLast { it.italic }
            val loneStrike = oddLast { it.strike }
            // 3. Susun teks + gaya.
            val text = StringBuilder(line.length)
            val styles = java.io.ByteArrayOutputStream(line.length)
            var on = 0
            fun put(s: String, style: Int) { text.append(s); repeat(s.length) { styles.write(style) } }
            tokens.forEach { t ->
                if (!t.mark) { put(t.text, if (t.code) on or RichStyle.CODE else on); return@forEach }
                if (t === loneStrike) put("~~", on) else if (t.strike) on = on xor RichStyle.STRIKE
                if (t === loneBold) put("**", on) else if (t.bold) on = on xor RichStyle.BOLD
                if (t === loneItalic) put("*", on) else if (t.italic) on = on xor RichStyle.ITALIC
            }
            return text.toString() to styles.toByteArray()
        }

        /** Awalan yang diketik di awal baris lalu spasi: langsung jadi jenis baris. */
        fun typedPrefix(kind: LineKind, before: String): LineKind? = when {
            kind == LineKind.TEXT -> when (before) {
                "- ", "* ", "• " -> LineKind.BULLET
                "[] ", "[ ] " -> LineKind.CHECK
                "# " -> LineKind.H1
                "## " -> LineKind.H2
                "### " -> LineKind.H3
                "> " -> LineKind.QUOTE
                else -> null
            }
            kind == LineKind.BULLET && (before == "[] " || before == "[ ] ") -> LineKind.CHECK
            else -> null
        }
    }
}
