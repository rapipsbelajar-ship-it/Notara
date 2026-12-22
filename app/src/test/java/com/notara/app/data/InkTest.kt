package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.8: coretan & stiker di halaman catatan. */
class InkTest {
    private fun line(para: Int, y: Float = 5f) =
        InkDoc.stroke(InkTool.MARKER, 1, 4f, 393, (0..50).map { it * 2f to y }, para, 0f)
    private fun sticker(para: Int) = InkSticker("abc123", 100f, 20.5f, 120f, -15f, para, 393)
    private fun paras(d: InkDoc) = d.items.map { it.para }

    @Test
    fun roundTrip() {
        val doc = InkDoc(listOf(line(0), sticker(3), line(InkItem.HEADER, -7.3f)))
        assertEquals(doc, InkDoc.decode(doc.encode()))
        assertTrue(InkDoc.decode(null).isEmpty)
        assertTrue(InkDoc.decode("rusak").isEmpty)
        // Satu baris rusak tidak menghilangkan yang lain.
        assertEquals(2, InkDoc.decode(doc.encode() + "\ns p x\nz masa depan").items.size - 1)
    }

    @Test
    fun followsTextAbove() {
        val doc = InkDoc(listOf(line(0), line(2), sticker(4)))
        assertEquals(listOf(0, 4, 6), paras(doc.spliced(1, 0, 2, false)))
        // Enter di awal baris 2: barisnya turun, coretannya ikut.
        assertEquals(listOf(0, 3, 5), paras(doc.spliced(2, 0, 1, true)))
        // Enter di tengah/akhir baris 2: coretannya tetap.
        assertEquals(listOf(0, 2, 5), paras(doc.spliced(2, 0, 1, false)))
        // Baris 1-2 digabung: coretan pindah ke baris 1 dan turun sejauh jaraknya.
        val merged = doc.spliced(1, 1, 0, false) { 30f }
        assertEquals(listOf(0, 1, 3), paras(merged))
        assertEquals(35f, (merged.items[1] as InkStroke).top, 0.01f)
        assertSame(doc, doc.spliced(1, 0, 0, false))
    }

    @Test
    fun remapFromLaptop() {
        val doc = InkDoc(listOf(line(0), line(1), line(3)))
        assertEquals(listOf(0, 1, 5), paras(doc.remapped("a\nb\nc\nd", "a\nb\nx\ny\nc\nd")))
        assertEquals(listOf(0, 1, 2), paras(doc.remapped("a\nb\nc\nd", "a\nB\nd")))
        assertEquals(listOf(0, 0, 0), paras(doc.remapped("a\nb\nc\nd", "")))
        assertEquals(listOf(2, 0, 1), paras(InkDoc(listOf(line(0), line(1), line(2))).reordered(listOf(1, 2, 0))))
    }

    @Test
    fun eraserSplitsStroke() {
        val frame = InkFrame(393) { it * 100f }
        val doc = InkDoc(listOf(line(1), sticker(1)))
        val cut = doc.erased(50f, 105f, 6f, frame)
        assertEquals(3, cut.items.size)
        val (a, b) = cut.items.filterIsInstance<InkStroke>()
        assertTrue(a.right < 43f && b.left > 57f)
        assertSame(doc, doc.erased(50f, 5f, 6f, frame))
        // Dua titik berjauhan (garis lurus cepat) tetap bisa dipotong di tengah.
        val fast = InkDoc(listOf(InkDoc.stroke(InkTool.PEN, 0, 2f, 393, listOf(0f to 0f, 200f to 0f), 0, 0f)))
        assertEquals(2, fast.erased(100f, 0f, 8f, frame).items.size)
    }

    @Test
    fun narrowerScreenShrinks() {
        val f = InkFrame(360) { 0f }
        assertEquals(360f / 393f, f.scale(line(0)), 0.001f)
        assertEquals(1f, InkFrame(800) { 0f }.scale(line(0)), 0f)
    }

    @Test
    fun undoRedo() {
        val h = EditHistory<String>()
        h.record("", "ketik", 0); h.record("a", "ketik", 100); h.record("ab", "ketik", 200)
        h.record("abc", null, 300)
        assertEquals("abc", h.undo("abc!"))
        assertEquals("", h.undo("abc"))
        assertNull(h.undo(""))
        assertEquals("abc", h.redo(""))
        assertEquals("abc!", h.redo("abc"))
        assertNull(h.redo("abc!"))
        h.undo("abc!")
        h.record("abc", null, 400)
        assertTrue(!h.canRedo)
    }
}
