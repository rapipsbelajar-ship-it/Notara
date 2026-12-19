package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {

    @Test
    fun roundTripKeepsEverything() {
        val notes = listOf(
            Note(id = 1, title = "Belanja", content = "- [ ] Susu\n- [x] Roti", category = "Pribadi", folder = "Rumah", tags = "belanja,urgent", pinned = true, createdAt = 10, updatedAt = 20)
        )
        val reminders = listOf(
            Reminder(id = 5, title = "Bayar listrik", description = "Token", triggerAt = 1_000, repeat = RepeatType.MONTHLY.name, noteId = 1, enabled = true, createdAt = 30),
            Reminder(id = 6, title = "Acara", triggerAt = 2_000, enabled = false, createdAt = 40)
        )
        val events = listOf(
            Event(id = 9, title = "Ulang tahun Ibu", notes = "Beli kue", location = "Rumah", startAt = 5_000, endAt = 9_000, allDay = true, repeat = RepeatType.YEARLY.name, alertMinutes = 900, colorIndex = 3, reminderId = 6, createdAt = 50, updatedAt = 60)
        )

        val parsed = Backup.fromJson(Backup.toJson(notes, reminders, events))

        assertEquals(notes, parsed.notes)
        assertEquals(reminders, parsed.reminders)
        assertEquals(events, parsed.events)
    }

    @Test
    fun oldVersionOneBackupStillImports() {
        val v1 = """
            {"app":"Notara","version":1,"notes":[{"id":3,"title":"Lama","content":"isi"}],
             "reminders":[{"id":4,"title":"Ingat","triggerAt":123,"repeat":"DAILY","noteId":3,"enabled":true}]}
        """.trimIndent()
        val parsed = Backup.fromJson(v1)
        assertEquals(1, parsed.notes.size)
        assertEquals(3L, parsed.reminders.single().noteId)
        assertEquals(RepeatType.DAILY, parsed.reminders.single().repeatType)
        assertEquals(0, parsed.events.size)
    }

    @Test
    fun danglingLinksAreDropped() {
        val json = """
            {"notes":[],"reminders":[{"id":4,"title":"x","triggerAt":1,"noteId":99}],
             "events":[{"id":1,"title":"e","startAt":1,"reminderId":77}]}
        """.trimIndent()
        val parsed = Backup.fromJson(json)
        assertNull(parsed.reminders.single().noteId)
        assertNull(parsed.events.single().reminderId)
    }

    @Test
    fun financeRoundTrip() {
        val finance = listOf(
            FinanceTx(id = 1, type = TxType.EXPENSE.name, amount = 25_000, category = "Makan & minum", wallet = "GoPay", note = "Kopi", occurredAt = 100, source = FinanceTx.SOURCE_AUTO, pending = true, rawText = "Bayar Rp25.000", dedupKey = "abc", createdAt = 1, updatedAt = 2),
            FinanceTx(id = 2, type = TxType.TRANSFER.name, amount = 100_000, category = "Top up", wallet = "Bank", toWallet = "OVO", occurredAt = 200, createdAt = 3, updatedAt = 4)
        )
        val parsed = Backup.fromJson(Backup.toJson(emptyList(), emptyList(), emptyList(), finance))
        assertEquals(finance, parsed.finance)
        assertEquals(true, parsed.hasFinance)
    }

    @Test
    fun oldBackupHasNoFinanceSection() {
        val parsed = Backup.fromJson("""{"version":2,"notes":[],"reminders":[],"events":[]}""")
        assertEquals(false, parsed.hasFinance)
        assertEquals(0, parsed.finance.size)
    }
}
