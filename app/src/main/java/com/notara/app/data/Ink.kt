package com.notara.app.data

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Alat coret di halaman catatan. */
enum class InkTool(val code: String, val label: String) {
    PEN("p", "Pulpen"), FOUNTAIN("f", "Pena tinta"), PENCIL("c", "Pensil"), MARKER("m", "Spidol"), HIGHLIGHT("h", "Stabilo");

    /** Tebalnya berubah mengikuti tekanan atau kecepatan. */
    val varies: Boolean get() = this == FOUNTAIN || this == PENCIL

    companion object {
        fun of(code: String): InkTool = entries.firstOrNull { it.code == code } ?: PEN
    }
}

/**
 * v2.8: satu benda di atas halaman catatan (goresan, stiker, atau [InkObject]).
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
    /** 0..7 = nomor warna di palet (0 = warna tulisan, ikut tema), selain itu warna ARGB. */
    val color: Int,
    /** Tebal (dp). */
    val width: Float,
    override val para: Int,
    override val page: Int,
    val xs: IntArray,
    val ys: IntArray,
    /** v3.0: persen, 100 = pekat. */
    val opacity: Int = 100,
    /** v3.0: id [InkObject] gambar yang ditumpangi; titiknya dalam satuan gambar itu. 0 = di halaman. */
    val host: Int = 0,
    /** v3.0: tebal tiap titik dalam persen dari [width], untuk pena tinta dan pensil. */
    val ws: IntArray? = null
) : InkItem() {
    init { require(xs.size == ys.size && xs.isNotEmpty() && (ws == null || ws.size == xs.size)) }

    val left = xs.min() / 10f
    val right = xs.max() / 10f
    val top = ys.min() / 10f
    val bottom = ys.max() / 10f

    override fun moved(para: Int, dy: Float): InkStroke {
        val d = (dy * 10).roundToInt()
        if (host != 0) return with(para = para)
        return with(para = para, ys = if (d == 0) ys else IntArray(ys.size) { ys[it] + d })
    }

    fun with(
        para: Int = this.para, page: Int = this.page, xs: IntArray = this.xs, ys: IntArray = this.ys, width: Float = this.width,
        color: Int = this.color, opacity: Int = this.opacity, host: Int = this.host, ws: IntArray? = this.ws
    ) = InkStroke(tool, color, width, para, page, xs, ys, opacity, host, ws)

    override fun equals(other: Any?) = other is InkStroke && tool == other.tool && color == other.color && width == other.width &&
        para == other.para && page == other.page && opacity == other.opacity && host == other.host &&
        xs.contentEquals(other.xs) && ys.contentEquals(other.ys) && ws.contentEquals(other.ws)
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

/** Ukuran halaman saat ini: lebar (dp), letak gambar, dan atas tiap baris (dp dari atas halaman). */
class InkFrame(val width: Int, val boxOf: (Int) -> ObjectBox? = { null }, val topOf: (Int) -> Float) {
    fun scale(item: InkItem): Float = if (item.page in 1..Int.MAX_VALUE && width in 1 until item.page) width.toFloat() / item.page else 1f

    /** Titik-titik goresan di halaman (dp). Kosong bila gambarnya tidak ada. */
    fun points(s: InkStroke): List<Pair<Float, Float>> {
        if (s.host != 0) {
            val box = boxOf(s.host) ?: return emptyList()
            return s.xs.indices.map { box.toPage(s.xs[it] / 10f, s.ys[it] / 10f) }
        }
        val k = scale(s)
        val top = topOf(s.para)
        return s.xs.indices.map { s.xs[it] / 10f * k to top + s.ys[it] / 10f * k }
    }

    /** Berapa dp layar untuk satu satuan goresan itu. */
    fun unit(s: InkStroke): Float = if (s.host != 0) boxOf(s.host)?.let { 1 / it.perDp } ?: 0f else scale(s)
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

class InkDoc(
    val items: List<InkItem>, val look: InkLook = InkLook.NEW,
    /** v3.0: foto yang sengaja dikeluarkan dari halaman, supaya tidak muncul lagi sendiri. */
    val gone: Set<Long> = emptySet()
) {

    val isEmpty: Boolean get() = items.isEmpty() && gone.isEmpty()
    /** Lebar halaman (dp) tempat coretan dibuat; 0 = belum ada coretan. */
    val pageWidth: Int = items.maxOfOrNull { if (pins(it)) it.page else 0 } ?: 0
    val strokes: Int get() = items.count { it is InkStroke }
    val objects: List<InkObject> get() = items.filterIsInstance<InkObject>()
    /** Id foto yang tampil di halaman. */
    val photos: Set<Long> get() = items.mapNotNull { (it as? InkObject)?.takeIf { o -> o.kind == ObjectKind.IMAGE }?.ref }.toSet()
    fun obj(id: Int): InkObject? = items.firstOrNull { it is InkObject && it.id == id } as InkObject?
    val nextId: Int get() = (items.maxOfOrNull { (it as? InkObject)?.id ?: 0 } ?: 0) + 1
    val stickers: List<InkSticker> get() = items.filterIsInstance<InkSticker>()

    override fun equals(other: Any?) = other is InkDoc && look == other.look && gone == other.gone && items == other.items
    override fun hashCode() = items.hashCode()

    fun with(items: List<InkItem>) = InkDoc(items, look, gone)
    fun without(photos: Set<Long>) = InkDoc(items, look, gone + photos)

    operator fun plus(item: InkItem) = with(items + item)

    /** Tambah benda pertama atau berikutnya; ukuran huruf saat itu ikut dicatat sekali. */
    fun plus(item: InkItem, textScale: Int): InkDoc =
        InkDoc(items + item, if (look.scale == 0 && pins(item) && items.none(::pins)) look.copy(scale = textScale) else look, gone)

    fun replace(old: InkItem, new: InkItem?): InkDoc =
        with(items.mapNotNull { if (it === old) new else it })

    /** Ganti benda bernomor sama. */
    fun put(item: InkObject): InkDoc = with(items.map { if (it is InkObject && it.id == item.id) item else it })

    /** Keluarkan benda beserta coretan di atasnya. */
    fun remove(id: Int): InkDoc = with(items.filterNot { (it is InkObject && it.id == id) || (it is InkStroke && it.host == id) })

    /** Nomor foto berganti (pemulihan backup): gambar yang menunjuknya ikut. */
    fun rephotographed(ids: Map<Long, Long>): InkDoc =
        InkDoc(items.map { if (it is InkObject && it.ref in ids) it.copy(ref = ids.getValue(it.ref)) else it }, look, gone.map { ids[it] ?: it }.toSet())

    /** Tinggi yang disisihkan (dp) di bawah tiap baris untuk benda di antara paragraf. */
    fun reserves(column: Float, unit: Float): Map<Int, Float> {
        if (items.none { it is InkObject && it.inline }) return emptyMap()
        val out = HashMap<Int, Float>()
        items.forEach { if (it is InkObject && it.inline) out[it.para] = (out[it.para] ?: 0f) + it.measure(column, unit).reserve(unit) }
        return out
    }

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
                // Benda di antara paragraf selalu berada sesudah tulisan yang dibelah atau digabung.
                item is InkObject && item.inline -> item.moved(line + inserted, 0f)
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
        val a = RichText.rows(old)
        val b = RichText.rows(new)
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

    /**
     * Hapus bagian goresan dalam jarak [radius] dp dari titik ([x], [y]) halaman, atau seluruh goresannya
     * bila [whole]. Stiker dan gambar tidak ikut.
     */
    fun erased(x: Float, y: Float, radius: Float, frame: InkFrame, whole: Boolean = false): InkDoc {
        var changed = false
        val out = ArrayList<InkItem>(items.size)
        items.forEach { item ->
            if (item !is InkStroke) { out += item; return@forEach }
            val box = if (item.host == 0) null else frame.boxOf(item.host) ?: run { out += item; return@forEach }
            val k = if (box != null) 1 / box.perDp else frame.scale(item)
            val (px, py) = box?.toImage(x, y) ?: (x / k to (y - frame.topOf(item.para)) / k)
            val r = radius / k + item.width / 2
            if (px < item.left - r || px > item.right + r || py < item.top - r || py > item.bottom + r) { out += item; return@forEach }
            val pieces = cut(item, px * 10, py * 10, r * 10)
            if (pieces == null) out += item else { changed = true; if (!whole) out += pieces }
        }
        return if (changed) with(out) else this
    }

    private fun cut(s: InkStroke, px: Float, py: Float, r: Float): List<InkStroke>? {
        // Ruas panjang dirapatkan dulu supaya hanya bagian yang kena yang hilang.
        val xs = ArrayList<Int>(s.xs.size)
        val ys = ArrayList<Int>(s.xs.size)
        val ws = ArrayList<Int>()
        fun w(i: Int) = s.ws?.get(i) ?: 100
        xs += s.xs[0]; ys += s.ys[0]; ws += w(0)
        for (i in 1 until s.xs.size) {
            val dx = (s.xs[i] - s.xs[i - 1]).toFloat()
            val dy = (s.ys[i] - s.ys[i - 1]).toFloat()
            val steps = ceil(hypot(dx, dy) / (r / 2).coerceAtLeast(5f)).toInt().coerceAtLeast(1)
            for (k in 1..steps) { xs += (s.xs[i - 1] + dx * k / steps).roundToInt(); ys += (s.ys[i - 1] + dy * k / steps).roundToInt(); ws += w(i - 1) + (w(i) - w(i - 1)) * k / steps }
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
                if (i - from > 1) out += s.with(
                    xs = IntArray(i - from) { xs[from + it] }, ys = IntArray(i - from) { ys[from + it] },
                    ws = if (s.ws == null) null else IntArray(i - from) { ws[from + it] }
                )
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
        if (gone.isNotEmpty()) sb.append("\nx ").append(gone.sorted().joinToString(" "))
        items.forEach { item ->
            sb.append('\n')
            when (item) {
                is InkStroke -> if (item.opacity != 100 || item.host != 0 || item.ws != null || item.color !in 0..7 || item.tool.varies) {
                    // Baris "q" (v3.0): goresan dengan kepekatan, tebal per titik, atau yang menumpang di gambar.
                    sb.append("q ").append(item.tool.code).append(' ').append(item.color).append(' ')
                        .append((item.width * 10).roundToInt()).append(' ').append(item.para).append(' ').append(item.page).append(' ')
                        .append(item.opacity).append(' ').append(item.host).append(' ').append(if (item.ws == null) 0 else 1)
                    var px = 0
                    var py = 0
                    for (i in item.xs.indices) {
                        sb.append(' ').append(item.xs[i] - px).append(' ').append(item.ys[i] - py)
                        item.ws?.let { sb.append(' ').append(it[i]) }
                        px = item.xs[i]; py = item.ys[i]
                    }
                } else {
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
                is InkObject -> sb.append("o ").append(
                    listOf(
                        item.id, item.kind.code, item.place.code, item.align.ordinal, n(item.size), n(item.aspect), n(item.x), n(item.y), n(item.rotation),
                        item.ref, n(item.native), n(item.crop.left), n(item.crop.top), n(item.crop.right), n(item.crop.bottom), if (item.free) 1 else 0,
                        item.para, item.page, esc(item.caption), esc(item.text)
                    ).joinToString(" ")
                )
            }
        }
        return sb.toString()
    }

    companion object {
        val EMPTY = InkDoc(emptyList())

        /** Benda yang letaknya bergantung pada lebar dan huruf halaman, jadi halamannya harus ditata sama terus. */
        private fun pins(item: InkItem): Boolean = when (item) {
            is InkObject -> !item.inline
            is InkStroke -> item.host == 0
            is InkSticker -> true
        }

        private fun n(v: Float): String = (v * 1000).roundToInt().toString()
        private fun f(s: String): Float = s.toInt() / 1000f

        /** Teks bebas di satu kolom: spasi, ganti baris, dan % ditulis sebagai kode. */
        private fun esc(t: String): String = if (t.isEmpty()) "-" else buildString {
            append('=')
            t.forEach { c -> if (c == '%' || c <= ' ' || c.isWhitespace()) append('%').append("%04x".format(c.code)) else append(c) }
        }
        private fun unesc(t: String): String = if (!t.startsWith("=")) "" else buildString {
            var i = 1
            while (i < t.length) if (t[i] == '%') { append(t.substring(i + 1, i + 5).toInt(16).toChar()); i += 5 } else append(t[i++])
        }

        /** Baca [encode]. Baris yang rusak atau tidak dikenal dilewati, sisanya tetap terbaca. */
        fun decode(text: String?): InkDoc {
            if (text.isNullOrEmpty() || !text.startsWith("ink1")) return EMPTY
            var look = InkLook.V28
            var gone = emptySet<Long>()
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
                        "x" -> { gone = f.drop(1).map { it.toLong() }.toSet(); null }
                        "q" -> {
                            val step = if (f[8] == "1") 3 else 2
                            val n = (f.size - 9) / step
                            val xs = IntArray(n)
                            val ys = IntArray(n)
                            val ws = if (step == 3) IntArray(n) else null
                            var x = 0
                            var y = 0
                            for (i in 0 until n) {
                                val at = 9 + i * step
                                x += f[at].toInt(); y += f[at + 1].toInt()
                                xs[i] = x; ys[i] = y
                                if (ws != null) ws[i] = f[at + 2].toInt().coerceIn(1, 400)
                            }
                            InkStroke(InkTool.of(f[1]), f[2].toInt(), f[3].toInt() / 10f, f[4].toInt(), f[5].toInt(), xs, ys, f[6].toInt().coerceIn(5, 100), f[7].toInt(), ws)
                        }
                        "o" -> InkObject(
                            id = f[1].toInt(), kind = ObjectKind.entries.first { it.code == f[2] }, place = ObjectPlace.entries.first { it.code == f[3] },
                            align = TextAlign.entries[f[4].toInt()], size = f(f[5]), aspect = f(f[6]).coerceIn(0.05f, 20f), x = f(f[7]), y = f(f[8]), rotation = f(f[9]),
                            ref = f[10].toLong(), native = f(f[11]).coerceIn(0.05f, 20f), crop = Crop(f(f[12]), f(f[13]), f(f[14]), f(f[15])), free = f[16] == "1",
                            para = f[17].toInt(), page = f[18].toInt(), caption = unesc(f[19]), text = unesc(f[20])
                        )
                        else -> null
                    }
                }.getOrNull()
            }.toList()
            return if (items.isEmpty() && gone.isEmpty()) EMPTY else InkDoc(items, if (items.isEmpty()) InkLook.NEW else look, gone)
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
        fun stroke(
            tool: InkTool, color: Int, width: Float, page: Int, points: List<Pair<Float, Float>>, para: Int, paraTop: Float,
            opacity: Int = 100, widths: List<Int>? = null,
            /** Titiknya sudah dipilih dengan sengaja (bentuk rapi), jadi tidak dijarangkan. */
            exact: Boolean = false
        ): InkStroke {
            val kept = ArrayList<Int>(points.size)
            points.forEachIndexed { i, p ->
                val last = kept.lastOrNull()?.let { points[it] }
                if (exact || last == null || i == points.lastIndex || abs(p.first - last.first) + abs(p.second - last.second) >= 1.2f) kept += i
            }
            return InkStroke(
                tool, color, width, para, page,
                IntArray(kept.size) { (points[kept[it]].first * 10).roundToInt() },
                IntArray(kept.size) { ((points[kept[it]].second - paraTop) * 10).roundToInt() },
                opacity, 0, widths?.let { w -> IntArray(kept.size) { w[kept[it]] } }
            )
        }

        /** Tempelkan goresan ke gambar [box]: titik dan tebalnya disimpan dalam satuan gambar itu. */
        fun hosted(s: InkStroke, box: ObjectBox, points: List<Pair<Float, Float>>, widthDp: Float): InkStroke {
            val p = points.map { box.toImage(it.first, it.second) }
            return s.with(
                para = box.item.para, page = 0, host = box.item.id, width = widthDp * box.perDp,
                xs = IntArray(p.size) { (p[it].first * 10).roundToInt() }, ys = IntArray(p.size) { (p[it].second * 10).roundToInt() }
            )
        }
    }
}
