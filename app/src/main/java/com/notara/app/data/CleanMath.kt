package com.notara.app.data

/** v2.1: hitungan "hari bersih" (diuji unit test). Semua dalam hari kalender HP. */
object CleanMath {

    val Milestones = listOf(1, 3, 7, 14, 21, 30, 45, 60, 90, 120, 180, 270, 365, 500, 730, 1000)

    data class Status(
        val started: Boolean,
        /** Awal hitungan sekarang (epoch millis), 0 bila belum mulai. */
        val since: Long,
        /** Hari bersih sekarang (0 di hari mulai). */
        val days: Int,
        /** Rekor terpanjang (termasuk yang sekarang). */
        val best: Int,
        /** Target berikutnya, null bila sudah lewat semua. */
        val nextMilestone: Int?,
        /** Berapa kali kepengen ditahan sejak hitungan sekarang dimulai. */
        val urgesThisRun: Int,
        /** Berapa kali kepengen ditahan hari ini. */
        val urgesToday: Int,
        /** Berapa kali mulai lagi dari 0. */
        val resets: Int
    )

    /** Selisih hari kalender dari [from] ke [to]. */
    fun daysBetween(from: Long, to: Long): Int {
        val a = HabitMath.calendarOf(CalendarMath.dayKey(from))
        val b = HabitMath.calendarOf(CalendarMath.dayKey(to))
        // Pembulatan menutupi pergeseran jam musim panas (bila ada).
        return Math.round((b.timeInMillis - a.timeInMillis) / 86_400_000.0).toInt()
    }

    fun status(events: List<CleanEvent>, now: Long): Status {
        val sorted = events.filter { it.at <= now }.sortedBy { it.at }
        val starts = sorted.filter { it.kind == CleanEvent.START || it.kind == CleanEvent.RESET }
        if (starts.isEmpty()) {
            return Status(false, 0, 0, 0, Milestones.first(), 0, urgesOn(sorted, now), 0)
        }
        val since = starts.last().at
        val days = daysBetween(since, now).coerceAtLeast(0)
        var best = days
        for (i in 0 until starts.size - 1) {
            best = maxOf(best, daysBetween(starts[i].at, starts[i + 1].at))
        }
        val urgesRun = sorted.count { it.kind == CleanEvent.URGE && it.at >= since }
        return Status(
            started = true,
            since = since,
            days = days,
            best = best,
            nextMilestone = Milestones.firstOrNull { it > days },
            urgesThisRun = urgesRun,
            urgesToday = urgesOn(sorted, now),
            resets = starts.count { it.kind == CleanEvent.RESET }
        )
    }

    private fun urgesOn(events: List<CleanEvent>, now: Long): Int {
        val key = CalendarMath.dayKey(now)
        return events.count { it.kind == CleanEvent.URGE && CalendarMath.dayKey(it.at) == key }
    }

    /** Persentase menuju target berikutnya (0..1). */
    fun progress(status: Status): Float {
        val next = status.nextMilestone ?: return 1f
        val prev = Milestones.lastOrNull { it <= status.days } ?: 0
        if (next <= prev) return 1f
        return ((status.days - prev).toFloat() / (next - prev)).coerceIn(0f, 1f)
    }
}
