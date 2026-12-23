package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class GradeMathTest {
    private val zone = TimeZone.getTimeZone("Asia/Jakarta")
    private fun at(y: Int, m: Int, d: Int) = Calendar.getInstance(zone).apply { clear(); set(y, m - 1, d, 8, 0) }.timeInMillis
    private fun g(score: Double, kind: GradeKind = GradeKind.TASK, max: Double = 100.0) = Grade(subjectId = 1, kind = kind.key, score = score, maxScore = max, at = 0)

    @Test
    fun semesterFollowsTheSchoolYear() {
        assertEquals(GradeMath.Semester(2026, true), GradeMath.semester(at(2026, 7, 1), zone))
        assertEquals(GradeMath.Semester(2026, true), GradeMath.semester(at(2026, 12, 31), zone))
        assertEquals(GradeMath.Semester(2026, false), GradeMath.semester(at(2027, 1, 1), zone))
        assertEquals("Genap 2026/2027", GradeMath.semester(at(2027, 6, 30), zone).label)
        // Urut: ganjil dulu baru genap di tahun ajaran yang sama.
        assertTrue(GradeMath.Semester(2026, true) < GradeMath.Semester(2026, false))
        assertTrue(GradeMath.Semester(2026, false) < GradeMath.Semester(2027, true))
    }

    @Test
    fun plainAverageReadsEveryScale() {
        assertNull(GradeMath.average(emptyList(), emptyMap()))
        assertEquals(85.0, GradeMath.average(listOf(g(80.0), g(45.0, max = 50.0)), emptyMap())!!, 1e-9)
    }

    @Test
    fun weightsOnlyCountKindsThatHaveGrades() {
        val w = mapOf(GradeKind.TASK to 40, GradeKind.MID to 30, GradeKind.FINAL to 30)
        val list = listOf(g(80.0), g(90.0), g(70.0, GradeKind.MID))
        assertEquals((40 * 85 + 30 * 70) / 70.0, GradeMath.average(list, w)!!, 1e-9)
        assertEquals(listOf(GradeKind.PRACTICE), GradeMath.ignored(list + g(50.0, GradeKind.PRACTICE), w))
        assertNull(GradeMath.average(listOf(g(50.0, GradeKind.PRACTICE)), w))
        assertEquals(mapOf(GradeKind.FINAL to 1), GradeMath.guessUpcoming(list, w))
    }

    @Test
    fun neededScoreReachesTheTarget() {
        val list = listOf(g(70.0), g(80.0))
        val o = GradeMath.outlook(list, emptyMap(), mapOf(GradeKind.TASK to 2))
        val need = GradeMath.need(o, 80.0) as GradeMath.Need.Score
        assertEquals(85.0, need.value, 1e-9); assertEquals(2, need.upcoming)
        // Dengan nilai itu targetnya memang tercapai, tidak kurang sedikit pun karena pembulatan.
        for (target in 1..99) for (n in 1..4) {
            val out = GradeMath.outlook(listOf(g(63.0), g(71.0), g(88.0)), emptyMap(), mapOf(GradeKind.TASK to n))
            val x = (GradeMath.need(out, target.toDouble()) as? GradeMath.Need.Score)?.value ?: continue
            assertTrue("$target/$n", out.at(x) >= target - 1e-6)
            assertTrue("tidak lebih dari perlu", x < 0.2 || out.at(x - 0.11) < target)
        }
    }

    @Test
    fun weightedNeedLooksAtTheMissingKinds() {
        val w = mapOf(GradeKind.TASK to 40, GradeKind.MID to 30, GradeKind.FINAL to 30)
        val o = GradeMath.outlook(listOf(g(80.0), g(70.0, GradeKind.MID)), w, mapOf(GradeKind.FINAL to 1))
        // 0,4*80 + 0,3*70 + 0,3*x = 80
        assertEquals(90.0, (GradeMath.need(o, 80.0) as GradeMath.Need.Score).value, 1e-9)
        assertEquals(GradeMath.Need.OutOfReach(83.0), GradeMath.need(o, 85.0))
        assertEquals(GradeMath.Need.Safe, GradeMath.need(o, 50.0))
        val done = GradeMath.outlook(listOf(g(80.0)), emptyMap(), emptyMap())
        assertEquals(GradeMath.Need.Final(80.0, true), GradeMath.need(done, 80.0))
        assertEquals(GradeMath.Need.Final(80.0, false), GradeMath.need(done, 80.5))
    }

    @Test
    fun emptySubjectNeedsExactlyTheTarget() {
        val o = GradeMath.outlook(emptyList(), emptyMap(), GradeMath.guessUpcoming(emptyList(), emptyMap()))
        assertEquals(80.0, (GradeMath.need(o, 80.0) as GradeMath.Need.Score).value, 1e-9)
        assertEquals(GradeMath.Need.Final(0.0, false), GradeMath.need(GradeMath.outlook(emptyList(), emptyMap(), emptyMap()), 80.0))
    }

    @Test
    fun textAndInput() {
        assertEquals("82", GradeMath.text(82.0)); assertEquals("82,5", GradeMath.text(82.46)); assertEquals("83", GradeMath.text(82.96)); assertEquals("100", GradeMath.text(99.99))
        assertEquals(82.5, GradeMath.parse(" 82,5 ")!!, 1e-9); assertEquals(82.5, GradeMath.parse("82.5")!!, 1e-9)
        listOf("", "abc", "-5", "1e9", "8,", "9999999").forEach { assertNull(it, GradeMath.parse(it)) }
        assertTrue(GradeMath.valid(110.0, 100.0)); assertFalse(GradeMath.valid(200.0, 100.0)); assertFalse(GradeMath.valid(5.0, 0.0)); assertFalse(GradeMath.valid(null, 100.0))
    }

    @Test
    fun weightsSurviveSaving() {
        val w = mapOf(GradeKind.TASK to 40, GradeKind.FINAL to 60, GradeKind.QUIZ to 0)
        assertEquals("TASK:40,FINAL:60", GradeMath.encode(w))
        assertEquals(mapOf(GradeKind.TASK to 40, GradeKind.FINAL to 60), GradeMath.decode(GradeMath.encode(w)))
        assertEquals(emptyMap<GradeKind, Int>(), GradeMath.decode("")); assertEquals(emptyMap<GradeKind, Int>(), GradeMath.decode("X:1,TASK,TASK:-4,MID:abc"))
    }
}
