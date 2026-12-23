package com.notara.app.data

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.1: pola suasana hati, kenangan, saringan, dan surat. */
class JournalStatsTest {
    private val today = 20261223
    private var next = 1L
    private fun page(day: Int, mood: Int = 0, text: String = "isi", at: Long = day.toLong() * 100, emotions: String = "", causes: String = "", favorite: Boolean = false, locked: Boolean = false, recall: Boolean = true, title: String = "") =
        JournalPage(next++, day, at, 420, title, text, mood = mood, emotions = emotions, causes = causes, favorite = favorite, locked = locked, recall = recall, createdAt = 1, updatedAt = 1)
    private fun log(day: Int, mood: Int, at: Long = day.toLong() * 100) = MoodLog(next++, day, at, 420, mood)
    private fun ago(n: Int) = HabitMath.addDays(today, -n)

    @Test
    fun satuHariTidakDihakimi() {
        val i = JournalStats.insight(listOf(page(today, 1)), emptyList(), today, MoodSpan.WEEK)
        assertEquals("Kamu sudah mencatat perasaanmu 1 dari 7 hari minggu ini.", i.headline)
        assertFalse(i.enough)
        assertNull(i.compare)
        assertFalse("buruk" in i.headline.lowercase() || "rata-rata" in i.headline.lowercase())
    }

    @Test
    fun hariKosongBukanMoodRendah() {
        val logs = listOf(log(today, 4), log(ago(2), 4), log(ago(4), 4))
        val i = JournalStats.insight(emptyList(), logs, today, MoodSpan.WEEK)
        assertEquals(3, i.filled)
        assertEquals(listOf(null, null, 4f, null, 4f, null, 4f), i.points.map { it.value })
        assertEquals(listOf(0, 0, 0, 3, 0), i.moods)
        assertEquals("Kamu mencatat perasaanmu 3 dari 7 hari minggu ini. Yang paling sering kamu pilih: Baik.", i.headline)
        assertEquals("Belum ada perasaan yang dicatat 30 hari terakhir. Tidak apa-apa, mulai kapan saja.", JournalStats.insight(emptyList(), emptyList(), today, MoodSpan.MONTH).headline)
    }

    @Test
    fun beberapaPerubahanDalamSehari() {
        val pages = listOf(page(today, 2, at = 30), page(today, 5, at = 90))
        val days = JournalStats.days(pages, listOf(log(today, 3, at = 50)))
        val d = days.getValue(today)
        assertEquals(listOf(2, 3, 5), d.moods)
        assertEquals("yang terakhir jadi suasana hari itu", 5, d.mood)
        assertEquals(3.33f, d.average!!, 0.01f)
        assertEquals(2 to 5, d.low to d.high)
        assertEquals("2 curhatan · suasana hati dicatat 3 kali", JournalStats.today(d))
        assertNull(JournalStats.today(null))
    }

    @Test
    fun perbandinganButuhDataDanBedaYangJelas() {
        fun week(from: Int, vararg moods: Int) = moods.mapIndexed { i, m -> log(ago(from + i), m) }
        fun compare(now: List<MoodLog>, before: List<MoodLog>) = JournalStats.insight(emptyList(), now + before, today, MoodSpan.WEEK).compare
        assertNull("minggu lalu cuma dua hari", compare(week(0, 4, 4, 4, 4), week(7, 1, 1)))
        assertTrue("lebih ringan" in compare(week(0, 4, 5, 4, 4, 5), week(7, 2, 1, 2, 2, 1))!!)
        assertTrue("lebih berat" in compare(week(0, 2, 1, 2, 2, 1), week(7, 4, 5, 4, 4, 5))!!)
        assertTrue("naik turun biasa", "Kurang lebih sama" in compare(week(0, 1, 5, 1, 5, 4), week(7, 5, 1, 5, 1, 1))!!)
    }

    @Test
    fun periodePanjangDirangkum() {
        val logs = (0 until 200 step 2).map { log(ago(it), 1 + it % 5) }
        for (span in MoodSpan.entries) {
            val i = JournalStats.insight(emptyList(), logs, today, span)
            assertEquals(span.days / span.bucket, i.points.size)
            assertEquals(today, i.points.last().to)
            assertEquals((span.days.coerceAtMost(200) + 1) / 2, i.filled)
        }
    }

    @Test
    fun kategoriDanHariBaik() {
        val pages = listOf(page(today, 2, causes = "tugas,nilai", emotions = "lelah"), page(ago(1), 5, causes = "tugas,u:Futsal"), page(ago(2), 0, favorite = true), page(ago(3), 1))
        val i = JournalStats.insight(pages, emptyList(), today, MoodSpan.WEEK)
        assertEquals("tugas" to 2, i.causes.first().let { it.key to it.count })
        assertEquals("Futsal", Causes.label("u:Futsal"))
        assertEquals(listOf(ago(1), ago(2)), i.good)
        assertEquals(4, i.pages)
        assertEquals(2, JournalStats.heavyDays(JournalStats.days(pages, emptyList()), today))
    }

    @Test
    fun saringanTidakMembocorkanYangTerkunci() {
        val pages = listOf(page(today, 2, "Ujian matematika", causes = "tugas", title = "Capek"), page(ago(1), 2, "Rahasia ujian", causes = "tugas", locked = true), page(ago(9), 5, "Pantai **indah**", favorite = true))
        fun found(f: DiaryFilter, open: Boolean = false) = DiaryShelf.filter(pages, f, open).map { it.id }
        val (a, b, c) = pages.map { it.id }
        assertEquals(listOf(a), found(DiaryFilter("ujian")))
        assertEquals(listOf(a, b), found(DiaryFilter("ujian"), open = true))
        assertEquals(listOf(a), found(DiaryFilter(mood = 2)))
        assertEquals(listOf(a), found(DiaryFilter(word = "tugas")))
        assertEquals(listOf(c), found(DiaryFilter(favorite = true)))
        assertEquals(listOf(a, b), found(DiaryFilter(from = ago(3), to = today)))
        assertEquals("tanda markdown tidak ikut", listOf(c), found(DiaryFilter("pantai indah")))
        assertEquals(listOf(a), found(DiaryFilter("kurang baik capek")))
        assertEquals("Capek", DiaryShelf.headline(pages[0]))
        assertEquals("Pantai indah", DiaryShelf.headline(pages[2]))
        assertEquals(listOf("tugas"), DiaryShelf.usedWords(pages))
    }

    @Test
    fun kenanganMenghormatiPilihan() {
        val s = JournalSettings()
        val week = page(ago(7), 5, "Jalan-jalan"); val month = page(20261123, 1, "Hari berat"); val year = page(20251223, 0, "Tanpa mood"); val hidden = page(ago(7), 5, "Terkunci panjang sekali", locked = true)
        val off = page(20261123, 5, "Dikecualikan", recall = false)
        val all = listOf(week, month, year, hidden, off)
        val got = JournalRecall.pick(all, today, s)
        assertEquals(listOf(year.id, week.id), got.map { it.page.id })
        assertTrue("tanpa mood: isinya tidak langsung tampil", got.first().shy)
        assertFalse(got.last().shy)
        assertTrue(month.id in JournalRecall.pick(all, today, s.copy(recallHeavy = true)).map { it.page.id })
        assertTrue(JournalRecall.pick(all, today, s.copy(recall = false)).isEmpty())
        assertEquals(20260228, JournalRecall.monthsBack(20260331, 1))
    }

    @Test
    fun suratDibukaPadaHarinya() {
        assertEquals(listOf(20261230, 20270123, 20270323, 20270623, 20271223), LetterTime.entries.map { it.from(today) })
        val l = FutureLetter(1, "Judul rahasia", "Isi rahasia", 20270323, createdAt = 1, updatedAt = 1)
        assertTrue(Letters.sealed(l, today)); assertFalse(Letters.ready(l, today)); assertTrue(Letters.ready(l, 20270323))
        assertEquals("3 bulan lagi", Letters.until(l, today)); assertEquals("setahun lagi", Letters.until(l.copy(openDay = 20271223), today)); assertEquals("besok", Letters.until(l.copy(openDay = 20261224), today))
        assertFalse("rahasia" in (Letters.RING_TITLE + Letters.RING_BODY).lowercase())
    }

    /** Hari curhatan tersimpan sebagai tanggal, jadi pindah zona waktu tidak menggeser riwayatnya. */
    @Test
    fun gantiZonaWaktu() {
        val home = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
            val pages = listOf(page(20261223, 4), page(20261222, 2))
            val before = JournalStats.insight(pages, emptyList(), 20261223, MoodSpan.WEEK)
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val after = JournalStats.insight(pages, emptyList(), 20261223, MoodSpan.WEEK)
            assertEquals(before.points.map { it.from to it.value }, after.points.map { it.from to it.value })
            // Pergantian jam musim panas tidak menghilangkan atau menggandakan hari.
            assertEquals(20260309, HabitMath.addDays(20260308, 1)); assertEquals(364, HabitMath.lastDays(20261223, 364).toSet().size)
        } finally { TimeZone.setDefault(home) }
    }

    @Test
    fun pilihanTersimpanUtuh() {
        val s = JournalSettings(lockAll = true, inSearch = true, hideRecents = false, recall = false, recallHeavy = true, sceneHours = false)
        assertEquals(s, JournalSettings.decode(s.encode()))
        assertEquals(JournalSettings(), JournalSettings.decode(null))
        assertEquals("u:Les piano", Causes.own("  Les,  piano "))
        assertEquals("tugas", Causes.own("tugas")); assertNull(Causes.own(" , "))
        assertNotNull(Feelings.label("cemas"))
        assertEquals("a,b", Keys.toggle(Keys.toggle("a", "b"), "c").let { Keys.toggle(it, "c") })
    }

    /** Suasana hati dari curhatan terkunci tidak boleh terbaca lewat grafik atau kalender. */
    @Test
    fun lockedPagesDoNotShowInPatterns() {
        val p = JournalPage(id = 5, dayKey = 20261220, at = 1, offsetMin = 420, text = "x", mood = 1, emotions = "kecewa", causes = "teman", locked = true, createdAt = 1, updatedAt = 1)
        val free = p.copy(id = 6, dayKey = 20261221, locked = false, mood = 4)
        val days = JournalStats.days(JournalStats.shielded(listOf(p, free), emptySet()), emptyList())
        assertEquals(null, days[20261220]?.average)
        assertEquals("harinya tetap terlihat pernah ditulisi", 1, days[20261220]?.pages)
        assertEquals(4, days[20261221]?.mood)
        val seen = JournalStats.insight(JournalStats.shielded(listOf(p, free), emptySet()), emptyList(), 20261222, MoodSpan.WEEK)
        assertEquals(1, seen.filled); assertEquals(0, seen.moods[0]); assertEquals(emptyList<String>(), seen.causes.filter { it.count > 1 }.map { it.key })
        assertEquals("1 curhatan terkunci tidak ikut dihitung.", JournalStats.shieldNote(listOf(p, free), emptySet(), 20261222, MoodSpan.WEEK))
        assertEquals(1, JournalStats.days(JournalStats.shielded(listOf(p, free), setOf(5L)), emptyList())[20261220]?.mood)
        assertEquals(null, JournalStats.shieldNote(listOf(p, free), setOf(5L), 20261222, MoodSpan.WEEK))
    }
}
