package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RecurringMathTest {

    private fun at(y: Int, m: Int, d: Int, h: Int = 9, min: Int = 0): Long = Calendar.getInstance().apply {
        clear(); set(y, m - 1, d, h, min, 0)
    }.timeInMillis

    private fun ymd(millis: Long): Triple<Int, Int, Int> = Calendar.getInstance().run {
        timeInMillis = millis
        Triple(get(Calendar.YEAR), get(Calendar.MONTH) + 1, get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun monthlyFrom31stComesBackTo31st() {
        val anchor = at(2026, 1, 31)
        assertEquals(Triple(2026, 2, 28), ymd(RecurringMath.occurrence(anchor, RepeatType.MONTHLY, 1)))
        assertEquals(Triple(2026, 3, 31), ymd(RecurringMath.occurrence(anchor, RepeatType.MONTHLY, 2)))
        val afterFeb = RecurringMath.nextAfter(anchor, RepeatType.MONTHLY, at(2026, 2, 28))!!
        assertEquals(Triple(2026, 3, 31), ymd(afterFeb))
    }

    @Test
    fun nextAfterFindsFirstLaterOccurrence() {
        val anchor = at(2025, 12, 25)
        assertEquals(anchor, RecurringMath.nextAfter(anchor, RepeatType.MONTHLY, anchor - 1))
        assertEquals(Triple(2026, 1, 25), ymd(RecurringMath.nextAfter(anchor, RepeatType.MONTHLY, anchor)!!))
        assertEquals(Triple(2030, 7, 25), ymd(RecurringMath.nextAfter(anchor, RepeatType.MONTHLY, at(2030, 7, 1))!!))
        assertEquals(Triple(2026, 1, 1), ymd(RecurringMath.nextAfter(anchor, RepeatType.WEEKLY, at(2025, 12, 30))!!))
        assertEquals(Triple(2027, 12, 25), ymd(RecurringMath.nextAfter(anchor, RepeatType.YEARLY, at(2026, 12, 26))!!))
        assertNull(RecurringMath.nextAfter(anchor, RepeatType.NONE, anchor))
    }

    @Test
    fun dueOccurrencesCatchesUpAndStopsAtNow() {
        val anchor = at(2026, 1, 10)
        val item = RecurringTx(name = "Kos", amount = 1_000_000, anchorAt = anchor, nextDueAt = anchor)
        val dues = RecurringMath.dueOccurrences(item, at(2026, 4, 9))
        assertEquals(3, dues.size)
        assertEquals(Triple(2026, 3, 10), ymd(dues.last()))
        assertTrue(RecurringMath.dueOccurrences(item, anchor - 1).isEmpty())
        val capped = RecurringMath.dueOccurrences(item.copy(repeat = RepeatType.DAILY.name), at(2030, 1, 1))
        assertEquals(RecurringMath.MAX_CATCH_UP, capped.size)
    }

    @Test
    fun remindAtIsNineOClockDaysBefore() {
        val due = at(2026, 5, 20, 14, 30)
        assertEquals(at(2026, 5, 19, 9, 0), RecurringMath.remindAt(due, 1))
        assertEquals(at(2026, 5, 20, 9, 0), RecurringMath.remindAt(due, 0))
        assertNull(RecurringMath.remindAt(due, -1))
        val early = at(2026, 5, 20, 7, 0)
        assertEquals(early, RecurringMath.remindAt(early, 0)) // tidak melewati jatuh tempo
    }

    @Test
    fun nextWakeUpPicksReminderThenDue() {
        val due = at(2026, 5, 20)
        val item = RecurringTx(name = "Internet", amount = 300_000, anchorAt = due, nextDueAt = due, remindDaysBefore = 3)
        val now = at(2026, 5, 10)
        assertEquals(at(2026, 5, 17, 9, 0), RecurringMath.nextWakeUp(item, now))
        val reminded = item.copy(remindedForDue = due)
        assertEquals(due, RecurringMath.nextWakeUp(reminded, now))
        val notified = reminded.copy(dueNotifiedFor = due)
        assertNull(RecurringMath.nextWakeUp(notified, now))
        assertEquals(due, RecurringMath.nextWakeUp(notified.copy(autoLog = true), now))
        assertNull(RecurringMath.nextWakeUp(item.copy(enabled = false), now))
    }

    @Test
    fun recurringToTransaction() {
        val r = RecurringTx(name = "Netflix", amount = 54_000, category = "Hiburan", wallet = "Bank", anchorAt = 1, nextDueAt = 1)
        val tx = r.toTransaction(123L)
        assertEquals(54_000L, tx.amount)
        assertEquals("Netflix", tx.note)
        assertEquals(FinanceTx.SOURCE_RECURRING, tx.source)
        assertEquals(123L, tx.occurredAt)
        assertEquals(false, tx.pending)
        assertEquals(54_000L, RecurringMath.monthlyEquivalent(r))
        assertEquals(4_500L, RecurringMath.monthlyEquivalent(r.copy(repeat = RepeatType.YEARLY.name)))
    }
}
