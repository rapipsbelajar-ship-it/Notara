package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.9: menyatukan editor HP dengan perubahan dari laptop tanpa kehilangan tulisan. */
class NoteMergeTest {
    private val start = Note(id = 7, title = "Rapat", content = "satu\ndua", folder = "Kerja", tags = "a,b", createdAt = 100, updatedAt = 200)
    private val base = NoteBase.of(start)

    @Test
    fun phoneOnly() {
        val r = NoteMerge.merge(base, start.copy(content = "satu\ndua\ntiga", updatedAt = 300), start)
        assertEquals("satu\ndua\ntiga", r.note.content)
        assertEquals(300, r.note.updatedAt)
        assertNull(r.copy)
        assertFalse(r.storedContent)
    }

    @Test
    fun differentPartsAreCombined() {
        val laptop = start.copy(content = "satu\ndua dari laptop", updatedAt = 250)
        val r = NoteMerge.merge(base, start.copy(title = "Rapat OSIS", folder = "Sekolah", updatedAt = 300), laptop)
        assertEquals("Rapat OSIS", r.note.title)
        assertEquals("Sekolah", r.note.folder)
        assertEquals("satu\ndua dari laptop", r.note.content)
        assertTrue(r.storedContent)
        assertNull(r.copy)
        // Sebaliknya: laptop mengganti judul, HP mengganti isi.
        val s = NoteMerge.merge(base, start.copy(content = "baru"), start.copy(title = "Judul laptop", pinned = true))
        assertEquals("Judul laptop", s.note.title)
        assertEquals("baru", s.note.content)
        assertTrue(s.note.pinned)
    }

    @Test
    fun bothChangedKeepsBoth() {
        val laptop = start.copy(content = "versi laptop", pinned = true)
        val r = NoteMerge.merge(base, start.copy(content = "versi HP"), laptop)
        assertEquals("versi HP", r.note.content)
        assertEquals(7, r.note.id)
        assertEquals("versi laptop", r.copy!!.content)
        assertEquals(0, r.copy!!.id)
        assertEquals("Rapat (versi laptop)", r.copy!!.title)
        assertFalse(r.copy!!.pinned)
        // Kebetulan sama: tidak perlu salinan.
        assertNull(NoteMerge.merge(base, start.copy(content = "sama"), start.copy(content = "sama")).copy)
        // Laptop mengosongkan isinya: tidak ada yang perlu disimpan terpisah.
        assertNull(NoteMerge.merge(base, start.copy(content = "versi HP"), start.copy(content = " ")).copy)
    }

    @Test
    fun trashAndMissingRows() {
        val trashed = start.copy(deletedAt = 999)
        assertEquals(999, NoteMerge.merge(base, start.copy(content = "x"), trashed).note.deletedAt)
        assertEquals("x", NoteMerge.merge(base, start.copy(content = "x"), null).note.content)
        assertEquals("x", NoteMerge.merge(null, start.copy(content = "x"), start).note.content)
    }

    /** Simpan beruntun: simpanan sendiri tidak pernah dikira datang dari laptop. */
    @Test
    fun ownSavesNeverSplit() {
        var stored = start
        var known = base
        repeat(50) { i ->
            val mine = stored.copy(content = stored.content + "\nbaris $i")
            val r = NoteMerge.merge(known, mine, stored)
            assertNull(r.copy)
            stored = r.note
            known = NoteBase.of(r.note)
        }
        assertEquals(52, stored.content.lines().size)
    }

    @Test
    fun saveClock() {
        val c = SaveClock(idle = 1_000, max = 5_000)
        assertEquals(1_000, c.touched(10_000))
        assertEquals(1_000, c.touched(13_900))
        // Terus mengetik: tetap disimpan paling lama lima detik setelah huruf pertama.
        assertEquals(100, c.touched(14_900))
        assertEquals(0, c.touched(15_500))
        c.saved()
        assertEquals(1_000, c.touched(16_000))
    }

    @Test
    fun pageSpec() {
        // Layar tegak biasa, belum dicoret.
        assertEquals(PageSpec(393, 1f), PageSpec.of(0, false, 393, 393))
        // Mendatar: baris tidak melebar tanpa batas; mulai mencoret = selebar layar tegak.
        assertEquals(PageSpec(640, 1f), PageSpec.of(0, false, 852, 393))
        assertEquals(PageSpec(393, 1f), PageSpec.of(0, true, 852, 393))
        // Halaman bercoret tetap selebar saat dicoret di layar yang lebih lebar.
        assertEquals(PageSpec(393, 1f), PageSpec.of(393, false, 852, 393))
        // HP lebih sempit: seluruh halaman mengecil bersama-sama.
        assertEquals(PageSpec(360, 360f / 393f), PageSpec.of(393, false, 360, 360))
        // Dicoret mendatar di 2.8 lalu dibuka tegak: terlalu kecil bila dikecilkan, jadi ditata ulang.
        assertEquals(PageSpec(393, 1f), PageSpec.of(852, false, 393, 393))
    }
}
