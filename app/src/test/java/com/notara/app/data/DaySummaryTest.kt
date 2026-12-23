package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DaySummaryTest {
    private fun next(title: String, time: String? = "14.00", left: Int? = 180) = DaySummary.Next(title, time, left)

    @Test
    fun `menyebut yang terdekat`() {
        assertEquals("Tiga hal lagi hari ini. Yang terdekat Rapat OSIS, pukul 14.00.", DaySummary.of(3, 0, 0, next("Rapat OSIS")))
        assertEquals("Tinggal Bayar listrik, 25 menit lagi.", DaySummary.of(1, 4, 0, next("Bayar listrik.", left = 25)))
        assertEquals("Tinggal Futsal, sekarang.", DaySummary.of(1, 0, 0, next("Futsal", left = 0)))
        assertEquals("Tinggal Ulang tahun Rina, sepanjang hari.", DaySummary.of(1, 0, 0, next("Ulang tahun Rina", null, null)))
    }

    @Test
    fun `hari kosong, selesai, dan terlewat`() {
        assertEquals("Belum ada rencana hari ini.", DaySummary.of(0, 0, 0, null))
        assertEquals("Semua rencana hari ini sudah lewat.", DaySummary.of(0, 3, 0, null))
        assertEquals("Dua pengingat terlewat.", DaySummary.of(0, 0, 2, null))
        assertEquals("Semua rencana hari ini sudah lewat. 12 pengingat terlewat.", DaySummary.of(0, 1, 12, null))
    }
}
