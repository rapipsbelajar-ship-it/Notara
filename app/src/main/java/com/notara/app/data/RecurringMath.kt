package com.notara.app.data

import java.util.Calendar

/**
 * v1.6: hitungan transaksi rutin (logika murni, diuji unit test).
 * Kemunculan ke-n selalu dihitung dari jatuh tempo pertama ([RecurringTx.anchorAt]),
 * jadi tagihan tanggal 31 jatuh di akhir bulan pendek lalu kembali ke tanggal 31.
 */
object RecurringMath {

    /** Jam pengingat transaksi rutin (09.00). */
    const val REMIND_HOUR = 9

    /** Batas kemunculan yang dicatat sekaligus (mis. HP mati berbulan-bulan). */
    const val MAX_CATCH_UP = 36

    /** Kemunculan ke-[n] (0 = [anchor] sendiri). */
    fun occurrence(anchor: Long, repeat: RepeatType, n: Int): Long {
        if (n == 0 || repeat == RepeatType.NONE) return anchor
        return Calendar.getInstance().apply {
            timeInMillis = anchor
            when (repeat) {
                RepeatType.DAILY -> add(Calendar.DAY_OF_YEAR, n)
                RepeatType.WEEKLY -> add(Calendar.WEEK_OF_YEAR, n)
                RepeatType.MONTHLY -> add(Calendar.MONTH, n)
                RepeatType.YEARLY -> add(Calendar.YEAR, n)
                RepeatType.NONE -> Unit
            }
        }.timeInMillis
    }

    /**
     * Kemunculan pertama yang lebih besar dari [after].
     * Null untuk transaksi sekali ([RepeatType.NONE]) yang sudah lewat.
     */
    fun nextAfter(anchor: Long, repeat: RepeatType, after: Long): Long? {
        if (anchor > after) return anchor
        if (repeat == RepeatType.NONE) return null
        // Tebakan awal agar tidak berputar ribuan kali untuk rentang panjang.
        val approxUnit = when (repeat) {
            RepeatType.DAILY -> DAY
            RepeatType.WEEKLY -> 7 * DAY
            RepeatType.MONTHLY -> 28 * DAY
            RepeatType.YEARLY -> 365 * DAY
            RepeatType.NONE -> DAY
        }
        var n = (((after - anchor) / approxUnit) - 2).coerceAtLeast(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        while (occurrence(anchor, repeat, n) > after && n > 1) n--
        for (step in 0 until 100_000) {
            val t = occurrence(anchor, repeat, n)
            if (t > after) return t
            n++
        }
        return null
    }

    /** Semua jatuh tempo yang sudah lewat (<= [now]) mulai [RecurringTx.nextDueAt], maks [MAX_CATCH_UP]. */
    fun dueOccurrences(item: RecurringTx, now: Long, max: Int = MAX_CATCH_UP): List<Long> {
        val out = mutableListOf<Long>()
        var due: Long? = item.nextDueAt
        while (due != null && due <= now && out.size < max) {
            out += due
            due = nextAfter(item.anchorAt, item.repeatType, due)
        }
        return out
    }

    /**
     * Waktu pengingat untuk jatuh tempo [due]: jam 09.00, [daysBefore] hari
     * sebelumnya (tidak pernah melewati jatuh temponya). Null = tanpa pengingat.
     */
    fun remindAt(due: Long, daysBefore: Int): Long? {
        if (daysBefore < 0) return null
        val t = Calendar.getInstance().apply {
            timeInMillis = due
            add(Calendar.DAY_OF_YEAR, -daysBefore)
            set(Calendar.HOUR_OF_DAY, REMIND_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return minOf(t, due)
    }

    /**
     * Waktu berikutnya transaksi rutin ini perlu diproses (> [now]):
     * pengingat yang belum dikirim atau jatuh tempo. Null = tidak ada.
     */
    fun nextWakeUp(item: RecurringTx, now: Long): Long? {
        if (!item.enabled) return null
        val candidates = mutableListOf<Long>()
        val remind = remindAt(item.nextDueAt, item.remindDaysBefore)
        if (remind != null && item.remindedForDue != item.nextDueAt && remind > now) candidates += remind
        if (item.autoLog || item.dueNotifiedFor != item.nextDueAt) {
            if (item.nextDueAt > now) candidates += item.nextDueAt
        }
        return candidates.minOrNull()
    }

    /** Perkiraan nominal per bulan (untuk ringkasan "Tagihan rutin per bulan"). */
    fun monthlyEquivalent(item: RecurringTx): Long = when (item.repeatType) {
        RepeatType.DAILY -> item.amount * 30
        RepeatType.WEEKLY -> item.amount * 52 / 12
        RepeatType.MONTHLY -> item.amount
        RepeatType.YEARLY -> item.amount / 12
        RepeatType.NONE -> 0
    }

    private const val DAY = 24L * 60 * 60 * 1000
}
