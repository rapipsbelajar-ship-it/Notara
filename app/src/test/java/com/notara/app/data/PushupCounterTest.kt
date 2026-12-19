package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PushupCounterTest {

    @Test
    fun elbowAngleCountsFullReps() {
        val c = PoseRepCounter()
        var t = 0L
        repeat(5) {
            listOf(170.0, 160.0, 120.0, 90.0, 80.0, 85.0, 130.0, 165.0).forEach { a ->
                c.feed(a, null, t); t += 100
            }
        }
        assertEquals(5, c.count)
    }

    @Test
    fun shallowDipsDoNotCount() {
        val c = PoseRepCounter()
        var t = 0L
        repeat(5) {
            listOf(170.0, 130.0, 110.0, 130.0, 170.0).forEach { a -> c.feed(a, null, t); t += 100 }
        }
        assertEquals(0, c.count)
    }

    @Test
    fun tooFastBounceIgnored() {
        val c = PoseRepCounter()
        c.feed(170.0, null, 0)
        c.feed(80.0, null, 10)
        c.feed(170.0, null, 40) // turun hanya 30 ms
        assertEquals(0, c.count)
    }

    @Test
    fun shoulderSpanFallback() {
        val c = PoseRepCounter()
        var t = 0L
        repeat(4) {
            listOf(100.0, 102.0, 115.0, 135.0, 140.0, 132.0, 108.0, 100.0).forEach { s ->
                c.feed(null, s, t); t += 120
            }
        }
        assertEquals(4, c.count)
    }

    @Test
    fun angleMath() {
        assertEquals(90.0, PoseRepCounter.angle(0.0, 1.0, 0.0, 0.0, 1.0, 0.0)!!, 0.001)
        assertEquals(180.0, PoseRepCounter.angle(-1.0, 0.0, 0.0, 0.0, 1.0, 0.0)!!, 0.001)
        assertEquals(null, PoseRepCounter.angle(0.0, 0.0, 0.0, 0.0, 1.0, 0.0))
        assertEquals(100.0, PoseRepCounter.average(90.0, null, 110.0)!!, 0.001)
    }

    @Test
    fun proximityCounts() {
        val c = ProximityRepCounter()
        var t = 0L
        repeat(3) {
            c.feed(true, t); t += 300
            c.feed(false, t); t += 600
        }
        assertEquals(3, c.count)
        // Sentuhan tangan sangat cepat tidak dihitung.
        c.feed(true, t); c.feed(false, t + 50)
        assertEquals(3, c.count)
    }
}
