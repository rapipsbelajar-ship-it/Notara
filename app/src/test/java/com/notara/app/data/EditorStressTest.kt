package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * v2.9: isi editor diuji dengan catatan panjang, ratusan coretan, dan suntingan acak beruntun.
 * Yang diuji di sini otaknya (tanpa layar); mengetik lewat papan ketik sungguhan ada di NoteEditorTest.
 */
class EditorStressTest {

    private class State(var rich: RichText, var ink: InkDoc)

    private fun longText(chars: Int, r: Random): String {
        val words = listOf("tanah", "akar", "daun", "hujan", "pagi", "catatan", "sekolah", "besok", "ingat", "beli", "é", "😀", "**tebal**", "*miring*", "~~coret~~")
        val sb = StringBuilder()
        while (sb.length < chars) {
            sb.append(when (r.nextInt(12)) { 0 -> "- "; 1 -> "- [ ] "; 2 -> "- [x] "; 3 -> "## "; 4 -> "> "; else -> "" })
            repeat(r.nextInt(3, 14)) { sb.append(words[r.nextInt(words.size)]).append(' ') }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun stroke(r: Random, para: Int) = InkDoc.stroke(
        InkTool.entries[r.nextInt(3)], r.nextInt(8), 1f + r.nextInt(12), 393,
        List(r.nextInt(2, 60)) { 20f + it * 3f + r.nextFloat() to r.nextFloat() * 80f }, para, 0f
    )

    @Test
    fun longNoteRoundTrip() {
        val r = Random(9)
        for (size in listOf(50_000, 120_000)) {
            val rich = RichText.parse(longText(size, r))
            assertTrue(rich.text.length > size * 0.7)
            assertEquals(rich.lines.size, rich.text.count { it == '\n' } + 1)
            assertEquals(rich, RichText.parse(rich.toMarkdown()))
        }
    }

    /** 4.000 suntingan acak di catatan 50.000 huruf dengan 400 coretan; tiap langkah bisa diurungkan persis. */
    @Test
    fun thousandsOfEditsAndUndo() {
        val r = Random(29)
        val s = State(RichText.parse(longText(50_000, r)), InkDoc.EMPTY)
        repeat(400) { s.ink = s.ink.plus(stroke(r, r.nextInt(s.rich.lines.size)), 100) }
        val start = s.rich to s.ink
        val history = EditHistory<Pair<RichText, InkDoc>>(limit = 100_000, maxWeight = Int.MAX_VALUE)
        val began = System.nanoTime()
        val steps = 4_000
        repeat(steps) { n ->
            val before = s.rich to s.ink
            val len = s.rich.text.length
            val at = r.nextInt(len + 1)
            when (r.nextInt(10)) {
                in 0..5 -> edit(s, at, 0, listOf("a", "kata ", "\n", "dua\nbaris", "😀")[r.nextInt(5)])
                in 6..7 -> edit(s, at, minOf(r.nextInt(1, 60), len - at), "")
                8 -> { val l = r.nextInt(s.rich.lines.size); s.rich = s.rich.withLines(l..l) { LineAttr(LineKind.entries[r.nextInt(LineKind.entries.size)]) } }
                else -> if (len > 20) { val a = r.nextInt(len - 10); s.rich = s.rich.setStyle(a, a + 10, RichStyle.BOLD, r.nextBoolean()) }
            }
            history.record(before, null, n.toLong())
            assertEquals(s.rich.text.length, s.rich.styles.size)
        }
        val each = (System.nanoTime() - began) / 1e6 / steps
        println("STRESS satu suntingan rata-rata %.3f ms".format(each))
        assertEquals(s.rich.lines.size, s.rich.text.count { it == '\n' } + 1)
        assertEquals(400, s.ink.items.size)
        assertTrue(s.ink.items.all { it.para in 0 until s.rich.lines.size })
        assertTrue("terlalu lambat: $each ms", each < 8)

        val end = s.rich to s.ink
        var now = end
        while (true) now = history.undo(now) ?: break
        assertEquals(start.first, now.first)
        assertEquals(start.second, now.second)
        while (true) now = history.redo(now) ?: break
        assertEquals(end.first, now.first)
        assertEquals(end.second, now.second)
    }

    private fun edit(s: State, at: Int, count: Int, text: String) {
        val e = s.rich.replace(at, count, text)
        s.ink = s.ink.spliced(e.line, e.removedLines, e.insertedLines, e.atLineStart)
        s.rich = e.text
    }

    /** Riwayat catatan panjang tidak memakan memori tanpa batas, tapi tetap menyimpan puluhan langkah. */
    @Test
    fun historyStaysWithinBudget() {
        val h = EditHistory<Int>(limit = 300, weight = { it }, maxWeight = 12_000_000)
        repeat(1_000) { h.record(100_000, null, it.toLong()) }
        var n = 0
        while (h.undo(0) != null) n++
        assertEquals(120, n)
    }

    @Test
    fun hundredsOfStrokesEraseAndEncode() {
        val r = Random(5)
        var doc = InkDoc.EMPTY
        repeat(800) { doc = doc.plus(stroke(r, r.nextInt(40)), 115) }
        repeat(30) { doc = doc.plus(InkSticker("%032x".format(it), 200f, 40f, 128f, 0f, r.nextInt(40), 393), 115) }
        assertEquals(InkLook(inter = true, scale = 115), doc.look)
        assertEquals(doc, InkDoc.decode(doc.encode()))
        val frame = InkFrame(393) { it * 26f }
        val began = System.nanoTime()
        var cut = doc
        repeat(300) { cut = cut.erased(30f + it, 200f + it, 10f, frame) }
        println("STRESS satu gerakan penghapus %.3f ms".format((System.nanoTime() - began) / 1e6 / 300))
        assertEquals(30, cut.stickers.size)
        assertEquals(doc.look, cut.look)
    }

    @Test
    fun oldInkKeepsOldLetters() {
        // Persis seperti yang ditulis Notara 2.8.
        val old = "ink1\ns p 0 20 1 393 100 100 50 0\nk 00ff 100 200 1280 0 2 393"
        val doc = InkDoc.decode(old)
        assertEquals(InkLook.V28, doc.look)
        assertEquals(2, doc.items.size)
        // Disimpan lagi tanpa disentuh: sama persis, jadi masih bisa dibaca 2.8.
        assertEquals(old, doc.encode())
        assertEquals(InkLook.V28, doc.plus(doc.items[0], 130).look)
        assertEquals(393, doc.pageWidth)
        assertEquals(InkDoc.EMPTY, InkDoc.decode("ink1"))
    }

    @Test
    fun highlighterStraightens() {
        val shaky = (0..30).map { 40f + it * 5f to 100f + (it % 3) * 2f }
        val line = InkDoc.straightened(shaky)
        assertEquals(2, line.size)
        assertEquals(line[0].second, line[1].second, 0f)
        assertEquals(190f, line[1].first, 0.01f)
        val circle = (0..30).map { 100f + 40f * kotlin.math.cos(it * 0.2f) to 100f + 40f * kotlin.math.sin(it * 0.2f) }
        assertEquals(circle, InkDoc.straightened(circle))
    }

    @Test
    fun restackKeepsEverything() {
        val r = Random(3)
        val doc = InkDoc(List(5) { stroke(r, 0) })
        val item = doc.items[2]
        assertTrue(doc.restack(item, front = true).items.last() === item)
        assertTrue(doc.restack(item, front = false).items.first() === item)
        assertEquals(5, doc.restack(item, front = true).items.size)
    }
}
