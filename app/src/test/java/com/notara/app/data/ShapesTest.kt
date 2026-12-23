package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class ShapesTest {
    private val rnd = Random(3)
    private fun shaky(p: Pair<Float, Float>, by: Float = 1.6f) = p.first + (rnd.nextFloat() - 0.5f) * 2 * by to p.second + (rnd.nextFloat() - 0.5f) * 2 * by
    private fun path(vararg corners: Pair<Float, Float>, by: Float = 1.6f): List<Pair<Float, Float>> = corners.toList().zipWithNext().flatMap { (a, b) ->
        List(24) { shaky(a.first + (b.first - a.first) * it / 24f to a.second + (b.second - a.second) * it / 24f, by) }
    } + corners.last()

    @Test
    fun handDrawnShapesAreRecognised() {
        repeat(200) {
            val s = 40f + rnd.nextFloat() * 160
            val x = 100f; val y = 100f
            assertEquals(Shapes.Kind.LINE, Shapes.recognize(path(x to y, x + s to y + s * rnd.nextFloat()))?.kind)
            assertEquals(Shapes.Kind.RECTANGLE, Shapes.recognize(path(x to y, x + s to y, x + s to y + s * 0.7f, x to y + s * 0.7f, x + 3 to y + 4))?.kind)
            assertEquals(Shapes.Kind.TRIANGLE, Shapes.recognize(path(x to y + s, x + s / 2 to y, x + s to y + s, x + 4 to y + s))?.kind)
            val squash = 0.45f + rnd.nextFloat() * 0.55f
            val circle = List(60) { shaky(x + s * cos(it * 2.05f * PI.toFloat() / 60) to y + s * squash * sin(it * 2.05f * PI.toFloat() / 60)) }
            assertEquals("elips $squash", Shapes.Kind.ELLIPSE, Shapes.recognize(circle)?.kind)
        }
    }

    @Test
    fun handwritingIsLeftAlone() {
        // Gelombang, huruf S, dan titik kecil bukan bentuk.
        assertNull(Shapes.recognize(List(80) { it * 3f to 100f + 20f * sin(it / 6f) }))
        assertNull(Shapes.recognize(List(40) { 100f + 30f * sin(it / 6f) to it * 3f }))
        assertNull(Shapes.recognize(List(12) { 100f + it % 3 to 100f + it % 2 }))
    }

    @Test
    fun nearlyStraightLinesSnap() {
        val s = Shapes.recognize(path(10f to 10f, 210f to 16f))!!
        assertTrue(abs(s.points[0].second - s.points[1].second) < 0.01f)
        val r = Shapes.recognize(path(0f to 0f, 100f to 4f, 98f to 60f, -2f to 57f, 1f to 2f))!!
        assertTrue(minOf(abs(r.points[0].second - r.points[2].second), abs(r.points[0].first - r.points[2].first)) < 0.01f)
    }

    @Test
    fun lassoContains() {
        val poly = listOf(0f to 0f, 10f to 0f, 10f to 10f, 0f to 10f)
        assertTrue(Shapes.inside(5f, 5f, poly))
        assertTrue(!Shapes.inside(15f, 5f, poly))
    }
}
