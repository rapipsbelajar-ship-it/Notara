package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.1: tanggapan suasana hati: beragam, sopan, dan tidak menghakimi. */
class JournalVoiceTest {
    @Test
    fun tigaPuluhHariTidakMonoton() {
        for (mood in 1..5) {
            val said = (0 until 30).map { JournalVoice.reply(mood, dayKey = HabitMath.addDays(20261201, it))!!.open }
            assertTrue("mood $mood hanya ${said.toSet().size} kalimat", said.toSet().size >= 10)
            said.zipWithNext().forEach { (a, b) -> assertNotEquals("dua hari beruntun sama", a, b) }
            assertTrue(JournalVoice.count(mood) >= 12)
        }
    }

    @Test
    fun namaDipakaiSecukupnyaDanAmanSaatKosong() {
        val withName = (0 until 60).map { JournalVoice.reply(1 + it % 5, name = "Dera", dayKey = HabitMath.addDays(20261201, it))!!.whole }
        val used = withName.count { "Dera" in it }
        assertTrue("nama dipakai $used dari 60", used in 5..30)
        for (d in 0 until 120) for (hour in listOf(6, 13, 23)) for (feel in Feelings.All.map { listOf(it.key) } + listOf(emptyList())) {
            val r = JournalVoice.reply(1 + d % 5, feel, "", hour, HabitMath.addDays(20261201, d), d % 4)!!
            assertFalse("sisa penanda nama: ${r.whole}", "{" in r.whole)
            assertFalse("tanda baca janggal: ${r.whole}", Regex(",\\s*[?.!]|\\s[?.!]|,,").containsMatchIn(r.whole))
        }
    }

    @Test
    fun ubahMoodMendapatKalimatLain() {
        val a = JournalVoice.reply(2, dayKey = 20261223, turn = 0)
        val b = JournalVoice.reply(2, dayKey = 20261223, turn = 1)
        assertNotEquals(a, b)
        assertNull(JournalVoice.reply(0))
    }

    /** Tidak ada diagnosis, tuntutan, kepositifan yang dipaksakan, atau janji yang membuat bergantung. */
    @Test
    fun kalimatnyaTidakMelewatiBatas() {
        val banned = listOf(
            "depresi", "gangguan", "gejala", "trauma", "bipolar", "terapi", "diagnosis", "mental", "obat", "kamu harus", "seharusnya", "wajib", "jangan sedih", "jangan menangis", "semangat dong", "semua akan baik", "tetap positif",
            "pasti bisa", "lihat sisi baik", "aku selalu ada", "hanya aku", "jangan tinggalkan", "aku kangen", "aku sayang", "buruk", "gagal", "malas", "lemah"
        )
        val all = JournalVoice.everything + Guides.All.flatMap { it.questions + it.about + it.label } + Guides.reflection(0, 7) + (0..6).flatMap { t -> (1..5).map { JournalVoice.saved(it, 20261201 + t, t) } }
        all.forEach { line -> banned.forEach { w -> assertFalse("\"$w\" di: $line", w in line.lowercase()) }; assertFalse("tanda pisah di: $line", '—' in line || '–' in line) }
    }

    @Test
    fun hariBeratBeruntunDitanggapiLembut() {
        val lines = (0 until 8).map { JournalVoice.reply(1, dayKey = HabitMath.addDays(20261201, it), heavyDays = 5)!!.whole }
        assertTrue(lines.any { "orang" in it })
        assertTrue("tidak setiap hari", lines.count { "belakangan" in it || "Beberapa hari" in it } <= 4)
        assertTrue((0 until 8).none { "Beberapa hari ini" in JournalVoice.reply(1, dayKey = HabitMath.addDays(20261201, it), heavyDays = 2)!!.whole })
    }

    @Test
    fun sapaanIkutJamDanNama() {
        assertEquals("Selamat pagi, Dera.", JournalVoice.hello("Dera", 6, 20261223, false).first)
        assertEquals("Selamat malam.", JournalVoice.hello("", 23, 20261223, true).first)
        assertEquals("Apa yang sedang kamu rasakan?", JournalVoice.heading(" "))
        assertEquals("Apa yang sedang kamu rasakan, Dera?", JournalVoice.heading("Dera"))
    }

    @Test
    fun refleksiMasukSebagaiTulisan() {
        val text = Guides.withReflection("Isi.", listOf("Apa?" to " Itu ", "Lalu?" to ""))
        assertEquals("Isi.\n\n**Apa?**\nItu", text)
        assertEquals("Isi.", Guides.withReflection("Isi.", listOf("Apa?" to " ")))
        assertEquals(10, Guides.All.size)
        val ask = Guides.of("harian").questions.first()
        assertTrue(Guides.unanswered("$ask\n")); assertTrue(Guides.unanswered("")); assertFalse(Guides.unanswered("$ask\nCapek.")); assertFalse(Guides.unanswered("Capek."))
        assertEquals("Curhat bebas", Guides.of("tidak ada").label)
    }
}
