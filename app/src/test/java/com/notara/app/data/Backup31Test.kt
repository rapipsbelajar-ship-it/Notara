package com.notara.app.data

import com.notara.app.backup.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.1: jurnal di arsip backup, terkunci maupun JSON biasa. */
class Backup31Test {
    private val page = JournalPage(
        id = 4, dayKey = 20261220, at = 99, offsetMin = 420, title = "Judul", text = "**isi** \"kutip\"\nbaris", format = "f", mood = 1, emotions = "lelah,cemas", causes = "tugas,u:Klub", selfNote = "pelan",
        template = "syukur", favorite = true, locked = true, recall = false, deletedAt = 0, createdAt = 5, updatedAt = 6
    )
    private val log = MoodLog(id = 2, dayKey = 20261219, at = 50, offsetMin = 420, mood = 3, emotions = "tenang")
    private val letter = FutureLetter(id = 3, title = "Nanti", text = "halo", openDay = 20300101, createdAt = 1, updatedAt = 2)
    private val photo = JournalMedia(id = 7, pageId = 4, voice = false, fileName = "a", width = 3, height = 2, createdAt = 8)
    private val voice = JournalMedia(id = 9, pageId = 4, voice = true, fileName = "b", durationMs = 600, createdAt = 8)
    private val content = Backup31.Content(listOf(page), listOf(log), listOf(letter), listOf(photo, voice))
    private val media: (MediaKind, String) -> ByteArray? = { k, _ -> when (k) { MediaKind.JOURNAL_PHOTO -> "foto".toByteArray(); MediaKind.JOURNAL_VOICE -> "suara".toByteArray(); else -> null } }

    private fun check(p: Backup.Parsed, text: (String) -> String) {
        assertTrue(p.v31.present)
        assertEquals(listOf(page), p.v31.pages); assertEquals(listOf(log), p.v31.logs); assertEquals(listOf(letter), p.v31.letters)
        assertEquals(listOf(false to 3, true to 0), p.v31.media.map { it.meta.voice to it.meta.width })
        assertEquals(listOf("foto", "suara"), p.v31.media.map { text(it.data) })
    }

    @Test
    fun sealedAndPlainRoundTrip() {
        val staged = Staged()
        val file = sealed(Backup.Content(journal = content), "sandi", media = media)
        assertFalse(String(file, Charsets.ISO_8859_1).contains("kutip"))
        check(read(file, "sandi", staged)!!.parsed, staged::text)
        check(Backup.fromJson(jsonOf(Backup.Content(journal = content), media))) { String(java.util.Base64.getDecoder().decode(it)) }
    }

    @Test
    fun excludedJournalLeavesNoTrace() {
        val json = jsonOf(Backup.Content(journal = null))
        listOf("journalPages", "moodLogs", "futureLetters", "journalPhotos", "journalVoices").forEach { assertFalse(it, it in json) }
        assertFalse(Backup.fromJson(json).v31.present)
    }

    @Test
    fun brokenRowsAreSkippedNotFatal() {
        val p = Backup.fromJson(
            """{"app":"Notara","version":12,"notes":[],"reminders":[],"journalPages":[{"id":1,"dayKey":20261301,"text":"tanggal salah"},{"id":2,"dayKey":20261220,"mood":9,"text":"mood aneh"},7],
            "moodLogs":[{"dayKey":20261220,"mood":0},{"dayKey":20261220,"mood":2}],"futureLetters":[{"id":1,"openDay":5}],"journalPhotos":[{"pageId":99,"data":"QUJD"}]}"""
        )
        assertEquals(listOf(2L to 5), p.v31.pages.map { it.id to it.mood }); assertEquals(1, p.v31.logs.size); assertEquals(0, p.v31.letters.size); assertEquals(0, p.v31.media.size)
    }

    /** Penunjuk pencarian: hanya bila diberikan, dan yang terkunci atau terhapus tidak pernah ikut. */
    @Test
    fun globalSearchHonoursTheLock() {
        val free = page.copy(id = 10, locked = false, title = "Bukit", text = "sore di bukit belakang")
        fun hits(vararg p: JournalPage) = GlobalSearch.search("bukit", emptyList(), emptyList(), emptyList(), emptyList(), pages = p.toList()).journal.map { it.id }
        assertEquals(listOf(10L), hits(free)); assertEquals(emptyList<Long>(), hits(free.copy(locked = true))); assertEquals(emptyList<Long>(), hits(free.copy(deletedAt = 5)))
        assertEquals(0, GlobalSearch.search("bukit", emptyList(), emptyList(), emptyList(), emptyList()).total)
    }
}
