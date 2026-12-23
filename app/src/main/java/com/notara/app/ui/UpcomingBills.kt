package com.notara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.notara.app.data.CalendarMath
import com.notara.app.data.DebtDirection
import com.notara.app.data.DebtMath
import com.notara.app.data.TxType

/** Tagihan/jatuh tempo yang ditampilkan di beranda. */
data class UpcomingBill(val title: String, val amount: Long, val dueAt: Long, val daysLeft: Int, val isDebt: Boolean) {
    val whenLabel: String
        get() = when {
            daysLeft < 0 -> "Lewat ${-daysLeft} hari · ${Fmt.dayMonth(dueAt)}"
            daysLeft == 0 -> "Hari ini"
            daysLeft == 1 -> "Besok"
            else -> "$daysLeft hari lagi · ${Fmt.dayMonth(dueAt)}"
        }
}

fun upcomingBills(
    recurring: List<com.notara.app.data.RecurringTx>,
    debts: List<com.notara.app.data.Debt>,
    payments: List<com.notara.app.data.DebtPayment>,
    dayStart: Long,
    horizonDays: Int = 14
): List<UpcomingBill> {
    val dayMs = CalendarMath.DAY_MS
    fun daysBetween(t: Long) = ((CalendarMath.startOfDay(t) - dayStart) / dayMs).toInt()
    val out = mutableListOf<UpcomingBill>()
    recurring.filter { it.enabled && it.txType == TxType.EXPENSE }.forEach { r ->
        val d = daysBetween(r.nextDueAt)
        if (d <= horizonDays) out += UpcomingBill(r.name.ifBlank { r.category }, r.amount, r.nextDueAt, d, false)
    }
    debts.filter { it.directionType == DebtDirection.OWE && it.dueAt > 0L }.forEach { debt ->
        val s = DebtMath.status(debt, payments, dayStart)
        if (!s.settled) {
            val d = daysBetween(debt.dueAt)
            if (d <= horizonDays) out += UpcomingBill("Utang ke ${debt.person}", s.remaining, debt.dueAt, d, true)
        }
    }
    return out.sortedBy { it.dueAt }
}
