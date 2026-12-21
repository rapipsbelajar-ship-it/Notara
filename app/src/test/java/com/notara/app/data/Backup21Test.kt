package com.notara.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Backup21Test {

    private val data = Backup21.Data(
        subjects = listOf(Subject(id = 1, name = "Matematika", colorIndex = 2, teacher = "Bu Sari", sortOrder = 1, createdAt = 1, updatedAt = 2)),
        slots = listOf(ClassSlot(id = 3, subjectId = 1, dayOfWeek = 1, startMinute = 420, endMinute = 510, room = "XI-2", createdAt = 4)),
        tasks = listOf(
            SchoolTask(id = 5, subjectId = 1, title = "PR hal 20", notes = "no 1-10", dueAt = 9_000, remindBefore = 60, reminderId = 77, createdAt = 6, updatedAt = 7),
            SchoolTask(id = 6, title = "Baca", done = true, doneAt = 8, createdAt = 6, updatedAt = 7)
        ),
        sessions = listOf(FocusSession(id = 8, subjectId = 1, startedAt = 100, plannedMinutes = 25, endedAt = 200, actualMinutes = 25, completed = true, endedBy = "TIME")),
        cleanEvents = listOf(CleanEvent(id = 9, at = 300, kind = CleanEvent.START), CleanEvent(id = 10, at = 400, kind = CleanEvent.URGE, note = "pushup")),
        texts = listOf(SelfText(key = SelfText.CLEAN_REASONS, text = "Biar fokus", updatedAt = 11))
    )

    @Test
    fun roundTrip() {
        val json = Backup.toJson(
            emptyList(),
            listOf(Reminder(id = 77, title = "Tugas: PR", triggerAt = 1, soundUri = "content://media/internal/audio/media/12")),
            extras = Backup20.Extras(v21 = data)
        )
        val parsed = Backup.fromJson(json)
        val v = parsed.extras.v21
        assertTrue(v.hasStudy && v.hasFocus && v.hasClean)
        assertEquals(data.subjects, v.subjects)
        assertEquals(data.slots, v.slots)
        // reminderId tidak ikut: dibuat ulang setelah import.
        assertEquals(data.tasks.map { it.copy(reminderId = null) }, v.tasks)
        assertEquals(data.sessions, v.sessions)
        assertEquals(data.cleanEvents, v.cleanEvents)
        assertEquals(data.texts, v.texts)
        assertEquals("content://media/internal/audio/media/12", parsed.reminders.single().soundUri)
        assertEquals(Backup.FORMAT_VERSION, JSONObject(json).getInt("version"))
    }

    @Test
    fun oldBackupHasNoSections() {
        val parsed = Backup.fromJson("""{"app":"Notara","version":6,"notes":[],"reminders":[{"id":1,"title":"a","triggerAt":5}]}""")
        val v = parsed.extras.v21
        assertFalse(v.hasStudy || v.hasFocus || v.hasClean)
        assertNull(parsed.reminders.single().soundUri)
    }

    @Test
    fun brokenRowsDropped() {
        val root = JSONObject(
            """{"subjects":[{"id":1,"name":"Fisika"},{"id":2,"name":"  "}],
               "classSlots":[{"id":1,"subjectId":1,"dayOfWeek":8,"startMinute":60,"endMinute":120},
                             {"id":2,"subjectId":9,"dayOfWeek":1,"startMinute":60,"endMinute":120},
                             {"id":3,"subjectId":1,"dayOfWeek":2,"startMinute":120,"endMinute":60},
                             {"id":4,"subjectId":1,"dayOfWeek":2,"startMinute":60,"endMinute":120}],
               "schoolTasks":[{"id":1,"subjectId":9,"title":"x","remindBefore":-5}],
               "focusSessions":[{"id":1,"startedAt":50,"plannedMinutes":25,"endedAt":0}],
               "cleanEvents":[{"id":1,"at":5,"kind":"LAIN"},{"id":2,"at":6,"kind":"START"}]}"""
        )
        val v = Backup21.parse(root)
        assertEquals(listOf("Fisika"), v.subjects.map { it.name })
        assertEquals(listOf(4L), v.slots.map { it.id })
        assertNull(v.tasks.single().subjectId)
        assertEquals(SchoolTask.NO_REMINDER, v.tasks.single().remindBefore)
        assertEquals(50L, v.sessions.single().endedAt)
        assertEquals(listOf(2L), v.cleanEvents.map { it.id })
    }
}
