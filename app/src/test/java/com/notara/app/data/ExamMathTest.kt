package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ExamMathTest {
    private fun at(d: Int, h: Int = 8, m: Int = 12) = Calendar.getInstance().apply { clear(); set(2026, m - 1, d, h, 0) }.timeInMillis
    private fun days(list: List<Long>) = list.map { Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.DAY_OF_MONTH) }

    @Test
    fun topicsAreSpreadEvenlyWithAReviewDay() {
        // 7 Des (Senin) sampai ujian 14 Des: 7 hari belajar, yang terakhir mengulang.
        val s = ExamMath.split(6, at(7), at(14), Exam.ALL_DAYS)
        assertEquals(listOf(7, 8, 9, 10, 11, 12), days(s.days)); assertEquals(listOf(13), days(listOf(s.review!!)))
        val many = ExamMath.split(12, at(7), at(14), Exam.ALL_DAYS)
        assertEquals(listOf(7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12), days(many.days))
        val few = ExamMath.split(2, at(7), at(14), Exam.ALL_DAYS)
        assertEquals(listOf(7, 10), days(few.days))
    }

    @Test
    fun noDayIsEverOverloadedMoreThanOneExtra() {
        for (n in 1..40) for (exam in 8..30) {
            val s = ExamMath.split(n, at(7), at(exam), Exam.ALL_DAYS)
            assertEquals(n, s.days.size); assertEquals("urut", s.days.sorted(), s.days)
            val load = s.days.groupingBy { it }.eachCount().values
            assertTrue("$n materi, ujian $exam: $load", load.max() - load.min() <= 1)
            assertTrue(s.days.all { it < CalendarMath.startOfDay(at(exam)) }); assertTrue(s.review == null || s.review!! >= s.days.last())
        }
    }

    @Test
    fun chosenDaysOnly() {
        // Senin, Rabu, Jumat.
        val s = ExamMath.split(4, at(7), at(19), 0b0010101)
        assertEquals(listOf(7, 9, 11, 14), days(s.days).distinct().let { days(s.days) }); assertEquals(listOf(18), days(listOf(s.review!!)))
        // Hanya hari Minggu, tapi ujiannya Sabtu: semua hari dipakai daripada tidak ada.
        assertEquals(listOf(8, 10), days(ExamMath.split(2, at(8), at(12), 0b1000000).days))
    }

    @Test
    fun examTomorrowOrToday() {
        val besok = ExamMath.split(3, at(7), at(8), Exam.ALL_DAYS)
        assertEquals(listOf(7, 7, 7), days(besok.days)); assertNull(besok.review)
        val ini = ExamMath.split(3, at(7, 6), at(7, 9), Exam.ALL_DAYS)
        assertEquals(listOf(7, 7, 7), days(ini.days))
        // Sudah jam 22: materi mulai besok, kecuali ujiannya besok.
        assertEquals(8, days(ExamMath.split(1, at(7, 22), at(10), Exam.ALL_DAYS).days).first())
        assertEquals(1, ExamMath.split(1, at(7, 22), at(8), Exam.ALL_DAYS).days.size)
    }

    @Test
    fun countdownCountsCalendarDays() {
        assertEquals(1, ExamMath.daysLeft(at(8, 7), at(7, 23))); assertEquals("besok", ExamMath.countdown(at(8, 7), at(7, 23)))
        assertEquals("hari ini", ExamMath.countdown(at(7, 10), at(7, 6))); assertEquals("hari ini, sudah mulai", ExamMath.countdown(at(7, 6), at(7, 10)))
        assertEquals("12 hari lagi", ExamMath.countdown(at(19), at(7))); assertEquals("sudah lewat", ExamMath.countdown(at(3), at(7)))
    }

    @Test
    fun pastedTopicsAreCleaned() {
        assertEquals(listOf("Sel", "Jaringan", "Sistem gerak", "3 hukum Newton"), ExamMath.topics("1. Sel\n- Jaringan\n\n  • Sistem gerak ; Sel\n3 hukum Newton"))
        assertEquals(ExamMath.MAX_TOPICS, ExamMath.topics((1..200).joinToString("\n") { "Bab $it" }).size)
    }

    @Test
    fun behindIsUnfinishedAndPast() {
        val t = SchoolTask(id = 1, title = "a", dueAt = at(5))
        assertEquals(listOf(t), ExamMath.behind(listOf(t, t.copy(id = 2, done = true), t.copy(id = 3, dueAt = at(9)), t.copy(id = 4, dueAt = 0)), at(7)))
        assertNotNull(ExamMath.dueAt(at(5)))
    }
}
