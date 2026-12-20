package com.notara.app.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class RestoreChecksTest {
    private fun backup() = JSONObject(Backup.toJson(listOf(Note(id = 5, title = "PR", content = "Vektor")), emptyList()))
    private fun reject(text: String) {
        assertThrows(Exception::class.java) { RestoreChecks.parse(text) }
    }
    @Test fun currentBackup() {
        assertEquals("Vektor", RestoreChecks.parse(backup().toString()).notes.single().content)
    }
    @Test fun supportsOldBackup() {
        val old = """{"app":"Notara","version":1,"notes":[],"reminders":[]}"""
        assertFalse(RestoreChecks.parse(old).hasFinance)
    }
    @Test fun oldBackupPreservesCalendarWhenAlarmIdsCollide() = kotlinx.coroutines.runBlocking {
        val old = RestoreChecks.parse("""{"app":"Notara","version":1,"notes":[],"reminders":[{"id":7,"title":"PR","triggerAt":3}]}""")
        val event = Event(id = 2, title = "Ujian", startAt = 123, reminderId = 7)
        val alarm = Reminder(id = 7, title = "Ujian", triggerAt = 120)
        val kept = RestoreChecks.calendarRows(old, listOf(event), mapOf(7L to alarm)) {
            assertEquals(alarm.copy(id = 0L), it)
            8L
        }
        assertEquals(listOf(event.copy(reminderId = 8)), kept)
        assertEquals("PR", old.reminders.single().title)
    }
    @Test fun explicitEmptyCalendarClearsEvents() = kotlinx.coroutines.runBlocking {
        val current = RestoreChecks.parse(backup().toString())
        val event = Event(id = 2, title = "Ujian", startAt = 123)
        assertTrue(RestoreChecks.calendarRows(current, listOf(event), emptyMap()) { error("unexpected") }.isEmpty())
    }
    @Test fun unrelatedJsonCannotWipeNotes() {
        reject("{}")
        reject(backup().put("app", "other").toString())
    }
    @Test fun unknownVersionRejected() = reject(backup().put("version", 99).toString())
    @Test fun noTrailingContent() = reject(backup().toString() + "{}")
    @Test fun missingAndMistypedSectionsRejected() {
        reject(backup().apply { remove("notes") }.toString())
        reject(backup().put("events", "oops").toString())
        reject(backup().apply { remove("schoolTasks") }.toString())
    }
    @Test fun duplicateKeysRejected() {
        val root = backup()
        val notes = root.getJSONArray("notes")
        notes.put(notes.getJSONObject(0))
        reject(root.toString())
    }
    @Test fun rejectsDroppedMedia() {
        val root = backup()
        root.getJSONArray("attachments").put(JSONObject("""{"id":9,"noteId":5,"data":""}"""))
        reject(root.toString())
    }
    @Test fun rejectsMissingVaultMetadata() {
        val root = backup()
        root.getJSONArray("secretNotes").put(JSONObject("""{"id":1,"payload":"abcd"}"""))
        reject(root.toString())
    }
    @Test fun streamLimitIncludesLastByte() {
        val bytes = ByteArray(32769)
        assertThrows(IllegalArgumentException::class.java) { RestoreChecks.read(ByteArrayInputStream(bytes), 32768) }
        assertArrayEquals(bytes, RestoreChecks.read(ByteArrayInputStream(bytes), 32769))
    }
}
