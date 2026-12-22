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

    @Test
    fun goalsAndDebtsRoundTrip() {
        val goals = listOf(
            SavingsGoal(id = 2, name = "HP baru", targetAmount = 4_000_000, deadline = 99, iconIndex = 1, remindRepeat = "WEEKLY", remindAt = 77, remindAmount = 50_000, reminderId = 8, archived = false, createdAt = 1, updatedAt = 2)
        )
        val deposits = listOf(
            SavingsDeposit(id = 3, goalId = 2, amount = 100_000, note = "gaji", occurredAt = 5, createdAt = 6),
            SavingsDeposit(id = 4, goalId = 2, amount = -20_000, note = "", occurredAt = 7, createdAt = 8),
            SavingsDeposit(id = 5, goalId = 99, amount = 1, occurredAt = 9, createdAt = 9)
        )
        val debts = listOf(
            Debt(id = 6, direction = "LEND", person = "Budi", amount = 300_000, note = "bensin", startedAt = 10, dueAt = 20, remindDaysBefore = 1, reminderId = 4, settledAt = 0, createdAt = 11, updatedAt = 12)
        )
        val payments = listOf(DebtPayment(id = 7, debtId = 6, amount = 100_000, note = "cicil", paidAt = 15, createdAt = 16))
        val parsed = Backup.fromJson(
            Backup.toJson(emptyList(), emptyList(), goals = goals, deposits = deposits, debts = debts, payments = payments)
        )
        assertEquals(true, parsed.hasGoals)
        assertEquals(true, parsed.hasDebts)
        // Kaitan pengingat tidak ikut (dibuat ulang saat import); setoran target lain dibuang.
        assertEquals(goals.map { it.copy(reminderId = null) }, parsed.goals)
        assertEquals(deposits.take(2), parsed.deposits)
        assertEquals(debts.map { it.copy(reminderId = null) }, parsed.debts)
        assertEquals(payments, parsed.payments)
    }

    @Test
    fun oldBackupHasNoGoalsSection() {
        val parsed = Backup.fromJson("""{"app":"Notara","version":4,"notes":[],"reminders":[]}""")
        assertEquals(false, parsed.hasGoals)
        assertEquals(false, parsed.hasDebts)
    }

    @Test
    fun streamingWriteMatchesParser() {
        val notes = listOf(Note(id = 1, title = "Foto \"kutip\"", content = "isi\nbaris"))
        val photos = listOf(
            NoteAttachment(id = 10, noteId = 1, fileName = "a.enc", width = 4, height = 3, createdAt = 5),
            NoteAttachment(id = 11, noteId = 1, fileName = "b.enc", width = 1, height = 1, createdAt = 6),
            NoteAttachment(id = 12, noteId = 1, fileName = "rusak.enc")
        )
        val out = java.io.StringWriter()
        Backup.write(
            out, notes, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), photos
        ) { a -> if (a.fileName == "rusak.enc") null else "QUJD" + a.id }
        val parsed = Backup.fromJson(out.toString())
        assertEquals(notes, parsed.notes)
        assertEquals(true, parsed.hasAttachments)
        assertEquals(listOf("QUJD10", "QUJD11"), parsed.attachments.map { it.dataBase64 })
        assertEquals(listOf(4, 1), parsed.attachments.map { it.meta.width })

        val noPhotos = java.io.StringWriter()
        Backup.write(
            noPhotos, notes, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), null
        ) { null }
        assertEquals(false, Backup.fromJson(noPhotos.toString()).hasAttachments)
    }

    @Test
    fun trashInkAndStickersRoundTrip() {
        val active = Note(id = 1, title = "Aktif", content = "- satu", createdAt = 1, updatedAt = 2)
        val gone = Note(id = 2, title = "Dihapus", content = "isi", createdAt = 1, updatedAt = 2, deletedAt = 99)
        val key = "0123456789abcdef0123456789abcdef"
        val ink = InkDoc(listOf(InkSticker(key, 10f, 20f, 120f, 0f, 0, 393))).encode()
        val sticker = Sticker(key, "image/webp", 512, 512, 3, animated = true, starred = true, usedAt = 5, createdAt = 4)
        val out = java.io.StringWriter()
        Backup.write(
            out, listOf(active), listOf(Reminder(id = 3, title = "r", triggerAt = 1, noteId = 2)), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), emptyList(), emptyList(), photos = null,
            v28 = Backup28.Data(trash = listOf(gone), inks = listOf(Backup28.Ink(1, ink), Backup28.Ink(77, ink))),
            stickers = listOf(sticker), stickerData = { "QUJD" }
        ) { null }
        val parsed = Backup.fromJson(out.toString())
        assertEquals(listOf(active), parsed.notes)
        assertEquals(listOf(gone), parsed.v28.trash)
        // Pengingat catatan yang ada di sampah tetap tersambung.
        assertEquals(2L, parsed.reminders.single().noteId)
        assertEquals(listOf(Backup28.Ink(1, ink)), parsed.v28.inks)
        assertEquals(sticker, parsed.v28.stickers.single().meta)
        assertEquals("QUJD", parsed.v28.stickers.single().dataBase64)
    }

    @Test
    fun oldBackupHasNoTrashSection() {
        val parsed = Backup.fromJson("""{"version":8,"notes":[{"id":1,"title":"a","content":"b"}],"reminders":[]}""")
        assertEquals(false, parsed.v28.hasTrash)
        assertEquals(false, parsed.v28.hasInks)
        assertEquals(0L, parsed.notes.single().deletedAt)
    }
}
