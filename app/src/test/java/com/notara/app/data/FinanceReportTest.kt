package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class FinanceReportTest {

    private fun at(y: Int, m: Int, d: Int, h: Int = 10): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0, 0) }.timeInMillis

    private val txs = listOf(
        FinanceTx(id = 1, type = TxType.INCOME.name, amount = 5_000_000, category = "Gaji", wallet = "Bank", occurredAt = at(2026, 11, 28)),
        FinanceTx(id = 2, type = TxType.EXPENSE.name, amount = 25_500, category = "Belanja", wallet = "Tunai", note = "Indomaret & <teman>", occurredAt = at(2026, 12, 2)),
        FinanceTx(id = 3, type = TxType.EXPENSE.name, amount = 74_500, category = "Makan & minum", wallet = "GoPay", occurredAt = at(2026, 12, 5)),
        FinanceTx(id = 4, type = TxType.INCOME.name, amount = 200_000, category = "Bonus", wallet = "Bank", occurredAt = at(2026, 12, 10)),
        FinanceTx(id = 5, type = TxType.TRANSFER.name, amount = 100_000, category = "Top up", wallet = "Bank", toWallet = "GoPay", occurredAt = at(2026, 12, 11)),
        FinanceTx(id = 6, type = TxType.EXPENSE.name, amount = 9_999, category = "Belanja", wallet = "OVO", occurredAt = at(2026, 12, 12), pending = true),
        FinanceTx(id = 7, type = TxType.EXPENSE.name, amount = 50_000, category = "Belanja", wallet = "Tunai", occurredAt = at(2027, 1, 1))
    )

    @Test
    fun buildCountsOnlyConfirmedInMonth() {
        val budgets = listOf(Budget(id = 1, category = "Belanja", monthlyLimit = 100_000))
        val r = FinanceReport.build(txs, budgets, at(2026, 12, 15))
        assertEquals(200_000L, r.income)
        assertEquals(100_000L, r.expense)
        assertEquals(100_000L, r.net)
        assertEquals(100_000L, r.transfers)
        assertEquals(1, r.pendingCount)
        assertEquals(listOf(2L, 3L, 4L, 5L), r.transactions.map { it.id })
        // Saldo akhir Desember: 5.000.000 + 200.000 - 100.000 (transfer tidak mengubah saldo total).
        assertEquals(5_100_000L, r.balanceAtEnd)
        assertEquals(listOf("Makan & minum" to 74_500L, "Belanja" to 25_500L), r.expenseByCategory)
        assertEquals(1, r.budgets.size)
        assertEquals(25_500L, r.budgets[0].spent)
        assertEquals(74_500L, r.budgets[0].remaining)
    }

    @Test
    fun fileNameUsesYearMonth() {
        assertEquals("Notara-laporan-2026-12.xlsx", FinanceReport.fileName(at(2026, 12, 1), "xlsx"))
    }

    @Test
    fun xlsxIsValidZipWithWellFormedXml() {
        val r = FinanceReport.build(txs, emptyList(), at(2026, 12, 1))
        val bytes = ByteArrayOutputStream().also { FinanceReport.writeXlsx(r, it) }.toByteArray()
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                entries[e.name] = zip.readBytes().toString(Charsets.UTF_8)
            }
        }
        listOf(
            "[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels",
            "xl/styles.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml", "docProps/core.xml"
        ).forEach { assertTrue("ada $it", entries.containsKey(it)) }
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        entries.forEach { (name, xml) ->
            factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
            assertTrue("$name diawali deklarasi XML", xml.startsWith("<?xml"))
        }
        val tx = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(tx.contains("Indomaret &amp; &lt;teman&gt;"))
        assertTrue(tx.contains("<v>25500</v>"))
        assertTrue(tx.contains("Bank → GoPay"))
        // 4 transaksi + kepala + total
        assertEquals(6, Regex("<row ").findAll(tx).count())
    }

    @Test
    fun columnNames() {
        assertEquals("A", Xlsx.columnName(0))
        assertEquals("Z", Xlsx.columnName(25))
        assertEquals("AA", Xlsx.columnName(26))
        assertEquals("AZ", Xlsx.columnName(51))
    }

    @Test
    fun excelSerialDate() {
        val utc = TimeZone.getTimeZone("UTC")
        // 1 Januari 2026 00.00 UTC = 46023
        val millis = Calendar.getInstance(utc).apply { clear(); set(2026, 0, 1, 0, 0, 0) }.timeInMillis
        assertEquals("46023.000000", Xlsx.excelSerial(millis, utc))
        val jakarta = TimeZone.getTimeZone("Asia/Jakarta")
        // 31 Des 2025 17.00 UTC = 1 Jan 2026 00.00 WIB
        assertEquals("46023.000000", Xlsx.excelSerial(millis - 7 * 3_600_000L, jakarta))
    }

    @Test
    fun escapeDropsControlCharacters() {
        assertEquals("a&amp;b", Xlsx.escape("a&b\u0001"))
    }
}
