package com.notara.app.data

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Alat coret di halaman catatan. */
enum class InkTool(val code: String) {
    PEN("p"), MARKER("m"), HIGHLIGHT("h");

    companion object {
        fun of(code: String): InkTool = entries.firstOrNull { it.code == code } ?: PEN
    }
}

/**
 * v2.8: satu benda di atas halaman catatan (goresan atau stiker).
 * [para] = baris catatan tempat ia ditambatkan ([HEADER] = bagian judul di atas isi), dan
 * posisi tegaknya dihitung dari atas baris itu, jadi ikut bergeser saat baris di atasnya
 * bertambah. Satuan posisi 0,1 dp. [page] = lebar halaman (dp) saat dibuat, dipakai
 * mengecilkan bila dibuka di layar yang lebih sempit.
 */
sealed class InkItem {
    abstract val para: Int
    abstract val page: Int
    abstract fun moved(para: Int, dy: Float): InkItem

    companion object {
        const val HEADER = -1
    }
}

class InkStroke(
    val tool: InkTool,
    /** Nomor warna di palet (0 = warna tulisan, ikut tema). */
    val color: Int,
    /** Tebal (dp). */
    val width: Float,
    override val para: Int,
    override val page: Int,
    val xs: IntArray,
    val ys: IntArray
) : InkItem() {
    init { require(xs.size == ys.size && xs.isNotEmpty()) }

    val left = xs.min() / 10f
    val right = xs.max() / 10f
    val top = ys.min() / 10f
    val bottom = ys.max() / 10f

    override fun moved(para: Int, dy: Float): InkStroke {
        val d = (dy * 10).roundToInt()
        return InkStroke(tool, color, width, para, page, xs, if (d == 0) ys else IntArray(ys.size) { ys[it] + d })
    }

    override fun equals(other: Any?) = other is InkStroke && tool == other.tool && color == other.color && width == other.width &&
        para == other.para && page == other.page && xs.contentEquals(other.xs) && ys.contentEquals(other.ys)
    override fun hashCode() = xs.contentHashCode() * 31 + ys.contentHashCode()
}

data class InkSticker(
    /** Kunci stiker di [Sticker.key]. */
    val key: String,
    /** Titik tengah (dp). */
    val x: Float,
    val y: Float,
    /** Sisi terpanjang (dp). */
    val size: Float,
    val rotation: Float,
    override val para: Int,
    override val page: Int
) : InkItem() {
    override fun moved(para: Int, dy: Float) = copy(para = para, y = y + dy)
}

/** Ukuran halaman saat ini: lebar (dp) dan atas tiap baris (dp dari atas halaman). */
class InkFrame(val width: Int, val topOf: (Int) -> Float) {
    fun scale(item: InkItem): Float = if (item.page in 1..Int.MAX_VALUE && width in 1 until item.page) width.toFloat() / item.page else 1f
}

/**
 * v2.9: huruf yang dipakai halaman saat dicoret. Coretan menempel pada kata tertentu, jadi catatan
 * yang sudah dicoret harus terus ditata dengan huruf dan ukuran yang sama walau pengaturan HP berubah.
 * [scale] = ukuran huruf dalam persen (0 = belum tercatat, ikut HP).
 */
data class InkLook(val inter: Boolean, val scale: Int = 0) {
    companion object {
        val NEW = InkLook(inter = true)
        /** Catatan bercoret dari Notara 2.8: huruf bawaan HP. */
        val V28 = InkLook(inter = false)
    }
}

class InkDoc(val items: List<InkItem>, val look: InkLook = InkLook.NEW) {

    val isEmpty: Boolean get() = items.isEmpty()
    /** Lebar halaman (dp) tempat coretan dibuat; 0 = belum ada coretan. */
    val pageWidth: Int = items.maxOfOrNull { it.page } ?: 0
    val strokes: Int get() = items.count { it is InkStroke }
    val stickers: List<InkSticker> get() = items.filterIsInstance<InkSticker>()

    override fun equals(other: Any?) = other is InkDoc && look == other.look && items == other.items
    override fun hashCode() = items.hashCode()

    private fun with(items: List<InkItem>) = InkDoc(items, look)

    operator fun plus(item: InkItem) = with(items + item)

    /** Tambah benda pertama atau berikutnya; ukuran huruf saat itu ikut dicatat sekali. */
    fun plus(item: InkItem, textScale: Int): InkDoc =
        InkDoc(items + item, if (look.scale == 0 && items.isEmpty()) look.copy(scale = textScale) else look)

    fun replace(old: InkItem, new: InkItem?): InkDoc =
        with(items.mapNotNull { if (it === old) new else it })

    /** Pindahkan ke lapisan paling depan atau paling belakang. */
    fun restack(item: InkItem, front: Boolean): InkDoc {
        val rest = items.filter { it !== item }
        if (rest.size == items.size) return this
        return with(if (front) rest + item else listOf(item) + rest)
    }

    /**
     * Teks disunting di baris [line]: [removed] ganti baris hilang, [inserted] ditambah.
     * [atLineStart] = ganti baris disisipkan tepat di awal baris, jadi baris itu yang turun.
     * [drop] = jarak (dp) baris ke-n lama dari baris [line], untuk coretan di baris yang digabung.
     */
    fun spliced(line: Int, removed: Int, inserted: Int, atLineStart: Boolean, drop: (Int) -> Float = { 0f }): InkDoc {
        if ((removed == 0 && inserted == 0) || items.isEmpty()) return this
        return with(items.map { item ->
            val p = item.para
            when {
                p < line -> item
                p > line + removed -> item.moved(p - removed + inserted, 0f)
                p > line -> if (inserted == 0) item.moved(line, drop(p)) else item.moved(min(p, line + inserted), 0f)
                atLineStart && inserted > 0 -> item.moved(p + inserted, 0f)
                else -> item
            }
        })
    }

    /** Baris ditata ulang: [order] berisi nomor baris lama untuk tiap baris baru. */
    fun reordered(order: List<Int>): InkDoc {
        val target = HashMap<Int, Int>()
        order.forEachIndexed { new, old -> target[old] = new }
        return with(items.map { it.moved(target[it.para] ?: it.para, 0f) })
    }

    /** Isi diganti dari luar editor (laptop, backup): cocokkan baris awal & akhir yang tetap sama. */
    fun remapped(old: String, new: String): InkDoc {
        if (old == new || items.isEmpty()) return this
        val a = old.lines()
        val b = new.lines()
        var pre = 0
        while (pre < a.size && pre < b.size && a[pre] == b[pre]) pre++
        var suf = 0
        while (suf < a.size - pre && suf < b.size - pre && a[a.size - 1 - suf] == b[b.size - 1 - suf]) suf++
        return with(items.map { item ->
            val p = item.para
            when {
                p < pre -> item
                p >= a.size - suf -> item.moved(p + b.size - a.size, 0f)
                else -> item.moved(p.coerceAtMost(max(0, b.size - suf - 1)), 0f)
            }
        })
    }

    /** Hapus bagian goresan dalam jarak [radius] dp dari titik ([x], [y]) halaman. Stiker tidak ikut. */
    fun erased(x: Float, y: Float, radius: Float, frame: InkFrame): InkDoc {
        var changed = false
        val out = ArrayList<InkItem>(items.size)
        items.forEach { item ->
            if (item !is InkStroke) { out += item; return@forEach }
            val k = frame.scale(item)
            val px = x / k
            val py = (y - frame.topOf(item.para)) / k
            val r = radius / k + item.width / 2
            if (px < item.left - r || px > item.right + r || py < item.top - r || py > item.bottom + r) { out += item; return@forEach }
            val pieces = cut(item, px * 10, py * 10, r * 10)
            if (pieces == null) out += item else { changed = true; out += pieces }
        }
        return if (changed) with(out) else this
    }

    private fun cut(s: InkStroke, px: Float, py: Float, r: Float): List<InkStroke>? {
        // Ruas panjang dirapatkan dulu supaya hanya bagian yang kena yang hilang.
        val xs = ArrayList<Int>(s.xs.size)
        val ys = ArrayList<Int>(s.xs.size)
        xs += s.xs[0]; ys += s.ys[0]
        for (i in 1 until s.xs.size) {
            val dx = (s.xs[i] - s.xs[i - 1]).toFloat()
            val dy = (s.ys[i] - s.ys[i - 1]).toFloat()
            val steps = ceil(hypot(dx, dy) / (r / 2).coerceAtLeast(5f)).toInt().coerceAtLeast(1)
            for (k in 1..steps) { xs += (s.xs[i - 1] + dx * k / steps).roundToInt(); ys += (s.ys[i - 1] + dy * k / steps).roundToInt() }
        }
        var hit = false
        val out = ArrayList<InkStroke>()
        var from = -1
        for (i in 0..xs.size) {
            val keep = i < xs.size && hypot(xs[i] - px, ys[i] - py) > r
            if (i < xs.size && !keep) hit = true
            if (keep && from < 0) from = i
            if (!keep && from >= 0) {
                // Sisa satu titik dari goresan panjang dibuang (jadi noktah yang mengganggu).
                if (i - from > 1) out += InkStroke(s.tool, s.color, s.width, s.para, s.page, IntArray(i - from) { xs[from + it] }, IntArray(i - from) { ys[from + it] })
                from = -1
            }
        }
        return if (hit) out else null
    }

    /** Bentuk teks ringkas untuk disimpan (baris per benda, titik ditulis sebagai selisih). */
    fun encode(): String {
        val sb = StringBuilder("ink1")
        // Baris ini dilewati Notara 2.8, jadi formatnya tetap bisa dibaca versi lama.
        if (look != InkLook.V28) sb.append("\nv ").append(if (look.inter) 'i' else 's').append(' ').append(look.scale)
        items.forEach { item ->
            sb.append('\n')
            when (item) {
                is InkStroke -> {
                    sb.append("s ").append(item.tool.code).append(' ').append(item.color).append(' ')
                        .append((item.width * 10).roundToInt()).append(' ').append(item.para).append(' ').append(item.page)
                    var px = 0
                    var py = 0
                    for (i in item.xs.indices) {
                        sb.append(' ').append(item.xs[i] - px).append(' ').append(item.ys[i] - py)
                        px = item.xs[i]; py = item.ys[i]
                    }
                }
                is InkSticker -> sb.append("k ").append(item.key).append(' ').append((item.x * 10).roundToInt()).append(' ')
                    .append((item.y * 10).roundToInt()).append(' ').append((item.size * 10).roundToInt()).append(' ')
                    .append((item.rotation * 10).roundToInt()).append(' ').append(item.para).append(' ').append(item.page)
            }
        }
        return sb.toString()
    }

    companion object {
        val EMPTY = InkDoc(emptyList())

        /** Baca [encode]. Baris yang rusak atau tidak dikenal dilewati, sisanya tetap terbaca. */
        fun decode(text: String?): InkDoc {
            if (text.isNullOrEmpty() || !text.startsWith("ink1")) return EMPTY
            var look = InkLook.V28
            val items = text.lineSequence().drop(1).mapNotNull { line ->
                runCatching {
                    val f = line.split(' ')
                    when (f[0]) {
                        "s" -> {
                            val n = (f.size - 6) / 2
                            val xs = IntArray(n)
                            val ys = IntArray(n)
                            var x = 0
                            var y = 0
                            for (i in 0 until n) {
                                x += f[6 + i * 2].toInt(); y += f[7 + i * 2].toInt()
                                xs[i] = x; ys[i] = y
                            }
                            InkStroke(InkTool.of(f[1]), f[2].toInt(), f[3].toInt() / 10f, f[4].toInt(), f[5].toInt(), xs, ys)
                        }
                        "k" -> InkSticker(f[1], f[2].toInt() / 10f, f[3].toInt() / 10f, f[4].toInt() / 10f, f[5].toInt() / 10f, f[6].toInt(), f[7].toInt())
                        "v" -> { look = InkLook(f[1] == "i", f[2].toInt()); null }
                        else -> null
                    }
                }.getOrNull()
            }.toList()
            return if (items.isEmpty()) EMPTY else InkDoc(items, look)
        }

        /** Stabilo yang ditarik hampir mendatar dirapikan jadi lurus, seperti menandai dengan penggaris. */
        fun straightened(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
            if (points.size < 2) return points
            val x = points.map { it.first }
            val y = points.map { it.second }
            val w = x.max() - x.min()
            val h = y.max() - y.min()
            if (w < 36f || h > 16f || h > w * 0.22f) return points
            val mid = y.average().toFloat()
            return listOf(x.min() to mid, x.max() to mid)
        }

        /** Goresan selesai: titik yang terlalu rapat dibuang, lalu ditambatkan ke baris terdekat. */
        fun stroke(tool: InkTool, color: Int, width: Float, page: Int, points: List<Pair<Float, Float>>, para: Int, paraTop: Float): InkStroke {
            val kept = ArrayList<Pair<Float, Float>>(points.size)
            points.forEachIndexed { i, p ->
                val last = kept.lastOrNull()
                if (last == null || i == points.lastIndex || abs(p.first - last.first) + abs(p.second - last.second) >= 1.2f) kept += p
            }
            return InkStroke(
                tool, color, width, para, page,
                IntArray(kept.size) { (kept[it].first * 10).roundToInt() },
                IntArray(kept.size) { ((kept[it].second - paraTop) * 10).roundToInt() }
            )
        }
    }
}
