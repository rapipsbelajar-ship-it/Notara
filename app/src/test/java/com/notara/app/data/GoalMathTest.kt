package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** v1.9: target tabungan & utang piutang. */
class GoalMathTest {

    private fun at(y: Int, m: Int, d: Int, h: Int = 12): Long = Calendar.getInstance().apply {
        clear(); set(y, m - 1, d, h, 0, 0)
    }.timeInMillis

    @Test
    fun savedIgnoresOtherGoalsAndNeverNegative() {
        val deposits = listOf(
            SavingsDeposit(goalId = 1, amount = 500_000),
            SavingsDeposit(goalId = 1, amount = -200_000),
            SavingsDeposit(goalId = 2, amount = 9_000_000),
            SavingsDeposit(goalId = 3, amount = -100)
        )
        assertEquals(300_000L, SavingsMath.saved(1, deposits))
        assertEquals(0L, SavingsMath.saved(3, deposits))
    }

    @Test
    fun suggestedMonthlyDepositReachesTargetOnTime() {
        val now = at(2026, 1, 10)
        val goal = SavingsGoal(id = 1, name = "HP", targetAmount = 4_000_000, deadline = at(2026, 5, 10), remindRepeat = "MONTHLY")
        val p = SavingsMath.progress(goal, listOf(SavingsDeposit(goalId = 1, amount = 1_000_000)), now)
        assertEquals(1_000_000L, p.saved)
        assertEquals(3_000_000L, p.remaining)
        assertEquals(4, p.periodsLeft)
        assertEquals(750_000L, p.suggested)
        assertEquals(0.25f, p.fraction, 0.001f)
        assertFalse(p.reached)
    }

    @Test
    fun weeklySuggestionRoundsUp() {
        val now = at(2026, 1, 1)
        val goal = SavingsGoal(id = 1, name = "Sepatu", targetAmount = 1_000_000, deadline = at(2026, 1, 22), remindRepeat = "WEEKLY")
        val p = SavingsMath.progress(goal, emptyList(), now)
        assertEquals(3, p.periodsLeft)
        assertEquals(333_334L, p.suggested)
    }

    @Test
    fun reachedGoalHasNoSuggestionAndCapsFraction() {
        val goal = SavingsGoal(id = 1, name = "Liburan", targetAmount = 1_000)
        val p = SavingsMath.progress(goal, listOf(SavingsDeposit(goalId = 1, amount = 1_500)), at(2026, 1, 1))
        assertTrue(p.reached)
        assertNull(p.suggested)
        assertEquals(0L, p.remaining)
        assertEquals(1f, p.fraction, 0.0001f)
    }

    @Test
    fun manualSuggestionWinsAndOverdueIsFlagged() {
        val goal = SavingsGoal(id = 1, name = "Motor", targetAmount = 10_000_000, deadline = at(2026, 1, 1), remindAmount = 250_000)
        val p = SavingsMath.progress(goal, emptyList(), at(2026, 2, 1))
        assertTrue(p.overdue)
        assertEquals(250_000L, p.suggested)
    }

    @Test
    fun debtStatusAndTotals() {
        val now = at(2026, 3, 10)
        val owe = Debt(id = 1, direction = "OWE", person = "Budi", amount = 1_000_000, dueAt = at(2026, 3, 5))
        val lend = Debt(id = 2, direction = "LEND", person = "Sari", amount = 500_000, dueAt = at(2026, 3, 12))
        val paidOff = Debt(id = 3, direction = "LEND", person = "Andi", amount = 200_000)
        val payments = listOf(
            DebtPayment(debtId = 1, amount = 400_000),
            DebtPayment(debtId = 3, amount = 200_000)
        )
        val s1 = DebtMath.status(owe, payments, now)
        assertEquals(600_000L, s1.remaining)
        assertTrue(s1.overdue)
        assertEquals(-5, s1.daysLeft)
        val s2 = DebtMath.status(lend, payments, now)
        assertFalse(s2.overdue)
        assertEquals(2, s2.daysLeft)
        val s3 = DebtMath.status(paidOff, payments, now)
        assertTrue(s3.settled)
        assertNull(s3.daysLeft)

        val t = DebtMath.totals(listOf(s1, s2, s3))
        assertEquals(600_000L, t.owe)
        assertEquals(500_000L, t.lend)
        assertEquals(2, t.openCount)
        assertEquals(1, t.overdueCount)
        assertEquals(-100_000L, t.net)
    }

    @Test
    fun debtReminderIsNineInTheMorning() {
        val time = DebtMath.reminderTime(at(2026, 3, 5, 15), 1)!!
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        assertEquals(4, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        assertNull(DebtMath.reminderTime(0L, 1))
        assertNull(DebtMath.reminderTime(at(2026, 3, 5), -1))
    }
}
