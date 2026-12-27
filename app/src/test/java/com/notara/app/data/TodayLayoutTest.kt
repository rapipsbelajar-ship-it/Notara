package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayLayoutTest {
    @Test
    fun `rencana dan kebiasaan jadi prioritas bawaan tanpa menghapus bagian`() {
        val layout = TodayLayout.parse(null)
        assertEquals(listOf(TodayPart.AGENDA, TodayPart.HABITS), layout.visible.take(2))
        assertEquals(TodayPart.entries.toSet(), layout.visible.toSet())
        val custom = "CAPTURE,-MONEY,AGENDA,HABITS,STUDY,-MOOD,PLANT"
        assertEquals(custom, TodayLayout.parse(custom).encode())
    }

    @Test
    fun `urutan dan yang disembunyikan bertahan setelah disimpan`() {
        val l = TodayLayout.Default.move(TodayPart.MONEY.ordinal, 0).show(TodayPart.MOOD, false)
        val back = TodayLayout.parse(l.encode())
        assertEquals(l, back)
        assertEquals(TodayPart.MONEY, back.visible.first())
        assertTrue(TodayPart.MOOD !in back.visible)
    }

    @Test
    fun `simpanan rusak atau dari versi lain tetap memuat semua bagian`() {
        assertEquals(TodayLayout.Default, TodayLayout.parse(null))
        assertEquals(TodayLayout.Default, TodayLayout.parse(""))
        val odd = TodayLayout.parse("MONEY,-ENTAH,HABITS,HABITS")
        assertEquals(TodayPart.entries.toSet(), odd.order.toSet())
        assertEquals(TodayPart.entries.size, odd.order.size)
    }

    @Test
    fun `pindah di luar batas tidak mengubah apa pun`() {
        assertEquals(TodayLayout.Default, TodayLayout.Default.move(0, 99))
        assertEquals(TodayLayout.Default, TodayLayout.Default.move(-1, 2))
    }
}
