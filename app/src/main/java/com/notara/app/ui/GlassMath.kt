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

    // ------------------------------------------------------------ v2.2 tombol tengah

    /**
     * Dengan tombol + di tengah, bar punya satu slot ekstra di posisi [center] (slot visual).
     * Tab di kiri tombol memakai slot yang sama, tab di kanan bergeser satu slot.
     * [center] < 0 berarti tidak ada tombol tengah.
     */
    fun slotOfTab(tab: Int, center: Int): Int = if (center < 0 || tab < center) tab else tab + 1

    /** Tab di slot [slot], atau -1 bila slot itu tombol tengah. */
    fun tabAtSlot(slot: Int, center: Int): Int = when {
        center < 0 || slot < center -> slot
        slot == center -> -1
        else -> slot - 1
    }

    /** Posisi gelembung (satuan tab) -> posisi visual (satuan slot), melompati tombol tengah. */
    fun visualOf(pos: Float, center: Int): Float = when {
        center < 0 || pos <= center - 1f -> pos
        pos >= center.toFloat() -> pos + 1f
        else -> (center - 1f) + (pos - (center - 1f)) * 2f
    }

    /** Kebalikan [visualOf]: posisi visual (slot) -> posisi gelembung (satuan tab). */
    fun tabPosOf(visual: Float, center: Int): Float = when {
        center < 0 || visual <= center - 1f -> visual
        visual >= center + 1f -> visual - 1f
        else -> (center - 1f) + (visual - (center - 1f)) / 2f
    }
}
