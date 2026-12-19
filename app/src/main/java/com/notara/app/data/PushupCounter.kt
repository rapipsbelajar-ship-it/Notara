package com.notara.app.data

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * v2.1: penghitung push up dari pose kamera (diuji unit test, tanpa Android).
 *
 * Dua sinyal, dipakai yang tersedia di tiap frame:
 * 1. Sudut siku (bahu-siku-pergelangan). Turun bila < [DOWN_ANGLE], naik bila > [UP_ANGLE].
 * 2. Bila siku tidak terlihat (HP di lantai di bawah wajah): lebar bahu di gambar.
 *    Makin dekat ke HP (posisi turun) bahu tampak makin lebar dibanding posisi atas.
 *
 * Satu push up = turun lalu naik lagi, minimal [MIN_REP_MS] sejak push up sebelumnya
 * dan minimal [MIN_DOWN_MS] di posisi bawah (agar goyangan kecil tidak terhitung).
 */
class PoseRepCounter {
    var count = 0
        private set
    var isDown = false
        private set

    private var downSince = 0L
    private var lastRep = -MIN_REP_MS
    private var baseSpan = 0.0

    /** Kembalikan true bila frame ini menyelesaikan satu push up. */
    fun feed(elbowAngle: Double?, shoulderSpan: Double?, timeMs: Long): Boolean {
        val down: Boolean? = when {
            elbowAngle != null -> when {
                elbowAngle < DOWN_ANGLE -> true
                elbowAngle > UP_ANGLE -> false
                else -> null
            }
            shoulderSpan != null && shoulderSpan > 0 -> spanState(shoulderSpan)
            else -> null
        }
        if (down == null) return false
        if (down && !isDown) {
            isDown = true
            downSince = timeMs
            return false
        }
        if (!down && isDown) {
            isDown = false
            if (timeMs - downSince >= MIN_DOWN_MS && timeMs - lastRep >= MIN_REP_MS) {
                lastRep = timeMs
                count++
                return true
            }
        }
        return false
    }

    private fun spanState(span: Double): Boolean? {
        if (baseSpan <= 0) {
            baseSpan = span
            return false
        }
        // Posisi atas = bahu tampak paling sempit. Patokan pelan-pelan ikut naik
        // bila HP digeser, dan langsung turun bila ada yang lebih sempit.
        if (span < baseSpan) baseSpan = span else if (!isDown) baseSpan += (span - baseSpan) * 0.02
        val ratio = span / baseSpan
        return when {
            ratio > SPAN_DOWN -> true
            ratio < SPAN_UP -> false
            else -> null
        }
    }

    fun reset() {
        count = 0
        isDown = false
        downSince = 0
        lastRep = -MIN_REP_MS
        baseSpan = 0.0
    }

    companion object {
        const val DOWN_ANGLE = 100.0
        const val UP_ANGLE = 150.0
        const val SPAN_DOWN = 1.28
        const val SPAN_UP = 1.10
        const val MIN_DOWN_MS = 120L
        const val MIN_REP_MS = 450L

        /** Sudut di titik b (derajat) dari tiga titik a-b-c. Null bila titiknya berimpit. */
        fun angle(ax: Double, ay: Double, bx: Double, by: Double, cx: Double, cy: Double): Double? {
            val v1x = ax - bx
            val v1y = ay - by
            val v2x = cx - bx
            val v2y = cy - by
            val n1 = sqrt(v1x * v1x + v1y * v1y)
            val n2 = sqrt(v2x * v2x + v2y * v2y)
            if (n1 < 1e-6 || n2 < 1e-6) return null
            val cos = ((v1x * v2x + v1y * v2y) / (n1 * n2)).coerceIn(-1.0, 1.0)
            return Math.toDegrees(acos(cos))
        }

        /** Rata-rata sudut yang ada (kiri/kanan), null bila tidak ada. */
        fun average(vararg angles: Double?): Double? {
            val list = angles.filterNotNull()
            return if (list.isEmpty()) null else list.average()
        }

        fun distance(ax: Double, ay: Double, bx: Double, by: Double): Double =
            sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by)).let { if (abs(it) < 1e-9) 0.0 else it }
    }
}

/**
 * v2.1: penghitung push up dari sensor jarak. HP di lantai di bawah dada/dagu:
 * tiap kali dada/dagu mendekat lalu menjauh lagi = satu push up.
 */
class ProximityRepCounter {
    var count = 0
        private set
    private var near = false
    private var nearSince = 0L
    private var lastRep = -MIN_REP_MS

    fun feed(isNear: Boolean, timeMs: Long): Boolean {
        if (isNear && !near) {
            near = true
            nearSince = timeMs
            return false
        }
        if (!isNear && near) {
            near = false
            if (timeMs - nearSince >= MIN_NEAR_MS && timeMs - lastRep >= MIN_REP_MS) {
                lastRep = timeMs
                count++
                return true
            }
        }
        return false
    }

    fun reset() {
        count = 0
        near = false
        nearSince = 0
        lastRep = -MIN_REP_MS
    }

    companion object {
        const val MIN_NEAR_MS = 150L
        const val MIN_REP_MS = 700L
    }
}
