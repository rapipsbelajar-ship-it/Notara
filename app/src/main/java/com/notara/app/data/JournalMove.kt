package com.notara.app.data

import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.TimeZone

/**
 * v3.1: memindahkan jurnal lama (satu baris per hari) ke curhatan dan catatan suasana hati.
 *
 * Dipakai migrasi database dan pemulihan backup lama. Tulisan lama dipindah kata per kata, tanggalnya tetap, dan
 * suasana hati tanpa tulisan jadi catatan suasana hati, bukan curhatan kosong.
 */
object JournalMove {
    data class Result(val pages: List<JournalPage>, val logs: List<MoodLog>)

    fun convert(entries: List<JournalEntry>, zone: TimeZone = TimeZone.getDefault()): Result {
        val pages = ArrayList<JournalPage>()
        val logs = ArrayList<MoodLog>()
        entries.sortedBy { it.dayKey }.forEach { e ->
            val at = momentOf(e, zone)
            val offset = zone.getOffset(at) / 60_000
            val mood = e.mood.coerceIn(0, 5)
            if (e.text.isNotBlank()) pages += JournalPage(id = e.id, dayKey = e.dayKey, at = at, offsetMin = offset, text = plain(e.text), mood = mood, createdAt = e.createdAt, updatedAt = e.updatedAt)
            else if (mood > 0) logs += MoodLog(id = e.id, dayKey = e.dayKey, at = at, offsetMin = offset, mood = mood)
        }
        return Result(pages, logs)
    }

    /** Jam pertama kali diisi; yang diisi belakangan untuk hari lain ditaruh pukul 20.00 di harinya. */
    private fun momentOf(e: JournalEntry, zone: TimeZone): Long {
        fun key(at: Long) = CalendarMath.dayKey(java.util.Calendar.getInstance(zone).apply { timeInMillis = at })
        listOf(e.createdAt, e.updatedAt).forEach { if (it > 0 && key(it) == e.dayKey) return it }
        return java.util.Calendar.getInstance(zone).apply { clear(); set(e.dayKey / 10_000, e.dayKey / 100 % 100 - 1, e.dayKey % 100, 20, 0, 0) }.timeInMillis
    }

    /** Jurnal lama adalah teks polos: tanda seperti * atau # di dalamnya tetap tampil apa adanya. */
    private fun plain(text: String): String {
        val rich = RichText(text, IntArray(text.length), List(text.count { it == '\n' } + 1) { LineAttr() })
        val md = rich.toMarkdown()
        return if (RichText.parse(md).text == text) md else text
    }

    /**
     * Dijalankan di dalam migrasi 11 -> 12, yang seluruhnya satu transaksi: bila satu baris saja tidak sampai, semuanya
     * dibatalkan dan data lama tetap seperti semula. Tabel lama baru dikosongkan setelah salinannya terbukti lengkap,
     * supaya curhatan yang nanti dihapus permanen tidak meninggalkan salinan.
     */
    fun run(db: SupportSQLiteDatabase) {
        val old = ArrayList<JournalEntry>()
        db.query("SELECT `id`, `dayKey`, `mood`, `text`, `createdAt`, `updatedAt` FROM `journal_entries`").use { c ->
            while (c.moveToNext()) old += JournalEntry(c.getLong(0), c.getInt(1), c.getInt(2), c.getString(3).orEmpty(), c.getLong(4), c.getLong(5))
        }
        val moved = convert(old)
        moved.pages.forEach {
            db.execSQL(
                "INSERT INTO `journal_pages` (`id`, `dayKey`, `at`, `offsetMin`, `title`, `text`, `format`, `mood`, `emotions`, `causes`, `selfNote`, `template`, `favorite`, `locked`, `recall`, `deletedAt`, `createdAt`, `updatedAt`) " +
                    "VALUES (?, ?, ?, ?, '', ?, '', ?, '', '', '', '', 0, 0, 1, 0, ?, ?)",
                arrayOf<Any>(it.id, it.dayKey, it.at, it.offsetMin, it.text, it.mood, it.createdAt, it.updatedAt)
            )
        }
        moved.logs.forEach { db.execSQL("INSERT INTO `mood_logs` (`id`, `dayKey`, `at`, `offsetMin`, `mood`, `emotions`) VALUES (?, ?, ?, ?, ?, '')", arrayOf<Any>(it.id, it.dayKey, it.at, it.offsetMin, it.mood)) }
        val expected = old.filter { it.text.isNotBlank() || it.mood in 1..5 }.map { it.dayKey }.toSet()
        val stored = HashSet<Int>()
        db.query("SELECT `dayKey` FROM `journal_pages` WHERE LENGTH(`text`) > 0 UNION SELECT `dayKey` FROM `mood_logs`").use { c -> while (c.moveToNext()) stored += c.getInt(0) }
        check(stored == expected) { "Jurnal lama tidak pindah seluruhnya (${stored.size} dari ${expected.size} hari)" }
        db.execSQL("DELETE FROM `journal_entries`")
    }
}
