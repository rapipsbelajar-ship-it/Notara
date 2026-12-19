package com.notara.app.ui

import kotlin.math.abs

/**
 * v1.7: hitungan murni untuk menu bawah kaca (tanpa Compose, bisa diuji JVM).
 * Posisi gelembung dinyatakan dalam satuan tab: 0f = tengah tab pertama,
 * 1f = tengah tab kedua, dan seterusnya.
 */
object GlassMath {
    /** Tab di bawah jari pada koordinat [x] (px) untuk bar selebar [width]. */
    fun indexAt(x: Float, width: Float, count: Int): Int {
        if (count <= 0 || width <= 0f) return 0
        val tabWidth = width / count
        return (x / tabWidth).toInt().coerceIn(0, count - 1)
    }

    /**
     * Posisi gelembung yang mengikuti jari, sedikit boleh melewati tepi
     * (efek karet) tapi tidak lepas dari bar.
     */
    fun followPosition(x: Float, width: Float, count: Int): Float {
        if (count <= 0 || width <= 0f) return 0f
        val tabWidth = width / count
        return (x / tabWidth - 0.5f).coerceIn(-0.18f, count - 1 + 0.18f)
    }

    /**
     * Seberapa melar gelembung (0 = bulat biasa, maks 0.38) dari kecepatan
     * geser [pxPerSecond] dan lebar satu tab.
     */
    fun stretchFor(pxPerSecond: Float, tabWidth: Float): Float {
        if (tabWidth <= 0f) return 0f
        val tabsPerSecond = abs(pxPerSecond) / tabWidth
        return (tabsPerSecond / 11f).coerceIn(0f, 0.38f)
    }

    /** Interpolasi linear kecil (hindari tergantung util Compose). */
    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
