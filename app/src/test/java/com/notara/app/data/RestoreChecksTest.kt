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
