package com.notara.app.data

import com.notara.app.ui.GlassMath
import org.junit.Assert.assertEquals
import org.junit.Test

class GlassMathTest {
    @Test
    fun indexFollowsFinger() {
        assertEquals(0, GlassMath.indexAt(10f, 500f, 5))
        assertEquals(2, GlassMath.indexAt(250f, 500f, 5))
        assertEquals(4, GlassMath.indexAt(499f, 500f, 5))
        // Jari lewat tepi tetap jatuh ke tab ujung.
        assertEquals(0, GlassMath.indexAt(-40f, 500f, 5))
        assertEquals(4, GlassMath.indexAt(560f, 500f, 5))
        assertEquals(0, GlassMath.indexAt(100f, 0f, 5))
    }

    @Test
    fun positionIsCenteredAndClamped() {
        assertEquals(0f, GlassMath.followPosition(50f, 500f, 5), 1e-4f)
        assertEquals(2f, GlassMath.followPosition(250f, 500f, 5), 1e-4f)
        assertEquals(-0.18f, GlassMath.followPosition(-300f, 500f, 5), 1e-4f)
        assertEquals(4.18f, GlassMath.followPosition(900f, 500f, 5), 1e-4f)
    }

    @Test
    fun stretchGrowsWithSpeedAndIsCapped() {
        assertEquals(0f, GlassMath.stretchFor(0f, 100f), 1e-4f)
        val slow = GlassMath.stretchFor(200f, 100f)
        val fast = GlassMath.stretchFor(800f, 100f)
        assert(fast > slow)
        assertEquals(0.38f, GlassMath.stretchFor(100_000f, 100f), 1e-4f)
        assertEquals(slow, GlassMath.stretchFor(-200f, 100f), 1e-4f)
    }
}
