package com.notara.app.data

import java.util.Calendar

/**
 * Perhitungan tanggal untuk kalender (murni, tanpa Android, dicek unit test).
 * Memakai java.util.Calendar agar jalan di minSdk 24 tanpa desugaring.
 */
object CalendarMath {

    const val DAY_MS = 24L * 60 * 60 * 1000

    /** Kunci hari yyyymmdd (zona waktu setempat). */
    fun dayKey(millis: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return dayKey(c)
    }

    fun dayKey(c: Calendar): Int =
        c.get(Calendar.YEAR) * 10_000 + (c.get(Calendar.MONTH) + 1) * 100 +
            c.get(Calendar.DAY_OF_MONTH)

    /** 00.00 pada hari yang memuat [millis]. */
    fun startOfDay(millis: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** Geser [days] hari kalender (aman terhadap perubahan jam musim panas). */
    fun addDays(millis: Long, days: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = millis
            add(Calendar.DAY_OF_YEAR, days)
        }.timeInMillis

    /** 00.00 tanggal 1 pada bulan [year]/[month] (month 0-11). */
    fun startOfMonth(year: Int, month: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, month, 1, 0, 0, 0)
        }.timeInMillis

    /** Tambah satu periode pengulangan. Mengembalikan false untuk NONE. */
    fun step(calendar: Calendar, repeat: RepeatType, times: Int = 1): Boolean {
        when (repeat) {
            RepeatType.DAILY -> calendar.add(Calendar.DAY_OF_YEAR, times)
            RepeatType.WEEKLY -> calendar.add(Calendar.WEEK_OF_YEAR, times)
            RepeatType.MONTHLY -> calendar.add(Calendar.MONTH, times)
            RepeatType.YEARLY -> calendar.add(Calendar.YEAR, times)
            RepeatType.NONE -> return false
        }
        return true
    }

    /**
     * Waktu mulai semua kemunculan acara yang beririsan dengan
     * [rangeStart, rangeEnd). Acara tanpa waktu selesai dianggap sesaat.
     * Kemunculan ke-n dihitung dari [start] langsung (bukan menumpuk)
     * agar tanggal 31 tidak bergeser permanen di bulan pendek.
     */
    fun occurrences(
        start: Long,
        durationMillis: Long,
        repeat: RepeatType,
        rangeStart: Long,
        rangeEnd: Long,
        maxCount: Int = 400
    ): List<Long> {
        val result = mutableListOf<Long>()
        fun overlaps(s: Long): Boolean {
            val e = s + durationMillis.coerceAtLeast(0L)
            return s < rangeEnd && (e > rangeStart || s >= rangeStart)
        }
        if (repeat == RepeatType.NONE) {
            if (overlaps(start)) result += start
            return result
        }
        if (start >= rangeEnd) return result
        // Lompat mendekati awal rentang agar tidak mengulang ribuan kali.
        var n = estimateSkip(start, repeat, rangeStart - durationMillis)
        var guard = 0
        while (guard++ < 5_000 && result.size < maxCount) {
            val c = Calendar.getInstance().apply { timeInMillis = start }
            step(c, repeat, n)
            val s = c.timeInMillis
            if (s >= rangeEnd) break
            if (overlaps(s)) result += s
            n++
        }
        return result
    }

    /** Perkiraan jumlah langkah (aman, dibulatkan ke bawah) sebelum [target]. */
    private fun estimateSkip(start: Long, repeat: RepeatType, target: Long): Int {
        if (target <= start) return 0
        val span = target - start
        val approx = when (repeat) {
            RepeatType.DAILY -> span / DAY_MS
            RepeatType.WEEKLY -> span / (7 * DAY_MS)
            RepeatType.MONTHLY -> span / (31 * DAY_MS)
            RepeatType.YEARLY -> span / (366 * DAY_MS)
            RepeatType.NONE -> 0
        }
        return (approx - 2).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }

    /** Kemunculan berikutnya yang mulai pada/sesudah [from]; null bila tidak ada. */
    fun nextOccurrence(start: Long, repeat: RepeatType, from: Long): Long? {
        if (start >= from) return start
        if (repeat == RepeatType.NONE) return null
        var n = estimateSkip(start, repeat, from)
        repeat(5_000) {
            val c = Calendar.getInstance().apply { timeInMillis = start }
            step(c, repeat, n)
            if (c.timeInMillis >= from) return c.timeInMillis
            n++
        }
        return null
    }

    /**
     * Waktu peringatan acara berikutnya yang masih di masa depan
     * (mulai kemunculan dikurangi [Event.alertMinutes]); null bila tidak ada.
     */
    fun nextAlertTime(event: Event, now: Long): Long? {
        if (event.alertMinutes < 0) return null
        val offset = event.alertMinutes * 60_000L
        val start = nextOccurrence(event.startAt, event.repeatType, now + offset) ?: return null
        return start - offset
    }

    /**
     * 42 hari (6 minggu) untuk grid bulan, mulai dari Senin (atau
     * [firstDayOfWeek]) pada minggu yang memuat tanggal 1.
     */
    fun monthGridDays(year: Int, month: Int, firstDayOfWeek: Int = Calendar.MONDAY): List<Long> {
        val c = Calendar.getInstance().apply {
            clear()
            set(year, month, 1, 0, 0, 0)
        }
        val shift = (c.get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + 7) % 7
        c.add(Calendar.DAY_OF_YEAR, -shift)
        return List(42) {
            val day = c.timeInMillis
            c.add(Calendar.DAY_OF_YEAR, 1)
            day
        }
    }

    /** 7 hari minggu yang memuat [millis], mulai Senin (atau [firstDayOfWeek]). */
    fun weekDays(millis: Long, firstDayOfWeek: Int = Calendar.MONDAY): List<Long> {
        val c = Calendar.getInstance().apply {
            timeInMillis = startOfDay(millis)
        }
        val shift = (c.get(Calendar.DAY_OF_WEEK) - firstDayOfWeek + 7) % 7
        c.add(Calendar.DAY_OF_YEAR, -shift)
        return List(7) {
            val day = c.timeInMillis
            c.add(Calendar.DAY_OF_YEAR, 1)
            day
        }
    }

    /** Selisih bulan dari (y1,m1) ke (y2,m2). */
    fun monthsBetween(y1: Int, m1: Int, y2: Int, m2: Int): Int = (y2 - y1) * 12 + (m2 - m1)
}
