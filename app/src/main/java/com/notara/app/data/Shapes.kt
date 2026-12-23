package com.notara.app.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v3.0: merapikan goresan jadi bentuk sederhana dengan geometri biasa: garis, lingkaran, elips,
 * segitiga, dan segi empat. Yang tidak meyakinkan dibiarkan seperti digambar.
 */
object Shapes {
    enum class Kind { LINE, ELLIPSE, TRIANGLE, RECTANGLE, QUAD }
    class Shape(val kind: Kind, val points: List<Pair<Float, Float>>)

    private fun dist(a: Pair<Float, Float>, b: Pair<Float, Float>) = hypot(a.first - b.first, a.second - b.second)

    fun recognize(raw: List<Pair<Float, Float>>): Shape? {
        if (raw.size < 3) return null
        // Getaran tangan yang kecil tidak dihitung sebagai panjang.
        var length = 0f
        var last = raw.first()
        raw.forEach { if (dist(last, it) >= 6f) { length += dist(last, it); last = it } }
        val w = raw.maxOf { it.first } - raw.minOf { it.first }
        val h = raw.maxOf { it.second } - raw.minOf { it.second }
        val size = hypot(w, h)
        if (size < 24f) return null
        val chord = dist(raw.first(), raw.last())
        if (chord > size * 0.55f) return line(raw, chord, length)
        if (chord > max(size * 0.3f, 16f)) return null
        val pts = resample(raw + raw.first(), 72)
        return ellipse(pts) ?: polygon(pts, size)
    }

    private fun line(raw: List<Pair<Float, Float>>, chord: Float, length: Float): Shape? {
        val (a, b) = raw.first() to raw.last()
        val off = raw.maxOf { p -> abs((b.first - a.first) * (a.second - p.second) - (a.first - p.first) * (b.second - a.second)) / chord }
        if (length > chord * 1.18f || off > chord * 0.075f) return null
        // Hampir mendatar, tegak, atau miring 45 derajat: dirapikan ke sana.
        val angle = atan2(b.second - a.second, b.first - a.first)
        val near = (Math.round(angle / (PI / 4)) * (PI / 4)).toFloat()
        val use = if (abs(angle - near) < 0.075f) near else angle
        return Shape(Kind.LINE, listOf(a, a.first + cos(use) * chord to a.second + sin(use) * chord))
    }

    private fun ellipse(pts: List<Pair<Float, Float>>): Shape? {
        val cx0 = pts.map { it.first }.average().toFloat()
        val cy0 = pts.map { it.second }.average().toFloat()
        var xx = 0f; var yy = 0f; var xy = 0f
        pts.forEach { val x = it.first - cx0; val y = it.second - cy0; xx += x * x; yy += y * y; xy += x * y }
        var turn = 0.5f * atan2(2 * xy, xx - yy)
        val quarter = (Math.round(turn / (PI / 2)) * (PI / 2)).toFloat()
        if (abs(turn - quarter) < 0.22f || abs(xx - yy) < 0.18f * (xx + yy) && abs(xy) < 0.1f * (xx + yy)) turn = quarter
        val c = cos(turn)
        val s = sin(turn)
        val u = pts.map { (it.first - cx0) * c + (it.second - cy0) * s }
        val v = pts.map { -(it.first - cx0) * s + (it.second - cy0) * c }
        var a = (u.max() - u.min()) / 2
        var b = (v.max() - v.min()) / 2
        if (min(a, b) < 6f || min(a, b) < 0.12f * max(a, b)) return null
        val mu = (u.max() + u.min()) / 2
        val mv = (v.max() + v.min()) / 2
        val r = u.indices.map { val x = (u[it] - mu) / a; val y = (v[it] - mv) / b; sqrt(x * x + y * y) }
        val mean = r.average().toFloat()
        val spread = sqrt(r.map { (it - mean) * (it - mean) }.average()).toFloat()
        if (spread > 0.072f || mean > 1.1f || mean < 0.86f) return null
        if (min(a, b) > 0.84f * max(a, b)) { a = (a + b) / 2; b = a }
        val cx = cx0 + mu * c - mv * s
        val cy = cy0 + mu * s + mv * c
        return Shape(Kind.ELLIPSE, List(61) { i ->
            val t = (i * 2 * PI / 60).toFloat()
            cx + a * cos(t) * c - b * sin(t) * s to cy + a * cos(t) * s + b * sin(t) * c
        })
    }

    private fun polygon(pts: List<Pair<Float, Float>>, size: Float): Shape? {
        // Mulai dari titik terjauh dari pusat, supaya ujung potongan jatuh di sudutnya.
        val cx = pts.map { it.first }.average().toFloat()
        val cy = pts.map { it.second }.average().toFloat()
        val from = pts.indices.maxByOrNull { hypot(pts[it].first - cx, pts[it].second - cy) }!!
        val ring = pts.dropLast(1)
        val open = List(ring.size + 1) { ring[(from + it) % ring.size] }
        var corners = simplify(open, size * 0.085f).dropLast(1)
        // Dua titik berdempetan di tempat garisnya bertemu lagi adalah satu sudut.
        corners = corners.filterIndexed { i, p -> i == 0 || dist(p, corners[i - 1]) > size * 0.15f }.let { if (it.size > 3 && dist(it.first(), it.last()) <= size * 0.15f) it.dropLast(1) else it }
        // Sudut yang nyaris lurus bukan sudut.
        corners = corners.filterIndexed { i, p ->
            val a = corners[(i - 1 + corners.size) % corners.size]
            val b = corners[(i + 1) % corners.size]
            corners.size <= 3 || angle(a, p, b) < 2.62f
        }
        if (corners.size !in 3..4) return null
        val deviation = pts.maxOf { p -> corners.indices.minOf { segment(p, corners[it], corners[(it + 1) % corners.size]) } }
        if (deviation > size * 0.13f) return null
        if (corners.size == 3) return Shape(Kind.TRIANGLE, sharp(corners))
        val square = corners.indices.all { abs(angle(corners[(it + 3) % 4], corners[it], corners[(it + 1) % 4]) - PI / 2) < 0.4 }
        return if (square) Shape(Kind.RECTANGLE, sharp(rectangle(corners))) else Shape(Kind.QUAD, sharp(corners))
    }

    private fun rectangle(c: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        var turn = atan2(c[1].second - c[0].second + c[2].second - c[3].second, c[1].first - c[0].first + c[2].first - c[3].first)
        val quarter = (Math.round(turn / (PI / 2)) * (PI / 2)).toFloat()
        if (abs(turn - quarter) < 0.16f) turn = quarter
        val x = c.map { it.first }.average().toFloat()
        val y = c.map { it.second }.average().toFloat()
        val a = (dist(c[0], c[1]) + dist(c[2], c[3])) / 4
        val b = (dist(c[1], c[2]) + dist(c[3], c[0])) / 4
        val cs = cos(turn)
        val sn = sin(turn)
        return listOf(-a to -b, a to -b, a to b, -a to b).map { (u, v) -> x + u * cs - v * sn to y + u * sn + v * cs }
    }

    /** Titik sudut ditulis dua kali supaya garis halusnya tetap berujung runcing. */
    private fun sharp(c: List<Pair<Float, Float>>): List<Pair<Float, Float>> = (c + c.first()).flatMap { listOf(it, it) }

    private fun angle(a: Pair<Float, Float>, p: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val ux = a.first - p.first; val uy = a.second - p.second
        val vx = b.first - p.first; val vy = b.second - p.second
        return acos(((ux * vx + uy * vy) / (hypot(ux, uy) * hypot(vx, vy)).coerceAtLeast(1e-3f)).coerceIn(-1f, 1f))
    }

    private fun segment(p: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = b.first - a.first; val dy = b.second - a.second
        val t = (((p.first - a.first) * dx + (p.second - a.second) * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-3f)).coerceIn(0f, 1f)
        return hypot(p.first - a.first - t * dx, p.second - a.second - t * dy)
    }

    private fun simplify(p: List<Pair<Float, Float>>, slack: Float): List<Pair<Float, Float>> {
        if (p.size < 3) return p
        // Lintasan tertutup: ujungnya sama, jadi jarak ke garis dihitung sebagai jarak ke titik.
        val far = (1 until p.size - 1).maxByOrNull { segment(p[it], p.first(), p.last()) }!!
        if (segment(p[far], p.first(), p.last()) <= slack) return listOf(p.first(), p.last())
        return simplify(p.subList(0, far + 1), slack).dropLast(1) + simplify(p.subList(far, p.size), slack)
    }

    private fun resample(p: List<Pair<Float, Float>>, n: Int): List<Pair<Float, Float>> {
        val total = (1 until p.size).sumOf { dist(p[it - 1], p[it]).toDouble() }
        val step = total / n
        val out = ArrayList<Pair<Float, Float>>(n + 1)
        out += p[0]
        var need = step
        for (i in 1 until p.size) {
            val d = dist(p[i - 1], p[i]).toDouble()
            var at = 0.0
            while (d - at >= need) {
                at += need
                val t = (at / d).toFloat()
                out += p[i - 1].first + (p[i].first - p[i - 1].first) * t to p[i - 1].second + (p[i].second - p[i - 1].second) * t
                need = step
            }
            need -= d - at
        }
        while (out.size <= n) out += p.last()
        return out
    }

    /** Titik di dalam bidang yang dilingkari laso. */
    fun inside(x: Float, y: Float, poly: List<Pair<Float, Float>>): Boolean {
        var hit = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val (xi, yi) = poly[i]
            val (xj, yj) = poly[j]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) hit = !hit
            j = i
        }
        return hit
    }
}
