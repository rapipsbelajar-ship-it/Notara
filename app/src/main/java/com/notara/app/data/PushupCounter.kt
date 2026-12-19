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
 * v2.2: anggukan kepala tidak lagi terhitung (wajib siku menekuk + bahu ikut turun).
 * v2.2.1: sebagian push up asli tidak terhitung, jadi penghitung dibuat lebih pintar:
 * - Sudut siku dihaluskan (median 3 frame) agar satu frame meleset tidak memutus gerakan.
 * - Patokan "atas" mengikuti sudut siku terlurusmu sendiri (HP di depan membuat siku tampak
 *   tidak pernah lurus 180°), jadi turun = siku menekuk cukup jauh DARI posisi atasmu.
 * - Di posisi bawah siku sering tertutup badan. Bila siku hilang tapi bahu jelas turun
 *   setelah siku mulai menekuk, tetap dianggap turun; naik dihitung saat bahu kembali ke atas.
 * - Tiga tingkat ketelitian ([Sensitivity]).
 * Anggukan kepala tetap ditolak: bahu harus bergeser, dan tidak boleh cuma hidung yang bergerak.
 */
class PoseRepCounter(var sensitivity: Sensitivity = Sensitivity.NORMAL) {

    /** Ambang per tingkat ketelitian. */
    enum class Sensitivity(
        val label: String,
        val downAngle: Double,   // siku harus di bawah ini untuk "turun"
        val minDrop: Double,     // dan menekuk minimal sejauh ini dari sudut atas
        val upAngle: Double,     // lurus lagi di atas ini = "naik" (atau dekat sudut atas)
        val minTravel: Double,   // bahu bergeser minimal x panjang lengan atas
        val spanGrowth: Double   // atau (HP di bawah wajah) bahu tampak melebar minimal x
    ) {
        LOOSE("Longgar", 125.0, 30.0, 140.0, 0.16, 1.07),
        NORMAL("Normal", 112.0, 40.0, 145.0, 0.24, 1.11),
        STRICT("Ketat", 100.0, 55.0, 150.0, 0.35, 1.2);

        companion object {
            fun fromIndex(i: Int) = entries.getOrElse(i) { NORMAL }
        }
    }

    var count = 0
        private set
    var isDown = false
        private set

    /** Seberapa dalam posisi sekarang, 0 = atas, 1 = cukup dalam untuk dihitung. */
    var depth = 0f
        private set

    /** Alasan terakhir sebuah gerakan ditolak, untuk petunjuk di layar. */
    var lastRejection: Rejection? = null
        private set

    /** Hitungan penolakan per alasan (untuk log diagnostik). */
    val rejections = IntArray(Rejection.entries.size)

    enum class Rejection { NO_ELBOW, SHALLOW, BODY_STILL, HEAD_ONLY, TOO_FAST }

    private var downSince = 0L
    private var lastRep = -MIN_REP_MS
    private val recent = ArrayDeque<Double>()
    private var lastAngle = Double.NaN
    private var lastAngleAt = 0L

    // Patokan posisi atas.
    private var topAngle = Double.NaN
    private var topX = Double.NaN
    private var topY = Double.NaN
    private var topSpan = Double.NaN
    private var topNoseX = Double.NaN
    private var topNoseY = Double.NaN
    private var arm = Double.NaN

    // Gerakan selama satu turunan.
    private var maxTravel = 0.0
    private var maxSpanRatio = 1.0
    private var maxNoseTravel = 0.0
    private var minAngle = 999.0
    private var dipMin = 999.0 // sudut terkecil sejak di atas (untuk deteksi turun yang kurang dalam)

    private fun smooth(angle: Double): Double {
        recent.addLast(angle)
        while (recent.size > 3) recent.removeFirst()
        return recent.sorted()[recent.size / 2]
    }

    /** Kembalikan true bila frame ini menyelesaikan satu push up. */
    fun feed(frame: PoseFrame, timeMs: Long): Boolean {
        val s = sensitivity
        val raw = frame.elbowAngle
        val angle = raw?.let { smooth(it) }
        if (angle != null) {
            lastAngle = angle
            lastAngleAt = timeMs
        } else if (timeMs - lastAngleAt > 600) {
            recent.clear()
        }
        val travel = currentTravel(frame)
        val spanRatio = currentSpan(frame)

        if (!isDown) {
            if (angle == null) {
                // Siku hilang saat mulai turun (tertutup badan): bahu jelas turun = tetap turun.
                val recentlyBending = !lastAngle.isNaN() && !topAngle.isNaN() &&
                    timeMs - lastAngleAt < 1200 && topAngle - lastAngle >= s.minDrop * 0.5
                val bodyDown = (travel != null && !arm.isNaN() && travel >= s.minTravel * arm * 1.4) ||
                    (spanRatio != null && spanRatio >= s.spanGrowth + 0.04)
                if (recentlyBending && bodyDown) startDown(timeMs, frame) else {
                    lastRejection = lastRejection ?: Rejection.NO_ELBOW
                    depth = 0f
                }
                return false
            }
            val top = if (topAngle.isNaN()) angle else topAngle
            val downLine = minOf(s.downAngle, top - s.minDrop)
            depth = ((top - angle) / (top - downLine).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
            dipMin = minOf(dipMin, angle)
            if (topAngle.isNaN() || angle >= top - 12 || angle >= s.upAngle) {
                // Lengan (hampir) lurus lagi. Turun sedikit lalu naik = kurang dalam.
                if (dipMin < 900 && dipMin > downLine && top - dipMin >= s.minDrop * 0.55) reject(Rejection.SHALLOW)
                dipMin = 999.0
                // Posisi bahu "atas" hanya diambil bila sudut mentah juga lurus (penghalus tertinggal 1 frame).
                rememberTop(frame, angle, updatePosition = raw != null && raw >= top - 12)
                return false
            }
            if (angle <= downLine) startDown(timeMs, frame)
            return false
        }

        // Sedang di bawah.
        if (timeMs - downSince > MAX_DOWN_MS) {
            // Terlalu lama di bawah tanpa terlihat naik (mis. keluar dari kamera): mulai ulang.
            isDown = false
            depth = 0f
            dipMin = 999.0
            return false
        }
        trackTravel(frame)
        if (angle != null) {
            minAngle = minOf(minAngle, angle)
            val top = if (topAngle.isNaN()) s.upAngle else topAngle
            depth = ((top - angle) / s.minDrop).toFloat().coerceIn(0f, 1f)
            val up = angle >= s.upAngle || angle >= top - 18
            if (!up) return false
        } else {
            // Siku tidak terlihat: naik bila bahu sudah kembali dekat posisi atas.
            val back = when {
                travel != null && maxTravel > 0 -> travel <= maxTravel * 0.3
                spanRatio != null && maxSpanRatio > 1 -> spanRatio <= 1 + (maxSpanRatio - 1) * 0.3
                else -> false
            }
            if (!back) return false
        }
        isDown = false
        depth = 0f
        dipMin = 999.0
        val ok = when {
            timeMs - downSince < MIN_DOWN_MS || timeMs - lastRep < MIN_REP_MS -> { reject(Rejection.TOO_FAST); false }
            else -> bodyMoved()
        }
        if (angle != null) rememberTop(frame, angle, updatePosition = raw != null && raw >= topAngle - 12)
        if (ok) {
            lastRep = timeMs
            count++
            lastRejection = null
            return true
        }
        return false
    }

    private fun startDown(timeMs: Long, frame: PoseFrame) {
        if (topY.isNaN() && topSpan.isNaN()) return // belum pernah terlihat posisi atas
        isDown = true
        downSince = timeMs
        maxTravel = 0.0
        maxSpanRatio = 1.0
        maxNoseTravel = 0.0
        minAngle = 999.0
        depth = 1f
        trackTravel(frame)
    }

    private fun reject(r: Rejection) {
        lastRejection = r
        rejections[r.ordinal]++
    }

    private fun bodyMoved(): Boolean {
        val s = sensitivity
        val travelOk = !arm.isNaN() && arm > 0 && maxTravel >= s.minTravel * arm
        val spanOk = maxSpanRatio >= s.spanGrowth
        if (!travelOk && !spanOk) {
            reject(Rejection.BODY_STILL)
            return false
        }
        // Kepala bergerak jauh, bahu hampir diam: itu anggukan, bukan push up.
        if (travelOk && !spanOk && maxNoseTravel > 0 && maxTravel < HEAD_RATIO * maxNoseTravel) {
            reject(Rejection.HEAD_ONLY)
            return false
        }
        return true
    }

    private fun currentTravel(f: PoseFrame): Double? =
        if (f.shoulderX != null && f.shoulderY != null && !topY.isNaN()) distance(f.shoulderX, f.shoulderY, topX, topY) else null

    private fun currentSpan(f: PoseFrame): Double? =
        if (f.shoulderSpan != null && !topSpan.isNaN() && topSpan > 0) f.shoulderSpan / topSpan else null

    private fun rememberTop(f: PoseFrame, angle: Double, updatePosition: Boolean = true) {
        // Sudut atas = siku terlurus yang pernah terlihat, turun pelan bila posisi HP berubah.
        topAngle = when {
            topAngle.isNaN() || angle > topAngle -> angle
            else -> topAngle + (angle - topAngle) * 0.05
        }
        // Posisi pertama selalu disimpan agar ada patokan.
        if (!updatePosition && !topY.isNaN()) return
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
        currentTravel(f)?.let { maxTravel = maxOf(maxTravel, it) }
        currentSpan(f)?.let { maxSpanRatio = maxOf(maxSpanRatio, it) }
        if (f.noseX != null && f.noseY != null && !topNoseY.isNaN()) {
            maxNoseTravel = maxOf(maxNoseTravel, distance(f.noseX, f.noseY, topNoseX, topNoseY))
        }
    }

    fun reset() {
        count = 0
        isDown = false
        depth = 0f
        downSince = 0
        lastRep = -MIN_REP_MS
        recent.clear()
        lastAngle = Double.NaN; lastAngleAt = 0L
        topAngle = Double.NaN; topX = Double.NaN; topY = Double.NaN; topSpan = Double.NaN
        topNoseX = Double.NaN; topNoseY = Double.NaN; arm = Double.NaN
        maxTravel = 0.0; maxSpanRatio = 1.0; maxNoseTravel = 0.0; minAngle = 999.0; dipMin = 999.0
        lastRejection = null
        rejections.fill(0)
    }

    companion object {
        const val HEAD_RATIO = 0.4
        const val MIN_DOWN_MS = 120L
        const val MIN_REP_MS = 450L
        const val MAX_DOWN_MS = 8_000L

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
