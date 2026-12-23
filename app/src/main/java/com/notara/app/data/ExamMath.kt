package com.notara.app.data

/** v3.2: membagi materi ujian per hari (hitungan murni, diuji unit test). */
object ExamMath {
    /** Materi dianggap untuk hari itu juga sampai jam ini. */
    const val FINISH_HOUR = 21
    /** Diingatkan dua jam sebelumnya, jam 19.00. */
    const val REMIND_BEFORE = 120
    const val REVIEW_TITLE = "Ulangi semua materi"
    const val MAX_TOPICS = 60

    /** Selisih hari kalender dari [now] sampai [at]: 0 = hari ini, negatif = sudah lewat. */
    fun daysLeft(at: Long, now: Long): Int {
        val a = CalendarMath.startOfDay(now)
        val b = CalendarMath.startOfDay(at)
        return Math.round((b - a) / 86_400_000.0).toInt()
    }

    /** "3 hari lagi", "besok", "hari ini", "sudah lewat". */
    fun countdown(at: Long, now: Long): String = when (val d = daysLeft(at, now)) {
        0 -> if (at < now) "hari ini, sudah mulai" else "hari ini"
        1 -> "besok"
        else -> if (d > 0) "$d hari lagi" else "sudah lewat"
    }

    /** Hari (jam 00.00) yang bisa dipakai belajar, dari sekarang sampai sehari sebelum ujian. */
    fun studyDays(now: Long, at: Long, mask: Int): List<Long> {
        val today = CalendarMath.startOfDay(now)
        // Sudah malam: mulai besok, supaya tidak langsung ada yang terlewat.
        var day = if (now < dueAt(today)) today else CalendarMath.addDays(today, 1)
        val exam = CalendarMath.startOfDay(at)
        val all = ArrayList<Long>()
        while (day < exam && all.size < 366) { all += day; day = CalendarMath.addDays(day, 1) }
        val picked = all.filter { mask and (1 shl (StudyMath.dayOfWeek(it) - 1)) != 0 }
        // Tidak ada hari belajar yang cocok: pakai semua hari yang tersisa, atau hari ujiannya sendiri.
        return picked.ifEmpty { all }.ifEmpty { listOf(maxOf(today, minOf(exam, day))) }
    }

    /** Pembagian [count] materi. [review] = hari mengulang semuanya, bila waktunya cukup. */
    class Split(val days: List<Long>, val review: Long?)

    fun split(count: Int, now: Long, at: Long, mask: Int, wantReview: Boolean = true): Split {
        val days = studyDays(now, at, mask)
        val review = wantReview && count >= 2 && days.size >= 3
        val room = if (review) days.dropLast(1) else days
        // Rata: materi ke-i di hari i*D/n. Materi lebih sedikit dari hari: diberi jeda, dimulai dari sekarang.
        return Split(List(count) { i -> room[(i.toLong() * room.size / count).toInt()] }, if (review) days.last() else null)
    }

    fun dueAt(day: Long): Long = java.util.Calendar.getInstance().apply { timeInMillis = day; set(java.util.Calendar.HOUR_OF_DAY, FINISH_HOUR) }.timeInMillis

    /** Tiap baris (atau dipisah titik koma) jadi satu materi; tanda daftar di depannya dibuang. */
    fun topics(text: String): List<String> = text.split('\n', ';')
        .map { it.trim().replace(Regex("^(?:[-*•]|\\d{1,2}[.)])\\s+"), "").trim().take(120) }
        .filter { it.isNotEmpty() }.distinct().take(MAX_TOPICS)

    /** Materi yang harinya sudah lewat dan belum selesai. */
    fun behind(tasks: List<SchoolTask>, now: Long): List<SchoolTask> = tasks.filter { !it.done && it.dueAt in 1 until now }
}
