package com.notara.app.reminder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissedMathTest {
    private val now = 1_000_000_000_000L

    @Test
    fun shortDelayIsNotMissed() {
        assertFalse(MissedMath.isMissed(now - 60_000L, now))
        assertFalse(MissedMath.isMissed(now + 60_000L, now))
        assertFalse(MissedMath.isMissed(0L, now))
    }

    @Test
    fun oldTriggerIsMissedButOnlyRecentAnnounced() {
        assertTrue(MissedMath.isMissed(now - 5 * 60_000L, now))
        assertTrue(MissedMath.worthAnnouncing(now - 5 * 60_000L, now))
        assertTrue(MissedMath.isMissed(now - 3 * 86_400_000L, now))
        assertFalse(MissedMath.worthAnnouncing(now - 3 * 86_400_000L, now))
    }
}
