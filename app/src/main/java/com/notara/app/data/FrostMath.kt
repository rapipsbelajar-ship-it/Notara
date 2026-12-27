package com.notara.app.data

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * v3.3: embun beku di kartu dompet saat nominal disembunyikan. Petanya dihitung sekali: kapan tiap titik
 * mulai membeku (dari sudut kiri bawah, tepinya tidak rata) dan setebal apa esnya (retakan lebih terang).
 */
class FrostMath(val width: Int, val height: Int, seed: Int = 7) {
    /** Kapan titik ini membeku, 0..1. */
    val arrival = FloatArray(width * height)
    /** Tebal es di titik ini, 0..1. Garis retak mendekati 1. */
    val body = FloatArray(width * height)

    init {
        val aspect = width.toFloat() / height
        var low = Float.MAX_VALUE
        var high = -Float.MAX_VALUE
        for (y in 0 until height) for (x in 0 until width) {
            val u = x / (height - 1f)
            val v = y / (height - 1f)
            val far = hypot(u, 1f - v) / hypot(aspect, 1f)
            val rough = fbm(u * 3.4f + seed, v * 3.4f) - 0.5f
            val fine = noise(u * 17f, v * 17f + seed) - 0.5f
            val a = far + rough * 0.62f + fine * 0.13f
            arrival[y * width + x] = a
            if (a < low) low = a
            if (a > high) high = a
            // Garisnya sedikit dibengkokkan, karena es tidak retak lurus.
            val bend = fbm(u * 2.6f + 11f, v * 2.6f) - 0.5f
            val crack = crack(u * 3.2f + seed * 0.37f + bend * 0.34f, v * 3.2f - bend * 0.28f)
            val cloud = fbm(u * 2.1f - seed, v * 2.6f + 4f)
            body[y * width + x] = (0.50f + 0.30f * cloud + 0.62f * crack).coerceIn(0f, 1f)
        }
        val span = (high - low).coerceAtLeast(1e-6f)
        for (i in arrival.indices) arrival[i] = (arrival[i] - low) / span
    }

    /** Tebal es di titik [i] saat pembekuan sampai [p] (0..1). Di tepi yang baru membeku ada garis terang. */
    fun alpha(i: Int, p: Float): Float {
        if (p <= 0f) return 0f
        if (p >= 1f) return body[i]
        val t = (p * (1f + EDGE) - arrival[i]) / EDGE
        if (t <= 0f) return 0f
        if (t >= 1f) return body[i]
        val rim = 1f - abs(t * 2f - 1f)
        return (body[i] * t + rim * 0.75f).coerceIn(0f, 1f)
    }

    /** Seluruh lapisan sebagai piksel ARGB. [rgb] = warna es tanpa alpha. */
    fun paint(out: IntArray, p: Float, rgb: Int) {
        val c = rgb and 0xFFFFFF
        for (i in out.indices) out[i] = ((alpha(i, p) * 255f + 0.5f).toInt() shl 24) or c
    }

    private companion object {
        const val EDGE = 0.16f

        fun hash(x: Int, y: Int): Float {
            var h = x * 374761393 + y * 668265263
            h = (h xor (h ushr 13)) * 1274126177
            return ((h xor (h ushr 16)) and 0xFFFF) / 65535f
        }

        fun noise(x: Float, y: Float): Float {
            val ix = floor(x).toInt()
            val iy = floor(y).toInt()
            val fx = x - ix
            val fy = y - iy
            val ux = fx * fx * (3 - 2 * fx)
            val uy = fy * fy * (3 - 2 * fy)
            val a = hash(ix, iy)
            val b = hash(ix + 1, iy)
            val c = hash(ix, iy + 1)
            val d = hash(ix + 1, iy + 1)
            return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy
        }

        fun fbm(x: Float, y: Float) = noise(x, y) * 0.55f + noise(x * 2.1f + 9f, y * 2.1f) * 0.29f + noise(x * 4.3f, y * 4.3f + 5f) * 0.16f

        /** 1 tepat di garis retak (batas sel Voronoi), cepat turun ke 0 di dalam selnya. */
        fun crack(x: Float, y: Float): Float {
            val ix = floor(x).toInt()
            val iy = floor(y).toInt()
            var first = 9f
            var second = 9f
            for (j in -1..1) for (i in -1..1) {
                val cx = ix + i + 0.1f + 0.8f * hash(ix + i, iy + j + 57)
                val cy = iy + j + 0.1f + 0.8f * hash(ix + i + 31, iy + j)
                val d = (cx - x) * (cx - x) + (cy - y) * (cy - y)
                if (d < first) { second = first; first = d } else if (d < second) second = d
            }
            val edge = sqrt(second) - sqrt(first)
            return (1f - edge / 0.055f).coerceIn(0f, 1f)
        }
    }
}
