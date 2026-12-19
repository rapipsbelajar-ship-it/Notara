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

    @Test
    fun version4RoundTripWithBudgetsRecurringAndPhotos() {
        val notes = listOf(Note(id = 7, title = "Struk", content = "", createdAt = 1, updatedAt = 2))
        val budgets = listOf(Budget(id = 1, category = "Makan & minum", monthlyLimit = 1_500_000, createdAt = 3, updatedAt = 4))
        val recurring = listOf(
            RecurringTx(id = 2, name = "Kos", amount = 1_200_000, category = "Rumah", wallet = "Bank", repeat = RepeatType.MONTHLY.name,
                anchorAt = 1_000, nextDueAt = 2_000, remindDaysBefore = 3, remindedForDue = 2_000, dueNotifiedFor = 0,
                autoLog = true, enabled = true, lastLoggedAt = 5, createdAt = 6, updatedAt = 7)
        )
        val photos = listOf(
            Backup.BackupAttachment(NoteAttachment(id = 3, noteId = 7, fileName = "x.enc", width = 10, height = 20, createdAt = 8), "QUJD"),
            Backup.BackupAttachment(NoteAttachment(id = 4, noteId = 99, fileName = "y.enc", createdAt = 9), "REVG")
        )
        val parsed = Backup.fromJson(Backup.toJson(notes, emptyList(), emptyList(), emptyList(), budgets, recurring, photos))
        assertEquals(budgets, parsed.budgets)
        assertEquals(recurring, parsed.recurring)
        assertEquals(1, parsed.attachments.size) // foto tanpa catatannya dibuang
        assertEquals("QUJD", parsed.attachments.single().dataBase64)
        assertEquals(7L, parsed.attachments.single().meta.noteId)
        assertEquals(20, parsed.attachments.single().meta.height)
        assertEquals(true, parsed.hasBudgets && parsed.hasRecurring && parsed.hasAttachments)
    }

    @Test
    fun skippedPhotosLeaveNoAttachmentSection() {
        val parsed = Backup.fromJson(Backup.toJson(emptyList(), emptyList(), includeAttachments = false))
        assertEquals(false, parsed.hasAttachments)
        val old = Backup.fromJson("""{"version":3,"notes":[],"reminders":[],"finance":[]}""")
        assertEquals(false, old.hasBudgets || old.hasRecurring || old.hasAttachments)
    }
}
