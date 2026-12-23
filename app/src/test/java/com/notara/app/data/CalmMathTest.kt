package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalmMathTest {
    @Test
    fun napasBerurutanDanDaunnyaMengikuti() {
        assertEquals(CalmMath.Breath.IN, CalmMath.breath(0).first)
        assertEquals(CalmMath.Breath.IN, CalmMath.breath(3_999).first)
        assertEquals(CalmMath.Breath.HOLD, CalmMath.breath(4_000).first)
        assertEquals(CalmMath.Breath.OUT, CalmMath.breath(8_000).first)
        assertEquals(CalmMath.Breath.IN, CalmMath.breath(14_000).first)
        assertEquals(0.55f, CalmMath.bloom(0), 0.001f)
        assertEquals(1f, CalmMath.bloom(4_000), 0.001f)
        assertEquals(1f, CalmMath.bloom(7_900), 0.001f)
        assertTrue(CalmMath.bloom(13_900) < 0.57f)
        // Tidak pernah melompat: dua gambar berurutan selalu berdekatan.
        for (t in 0..28_000 step 33) assertTrue(kotlin.math.abs(CalmMath.bloom(t + 33L) - CalmMath.bloom(t.toLong())) < 0.02f)
    }

    @Test
    fun kalimatBergantianSampaiAkhir() {
        val total = 5 * 60_000L
        val seen = (0..total step 1_000).map { CalmMath.line(CalmMath.URGE, it, total) }.distinct()
        assertEquals(CalmMath.URGE, seen)
        assertEquals("", CalmMath.line(emptyList(), 10, total))
    }

    @Test
    fun lamanyaNaikTurunDiPilihanYangAda() {
        assertEquals(7, CalmMath.step(5, 1))
        assertEquals(3, CalmMath.step(5, -1))
        assertEquals(2, CalmMath.step(2, -1))
        assertEquals(30, CalmMath.step(30, 1))
        assertEquals(7, CalmMath.step(6, 0))
        assertTrue(CalmMath.DEFAULT_MINUTES in CalmMath.MINUTES)
    }

    /** Pengaturan dari 3.1 dan sebelumnya. */
    @Test
    fun pengaturanPushUpLamaJadiMeditasi() {
        assertEquals(UnlockWay.CALM, UnlockWay.of("PUSHUP"))
        assertEquals(UnlockWay.CALM, UnlockWay.of(null))
        assertEquals(UnlockWay.PIN, UnlockWay.of("PIN"))
        assertEquals(UnlockWay.EITHER, UnlockWay.of("EITHER"))
    }

    /** Apa pun yang tersimpan, dengan atau tanpa PIN, selalu ada jalan keluar. */
    @Test
    fun selaluAdaCaraMembukaKunci() {
        listOf("PUSHUP", "PIN", "EITHER", "CALM", null, "", "aneh").forEach { stored ->
            assertTrue(UnlockWay.of(stored).offers(hasPin = false) == listOf(UnlockWay.CALM))
            assertTrue(UnlockWay.of(stored).offers(hasPin = true).isNotEmpty())
        }
        assertEquals(listOf(UnlockWay.PIN), UnlockWay.of("PIN").offers(true))
        assertEquals(listOf(UnlockWay.CALM, UnlockWay.PIN), UnlockWay.of("EITHER").offers(true))
        assertEquals(listOf(UnlockWay.CALM), UnlockWay.of("PUSHUP").offers(true))
    }
}
