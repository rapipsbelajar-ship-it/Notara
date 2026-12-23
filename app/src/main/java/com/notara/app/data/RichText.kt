package com.notara.app.data

/** Jenis satu baris catatan. */
enum class LineKind {
    TEXT, H1, H2, H3, BULLET, CHECK, DONE, QUOTE,
    /** v3.0: daftar bernomor, garis pemisah, dan baris blok kode. */
    NUMBER, DIVIDER, CODE;

    val isHeading: Boolean get() = this == H1 || this == H2 || this == H3
    val isCheck: Boolean get() = this == CHECK || this == DONE
    val isList: Boolean get() = this == BULLET || this == NUMBER || isCheck

    /** Jenis baris baru setelah menekan Enter di baris ini. */
    val next: LineKind get() = when (this) {
        BULLET -> BULLET
        CHECK, DONE -> CHECK
        QUOTE -> QUOTE
        NUMBER -> NUMBER
        CODE -> CODE
        else -> TEXT
    }
}

/** Sifat satu baris: jenis + spasi menjorok yang dipertahankan dari catatan lama. */
data class LineAttr(
    val kind: LineKind = LineKind.TEXT,
    val indent: Int = 0,
    /** Nomor awal bila daftar bernomornya tidak melanjutkan baris di atasnya (0 = lanjut, atau 1). */
    val start: Int = 0,
    /** Bahasa blok kode ("kotlin" pada ```kotlin), hanya di baris pertamanya. */
    val tag: String = "",
    val para: ParaLook = ParaLook.NONE
) {
    /** Kembali jadi baris biasa; tata letak paragrafnya tetap. */
    fun plain(): LineAttr = LineAttr(para = para)
    fun of(kind: LineKind, indent: Int = 0): LineAttr = LineAttr(kind, indent, para = para)
}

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
class RichText(val text: String, val styles: IntArray, val lines: List<LineAttr>) {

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
        if (offset <= 0 || offset > text.length || text[offset - 1] == '\n') 0 else {
            // Tautan tidak menjalar ke huruf yang diketik sesudahnya.
            val s = styles[offset - 1]
            val look = RichStyle.look(s)
            if (look.link.isEmpty() || (offset < text.length && RichStyle.look(styles[offset]).link == look.link)) s else RichStyle.withLook(s, look.unlinked())
        }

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

        val fill = style ?: if (cut > 0 && old[pre] != '\n') styles[at] else styleBefore(at)
        val newText = StringBuilder(text.length - cut + add.length).append(text, 0, at).append(add).append(text, at + cut, text.length).toString()
        val newStyles = IntArray(newText.length)
        System.arraycopy(styles, 0, newStyles, 0, at)
        for (i in add.indices) newStyles[at + i] = if (add[i] == '\n') 0 else fill
        System.arraycopy(styles, at + cut, newStyles, at + add.length, text.length - at - cut)

        val line = lineAt(at)
        val lineBegin = lineStart(at)
        val gone = text.substring(at, at + cut).count { it == '\n' }
        val fresh = add.count { it == '\n' }
        // Garis pemisah selalu kosong: Enter di sana berarti menulis di bawahnya.
        val atStart = at == lineBegin && !(gone == 0 && lines[line].kind == LineKind.DIVIDER)
        val attrs = ArrayList<LineAttr>(lines.size - gone + fresh)
        attrs.addAll(lines.subList(0, line))
        val first = lines[line]
        val last = lines[line + gone]
        // Baris yang teksnya masih ada menentukan jenis hasil gabungan.
        val keep = if (gone > 0 && atStart) last else first
        if (fresh == 0) {
            attrs += keep
        } else {
            val carry = LineAttr(keep.kind.next, if (keep.kind.next == LineKind.TEXT) 0 else keep.indent, para = keep.para)
            if (atStart && cut == 0) {
                // Enter di awal baris: baris aslinya turun, baris kosong baru di atasnya.
                repeat(fresh) { attrs += if (it == 0) carry.copy(start = keep.start) else carry }
                attrs += if (keep.start != 0) keep.copy(start = 0) else keep
            } else {
                attrs += first
                repeat(fresh) { attrs += carry }
            }
        }
        attrs.addAll(lines.subList(line + gone + 1, lines.size))
        // Garis pemisah yang diketiki menjadi baris biasa.
        if (add.isNotEmpty()) {
            var from = lineBegin
            for (l in line..line + fresh) {
                val to = newText.indexOf('\n', from).let { if (it < 0) newText.length else it }
                if (attrs[l].kind == LineKind.DIVIDER && to > from) attrs[l] = attrs[l].plain()
                from = to + 1
            }
        }
        return Edit(RichText(newText, newStyles, attrs), line, gone, fresh, atStart && cut == 0)
    }

    fun withLines(range: IntRange, change: (LineAttr) -> LineAttr): RichText =
        RichText(text, styles, lines.mapIndexed { i, a -> if (i in range) change(a) else a })

    /** True bila semua huruf (selain ganti baris) di [start, end) punya [bit]. */
    fun hasStyle(start: Int, end: Int, bit: Int): Boolean {
        var any = false
        for (i in start until end) {
            if (text[i] == '\n') continue
            if (styles[i] and bit == 0) return false
            any = true
        }
        return any
    }

    fun setStyle(start: Int, end: Int, bit: Int, on: Boolean): RichText {
        val s = styles.copyOf()
        for (i in start until end) if (text[i] != '\n') {
            s[i] = if (on) s[i] or bit else s[i] and bit.inv()
        }
        return RichText(text, s, lines)
    }

    /** v3.0: ubah penampilan huruf (jenis huruf, ukuran, warna, tautan) di [start, end). */
    fun setLook(start: Int, end: Int, change: (CharLook) -> CharLook): RichText {
        val s = styles.copyOf()
        // Potongan bergaya sama cukup dihitung sekali.
        var last = -1
        var lastNew = 0
        for (i in start until end) if (text[i] != '\n') {
            if (s[i] != last) { last = s[i]; lastNew = RichStyle.withLook(last, change(RichStyle.look(last))) }
            s[i] = lastNew
        }
        return RichText(text, s, lines)
    }

    /** Penampilan yang sama di seluruh [start, end), atau null bila campur. */
    fun <T> common(start: Int, end: Int, pick: (CharLook) -> T): T? {
        var value: T? = null
        var any = false
        var last = -1
        for (i in start until end) {
            if (text[i] == '\n' || (any && styles[i] == last)) continue
            last = styles[i]
            val v = pick(RichStyle.look(last))
            if (any && v != value) return null
            value = v
            any = true
        }
        return value
    }

    /** Rentang tautan di sekitar [offset], atau null. */
    fun linkAt(offset: Int): Pair<IntRange, String>? {
        if (offset !in text.indices) return null
        val url = RichStyle.look(styles[offset]).link
        if (url.isEmpty()) return null
        var a = offset
        while (a > 0 && RichStyle.look(styles[a - 1]).link == url) a--
        var b = offset
        while (b + 1 < text.length && RichStyle.look(styles[b + 1]).link == url) b++
        return a..b to url
    }

    /** Nomor yang tampil di tiap baris daftar bernomor (0 untuk baris lain). */
    val numbers: IntArray by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val out = IntArray(lines.size)
        // Hitungan terakhir per tingkat menjorok.
        val last = HashMap<Int, Int>()
        lines.forEachIndexed { i, a ->
            if (a.kind != LineKind.NUMBER) {
                if (a.kind.isList) last.keys.removeAll { it >= a.indent } else last.clear()
                return@forEachIndexed
            }
            last.keys.removeAll { it > a.indent }
            val n = if (a.start > 0) a.start else (last[a.indent] ?: 0) + 1
            last[a.indent] = n
            out[i] = n
        }
        out
    }

    /** Gabungkan isi lain di posisi [start] mengganti [count] huruf (tempel teks berformat). */
    fun insert(start: Int, count: Int, other: RichText): Edit {
        val edit = replace(start, count, "\u0000".repeat(other.text.length.coerceAtMost(1)), 0)
        if (other.text.isEmpty()) return edit
        val base = edit.text
        val s = IntArray(base.text.length - 1 + other.text.length)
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
        var fenced = false
        for (i in lines.indices) {
            val s = starts[i]
            val e = if (i + 1 < starts.size) starts[i + 1] - 1 else text.length
            val code = lines[i].kind == LineKind.CODE
            if (fenced && (!code || lines[i].tag.isNotEmpty())) { out.append("\n").append(FENCE); fenced = false }
            if (i > 0) out.append('\n')
            if (code) {
                if (!fenced) { out.append(FENCE).append(lines[i].tag).append('\n'); fenced = true }
                val row = text.substring(s, e)
                if (row.trimStart(GUARD).trimStart().startsWith(FENCE)) out.append(GUARD)
                out.append(row)
            } else out.append(lineMarkdown(lines[i], numbers[i], text.substring(s, e), styles.copyOfRange(s, e)))
        }
        if (fenced) out.append("\n").append(FENCE)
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
                LineKind.NUMBER -> "$pad${numbers[i]}. $row"
                LineKind.DIVIDER -> "———"
                else -> row
            }
        }.joinToString("\n")
    }

    companion object {
        /** Huruf tak terlihat (word joiner) di depan simbol yang harus dibaca sebagai huruf biasa. */
        const val GUARD = '\u2060'
        val EMPTY = RichText("", IntArray(0), listOf(LineAttr()))
        const val FENCE = "```"
        private val number = Regex("^(\\d{1,3})[.)] ")
        private val divider = Regex("^(-{3,}|_{3,}|\\*{3,})\\s*$")
        /** [teks](alamat); hanya alamat yang dikenal supaya kurung biasa di catatan lama tetap kurung. */
        private val link = Regex("\\[([^\\[\\]\n]+)]\\(((?:https?://|mailto:|tel:|notara:)[^\\s()]+)\\)")

        fun parse(markdown: String): RichText {
            val text = StringBuilder(markdown.length)
            val styles = Ints(markdown.length)
            val attrs = ArrayList<LineAttr>()
            val raw = markdown.lines()
            fun line(attr: LineAttr, t: String, s: IntArray) {
                if (attrs.isNotEmpty()) { text.append('\n'); styles.add(0) }
                attrs += attr
                text.append(t)
                styles.add(s)
            }
            // Nomor yang diharapkan berikutnya, per tingkat menjorok.
            val last = HashMap<Int, Int>()
            var i = 0
            while (i < raw.size) {
                val row = raw[i]
                val head = row.trimEnd()
                if (head.startsWith(FENCE) && head.indexOf('`', FENCE.length) < 0) {
                    val end = (i + 1 until raw.size).firstOrNull { raw[it].trimEnd() == FENCE }
                    if (end != null) {
                        last.clear()
                        val tag = head.substring(FENCE.length).trim()
                        if (end == i + 1) line(LineAttr(LineKind.CODE, tag = tag), "", IntArray(0))
                        else for (k in i + 1 until end) {
                            val body = raw[k].removePrefix(GUARD.toString())
                            line(LineAttr(LineKind.CODE, tag = if (k == i + 1) tag else ""), body, IntArray(body.length))
                        }
                        i = end + 1
                        continue
                    }
                }
                var (attr, body) = parseLine(row)
                if (attr.kind == LineKind.NUMBER) {
                    last.keys.removeAll { it > attr.indent }
                    val expected = (last[attr.indent] ?: 0) + 1
                    last[attr.indent] = attr.start
                    if (attr.start == expected) attr = attr.copy(start = 0)
                } else if (attr.kind.isList) last.keys.removeAll { it >= attr.indent } else last.clear()
                val (t, s) = parseInline(body)
                line(attr, t, s)
                i++
            }
            return RichText(text.toString(), styles.toArray(), attrs)
        }

        /**
         * Baris isi seperti yang dihitung [lines]: pagar blok kode tidak dihitung. Dipakai mencocokkan
         * tambatan coretan saat isinya diganti dari luar editor.
         */
        fun rows(markdown: String): List<String> {
            val raw = markdown.lines()
            val out = ArrayList<String>(raw.size)
            var i = 0
            while (i < raw.size) {
                val head = raw[i].trimEnd()
                if (head.startsWith(FENCE) && head.indexOf('`', FENCE.length) < 0) {
                    val end = (i + 1 until raw.size).firstOrNull { raw[it].trimEnd() == FENCE }
                    if (end != null) {
                        if (end == i + 1) out += "" else for (k in i + 1 until end) out += raw[k]
                        i = end + 1
                        continue
                    }
                }
                out += raw[i++]
            }
            return out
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
            if (indent == 0 && divider.matches(raw)) return LineAttr(LineKind.DIVIDER) to ""
            number.find(t)?.let { m ->
                val n = m.groupValues[1].toInt()
                if (n > 0) return LineAttr(LineKind.NUMBER, indent, start = n) to t.substring(m.value.length)
            }
            fun rest(n: Int) = t.substring(n).let { if (it.startsWith(" ")) it.substring(1) else it }
            return when {
                t.startsWith("- [ ]") -> LineAttr(LineKind.CHECK, indent) to rest(5)
                t.startsWith("- [x]", ignoreCase = true) -> LineAttr(LineKind.DONE, indent) to rest(5)
                t.startsWith("- ") || t.startsWith("* ") -> LineAttr(LineKind.BULLET, indent) to t.substring(2)
                t.startsWith("> ") -> LineAttr(LineKind.QUOTE, indent) to t.substring(2)
                else -> LineAttr() to raw
            }
        }

        private fun prefix(a: LineAttr, n: Int): String = when (a.kind) {
            LineKind.TEXT, LineKind.CODE -> ""
            LineKind.DIVIDER -> "---"
            LineKind.NUMBER -> " ".repeat(a.indent) + "$n. "
            LineKind.H1 -> "# "
            LineKind.H2 -> "## "
            LineKind.H3 -> "### "
            LineKind.BULLET -> " ".repeat(a.indent) + "- "
            LineKind.CHECK -> " ".repeat(a.indent) + "- [ ] "
            LineKind.DONE -> " ".repeat(a.indent) + "- [x] "
            LineKind.QUOTE -> " ".repeat(a.indent) + "> "
        }

        /** Bagian gaya yang tertulis di markdown: tebal, miring, coret, kode, dan tautan. */
        private fun core(styles: IntArray): IntArray = IntArray(styles.size) { i ->
            val look = RichStyle.look(styles[i])
            val bits = styles[i] and RichStyle.MARKDOWN
            if (look.link.isEmpty()) bits else RichStyle.withLook(bits, CharLook(link = look.link))
        }

        private fun lineMarkdown(attr: LineAttr, number: Int, text: String, all: IntArray): String {
            if (attr.kind == LineKind.DIVIDER && text.isEmpty()) return "---"
            val styles = core(all)
            // Tanda kode tidak bisa berada di dalam kode, jadi gayanya memang hilang di huruf itu.
            for (i in styles.indices) if (text[i] == '`') styles[i] = styles[i] and RichStyle.CODE.inv()
            fun fits(candidate: String): Boolean {
                val (a, body) = parseLine(candidate)
                if (a.kind != attr.kind || (a.kind != LineKind.TEXT && !a.kind.isHeading && a.indent != attr.indent)) return false
                val (t, s) = parseInline(body)
                return t == text && s.contentEquals(styles)
            }
            val p = prefix(attr, number)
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

        private fun inlineMarkdown(text: String, styles: IntArray, guard: Boolean): String {
            val out = StringBuilder(text.length + 8)
            var current = 0
            var url = ""
            for (i in 0..text.length) {
                val style = if (i < text.length) styles[i] else 0
                val next = RichStyle.bits(style)
                val nextUrl = RichStyle.look(style).link
                val ch = if (i < text.length) text[i] else ' '
                if (next != current || nextUrl != url) {
                    // Saat tautan berganti, semua tanda ditutup dulu lalu dibuka lagi supaya tidak bersilangan.
                    val turn = nextUrl != url
                    if (current and RichStyle.CODE != 0) out.append('`')
                    val shut = if (turn) 0 else next
                    out.append(marks((shut xor current) and RichStyle.CODE.inv()))
                    if (turn) {
                        if (url.isNotEmpty()) out.append("](").append(url).append(')')
                        if (nextUrl.isNotEmpty()) out.append('[')
                        out.append(marks(next and RichStyle.CODE.inv()))
                        url = nextUrl
                    }
                    if (next and RichStyle.CODE != 0) out.append('`')
                    current = next
                }
                if (i == text.length) break
                if (guard && current and RichStyle.CODE == 0 && (ch == '*' || ch == '`' || ch == '~' || ch == '[')) out.append(GUARD)
                out.append(ch)
            }
            return out.toString()
        }

        /**
         * Baca gaya dalam satu baris. Tanda dibaca sebagai saklar (nyala/mati) yang hanya
         * berlaku bila ada pasangannya; tanda tanpa pasangan tetap huruf biasa.
         */
        fun parseInline(line: String): Pair<String, IntArray> {
            // 1. Pecah jadi potongan: huruf biasa, kode, atau tanda.
            class Token(val text: String, val code: Boolean, val bold: Boolean, val italic: Boolean, val strike: Boolean, val url: String? = null) {
                val mark get() = bold || italic || strike
            }
            if (line.none { it == '*' || it == '`' || it == '~' || it == '[' || it == GUARD }) return line to IntArray(line.length)
            var linkEnd = -1
            var linkSkip = 0
            val tokens = ArrayList<Token>()
            val plain = StringBuilder()
            fun flush() { if (plain.isNotEmpty()) { tokens += Token(plain.toString(), false, false, false, false); plain.clear() } }
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                if (i == linkEnd) {
                    flush(); tokens += Token("", false, false, false, false, ""); i += linkSkip; linkEnd = -1
                    continue
                }
                when {
                    ch == '[' -> {
                        val m = link.find(line, i)?.takeIf { it.range.first == i }
                        if (m == null) { plain.append(ch); i++ } else {
                            flush(); tokens += Token("", false, false, false, false, m.groupValues[2])
                            linkEnd = i + 1 + m.groupValues[1].length
                            linkSkip = m.groupValues[2].length + 3
                            i++
                        }
                    }
                    ch == GUARD -> {
                        // Dua pelindung berurutan = hanya pemisah di awal baris, tanpa huruf.
                        if (i + 1 < line.length && line[i + 1] != GUARD) plain.append(line[i + 1])
                        i += 2
                    }
                    ch == '`' -> {
                        val end = line.indexOf('`', i + 1)
                        if (end > i + 1 && (linkEnd < 0 || end < linkEnd)) {
                            flush(); tokens += Token(line.substring(i + 1, end), true, false, false, false); i = end + 1
                        } else { plain.append(ch); i++ }
                    }
                    ch == '*' || ch == '~' -> {
                        var n = 1
                        while (i + n < line.length && line[i + n] == ch && i + n != linkEnd) n++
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
            val styles = Ints(line.length)
            var on = 0
            var look = 0
            fun put(s: String, style: Int) { text.append(s); repeat(s.length) { styles.add(style or look) } }
            tokens.forEach { t ->
                if (t.url != null) { look = if (t.url.isEmpty()) 0 else RichStyle.withLook(0, CharLook(link = t.url)); return@forEach }
                if (!t.mark) { put(t.text, if (t.code) on or RichStyle.CODE else on); return@forEach }
                if (t === loneStrike) put("~~", on) else if (t.strike) on = on xor RichStyle.STRIKE
                if (t === loneBold) put("**", on) else if (t.bold) on = on xor RichStyle.BOLD
                if (t === loneItalic) put("*", on) else if (t.italic) on = on xor RichStyle.ITALIC
            }
            return text.toString() to styles.toArray()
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
                "1. ", "1) " -> LineKind.NUMBER
                else -> null
            }
            kind == LineKind.BULLET && (before == "[] " || before == "[ ] ") -> LineKind.CHECK
            else -> null
        }
    }
}

/** Daftar angka yang bisa bertambah, tanpa membungkus tiap angka jadi objek. */
internal class Ints(capacity: Int = 16) {
    private var data = IntArray(capacity.coerceAtLeast(16))
    var size = 0
        private set

    private fun room(n: Int) { if (size + n > data.size) data = data.copyOf(maxOf(size + n, data.size * 2)) }
    fun add(v: Int) { room(1); data[size++] = v }
    fun add(v: IntArray, from: Int = 0, count: Int = v.size) { room(count); System.arraycopy(v, from, data, size, count); size += count }
    fun toArray(): IntArray = data.copyOf(size)
}
