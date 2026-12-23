package com.notara.app.data

import com.notara.app.speech.SpeechText
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTextTest {
    @Test
    fun startsWithACapitalAndASpaceWhenNeeded() {
        assertEquals("Hari ini capek", SpeechText.next("", "hari ini capek"))
        assertEquals(" tapi senang", SpeechText.next("Hari ini capek", "tapi senang"))
        assertEquals(" Besok ujian", SpeechText.next("Capek.", "besok ujian"))
        assertEquals("Besok ujian", SpeechText.next("Capek. ", "besok ujian"))
        assertEquals("Besok", SpeechText.next("Baris satu\n", "besok"))
        assertEquals("kata", SpeechText.next("lihat (", "kata"))
        assertEquals("", SpeechText.next("Apa pun", "  "))
    }

    @Test
    fun spokenMarksBecomePunctuation() {
        assertEquals("Capek. Tapi senang, kok!", SpeechText.next("", "capek tanda titik tapi senang tanda koma kok tanda seru"))
        assertEquals("Satu\nDua", SpeechText.next("", "satu baris baru dua"))
        assertEquals("Satu\n\nDua", SpeechText.next("", "satu Paragraf Baru dua"))
        assertEquals(".", SpeechText.next("Selesai", "tanda titik"))
        assertEquals("? Iya", SpeechText.next("Masa", "tanda tanya iya"))
        assertEquals("Isinya: apel", SpeechText.next("", "isinya tanda titik dua apel"))
    }

    @Test
    fun ordinaryWordsStay() {
        // "titik" dan "koma" sering dipakai di pelajaran, jadi hanya berubah bila didahului "tanda".
        assertEquals("Titik didih air dan koma", SpeechText.next("", "titik didih air dan koma"))
        assertEquals("Baris baruku", SpeechText.next("", "baris baruku"))
    }
}
