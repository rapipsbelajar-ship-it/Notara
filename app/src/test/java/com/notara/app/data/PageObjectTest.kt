package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/** v3.0: gambar, tabel, dan format catatan yang disimpan di luar markdown. */
class PageObjectTest {
    private fun near(a: Float, b: Float, slack: Float = 0.6f) = assertTrue("$a != $b", abs(a - b) <= slack)

    private val image = InkObject(3, ObjectKind.IMAGE, ref = 44, native = 1.5f, aspect = 1.5f, size = 0.75f, para = 1, caption = "Peta 100% baru\nsekali")

    @Test
    fun objectsRoundTrip() {
        val table = TableData(listOf(listOf("Kata", "Arti"), listOf("a b", "50%\nya"), listOf("", "é ق"))).encode()
        val doc = InkDoc(
            listOf(
                image.copy(rotation = -12.5f, crop = Crop(0.1f, 0.2f, 0.9f, 1f), free = true, align = TextAlign.END),
                InkObject(4, ObjectKind.TABLE, text = table, aspect = 2f, para = -1),
                InkObject(5, ObjectKind.MATH, ObjectPlace.FRONT, text = "\\frac{a b}{c}", x = 120.5f, y = -30f, size = 140f, page = 360),
                InkStroke(InkTool.FOUNTAIN, -0x10000, 3f, 1, 0, intArrayOf(10, 40, 90), intArrayOf(5, 9, 2), 80, 3, intArrayOf(60, 100, 40)),
                InkStroke(InkTool.PEN, 2, 3f, 1, 360, intArrayOf(10, 40), intArrayOf(5, 9))
            ),
            InkLook(true, 110), setOf(9L, 7L)
        )
        assertEquals(doc, InkDoc.decode(doc.encode()))
        assertEquals(TableData.decode(table).rows[1][1], "50%\nya")
        // Notara 2.9 hanya mengenal baris s, k, dan v: selain itu tidak boleh memakai huruf yang sama.
        assertEquals(1, doc.encode().lines().count { it.startsWith("s ") })
        assertEquals(360, doc.pageWidth)
        assertEquals(0, InkDoc(listOf(image)).pageWidth)
    }

    @Test
    fun strokesFollowTheirImage() {
        fun box(o: InkObject, cx: Float, cy: Float, w: Float) = ObjectBox(o, cx, cy, w, w / o.aspect)
        val b = box(image, 180f, 200f, 300f)
        val points = listOf(100f to 150f, 180f to 200f, 260f to 240f)
        val s = InkDoc.hosted(InkDoc.stroke(InkTool.PEN, 1, 4f, 360, points, 0, 0f), b, points, 4f)
        // Titik tengah gambar tetap di tengah gambar setelah dipindah, diputar, dan dikecilkan.
        val moved = box(image.copy(rotation = 90f, crop = Crop(0f, 0f, 1f, 1f)), 90f, 500f, 150f)
        val frame = InkFrame(360, { if (it == 3) moved else null }) { 0f }
        val now = frame.points(s)
        near(now[1].first, 90f); near(now[1].second, 500f)
        // Kiri atas gambar menjadi kanan atas setelah diputar seperempat, dengan jarak setengahnya.
        near(now[0].first, 90f + 25f); near(now[0].second, 500f - 40f)
        near(frame.unit(s) * s.width, 2f, 0.05f)
        // Penghapus mengenai coretan di tempat barunya.
        val doc = InkDoc(listOf(image, s))
        assertEquals(1, doc.erased(90f, 500f, 6f, frame, whole = true).items.size)
        assertEquals(2, doc.erased(300f, 100f, 6f, frame).items.size)
        assertTrue(doc.remove(3).items.isEmpty())
    }

    @Test
    fun imagesAreNeverStretched() {
        val free = image.copy(free = true, aspect = 0.5f, crop = Crop(0.1f, 0f, 0.9f, 1f))
        val shown = free.shown()
        // Bagian yang tampil punya bentuk yang sama dengan kotaknya.
        near(image.native * shown.width / shown.height, 0.5f, 0.01f)
        near((shown.left + shown.right) / 2, 0.5f, 0.001f)
        val turned = image.copy(size = 1f, rotation = 90f).measure(300f, 1f)
        near(turned.boundW, 200f, 101f)
        assertTrue(turned.boundW <= 300.5f)
        near(turned.w / turned.h, 1.5f, 0.01f)
    }

    @Test
    fun inlineObjectsStayBelowTheirParagraph() {
        val doc = InkDoc(listOf(image))
        // Enter di tengah paragraf 1: gambar tetap di bawah potongan keduanya.
        assertEquals(2, doc.spliced(1, 0, 1, false).items[0].para)
        assertEquals(1, doc.spliced(1, 1, 0, false).items[0].para)
        assertEquals(0, doc.spliced(0, 1, 0, false).items[0].para)
        assertEquals(1, doc.spliced(3, 0, 2, false).items[0].para)
        val r = doc.reserves(300f, 1f)
        near(r.getValue(1), 225f / 1.5f + 24f + 20f, 0.1f)
        assertEquals(setOf(44L), doc.photos)
        assertNull(doc.obj(9))
    }

    @Test
    fun formatRoundTrip() {
        val rnd = Random(30)
        val looks = listOf(CharLook.NONE, CharLook("lora"), CharLook("caveat", 28, 700, 5, 3, 4), CharLook(size = 12, color = -0x112233))
        repeat(300) {
            val text = List(6) { "baris nomor $it " + "kata ".repeat(rnd.nextInt(4)) }.joinToString("\n")
            val styles = IntArray(text.length)
            var cur = 0
            for (i in text.indices) {
                if (rnd.nextInt(6) == 0) cur = RichStyle.withLook(rnd.nextInt(32) and RichStyle.CODE.inv(), looks[rnd.nextInt(looks.size)])
                styles[i] = if (text[i] == '\n') 0 else cur
            }
            val lines = List(6) { LineAttr(para = ParaLook(TextAlign.entries[rnd.nextInt(3)], listOf(0, 150)[rnd.nextInt(2)], rnd.nextInt(3) * 4)) }
            val rich = RichText(text, styles, lines)
            val sheet = NoteSheet(TextBase("nunito", 18, 500, 2, 130, 6, 5, true), Paper(PaperKind.CORNELL, PaperTone.CREAM, 30, false))
            val (back, page) = NoteFormat.decode(NoteFormat.encode(rich, sheet), RichText.parse(rich.toMarkdown()))
            assertEquals(rich, back)
            assertEquals(sheet, page)
        }
        assertEquals("", NoteFormat.encode(RichText.parse("**a** [b](https://c.id)"), NoteSheet.NONE))
    }

    @Test
    fun formatSurvivesEditsElsewhere() {
        val rich = RichText.parse("satu\ndua\ntiga").setLook(5, 8) { it.copy(font = "lora") }
        val format = NoteFormat.encode(rich, NoteSheet.NONE)
        // Dari laptop: baris baru di atas, dan "tiga" berubah.
        val (now, _) = NoteFormat.decode(format, RichText.parse("nol\nsatu\ndua\ntiga lagi"))
        assertEquals("lora", RichStyle.look(now.styles[now.text.indexOf("dua")]).font)
        assertEquals("", RichStyle.look(now.styles[now.text.indexOf("tiga")]).font)
        // Format yang rusak tidak pernah merusak isinya.
        assertEquals("a", NoteFormat.decode("fmt1\nr x y\nr 0 0 9 9\nb", RichText.parse("a")).first.text)
    }

    @Test
    fun tables() {
        val t = TableData(listOf(listOf("A", "B"), listOf("1", "2|3")))
        assertEquals("| A | B |\n| --- | --- |\n| 1 | 2\\|3 |", t.toMarkdown())
        val more = t.addRow(9).addColumn(1).with(2, 1, "x")
        assertEquals(listOf("", "x", ""), more.rows[2])
        assertEquals(t, more.removeRow(2).removeColumn(1))
        assertEquals(TableData.empty(), TableData.decode(""))
    }
}
