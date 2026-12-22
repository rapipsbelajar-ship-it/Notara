package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** v2.8: catatan "langsung jadi" harus bolak-balik ke markdown tanpa kehilangan isi. */
class RichTextTest {

    private fun styleOf(r: RichText, word: String): Int {
        val i = r.text.indexOf(word)
        assertTrue("'$word' tidak ada di '${r.text}'", i >= 0)
        val s = r.styles[i].toInt()
        for (k in i until i + word.length) assertEquals(s, r.styles[k].toInt())
        return s
    }

    @Test
    fun oldNotesShowNoSymbols() {
        val r = RichText.parse("# Judul\n**tebal** dan *miring* ~~coret~~ `kode`\n- [ ] beli\n- [x] sudah\n- titik\n* bintang\n> kutipan\n\nbiasa")
        assertEquals("Judul\ntebal dan miring coret kode\nbeli\nsudah\ntitik\nbintang\nkutipan\n\nbiasa", r.text)
        assertEquals(
            listOf(LineKind.H1, LineKind.TEXT, LineKind.CHECK, LineKind.DONE, LineKind.BULLET, LineKind.BULLET, LineKind.QUOTE, LineKind.TEXT, LineKind.TEXT),
            r.lines.map { it.kind }
        )
        assertEquals(RichStyle.BOLD, styleOf(r, "tebal"))
        assertEquals(RichStyle.ITALIC, styleOf(r, "miring"))
        assertEquals(RichStyle.STRIKE, styleOf(r, "coret"))
        assertEquals(RichStyle.CODE, styleOf(r, "kode"))
        assertEquals(0, styleOf(r, " dan "))
    }

    @Test
    fun oldMarkdownStaysTheSameText() {
        listOf(
            "# Judul\n**tebal** dan *miring*", "- [ ] a\n- [x] b\n  - [ ] anak\n- c", "> kutip", "a ** b", "5 * 3 = 15",
            "`x = a * b`", "teks *", "", "\n\n", "- ", "- [ ] ", "2 ~ 3", "**a *b* c**", "f*** you", "C:\\folder\\x"
        ).forEach { assertEquals(it, RichText.parse(it).toMarkdown()) }
    }

    @Test
    fun literalSymbolsSurvive() {
        fun typed(s: String) = RichText.EMPTY.replace(0, 0, s, 0).text
        listOf("2*3*4 = 24", "**bukan tebal**", "- bukan daftar", "# bukan judul", "- [ ] bukan centang", "a `b` c", "~~x~~", "***", "* * *", "> x", "_x_", "~~~").forEach {
            val r = typed(it)
            val back = RichText.parse(r.toMarkdown())
            assertEquals(it, back.text)
            assertEquals(r, back)
        }
        // Yang tidak ambigu tidak diberi pelindung.
        assertEquals("harga 5*", typed("harga 5*").toMarkdown())
    }

    @Test
    fun randomRoundTrip() {
        val rnd = Random(28)
        val alphabet = "ab *`~-#>[]x "
        repeat(20_000) {
            val n = rnd.nextInt(0, 14)
            val text = String(CharArray(n) { if (rnd.nextInt(9) == 0) '\n' else alphabet[rnd.nextInt(alphabet.length)] })
            val styles = ByteArray(n)
            var cur = 0
            for (i in 0 until n) {
                if (rnd.nextInt(3) == 0) cur = rnd.nextInt(16)
                // Tanda kode di dalam kode tidak didukung (gaya kodenya dilepas).
                styles[i] = if (text[i] == '\n') 0 else (if (text[i] == '`') cur and RichStyle.CODE.inv() else cur).toByte()
            }
            val lines = List(text.count { it == '\n' } + 1) {
                val k = LineKind.entries[rnd.nextInt(LineKind.entries.size)]
                LineAttr(k, if (k == LineKind.TEXT || k.isHeading) 0 else rnd.nextInt(3))
            }
            val r = RichText(text, styles, lines)
            val back = RichText.parse(r.toMarkdown())
            assertEquals("teks untuk '${r.toMarkdown()}'", r.text, back.text)
            assertEquals("baris untuk '${r.toMarkdown()}'", r.lines, back.lines)
            assertTrue("gaya untuk '${r.toMarkdown()}'", r.styles.contentEquals(back.styles))
        }
    }

    @Test
    fun randomEditsKeepShape() {
        val rnd = Random(7)
        var r = RichText.parse("# A\n- satu **dua**\n- [ ] tiga\nempat")
        repeat(5_000) {
            val start = rnd.nextInt(r.text.length + 1)
            val count = rnd.nextInt(minOf(5, r.text.length - start) + 1)
            val add = listOf("", "x", "\n", "ab\ncd", " ")[rnd.nextInt(5)]
            val e = r.replace(start, count, add)
            assertEquals(r.text.substring(0, start) + add + r.text.substring(start + count), e.text.text)
            assertEquals(r.lines.size - e.removedLines + e.insertedLines, e.text.lines.size)
            r = if (e.text.text.length > 400) RichText.parse("- a\n- b") else e.text
        }
    }

    @Test
    fun keyboardReplacingWholeWordKeepsStyle() {
        // B ditekan, lalu papan ketik mengirim "f", "fo", "for" sebagai pengganti kata utuh.
        var r = RichText.EMPTY.replace(0, 0, "f", RichStyle.BOLD).text
        r = r.replace(0, 1, "fo").text
        r = r.replace(0, 2, "for").text
        assertEquals("**for**", r.toMarkdown())
        // B dimatikan: huruf berikutnya biasa.
        r = r.replace(3, 0, " x", 0).text
        assertEquals("**for** x", r.toMarkdown())
    }

    @Test
    fun enterContinuesLists() {
        val r = RichText.parse("- [x] susu")
        val e = r.replace(4, 0, "\n")
        assertEquals("- [x] susu\n- [ ] ", e.text.toMarkdown())
        // Enter di awal judul: judulnya turun utuh.
        val h = RichText.parse("# Judul").replace(0, 0, "\n")
        assertEquals("\n# Judul", h.text.toMarkdown())
        assertTrue(h.atLineStart)
        // Hapus ganti baris: baris yang teksnya tersisa menentukan jenisnya.
        assertEquals("- [ ] b", RichText.parse("\n- [ ] b").replace(0, 1, "").text.toMarkdown())
        assertEquals("# ab", RichText.parse("# a\n- b").replace(1, 1, "").text.toMarkdown())
    }

    @Test
    fun stylesAndInsert() {
        val r = RichText.parse("satu dua")
        assertEquals("satu **dua**", r.setStyle(5, 8, RichStyle.BOLD, true).toMarkdown())
        assertFalse(r.hasStyle(5, 8, RichStyle.BOLD))
        val pasted = RichText.parse("").insert(0, 0, RichText.parse("# H\n- **a**\n- b"))
        assertEquals("# H\n- **a**\n- b", pasted.text.toMarkdown())
        assertEquals("satu X\n- **a** dua", RichText.parse("satu dua").insert(5, 0, RichText.parse("X\n- **a** ")).text.toMarkdown())
        assertEquals("**b", RichText.parse("a**b").slice(1, 4).toMarkdown())
    }

    @Test
    fun plainForSharing() {
        assertEquals("Belanja\n☑ beras\n☐ gula\n• catatan tebal", RichText.plain("# Belanja\n- [x] beras\n- [ ] gula\n- catatan **tebal**"))
    }

    @Test
    fun typedPrefixes() {
        assertEquals(LineKind.BULLET, RichText.typedPrefix(LineKind.TEXT, "- "))
        assertEquals(LineKind.CHECK, RichText.typedPrefix(LineKind.BULLET, "[ ] "))
        assertEquals(null, RichText.typedPrefix(LineKind.TEXT, "a- "))
    }
}
