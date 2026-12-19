package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class FinanceExtrasTest {

    private fun at(y: Int, m: Int, d: Int): Long = Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0, 0) }.timeInMillis

    private val txs = listOf(
        FinanceTx(id = 1, type = TxType.EXPENSE.name, amount = 800_000, category = "Makan & minum", occurredAt = at(2026, 12, 3)),
        FinanceTx(id = 2, type = TxType.EXPENSE.name, amount = 50_000, category = "makan & minum", occurredAt = at(2026, 12, 4)),
        FinanceTx(id = 3, type = TxType.EXPENSE.name, amount = 600_000, category = "Transportasi", occurredAt = at(2026, 12, 5)),
        FinanceTx(id = 4, type = TxType.EXPENSE.name, amount = 999_000, category = "Transportasi", occurredAt = at(2026, 11, 5)),
        FinanceTx(id = 5, type = TxType.EXPENSE.name, amount = 500_000, category = "Belanja", occurredAt = at(2026, 12, 6), pending = true),
        FinanceTx(id = 6, type = TxType.INCOME.name, amount = 5_000_000, category = "Gaji", occurredAt = at(2026, 12, 1))
    )

    @Test
    fun budgetLevels() {
        val budgets = listOf(
            Budget(id = 1, category = "Makan & minum", monthlyLimit = 1_000_000),
            Budget(id = 2, category = "Transportasi", monthlyLimit = 500_000),
            Budget(id = 3, category = "Belanja", monthlyLimit = 400_000)
        )
        val status = FinanceMath.budgetStatus(txs, budgets, FinanceMath.monthStart(at(2026, 12, 15)))
        val byCat = status.associateBy { it.budget.category }
        assertEquals(850_000L, byCat["Makan & minum"]!!.spent) // beda huruf tetap dihitung
        assertEquals(FinanceMath.BudgetLevel.WARNING, byCat["Makan & minum"]!!.level)
        assertEquals(FinanceMath.BudgetLevel.OVER, byCat["Transportasi"]!!.level)
        assertEquals(-100_000L, byCat["Transportasi"]!!.remaining)
        assertEquals(0L, byCat["Belanja"]!!.spent) // transaksi "perlu dicek" belum dihitung
        assertEquals(FinanceMath.BudgetLevel.OK, byCat["Belanja"]!!.level)
        assertEquals("Transportasi", status.first().budget.category) // paling parah dulu
    }

    @Test
    fun monthlyTotalsOldestFirst() {
        val totals = FinanceMath.monthlyTotals(txs, FinanceMath.monthStart(at(2026, 12, 1)), 3)
        assertEquals(3, totals.size)
        assertEquals(FinanceMath.monthStart(at(2026, 10, 1)), totals[0].monthStart)
        assertEquals(999_000L, totals[1].expense)
        assertEquals(1_450_000L, totals[2].expense)
        assertEquals(5_000_000L, totals[2].income)
    }
}
