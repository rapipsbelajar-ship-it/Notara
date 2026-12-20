package com.notara.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.room.withTransaction
import com.notara.app.media.AttachmentStore
import com.notara.app.media.VoiceStore

/** Semua file harus siap sebelum tabel lama diganti. Hanya hapus file baru jika transaksi gagal. */
internal class RestoreTransaction(private val app: Context, private val database: AppDatabase) {
    suspend fun apply(parsed: Backup.Parsed) {
        val photos = mutableListOf<NoteAttachment>()
        val voices = mutableListOf<VoiceNote>()
        try {
            for (a in parsed.attachments) {
                val bytes = Base64.decode(a.dataBase64, Base64.NO_WRAP)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outMimeType == "image/jpeg")
                val saved = AttachmentStore.saveJpeg(app, bytes, bounds.outWidth, bounds.outHeight)
                photos += a.meta.copy(fileName = saved.fileName, width = saved.width,
                    height = saved.height, sizeBytes = saved.sizeBytes)
            }
            for (v in parsed.voices.orEmpty()) {
                val bytes = Base64.decode(v.dataBase64, Base64.NO_WRAP)
                require(bytes.size.toLong() in 12L..VoiceStore.MAX_BYTES &&
                    String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp") { "Rekaman tidak valid" }
                val (name, size) = VoiceStore.saveBytes(app, bytes)
                voices += v.meta.copy(fileName = name, sizeBytes = size)
            }
            replaceRows(parsed, photos, voices)
        } catch (failure: Throwable) {
            photos.forEach { runCatching { AttachmentStore.delete(app, it.fileName) } }
            voices.forEach { runCatching { VoiceStore.delete(app, it.fileName) } }
            throw failure
        }
    }

    private suspend fun replaceRows(
        parsed: Backup.Parsed,
        restoredPhotos: List<NoteAttachment>,
        restoredVoices: List<VoiceNote>
    ) {
        // Backup tanpa bagian foto: foto yang sudah ada dipertahankan untuk catatan yang masih ada.
        val newNoteIds = parsed.notes.map { it.id }.toSet()
        val keptVoices = if (parsed.voices != null) emptyList() else
            database.voiceDao().getAll().filter { it.noteId in newNoteIds }
        val keptPhotos = if (parsed.hasAttachments) emptyList() else
            database.attachmentDao().getAll().filter { it.noteId in newNoteIds }
        database.withTransaction {
            val calendar = if (parsed.hasEvents) emptyList() else database.eventDao().getAll()
            val alarms = if (parsed.hasEvents) emptyMap() else database.reminderDao().getAll().associateBy { it.id }
            // Urutan hapus mengikuti kaitan: acara -> pengingat -> catatan.
            database.eventDao().deleteAll()
            database.reminderDao().deleteAll()
            database.noteDao().deleteAll()
            parsed.notes.forEach { database.noteDao().insert(it) }
            parsed.reminders.forEach { database.reminderDao().insert(it) }
            RestoreChecks.calendarRows(parsed, calendar, alarms) { database.reminderDao().insert(it) }
                .forEach { database.eventDao().insert(it) }
            // Backup lama (tanpa bagian keuangan) tidak menghapus catatan keuangan.
            if (parsed.hasFinance) {
                database.financeDao().deleteAll()
                parsed.finance.forEach { database.financeDao().insert(it) }
            }
            // v1.6: bagian yang tidak ada di backup lama tidak menghapus data sejenis.
            if (parsed.hasBudgets) {
                database.budgetDao().deleteAll()
                parsed.budgets.forEach { database.budgetDao().upsert(it) }
            }
            if (parsed.hasRecurring) {
                database.recurringDao().deleteAll()
                parsed.recurring.forEach { database.recurringDao().insert(it) }
            }
            // Catatan diganti, jadi baris foto lama ikut terhapus (CASCADE); pasang foto dari backup.
            database.attachmentDao().deleteAll()
            (restoredPhotos + keptPhotos).forEach { database.attachmentDao().insert(it) }
            // v1.9: target tabungan & utang piutang (backup lama tanpa bagian ini tidak menghapusnya).
            val savings = database.savingsDao()
            if (parsed.hasGoals) {
                savings.deleteAllDeposits()
                savings.deleteAllGoals()
                parsed.goals.forEach { savings.insertGoal(it.copy(reminderId = null)) }
                parsed.deposits.forEach { savings.insertDeposit(it) }
            } else {
                // Pengingatnya sudah terhapus bersama semua pengingat di atas.
                savings.getGoals().forEach { savings.updateGoal(it.copy(reminderId = null)) }
            }
            val debtDao = database.debtDao()
            if (parsed.hasDebts) {
                debtDao.deleteAllPayments()
                debtDao.deleteAllDebts()
                parsed.debts.forEach { debtDao.insertDebt(it.copy(reminderId = null)) }
                parsed.payments.forEach { debtDao.insertPayment(it) }
            } else {
                debtDao.getDebts().forEach { debtDao.updateDebt(it.copy(reminderId = null)) }
            }
            // v2.0: rekaman suara, jurnal, kebiasaan, catatan rahasia.
            database.voiceDao().deleteAll()
            (restoredVoices + keptVoices).forEach { database.voiceDao().insert(it) }
            val extras = parsed.extras
            if (extras.hasJournal) {
                database.journalDao().deleteAll()
                extras.journal.forEach { database.journalDao().insert(it) }
            }
            val habitDao = database.habitDao()
            if (extras.hasHabits) {
                habitDao.deleteAllChecks()
                habitDao.deleteAllHabits()
                extras.habits.forEach { habitDao.insertHabit(it.copy(reminderId = null)) }
                extras.habitChecks.forEach { habitDao.insertCheck(it) }
            } else {
                habitDao.getHabits().forEach { habitDao.updateHabit(it.copy(reminderId = null)) }
            }
            if (extras.hasSecret) {
                database.secretDao().deleteAll()
                extras.secretNotes.forEach { database.secretDao().insert(it) }
            }
            // v2.1: pelajaran, tugas, fokus, hari bersih (bagian yang tidak ada tidak menghapus data).
            val v21 = extras.v21
            val study = database.studyDao()
            if (v21.hasStudy) {
                study.deleteAllTasks()
                study.deleteAllSlots()
                study.deleteAllSubjects()
                v21.subjects.forEach { study.insertSubject(it) }
                v21.slots.forEach { study.insertSlot(it) }
                v21.tasks.forEach { study.insertTask(it.copy(reminderId = null)) }
            } else {
                // Pengingat tugas sudah terhapus bersama semua pengingat di atas.
                study.getTasks().forEach { study.updateTask(it.copy(reminderId = null)) }
            }
            if (v21.hasFocus) {
                database.focusDao().deleteAll()
                v21.sessions.forEach { database.focusDao().insert(it) }
            }
            if (v21.hasClean) {
                database.cleanDao().deleteAllEvents()
                database.cleanDao().deleteAllTexts()
                v21.cleanEvents.forEach { database.cleanDao().insertEvent(it) }
                v21.texts.forEach { database.cleanDao().upsertText(it) }
            }
        }
    }
}
