package com.notara.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** v2.6: pengingat tanggal 29-31 tidak boleh bergeser permanen di bulan pendek. */
class ReminderRepeatTest {

    private val oldZone: TimeZone = TimeZone.getDefault()

    @Before fun zone() = TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
    @After fun restore() = TimeZone.setDefault(oldZone)

    private fun fmt() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    private fun at(s: String): Long = fmt().parse(s)!!.time
    private fun show(t: Long): String = fmt().format(Date(t))

    private fun reminder(start: String, repeat: RepeatType, anchor: String? = start) =
        Reminder(id = 1, title = "x", triggerAt = at(start), repeat = repeat.name, anchorAt = anchor?.let(::at) ?: 0L)

    /** Meniru penerima alarm: tiap bunyi menyimpan jadwal berikutnya ke database. */
    private fun fire(start: Reminder, times: Int): List<String> {
        var r = start
        return List(times) {
            r = ReminderRepeat.advance(r, r.triggerAt + 1_000L)!!
            show(r.triggerAt)
        }
    }

    @Test
    fun monthly31stReturnsTo31st() {
        assertEquals(
            listOf("2027-02-28 08:00", "2027-03-31 08:00", "2027-04-30 08:00", "2027-05-31 08:00"),
            fire(reminder("2027-01-31 08:00", RepeatType.MONTHLY), 4)
        )
    }

    @Test
    fun monthly29thAnd30thReturnAfterFebruary() {
        assertEquals(listOf("2027-02-28 08:00", "2027-03-30 08:00"), fire(reminder("2027-01-30 08:00", RepeatType.MONTHLY), 2))
        assertEquals(listOf("2027-02-28 08:00", "2027-03-29 08:00"), fire(reminder("2027-01-29 08:00", RepeatType.MONTHLY), 2))
        assertEquals(listOf("2028-02-29 08:00", "2028-03-31 08:00"), fire(reminder("2028-01-31 08:00", RepeatType.MONTHLY), 2))
    }

    @Test
    fun yearly29FebruaryReturnsInLeapYear() {
        assertEquals(
            listOf("2029-02-28 07:30", "2030-02-28 07:30", "2031-02-28 07:30", "2032-02-29 07:30"),
            fire(reminder("2028-02-29 07:30", RepeatType.YEARLY), 4)
        )
    }

    @Test
    fun oldRowWithoutAnchorUsesItsOwnTimeAndKeepsIt() {
        // Data 2.5 yang belum sempat bergeser jadi aman setelah bunyi pertama di 2.6.
        val old = reminder("2026-12-31 08:00", RepeatType.MONTHLY, anchor = null)
        assertEquals(
            listOf("2027-01-31 08:00", "2027-02-28 08:00", "2027-03-31 08:00"), fire(old, 3)
        )
        // Yang memang di tanggal 28 (atau sudah bergeser) tidak ditebak-tebak.
        val on28 = reminder("2027-02-28 08:00", RepeatType.MONTHLY, anchor = null)
        assertEquals(listOf("2027-03-28 08:00", "2027-04-28 08:00"), fire(on28, 2))
    }

    @Test
    fun missedForMonthsStillLandsOnOriginalDay() {
        val r = reminder("2027-01-31 08:00", RepeatType.MONTHLY)
        assertEquals("2027-07-31 08:00", show(ReminderRepeat.advance(r, at("2027-07-05 10:00"))!!.triggerAt))
    }

    @Test
    fun postponeMovesOnlyThisOccurrence() {
        val base = reminder("2027-01-31 23:50", RepeatType.MONTHLY, anchor = null)
        // Tunda 1 jam melewati tengah malam ke tanggal 1.
        val postponed = ReminderRepeat.anchored(base).copy(triggerAt = at("2027-02-01 00:50"))
        assertEquals("2027-02-01 00:50", show(ReminderRepeat.next(postponed, at("2027-01-31 23:51"))!!))
        assertEquals(listOf("2027-02-28 23:50", "2027-03-31 23:50"), fire(postponed, 2))
        val daily = ReminderRepeat.anchored(reminder("2027-01-10 07:00", RepeatType.DAILY)).copy(triggerAt = at("2027-01-10 07:10"))
        assertEquals(listOf("2027-01-11 07:00"), fire(daily, 1))
    }

    @Test
    fun editKeepsOriginalDayUnlessDateOrRepeatChanges() {
        val feb = reminder("2027-02-28 08:00", RepeatType.MONTHLY, anchor = "2027-01-31 08:00")
        fun edit(t: String, repeat: RepeatType = RepeatType.MONTHLY) = ReminderRepeat.anchorAfterEdit(feb, at(t), repeat)
        assertEquals("2027-01-31 08:00", show(edit("2027-02-28 08:00")))
        assertEquals("2027-01-31 21:15", show(edit("2027-02-28 21:15")))
        assertEquals("2027-03-15 08:00", show(edit("2027-03-15 08:00")))
        assertEquals("2027-02-28 08:00", show(edit("2027-02-28 08:00", RepeatType.YEARLY)))
        assertEquals(0L, edit("2027-02-28 08:00", RepeatType.NONE))
        assertEquals("2027-02-28 08:00", show(ReminderRepeat.anchorAfterEdit(null, at("2027-02-28 08:00"), RepeatType.MONTHLY)))
    }

    @Test
    fun oneTimeReminderHasNoNextAndNoAnchor() {
        val r = reminder("2027-01-31 08:00", RepeatType.NONE)
        assertNull(ReminderRepeat.next(r, at("2027-02-01 08:00")))
        assertNull(ReminderRepeat.advance(r, at("2027-02-01 08:00")))
        assertEquals(0L, ReminderRepeat.anchored(r).anchorAt)
    }

    @Test
    fun dailyAndWeeklyUnchanged() {
        assertEquals(listOf("2027-03-01 06:00", "2027-03-02 06:00"), fire(reminder("2027-02-28 06:00", RepeatType.DAILY), 2))
        assertEquals(listOf("2027-03-07 06:00", "2027-03-14 06:00"), fire(reminder("2027-02-28 06:00", RepeatType.WEEKLY), 2))
    }

    @Test
    fun calendarShowsOriginalDay() {
        val feb = reminder("2027-02-28 08:00", RepeatType.MONTHLY, anchor = "2027-01-31 08:00")
        assertEquals(
            listOf("2027-02-28 08:00", "2027-03-31 08:00", "2027-04-30 08:00"),
            ReminderRepeat.occurrences(feb, at("2027-01-01 00:00"), at("2027-05-01 00:00")).map(::show)
        )
        val once = reminder("2027-02-28 08:00", RepeatType.NONE)
        assertEquals(1, ReminderRepeat.occurrences(once, at("2027-01-01 00:00"), at("2028-01-01 00:00")).size)
    }

    @Test
    fun backupKeepsAnchorAndOldBackupStillReads() {
        val r = reminder("2027-02-28 08:00", RepeatType.MONTHLY, anchor = "2027-01-31 08:00")
        val back = Backup.fromJson(Backup.toJson(emptyList(), listOf(r), emptyList())).reminders.single()
        assertEquals(r.anchorAt, back.anchorAt)
        assertEquals(listOf("2027-03-31 08:00"), fire(back, 1))
        val old = Backup.fromJson("""{"app":"Notara","version":8,"notes":[],"reminders":[{"id":1,"title":"a","triggerAt":5,"repeat":"MONTHLY"}]}""")
        assertEquals(0L, old.reminders.single().anchorAt)
    }

    @Test
    fun noteOnlyForDaysThatShortMonthsLack() {
        assertNotNull(ReminderRepeat.shortMonthNote(at("2027-01-31 08:00"), RepeatType.MONTHLY))
        assertNotNull(ReminderRepeat.shortMonthNote(at("2028-02-29 08:00"), RepeatType.YEARLY))
        assertNull(ReminderRepeat.shortMonthNote(at("2027-01-28 08:00"), RepeatType.MONTHLY))
        assertNull(ReminderRepeat.shortMonthNote(at("2027-01-31 08:00"), RepeatType.WEEKLY))
    }
}
