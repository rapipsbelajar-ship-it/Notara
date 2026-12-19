package com.notara.app.data

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Satu frame hasil pembaca pose untuk [PoseRepCounter]. Semua jarak dalam piksel gambar.
 *
 * @param elbowAngle sudut siku (bahu-siku-pergelangan), hanya bila ketiga titik jelas terlihat.
 * @param shoulderX titik tengah bahu (yang terlihat).
 * @param shoulderY titik tengah bahu (yang terlihat).
 * @param upperArm panjang lengan atas (bahu-siku), dipakai sebagai ukuran badan.
 * @param shoulderSpan jarak bahu kiri-kanan, bila keduanya terlihat.
 * @param noseX posisi hidung, untuk menolak gerakan yang hanya kepala.
 * @param noseY posisi hidung.
 */
data class PoseFrame(
    val elbowAngle: Double?,
    val shoulderX: Double? = null,
    val shoulderY: Double? = null,
    val upperArm: Double? = null,
    val shoulderSpan: Double? = null,
    val noseX: Double? = null,
    val noseY: Double? = null
)

/**
 * Penghitung push up dari pose kamera (diuji unit test, tanpa Android).
 *
 * v2.2: dulu bila siku tidak terlihat dipakai cadangan "lebar bahu", sehingga kepala yang
 * didekatkan ke HP saja sudah terhitung. Sekarang satu push up harus memenuhi semuanya:
 * 1. Siku terlihat dan menekuk di bawah [DOWN_ANGLE], lalu lurus lagi di atas [UP_ANGLE].
 * 2. Badan (bahu) ikut turun: bahu bergeser minimal [MIN_TRAVEL] x panjang lengan atas,
 *    atau (HP di bawah wajah) bahu tampak melebar minimal [SPAN_GROWTH] kali.
 * 3. Bukan cuma kepala: bila hidung bergerak jauh lebih banyak daripada bahu, ditolak.
 * Ditambah minimal [MIN_DOWN_MS] di bawah dan [MIN_REP_MS] antar push up.
 */
class PoseRepCounter {
    var count = 0
        private set
    var isDown = false
        private set

    /** Alasan terakhir sebuah gerakan ditolak, untuk petunjuk di layar. */
    var lastRejection: Rejection? = null
        private set

    enum class Rejection { NO_ELBOW, BODY_STILL, HEAD_ONLY }

    private var downSince = 0L
    private var lastRep = -MIN_REP_MS

    // Patokan posisi atas (diperbarui selama lengan lurus).
    private var topX = Double.NaN
    private var topY = Double.NaN
    private var topSpan = Double.NaN
    private var topNoseX = Double.NaN
    private var topNoseY = Double.NaN
    private var arm = Double.NaN

    // Gerakan terbesar selama fase turun.
    private var maxTravel = 0.0
    private var maxSpanRatio = 1.0
    private var maxNoseTravel = 0.0

    /** Kembalikan true bila frame ini menyelesaikan satu push up. */
    fun feed(frame: PoseFrame, timeMs: Long): Boolean {
        val angle = frame.elbowAngle
        if (angle == null) {
            if (!isDown) lastRejection = Rejection.NO_ELBOW
            return false
        }
        val down: Boolean? = when {
            angle < DOWN_ANGLE -> true
            angle > UP_ANGLE -> false
            else -> null
        }
        if (down == false && !isDown) {
            rememberTop(frame)
            return false
        }
        if (isDown) trackTravel(frame)
        if (down == true && !isDown) {
            if (topY.isNaN() && topSpan.isNaN()) return false // belum pernah terlihat lengan lurus
            isDown = true
            downSince = timeMs
            maxTravel = 0.0
            maxSpanRatio = 1.0
            maxNoseTravel = 0.0
            trackTravel(frame)
            return false
        }
        if (down == false && isDown) {
            isDown = false
            val ok = timeMs - downSince >= MIN_DOWN_MS && timeMs - lastRep >= MIN_REP_MS && bodyMoved()
            rememberTop(frame)
            if (ok) {
                lastRep = timeMs
                count++
                lastRejection = null
                return true
            }
        }
        return false
    }

    private fun bodyMoved(): Boolean {
        val travelOk = !arm.isNaN() && arm > 0 && maxTravel >= MIN_TRAVEL * arm
        val spanOk = maxSpanRatio >= SPAN_GROWTH
        if (!travelOk && !spanOk) {
            lastRejection = Rejection.BODY_STILL
            return false
        }
        // Kepala bergerak jauh, bahu hampir diam: itu anggukan, bukan push up.
        if (travelOk && !spanOk && maxNoseTravel > 0 && maxTravel < HEAD_RATIO * maxNoseTravel) {
            lastRejection = Rejection.HEAD_ONLY
            return false
        }
        return true
    }

    private fun rememberTop(f: PoseFrame) {
        if (f.shoulderX != null && f.shoulderY != null) {
            topX = f.shoulderX
            topY = f.shoulderY
        }
        if (f.shoulderSpan != null && f.shoulderSpan > 0) topSpan = f.shoulderSpan
        if (f.noseX != null && f.noseY != null) {
            topNoseX = f.noseX
            topNoseY = f.noseY
        }
        if (f.upperArm != null && f.upperArm > 0) {
            arm = if (arm.isNaN()) f.upperArm else arm + (f.upperArm - arm) * 0.3
        }
    }

    private fun trackTravel(f: PoseFrame) {
        if (f.shoulderX != null && f.shoulderY != null && !topY.isNaN()) {
            maxTravel = maxOf(maxTravel, distance(f.shoulderX, f.shoulderY, topX, topY))
        }
        if (f.shoulderSpan != null && !topSpan.isNaN() && topSpan > 0) {
            maxSpanRatio = maxOf(maxSpanRatio, f.shoulderSpan / topSpan)
        }
        if (f.noseX != null && f.noseY != null && !topNoseY.isNaN()) {
            maxNoseTravel = maxOf(maxNoseTravel, distance(f.noseX, f.noseY, topNoseX, topNoseY))
        }
    }

    fun reset() {
        count = 0
        isDown = false
        downSince = 0
        lastRep = -MIN_REP_MS
        topX = Double.NaN; topY = Double.NaN; topSpan = Double.NaN
        topNoseX = Double.NaN; topNoseY = Double.NaN; arm = Double.NaN
        maxTravel = 0.0; maxSpanRatio = 1.0; maxNoseTravel = 0.0
        lastRejection = null
    }

    companion object {
        const val DOWN_ANGLE = 100.0
        const val UP_ANGLE = 150.0
        const val MIN_TRAVEL = 0.35
        const val SPAN_GROWTH = 1.2
        const val HEAD_RATIO = 0.4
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
