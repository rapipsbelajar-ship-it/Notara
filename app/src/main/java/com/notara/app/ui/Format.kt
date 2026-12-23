package com.notara.app.ui

import com.notara.app.data.CalendarMath
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Format tanggal/waktu berbahasa Indonesia yang dipakai seluruh UI. */
object Fmt {
    val locale: Locale = Locale("id", "ID")

    /**
     * v1.9: format tanggal dipakai ulang per thread (dulu dibuat baru setiap baris
     * daftar disusun). Zona waktu disetel ulang tiap kali agar ikut bila HP pindah zona.
     */
    private val cache = object : ThreadLocal<HashMap<String, SimpleDateFormat>>() {
        override fun initialValue() = HashMap<String, SimpleDateFormat>()
    }

    private fun fmt(pattern: String, millis: Long): String {
        val map = cache.get()!!
        val f = map.getOrPut(pattern) { SimpleDateFormat(pattern, locale) }
        f.timeZone = java.util.TimeZone.getDefault()
        return f.format(Date(millis))
    }

    fun time(millis: Long): String = fmt("HH.mm", millis)
    fun dayMonth(millis: Long): String = fmt("d MMM", millis)
    fun dayMonthLong(millis: Long): String = fmt("d MMMM", millis)
    fun fullDate(millis: Long): String = fmt("EEEE, d MMMM yyyy", millis)
    fun mediumDate(millis: Long): String = fmt("EEE, d MMM yyyy", millis)
    fun date(millis: Long): String = fmt("d MMMM yyyy", millis)
    /** 1234 menjadi "1.234". */
    fun count(n: Int): String = java.text.NumberFormat.getIntegerInstance(locale).format(n)
    fun monthYear(millis: Long): String = fmt("MMMM yyyy", millis)
    fun monthName(millis: Long): String = fmt("MMMM", millis)
    fun monthShort(millis: Long): String = fmt("MMM", millis)
    fun weekdayShort(millis: Long): String = fmt("EEE", millis)
    fun weekdayLong(millis: Long): String = fmt("EEEE", millis)

    fun isSameDay(a: Long, b: Long): Boolean = CalendarMath.dayKey(a) == CalendarMath.dayKey(b)
    fun isToday(millis: Long): Boolean = isSameDay(millis, System.currentTimeMillis())
    fun isTomorrow(millis: Long): Boolean =
        isSameDay(millis, CalendarMath.addDays(System.currentTimeMillis(), 1))
    fun isYesterday(millis: Long): Boolean =
        isSameDay(millis, CalendarMath.addDays(System.currentTimeMillis(), -1))

    /** "Hari ini", "Besok", "Kemarin", atau "Sen, 3 Feb". */
    fun relativeDay(millis: Long): String = when {
        isToday(millis) -> "Hari ini"
        isTomorrow(millis) -> "Besok"
        isYesterday(millis) -> "Kemarin"
        else -> fmt("EEE, d MMM", millis)
    }

    /** Label waktu ringkas pengingat, mis. "Hari ini · 19.00". */
    fun reminderTime(millis: Long): String = "${relativeDay(millis)} · ${time(millis)}"

    /** Tanggal singkat catatan ala Catatan iOS: jam (hari ini), "Kemarin", nama hari, atau tanggal. */
    fun noteDate(millis: Long): String {
        val now = System.currentTimeMillis()
        return when {
            isToday(millis) -> time(millis)
            isYesterday(millis) -> "Kemarin"
            now - millis < 6 * CalendarMath.DAY_MS -> weekdayLong(millis)
            else -> fmt("d/M/yy", millis)
        }
    }

    /** Kelompok tanggal catatan: Hari ini, Kemarin, 7 hari terakhir, 30 hari terakhir, bulan. */
    fun noteGroup(millis: Long): String {
        val today = CalendarMath.startOfDay(System.currentTimeMillis())
        return when {
            millis >= today -> "Hari ini"
            millis >= CalendarMath.addDays(today, -1) -> "Kemarin"
            millis >= CalendarMath.addDays(today, -7) -> "7 hari terakhir"
            millis >= CalendarMath.addDays(today, -30) -> "30 hari terakhir"
            else -> {
                val c = Calendar.getInstance().apply { timeInMillis = millis }
                val year = Calendar.getInstance().get(Calendar.YEAR)
                if (c.get(Calendar.YEAR) == year) monthName(millis).replaceFirstChar { it.uppercase() }
                else c.get(Calendar.YEAR).toString()
            }
        }
    }

    fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 4..10 -> "Selamat pagi"
        in 11..14 -> "Selamat siang"
        in 15..18 -> "Selamat sore"
        else -> "Selamat malam"
    }

    /** Label durasi peringatan acara. */
    fun alertLabel(minutes: Int): String = when {
        minutes < 0 -> "Tidak ada"
        minutes == 0 -> "Saat acara dimulai"
        minutes < 60 -> "$minutes menit sebelumnya"
        minutes == 60 -> "1 jam sebelumnya"
        minutes < 1440 -> "${minutes / 60} jam sebelumnya"
        minutes == 1440 -> "1 hari sebelumnya"
        else -> "${minutes / 1440} hari sebelumnya"
    }

    fun capitalized(text: String): String = text.replaceFirstChar { it.titlecase(locale) }
}

/** Tetap tersedia untuk kode lama (widget/pemanggil lain). */
internal fun reminderTimeLabel(triggerAt: Long): String = Fmt.reminderTime(triggerAt)
