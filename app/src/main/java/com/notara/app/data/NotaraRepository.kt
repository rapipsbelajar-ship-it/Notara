package com.notara.app.data

import android.content.Context
import com.notara.app.reminder.ReminderScheduler
import com.notara.app.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.notara.app.CrashReporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import com.notara.app.finance.BudgetAlerts
import com.notara.app.finance.RecurringProcessor
import com.notara.app.finance.RecurringScheduler
import com.notara.app.media.AttachmentStore
import android.net.Uri
import android.util.Base64
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Satu pintu ke data Notara untuk semua ViewModel (v1.4).
 * Database dibuka malas di thread IO (pembukaan pertama bisa memigrasi
 * enkripsi), jadi UI tidak pernah membuka database di main thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotaraRepository private constructor(private val app: Context) {

    private fun db(): AppDatabase = AppDatabase.get(app)

    /**
     * Pesan galat database yang perlu ditampilkan (mis. kunci enkripsi
     * tidak bisa dibuka). Null = normal.
     */
    val dbError = MutableStateFlow<String?>(null)

    /** Pesan singkat untuk Toast (simpan gagal, dsb). */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private fun <T> dbFlow(default: T, block: (AppDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(block(db())) }
            .catch { error ->
                CrashReporter.logError(app, "Gagal membaca database", error)
                dbError.value = error.message ?: error.javaClass.simpleName
                emit(default)
            }
            .flowOn(Dispatchers.IO)

    val notes: Flow<List<Note>> = dbFlow(emptyList()) { it.noteDao().observeAll() }
    val reminders: Flow<List<Reminder>> = dbFlow(emptyList()) { it.reminderDao().observeAll() }
    val events: Flow<List<Event>> = dbFlow(emptyList()) { it.eventDao().observeAll() }
    val finance: Flow<List<FinanceTx>> = dbFlow(emptyList()) { it.financeDao().observeAll() }
    val budgets: Flow<List<Budget>> = dbFlow(emptyList()) { it.budgetDao().observeAll() }
    val recurring: Flow<List<RecurringTx>> = dbFlow(emptyList()) { it.recurringDao().observeAll() }
    val attachments: Flow<List<NoteAttachment>> = dbFlow(emptyList()) { it.attachmentDao().observeAll() }

    fun searchNotes(query: String): Flow<List<Note>> =
        if (query.isBlank()) notes else dbFlow(emptyList()) { it.noteDao().search(query.trim()) }

    /** Status enkripsi untuk layar Tentang (membuka database bila belum). */
    suspend fun encryptionStatus(): Boolean = withContext(Dispatchers.IO) {
        runCatching { db(); AppDatabase.isEncrypted }.getOrDefault(false)
    }

    // ---------------- Catatan ----------------

    /** Simpan catatan; kembalikan id-nya (id baru untuk catatan baru). */
    suspend fun saveNote(note: Note): Long = withContext(Dispatchers.IO) {
        val dao = db().noteDao()
        if (note.id == 0L) dao.insert(note) else {
            dao.update(note); note.id
        }
    }

    suspend fun deleteNote(note: Note) = withContext(Dispatchers.IO) {
        val database = db()
        // v1.6: hapus juga file foto lampirannya.
        val files = database.attachmentDao().getForNote(note.id)
        database.noteDao().delete(note)
        files.forEach { AttachmentStore.delete(app, it.fileName) }
        WidgetUpdater.updateAll(app)
    }

    /** Catatan baru disimpan walau masih kosong (mis. sebelum menambah foto). */
    suspend fun insertNoteEvenIfEmpty(note: Note): Long = withContext(Dispatchers.IO) {
        db().noteDao().insert(note.copy(id = 0))
    }

    // ---------------- Lampiran foto (v1.6) ----------------

    suspend fun attachmentCount(noteId: Long): Int = withContext(Dispatchers.IO) {
        if (noteId == 0L) 0 else db().attachmentDao().countForNote(noteId)
    }

    /** Ambil foto dari galeri/kamera, simpan terenkripsi, kaitkan ke catatan. */
    suspend fun addAttachment(noteId: Long, uri: Uri): Long = withContext(Dispatchers.IO) {
        val saved = AttachmentStore.importFromUri(app, uri)
        try {
            val id = db().attachmentDao().insert(
                NoteAttachment(
                    noteId = noteId,
                    fileName = saved.fileName,
                    width = saved.width,
                    height = saved.height,
                    sizeBytes = saved.sizeBytes
                )
            )
            touchNote(noteId)
            id
        } catch (e: Exception) {
            AttachmentStore.delete(app, saved.fileName)
            throw e
        }
    }

    /** v1.8: foto yang sudah disalin ke penyimpanan Notara (mis. dari menu Bagikan). */
    suspend fun addAttachmentFromFile(noteId: Long, file: java.io.File): Long = withContext(Dispatchers.IO) {
        val saved = AttachmentStore.importFromFile(app, file)
        try {
            val id = db().attachmentDao().insert(
                NoteAttachment(
                    noteId = noteId,
                    fileName = saved.fileName,
                    width = saved.width,
                    height = saved.height,
                    sizeBytes = saved.sizeBytes
                )
            )
            touchNote(noteId)
            id
        } catch (e: Exception) {
            AttachmentStore.delete(app, saved.fileName)
            throw e
        }
    }

    suspend fun deleteAttachment(attachment: NoteAttachment) = withContext(Dispatchers.IO) {
        db().attachmentDao().delete(attachment)
        AttachmentStore.delete(app, attachment.fileName)
        touchNote(attachment.noteId)
    }

    private suspend fun touchNote(noteId: Long) {
        val dao = db().noteDao()
        dao.getById(noteId)?.let { dao.update(it.copy(updatedAt = System.currentTimeMillis())) }
    }

    // ---------------- Pengingat ----------------

    suspend fun saveReminder(reminder: Reminder): Long = withContext(Dispatchers.IO) {
        val dao = db().reminderDao()
        val saved = if (reminder.id == 0L) {
            reminder.copy(id = dao.insert(reminder))
        } else {
            dao.update(reminder); reminder
        }
        ReminderScheduler.schedule(app, saved)
        WidgetUpdater.updateAll(app)
        saved.id
    }

    suspend fun deleteReminder(reminder: Reminder) = withContext(Dispatchers.IO) {
        ReminderScheduler.cancel(app, reminder.id)
        db().reminderDao().delete(reminder)
        WidgetUpdater.updateAll(app)
    }

    /**
     * Tandai selesai (ala daftar tugas): pengingat sekali jadi nonaktif;
     * pengingat berulang maju ke kemunculan berikutnya.
     */
    suspend fun completeReminder(reminder: Reminder) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val updated = if (reminder.repeatType == RepeatType.NONE) {
            reminder.copy(enabled = false)
        } else {
            val from = maxOf(now, reminder.triggerAt) + 1
            val next = ReminderScheduler.nextTriggerFrom(reminder, from)
            if (next == null) reminder.copy(enabled = false) else reminder.copy(triggerAt = next)
        }
        saveReminder(updated)
    }

    // ---------------- Acara kalender ----------------

    /**
     * Simpan acara dan sinkronkan peringatannya: bila [Event.alertMinutes]
     * >= 0, acara punya satu baris [Reminder] terkait yang dijadwalkan lewat
     * AlarmManager yang sama (notifikasi bersuara + snooze + jadwal ulang
     * setelah reboot).
     */
    suspend fun saveEvent(event: Event): Long = withContext(Dispatchers.IO) {
        val database = db()
        val eventDao = database.eventDao()
        val reminderDao = database.reminderDao()
        val now = System.currentTimeMillis()

        var saved = event.copy(updatedAt = now)
        val id = if (saved.id == 0L) eventDao.insert(saved) else {
            eventDao.update(saved); saved.id
        }
        saved = saved.copy(id = id)

        val linked = saved.reminderId?.let { reminderDao.getById(it) }
        if (saved.alertMinutes >= 0) {
            val nextAlert = CalendarMath.nextAlertTime(saved, now)
            val base = linked ?: Reminder(title = "", triggerAt = 0L)
            val reminder = base.copy(
                title = saved.title.ifBlank { "Acara" },
                description = alertDescription(saved),
                triggerAt = nextAlert ?: (saved.startAt - saved.alertMinutes * 60_000L),
                repeat = saved.repeat,
                enabled = nextAlert != null
            )
            val reminderId = if (linked == null) reminderDao.insert(reminder) else {
                reminderDao.update(reminder); reminder.id
            }
            if (saved.reminderId != reminderId) {
                saved = saved.copy(reminderId = reminderId)
                eventDao.update(saved)
            }
            ReminderScheduler.schedule(app, reminder.copy(id = reminderId))
        } else if (linked != null) {
            ReminderScheduler.cancel(app, linked.id)
            reminderDao.delete(linked)
            saved = saved.copy(reminderId = null)
            eventDao.update(saved)
        }
        WidgetUpdater.updateAll(app)
        saved.id
    }

    suspend fun deleteEvent(event: Event) = withContext(Dispatchers.IO) {
        val database = db()
        event.reminderId?.let { rid ->
            ReminderScheduler.cancel(app, rid)
            database.reminderDao().getById(rid)?.let { database.reminderDao().delete(it) }
        }
        database.eventDao().delete(event)
        WidgetUpdater.updateAll(app)
    }

    // ---------------- Keuangan (v1.5) ----------------

    suspend fun saveFinance(tx: FinanceTx): Long = withContext(Dispatchers.IO) {
        val dao = db().financeDao()
        val now = System.currentTimeMillis()
        val id = if (tx.id == 0L) dao.insert(tx.copy(createdAt = now, updatedAt = now)) else {
            dao.update(tx.copy(updatedAt = now)); tx.id
        }
        // v1.6: peringatan anggaran 80% / 100%.
        if (!tx.pending && tx.txType == TxType.EXPENSE) BudgetAlerts.check(app)
        id
    }

    // ---------------- Anggaran (v1.6) ----------------

    suspend fun saveBudget(budget: Budget) = withContext(Dispatchers.IO) {
        val dao = db().budgetDao()
        val now = System.currentTimeMillis()
        val clean = budget.copy(category = budget.category.trim(), updatedAt = now)
        // Kategori yang sama (beda huruf besar/kecil) menimpa anggaran lama.
        dao.getAll().filter { it.id != clean.id && it.category.equals(clean.category, ignoreCase = true) }
            .forEach { dao.delete(it) }
        dao.upsert(clean)
        BudgetAlerts.check(app)
    }

    suspend fun deleteBudget(budget: Budget) = withContext(Dispatchers.IO) {
        db().budgetDao().delete(budget)
    }

    // ---------------- Transaksi rutin (v1.6) ----------------

    suspend fun saveRecurring(item: RecurringTx): Long = withContext(Dispatchers.IO) {
        val dao = db().recurringDao()
        val now = System.currentTimeMillis()
        val old = if (item.id == 0L) null else dao.getById(item.id)
        // Jadwal diubah: pengingat untuk jadwal baru boleh dikirim lagi.
        val reset = old == null || old.nextDueAt != item.nextDueAt || old.anchorAt != item.anchorAt
        val clean = item.copy(
            updatedAt = now,
            remindedForDue = if (reset) 0L else item.remindedForDue,
            dueNotifiedFor = if (reset) 0L else item.dueNotifiedFor
        )
        val id = if (clean.id == 0L) dao.insert(clean.copy(createdAt = now)) else {
            dao.update(clean); clean.id
        }
        RecurringProcessor.process(app)
        id
    }

    suspend fun deleteRecurring(item: RecurringTx) = withContext(Dispatchers.IO) {
        db().recurringDao().delete(item)
        RecurringScheduler.scheduleNext(app)
    }

    suspend fun logRecurringNow(item: RecurringTx) = withContext(Dispatchers.IO) {
        RecurringProcessor.logNow(app, item)
    }

    suspend fun skipRecurring(item: RecurringTx) = withContext(Dispatchers.IO) {
        RecurringProcessor.skip(app, item)
    }

    /** v1.8: data segar untuk laporan bulanan. */
    suspend fun allFinance(): List<FinanceTx> = withContext(Dispatchers.IO) { db().financeDao().getAll() }
    suspend fun allBudgets(): List<Budget> = withContext(Dispatchers.IO) { db().budgetDao().getAll() }

    suspend fun deleteFinance(tx: FinanceTx) = withContext(Dispatchers.IO) {
        db().financeDao().delete(tx)
    }

    /**
     * Catat transaksi dari notifikasi e-wallet sebagai "perlu dicek".
     * Notifikasi yang sama (diperbarui/diposting ulang) dalam 10 menit
     * tidak dicatat dua kali. Mengembalikan true bila tersimpan.
     */
    suspend fun logAutoTransaction(
        parsed: ParsedWalletTx,
        title: String,
        text: String,
        postedAt: Long
    ): Boolean = withContext(Dispatchers.IO) {
        val dao = db().financeDao()
        val key = WalletNotificationParser.dedupKey(parsed.wallet, parsed.amount, title, text)
        if (dao.countByKeySince(key, postedAt - DEDUP_WINDOW_MS) > 0) return@withContext false
        val transfer = parsed.type == TxType.TRANSFER
        dao.insert(
            FinanceTx(
                type = parsed.type.name,
                amount = parsed.amount,
                category = parsed.category,
                // Top up: uang pindah ke e-wallet; asalnya ditebak "Bank" dan bisa diubah saat dicek.
                wallet = if (transfer) "Bank" else parsed.wallet,
                toWallet = if (transfer) parsed.wallet else "",
                note = parsed.counterpart,
                occurredAt = postedAt,
                source = FinanceTx.SOURCE_AUTO,
                pending = true,
                rawText = listOf(title.trim(), text.trim()).filter { it.isNotEmpty() }
                    .joinToString("\n").take(500),
                dedupKey = key
            )
        )
        CrashReporter.log(app, "Transaksi ${parsed.wallet} dicatat otomatis (perlu dicek)")
        true
    }

    // ---------------- Backup ----------------

    /**
     * Semua data sebagai JSON backup. v1.6: termasuk anggaran, transaksi rutin,
     * dan foto catatan (base64). Bila total foto lebih dari [MAX_BACKUP_PHOTO_BYTES],
     * foto tidak diikutkan agar HP tidak kehabisan memori.
     */
    suspend fun exportJson(includePhotos: Boolean = true): String = withContext(Dispatchers.IO) {
        val database = db()
        val attachmentRows = database.attachmentDao().getAll()
        val photosFit = includePhotos && attachmentRows.sumOf { it.sizeBytes } <= MAX_BACKUP_PHOTO_BYTES
        val photos = if (photosFit) {
            attachmentRows.mapNotNull { a ->
                runCatching {
                    Backup.BackupAttachment(a, Base64.encodeToString(AttachmentStore.readJpeg(app, a.fileName), Base64.NO_WRAP))
                }.onFailure { CrashReporter.logError(app, "Foto ${a.id} tidak bisa dibaca untuk backup", it) }.getOrNull()
            }
        } else {
            if (includePhotos && attachmentRows.isNotEmpty()) {
                CrashReporter.log(app, "Foto tidak ikut backup: total terlalu besar")
            }
            emptyList()
        }
        Backup.toJson(
            database.noteDao().getAll(),
            database.reminderDao().getAll(),
            database.eventDao().getAll(),
            database.financeDao().getAll(),
            database.budgetDao().getAll(),
            database.recurringDao().getAll(),
            photos,
            includeAttachments = photosFit
        )
    }

    /** Ganti SEMUA data dengan isi backup. Mengembalikan ringkasan. */
    suspend fun importJson(text: String): Backup.Parsed = withContext(Dispatchers.IO) {
        val parsed = Backup.fromJson(text)
        val database = db()
        database.reminderDao().getAll().forEach { ReminderScheduler.cancel(app, it.id) }
        // v1.6: tulis file foto dari backup dulu (di luar transaksi database).
        val restoredPhotos = if (parsed.hasAttachments) {
            parsed.attachments.mapNotNull { a ->
                runCatching {
                    val bytes = Base64.decode(a.dataBase64, Base64.NO_WRAP)
                    val saved = AttachmentStore.saveJpeg(app, bytes, a.meta.width, a.meta.height)
                    a.meta.copy(fileName = saved.fileName, width = saved.width, height = saved.height, sizeBytes = saved.sizeBytes)
                }.onFailure { CrashReporter.logError(app, "Foto backup ${a.meta.id} gagal dipulihkan", it) }.getOrNull()
            }
        } else emptyList()
        // Backup tanpa bagian foto: foto yang sudah ada dipertahankan untuk catatan yang masih ada.
        val newNoteIds = parsed.notes.map { it.id }.toSet()
        val keptPhotos = if (parsed.hasAttachments) emptyList() else
            database.attachmentDao().getAll().filter { it.noteId in newNoteIds }
        database.withTransaction {
            // Urutan hapus mengikuti kaitan: acara -> pengingat -> catatan.
            database.eventDao().deleteAll()
            database.reminderDao().deleteAll()
            database.noteDao().deleteAll()
            parsed.notes.forEach { database.noteDao().insert(it) }
            parsed.reminders.forEach { database.reminderDao().insert(it) }
            parsed.events.forEach { database.eventDao().insert(it) }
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
        }
        // File foto yang tidak lagi dipakai dibersihkan.
        AttachmentStore.cleanupOrphans(app, database.attachmentDao().getAll().map { it.fileName }.toSet())
        ReminderScheduler.rescheduleAll(app)
        RecurringScheduler.scheduleNext(app)
        WidgetUpdater.updateAll(app)
        parsed
    }

    private fun alertDescription(event: Event): String {
        val locale = Locale("id", "ID")
        val time = if (event.allDay) "Sepanjang hari" else
            SimpleDateFormat("HH.mm", locale).format(Date(event.startAt))
        return buildString {
            append("Acara kalender · ").append(time)
            if (event.location.isNotBlank()) append(" · ").append(event.location.trim())
        }
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 10 * 60_000L
        private const val MAX_BACKUP_PHOTO_BYTES = 25L * 1024 * 1024

        @Volatile
        private var instance: NotaraRepository? = null

        fun get(context: Context): NotaraRepository =
            instance ?: synchronized(this) {
                instance ?: NotaraRepository(context.applicationContext).also { instance = it }
            }
    }
}
