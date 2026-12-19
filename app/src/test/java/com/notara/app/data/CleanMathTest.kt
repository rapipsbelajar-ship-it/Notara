package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CleanMathTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 12): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis

    @Test
    fun notStarted() {
        val s = CleanMath.status(emptyList(), at(2026, 12, 19))
        assertFalse(s.started)
        assertEquals(0, s.days)
    }

    @Test
    fun countsCalendarDaysAndBest() {
        val events = listOf(
            CleanEvent(id = 1, at = at(2026, 11, 1, 23), kind = CleanEvent.START),
            CleanEvent(id = 2, at = at(2026, 11, 13, 1), kind = CleanEvent.RESET), // 12 hari
            CleanEvent(id = 3, at = at(2026, 12, 14, 8), kind = CleanEvent.URGE),
            CleanEvent(id = 4, at = at(2026, 12, 15, 22), kind = CleanEvent.RESET),
            CleanEvent(id = 5, at = at(2026, 12, 19, 7), kind = CleanEvent.URGE),
            CleanEvent(id = 6, at = at(2026, 12, 19, 9), kind = CleanEvent.URGE)
        )
        val s = CleanMath.status(events, at(2026, 12, 19, 10))
        assertTrue(s.started)
        assertEquals(4, s.days)
        assertEquals(32, s.best) // 13 Nov -> 15 Des
        assertEquals(7, s.nextMilestone)
        assertEquals(2, s.urgesThisRun)
        assertEquals(2, s.urgesToday)
        assertEquals(2, s.resets)
        assertEquals((4 - 3) / (7f - 3), CleanMath.progress(s), 0.001f)
    }

    @Test
    fun startDayIsZero() {
        val events = listOf(CleanEvent(at = at(2026, 12, 19, 8), kind = CleanEvent.START))
        val s = CleanMath.status(events, at(2026, 12, 19, 23))
        assertEquals(0, s.days)
        assertEquals(1, s.nextMilestone)
        assertEquals(1, CleanMath.status(events, at(2026, 12, 20, 0)).days)
    }
}
