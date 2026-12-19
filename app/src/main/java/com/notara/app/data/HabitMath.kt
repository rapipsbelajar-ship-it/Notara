package com.notara.app.data

import java.util.Calendar

/** v2.0: hitungan kebiasaan & mood (murni, dicek unit test). */
object HabitMath {

    /** Kalender pukul 00.00 untuk kunci hari yyyymmdd. */
    fun calendarOf(dayKey: Int): Calendar = Calendar.getInstance().apply {
        clear()
        set(dayKey / 10_000, (dayKey / 100) % 100 - 1, dayKey % 100, 0, 0, 0)
    }

    fun startOfDayKey(dayKey: Int): Long = calendarOf(dayKey).timeInMillis

    fun addDays(dayKey: Int, days: Int): Int {
        val c = calendarOf(dayKey)
        c.add(Calendar.DAY_OF_YEAR, days)
        return CalendarMath.dayKey(c)
    }

    /**
     * Hari beruntun sampai hari ini. Bila hari ini belum dicentang, beruntun
     * dihitung sampai kemarin (belum putus selama hari ini belum lewat).
     */
    fun streak(days: Set<Int>, todayKey: Int): Int {
        var day = if (todayKey in days) todayKey else addDays(todayKey, -1)
        var count = 0
        while (day in days && count < 100_000) {
            count++
            day = addDays(day, -1)
        }
        return count
    }

    /** Rekor beruntun terpanjang. */
    fun bestStreak(days: Set<Int>): Int {
        if (days.isEmpty()) return 0
        val sorted = days.sorted()
        var best = 1
        var run = 1
        for (i in 1 until sorted.size) {
            run = if (addDays(sorted[i - 1], 1) == sorted[i]) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    /** [count] kunci hari terakhir sampai [todayKey], yang paling lama dulu. */
    fun lastDays(todayKey: Int, count: Int): List<Int> =
        (count - 1 downTo 0).map { addDays(todayKey, -it) }

    /** Persentase hari tercentang dalam [count] hari terakhir (0..100). */
    fun completionPercent(days: Set<Int>, todayKey: Int, count: Int): Int {
        if (count <= 0) return 0
        val done = lastDays(todayKey, count).count { it in days }
        return (done * 100 + count / 2) / count
    }

    /** Mood [count] hari terakhir (0 = kosong), yang paling lama dulu. */
    fun moodWeek(entries: List<JournalEntry>, todayKey: Int, count: Int = 7): List<Pair<Int, Int>> {
        val byDay = entries.associate { it.dayKey to it.mood }
        return lastDays(todayKey, count).map { it to (byDay[it] ?: 0) }
    }

    /** Rata-rata mood yang terisi (null bila tidak ada). */
    fun averageMood(moods: List<Int>): Double? {
        val filled = moods.filter { it in 1..5 }
        return if (filled.isEmpty()) null else filled.average()
    }

    /** Hari beruntun menulis jurnal (entri dengan mood atau teks). */
    fun journalStreak(entries: List<JournalEntry>, todayKey: Int): Int =
        streak(entries.filter { it.mood > 0 || it.text.isNotBlank() }.map { it.dayKey }.toSet(), todayKey)
}
