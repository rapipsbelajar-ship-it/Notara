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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
    // v2.8
    val trash: Flow<List<Note>> = dbFlow(emptyList()) { it.noteDao().observeTrash() }
    val inkInfo: Flow<List<NoteInkInfo>> = dbFlow(emptyList()) { it.inkDao().observeInfo() }
    val stickers: Flow<List<Sticker>> = dbFlow(emptyList()) { it.stickerDao().observeAll() }
    val events: Flow<List<Event>> = dbFlow(emptyList()) { it.eventDao().observeAll() }
    val finance: Flow<List<FinanceTx>> = dbFlow(emptyList()) { it.financeDao().observeAll() }
    val budgets: Flow<List<Budget>> = dbFlow(emptyList()) { it.budgetDao().observeAll() }
    val recurring: Flow<List<RecurringTx>> = dbFlow(emptyList()) { it.recurringDao().observeAll() }
    val attachments: Flow<List<NoteAttachment>> = dbFlow(emptyList()) { it.attachmentDao().observeAll() }
    // v1.9
    val savingsGoals: Flow<List<SavingsGoal>> = dbFlow(emptyList()) { it.savingsDao().observeGoals() }
    val savingsDeposits: Flow<List<SavingsDeposit>> = dbFlow(emptyList()) { it.savingsDao().observeDeposits() }
    val debts: Flow<List<Debt>> = dbFlow(emptyList()) { it.debtDao().observeDebts() }
    val debtPayments: Flow<List<DebtPayment>> = dbFlow(emptyList()) { it.debtDao().observePayments() }
    // v2.0
    val journal: Flow<List<JournalEntry>> = dbFlow(emptyList()) { it.journalDao().observeAll() }
    val habits: Flow<List<Habit>> = dbFlow(emptyList()) { it.habitDao().observeHabits() }
    val habitChecks: Flow<List<HabitCheck>> = dbFlow(emptyList()) { it.habitDao().observeChecks() }
    val secretNotes: Flow<List<SecretNote>> = dbFlow(emptyList()) { it.secretDao().observeAll() }
    val voiceNotes: Flow<List<VoiceNote>> = dbFlow(emptyList()) { it.voiceDao().observeAll() }
    // v2.1
    val subjects: Flow<List<Subject>> = dbFlow(emptyList()) { it.studyDao().observeSubjects() }
    val classSlots: Flow<List<ClassSlot>> = dbFlow(emptyList()) { it.studyDao().observeSlots() }
    val schoolTasks: Flow<List<SchoolTask>> = dbFlow(emptyList()) { it.studyDao().observeTasks() }
    val focusSessions: Flow<List<FocusSession>> = dbFlow(emptyList()) { it.focusDao().observeAll() }
    val cleanEvents: Flow<List<CleanEvent>> = dbFlow(emptyList()) { it.cleanDao().observeEvents() }
    fun selfText(key: String): Flow<SelfText?> = dbFlow(null) { it.cleanDao().observeText(key) }

    /**
     * v1.9: import, export, dan penambahan foto tidak boleh berjalan bersamaan
     * (dulu import bisa membersihkan file foto yang baru saja ditulis proses lain).
     */
    private val dataMutex = Mutex()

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

    /**
     * v2.8: pindah ke Tempat sampah. Isi, foto, rekaman, coretan, dan kaitan pengingatnya
     * tetap utuh sampai dipulihkan atau dihapus permanen ([purgeNote]).
     */
    suspend fun trashNote(id: Long) = withContext(Dispatchers.IO) {
        db().noteDao().setDeleted(id, System.currentTimeMillis())
        WidgetUpdater.updateAll(app)
    }

    suspend fun restoreNote(id: Long) = withContext(Dispatchers.IO) {
        db().noteDao().setDeleted(id, 0L)
        WidgetUpdater.updateAll(app)
    }

    /** Buang permanen isi Tempat sampah yang sudah lewat [TRASH_DAYS] hari. */
    suspend fun purgeExpiredTrash(now: Long = System.currentTimeMillis()) {
        val limit = now - TRASH_DAYS * 86_400_000L
        withContext(Dispatchers.IO) { db().noteDao().trashedBefore(limit) }.forEach { purgeNote(it) }
        withContext(Dispatchers.IO) { db().secretDao().purgeTrash(limit) }
    }

    /**
     * Simpan dari editor: isi dan coretan ditulis bersamaan supaya tambatan coretan selalu cocok
     * dengan barisnya. [ink] null = coretan tidak berubah.
     */
    suspend fun saveNoteWithInk(note: Note, ink: InkDoc?): Long = withContext(Dispatchers.IO) {
        val database = db()
        val row = ink?.takeIf { !it.isEmpty }?.let { NoteInk.of(note.id, it) }
        check((row?.data?.size ?: 0) <= NoteInk.MAX_BYTES) { "coretan di catatan ini sudah terlalu banyak" }
        database.withTransaction {
            val dao = database.noteDao()
            val id = if (note.id == 0L) dao.insert(note) else {
                // Sematan & sampah bisa berubah dari tempat lain; editor tidak boleh membatalkannya.
                val stored = dao.getById(note.id)
                dao.update(if (stored != null) note.copy(deletedAt = stored.deletedAt) else note)
                note.id
            }
            if (ink != null) {
                if (row == null) database.inkDao().delete(id)
                else database.inkDao().put(NoteInk(id, row.data, row.strokes, row.stickerKeys))
            }
            id
        }
    }

    suspend fun inkOf(noteId: Long): InkDoc = withContext(Dispatchers.IO) {
        if (noteId == 0L) InkDoc.EMPTY else db().inkDao().get(noteId)?.doc() ?: InkDoc.EMPTY
    }

    /** Isi catatan diganti di luar editor (laptop): coretan ikut disesuaikan ke baris barunya. */
    suspend fun saveNoteRemapped(note: Note): Long {
        val old = withContext(Dispatchers.IO) { if (note.id == 0L) null else db().noteDao().getById(note.id) }
        if (old == null || old.content == note.content) return saveNoteWithInk(note, null)
        val ink = inkOf(note.id)
        return saveNoteWithInk(note, if (ink.isEmpty) null else ink.remapped(old.content, note.content))
    }

    /** Catatan punya foto atau rekaman (tidak boleh dianggap kosong walau tanpa tulisan). */
    suspend fun hasFiles(noteId: Long): Boolean = withContext(Dispatchers.IO) {
        if (noteId == 0L) return@withContext false
        val database = db()
        database.attachmentDao().countForNote(noteId) > 0 || database.voiceDao().getForNote(noteId).isNotEmpty()
    }

    // ---------------- Stiker (v2.8) ----------------

    /** Simpan stiker (isi file) ke koleksi Notara; stiker yang sama tidak dobel. */
    suspend fun addSticker(bytes: ByteArray, starred: Boolean? = null): Sticker = withContext(Dispatchers.IO) {
        dataMutex.withLock {
            val saved = com.notara.app.media.StickerStore.save(app, bytes)
            val dao = db().stickerDao()
            val existing = dao.get(saved.key)
            val row = (existing ?: saved).copy(usedAt = System.currentTimeMillis(), starred = starred ?: existing?.starred ?: false)
            dao.put(row)
            row
        }
    }

    suspend fun starSticker(key: String, starred: Boolean) = withContext(Dispatchers.IO) { db().stickerDao().setStarred(key, starred) }
    suspend fun touchSticker(key: String) = withContext(Dispatchers.IO) { db().stickerDao().touch(key, System.currentTimeMillis()) }

    /**
     * Stiker yang tidak berbintang, tidak dipakai catatan mana pun (termasuk di sampah), dan sudah
     * seminggu tidak disentuh dibuang supaya penyimpanan tidak menumpuk. Dipanggil saat aplikasi dibuka.
     */
    suspend fun cleanupStickers(now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        dataMutex.withLock {
            val database = db()
            val used = database.inkDao().usedKeys().flatMap { it.split(',') }.toSet()
            database.stickerDao().getAll().filter { !it.starred && it.key !in used && it.usedAt < now - 7 * 86_400_000L }.forEach {
                database.stickerDao().delete(it.key)
                com.notara.app.media.StickerStore.delete(app, it.key)
            }
        }
    }

    /** Hapus permanen, termasuk semua lampirannya. */
    suspend fun purgeNote(note: Note) = withContext(Dispatchers.IO) {
        val database = db()
        // v1.6: hapus juga file foto lampirannya.
        val files = database.attachmentDao().getForNote(note.id)
        val voices = database.voiceDao().getForNote(note.id)
        database.noteDao().delete(note)
        files.forEach { AttachmentStore.delete(app, it.fileName) }
        // v2.0: rekaman suaranya juga.
        voices.forEach { com.notara.app.media.VoiceStore.delete(app, it.fileName) }
        WidgetUpdater.updateAll(app)
    }

    // ---------------- Lampiran foto (v1.6) ----------------

    /** Ambil foto dari galeri/kamera, simpan terenkripsi, kaitkan ke catatan. */
    suspend fun addAttachment(noteId: Long, uri: Uri): Long = withContext(Dispatchers.IO) { dataMutex.withLock {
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
    } }

    /** v1.8: foto yang sudah disalin ke penyimpanan Notara (mis. dari menu Bagikan). */
    suspend fun addAttachmentFromFile(noteId: Long, file: java.io.File): Long = withContext(Dispatchers.IO) { dataMutex.withLock {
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
    } }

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

    suspend fun saveReminder(input: Reminder): Long = withContext(Dispatchers.IO) {
        val dao = db().reminderDao()
        val reminder = ReminderRepeat.anchored(input)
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
            nextOf(reminder, maxOf(now, reminder.triggerAt) + 1) ?: reminder.copy(enabled = false)
        }
        saveReminder(updated)
    }

    /**
     * v2.6: pengingat berulang yang dimajukan ke sesudah [from]. Peringatan acara dihitung dari
     * acaranya (menit sebelum mulai bisa jatuh di tanggal lain), selain itu dari titik awalnya.
     */
    private suspend fun nextOf(reminder: Reminder, from: Long): Reminder? {
        val event = db().eventDao().getByReminderId(reminder.id)
        return if (event != null) CalendarMath.nextAlertTime(event, from)?.let { reminder.copy(triggerAt = it) }
        else ReminderRepeat.advance(reminder, from)
    }

    /** Nyalakan/matikan pengingat. Yang sudah lewat digeser ke waktu berikutnya. */
    suspend fun setReminderEnabled(reminder: Reminder, enabled: Boolean) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val updated = when {
            !enabled || reminder.triggerAt >= now -> reminder
            // Pengingat sekali yang sudah lewat: besok (atau hari pertama yang belum lewat) jam yang sama.
            reminder.repeatType == RepeatType.NONE -> {
                var t = reminder.triggerAt
                while (t < now) t = CalendarMath.addDays(t, 1)
                reminder.copy(triggerAt = t)
            }
            else -> nextOf(reminder, now) ?: reminder
        }
        saveReminder(updated.copy(enabled = enabled))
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
                enabled = nextAlert != null,
                // Peringatan acara dihitung dari acaranya, bukan dari titik awal pengingat.
                anchorAt = 0L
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
        WidgetUpdater.updateAll(app)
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
        WidgetUpdater.updateAll(app)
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
     * v1.9: ditulis bertahap ke [out] (foto satu per satu), plus target tabungan &
     * utang piutang. [out] tidak ditutup di sini.
     */
    suspend fun exportTo(out: java.io.OutputStream, includePhotos: Boolean = true) = withContext(Dispatchers.IO) {
        dataMutex.withLock {
            val database = db()
            val attachmentRows = database.attachmentDao().getAll()
            val photosFit = includePhotos && attachmentRows.sumOf { it.sizeBytes } <= MAX_BACKUP_PHOTO_BYTES
            // v2.0: rekaman suara ikut bila totalnya tidak terlalu besar.
            val voiceRows = database.voiceDao().getAll()
            val voicesFit = includePhotos && voiceRows.sumOf { it.sizeBytes } <= MAX_BACKUP_PHOTO_BYTES
            if (includePhotos && !voicesFit && voiceRows.isNotEmpty()) {
                CrashReporter.log(app, "Rekaman suara tidak ikut backup: total terlalu besar")
            }
            if (includePhotos && !photosFit && attachmentRows.isNotEmpty()) {
                CrashReporter.log(app, "Foto tidak ikut backup: total terlalu besar")
            }
            val writer = java.io.BufferedWriter(java.io.OutputStreamWriter(out, Charsets.UTF_8), 64 * 1024)
            // v2.8: catatan di Tempat sampah, coretan, dan stiker ikut backup.
            val allNotes = database.noteDao().getAll()
            val inks = database.inkDao().noteIds().mapNotNull { id ->
                database.inkDao().get(id)?.let { Backup28.Ink(id, it.doc().encode()) }
            }
            val stickerRows = database.stickerDao().getAll()
            val stickersFit = includePhotos && stickerRows.sumOf { it.sizeBytes } <= MAX_BACKUP_PHOTO_BYTES
            if (includePhotos && !stickersFit) CrashReporter.log(app, "Stiker tidak ikut backup: total terlalu besar")
            Backup.write(
                writer,
                notes = allNotes.filter { it.deletedAt == 0L },
                reminders = database.reminderDao().getAll(),
                events = database.eventDao().getAll(),
                finance = database.financeDao().getAll(),
                budgets = database.budgetDao().getAll(),
                recurring = database.recurringDao().getAll(),
                goals = database.savingsDao().getGoals(),
                deposits = database.savingsDao().getDeposits(),
                debts = database.debtDao().getDebts(),
                payments = database.debtDao().getPayments(),
                photos = if (photosFit) attachmentRows else null,
                extras = Backup20.Extras(
                    journal = database.journalDao().getAll(),
                    habits = database.habitDao().getHabits(),
                    habitChecks = database.habitDao().getChecks(),
                    secretNotes = database.secretDao().getAll(),
                    vault = SecretVault.meta(app),
                    v21 = Backup21.Data(
                        subjects = database.studyDao().getSubjects(),
                        slots = database.studyDao().getSlots(),
                        tasks = database.studyDao().getTasks(),
                        sessions = database.focusDao().getAll(),
                        cleanEvents = database.cleanDao().getEvents(),
                        texts = database.cleanDao().getTexts()
                    )
                ),
                v28 = Backup28.Data(trash = allNotes.filter { it.deletedAt > 0L }, inks = inks),
                stickers = if (stickersFit) stickerRows else null,
                stickerData = { s ->
                    runCatching { Base64.encodeToString(com.notara.app.media.StickerStore.read(app, s.key), Base64.NO_WRAP) }
                        .onFailure { CrashReporter.logError(app, "Stiker tidak bisa dibaca untuk backup", it) }
                        .getOrNull()
                },
                voices = if (voicesFit) voiceRows else null,
                voiceData = { v ->
                    runCatching { Base64.encodeToString(com.notara.app.media.VoiceStore.readBytes(app, v.fileName), Base64.NO_WRAP) }
                        .onFailure { CrashReporter.logError(app, "Rekaman ${v.id} tidak bisa dibaca untuk backup", it) }
                        .getOrNull()
                }
            ) { a ->
                runCatching { Base64.encodeToString(AttachmentStore.readJpeg(app, a.fileName), Base64.NO_WRAP) }
                    .onFailure { CrashReporter.logError(app, "Foto ${a.id} tidak bisa dibaca untuk backup", it) }
                    .getOrNull()
            }
            writer.flush()
        }
    }

    /** Backup sebagai teks (untuk backup kecil / pengujian). */
    suspend fun exportJson(includePhotos: Boolean = true): String {
        val bytes = java.io.ByteArrayOutputStream()
        exportTo(bytes, includePhotos)
        return bytes.toString("UTF-8")
    }

    /** Ganti SEMUA data dengan isi backup. Mengembalikan ringkasan. */
    suspend fun importJson(text: String): Backup.Parsed = withContext(Dispatchers.IO) {
        // Parse dulu: file rusak ditolak sebelum ada data yang disentuh.
        val parsed = Backup.fromJson(text)
        dataMutex.withLock {
            try {
                importLocked(parsed)
            } finally {
                // v1.9: apa pun yang terjadi (gagal di tengah, dibatalkan), alarm
                // pengingat dipasang lagi sesuai isi database.
                withContext(kotlinx.coroutines.NonCancellable) {
                    runCatching { ReminderScheduler.rescheduleAll(app) }
                    runCatching { RecurringScheduler.scheduleNext(app) }
                    WidgetUpdater.updateAll(app)
                }
            }
        }
        parsed
    }

    private suspend fun importLocked(parsed: Backup.Parsed) {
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
        // v2.0: rekaman suara dari backup ditulis dulu (di luar transaksi database).
        val restoredVoices = parsed.voices?.mapNotNull { v ->
            runCatching {
                val (name, size) = com.notara.app.media.VoiceStore.saveBytes(app, Base64.decode(v.dataBase64, Base64.NO_WRAP))
                v.meta.copy(fileName = name, sizeBytes = size)
            }.onFailure { CrashReporter.logError(app, "Rekaman backup ${v.meta.id} gagal dipulihkan", it) }.getOrNull()
        } ?: emptyList()
        // v2.8: stiker dari backup ditulis dulu; yang sudah ada di HP dipertahankan.
        val restoredStickers = parsed.v28.stickers.mapNotNull { s ->
            runCatching {
                com.notara.app.media.StickerStore.restore(app, s.meta.key, Base64.decode(s.dataBase64, Base64.NO_WRAP))
                s.meta
            }.onFailure { CrashReporter.logError(app, "Stiker backup gagal dipulihkan", it) }.getOrNull()
        }
        // Backup lama tanpa Tempat sampah: isi sampah di HP tidak ikut hilang, kecuali catatan yang
        // sama memang ada di backup (berarti dipulihkan jadi aktif).
        val current = database.noteDao().getAll()
        val activeIds = parsed.notes.map { it.id }.toSet()
        val trashRows = if (parsed.v28.hasTrash) parsed.v28.trash else current.filter { it.deletedAt > 0L && it.id !in activeIds }
        val keptInks = if (parsed.v28.hasInks) emptyList() else {
            // Backup lama tanpa coretan: coretan dipertahankan untuk catatan yang masih ada (seperti foto).
            val old = current.associateBy { it.id }
            (parsed.notes + trashRows).mapNotNull { n ->
                val was = old[n.id] ?: return@mapNotNull null
                database.inkDao().get(n.id)?.let { NoteInk.of(n.id, it.doc().remapped(was.content, n.content)) }
            }
        }
        val restoredInks = parsed.v28.inks.mapNotNull { ink ->
            InkDoc.decode(ink.data).takeIf { !it.isEmpty }?.let { NoteInk.of(ink.noteId, it) }
        }
        // Backup tanpa bagian foto: foto yang sudah ada dipertahankan untuk catatan yang masih ada.
        val newNoteIds = activeIds + trashRows.map { it.id }
        // Sampah HP yang dipertahankan membawa foto & rekamannya sendiri (id baru, supaya tidak
        // menimpa baris dari backup).
        val localTrash = if (parsed.v28.hasTrash) emptySet() else trashRows.map { it.id }.toSet()
        val keptVoices = if (parsed.voices != null) database.voiceDao().getAll().filter { it.noteId in localTrash }.map { it.copy(id = 0) } else
            database.voiceDao().getAll().filter { it.noteId in newNoteIds }
        val keptPhotos = if (parsed.hasAttachments) database.attachmentDao().getAll().filter { it.noteId in localTrash }.map { it.copy(id = 0) } else
            database.attachmentDao().getAll().filter { it.noteId in newNoteIds }
        database.withTransaction {
            // Urutan hapus mengikuti kaitan: acara -> pengingat -> catatan.
            database.eventDao().deleteAll()
            database.reminderDao().deleteAll()
            database.noteDao().deleteAll()
            (parsed.notes + trashRows).forEach { database.noteDao().insert(it) }
            (restoredInks + keptInks).forEach { database.inkDao().put(it) }
            restoredStickers.forEach { s ->
                val mine = database.stickerDao().get(s.key)
                database.stickerDao().put(if (mine?.starred == true) s.copy(starred = true) else s)
            }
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
        parsed.extras.vault?.takeIf { parsed.extras.hasSecret }?.let { SecretVault.restore(app, it) }
        com.notara.app.media.VoiceStore.cleanupOrphans(app, database.voiceDao().getAll().map { it.fileName }.toSet())
        runCatching { database.habitDao().getHabits().forEach { syncHabitReminder(it.id) } }
            .onFailure { CrashReporter.logError(app, "Pengingat kebiasaan gagal dibuat ulang", it) }
        runCatching { database.studyDao().getTasks().forEach { syncTaskReminder(it.id) } }
            .onFailure { CrashReporter.logError(app, "Pengingat tugas gagal dibuat ulang", it) }
        com.notara.app.media.StickerStore.cleanupOrphans(app, database.stickerDao().getAll().map { it.key }.toSet())
        // File foto yang tidak lagi dipakai dibersihkan.
        AttachmentStore.cleanupOrphans(app, database.attachmentDao().getAll().map { it.fileName }.toSet())
        // v1.9: pengingat setoran & jatuh tempo dibuat ulang dari datanya.
        runCatching { resyncFinanceReminders() }
            .onFailure { CrashReporter.logError(app, "Pengingat tabungan/utang gagal dibuat ulang", it) }
    }

    // ---------------- Target tabungan (v1.9) ----------------

    suspend fun saveGoal(goal: SavingsGoal): Long = withContext(Dispatchers.IO) {
        val dao = db().savingsDao()
        val now = System.currentTimeMillis()
        val clean = goal.copy(name = goal.name.trim(), updatedAt = now)
        val id = if (clean.id == 0L) dao.insertGoal(clean.copy(createdAt = now)) else {
            // reminderId dikelola di sini; jangan tertimpa nilai lama dari layar.
            val stored = dao.getGoal(clean.id)
            dao.updateGoal(clean.copy(reminderId = stored?.reminderId)); clean.id
        }
        syncGoalReminder(id)
        WidgetUpdater.updateAll(app)
        id
    }

    suspend fun deleteGoal(goal: SavingsGoal) = withContext(Dispatchers.IO) {
        val database = db()
        val stored = database.savingsDao().getGoal(goal.id) ?: return@withContext
        removeLinkedReminder(stored.reminderId)
        database.withTransaction {
            database.savingsDao().deleteDepositsFor(stored.id)
            database.savingsDao().deleteGoal(stored)
        }
    }

    suspend fun addDeposit(deposit: SavingsDeposit) = withContext(Dispatchers.IO) {
        val dao = db().savingsDao()
        if (dao.getGoal(deposit.goalId) == null) return@withContext
        dao.insertDeposit(deposit.copy(note = deposit.note.trim()))
        syncGoalReminder(deposit.goalId)
    }

    suspend fun deleteDeposit(deposit: SavingsDeposit) = withContext(Dispatchers.IO) {
        db().savingsDao().deleteDeposit(deposit)
        syncGoalReminder(deposit.goalId)
    }

    /** Pengingat setoran: dibuat/diperbarui/dihapus sesuai target dan progresnya. */
    private suspend fun syncGoalReminder(goalId: Long) {
        val dao = db().savingsDao()
        val goal = dao.getGoal(goalId) ?: return
        val saved = dao.savedFor(goalId).coerceAtLeast(0L)
        val reached = goal.targetAmount in 1..saved
        val wanted = goal.hasReminder && !goal.archived && !reached
        val progress = SavingsMath.progress(
            goal, listOf(SavingsDeposit(goalId = goalId, amount = saved)), System.currentTimeMillis()
        )
        val description = buildString {
            append("Terkumpul ").append(Money.format(saved)).append(" dari ").append(Money.format(goal.targetAmount))
            append(" (").append((progress.fraction * 100).toInt()).append("%)")
            progress.suggested?.let { append(" · saran setor ").append(Money.format(it)) }
        }
        val id = syncLinkedReminder(
            currentId = goal.reminderId,
            anchor = if (wanted) goal.remindAt else null,
            repeat = goal.remindRepeatType,
            title = "Setor tabungan: " + goal.name.ifBlank { "Target" },
            description = description
        )
        if (id != goal.reminderId) dao.updateGoal(goal.copy(reminderId = id))
    }

    // ---------------- Utang piutang (v1.9) ----------------

    suspend fun saveDebt(debt: Debt): Long = withContext(Dispatchers.IO) {
        val dao = db().debtDao()
        val now = System.currentTimeMillis()
        val clean = debt.copy(person = debt.person.trim(), note = debt.note.trim(), updatedAt = now)
        val id = if (clean.id == 0L) dao.insertDebt(clean.copy(createdAt = now)) else {
            val stored = dao.getDebt(clean.id)
            dao.updateDebt(clean.copy(reminderId = stored?.reminderId)); clean.id
        }
        settleIfPaid(id)
        syncDebtReminder(id)
        id
    }

    suspend fun deleteDebt(debt: Debt) = withContext(Dispatchers.IO) {
        val database = db()
        val stored = database.debtDao().getDebt(debt.id) ?: return@withContext
        removeLinkedReminder(stored.reminderId)
        database.withTransaction {
            database.debtDao().deletePaymentsFor(stored.id)
            database.debtDao().deleteDebt(stored)
        }
    }

    suspend fun addDebtPayment(payment: DebtPayment) = withContext(Dispatchers.IO) {
        val dao = db().debtDao()
        if (dao.getDebt(payment.debtId) == null || payment.amount <= 0L) return@withContext
        dao.insertPayment(payment.copy(note = payment.note.trim()))
        settleIfPaid(payment.debtId)
        syncDebtReminder(payment.debtId)
    }

    suspend fun deleteDebtPayment(payment: DebtPayment) = withContext(Dispatchers.IO) {
        val dao = db().debtDao()
        dao.deletePayment(payment)
        // Pembayaran dihapus: utang yang tadinya lunas karena pembayaran ini dibuka lagi.
        dao.getDebt(payment.debtId)?.let { d ->
            if (d.isSettled && dao.paidFor(d.id) < d.amount) dao.updateDebt(d.copy(settledAt = 0L, updatedAt = System.currentTimeMillis()))
        }
        syncDebtReminder(payment.debtId)
    }

    /** Tandai lunas / belum lunas secara manual. */
    suspend fun setDebtSettled(debt: Debt, settled: Boolean) = withContext(Dispatchers.IO) {
        val dao = db().debtDao()
        val stored = dao.getDebt(debt.id) ?: return@withContext
        val now = System.currentTimeMillis()
        dao.updateDebt(stored.copy(settledAt = if (settled) now else 0L, updatedAt = now))
        syncDebtReminder(stored.id)
    }

    private suspend fun settleIfPaid(debtId: Long) {
        val dao = db().debtDao()
        val d = dao.getDebt(debtId) ?: return
        if (!d.isSettled && d.amount > 0L && dao.paidFor(debtId) >= d.amount) {
            val now = System.currentTimeMillis()
            dao.updateDebt(d.copy(settledAt = now, updatedAt = now))
        }
    }

    private suspend fun syncDebtReminder(debtId: Long) {
        val dao = db().debtDao()
        val debt = dao.getDebt(debtId) ?: return
        val remaining = (debt.amount - dao.paidFor(debtId)).coerceAtLeast(0L)
        val time = if (debt.isSettled) null else DebtMath.reminderTime(debt.dueAt, debt.remindDaysBefore)
        val who = debt.person.ifBlank { "seseorang" }
        val id = syncLinkedReminder(
            currentId = debt.reminderId,
            anchor = time,
            repeat = RepeatType.NONE,
            title = if (debt.directionType == DebtDirection.OWE) "Bayar utang ke $who" else "Tagih piutang dari $who",
            description = "Sisa ${Money.format(remaining)} · jatuh tempo " +
                SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(Date(debt.dueAt))
        )
        if (id != debt.reminderId) dao.updateDebt(debt.copy(reminderId = id))
    }

    /** Pasang ulang pengingat semua target & utang (setelah import). */
    private suspend fun resyncFinanceReminders() {
        val database = db()
        database.savingsDao().getGoals().forEach { syncGoalReminder(it.id) }
        database.debtDao().getDebts().forEach { syncDebtReminder(it.id) }
    }

    private suspend fun removeLinkedReminder(reminderId: Long?) {
        if (reminderId == null) return
        val dao = db().reminderDao()
        ReminderScheduler.cancel(app, reminderId)
        dao.getById(reminderId)?.let { dao.delete(it) }
        WidgetUpdater.updateAll(app)
    }

    /**
     * Buat/perbarui/hapus satu baris [Reminder] milik target tabungan atau utang.
     * [anchor] null = tidak perlu pengingat (baris lama dihapus). Mengembalikan id barisnya.
     */
    private suspend fun syncLinkedReminder(
        currentId: Long?,
        anchor: Long?,
        repeat: RepeatType,
        title: String,
        description: String
    ): Long? {
        val dao = db().reminderDao()
        val existing = currentId?.let { dao.getById(it) }
        if (anchor == null || anchor <= 0L) {
            if (existing != null) {
                ReminderScheduler.cancel(app, existing.id)
                dao.delete(existing)
                WidgetUpdater.updateAll(app)
            }
            return null
        }
        val now = System.currentTimeMillis()
        val draft = (existing ?: Reminder(title = "", triggerAt = anchor)).copy(
            title = title,
            description = description,
            triggerAt = anchor,
            repeat = repeat.name,
            anchorAt = if (repeat == RepeatType.NONE) 0L else anchor
        )
        // Pengingat berulang yang titik awalnya sudah lewat: tampilkan waktu berikutnya.
        val next = ReminderScheduler.nextTriggerFrom(draft, now)
        val reminder = draft.copy(triggerAt = next ?: anchor, enabled = next != null)
        val id = if (existing == null) dao.insert(reminder) else {
            dao.update(reminder); reminder.id
        }
        ReminderScheduler.schedule(app, reminder.copy(id = id))
        WidgetUpdater.updateAll(app)
        return id
    }

    /** v1.9: jenis pemilik pengingat (untuk label di tab Pengingat & tujuan notifikasi). */
    suspend fun financeOwnerOf(reminderId: Long): String? = withContext(Dispatchers.IO) {
        val database = db()
        when {
            database.savingsDao().getGoalByReminder(reminderId) != null -> "goal"
            database.debtDao().getDebtByReminder(reminderId) != null -> "debt"
            else -> null
        }
    }

    // ---------------- Jurnal & mood (v2.0) ----------------

    /** Simpan jurnal hari [dayKey]. Mood 0 dan teks kosong = entri dihapus. */
    suspend fun saveJournal(dayKey: Int, mood: Int, text: String) = withContext(Dispatchers.IO) {
        val dao = db().journalDao()
        val existing = dao.getByDay(dayKey)
        val cleanText = text.trimEnd()
        val now = System.currentTimeMillis()
        when {
            mood == 0 && cleanText.isBlank() -> existing?.let { dao.delete(it) }
            existing == null -> dao.insert(JournalEntry(dayKey = dayKey, mood = mood.coerceIn(0, 5), text = cleanText))
            else -> dao.update(existing.copy(mood = mood.coerceIn(0, 5), text = cleanText, updatedAt = now))
        }
        Unit
    }

    suspend fun journalFor(dayKey: Int): JournalEntry? = withContext(Dispatchers.IO) { db().journalDao().getByDay(dayKey) }

    // ---------------- Kebiasaan (v2.0) ----------------

    suspend fun saveHabit(habit: Habit): Long = withContext(Dispatchers.IO) {
        val dao = db().habitDao()
        val now = System.currentTimeMillis()
        val id = if (habit.id == 0L) {
            val order = (dao.getHabits().maxOfOrNull { it.sortOrder } ?: 0) + 1
            dao.insertHabit(habit.copy(sortOrder = order, createdAt = now, updatedAt = now))
        } else {
            val current = dao.getHabit(habit.id)
            dao.updateHabit(habit.copy(reminderId = current?.reminderId ?: habit.reminderId, updatedAt = now))
            habit.id
        }
        syncHabitReminder(id)
        id
    }

    suspend fun deleteHabit(habit: Habit) = withContext(Dispatchers.IO) {
        val dao = db().habitDao()
        val current = dao.getHabit(habit.id) ?: return@withContext
        dao.deleteHabit(current)
        removeLinkedReminder(current.reminderId)
    }

    suspend fun setHabitDone(habitId: Long, dayKey: Int, done: Boolean) = withContext(Dispatchers.IO) {
        val dao = db().habitDao()
        if (done) dao.insertCheck(HabitCheck(habitId = habitId, dayKey = dayKey)) else dao.deleteCheck(habitId, dayKey)
        Unit
    }

    /**
     * Untuk penerima alarm: null bila [reminderId] bukan pengingat kebiasaan,
     * true bila kebiasaannya sudah dicentang hari ini (notifikasi dilewati).
     */
    suspend fun habitDoneToday(reminderId: Long): Boolean? = withContext(Dispatchers.IO) {
        val dao = db().habitDao()
        val habit = dao.getHabitByReminder(reminderId) ?: return@withContext null
        dao.isChecked(habit.id, CalendarMath.dayKey(System.currentTimeMillis())) > 0
    }

    private suspend fun syncHabitReminder(habitId: Long) {
        val dao = db().habitDao()
        val habit = dao.getHabit(habitId) ?: return
        val anchor = if (habit.archived || !habit.hasReminder) null else {
            CalendarMath.startOfDay(System.currentTimeMillis()) + habit.remindMinutes * 60_000L
        }
        val id = syncLinkedReminder(
            habit.reminderId,
            anchor,
            RepeatType.DAILY,
            "Kebiasaan: " + habit.name,
            "Jangan lupa centang di bagian Diri"
        )
        if (id != habit.reminderId) dao.updateHabit(habit.copy(reminderId = id))
    }

    // ---------------- Catatan rahasia (v2.0) ----------------

    suspend fun saveSecret(note: SecretNote): Long = withContext(Dispatchers.IO) {
        val dao = db().secretDao()
        if (note.id == 0L) dao.insert(note) else {
            dao.update(note); note.id
        }
    }

    suspend fun deleteSecret(note: SecretNote) = withContext(Dispatchers.IO) { db().secretDao().delete(note) }

    /** v2.8: pindah ke / keluar dari sampah brankas. */
    suspend fun setSecretTrashed(id: Long, trashed: Boolean) = withContext(Dispatchers.IO) {
        val dao = db().secretDao()
        dao.getAll().firstOrNull { it.id == id }?.let { dao.update(it.copy(deletedAt = if (trashed) System.currentTimeMillis() else 0L)) }
        Unit
    }

    suspend fun allSecrets(): List<SecretNote> = withContext(Dispatchers.IO) { db().secretDao().getAll() }

    /** Ganti PIN rahasia: semua catatan dienkripsi ulang dalam satu transaksi. */
    suspend fun replaceSecrets(notes: List<SecretNote>) = withContext(Dispatchers.IO) {
        val database = db()
        database.withTransaction { notes.forEach { database.secretDao().update(it) } }
    }

    /** Lupa PIN rahasia: semua catatan rahasia dihapus (tidak bisa dibuka lagi). */
    suspend fun wipeSecrets() = withContext(Dispatchers.IO) { db().secretDao().deleteAll() }

    // ---------------- Rekaman suara (v2.0) ----------------

    suspend fun addVoice(noteId: Long, recording: java.io.File, durationMs: Long): Long = withContext(Dispatchers.IO) {
        dataMutex.withLock {
            val (name, size) = com.notara.app.media.VoiceStore.saveFromFile(app, recording)
            try {
                val id = db().voiceDao().insert(VoiceNote(noteId = noteId, fileName = name, durationMs = durationMs, sizeBytes = size))
                touchNote(noteId)
                id
            } catch (e: Exception) {
                com.notara.app.media.VoiceStore.delete(app, name)
                throw e
            }
        }
    }

    suspend fun deleteVoice(voice: VoiceNote) = withContext(Dispatchers.IO) {
        db().voiceDao().delete(voice)
        com.notara.app.media.VoiceStore.delete(app, voice.fileName)
        touchNote(voice.noteId)
    }

    // ---------------- Pelajaran, tugas, fokus (v2.1) ----------------

    suspend fun saveSubject(subject: Subject): Long = withContext(Dispatchers.IO) {
        val dao = db().studyDao()
        val now = System.currentTimeMillis()
        if (subject.id == 0L) {
            dao.insertSubject(subject.copy(sortOrder = dao.maxSubjectOrder() + 1, createdAt = now, updatedAt = now))
        } else {
            dao.updateSubject(subject.copy(updatedAt = now)); subject.id
        }
    }

    /** Hapus mata pelajaran: jam pelajarannya ikut terhapus, tugasnya tetap (tanpa mapel). */
    suspend fun deleteSubject(subject: Subject) = withContext(Dispatchers.IO) { db().studyDao().deleteSubject(subject) }

    suspend fun saveSlot(slot: ClassSlot): Long = withContext(Dispatchers.IO) {
        val dao = db().studyDao()
        if (slot.id == 0L) dao.insertSlot(slot) else {
            dao.updateSlot(slot); slot.id
        }
    }

    suspend fun deleteSlot(slot: ClassSlot) = withContext(Dispatchers.IO) { db().studyDao().deleteSlot(slot) }

    suspend fun saveTask(task: SchoolTask): Long = withContext(Dispatchers.IO) {
        val dao = db().studyDao()
        val now = System.currentTimeMillis()
        val id = if (task.id == 0L) {
            dao.insertTask(task.copy(createdAt = now, updatedAt = now))
        } else {
            val current = dao.getTask(task.id)
            dao.updateTask(task.copy(reminderId = current?.reminderId ?: task.reminderId, updatedAt = now))
            task.id
        }
        syncTaskReminder(id)
        id
    }

    suspend fun setTaskDone(taskId: Long, done: Boolean) = withContext(Dispatchers.IO) {
        val dao = db().studyDao()
        val current = dao.getTask(taskId) ?: return@withContext
        val now = System.currentTimeMillis()
        dao.updateTask(current.copy(done = done, doneAt = if (done) now else 0, updatedAt = now))
        syncTaskReminder(taskId)
    }

    suspend fun deleteTask(task: SchoolTask) = withContext(Dispatchers.IO) {
        val dao = db().studyDao()
        val current = dao.getTask(task.id) ?: return@withContext
        dao.deleteTask(current)
        removeLinkedReminder(current.reminderId)
    }

    /** True bila [reminderId] adalah pengingat tugas (notifikasinya membuka Belajar). */
    suspend fun isTaskReminder(reminderId: Long): Boolean = withContext(Dispatchers.IO) {
        db().studyDao().getTaskByReminder(reminderId) != null
    }

    private suspend fun syncTaskReminder(taskId: Long) {
        val dao = db().studyDao()
        val task = dao.getTask(taskId) ?: return
        val subject = task.subjectId?.let { id -> dao.getSubjects().firstOrNull { it.id == id } }
        val due = if (task.hasDue) SimpleDateFormat("EEE d MMM, HH.mm", Locale("id", "ID")).format(Date(task.dueAt)) else ""
        val id = syncLinkedReminder(
            task.reminderId,
            StudyMath.reminderTime(task),
            RepeatType.NONE,
            "Tugas: " + task.title,
            listOfNotNull(subject?.name, due.ifEmpty { null }?.let { "tenggat $it" }).joinToString(" · ")
        )
        if (id != task.reminderId) dao.updateTask(task.copy(reminderId = id))
    }

    /** Mulai sesi fokus baru; mengembalikan id-nya. */
    suspend fun startFocusSession(subjectId: Long?, minutes: Int, startedAt: Long): Long = withContext(Dispatchers.IO) {
        db().focusDao().insert(FocusSession(subjectId = subjectId, startedAt = startedAt, plannedMinutes = minutes))
    }

    /** Tutup sesi fokus [id] (sekali saja; panggilan kedua diabaikan). */
    suspend fun finishFocusSession(id: Long, endedAt: Long, completed: Boolean, endedBy: String) = withContext(Dispatchers.IO) {
        val dao = db().focusDao()
        val session = dao.get(id) ?: return@withContext
        if (session.endedAt > 0) return@withContext
        val minutes = (((endedAt - session.startedAt) / 60_000L).toInt()).coerceIn(0, session.plannedMinutes)
        dao.update(session.copy(endedAt = endedAt, actualMinutes = minutes, completed = completed, endedBy = endedBy))
    }

    suspend fun deleteFocusSession(session: FocusSession) = withContext(Dispatchers.IO) { db().focusDao().delete(session) }

    // ---------------- Hari bersih (v2.1) ----------------

    suspend fun addCleanEvent(kind: String, note: String = "", at: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        db().cleanDao().insertEvent(CleanEvent(at = at, kind = kind, note = note))
        Unit
    }

    suspend fun deleteCleanEvent(event: CleanEvent) = withContext(Dispatchers.IO) { db().cleanDao().deleteEvent(event) }

    suspend fun saveSelfText(key: String, text: String) = withContext(Dispatchers.IO) {
        db().cleanDao().upsertText(SelfText(key = key, text = text.trimEnd()))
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
        /** Lama catatan disimpan di Tempat sampah. */
        const val TRASH_DAYS = 30L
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
