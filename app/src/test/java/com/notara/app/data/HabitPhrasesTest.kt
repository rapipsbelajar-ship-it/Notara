package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.0: kalimat dan tombol notifikasi kebiasaan. */
class HabitPhrasesTest {
    private fun of(name: String) = HabitPhrases.of(name).let { it.title to it.body }

    @Test
    fun naturalSentences() {
        assertEquals("Waktunya minum air" to "Sudah minum air hari ini?", of("Minum"))
        assertEquals("Waktunya minum air 8 gelas" to "Sudah minum air hari ini?", of("Minum air 8 gelas"))
        assertEquals("Waktunya baca buku 15 menit" to "Sudah baca buku hari ini?", of("Baca buku 15 menit"))
        assertEquals("Waktunya tidur sebelum jam 11" to "Sudah siap istirahat?", of("Tidur sebelum jam 11"))
        assertEquals("Waktunya IELTS" to "Sudah IELTS hari ini?", of("IELTS"))
        assertEquals("Waktunya kebiasaanmu", HabitPhrases.of("  ").title)
    }

    @Test
    fun neverTheOldText() {
        listOf("Minum", "Olahraga", "Hafalan 1 halaman", "Rapikan kamar").forEach { n ->
            val p = HabitPhrases.of(n)
            assertTrue(p.title.startsWith("Waktunya ") && "Jangan lupa" !in p.body && "Kebiasaan:" !in p.title)
        }
    }

    @Test
    fun snoozeButtons() {
        assertEquals(listOf(10, 30), SnoozeChoices.parse(null))
        assertEquals(listOf(10, 30), SnoozeChoices.parse("7,99"))
        assertEquals(listOf(5, 60), SnoozeChoices.parse("60,5"))
        assertEquals("10 mnt", SnoozeChoices.label(10))
        assertEquals("1 jam", SnoozeChoices.label(60))
        assertTrue("cukup pendek untuk tiga tombol", SnoozeChoices.All.all { SnoozeChoices.label(it).length <= 7 })
        for (slot in 0..1) for (m in SnoozeChoices.All) {
            val next = SnoozeChoices.with(listOf(10, 30), slot, m)
            assertEquals(2, next.toSet().size); assertTrue(m in next); assertEquals(next.sorted(), next)
        }
    }
}
