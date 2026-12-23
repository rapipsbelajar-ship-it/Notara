package com.notara.app.data

import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.1: jurnal lama (satu baris per hari) dipindah tanpa kehilangan apa pun. */
class JournalMoveTest {
    private val jakarta = TimeZone.getTimeZone("Asia/Jakarta")
    private fun at(zone: TimeZone, y: Int, m: Int, d: Int, h: Int) = Calendar.getInstance(zone).apply { clear(); set(y, m - 1, d, h, 0, 0) }.timeInMillis

    @Test
    fun tulisanPindahKataPerKata() {
        val texts = listOf(
            "Hari baik", "Baris satu\n\nBaris tiga  ", "- bukan daftar\n# bukan judul\n1. bukan nomor", "Harga *naik* 2 ** 3, ~~coret~~, [link](x) `kode`", "> kutipan\n- [ ] kotak\n---", "  spasi di depan", "Emoji 🌧️ dan \"tanda kutip\""
        )
        val old = texts.mapIndexed { i, t -> JournalEntry(id = i + 1L, dayKey = 20261201 + i, mood = i % 6, text = t, createdAt = at(jakarta, 2026, 12, 1 + i, 21), updatedAt = 5) }
        val moved = JournalMove.convert(old, jakarta)
        assertEquals(texts, moved.pages.map { RichText.parse(it.text).text })
        assertEquals(old.map { it.dayKey }, moved.pages.map { it.dayKey })
        assertEquals(old.map { it.mood }, moved.pages.map { it.mood })
        assertEquals(old.map { it.id }, moved.pages.map { it.id })
        assertTrue(moved.logs.isEmpty())
    }

    @Test
    fun moodTanpaTulisanJadiCatatanMood() {
        val moved = JournalMove.convert(listOf(JournalEntry(3, 20261110, 4, "", 0, 0), JournalEntry(4, 20261111, 0, "", 0, 0), JournalEntry(5, 20261112, 9, "x", 0, 0)), jakarta)
        assertEquals(listOf(20261110 to 4), moved.logs.map { it.dayKey to it.mood })
        assertEquals("nilai di luar batas dirapikan", 5, moved.pages.single().mood)
    }

    @Test
    fun jamnyaMengikutiSaatDitulis() {
        val wrote = at(jakarta, 2026, 12, 20, 22)
        val late = JournalEntry(1, 20261218, 2, "ditulis dua hari kemudian", wrote, wrote)
        val same = JournalEntry(2, 20261220, 2, "ditulis hari itu", wrote, wrote)
        val moved = JournalMove.convert(listOf(late, same), jakarta).pages
        assertEquals(at(jakarta, 2026, 12, 18, 20), moved[0].at)
        assertEquals(wrote, moved[1].at)
        assertEquals(listOf(420, 420), moved.map { it.offsetMin })
    }
}
