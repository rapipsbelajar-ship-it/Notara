package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class PlantMathTest {

    @Before
    fun zone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jakarta"))
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 12): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis

    @Test
    fun notStartedIsSeed() {
        val g = PlantMath.garden(emptyList(), at(2026, 12, 1))
        assertFalse(g.started)
        assertEquals(0, g.plant.stage)
    }

    @Test
    fun growsOnePointPerCleanDay() {
        val g = PlantMath.garden(listOf(CleanEvent(1, at(2026, 12, 1, 22), CleanEvent.START)), at(2026, 12, 8, 9))
        assertEquals(7f, g.plant.points)
        assertEquals("Tanaman muda", g.plant.stageName)
        assertEquals(0, g.plant.wilt)
    }

    @Test
    fun wateringCappedPerDay() {
        val events = listOf(CleanEvent(1, at(2026, 12, 1, 8), CleanEvent.START)) +
            (1..5).map { CleanEvent(10L + it, at(2026, 12, 2, 8 + it), CleanEvent.URGE) }
        val g = PlantMath.garden(events, at(2026, 12, 2, 20))
        assertEquals(1f + 1.5f, g.plant.points)
        assertEquals(5, g.plant.totalWater)
        assertEquals(5, g.plant.wateredToday)
    }

    @Test
    fun relapseWiltsButDoesNotKill() {
        val events = listOf(
            CleanEvent(1, at(2026, 11, 1), CleanEvent.START),
            CleanEvent(2, at(2026, 11, 21), CleanEvent.RESET)
        )
        val g = PlantMath.garden(events, at(2026, 11, 21, 18))
        assertEquals(10f, g.plant.points) // 20 poin -> separuh
        assertEquals(PlantMath.WILT_DAYS, g.plant.wilt)
        val later = PlantMath.garden(events, at(2026, 11, 23, 18))
        assertEquals(12f, later.plant.points)
        assertEquals(1, later.plant.wilt)
        val urge = PlantMath.garden(events + CleanEvent(3, at(2026, 11, 23, 19), CleanEvent.URGE), at(2026, 11, 23, 20))
        assertEquals(0, urge.plant.wilt)
    }

    @Test
    fun fullBloomMovesToGarden() {
        val g = PlantMath.garden(listOf(CleanEvent(1, at(2026, 1, 1), CleanEvent.START)), at(2026, 3, 12))
        // 1 Jan -> 12 Mar = 70 hari: satu tanaman masuk kebun, yang kedua 10 poin.
        assertEquals(1, g.harvested.size)
        assertEquals(60, g.harvested.single().days)
        assertEquals(1, g.plant.species)
        assertEquals(10f, g.plant.points)
        assertTrue(g.plant.ageDays == 10)
    }
}
