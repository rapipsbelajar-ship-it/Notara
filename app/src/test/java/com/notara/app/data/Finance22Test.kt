package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class Finance22Test {
    private fun at(y: Int, m: Int, d: Int): Long = Calendar.getInstance().apply {
        clear(); set(y, m - 1, d, 10, 0)
    }.timeInMillis

    private val txs = listOf(
        FinanceTx(type = TxType.INCOME.name, amount = 1_000_000, wallet = "Bank", occurredAt = at(2026, 11, 3)),
        FinanceTx(type = TxType.EXPENSE.name, amount = 200_000, wallet = "Bank", occurredAt = at(2026, 11, 20)),
        FinanceTx(type = TxType.TRANSFER.name, amount = 300_000, wallet = "Bank", toWallet = "GoPay", occurredAt = at(2026, 12, 2)),
        FinanceTx(type = TxType.EXPENSE.name, amount = 50_000, wallet = "GoPay", occurredAt = at(2026, 12, 5)),
        FinanceTx(type = TxType.INCOME.name, amount = 500_000, wallet = "Tunai", occurredAt = at(2026, 12, 10)),
        FinanceTx(type = TxType.EXPENSE.name, amount = 999_999, wallet = "Tunai", occurredAt = at(2026, 12, 11), pending = true)
    )

    @Test
    fun breakdownAllWallets() {
        val dec = FinanceMath.monthStart(at(2026, 12, 1))
        val b = FinanceMath.breakdown(txs, dec, FinanceMath.addMonths(dec, 1))
        assertEquals(800_000, b.opening)
        assertEquals(500_000, b.income)
        assertEquals(50_000, b.expense) // transfer & pending tidak dihitung
        assertEquals(1_250_000, b.closing)
        assertEquals(FinanceMath.balance(txs), b.closing)
    }

    @Test
    fun breakdownPerWalletCountsTransfers() {
        val dec = FinanceMath.monthStart(at(2026, 12, 1))
        val end = FinanceMath.addMonths(dec, 1)
        val bank = FinanceMath.breakdown(txs, dec, end, "bank")
        assertEquals(800_000, bank.opening)
        assertEquals(0, bank.income)
        assertEquals(300_000, bank.expense)
        assertEquals(500_000, bank.closing)
        val gopay = FinanceMath.breakdown(txs, dec, end, "GoPay")
        assertEquals(0, gopay.opening)
        assertEquals(300_000, gopay.income)
        assertEquals(50_000, gopay.expense)
        // Saldo akhir per dompet sama dengan saldo per dompet.
        val balances = FinanceMath.walletBalances(txs).toMap()
        assertEquals(balances["Bank"], bank.closing)
        assertEquals(balances["GoPay"], gopay.closing)
    }

    @Test
    fun walletActivityIncludesIncomingTransfers() {
        val list = FinanceMath.walletActivity(txs, "GoPay")
        assertEquals(2, list.size)
        assertEquals(TxType.EXPENSE, list[0].txType)
        assertEquals(TxType.TRANSFER, list[1].txType)
        assertTrue(FinanceMath.walletActivity(txs, "Tunai").none { it.pending })
    }

    @Test
    fun periodRanges() {
        val dec = FinanceMath.monthStart(at(2026, 12, 15))
        val (q0, q1) = FinanceMath.periodRange(FinanceMath.Period.QUARTER, dec)
        assertEquals(FinanceMath.monthStart(at(2026, 10, 1)), q0)
        assertEquals(FinanceMath.monthStart(at(2027, 1, 1)), q1)
        val (y0, _) = FinanceMath.periodRange(FinanceMath.Period.YEAR, dec)
        assertEquals(FinanceMath.monthStart(at(2026, 1, 1)), y0)
        val (h0, _) = FinanceMath.periodRange(FinanceMath.Period.HALF, dec)
        assertEquals(FinanceMath.monthStart(at(2026, 7, 1)), h0)
    }

    @Test
    fun parseFrankfurter() {
        val json = """{"amount":1.0,"base":"USD","date":"2026-12-18","rates":{"EUR":0.92,"IDR":16400.0,"JPY":150.0,"MYR":4.4,"SGD":1.34}}"""
        val (rates, date) = RatesParser.parseFrankfurter(json)!!
        assertEquals("2026-12-18", date)
        assertEquals(16400.0, rates["USD"]!!, 0.001)
        assertEquals(16400.0 / 0.92, rates["EUR"]!!, 0.001)
        assertEquals(16400.0 / 150.0, rates["JPY"]!!, 0.001)
        assertNull(rates["SAR"])
        assertNull(RatesParser.parseFrankfurter("""{"rates":{"EUR":0.9}}"""))
        assertNull(RatesParser.parseFrankfurter("bukan json"))
    }

    @Test
    fun parseCurrencyApiWithMetals() {
        val json = """{"date":"2026-12-18","usd":{"idr":16400.0,"sar":3.75,"xau":0.00025,"xag":0.02,"eur":0.92}}"""
        val (rates, _) = RatesParser.parseCurrencyApi(json)!!
        assertEquals(16400.0 / 3.75, rates["SAR"]!!, 0.001)
        // 1 oz = 4000 USD -> per gram.
        assertEquals(16400.0 / 0.00025 / RatesParser.TROY_OUNCE_GRAMS, rates[RatesParser.GOLD_GRAM]!!, 0.01)
        assertNotNull(rates[RatesParser.SILVER_GRAM])
    }

    @Test
    fun mergePrefersEcbAndDropsNonsense() {
        val ecb = mapOf("USD" to 16400.0, "EUR" to 17800.0)
        val other = mapOf("USD" to 16500.0, "SAR" to 4370.0, RatesParser.GOLD_GRAM to 2_100_000.0, "JPY" to 99999.0)
        val m = RatesParser.merge(ecb, other)
        assertEquals(16400.0, m["USD"]!!, 0.001)
        assertEquals(4370.0, m["SAR"]!!, 0.001)
        assertEquals(2_100_000.0, m[RatesParser.GOLD_GRAM]!!, 0.001)
        assertNull(m["JPY"]) // tidak masuk akal, dibuang
        assertTrue(RatesParser.merge(null, null).isEmpty())
    }

    @Test
    fun snapshotRoundTripAndFormat() {
        val snap = RateSnapshot(mapOf("USD" to 16400.4, "JPY" to 108.25), "2026-12-18", 1234L, "ECB")
        val back = RateSnapshot.fromJson(snap.toJson())!!
        assertEquals(snap, back)
        assertNull(RateSnapshot.fromJson("{}"))
        assertNull(RateSnapshot.fromJson(null))
        assertEquals("Rp16.400", RatesParser.formatIdr(16400.4))
        assertEquals("Rp108,25", RatesParser.formatIdr(108.25))
    }
}
