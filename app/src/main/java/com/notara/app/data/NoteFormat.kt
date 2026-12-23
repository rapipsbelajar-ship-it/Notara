package com.notara.app.data

/** Huruf dasar satu catatan. 0/kosong = bawaan Notara. */
data class TextBase(
    val font: String = "",
    val size: Int = 0,
    val weight: Int = 0,
    /** Seperseratus em. */
    val spacing: Int = 0,
    /** Persen, 100 = rapat bawaan. */
    val lineGap: Int = 0,
    /** Ruang di bawah paragraf, dp. */
    val space: Int = 0,
    val color: Int = 0,
    val justify: Boolean = false
) {
    companion object { val NONE = TextBase() }
}

enum class PaperKind(val code: String, val label: String) {
    PLAIN("p", "Polos"), LINED("l", "Bergaris"), GRID("g", "Kotak"), DOTS("d", "Titik"), CORNELL("c", "Cornell")
}

/** Warna kertas. DEFAULT ikut tema aplikasi; yang lain tetap sama di tema terang dan gelap. */
enum class PaperTone(val code: String, val label: String) {
    DEFAULT("n", "Ikut tema"), WHITE("w", "Putih"), CREAM("k", "Krem"), SAGE("s", "Hijau muda"), DARK("d", "Gelap")
}

data class Paper(
    val kind: PaperKind = PaperKind.PLAIN,
    val tone: PaperTone = PaperTone.DEFAULT,
    /** Jarak garis, dp. */
    val gap: Int = 28,
    /** Tulisan duduk tepat di atas garis. */
    val snap: Boolean = true
) {
    val ruled: Boolean get() = kind != PaperKind.PLAIN
    /** Baris tulisan mengikuti jarak garis. */
    val sits: Boolean get() = snap && (kind == PaperKind.LINED || kind == PaperKind.CORNELL)

    companion object {
        val NONE = Paper()
        const val MIN_GAP = 20
        const val MAX_GAP = 48
    }
}

/** Yang berlaku untuk seluruh halaman catatan. */
data class NoteSheet(val base: TextBase = TextBase.NONE, val paper: Paper = Paper.NONE) {
    companion object { val NONE = NoteSheet() }
}

/**
 * v3.0: bagian tampilan yang tidak bisa ditulis sebagai markdown (jenis huruf, ukuran, warna, garis bawah,
 * rata paragraf, kertas). Isi catatan tetap markdown di kolom lamanya, jadi catatan selalu bisa dibaca
 * tanpa bagian ini; versi lama Notara dan laptop cukup mengabaikannya.
 *
 * Bentuknya teks per baris, dengan nomor versi di baris pertama. Tiap baris catatan yang berformat dikenali
 * dari sidik isinya, jadi formatnya tetap menempel walau catatan disunting dari laptop.
 */
object NoteFormat {
    private const val HEAD = "fmt1"

    fun encode(rich: RichText, sheet: NoteSheet): String {
        val looks = LinkedHashMap<CharLook, Int>()
        val rows = StringBuilder()
        val starts = rich.starts()
        rich.lines.forEachIndexed { i, line ->
            val a = starts[i]
            val b = if (i + 1 < starts.size) starts[i + 1] - 1 else rich.text.length
            val runs = StringBuilder()
            var k = a
            while (k < b) {
                val s = rich.styles[k]
                var e = k + 1
                while (e < b && extra(rich.styles[e]) == extra(s)) e++
                if (extra(s) != 0) {
                    val look = RichStyle.look(s).unlinked()
                    val n = if (look.isPlain) 0 else looks.getOrPut(look) { looks.size + 1 }
                    runs.append(' ').append(k - a).append(' ').append(e - k).append(' ').append(n).append(' ')
                        .append(if (s and RichStyle.UNDERLINE != 0) 1 else 0)
                }
                k = e
            }
            if (runs.isEmpty() && line.para == ParaLook.NONE) return@forEachIndexed
            rows.append("\nr ").append(i).append(' ').append(hash(rich.text, a, b)).append(' ').append(line.para.align.ordinal).append(' ')
                .append(line.para.lineGap).append(' ').append(line.para.space).append(runs)
        }
        if (rows.isEmpty() && sheet == NoteSheet.NONE) return ""
        val out = StringBuilder(HEAD)
        if (sheet.base != TextBase.NONE) with(sheet.base) {
            out.append("\nb ").append(key(font)).append(" $size $weight $spacing $lineGap $space $color ${if (justify) 1 else 0}")
        }
        if (sheet.paper != Paper.NONE) with(sheet.paper) { out.append("\np ${kind.code} ${tone.code} $gap ${if (snap) 1 else 0}") }
        looks.keys.forEach { l -> out.append("\nl ").append(key(l.font)).append(" ${l.size} ${l.weight} ${l.spacing} ${l.color} ${l.mark}") }
        return out.append(rows).toString()
    }

    /** Pasang lagi format ke isi [rich]. Yang tidak dikenali atau barisnya sudah berubah dilewati. */
    fun decode(text: String, rich: RichText): Pair<RichText, NoteSheet> {
        if (!text.startsWith(HEAD)) return rich to NoteSheet.NONE
        var sheet = NoteSheet.NONE
        val looks = ArrayList<CharLook>().apply { add(CharLook.NONE) }
        class Row(val line: Int, val hash: Int, val para: ParaLook, val runs: List<Int>)
        val rows = ArrayList<Row>()
        text.lineSequence().drop(1).forEach { raw ->
            runCatching {
                val f = raw.split(' ')
                when (f[0]) {
                    "b" -> sheet = sheet.copy(
                        base = TextBase(
                            name(f[1]), size(f[2].toInt()), f[3].toInt().coerceIn(0, 900), f[4].toInt().coerceIn(-10, 50), f[5].toInt().coerceIn(0, 300),
                            f[6].toInt().coerceIn(0, 60), f[7].toInt(), f[8] == "1"
                        )
                    )
                    "p" -> sheet = sheet.copy(
                        paper = Paper(
                            PaperKind.entries.first { it.code == f[1] }, PaperTone.entries.firstOrNull { it.code == f[2] } ?: PaperTone.DEFAULT,
                            f[3].toInt().coerceIn(Paper.MIN_GAP, Paper.MAX_GAP), f[4] == "1"
                        )
                    )
                    "l" -> looks += CharLook(name(f[1]), size(f[2].toInt()), f[3].toInt().coerceIn(0, 900), f[4].toInt().coerceIn(-10, 50), f[5].toInt(), f[6].toInt())
                    "r" -> rows += Row(
                        f[1].toInt(), f[2].toInt(), ParaLook(TextAlign.entries[f[3].toInt()], f[4].toInt().coerceIn(0, 300), f[5].toInt().coerceIn(0, 60)),
                        f.drop(6).map { it.toInt() }
                    )
                }
            }
        }
        if (rows.isEmpty()) return rich to sheet
        val starts = rich.starts()
        fun end(i: Int) = if (i + 1 < starts.size) starts[i + 1] - 1 else rich.text.length
        val hashes = IntArray(starts.size) { hash(rich.text, starts[it], end(it)) }
        val used = HashSet<Int>()
        // Baris yang tidak bergeser dulu, sisanya dicari di sekitar pergeseran baris sebelumnya.
        val placed = HashMap<Row, Int>()
        rows.forEach { r -> if (r.line < hashes.size && hashes[r.line] == r.hash && used.add(r.line)) placed[r] = r.line }
        if (placed.size < rows.size) {
            val where = HashMap<Int, ArrayList<Int>>()
            hashes.forEachIndexed { i, h -> where.getOrPut(h) { ArrayList() } += i }
            var shift = 0
            rows.forEach { r ->
                placed[r]?.let { shift = it - r.line; return@forEach }
                val at = where[r.hash]?.filter { it !in used }?.minByOrNull { kotlin.math.abs(it - r.line - shift) } ?: return@forEach
                used += at
                placed[r] = at
                shift = at - r.line
            }
        }
        val styles = rich.styles.copyOf()
        val lines = rich.lines.toMutableList()
        placed.forEach { (r, l) ->
            if (r.para != ParaLook.NONE) lines[l] = lines[l].copy(para = r.para)
            for (k in 0..r.runs.size - 4 step 4) {
                val from = (starts[l] + r.runs[k]).coerceIn(starts[l], end(l))
                val to = (from + r.runs[k + 1]).coerceIn(from, end(l))
                val look = looks.getOrNull(r.runs[k + 2]) ?: CharLook.NONE
                for (i in from until to) {
                    val s = styles[i] or if (r.runs[k + 3] == 1) RichStyle.UNDERLINE else 0
                    styles[i] = RichStyle.withLook(s, look.copy(link = RichStyle.look(s).link))
                }
            }
        }
        return RichText(rich.text, styles, lines) to sheet
    }

    /** Gaya yang tidak tertulis di markdown, sebagai angka pembanding. */
    private fun extra(style: Int): Int = RichStyle.withLook(style and RichStyle.UNDERLINE, RichStyle.look(style).unlinked())

    private fun size(v: Int) = if (v == 0) 0 else v.coerceIn(CharLook.MIN_SIZE, CharLook.MAX_SIZE)
    private fun key(k: String) = k.ifEmpty { "-" }
    private fun name(k: String) = if (k == "-") "" else k

    private fun hash(text: String, from: Int, to: Int): Int {
        var h = 17
        for (i in from until to) h = h * 31 + text[i].code
        return h
    }
}
