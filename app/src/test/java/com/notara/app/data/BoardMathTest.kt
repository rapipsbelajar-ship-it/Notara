package com.notara.app.data

import com.notara.app.data.BoardMath.P
import com.notara.app.data.BoardMath.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** v3.2: papan tulis buatan difoto dari samping dengan cahaya miring, lalu dicari sudutnya. */
class BoardMathTest {
    private val w = 320
    private val h = 240

    /** Kamera yang diputar [yaw] dan [pitch] (radian) memotret papan [ratio]:1 yang tingginya 1. */
    private inner class Shot(val ratio: Double, val yaw: Double, val pitch: Double, val roll: Double, val dist: Double, val focal: Double = 300.0) {
        fun project(x: Double, y: Double): P {
            val x1 = x * cos(roll) - y * sin(roll); val y1 = x * sin(roll) + y * cos(roll)
            val x2 = x1 * cos(yaw); val z2 = x1 * sin(yaw)
            val y3 = y1 * cos(pitch) - z2 * sin(pitch); val z3 = y1 * sin(pitch) + z2 * cos(pitch) + dist
            return P(((x2 / z3 * focal + w / 2) / w).toFloat(), ((y3 / z3 * focal + h / 2) / h).toFloat())
        }
        val quad = (ratio / 2).let { a -> Quad(project(-a, -0.5), project(a, -0.5), project(a, 0.5), project(-a, 0.5)) }
    }

    private fun inside(q: Quad, x: Float, y: Float): Boolean {
        val p = q.points
        return (0..3).all { i -> val a = p[i]; val b = p[(i + 1) % 4]; (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x) >= 0 }
    }

    private fun photo(s: Shot, board: Int, wall: Int, seed: Int): IntArray {
        val rnd = Random(seed)
        val q = s.quad
        val ink = if (board > 120) 40 else 230
        // Baris-baris kata yang ikut miring bersama papannya.
        val words = BooleanArray(w * h)
        var v = -0.42
        while (v < 0.42) {
            var u = -s.ratio / 2 + 0.07
            while (u < s.ratio / 2 - 0.07) {
                val until = u + rnd.nextDouble(0.05, 0.22)
                while (u < minOf(until, s.ratio / 2 - 0.07)) {
                    for (k in 0..8) if (rnd.nextInt(3) > 0) { val p = s.project(u, v + k * 0.003); val i = (p.y * h).toInt() * w + (p.x * w).toInt(); if (i in words.indices) words[i] = true }
                    u += 0.003
                }
                u += rnd.nextDouble(0.03, 0.06)
            }
            v += 0.075
        }
        return IntArray(w * h) { i ->
            val x = (i % w + 0.5f) / w; val y = (i / w + 0.5f) / h
            // Cahaya dari kiri atas: kanan bawah jauh lebih gelap.
            val light = 1f - 0.35f * x - 0.15f * y
            val base = if (inside(q, x, y)) { if (words[i]) ink else board } else wall
            (base * light + rnd.nextInt(-6, 7)).toInt().coerceIn(0, 255)
        }
    }

    private fun far(a: Quad, b: Quad) = a.points.zip(b.points).maxOf { (p, r) -> hypot((p.x - r.x) * w, (p.y - r.y) * h) }

    @Test
    fun findsBoardsFromManyAngles() {
        val rnd = Random(7)
        var tried = 0
        var good = 0
        val misses = ArrayList<String>()
        for (k in 0 until 120) {
            val shot = Shot(rnd.nextDouble(1.2, 2.2), rnd.nextDouble(-0.7, 0.7), rnd.nextDouble(-0.4, 0.4), rnd.nextDouble(-0.12, 0.12), rnd.nextDouble(1.7, 2.6))
            val q = shot.quad
            if (q.points.any { it.x !in 0.02f..0.98f || it.y !in 0.02f..0.98f } || BoardMath.area(q) < 0.18f) continue
            tried++
            val dark = k % 3 == 0
            val found = BoardMath.detect(photo(shot, if (dark) 60 else 225, if (dark) 170 else 120, k), w, h)
            if (found != null && far(found, q) < 7f) good++ else misses += "$k: ${found?.let { far(it, q) }}"
        }
        println("papan ketemu $good dari $tried; meleset $misses")
        assertTrue("cukup banyak contoh", tried > 50)
        assertTrue("$good dari $tried ketemu; $misses", good >= tried * 0.93)
    }

    @Test
    fun noBoardMeansNoGuess() {
        val rnd = Random(3)
        // Derau, dinding polos, dan lampu yang meredup: tidak ada papan yang dikarang.
        assertEquals(null, BoardMath.detect(IntArray(w * h) { rnd.nextInt(256) }, w, h))
        assertEquals(null, BoardMath.detect(IntArray(w * h) { 180 }, w, h))
        assertEquals(null, BoardMath.detect(IntArray(w * h) { 100 + (it % w) / 3 }, w, h))
        assertEquals(null, BoardMath.detect(IntArray(100), 10, 10))
    }

    @Test
    fun trueShapeComesBackFromTheAngle() {
        val rnd = Random(11)
        var n = 0
        for (k in 0 until 200) {
            val ratio = rnd.nextDouble(0.7, 2.4)
            val q = Shot(ratio, rnd.nextDouble(-0.7, 0.7), rnd.nextDouble(-0.5, 0.5), rnd.nextDouble(-0.2, 0.2), rnd.nextDouble(2.0, 3.0)).quad
            if (!BoardMath.usable(q)) continue
            n++
            assertEquals("contoh $k", ratio, BoardMath.aspect(q, w, h).toDouble(), ratio * 0.12)
        }
        assertTrue(n > 100)
        assertEquals(4f / 3, BoardMath.aspect(Quad.FULL, 400, 300), 0.01f)
    }

    @Test
    fun outputNeverGrowsPastTheLimit() {
        val (a, b) = BoardMath.outputSize(Quad.inset(0.1f), 4000, 3000, 2048)
        assertEquals(2048, a); assertEquals(1536, b)
        assertEquals(320 to 240, BoardMath.outputSize(Quad.inset(0.1f), 400, 300, 2048))
    }

    @Test
    fun twistedCornersAreRefused() {
        val q = Quad.inset(0.1f)
        assertTrue(BoardMath.usable(q)); assertTrue(BoardMath.usable(Quad.FULL))
        assertFalse("bersilang", BoardMath.usable(q.copy(tl = q.tr, tr = q.tl)))
        assertFalse("cekung", BoardMath.usable(q.copy(br = P(0.2f, 0.2f))))
        assertFalse("satu titik", BoardMath.usable(Quad(P(0.5f, 0.5f), P(0.5f, 0.5f), P(0.5f, 0.5f), P(0.5f, 0.5f))))
    }

    private fun clean(pixels: IntArray, w: Int, h: Int, look: BoardMath.Look): BoardMath.Cleaner {
        val c = BoardMath.Cleaner(w, h)
        val row = IntArray(w)
        for (y in 0 until h) { System.arraycopy(pixels, y * w, row, 0, w); c.read(y, row) }
        c.finish()
        for (y in 0 until h) { System.arraycopy(pixels, y * w, row, 0, w); c.apply(y, row, look); System.arraycopy(row, 0, pixels, y * w, w) }
        return c
    }

    private fun scene(board: Int, ink: Int): Pair<IntArray, BooleanArray> {
        val text = BooleanArray(600 * 400) { it / 600 % 40 in 10..14 && it % 600 % 50 < 34 }
        return IntArray(600 * 400) { i ->
            val light = 1f - 0.55f * (i % 600) / 600f
            val v = ((if (text[i]) ink else board) * light).toInt()
            0xFF shl 24 or (v shl 16) or (v shl 8) or v
        } to text
    }

    @Test
    fun shadowsDisappearFromAWhiteBoard() {
        for (look in listOf(BoardMath.Look.CLEAR, BoardMath.Look.MONO)) {
            val (px, text) = scene(230, 60)
            val c = clean(px, 600, 400, look)
            assertFalse(c.dark)
            // Sebelumnya sisi kanan segelap 103; sesudahnya papannya putih rata dan tulisannya tetap gelap.
            assertTrue("$look papan", px.indices.filter { !text[it] }.all { BoardMath.luma(px[it]) >= 225 })
            assertTrue("$look tulisan", px.indices.filter { text[it] }.all { BoardMath.luma(px[it]) <= 90 })
        }
    }

    @Test
    fun chalkBoardTurnsIntoBlackOnWhite() {
        val (px, text) = scene(45, 235)
        val c = clean(px, 600, 400, BoardMath.Look.MONO)
        assertTrue(c.dark)
        assertTrue(px.indices.filter { !text[it] }.all { BoardMath.luma(px[it]) >= 235 })
        assertTrue(px.indices.filter { text[it] }.all { BoardMath.luma(px[it]) <= 110 })
        val (clear, words) = scene(45, 235)
        clean(clear, 600, 400, BoardMath.Look.CLEAR)
        assertTrue("papan tetap gelap", clear.indices.filter { !words[it] }.all { BoardMath.luma(clear[it]) <= 60 })
        assertTrue("kapur terang", clear.indices.filter { words[it] }.all { BoardMath.luma(clear[it]) >= 150 })
    }

    @Test
    fun coloredMarkersKeepTheirColor() {
        val px = IntArray(600 * 400) { i -> if (i / 600 % 40 in 10..13 && i % 50 < 30) 0xFFC02828.toInt() else 0xFFD8D8D8.toInt() }
        clean(px, 600, 400, BoardMath.Look.CLEAR)
        val red = px[600 * 11 + 5]
        assertTrue((red shr 16 and 0xFF) > 180); assertTrue((red and 0xFF) < 60)
        assertNotNull(red)
        assertTrue(abs(BoardMath.luma(px[0]) - 255) < 12)
    }

    @Test
    fun originalIsUntouched() {
        val (px, _) = scene(230, 60)
        val copy = px.copyOf()
        clean(px, 600, 400, BoardMath.Look.ORIGINAL)
        assertTrue(px.contentEquals(copy))
    }
}
