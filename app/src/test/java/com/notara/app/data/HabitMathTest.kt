package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitMathTest {

    @Test
    fun dayKeyArithmeticAcrossMonthsAndYears() {
        assertEquals(20270101, HabitMath.addDays(20261231, 1))
        assertEquals(20260228, HabitMath.addDays(20260301, -1))
        assertEquals(20240229, HabitMath.addDays(20240301, -1))
    }

    @Test
    fun streakCountsUntilYesterdayWhenTodayOpen() {
        val days = setOf(20261217, 20261218)
        assertEquals(2, HabitMath.streak(days, 20261219))
        assertEquals(3, HabitMath.streak(days + 20261219, 20261219))
        assertEquals(0, HabitMath.streak(setOf(20261215), 20261219))
    }

    @Test
    fun bestStreak() {
        assertEquals(3, HabitMath.bestStreak(setOf(20261201, 20261202, 20261203, 20261210, 20261211)))
        assertEquals(0, HabitMath.bestStreak(emptySet()))
    }

    @Test
    fun moodWeekFillsMissingDays() {
        val entries = listOf(JournalEntry(dayKey = 20261219, mood = 4), JournalEntry(dayKey = 20261216, mood = 2))
        val week = HabitMath.moodWeek(entries, 20261219)
        assertEquals(7, week.size)
        assertEquals(20261213, week.first().first)
        assertEquals(4, week.last().second)
        assertEquals(2, week[3].second)
        assertEquals(3.0, HabitMath.averageMood(week.map { it.second })!!, 0.001)
    }

    @Test
    fun completionPercent() {
        assertEquals(43, HabitMath.completionPercent(setOf(20261219, 20261218, 20261210, 20261215), 20261219, 7))
    }

    @Test
    fun secretCryptoRoundTrip() {
        val salt = SecretCrypto.newSalt()
        val key = SecretCrypto.deriveKey("2468", salt, 1_000)
        val payload = SecretCrypto.encryptContent(key, SecretCrypto.Content("Judul", "Isi rahasia ✓"))
        assertFalse(payload.contains("rahasia"))
        val back = SecretCrypto.decryptContent(key, payload)
        assertEquals("Judul", back.title)
        assertEquals("Isi rahasia ✓", back.body)
        val verifier = SecretCrypto.makeVerifier(key)
        assertTrue(SecretCrypto.checkKey(key, verifier))
        assertFalse(SecretCrypto.checkKey(SecretCrypto.deriveKey("1357", salt, 1_000), verifier))
    }
}

class Backup20Test {
    @Test
    fun v6SectionsRoundTrip() {
        val notes = listOf(Note(id = 1, title = "Suara", content = ""))
        val extras = Backup20.Extras(
            journal = listOf(JournalEntry(id = 3, dayKey = 20261219, mood = 5, text = "Hari baik")),
            habits = listOf(Habit(id = 7, name = "Minum air", remindMinutes = 480)),
            habitChecks = listOf(HabitCheck(habitId = 7, dayKey = 20261219), HabitCheck(habitId = 99, dayKey = 20261219)),
            secretNotes = listOf(SecretNote(id = 2, payload = "abcd")),
            vault = Backup20.VaultMeta("00ff", "beef", 1000)
        )
        val out = java.io.StringWriter()
        Backup.write(
            out, notes, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), null,
            extras = extras,
            voices = listOf(VoiceNote(id = 5, noteId = 1, fileName = "x.enc", durationMs = 1200), VoiceNote(id = 6, noteId = 1, fileName = "y.enc")),
            voiceData = { if (it.id == 5L) "QUJD" else null }
        ) { null }
        val parsed = Backup.fromJson(out.toString())
        assertEquals(false, parsed.hasAttachments)
        assertTrue(parsed.extras.hasJournal && parsed.extras.hasHabits && parsed.extras.hasSecret)
        assertEquals("Hari baik", parsed.extras.journal.single().text)
        assertEquals(480, parsed.extras.habits.single().remindMinutes)
        assertEquals(1, parsed.extras.habitChecks.size)
        assertEquals("abcd", parsed.extras.secretNotes.single().payload)
        assertEquals("00ff", parsed.extras.vault?.saltHex)
        assertEquals(listOf("QUJD"), parsed.voices?.map { it.dataBase64 })
        assertEquals(1200L, parsed.voices?.single()?.meta?.durationMs)
    }

    @Test
    fun oldBackupHasNoV6Sections() {
        val parsed = Backup.fromJson(Backup.toJson(emptyList(), emptyList()))
        // toJson selalu menulis bagian v2.0 (kosong); file lama tidak punya kuncinya.
        val old = Backup.fromJson("{\"app\":\"Notara\",\"version\":5,\"notes\":[],\"reminders\":[]}")
        assertTrue(parsed.extras.hasJournal)
        assertFalse(old.extras.hasJournal)
        assertFalse(old.extras.hasSecret)
        assertEquals(null, old.voices)
    }
}
