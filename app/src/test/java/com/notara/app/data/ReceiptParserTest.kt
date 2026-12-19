package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ReceiptParserTest {

    private val now: Long = Calendar.getInstance().apply {
        clear(); set(2026, Calendar.DECEMBER, 19, 15, 0, 0)
    }.timeInMillis

    private fun dateOf(millis: Long): Triple<Int, Int, Int> {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun minimarketStyle() {
        val text = """
            INDOMARET
            JL. SUDIRMAN NO. 12 BANDUNG
            NPWP 01.337.994.6-092.000
            18.12.2026-19:42 2A01/KSR01/3211
            TEH BOTOL SOSRO 2 4.500 9.000
            ROTI TAWAR 1 16.500 16.500
            HARGA JUAL : 25.500
            TOTAL : 25,500
            TUNAI : 50,000
            KEMBALI : 24,500
            PPN : 2,527
        """.trimIndent()
        val r = ReceiptParser.parseText(text, now)
        assertEquals(25_500L, r.total)
        assertTrue(r.totalFromLabel)
        assertEquals("Indomaret", r.merchant)
        assertEquals("Belanja", r.category)
        assertEquals(Triple(2026, 12, 18), dateOf(r.dateMillis!!))
        val c = Calendar.getInstance().apply { timeInMillis = r.dateMillis!! }
        assertEquals(19, c.get(Calendar.HOUR_OF_DAY))
        assertEquals(42, c.get(Calendar.MINUTE))
    }

    @Test
    fun totalBelanjaBeatsSubtotalAndItems() {
        val text = """
            ALFAMART
            Sumber Alfaria Trijaya Tbk
            Total Item : 3
            Sub Total 61.900
            Diskon 5.000
            Total Belanja 56.900
            Tunai 100.000
            Kembalian 43.100
            Tgl. 17-12-2026 08:15:02
        """.trimIndent()
        val r = ReceiptParser.parseText(text, now)
        assertEquals(56_900L, r.total)
        assertEquals("Alfamart", r.merchant)
        assertEquals(Triple(2026, 12, 17), dateOf(r.dateMillis!!))
    }

    @Test
    fun restaurantWithDecimalsAndGrandTotal() {
        val text = """
            RM SEDERHANA BINTARO
            Jl. Bintaro Raya 5
            Meja 12
            Nasi Padang 2 Rp 50.000,00
            Es Teh 2 Rp 10.000,00
            Subtotal Rp 60.000,00
            PB1 10% Rp 6.000,00
            Grand Total Rp 66.000,00
            19 Des 2026 12:31
        """.trimIndent()
        val r = ReceiptParser.parseText(text, now)
        assertEquals(66_000L, r.total)
        assertEquals("Rm Sederhana Bintaro".lowercase(), r.merchant!!.lowercase())
        assertEquals("Makan & minum", r.category)
        assertEquals(Triple(2026, 12, 19), dateOf(r.dateMillis!!))
    }

    @Test
    fun amountOnNextLine() {
        val text = """
            Toko Bangunan Makmur
            TOTAL
            Rp 1.250.000
        """.trimIndent()
        val r = ReceiptParser.parseText(text, now)
        assertEquals(1_250_000L, r.total)
        assertEquals("Toko Bangunan Makmur", r.merchant)
    }

    @Test
    fun columnsJoinedByPosition() {
        // Label di kolom kiri dan angka di kolom kanan terbaca sebagai blok terpisah.
        val lines = listOf(
            ReceiptParser.OcrLine("KOPI KENANGAN", 10, 40, 100, 400),
            ReceiptParser.OcrLine("Subtotal", 200, 230, 20, 150),
            ReceiptParser.OcrLine("Total", 240, 270, 20, 120),
            ReceiptParser.OcrLine("Tunai", 280, 310, 20, 120),
            ReceiptParser.OcrLine("38.000", 202, 228, 400, 500),
            ReceiptParser.OcrLine("38.000", 241, 269, 400, 500),
            ReceiptParser.OcrLine("50.000", 281, 309, 400, 500)
        )
        val r = ReceiptParser.parse(lines, now)
        assertEquals(38_000L, r.total)
        assertEquals("Kopi Kenangan", r.merchant)
        assertEquals("Makan & minum", r.category)
    }

    @Test
    fun ocrLettersInsideDigits() {
        assertEquals(listOf(25_000L), ReceiptParser.amountsIn("TOTAL Rp25.OOO"))
        assertEquals(listOf(12_500L), ReceiptParser.amountsIn("Rp 12. 500"))
    }

    @Test
    fun amountsIgnoreDatesTimesPhonesAndPercent() {
        assertEquals(emptyList<Long>(), ReceiptParser.amountsIn("19/12/2026 14:35"))
        assertEquals(emptyList<Long>(), ReceiptParser.amountsIn("Telp 0812345678"))
        assertEquals(emptyList<Long>(), ReceiptParser.amountsIn("PPN 11%"))
        assertEquals(listOf(25_000L), ReceiptParser.amountsIn("25.000,00"))
        assertEquals(listOf(25_000L), ReceiptParser.amountsIn("25,000.00"))
        assertEquals(listOf(4_500L, 9_000L), ReceiptParser.amountsIn("2 x 4.500 9.000"))
    }

    @Test
    fun fallbackToLargestNonPaymentAmount() {
        val text = """
            Warung Bu Sri
            Nasi ayam 18.000
            Es jeruk 6.000
            24.000
            Bayar 50.000
        """.trimIndent()
        val r = ReceiptParser.parseText(text, now)
        assertEquals(24_000L, r.total)
        assertFalse(r.totalFromLabel)
    }

    @Test
    fun futureOrInvalidDatesIgnored() {
        assertNull(ReceiptParser.parseText("TOTAL 10.000\n31/02/2026", now).dateMillis)
        assertNull(ReceiptParser.parseText("TOTAL 10.000\n01/01/2031", now).dateMillis)
    }

    @Test
    fun todayWithoutTimeUsesNow() {
        val r = ReceiptParser.parseText("TOTAL 10.000\n2026-12-19", now)
        assertEquals(now, r.dateMillis)
    }

    @Test
    fun emptyText() {
        val r = ReceiptParser.parseText("", now)
        assertNull(r.total)
        assertNull(r.merchant)
    }
}
