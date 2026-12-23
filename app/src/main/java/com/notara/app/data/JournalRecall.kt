package com.notara.app.data

/** Kenangan yang boleh ditawarkan hari ini. [shy] = isinya tidak ditampilkan sebelum diketuk. */
class Recall(val page: JournalPage, val kind: Kind, val shy: Boolean) {
    enum class Kind(val label: String) { WEEK("Seminggu lalu"), MONTH("Sebulan lalu"), YEAR("Setahun lalu"), FAVORITE("Dari favoritmu") }
}

/** v3.1: memilih kenangan. Yang terkunci, dikecualikan, atau dari hari berat tidak pernah muncul sendiri. */
object JournalRecall {
    /** Curhatan dari hari yang dicatat berat: baru ikut bila pengguna mengizinkannya. */
    fun tender(p: JournalPage): Boolean = p.mood in 1..2 || Keys.split(p.emotions).any { Feelings.lean(it) < 0 }

    fun pick(pages: List<JournalPage>, todayKey: Int, settings: JournalSettings): List<Recall> {
        if (!settings.recall) return emptyList()
        val free = pages.filter { it.deletedAt == 0L && it.recall && !it.locked && it.hasWords && it.dayKey < todayKey && (settings.recallHeavy || !tender(it)) }
        if (free.isEmpty()) return emptyList()
        fun on(day: Int) = free.filter { it.dayKey == day }.maxWithOrNull(compareBy({ it.favorite }, { it.text.length }))
        val out = ArrayList<Recall>()
        fun add(p: JournalPage?, kind: Recall.Kind) { if (p != null && out.none { it.page.id == p.id }) out += Recall(p, kind, shy = p.mood == 0 || tender(p)) }
        add(on(monthsBack(todayKey, 12)), Recall.Kind.YEAR)
        add(on(monthsBack(todayKey, 1)), Recall.Kind.MONTH)
        add(on(HabitMath.addDays(todayKey, -7)), Recall.Kind.WEEK)
        // Satu favorit yang bergantian tiap hari, yang sudah lewat setidaknya seminggu.
        val loved = free.filter { it.favorite && it.dayKey < HabitMath.addDays(todayKey, -7) }.sortedBy { it.id }
        if (loved.isNotEmpty()) add(loved[todayKey % loved.size], Recall.Kind.FAVORITE)
        return out
    }

    /** Tanggal yang sama [months] bulan lalu; tanggal yang tidak ada (31 ke bulan 30 hari) dilewati ke hari terakhirnya. */
    fun monthsBack(dayKey: Int, months: Int): Int = HabitMath.calendarOf(dayKey).apply { add(java.util.Calendar.MONTH, -months) }.let { CalendarMath.dayKey(it) }
}

/** Kapan surat untuk diri sendiri boleh dibuka. */
enum class LetterTime(val label: String) {
    WEEK("7 hari"), MONTH("1 bulan"), QUARTER("3 bulan"), HALF("6 bulan"), YEAR("1 tahun");

    fun from(dayKey: Int): Int = when (this) {
        WEEK -> HabitMath.addDays(dayKey, 7)
        MONTH -> ahead(dayKey, 1); QUARTER -> ahead(dayKey, 3); HALF -> ahead(dayKey, 6); YEAR -> ahead(dayKey, 12)
    }

    private fun ahead(dayKey: Int, months: Int) = JournalRecall.monthsBack(dayKey, -months)
}

object Letters {
    fun ready(letter: FutureLetter, todayKey: Int): Boolean = letter.openedAt == 0L && letter.openDay <= todayKey
    fun sealed(letter: FutureLetter, todayKey: Int): Boolean = letter.openedAt == 0L && letter.openDay > todayKey

    /** "12 hari lagi", "3 bulan lagi". */
    fun until(letter: FutureLetter, todayKey: Int): String {
        val days = Math.round((HabitMath.startOfDayKey(letter.openDay) - HabitMath.startOfDayKey(todayKey)) / 86_400_000.0).toInt()
        return when {
            days <= 0 -> "sudah bisa dibuka"
            days == 1 -> "besok"
            days < 45 -> "$days hari lagi"
            days < 345 -> "${Math.round(days / 30.4)} bulan lagi"
            else -> (days / 365.25).let { y -> val whole = Math.round(y); if (whole <= 1) "setahun lagi" else "$whole tahun lagi" }
        }
    }

    /** Notifikasi muncul pukul 09.00 di harinya. */
    fun ringAt(openDay: Int): Long = HabitMath.startOfDayKey(openDay) + 9 * 60 * 60_000L

    /** Tidak menyebut judul atau isinya: notifikasi bisa terbaca orang lain. */
    const val RING_TITLE = "Ada surat untukmu"
    const val RING_BODY = "Dari dirimu yang dulu. Sudah boleh dibuka di Notara."
}

/** Pilihan pribadi untuk jurnal, disimpan di database terenkripsi. */
data class JournalSettings(
    /** Seluruh halaman Jurnal minta PIN atau biometrik. */
    val lockAll: Boolean = false,
    /** Ikut dicari dari "Cari di semua data". Bawaannya tidak. */
    val inSearch: Boolean = false,
    /** Isi jurnal tidak terlihat di daftar aplikasi terakhir. */
    val hideRecents: Boolean = true,
    val recall: Boolean = true,
    /** Kenangan dari hari yang berat boleh ikut. */
    val recallHeavy: Boolean = false,
    /** Pemandangan ikut jam (pagi, siang, sore, malam). */
    val sceneHours: Boolean = true
) {
    fun encode(): String = listOf("lock" to lockAll, "search" to inSearch, "recents" to hideRecents, "recall" to recall, "heavy" to recallHeavy, "hours" to sceneHours).joinToString("\n") { "${it.first}=${if (it.second) 1 else 0}" }

    companion object {
        fun decode(text: String?): JournalSettings {
            val on = text.orEmpty().lines().mapNotNull { l -> l.split('=').takeIf { it.size == 2 }?.let { it[0] to (it[1] == "1") } }.toMap()
            val d = JournalSettings()
            return JournalSettings(on["lock"] ?: d.lockAll, on["search"] ?: d.inSearch, on["recents"] ?: d.hideRecents, on["recall"] ?: d.recall, on["heavy"] ?: d.recallHeavy, on["hours"] ?: d.sceneHours)
        }
    }
}
