package com.notara.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v2.4: mode alarm di pengingat ikut backup; backup lama = pengingat biasa. */
class Backup24Test {

    @Test
    fun alarmRoundTrip() {
        val json = Backup.toJson(
            emptyList(),
            listOf(
                Reminder(id = 1, title = "Bangun", triggerAt = 10, alarm = true),
                Reminder(id = 2, title = "Minum", triggerAt = 20)
            )
        )
        val arr = JSONObject(json).getJSONArray("reminders")
        assertTrue(arr.getJSONObject(0).getBoolean("alarm"))
        assertFalse(arr.getJSONObject(1).has("alarm"))
        val parsed = Backup.fromJson(json)
        assertEquals(listOf(true, false), parsed.reminders.map { it.alarm })
    }

    @Test
    fun oldBackupHasNoAlarm() {
        val parsed = Backup.fromJson("""{"app":"Notara","version":7,"notes":[],"reminders":[{"id":1,"title":"a","triggerAt":5}]}""")
        assertFalse(parsed.reminders.single().alarm)
    }
}
