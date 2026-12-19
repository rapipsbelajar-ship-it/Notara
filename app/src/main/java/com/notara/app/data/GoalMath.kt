package com.notara.app.data

import java.util.Calendar

/**
 * v1.9: hitungan target tabungan (logika murni, diuji di SavingsMathTest).
 */
object SavingsMath {

    data class Progress(
        val goal: SavingsGoal,
        /** Jumlah terkumpul (setoran dikurangi pengambilan, tidak pernah di bawah 0). */
        val saved: Long,
        /** Kekurangan menuju target (0 bila sudah tercapai). */
        val remaining: Long,
        /** 0..1 untuk bilah progres. */
        val fraction: Float,
        val reached: Boolean,
        /** Saran setoran per periode pengingat agar target tercapai tepat waktu; null bila tidak bisa dihitung. */
        val suggested: Long?,
        /** Periode saran setoran (bulan/minggu/hari), mengikuti pengulangan pengingat. */
        val suggestedPer: RepeatType,
        /** Sisa periode sampai tenggat (0 bila tanpa tenggat / sudah lewat). */
        val periodsLeft: Int,
        val overdue: Boolean
    )

    fun saved(goalId: Long, deposits: List<SavingsDeposit>): Long =
        deposits.filter { it.goalId == goalId }.sumOf { it.amount }.coerceAtLeast(0L)

    fun progress(goal: SavingsGoal, deposits: List<SavingsDeposit>, now: Long): Progress {
        val saved = saved(goal.id, deposits)
        val target = goal.targetAmount.coerceAtLeast(0L)
        val remaining = (target - saved).coerceAtLeast(0L)
        val reached = target > 0 && saved >= target
        val fraction = if (target <= 0L) 0f else (saved.toDouble() / target).toFloat().coerceIn(0f, 1f)
        val per = when (goal.remindRepeatType) {
            RepeatType.DAILY -> RepeatType.DAILY
            RepeatType.WEEKLY -> RepeatType.WEEKLY
            else -> RepeatType.MONTHLY
        }
        val overdue = goal.deadline > 0L && goal.deadline < now && !reached
        val periods = if (goal.deadline > now) periodsBetween(now, goal.deadline, per) else 0
        val suggested = when {
            reached -> null
            goal.remindAmount > 0L -> goal.remindAmount
            periods > 0 -> ceilDiv(remaining, periods.toLong())
            else -> null
        }
        return Progress(goal, saved, remaining, fraction, reached, suggested, per, periods, overdue)
    }

    /**
     * Banyaknya kesempatan setor dari [from] sampai [to] (dibulatkan ke atas, minimal 1)
     * untuk periode [per]. Mis. 1 Jan -> 15 Mar dengan periode bulanan = 3 kali.
     */
    fun periodsBetween(from: Long, to: Long, per: RepeatType): Int {
        if (to <= from) return 0
        val dayMs = 24L * 60 * 60 * 1000
        val days = ((to - from + dayMs - 1) / dayMs).toInt()
        return when (per) {
            RepeatType.DAILY -> days.coerceAtLeast(1)
            RepeatType.WEEKLY -> ((days + 6) / 7).coerceAtLeast(1)
            else -> {
                val a = Calendar.getInstance().apply { timeInMillis = from }
                val b = Calendar.getInstance().apply { timeInMillis = to }
                var months = (b.get(Calendar.YEAR) - a.get(Calendar.YEAR)) * 12 +
                    (b.get(Calendar.MONTH) - a.get(Calendar.MONTH))
                if (b.get(Calendar.DAY_OF_MONTH) > a.get(Calendar.DAY_OF_MONTH)) months += 1
                months.coerceAtLeast(1)
            }
        }
    }

    private fun ceilDiv(a: Long, b: Long): Long = if (b <= 0L) a else (a + b - 1) / b

    /** Ringkasan semua target aktif: (terkumpul, total target). */
    fun totals(items: List<Progress>): Pair<Long, Long> =
        items.filter { !it.goal.archived }.let { list -> list.sumOf { it.saved } to list.sumOf { it.goal.targetAmount } }
}

/**
 * v1.9: hitungan utang piutang (logika murni, diuji di DebtMathTest).
 */
object DebtMath {

    data class Status(
        val debt: Debt,
        val paid: Long,
        val remaining: Long,
        val fraction: Float,
        val settled: Boolean,
        val overdue: Boolean,
        /** Hari menuju jatuh tempo (negatif = lewat); null bila tanpa jatuh tempo. */
        val daysLeft: Int?
    )

    fun paid(debtId: Long, payments: List<DebtPayment>): Long =
        payments.filter { it.debtId == debtId }.sumOf { it.amount }.coerceAtLeast(0L)

    fun status(debt: Debt, payments: List<DebtPayment>, now: Long): Status {
        val paid = paid(debt.id, payments)
        val remaining = (debt.amount - paid).coerceAtLeast(0L)
        val settled = debt.isSettled || (debt.amount > 0L && remaining == 0L)
        val fraction = if (debt.amount <= 0L) 0f else (paid.toDouble() / debt.amount).toFloat().coerceIn(0f, 1f)
        val daysLeft = if (debt.dueAt > 0L) {
            val dayMs = 24L * 60 * 60 * 1000
            ((CalendarMath.startOfDay(debt.dueAt) - CalendarMath.startOfDay(now)) / dayMs).toInt()
        } else null
        val overdue = !settled && daysLeft != null && daysLeft < 0
        return Status(debt, paid, remaining, fraction, settled, overdue, daysLeft)
    }

    data class Totals(
        /** Sisa utang saya ke orang lain (belum lunas). */
        val owe: Long,
        /** Sisa piutang (orang lain berutang ke saya). */
        val lend: Long,
        val openCount: Int,
        val overdueCount: Int
    ) {
        /** Positif = lebih banyak piutang daripada utang. */
        val net: Long get() = lend - owe
    }

    fun totals(items: List<Status>): Totals {
        val open = items.filter { !it.settled }
        return Totals(
            owe = open.filter { it.debt.directionType == DebtDirection.OWE }.sumOf { it.remaining },
            lend = open.filter { it.debt.directionType == DebtDirection.LEND }.sumOf { it.remaining },
            openCount = open.size,
            overdueCount = open.count { it.overdue }
        )
    }

    /**
     * Waktu pengingat jatuh tempo: [daysBefore] hari sebelum [dueAt], jam 09.00.
     * Null bila tanpa jatuh tempo / tanpa pengingat.
     */
    fun reminderTime(dueAt: Long, daysBefore: Int): Long? {
        if (dueAt <= 0L || daysBefore < 0) return null
        val cal = Calendar.getInstance().apply {
            timeInMillis = dueAt
            add(Calendar.DAY_OF_YEAR, -daysBefore)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
