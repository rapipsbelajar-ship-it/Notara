package com.notara.app.ui

/** Hitungan posisi menu bawah (murni, diuji JVM). Posisi dalam satuan tab: 0f = tengah tab pertama. */
object NavMath {
    /** Tab di bawah jari pada [x] px di bar selebar [width] px. */
    fun tabAt(x: Float, width: Float, count: Int): Int =
        if (count <= 0 || width <= 0f) 0 else (x / (width / count)).toInt().coerceIn(0, count - 1)

    /** Penanda mengikuti jari; sedikit boleh lewat tepi supaya terasa lentur, tapi tidak lepas dari bar. */
    fun follow(x: Float, width: Float, count: Int): Float =
        if (count <= 0 || width <= 0f) 0f else (x / (width / count) - 0.5f).coerceIn(-0.12f, count - 1 + 0.12f)

    /** Label tidak muat: tab sempit atau huruf HP diperbesar. */
    fun hideLabels(tabWidthDp: Float, fontScale: Float): Boolean = tabWidthDp < 47f * fontScale.coerceAtLeast(1f)
}
