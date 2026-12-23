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
        val s = r.styles[i]
        for (k in i until i + word.length) assertEquals(s, r.styles[k])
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
            val styles = IntArray(n)
            var cur = 0
            for (i in 0 until n) {
                if (rnd.nextInt(3) == 0) cur = rnd.nextInt(16)
                // Tanda kode di dalam kode tidak didukung (gaya kodenya dilepas).
                styles[i] = if (text[i] == '\n') 0 else (if (text[i] == '`') cur and RichStyle.CODE.inv() else cur)
            }
            val rows = text.split('\n')
            var at = 0
            val lines = rows.map { row ->
                var k = LineKind.entries[rnd.nextInt(LineKind.entries.size)]
                // Garis pemisah selalu kosong, dan blok kode tidak punya gaya.
                if (k == LineKind.DIVIDER && row.isNotEmpty()) k = LineKind.TEXT
                if (k == LineKind.CODE) styles.fill(0, at, at + row.length)
                at += row.length + 1
                LineAttr(k, if (k == LineKind.QUOTE || k.isList) rnd.nextInt(3) else 0)
            }
            val r = RichText(text, styles, lines)
            val back = RichText.parse(r.toMarkdown())
            assertEquals("teks untuk '${r.toMarkdown()}'", r.text, back.text)
            assertEquals("baris untuk '${r.toMarkdown()}'", r.lines, back.lines)
            assertTrue("gaya untuk '${r.toMarkdown()}'", r.styles.contentEquals(back.styles))
        }
    }

    /** v3.0. */
    @Test
    fun newBlocksRoundTrip() {
        val md = "1. satu\n2. dua\n  1. anak\n  2. adik\n3. tiga\n\n7. lompat\n---\n```kotlin\nval a = \"**x**\"\n\n- tetap\n```\nselesai"
        val r = RichText.parse(md)
        assertEquals("satu\ndua\nanak\nadik\ntiga\n\nlompat\n\nval a = \"**x**\"\n\n- tetap\nselesai", r.text)
        assertEquals(md, r.toMarkdown())
        assertEquals(listOf(1, 2, 1, 2, 3, 0, 7, 0, 0, 0, 0, 0), r.numbers.toList())
        assertEquals("kotlin", r.lines[8].tag)
        assertEquals(LineKind.DIVIDER, r.lines[7].kind)
        // Pagar yang tidak ditutup adalah tulisan biasa.
        assertEquals("```\nabc", RichText.parse("```\nabc").text)
        assertEquals("```\nabc", RichText.parse("```\nabc").toMarkdown())
        assertEquals(RichText.rows(md).size, r.lines.size)
    }

    @Test
    fun linksRoundTrip() {
        val md = "lihat [**situs** ini](https://a.id/x?y=1) dan [Kalkulus](notara:note/12) ya [bukan] (biasa) [x](y)"
        val r = RichText.parse(md)
        assertEquals("lihat situs ini dan Kalkulus ya [bukan] (biasa) [x](y)", r.text)
        assertEquals(md, r.toMarkdown())
        assertEquals("https://a.id/x?y=1", r.linkAt(8)!!.second)
        assertEquals(6..14, r.linkAt(8)!!.first)
        // Yang diketik sesudah tautan tidak ikut jadi tautan; yang di tengahnya ikut.
        assertEquals("lihat [**situs** ini](https://a.id/x?y=1)! dan", r.replace(15, 0, "!").text.toMarkdown().take(46))
        assertTrue(RichStyle.look(r.replace(8, 0, "z").text.styles[8]).link.isNotEmpty())
        // Teks yang kebetulan berbentuk tautan tetap teks.
        val typed = RichText.EMPTY.replace(0, 0, "[a](https://b.id)", 0).text
        assertEquals(typed, RichText.parse(typed.toMarkdown()))
    }

    @Test
    fun looksSurviveTyping() {
        val r = RichText.parse("satu dua").setLook(0, 4) { it.copy(font = "lora", size = 24) }
        assertEquals("satu dua", r.toMarkdown())
        val t = r.replace(4, 0, "x").text
        assertEquals("lora", RichStyle.look(t.styles[4]).font)
        assertEquals(24, t.common(0, 5) { it.size })
        assertEquals(null, t.common(0, 8) { it.size })
        // Enter di tengah paragraf meneruskan rata tengahnya.
        val c = RichText("ab", IntArray(2), listOf(LineAttr(para = ParaLook(TextAlign.CENTER)))).replace(1, 0, "\n").text
        assertEquals(listOf(TextAlign.CENTER, TextAlign.CENTER), c.lines.map { it.para.align })
        // Mengetik di garis pemisah menjadikannya baris biasa.
        assertEquals("a", RichText.parse("---").replace(0, 0, "a").text.toMarkdown())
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
