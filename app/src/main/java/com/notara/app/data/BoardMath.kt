package com.notara.app.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v3.2: foto papan tulis (hitungan murni, tanpa pustaka tambahan, diuji unit test).
 * [detect] mencari empat sudut papan, [aspect] menebak bentuk aslinya, dan [Cleaner] meratakan
 * cahaya supaya tulisannya jelas, baik di papan putih maupun papan hitam.
 */
object BoardMath {
    data class P(val x: Float, val y: Float)

    /** Sudut dalam bagian 0..1 dari lebar dan tinggi foto. */
    data class Quad(val tl: P, val tr: P, val br: P, val bl: P) {
        val points: List<P> get() = listOf(tl, tr, br, bl)
        fun with(i: Int, p: P): Quad = when (i) { 0 -> copy(tl = p); 1 -> copy(tr = p); 2 -> copy(br = p); else -> copy(bl = p) }

        companion object {
            fun inset(by: Float) = Quad(P(by, by), P(1 - by, by), P(1 - by, 1 - by), P(by, 1 - by))
            val FULL = inset(0f)
        }
    }

    /** Sisi terpanjang gambar kecil yang dipakai mencari tepi. */
    const val DETECT_SIDE = 320

    /** Cembung, tidak terlalu kecil, dan sudutnya tidak terbalik: bisa diluruskan. */
    fun usable(q: Quad): Boolean {
        val p = q.points
        for (i in 0..3) if (cross(p[i], p[(i + 1) % 4], p[(i + 2) % 4]) <= 0.002f) return false
        return area(q) >= 0.01f
    }

    private fun cross(a: P, b: P, c: P) = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
    fun area(q: Quad): Float { val p = q.points; var s = 0f; for (i in 0..3) { val a = p[i]; val b = p[(i + 1) % 4]; s += a.x * b.y - b.x * a.y }; return abs(s) / 2 }

    // ------------------------------------------------------------ mencari tepi

    /** Garis x cos + y sin = rho. */
    private class Line(val angle: Int, val rho: Float, val votes: Float, val border: Boolean = false) {
        val c = cos(angle * PI / 180).toFloat()
        val s = sin(angle * PI / 180).toFloat()
        /** Garis mendatar: tegak lurusnya menghadap atas-bawah. */
        val flat = angle in 45..135
        fun yAt(x: Float) = (rho - x * c) / s
        fun xAt(y: Float) = (rho - y * s) / c
    }

    /**
     * Empat sudut papan di gambar abu-abu [luma] (0..255), atau null bila tidak ada yang meyakinkan.
     * Tulisan di papan juga penuh garis lurus, jadi tulisannya dihapus dulu: spidol di papan putih ditutup
     * dengan yang terang, kapur di papan hitam dengan yang gelap. Gambar aslinya dicoba juga untuk bingkai yang tipis.
     */
    fun detect(luma: IntArray, w: Int, h: Int): Quad? {
        if (w < 40 || h < 40) return null
        val r = maxOf(2, maxOf(w, h) / 64)
        val noInk = spread(spread(luma, w, h, r, true), w, h, r, false)
        val noChalk = spread(spread(luma, w, h, r, false), w, h, r, true)
        return listOfNotNull(search(noInk, w, h, 0.04f), search(noChalk, w, h, 0.04f), search(luma, w, h, 0f)).maxByOrNull { it.second }?.first
    }

    /** Nilai paling terang ([up]) atau paling gelap di sekitar tiap piksel. */
    private fun spread(src: IntArray, w: Int, h: Int, r: Int, up: Boolean): IntArray {
        val mid = IntArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var v = src[y * w + x]
            for (k in maxOf(0, x - r)..minOf(w - 1, x + r)) { val o = src[y * w + k]; if (if (up) o > v else o < v) v = o }
            mid[y * w + x] = v
        }
        val out = IntArray(src.size)
        for (y in 0 until h) for (x in 0 until w) {
            var v = mid[y * w + x]
            for (k in maxOf(0, y - r)..minOf(h - 1, y + r)) { val o = mid[k * w + x]; if (if (up) o > v else o < v) v = o }
            out[y * w + x] = v
        }
        return out
    }

    private fun search(luma: IntArray, w: Int, h: Int, bonus: Float): Pair<Quad, Float>? {
        val g = blur(blur(luma, w, h), w, h)
        val mag = IntArray(w * h)
        val dir = IntArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = g[i - w + 1] + 2 * g[i + 1] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - 1] - g[i + w - 1]
            val gy = g[i + w - 1] + 2 * g[i + w] + g[i + w + 1] - g[i - w - 1] - 2 * g[i - w] - g[i - w + 1]
            mag[i] = abs(gx) + abs(gy)
            var a = (atan2(gy.toDouble(), gx.toDouble()) * 180 / PI).roundToInt()
            if (a < 0) a += 180
            dir[i] = a % 180
        }
        val sorted = mag.copyOf().apply { sort() }
        val cut = maxOf(36, sorted[(sorted.size * 0.9f).toInt()])
        val span = hypot(w.toFloat(), h.toFloat()).toInt() + 1
        val votes = FloatArray(180 * (2 * span + 1))
        val cosT = FloatArray(180) { cos(it * PI / 180).toFloat() }
        val sinT = FloatArray(180) { sin(it * PI / 180).toFloat() }
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (mag[i] < cut) continue
            // Sisi yang gelap kena bayangan lebih samar, tapi tetap dihitung.
            val weight = 0.45f + 0.55f * minOf(mag[i], 260) / 260f
            for (d in -5..5) {
                val t = (dir[i] + d + 180) % 180
                votes[t * (2 * span + 1) + (x * cosT[t] + y * sinT[t]).roundToInt() + span] += weight
            }
        }
        val lines = peaks(votes, span, minOf(w, h) * 0.07f)
        val edges = listOf(Line(90, 1f, 0f, true), Line(90, h - 2f, 0f, true), Line(0, 1f, 0f, true), Line(0, w - 2f, 0f, true))
        val flat = lines.filter { it.flat }.take(12) + edges.filter { it.flat }
        val tall = lines.filter { !it.flat }.take(12) + edges.filter { !it.flat }

        fun support(l: Line, a: P, b: P): Float {
            // Tepi foto bukan bukti ada papan, tapi boleh dipakai bila papannya terpotong di situ.
            if (l.border) return 0.38f
            val n = 60
            var hit = 0
            var seen = 0
            for (k in 0..n) {
                val x = a.x + (b.x - a.x) * k / n
                val y = a.y + (b.y - a.y) * k / n
                if (x < 2 || y < 2 || x > w - 3 || y > h - 3) continue
                seen++
                for (o in -2..2) {
                    val i = (y + o * l.s).roundToInt() * w + (x + o * l.c).roundToInt()
                    if (i !in mag.indices || mag[i] < cut * 0.6f) continue
                    val turn = abs(dir[i] - l.angle).let { minOf(it, 180 - it) }
                    if (turn <= 20) { hit++; break }
                }
            }
            return if (seen < n / 3) 0f else hit.toFloat() / seen
        }

        var best: Quad? = null
        var top = 0f
        for (i in flat.indices) for (j in flat.indices) {
            val t = flat[i]; val b = flat[j]
            if (b.yAt(w / 2f) - t.yAt(w / 2f) < h * 0.22f) continue
            for (m in tall.indices) for (n in tall.indices) {
                val l = tall[m]; val r = tall[n]
                if (r.xAt(h / 2f) - l.xAt(h / 2f) < w * 0.22f) continue
                if (listOf(t, b, l, r).count { it.border } > 2) continue
                val q = listOf(meet(t, l), meet(t, r), meet(b, r), meet(b, l)).map { it ?: return@map null }
                if (q.any { it == null || it.x < -0.04f * w || it.x > 1.04f * w || it.y < -0.04f * h || it.y > 1.04f * h }) continue
                val (tl, tr, br, bl) = q.map { it!! }
                if (!squarish(tl, tr, br, bl)) continue
                val quad = Quad(rel(tl, w, h), rel(tr, w, h), rel(br, w, h), rel(bl, w, h))
                val size = area(quad)
                if (size < 0.14f || !usable(quad)) continue
                val sides = listOf(support(t, tl, tr), support(b, bl, br), support(l, tl, bl), support(r, tr, br))
                val mean = sides.average().toFloat()
                if (sides.min() < 0.38f || mean < 0.6f) continue
                val score = mean + 0.22f * size
                if (score > top) { top = score; best = quad }
            }
        }
        return best?.let { it to top + bonus }
    }

    private fun rel(p: P, w: Int, h: Int) = P((p.x / w).coerceIn(0f, 1f), (p.y / h).coerceIn(0f, 1f))

    private fun meet(a: Line, b: Line): P? {
        val det = a.c * b.s - a.s * b.c
        if (abs(det) < 0.2f) return null
        return P((a.rho * b.s - b.rho * a.s) / det, (a.c * b.rho - b.c * a.rho) / det)
    }

    /** Sudut dalamnya antara 50 dan 130 derajat: papan yang difoto dari samping, bukan sembarang garis. */
    private fun squarish(vararg p: P): Boolean = p.indices.all { i ->
        val a = p[(i + 3) % 4]; val o = p[i]; val b = p[(i + 1) % 4]
        val ux = a.x - o.x; val uy = a.y - o.y; val vx = b.x - o.x; val vy = b.y - o.y
        val k = (ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy)).coerceAtLeast(1e-3f)
        abs(k) < 0.643f
    }

    private fun peaks(votes: FloatArray, span: Int, least: Float): List<Line> {
        val wide = 2 * span + 1
        val found = ArrayList<Line>()
        val order = votes.indices.filter { votes[it] >= least }.sortedByDescending { votes[it] }
        for (i in order) {
            val angle = i / wide
            val rho = (i % wide - span).toFloat()
            val near = found.any { l ->
                val turn = abs(l.angle - angle)
                if (turn <= 90) turn <= 7 && abs(l.rho - rho) <= 9 else 180 - turn <= 7 && abs(l.rho + rho) <= 9
            }
            if (!near) found += Line(angle, rho, votes[i])
            if (found.size >= 40) break
        }
        return found
    }

    private fun blur(src: IntArray, w: Int, h: Int): IntArray {
        val mid = IntArray(src.size)
        for (y in 0 until h) for (x in 0 until w) mid[y * w + x] = (src[y * w + maxOf(x - 1, 0)] + 2 * src[y * w + x] + src[y * w + minOf(x + 1, w - 1)]) / 4
        val out = IntArray(src.size)
        for (y in 0 until h) for (x in 0 until w) out[y * w + x] = (mid[maxOf(y - 1, 0) * w + x] + 2 * mid[y * w + x] + mid[minOf(y + 1, h - 1) * w + x]) / 4
        return out
    }

    // ------------------------------------------------------------ bentuk asli

    /**
     * Lebar dibagi tinggi papan yang sebenarnya. Dihitung dari perspektifnya (titik tengah foto dianggap
     * pusat lensa); bila perspektifnya terlalu lemah untuk dihitung, dari panjang rata-rata sisinya.
     */
    fun aspect(q: Quad, width: Int, height: Int): Float {
        fun px(p: P) = doubleArrayOf((p.x - 0.5) * width, (p.y - 0.5) * height, 1.0)
        val m1 = px(q.tl); val m2 = px(q.tr); val m3 = px(q.bl); val m4 = px(q.br)
        fun d(a: DoubleArray, b: DoubleArray) = hypot(a[0] - b[0], a[1] - b[1])
        val plain = (d(m1, m2) + d(m3, m4)) / (d(m1, m3) + d(m2, m4)).coerceAtLeast(1.0)
        fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        val k2 = dot(cross(m1, m4), m3) / dot(cross(m2, m4), m3)
        val k3 = dot(cross(m1, m4), m2) / dot(cross(m3, m4), m2)
        val n2 = DoubleArray(3) { k2 * m2[it] - m1[it] }
        val n3 = DoubleArray(3) { k3 * m3[it] - m1[it] }
        val side = maxOf(width, height).toDouble()
        var f2 = if (abs(n2[2] * n3[2]) < 1e-6) Double.NaN else -(n2[0] * n3[0] + n2[1] * n3[1]) / (n2[2] * n3[2])
        // Lensa HP: jarak fokusnya sekitar 0,6 sampai 2 kali sisi foto. Di luar itu hitungannya tidak bisa dipercaya.
        if (f2.isNaN() || f2 < 0.3 * side * side || f2 > 5 * side * side) f2 = 0.9 * side * side
        fun norm(n: DoubleArray) = sqrt((n[0] * n[0] + n[1] * n[1]) / f2 + n[2] * n[2])
        val real = norm(n2) / norm(n3)
        return (if (real.isFinite()) real.coerceIn(plain * 0.6, plain * 1.7) else plain).coerceIn(0.2, 5.0).toFloat()
    }

    /** Ukuran hasil (px): seterang fotonya, tidak pernah lebih besar dari [max]. */
    fun outputSize(q: Quad, width: Int, height: Int, max: Int): Pair<Int, Int> {
        val a = aspect(q, width, height)
        fun d(p: P, r: P) = hypot((p.x - r.x) * width, (p.y - r.y) * height)
        var w = maxOf(d(q.tl, q.tr), d(q.bl, q.br))
        var h = maxOf(d(q.tl, q.bl), d(q.tr, q.br))
        if (w / h > a) h = w / a else w = h * a
        val k = minOf(1f, max / maxOf(w, h))
        return (w * k).roundToInt().coerceAtLeast(32) to (h * k).roundToInt().coerceAtLeast(32)
    }

    // ------------------------------------------------------------ meratakan cahaya

    enum class Look(val label: String) { ORIGINAL("Asli"), CLEAR("Jelas"), MONO("Hitam putih") }

    fun luma(argb: Int): Int = ((argb shr 16 and 0xFF) * 77 + (argb shr 8 and 0xFF) * 150 + (argb and 0xFF) * 29) shr 8

    /**
     * Baca semua baris lewat [read], panggil [finish], lalu ubah baris demi baris lewat [apply]. Terang papan
     * diperkirakan per petak, jadi bayangan dan pantulan lampu ikut rata.
     */
    class Cleaner(private val w: Int, h: Int) {
        private val cell = maxOf(12, maxOf(w, h) / 40)
        private val gw = (w + cell - 1) / cell
        private val gh = (h + cell - 1) / cell
        private val bins = IntArray(gw * gh * BINS)
        private var ground = FloatArray(0)

        /** Papan hitam atau hijau tua dengan tulisan kapur. */
        var dark = false
            private set

        fun read(y: Int, row: IntArray) {
            val base = y / cell * gw
            for (x in 0 until w) bins[(base + x / cell) * BINS + (luma(row[x]) shr SHIFT)]++
        }

        private fun level(cell: Int, share: Float): Float {
            var total = 0
            for (b in 0 until BINS) total += bins[cell * BINS + b]
            var left = total * share
            for (b in 0 until BINS) { left -= bins[cell * BINS + b]; if (left <= 0) return ((b shl SHIFT) + (1 shl SHIFT) / 2).toFloat() }
            return 255f
        }

        fun finish() {
            val middle = FloatArray(gw * gh) { level(it, 0.5f) }.apply { sort() }
            dark = middle[middle.size / 2] < 105f
            // Tulisan selalu lebih sedikit dari papannya, jadi yang paling sering muncul adalah warna papannya.
            val raw = FloatArray(gw * gh) { level(it, if (dark) 0.4f else 0.75f) }
            val calm = around(raw) { it.sort(); it[it.size / 2] }
            ground = around(calm) { it.average().toFloat() }
        }

        private inline fun around(src: FloatArray, pick: (FloatArray) -> Float) = FloatArray(src.size) { i ->
            val x = i % gw; val y = i / gw
            val near = ArrayList<Float>(9)
            for (dy in -1..1) for (dx in -1..1) if (x + dx in 0 until gw && y + dy in 0 until gh) near += src[(y + dy) * gw + x + dx]
            pick(near.toFloatArray())
        }

        fun apply(y: Int, row: IntArray, look: Look) {
            if (look == Look.ORIGINAL) return
            val gy = ((y + 0.5f) / cell - 0.5f).coerceIn(0f, gh - 1f)
            val y0 = gy.toInt(); val y1 = minOf(y0 + 1, gh - 1); val fy = gy - y0
            for (x in 0 until w) {
                val gx = ((x + 0.5f) / cell - 0.5f).coerceIn(0f, gw - 1f)
                val x0 = gx.toInt(); val x1 = minOf(x0 + 1, gw - 1); val fx = gx - x0
                val a = ground[y0 * gw + x0] * (1 - fx) + ground[y0 * gw + x1] * fx
                val b = ground[y1 * gw + x0] * (1 - fx) + ground[y1 * gw + x1] * fx
                val bg = (a + (b - a) * fy).coerceIn(12f, 250f)
                val p = row[x]
                row[x] = if (look == Look.MONO) {
                    val l = luma(p)
                    val d = if (dark) (l - bg) / maxOf(60f, 255 - bg) else 1 - l / bg
                    val v = 255 - (255 * smooth(d, if (dark) 0.12f else 0.10f, if (dark) 0.42f else 0.34f)).toInt()
                    opaque(v, v, v)
                } else opaque(tone(p shr 16 and 0xFF, bg), tone(p shr 8 and 0xFF, bg), tone(p and 0xFF, bg))
            }
        }

        /** Papan putih jadi benar-benar putih; papan hitam digelapkan dan kapurnya dicerahkan. */
        private fun tone(v: Int, bg: Float): Int = (if (dark) 26 + (v - bg) * 2.1f else 255 * ((v / bg - 0.22f) / 0.72f)).toInt().coerceIn(0, 255)

        private fun opaque(r: Int, g: Int, b: Int) = 0xFF shl 24 or (r shl 16) or (g shl 8) or b
        private fun smooth(v: Float, from: Float, to: Float): Float { val t = ((v - from) / (to - from)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

        private companion object { const val SHIFT = 2; const val BINS = 64 }
    }
}
