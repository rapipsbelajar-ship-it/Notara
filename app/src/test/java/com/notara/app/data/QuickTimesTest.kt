package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class QuickTimesTest {
    private fun at(day: Int, h: Int, m: Int = 0): Long = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, day, h, m, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    @Test
    fun alwaysInTheFutureAndUnique() {
        for (day in 21..27) for (h in 0..23) {
            val now = at(day, h, 17)
            val c = QuickTimes.choices(now)
            assertTrue("$day $h", c.all { it.at > now })
            assertEquals("$day $h", c.size, c.map { it.at }.distinct().size)
            assertTrue(c.size in 2..5)
        }
    }

    @Test
    fun labels() {
        // Rabu pagi.
        val c = QuickTimes.choices(at(23, 9, 3)).associate { it.label to it.at }
        assertEquals(at(23, 10, 5), c["1 jam lagi"])
        assertEquals(at(23, 16), c["Nanti sore"])
        assertEquals(at(23, 19), c["Nanti malam"])
        assertEquals(at(24, 7), c["Besok pagi"])
        assertEquals(at(28, 7), c["Senin pagi"])
        // Minggu malam: besok sudah Senin, jadi cukup "Besok pagi".
        assertEquals(listOf("1 jam lagi", "Besok pagi"), QuickTimes.choices(at(27, 21)).map { it.label })
        // Lewat tengah malam: pagi berikutnya masih hari yang sama.
        assertEquals(at(23, 7), QuickTimes.choices(at(23, 1)).first { it.label == "Nanti pagi" }.at)
    }
}
