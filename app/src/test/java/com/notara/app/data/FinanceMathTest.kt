package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FinanceMathTest {

    private val txs = listOf(
        FinanceTx(id = 1, type = TxType.INCOME.name, amount = 5_000_000, category = "Gaji", wallet = "Bank", occurredAt = 1_000),
        FinanceTx(id = 2, type = TxType.EXPENSE.name, amount = 25_000, category = "Makan & minum", wallet = "GoPay", occurredAt = 2_000),
        FinanceTx(id = 3, type = TxType.EXPENSE.name, amount = 75_000, category = "Makan & minum", wallet = "Tunai", occurredAt = 3_000),
        FinanceTx(id = 4, type = TxType.EXPENSE.name, amount = 200_000, category = "Tagihan", wallet = "Bank", occurredAt = 4_000),
        FinanceTx(id = 5, type = TxType.TRANSFER.name, amount = 300_000, category = "Top up", wallet = "Bank", toWallet = "GoPay", occurredAt = 5_000),
        // Belum dicek: tidak boleh dihitung.
        FinanceTx(id = 6, type = TxType.EXPENSE.name, amount = 999_999, wallet = "OVO", occurredAt = 6_000, pending = true)
    )

    @Test
    fun summaryExcludesTransferAndPending() {
        val s = FinanceMath.summary(txs, 0, 10_000)
        assertEquals(5_000_000L, s.income)
        assertEquals(300_000L, s.expense)
        assertEquals(4_700_000L, s.net)
        assertEquals(4_700_000L, FinanceMath.balance(txs))
    }

    @Test
    fun summaryRespectsRange() {
        val s = FinanceMath.summary(txs, 2_000, 4_000)
        assertEquals(0L, s.income)
        assertEquals(100_000L, s.expense)
    }

    @Test
    fun walletBalancesMoveTransfers() {
        val map = FinanceMath.walletBalances(txs).toMap()
        assertEquals(-75_000L, map["Tunai"])
        assertEquals(5_000_000L - 200_000L - 300_000L, map["Bank"])
        assertEquals(300_000L - 25_000L, map["GoPay"])
        assertEquals(null, map["OVO"])
        assertEquals(listOf("Tunai", "Bank", "GoPay"), FinanceMath.walletBalances(txs).map { it.first })
    }

    @Test
    fun categoryTotalsSorted() {
        val totals = FinanceMath.categoryTotals(txs, TxType.EXPENSE, 0, 10_000)
        assertEquals(listOf("Tagihan" to 200_000L, "Makan & minum" to 100_000L), totals)
    }

    @Test
    fun monthMath() {
        val start = FinanceMath.monthStart(System.currentTimeMillis())
        assertEquals(start, FinanceMath.monthStart(start + 1))
        val next = FinanceMath.addMonths(start, 1)
        assertEquals(start, FinanceMath.addMonths(next, -1))
        assertEquals(next, FinanceMath.monthStart(next + 5 * 86_400_000L))
    }

    @Test
    fun moneyFormat() {
        assertEquals("Rp25.000", Money.format(25_000))
        assertEquals("-Rp1.500.000", Money.format(-1_500_000))
        assertEquals("+Rp500", Money.format(500, withSign = true))
        assertEquals("Rp0", Money.format(0))
        assertEquals(25_000L, Money.parseInput("25.000"))
        assertEquals(null, Money.parseInput(""))
        assertEquals(0L, Money.parseInput("0"))
    }
}
