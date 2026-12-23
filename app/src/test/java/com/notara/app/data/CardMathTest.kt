package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardMathTest {
    private val now = 1_790_000_000_000L
    private fun of(md: String, vararg tables: TableData) = CardMath.suggest(RichText.parse(md), tables.toList())
    private fun List<CardDraft>.pairs() = map { it.front to it.back }

    @Test fun `ingat makin jarang ditanya, lupa mulai lagi`() {
        var c = Flashcard(id = 1, front = "a", back = "b")
        val boxes = (1..7).map { c = CardMath.answer(c, true, now); c.box }
        assertEquals(listOf(1, 2, 3, 4, 5, 5, 5), boxes)
        assertEquals(CalendarMath.addDays(CalendarMath.startOfDay(now), 30), c.dueAt)
        c = CardMath.answer(c, false, now)
        assertEquals(0, c.box); assertEquals(now + 600_000, c.dueAt); assertEquals(1, c.lapses); assertEquals(8, c.reviews)
        assertEquals("besok", CardMath.nextLabel(c))
        assertEquals("3 hari lagi", CardMath.nextLabel(c.copy(box = 1)))
    }

    @Test fun `yang jatuh tempo urut dari yang paling lama menunggu`() {
        val cards = listOf(1L to now + 5, 2L to now - 5, 3L to now - 50, 4L to now).map { (id, at) -> Flashcard(id = id, front = "f$id", back = "b", dueAt = at) }
        assertEquals(listOf(3L, 2L, 4L), CardMath.due(cards, now).map { it.id })
    }

    @Test fun `definisi, istilah, dan pasangan jadi kartu`() {
        val p = of("Fotosintesis adalah proses tumbuhan membuat makanan\nOsmosis: perpindahan air lewat membran\nmitokondria → penghasil energi\nIbu kota Prancis = Paris\nRapat jam 10:30 di kelas\nhttps://contoh.id/a").pairs()
        assertEquals(
            listOf(
                "Apa itu Fotosintesis?" to "proses tumbuhan membuat makanan", "Osmosis" to "perpindahan air lewat membran",
                "mitokondria" to "penghasil energi", "Ibu kota Prancis" to "Paris"
            ), p
        )
    }

    @Test fun `pertanyaan mengambil jawaban di bawahnya sampai baris kosong`() {
        val p = of("Kapan Indonesia merdeka?\n17 Agustus 1945\ndi Jakarta\n\nSiapa penjahit bendera?\n\nCatatan lain saja").pairs()
        assertEquals(listOf("Kapan Indonesia merdeka?" to "17 Agustus 1945\ndi Jakarta"), p)
    }

    @Test fun `judul dan daftar jadi satu kartu, kecuali daftarnya sudah berpasangan`() {
        assertEquals(listOf("Ciri mamalia" to "• Berambut\n• Menyusui"), of("## Ciri mamalia\n- Berambut\n- Menyusui").pairs())
        assertEquals(listOf("cat" to "kucing", "dog" to "anjing"), of("## Kosakata\n- cat = kucing\n- dog = anjing").pairs())
    }

    @Test fun `teks yang distabilo dikosongkan`() {
        val t = RichText.parse("Sel darah merah mengangkut oksigen ke seluruh tubuh")
        val at = t.text.indexOf("oksigen")
        val marked = t.setLook(at, at + 7) { it.copy(mark = 3) }
        assertEquals(listOf("Sel darah merah mengangkut _____ ke seluruh tubuh" to "oksigen"), CardMath.suggest(marked).pairs())
        // Semuanya distabilo: tidak ada petunjuk tersisa.
        assertTrue(CardMath.suggest(t.setLook(0, t.text.length) { it.copy(mark = 3) }).isEmpty())
    }

    @Test fun `tabel dua kolom tanpa kepala, dan yang kembar satu saja`() {
        val table = TableData(listOf(listOf("Unsur", "Simbol"), listOf("Emas", "Au"), listOf("Besi", "Fe"), listOf("", "x")))
        assertEquals(listOf("Emas" to "Au", "Besi" to "Fe"), of("Emas: Au", table).pairs())
    }

    @Test fun `tulisan biasa tidak dipaksa jadi kartu`() {
        assertTrue(of("Hari ini cuacanya cerah sekali dan aku jalan ke pasar.\n- beli telur\n- beli sabun\n```\na = b\n```").none { it.front == "a" })
        assertFalse(of("halo").any())
    }
}
