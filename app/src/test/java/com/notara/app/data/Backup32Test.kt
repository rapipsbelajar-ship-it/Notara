package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.2: nilai dan ujian ikut backup terenkripsi dan kembali utuh. */
class Backup32Test {
    private val subject = Subject(id = 3, name = "Matematika")
    private val task = SchoolTask(id = 8, subjectId = 3, title = "Trigonometri", dueAt = 5_000)
    private val content = Backup.Content(
        extras = Backup20.Extras(v21 = Backup21.Data(subjects = listOf(subject), tasks = listOf(task))),
        v32 = Backup32.Content(
            grades = listOf(Grade(1, 3, "Bab 1", GradeKind.QUIZ.key, 42.5, 50.0, 1_000, 5, 10, 20), Grade(2, 3, "", GradeKind.TASK.key, 90.0, 100.0, 2_000, null, 10, 20)),
            plans = listOf(GradePlan(3, 87.5, "TASK:40,FINAL:60", "FINAL:1", 9)),
            exams = listOf(Exam(5, 3, "UTS", 9_000, 31, false, 77, 10, 20)),
            topics = listOf(ExamTopic(8, 5, 0, false))
        )
    )

    private fun same(p: Backup32.Data) {
        assertTrue(p.present)
        assertEquals(content.v32.grades, p.grades); assertEquals(content.v32.plans, p.plans)
        assertEquals(content.v32.exams, p.exams); assertEquals(content.v32.topics, p.topics)
    }

    @Test
    fun encryptedArchiveRoundTrip() = same(read(sealed(content, "rahasia123"), "rahasia123")!!.parsed.v32)

    @Test
    fun jsonRoundTrip() = same(Backup.fromJson(jsonOf(content)).v32)

    @Test
    fun olderBackupLeavesGradesAlone() {
        assertFalse(Backup.fromJson("""{"app":"Notara","version":12,"notes":[]}""").v32.present)
    }

    @Test
    fun brokenRowsAreSkipped() {
        val p = Backup.fromJson("""{"app":"Notara","version":13,"notes":[],"grades":[{"id":1,"subjectId":3,"score":80},{"id":2,"subjectId":3},{"id":3,"subjectId":3,"score":-4},{"id":4,"subjectId":3,"score":5,"maxScore":0}],"exams":[{"id":0,"at":5}],"gradePlans":[{"subjectId":3,"target":900,"weights":"X:1,TASK:20"}]}""").v32
        assertEquals(listOf(1L), p.grades.map { it.id }); assertEquals(emptyList<Exam>(), p.exams)
        assertEquals(GradePlan(3, 100.0, "TASK:20", "", p.plans[0].updatedAt), p.plans[0])
    }
}
