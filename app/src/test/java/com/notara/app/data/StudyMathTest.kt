package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class StudyMathTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis

    @Test
    fun dayOfWeekStartsMonday() {
        assertEquals(1, StudyMath.dayOfWeek(at(2026, 12, 21))) // Senin
        assertEquals(6, StudyMath.dayOfWeek(at(2026, 12, 19))) // Sabtu
        assertEquals(7, StudyMath.dayOfWeek(at(2026, 12, 20))) // Minggu
        assertEquals(StudyMath.weekStart(at(2026, 12, 23, 10)), at(2026, 12, 21))
    }

    @Test
    fun todayStatesMarkNowAndNext() {
        val slots = listOf(
            ClassSlot(id = 1, subjectId = 1, dayOfWeek = 1, startMinute = 7 * 60, endMinute = 8 * 60),
            ClassSlot(id = 2, subjectId = 2, dayOfWeek = 1, startMinute = 8 * 60, endMinute = 9 * 60),
            ClassSlot(id = 3, subjectId = 3, dayOfWeek = 1, startMinute = 10 * 60, endMinute = 11 * 60),
            ClassSlot(id = 4, subjectId = 3, dayOfWeek = 1, startMinute = 12 * 60, endMinute = 13 * 60)
        )
        val states = StudyMath.todayStates(slots, 8 * 60 + 30).map { it.second }
        assertEquals(
            listOf(StudyMath.SlotState.DONE, StudyMath.SlotState.NOW, StudyMath.SlotState.NEXT, StudyMath.SlotState.LATER),
            states
        )
        assertEquals("07.05", StudyMath.clock(7 * 60 + 5))
    }

    @Test
    fun clashesOnlySameDayOverlap() {
        val a = ClassSlot(id = 1, subjectId = 1, dayOfWeek = 2, startMinute = 600, endMinute = 660)
        val b = ClassSlot(id = 2, subjectId = 1, dayOfWeek = 2, startMinute = 650, endMinute = 700)
        val c = ClassSlot(id = 3, subjectId = 1, dayOfWeek = 3, startMinute = 600, endMinute = 660)
        val d = ClassSlot(id = 4, subjectId = 1, dayOfWeek = 2, startMinute = 660, endMinute = 700)
        assertEquals(listOf(b), StudyMath.clashes(listOf(a, b, c, d), a))
        assertTrue(StudyMath.validSlot(420, 480))
        assertTrue(!StudyMath.validSlot(480, 480))
    }

    @Test
    fun tasksGroupedByDue() {
        val now = at(2026, 12, 19, 15)
        val tasks = listOf(
            SchoolTask(id = 1, title = "PR Mat", dueAt = at(2026, 12, 19, 10)),
            SchoolTask(id = 2, title = "Ringkasan", dueAt = at(2026, 12, 19, 21)),
            SchoolTask(id = 3, title = "Esai", dueAt = at(2026, 12, 20, 7)),
            SchoolTask(id = 4, title = "Proyek", dueAt = at(2026, 12, 24, 7)),
            SchoolTask(id = 5, title = "Laporan", dueAt = at(2027, 1, 10, 7)),
            SchoolTask(id = 6, title = "Baca bab 3"),
            SchoolTask(id = 7, title = "Selesai", dueAt = at(2026, 12, 18), done = true, doneAt = 5)
        )
        val groups = StudyMath.grouped(tasks, now).associate { it.first to it.second.map { t -> t.id } }
        assertEquals(listOf(1L), groups[StudyMath.TaskGroup.OVERDUE])
        assertEquals(listOf(2L), groups[StudyMath.TaskGroup.TODAY])
        assertEquals(listOf(3L), groups[StudyMath.TaskGroup.TOMORROW])
        assertEquals(listOf(4L), groups[StudyMath.TaskGroup.WEEK])
        assertEquals(listOf(5L), groups[StudyMath.TaskGroup.LATER])
        assertEquals(listOf(6L), groups[StudyMath.TaskGroup.NO_DUE])
        assertEquals(listOf(7L), groups[StudyMath.TaskGroup.DONE])
        assertEquals(listOf(1L, 2L, 3L), StudyMath.forToday(tasks, now).map { it.id })
    }

    @Test
    fun taskReminderTime() {
        val due = at(2026, 12, 20, 7)
        assertEquals(due - 60 * 60_000L, StudyMath.reminderTime(SchoolTask(title = "a", dueAt = due, remindBefore = 60)))
        assertNull(StudyMath.reminderTime(SchoolTask(title = "a", dueAt = due)))
        assertNull(StudyMath.reminderTime(SchoolTask(title = "a", remindBefore = 60)))
        assertNull(StudyMath.reminderTime(SchoolTask(title = "a", dueAt = due, remindBefore = 0, done = true)))
    }

    @Test
    fun focusMinutesAndStreak() {
        val today = at(2026, 12, 19)
        val sessions = listOf(
            FocusSession(id = 1, startedAt = at(2026, 12, 19, 9), plannedMinutes = 25, endedAt = 1, actualMinutes = 25, completed = true),
            FocusSession(id = 2, startedAt = at(2026, 12, 18, 9), plannedMinutes = 45, endedAt = 1, actualMinutes = 30, completed = true),
            FocusSession(id = 3, startedAt = at(2026, 12, 19, 13), plannedMinutes = 45, endedAt = 0)
        )
        assertEquals(25, StudyMath.focusMinutes(sessions, today, CalendarMath.addDays(today, 1)))
        assertEquals(2, StudyMath.focusStreak(sessions, CalendarMath.dayKey(today)))
    }
}
