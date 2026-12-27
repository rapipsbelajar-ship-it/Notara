package com.notara.app.data

/**
 * v3.3: angka yang bergulir seperti penghitung kilometer. Posisi 3,5 berarti tengah-tengah antara 3 dan 4.
 * Hitungannya murni supaya bisa dites: di akhir gerak tiap angka harus tepat, bukan hampir tepat.
 */
object RollMath {
    /** Satu angka: berangkat dari [from], sejauh [travel] (positif = naik), mulai di [start] dan selesai di [end] dari seluruh waktu. */
    data class Wheel(val from: Float, val travel: Float, val start: Float, val end: Float) {
        /** Posisi saat waktu berjalan [p] (0..1). Selalu 0 sampai kurang dari 10. */
        fun at(p: Float): Float {
            val t = ((p - start) / (end - start)).coerceIn(0f, 1f)
            val e = 1f - (1f - t) * (1f - t) * (1f - t)
            val v = (from + travel * e) % 10f
            return if (v < 0f) (v + 10f) % 10f else v
        }
    }

    /**
     * Roda untuk angka-angka [to] (dari kiri). [from] = posisi yang sekarang tampil, dicocokkan dari kanan,
     * karena satuan tetap satuan walau jumlah angkanya bertambah. [first] = baru muncul: semua berputar dari nol.
     */
    fun wheels(from: List<Float>, to: List<Int>, up: Boolean, first: Boolean): List<Wheel> {
        val n = to.size
        return to.mapIndexed { i, digit ->
            val right = n - 1 - i
            // Dari kiri ke kanan berhenti bergantian; satuan berhenti paling akhir.
            val order = if (n <= 1) 1f else i / (n - 1f)
            val end = 0.62f + 0.38f * order
            if (first) Wheel(0f, digit + 10f * (1 + i * 2 / n.coerceAtLeast(1)), 0f, end)
            else {
                val at = from.getOrNull(from.size - 1 - right) ?: 0f
                val gap = digit - at
                val travel = if (up) (if (gap < -0.001f) gap + 10f else gap) else (if (gap > 0.001f) gap - 10f else gap)
                Wheel(at, travel, 0f, end)
            }
        }
    }
}
