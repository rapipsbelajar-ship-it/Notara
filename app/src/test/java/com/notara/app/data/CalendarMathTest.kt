package com.notara.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class CalendarMathTest {

    private lateinit var savedZone: TimeZone

    @Before
    fun setUp() {
        savedZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(savedZone)
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        Calendar.getInstance().apply {
            clear()
            set(y, m - 1, d, h, min, 0)
        }.timeInMillis

    private fun keys(list: List<Long>) = list.map { CalendarMath.dayKey(it) }

    @Test
    fun oneTimeEventOnlyInsideRange() {
        val start = at(2026, 12, 17, 9)
        assertEquals(listOf(start), CalendarMath.occurrences(start, 3_600_000, RepeatType.NONE, at(2026, 12, 17), at(2026, 12, 18)))
        assertTrue(CalendarMath.occurrences(start, 0, RepeatType.NONE, at(2026, 12, 18), at(2026, 12, 19)).isEmpty())
    }

    @Test
    fun multiDayEventOverlapsLaterDays() {
        val start = at(2026, 12, 17)
        val threeDays = 3 * CalendarMath.DAY_MS
        assertEquals(1, CalendarMath.occurrences(start, threeDays, RepeatType.NONE, at(2026, 12, 19), at(2026, 12, 20)).size)
        assertTrue(CalendarMath.occurrences(start, threeDays, RepeatType.NONE, at(2026, 12, 20), at(2026, 12, 21)).isEmpty())
    }

    @Test
    fun weeklyRepeatAcrossMonth() {
        val start = at(2026, 12, 3, 19) // Kamis
        val result = CalendarMath.occurrences(start, 0, RepeatType.WEEKLY, at(2026, 12, 1), at(2027, 1, 1))
        assertEquals(listOf(20261203, 20261210, 20261217, 20261224, 20261231), keys(result))
    }

    @Test
    fun monthlyOn31stDoesNotDrift() {
        val start = at(2027, 1, 31, 8)
        val result = CalendarMath.occurrences(start, 0, RepeatType.MONTHLY, at(2027, 1, 1), at(2027, 5, 1))
        // Februari jatuh ke tanggal terakhir, Maret kembali ke 31.
        assertEquals(listOf(20270131, 20270228, 20270331, 20270430), keys(result))
    }

    @Test
    fun yearlyRepeatFarInFutureIsFast() {
        val start = at(2000, 2, 29)
        val result = CalendarMath.occurrences(start, 0, RepeatType.YEARLY, at(2028, 1, 1), at(2029, 1, 1))
        assertEquals(listOf(20280229), keys(result))
    }

    @Test
    fun dailyRepeatInWeekRange() {
        val start = at(2026, 1, 1, 7, 30)
        val result = CalendarMath.occurrences(start, 0, RepeatType.DAILY, at(2026, 12, 14), at(2026, 12, 21))
        assertEquals(7, result.size)
        assertEquals(20261214, CalendarMath.dayKey(result.first()))
    }

    @Test
    fun nextOccurrenceAndAlert() {
        val start = at(2026, 12, 1, 10)
        val now = at(2026, 12, 17, 12)
        assertEquals(at(2026, 12, 18, 10), CalendarMath.nextOccurrence(start, RepeatType.DAILY, now))
        assertNull(CalendarMath.nextOccurrence(start, RepeatType.NONE, now))

        val event = Event(title = "Rapat", startAt = start, repeat = RepeatType.WEEKLY.name, alertMinutes = 15)
        // Kemunculan berikutnya Selasa 22 Des 10.00 -> peringatan 09.45.
        assertEquals(at(2026, 12, 22, 9, 45), CalendarMath.nextAlertTime(event, now))
        assertNull(CalendarMath.nextAlertTime(event.copy(alertMinutes = Event.NO_ALERT), now))
    }

    @Test
    fun monthGridStartsOnMonday() {
        val days = CalendarMath.monthGridDays(2026, Calendar.DECEMBER)
        assertEquals(42, days.size)
        // 1 Desember 2026 hari Selasa, jadi grid mulai Senin 30 November.
        assertEquals(20261130, CalendarMath.dayKey(days.first()))
        assertEquals(Calendar.MONDAY, Calendar.getInstance().apply { timeInMillis = days.first() }.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun weekDaysContainDay() {
        val week = CalendarMath.weekDays(at(2026, 12, 17, 15))
        assertEquals(listOf(20261214, 20261215, 20261216, 20261217, 20261218, 20261219, 20261220), keys(week))
    }
}
