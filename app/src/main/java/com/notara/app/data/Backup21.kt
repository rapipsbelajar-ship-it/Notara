package com.notara.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.1: bagian backup baru (format 7): mata pelajaran, jadwal, tugas, sesi fokus,
 * hari bersih, dan teks Diri. Backup lama tanpa bagian ini tidak menghapus data sejenis.
 * Pengaturan pemblokir & PIN kontrol TIDAK ikut backup (tersimpan di HP saja).
 */
object Backup21 {

    data class Data(
        val subjects: List<Subject> = emptyList(),
        val slots: List<ClassSlot> = emptyList(),
        val tasks: List<SchoolTask> = emptyList(),
        val sessions: List<FocusSession> = emptyList(),
        val cleanEvents: List<CleanEvent> = emptyList(),
        val texts: List<SelfText> = emptyList(),
        val hasStudy: Boolean = false,
        val hasFocus: Boolean = false,
        val hasClean: Boolean = false
    )

    fun put(root: JSONObject, data: Data) {
        root.put("subjects", JSONArray().apply {
            data.subjects.forEach { s ->
                put(
                    JSONObject().put("id", s.id).put("name", s.name).put("colorIndex", s.colorIndex)
                        .put("teacher", s.teacher).put("sortOrder", s.sortOrder)
                        .put("createdAt", s.createdAt).put("updatedAt", s.updatedAt)
                )
            }
        })
        root.put("classSlots", JSONArray().apply {
            data.slots.forEach { s ->
                put(
                    JSONObject().put("id", s.id).put("subjectId", s.subjectId).put("dayOfWeek", s.dayOfWeek)
                        .put("startMinute", s.startMinute).put("endMinute", s.endMinute)
                        .put("room", s.room).put("createdAt", s.createdAt)
                )
            }
        })
        root.put("schoolTasks", JSONArray().apply {
            data.tasks.forEach { t ->
                put(
                    JSONObject().put("id", t.id).put("subjectId", t.subjectId ?: JSONObject.NULL)
                        .put("title", t.title).put("notes", t.notes).put("dueAt", t.dueAt)
                        .put("remindBefore", t.remindBefore).put("done", t.done).put("doneAt", t.doneAt)
                        .put("createdAt", t.createdAt).put("updatedAt", t.updatedAt)
                )
            }
        })
        root.put("focusSessions", JSONArray().apply {
            data.sessions.forEach { f ->
                put(
                    JSONObject().put("id", f.id).put("subjectId", f.subjectId ?: JSONObject.NULL)
                        .put("startedAt", f.startedAt).put("plannedMinutes", f.plannedMinutes)
                        .put("endedAt", f.endedAt).put("actualMinutes", f.actualMinutes)
                        .put("completed", f.completed).put("endedBy", f.endedBy)
                )
            }
        })
        root.put("cleanEvents", JSONArray().apply {
            data.cleanEvents.forEach { e ->
                put(JSONObject().put("id", e.id).put("at", e.at).put("kind", e.kind).put("note", e.note))
            }
        })
        root.put("selfTexts", JSONArray().apply {
            data.texts.forEach { t -> put(JSONObject().put("key", t.key).put("text", t.text).put("updatedAt", t.updatedAt)) }
        })
    }

    private fun JSONObject.optLongOrNull(name: String): Long? = if (!has(name) || isNull(name)) null else optLong(name)

    fun parse(root: JSONObject): Data {
        val now = System.currentTimeMillis()
        val subjectsArray = root.optJSONArray("subjects")
        val subjects = mutableListOf<Subject>()
        subjectsArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                subjects += Subject(
                    id = o.optLong("id"), name = name, colorIndex = o.optInt("colorIndex"),
                    teacher = o.optString("teacher"), sortOrder = o.optInt("sortOrder"),
                    createdAt = o.optLong("createdAt", now), updatedAt = o.optLong("updatedAt", now)
                )
            }
        }
        val subjectIds = subjects.map { it.id }.toSet()
        val slots = mutableListOf<ClassSlot>()
        root.optJSONArray("classSlots")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val subjectId = o.optLong("subjectId")
                val day = o.optInt("dayOfWeek")
                val start = o.optInt("startMinute")
                val end = o.optInt("endMinute")
                if (subjectId !in subjectIds || day !in 1..7 || !StudyMath.validSlot(start, end)) continue
                slots += ClassSlot(
                    id = o.optLong("id"), subjectId = subjectId, dayOfWeek = day,
                    startMinute = start, endMinute = end, room = o.optString("room"),
                    createdAt = o.optLong("createdAt", now)
                )
            }
        }
        val tasks = mutableListOf<SchoolTask>()
        root.optJSONArray("schoolTasks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val title = o.optString("title").trim()
                if (title.isEmpty()) continue
                tasks += SchoolTask(
                    id = o.optLong("id"),
                    subjectId = o.optLongOrNull("subjectId")?.takeIf { it in subjectIds },
                    title = title, notes = o.optString("notes"),
                    dueAt = o.optLong("dueAt").coerceAtLeast(0),
                    remindBefore = o.optInt("remindBefore", SchoolTask.NO_REMINDER).let { if (it in 0..(60 * 24 * 14)) it else SchoolTask.NO_REMINDER },
                    done = o.optBoolean("done"), doneAt = o.optLong("doneAt"),
                    createdAt = o.optLong("createdAt", now), updatedAt = o.optLong("updatedAt", now)
                )
            }
        }
        val sessionsArray = root.optJSONArray("focusSessions")
        val sessions = mutableListOf<FocusSession>()
        sessionsArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val started = o.optLong("startedAt")
                if (started <= 0) continue
                // Sesi yang masih berjalan saat backup dibuat dianggap berhenti.
                val ended = o.optLong("endedAt").let { if (it <= 0) started else it }
                sessions += FocusSession(
                    id = o.optLong("id"),
                    subjectId = o.optLongOrNull("subjectId")?.takeIf { it in subjectIds },
                    startedAt = started, plannedMinutes = o.optInt("plannedMinutes").coerceIn(1, 600),
                    endedAt = ended, actualMinutes = o.optInt("actualMinutes").coerceIn(0, 600),
                    completed = o.optBoolean("completed"), endedBy = o.optString("endedBy").ifEmpty { "STOP" }
                )
            }
        }
        val cleanArray = root.optJSONArray("cleanEvents")
        val clean = mutableListOf<CleanEvent>()
        cleanArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val kind = o.optString("kind")
                val at = o.optLong("at")
                if (kind !in setOf(CleanEvent.START, CleanEvent.RESET, CleanEvent.URGE) || at <= 0) continue
                clean += CleanEvent(id = o.optLong("id"), at = at, kind = kind, note = o.optString("note"))
            }
        }
        val texts = mutableListOf<SelfText>()
        root.optJSONArray("selfTexts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val key = o.optString("key")
                if (key.isEmpty()) continue
                texts += SelfText(key = key, text = o.optString("text"), updatedAt = o.optLong("updatedAt", now))
            }
        }
        return Data(
            subjects = subjects, slots = slots, tasks = tasks, sessions = sessions,
            cleanEvents = clean, texts = texts,
            hasStudy = subjectsArray != null,
            hasFocus = sessionsArray != null,
            hasClean = cleanArray != null
        )
    }
}
