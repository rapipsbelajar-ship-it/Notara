package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PushupCounterTest {

    /** Push up dilihat dari samping: siku menekuk dan bahu turun sekitar satu lengan atas. */
    private fun sideFrame(angle: Double): PoseFrame {
        // Bahu turun sebanding tekukan siku (170 -> 0 px, 80 -> 90 px). Lengan atas 100 px.
        val drop = ((170.0 - angle).coerceAtLeast(0.0))
        return PoseFrame(
            elbowAngle = angle, shoulderX = 300.0, shoulderY = 400.0 + drop, upperArm = 100.0,
            noseX = 360.0, noseY = 390.0 + drop
        )
    }

    private val fullRep = listOf(170.0, 160.0, 120.0, 90.0, 80.0, 85.0, 130.0, 165.0)
    /** Diam di atas sebentar sesudah push up terakhir (penghalus sudut butuh 1-2 frame). */
    private val rest = listOf(170.0, 170.0, 170.0)

    @Test
    fun elbowAngleCountsFullReps() {
        val c = PoseRepCounter()
        var t = 0L
        repeat(5) {
            fullRep.forEach { a -> c.feed(sideFrame(a), t); t += 100 }
        }
        rest.forEach { a -> c.feed(sideFrame(a), t); t += 100 }
        assertEquals(5, c.count)
    }

    @Test
    fun shallowDipsDoNotCount() {
        val c = PoseRepCounter()
        var t = 0L
        repeat(5) {
            listOf(170.0, 130.0, 110.0, 130.0, 170.0, 170.0).forEach { a -> c.feed(sideFrame(a), t); t += 100 }
        }
        assertEquals(0, c.count)
        assertEquals(PoseRepCounter.Rejection.SHALLOW, c.lastRejection)
    }

    @Test
    fun tooFastBounceIgnored() {
        val c = PoseRepCounter()
        c.feed(sideFrame(170.0), 0)
        c.feed(sideFrame(80.0), 10)
        c.feed(sideFrame(170.0), 40) // turun hanya 30 ms
        assertEquals(0, c.count)
    }

    @Test
    fun headNodWithGuessedArmsDoesNotCount() {
        // Laporan Apip 2.1: cuma kepala naik turun ikut terhitung. Siku "tebakan" ML Kit
        // ikut berubah, tapi bahu diam dan hidung yang bergerak.
        val c = PoseRepCounter()
        var t = 0L
        repeat(6) {
            fullRep.forEach { a ->
                val nod = (170.0 - a).coerceAtLeast(0.0)
                c.feed(PoseFrame(a, 300.0, 400.0 + nod * 0.05, 100.0, 180.0, 300.0, 380.0 + nod), t)
                t += 100
            }
        }
        rest.forEach { a -> c.feed(PoseFrame(a, 300.0, 400.0, 100.0, 180.0, 300.0, 380.0), t); t += 100 }
        assertEquals(0, c.count)
    }

    @Test
    fun noElbowsMeansNoCount() {
        // Dulu: cadangan lebar bahu saat siku tidak terlihat. Sekarang tidak dihitung.
        val c = PoseRepCounter()
        var t = 0L
        repeat(4) {
            listOf(100.0, 102.0, 115.0, 135.0, 140.0, 132.0, 108.0, 100.0).forEach { s ->
                c.feed(PoseFrame(null, 300.0, 400.0, null, s), t); t += 120
            }
        }
        assertEquals(0, c.count)
        assertEquals(PoseRepCounter.Rejection.NO_ELBOW, c.lastRejection)
    }

    @Test
    fun bodyStillIsRejected() {
        val c = PoseRepCounter()
        var t = 0L
        (fullRep + rest).forEach { a -> c.feed(PoseFrame(a, 300.0, 400.0, 100.0, 180.0), t); t += 100 }
        assertEquals(0, c.count)
        assertEquals(PoseRepCounter.Rejection.BODY_STILL, c.lastRejection)
    }

    @Test
    fun phoneUnderFaceCountsWhenShouldersWiden() {
        // HP di bawah wajah: bahu hampir tidak bergeser di gambar, tapi tampak melebar.
        val c = PoseRepCounter()
        var t = 0L
        repeat(3) {
            fullRep.forEach { a ->
                val span = 200.0 * (1.0 + (170.0 - a).coerceAtLeast(0.0) / 300.0)
                c.feed(PoseFrame(a, 300.0, 400.0, 100.0, span, 300.0, 300.0), t); t += 100
            }
        }
        rest.forEach { a -> c.feed(PoseFrame(a, 300.0, 400.0, 100.0, 200.0, 300.0, 300.0), t); t += 100 }
        assertEquals(3, c.count)
    }

    @Test
    fun elbowsHiddenAtBottomStillCount() {
        // v2.2.1: di posisi bawah siku tertutup badan, tapi bahu jelas turun.
        val c = PoseRepCounter()
        var t = 0L
        repeat(3) {
            listOf(170.0, 160.0, 140.0, 125.0).forEach { a ->
                val drop = 170.0 - a
                c.feed(PoseFrame(a, 300.0, 400.0 + drop * 0.5, 100.0, null, 360.0, 390.0 + drop * 0.5), t); t += 100
            }
            repeat(3) { c.feed(PoseFrame(null, 300.0, 460.0, null, null, 360.0, 450.0), t); t += 100 }
            listOf(150.0, 160.0, 170.0, 170.0).forEach { a ->
                c.feed(PoseFrame(a, 300.0, 400.0, 100.0, null, 360.0, 390.0), t); t += 100
            }
        }
        assertEquals(3, c.count)
    }

    @Test
    fun bentTopCountsOnLooseOnly() {
        // HP di depan: siku tampak tidak pernah lurus (atas 135°), bawah 105°.
        fun run(s: PoseRepCounter.Sensitivity): Int {
            val c = PoseRepCounter(s)
            var t = 0L
            repeat(4) {
                listOf(135.0, 132.0, 120.0, 110.0, 105.0, 108.0, 120.0, 133.0, 135.0, 135.0).forEach { a ->
                    val drop = (135.0 - a) * 1.5
                    c.feed(PoseFrame(a, 300.0, 400.0 + drop, 100.0, null, 330.0, 380.0 + drop), t); t += 100
                }
            }
            return c.count
        }
        assertEquals(4, run(PoseRepCounter.Sensitivity.LOOSE))
        assertEquals(0, run(PoseRepCounter.Sensitivity.STRICT))
    }

    @Test
    fun angleMath() {
        assertEquals(90.0, PoseRepCounter.angle(0.0, 1.0, 0.0, 0.0, 1.0, 0.0)!!, 0.001)
        assertEquals(180.0, PoseRepCounter.angle(-1.0, 0.0, 0.0, 0.0, 1.0, 0.0)!!, 0.001)
        assertEquals(null, PoseRepCounter.angle(0.0, 0.0, 0.0, 0.0, 1.0, 0.0))
        assertEquals(100.0, PoseRepCounter.average(90.0, null, 110.0)!!, 0.001)
    }

    @Test
    fun proximityCounts() {
        val c = ProximityRepCounter()
        var t = 0L
        repeat(3) {
            c.feed(true, t); t += 300
            c.feed(false, t); t += 600
        }
        assertEquals(3, c.count)
        // Sentuhan tangan sangat cepat tidak dihitung.
        c.feed(true, t); c.feed(false, t + 50)
        assertEquals(3, c.count)
    }
}
