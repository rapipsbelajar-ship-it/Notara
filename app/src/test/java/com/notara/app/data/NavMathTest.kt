package com.notara.app.data

import com.notara.app.ui.NavMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavMathTest {
    @Test
    fun `jari di tiap tab memilih tab itu`() {
        for (i in 0 until 5) assertEquals(i, NavMath.tabAt(i * 60f + 30f, 300f, 5))
        assertEquals(0, NavMath.tabAt(-40f, 300f, 5))
        assertEquals(4, NavMath.tabAt(900f, 300f, 5))
        assertEquals(0, NavMath.tabAt(10f, 0f, 5))
    }

    @Test
    fun `penanda mengikuti jari dan tidak lepas dari bar`() {
        assertEquals(2f, NavMath.follow(150f, 300f, 5), 0.001f)
        assertTrue(NavMath.follow(-500f, 300f, 5) >= -0.12f)
        assertTrue(NavMath.follow(5000f, 300f, 5) <= 4.12f)
    }

    @Test
    fun `label disembunyikan hanya saat tidak muat`() {
        assertFalse(NavMath.hideLabels(59f, 1f))
        assertFalse(NavMath.hideLabels(59f, 1.15f))
        assertTrue(NavMath.hideLabels(59f, 1.5f))
        assertTrue(NavMath.hideLabels(44f, 1f))
    }
}
