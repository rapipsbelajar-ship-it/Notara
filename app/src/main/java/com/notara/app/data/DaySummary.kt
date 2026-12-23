package com.notara.app.data

/** Satu atau dua kalimat tentang hari ini, seperti yang akan dikatakan orang (murni, diuji JVM). */
object DaySummary {
    class Next(val title: String, val time: String?, val minutesLeft: Int?)

    private val words = listOf("nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh")
    fun word(n: Int): String = words.getOrNull(n) ?: n.toString()
    private fun String.up() = replaceFirstChar(Char::uppercase)

    /** [left] = rencana hari ini yang belum lewat; [done] = yang sudah selesai atau lewat. */
    fun of(left: Int, done: Int, overdue: Int, next: Next?): String {
        val late = if (overdue > 0) "${word(overdue).up()} pengingat terlewat." else null
        val plan = when {
            next != null -> {
                val title = next.title.trim().trimEnd('.', '!', '?')
                val whenText = when {
                    next.minutesLeft != null && next.minutesLeft <= 0 -> "sekarang"
                    next.minutesLeft != null && next.minutesLeft < 60 -> "${next.minutesLeft} menit lagi"
                    next.time != null -> "pukul ${next.time}"
                    else -> "sepanjang hari"
                }
                if (left > 1) "${word(left).up()} hal lagi hari ini. Yang terdekat $title, $whenText." else "Tinggal $title, $whenText."
            }
            done > 0 -> "Semua rencana hari ini sudah lewat."
            late != null -> null
            else -> "Belum ada rencana hari ini."
        }
        return listOfNotNull(plan, late).joinToString(" ")
    }
}
