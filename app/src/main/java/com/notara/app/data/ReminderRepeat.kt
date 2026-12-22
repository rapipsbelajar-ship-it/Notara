package com.notara.app.data

import java.util.Calendar

/**
 * v2.6: jadwal pengingat berulang (murni, diuji unit test).
 *
 * Dulu bunyi berikutnya dihitung dari bunyi terakhir, jadi pengingat tanggal 31 menjadi
 * 28 di Februari lalu menetap di 28. Sekarang tiap pengingat berulang menyimpan titik awal
 * ([Reminder.anchorAt]) dan bunyi ke-n selalu dihitung dari sana: bulan pendek memakai hari
 * terakhirnya, bulan berikutnya kembali ke tanggal semula.
 */
object ReminderRepeat {

    /** Titik awal pengulangan. Baris lama (0) memakai waktu bunyinya sendiri. */
    fun anchorOf(reminder: Reminder): Long =
        if (reminder.anchorAt > 0L) reminder.anchorAt else reminder.triggerAt

    /** Pastikan pengingat berulang punya titik awal; pengingat sekali tidak memakainya. */
    fun anchored(reminder: Reminder): Reminder = when {
        reminder.repeatType == RepeatType.NONE -> if (reminder.anchorAt == 0L) reminder else reminder.copy(anchorAt = 0L)
        reminder.anchorAt > 0L -> reminder
        else -> reminder.copy(anchorAt = reminder.triggerAt)
    }

    /**
     * Waktu bunyi berikutnya sesudah [fromMillis]. Waktu bunyi yang tersimpan dan masih di
     * depan (termasuk hasil Tunda) dipakai apa adanya. Null bila pengingat sekali sudah lewat.
     */
    fun next(reminder: Reminder, fromMillis: Long): Long? {
        if (reminder.triggerAt > fromMillis) return reminder.triggerAt
        return RecurringMath.nextAfter(anchorOf(reminder), reminder.repeatType, fromMillis)
            ?.takeIf { reminder.repeatType != RepeatType.NONE }
    }

    /** Pengingat yang sudah dimajukan ke bunyi berikutnya (titik awal ikut tersimpan), atau null. */
    fun advance(reminder: Reminder, fromMillis: Long): Reminder? =
        next(reminder, fromMillis)?.let { anchored(reminder).copy(triggerAt = it) }

    /**
     * Titik awal setelah diedit. Tanggal dan pengulangan tidak diubah: tanggal semula
     * dipertahankan (hanya jamnya yang ikut). Selain itu mulai dari waktu yang baru dipilih.
     */
    fun anchorAfterEdit(before: Reminder?, triggerAt: Long, repeat: RepeatType): Long {
        if (repeat == RepeatType.NONE) return 0L
        if (before == null || before.repeatType != repeat || before.anchorAt <= 0L) return triggerAt
        if (before.triggerAt == triggerAt) return before.anchorAt
        if (CalendarMath.dayKey(before.triggerAt) != CalendarMath.dayKey(triggerAt)) return triggerAt
        val time = Calendar.getInstance().apply { timeInMillis = triggerAt }
        return Calendar.getInstance().apply {
            timeInMillis = before.anchorAt
            set(Calendar.HOUR_OF_DAY, time.get(Calendar.HOUR_OF_DAY))
            set(Calendar.MINUTE, time.get(Calendar.MINUTE))
            set(Calendar.SECOND, time.get(Calendar.SECOND))
            set(Calendar.MILLISECOND, time.get(Calendar.MILLISECOND))
        }.timeInMillis
    }

    /** Semua bunyi mulai dari [Reminder.triggerAt] di dalam [rangeStart, rangeEnd), untuk kalender. */
    fun occurrences(reminder: Reminder, rangeStart: Long, rangeEnd: Long): List<Long> {
        val first = reminder.triggerAt
        val later = if (reminder.repeatType == RepeatType.NONE) emptyList() else
            CalendarMath.occurrences(anchorOf(reminder), 0L, reminder.repeatType, maxOf(rangeStart, first + 1), rangeEnd)
        return if (first in rangeStart until rangeEnd) listOf(first) + later else later
    }

    /**
     * Penjelasan untuk pengingat bulanan/tahunan yang tanggalnya tidak ada di semua bulan
     * (29, 30, 31), atau null bila tidak perlu.
     */
    fun shortMonthNote(anchorAt: Long, repeat: RepeatType): String? {
        if (anchorAt <= 0L) return null
        val c = Calendar.getInstance().apply { timeInMillis = anchorAt }
        val day = c.get(Calendar.DAY_OF_MONTH)
        return when {
            repeat == RepeatType.MONTHLY && day >= 29 ->
                "Bunyi tiap tanggal $day. Di bulan yang lebih pendek, bunyi di hari terakhirnya."
            repeat == RepeatType.YEARLY && day == 29 && c.get(Calendar.MONTH) == Calendar.FEBRUARY ->
                "Bunyi tiap 29 Februari. Di tahun biasa, bunyi 28 Februari."
            else -> null
        }
    }
}
