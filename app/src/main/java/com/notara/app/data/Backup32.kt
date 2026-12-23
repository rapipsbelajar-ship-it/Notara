package com.notara.app.data

import org.json.JSONObject

/** v3.2: nilai dan rencana ujian di backup (arsip versi 13). Backup lama tanpa bagian ini tidak menghapus nilai dan ujian di HP. */
object Backup32 {
    class Content(
        val grades: List<Grade> = emptyList(), val plans: List<GradePlan> = emptyList(), val exams: List<Exam> = emptyList(), val topics: List<ExamTopic> = emptyList()
    )

    class Data(
        /** False = backup dibuat sebelum 3.2. */
        val present: Boolean = false,
        val grades: List<Grade> = emptyList(), val plans: List<GradePlan> = emptyList(), val exams: List<Exam> = emptyList(), val topics: List<ExamTopic> = emptyList()
    )

    fun write(s: Backup.Sections, c: Content) {
        s.array("exams", c.exams) {
            JSONObject().put("id", it.id).put("subjectId", it.subjectId ?: JSONObject.NULL).put("title", it.title).put("at", it.at).put("days", it.days).put("remind", it.remind)
                .put("eventId", it.eventId ?: JSONObject.NULL).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
        }
        s.array("examTopics", c.topics) { JSONObject().put("taskId", it.taskId).put("examId", it.examId).put("position", it.position).put("review", it.review) }
        s.array("grades", c.grades) {
            JSONObject().put("id", it.id).put("subjectId", it.subjectId).put("title", it.title).put("kind", it.kind).put("score", it.score).put("maxScore", it.maxScore).put("at", it.at)
                .put("examId", it.examId ?: JSONObject.NULL).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
        }
        s.array("gradePlans", c.plans) {
            JSONObject().put("subjectId", it.subjectId).put("target", it.target).put("weights", it.weights).put("upcoming", it.upcoming).put("updatedAt", it.updatedAt)
        }
    }

    private inline fun <T : Any> rows(root: JSONObject, name: String, map: (JSONObject) -> T?): List<T> {
        val arr = root.optJSONArray(name) ?: return emptyList()
        // Satu baris rusak tidak menggagalkan seluruh pemulihan.
        return (0 until arr.length()).mapNotNull { i -> runCatching { map(arr.getJSONObject(i)) }.getOrNull() }
    }

    private fun JSONObject.id(name: String): Long? = if (isNull(name)) null else optLong(name).takeIf { it > 0 }

    fun parse(root: JSONObject, now: Long): Data {
        if (root.optJSONArray("grades") == null) return Data()
        return Data(
            present = true,
            exams = rows(root, "exams") { o ->
                Exam(
                    o.getLong("id"), o.id("subjectId"), o.optString("title", "Ujian"), o.getLong("at"), o.optInt("days", Exam.ALL_DAYS).let { if (it in 1..Exam.ALL_DAYS) it else Exam.ALL_DAYS },
                    o.optBoolean("remind", true), o.id("eventId"), o.optLong("createdAt", now), o.optLong("updatedAt", now)
                ).takeIf { it.id > 0 }
            }.distinctBy { it.id },
            topics = rows(root, "examTopics") { o -> ExamTopic(o.getLong("taskId"), o.getLong("examId"), o.optInt("position"), o.optBoolean("review")) },
            grades = rows(root, "grades") { o ->
                Grade(
                    o.getLong("id"), o.getLong("subjectId"), o.optString("title"), GradeKind.of(o.optString("kind")).key, o.getDouble("score"), o.optDouble("maxScore", 100.0), o.optLong("at", now),
                    o.id("examId"), o.optLong("createdAt", now), o.optLong("updatedAt", now)
                ).takeIf { GradeMath.valid(it.score, it.maxScore) }
            },
            plans = rows(root, "gradePlans") { o ->
                GradePlan(
                    o.getLong("subjectId"), o.optDouble("target", GradePlan.DEFAULT_TARGET).coerceIn(0.0, 100.0), GradeMath.encode(GradeMath.decode(o.optString("weights"))),
                    o.optString("upcoming").let { if (it == GradePlan.NONE_LEFT) it else GradeMath.encode(GradeMath.decode(it)) }, o.optLong("updatedAt", now)
                )
            }
        )
    }
}
