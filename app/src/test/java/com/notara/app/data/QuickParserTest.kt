package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class QuickParserTest {

    /** Sabtu, 19 Des 2026 pukul 14.00 (zona waktu mesin uji). */
    private val now = at(2026, Calendar.DECEMBER, 19, 14, 0)

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int): Long = Calendar.getInstance().apply {
        clear(); set(y, m, d, h, min, 0)
    }.timeInMillis

    private fun parse(text: String) = QuickParser.parse(text, now)

    @Test
    fun coffeeThisMorning() {
        val r = parse("kopi 25rb tadi pagi")
        assertEquals(QuickParser.Kind.EXPENSE, r.kind)
        assertEquals(25_000L, r.amount)
        assertEquals("Kopi", r.title)
        assertEquals("Makan & minum", r.category)
        assertEquals(at(2026, Calendar.DECEMBER, 19, 8, 0), r.at)
    }

    @Test
    fun meetingTomorrowAtThree() {
        val r = parse("rapat besok jam 3")
        assertEquals(QuickParser.Kind.EVENT, r.kind)
        assertEquals("Rapat", r.title)
        assertEquals(at(2026, Calendar.DECEMBER, 20, 15, 0), r.at)
        assertTrue(r.hasTime)
        assertFalse(r.allDay)
    }

    @Test
    fun remindRentOnFifth() {
        val r = parse("ingetin bayar kos tgl 5")
        assertEquals(QuickParser.Kind.REMINDER, r.kind)
        assertEquals("Bayar kos", r.title)
        assertEquals(at(2027, Calendar.JANUARY, 5, 9, 0), r.at)
        assertNull(r.amount)
    }

    @Test
    fun salaryIsIncome() {
        val r = parse("gaji 5jt")
        assertEquals(QuickParser.Kind.INCOME, r.kind)
        assertEquals(5_000_000L, r.amount)
        assertEquals("Gaji", r.category)
        assertEquals(now, r.at)
    }

    @Test
    fun amountFormats() {
        assertEquals(1_500_000L, parse("bensin 1,5jt").amount)
        assertEquals(1_500_000L, parse("bensin 1.5 juta").amount)
        assertEquals(25_000L, parse("Rp25.000 parkir").amount)
        assertEquals(35_000L, parse("makan 35k").amount)
        assertEquals(12_500L, parse("parkir 12500").amount)
        assertEquals(25_000L, parse("pulsa Rp 25.000,00").amount)
        assertEquals("Parkir", parse("Rp25.000 parkir").title)
    }

    @Test
    fun lunchYesterday() {
        val r = parse("makan siang 35k kemarin")
        assertEquals(QuickParser.Kind.EXPENSE, r.kind)
        assertEquals("Makan siang", r.title)
        assertEquals(at(2026, Calendar.DECEMBER, 18, 12, 0), r.at)
    }

    @Test
    fun relativeReminder() {
        val r = parse("ingatkan minum obat 30 menit lagi")
        assertEquals(QuickParser.Kind.REMINDER, r.kind)
        assertEquals("Minum obat", r.title)
        assertEquals(now + 30 * 60_000L, r.at)
    }

    @Test
    fun weekdayEvent() {
        val r = parse("ketemu dosen jumat jam 10")
        assertEquals(QuickParser.Kind.EVENT, r.kind)
        assertEquals("Ketemu dosen", r.title)
        assertEquals(at(2026, Calendar.DECEMBER, 25, 10, 0), r.at)
    }

    @Test
    fun monthlyEveningEvent() {
        val r = parse("arisan tiap bulan tgl 10 jam 7 malam")
        assertEquals(QuickParser.Kind.EVENT, r.kind)
        assertEquals(RepeatType.MONTHLY, r.repeat)
        assertEquals("Arisan", r.title)
        assertEquals(at(2027, Calendar.JANUARY, 10, 19, 0), r.at)
    }

    @Test
    fun clockTimeToday() {
        val r = parse("jam 15.30 meeting")
        assertEquals(QuickParser.Kind.EVENT, r.kind)
        assertEquals(at(2026, Calendar.DECEMBER, 19, 15, 30), r.at)
    }

    @Test
    fun passedTimeMovesToTomorrow() {
        val r = parse("ingetin telpon ibu jam 9")
        assertEquals(QuickParser.Kind.REMINDER, r.kind)
        assertEquals(at(2026, Calendar.DECEMBER, 20, 9, 0), r.at)
    }

    @Test
    fun dateWithMonth() {
        val r = parse("ultah dina 3 januari")
        assertEquals(QuickParser.Kind.EVENT, r.kind)
        assertTrue(r.allDay)
        assertEquals(at(2027, Calendar.JANUARY, 3, 9, 0), r.at)
    }

    @Test
    fun plainTextIsNote() {
        val r = parse("ide konten: review hp murah")
        assertEquals(QuickParser.Kind.NOTE, r.kind)
        assertNull(r.at)
        assertNull(r.amount)
    }

    @Test
    fun dailyReminder() {
        val r = parse("ingetin minum air tiap hari jam 8 pagi")
        assertEquals(QuickParser.Kind.REMINDER, r.kind)
        assertEquals(RepeatType.DAILY, r.repeat)
        assertEquals("Minum air", r.title)
        assertEquals(at(2026, Calendar.DECEMBER, 19, 8, 0), r.at)
    }

    @Test
    fun smallNumbersAreNotMoney() {
        val r = parse("rapat lantai 2 besok jam 1 siang")
        assertEquals(QuickParser.Kind.EVENT, r.kind)
        assertNull(r.amount)
        assertEquals(at(2026, Calendar.DECEMBER, 20, 13, 0), r.at)
    }
}
