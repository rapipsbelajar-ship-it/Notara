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
    val habits: Flow<List<Habit>> = dbFlow(emptyList()) { it.habitDao().observeHabits() }
    val habitChecks: Flow<List<HabitCheck>> = dbFlow(emptyList()) { it.habitDao().observeChecks() }
    /** v3.0: centang kebiasaan yang ikut menyiram tanaman, mulai hari pertama memakai 3.0. */
    val plantWaters: Flow<List<Long>> by lazy {
        kotlinx.coroutines.flow.combine(habitChecks, book.personal) { checks, personal ->
            PlantMath.waters(checks, personal[PersonalKeys.PLANT_HABITS]?.toLongOrNull() ?: 0L) + PlantMath.journalWaters(personal[PersonalKeys.PLANT_JOURNAL])
        }
    }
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
    internal val dataMutex = Mutex()

    /** v3.0: format, versi, template, kartu, PDF, huruf, dan profil. */
    val book = Notebook(app, dataMutex)

    /** v3.1: jurnal, suasana hati, dan surat untuk diri sendiri. */
    val diary = Diary(app, dataMutex, this)

    /** v3.2: nilai per mapel dan rencana ujian. */
    val school = SchoolDesk(app, this)
    /** v3.1: pengingat untuk ditampilkan. Pengingat surat diurus dari halaman Surat, jadi tidak ikut daftar. */
    val shownReminders: Flow<List<Reminder>> = kotlinx.coroutines.flow.combine(reminders, diary.letters) { all, letters ->
        val hidden = letters.mapNotNullTo(HashSet()) { it.reminderId }
        if (hidden.isEmpty()) all else all.filter { it.id !in hidden }
    }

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

    /** v3.0: pindah folder saja; isinya dan waktu ubahnya tetap. */
    suspend fun setFolder(id: Long, folder: String) = withContext(Dispatchers.IO) { db().noteDao().setFolder(id, folder) }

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
        diary.purgeExpired(now)
    }

    /**
     * Isi dan coretan ditulis bersamaan supaya tambatan coretan selalu cocok dengan barisnya.
     * [ink] null = coretan tidak berubah.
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
            if (ink != null) putInk(database, id, row)
            id
        }
    }

    private suspend fun putInk(database: AppDatabase, id: Long, row: NoteInk?) {
        if (row == null) database.inkDao().delete(id)
        else database.inkDao().put(NoteInk(id, row.data, row.strokes, row.stickerKeys))
    }

    /** Hasil simpan dari editor. [copyId] = catatan tersendiri berisi versi laptop bila bentrok (0 = tidak ada). */
    class EditorSaved(val note: Note, val inkFull: Boolean, val copyId: Long)

    /**
     * v2.9: simpan dari editor, disatukan dengan isi database ([NoteMerge]) dalam satu transaksi.
     * Coretan yang melewati batas ukuran tidak menggagalkan penyimpanan tulisannya.
     */
    suspend fun saveFromEditor(mine: Note, ink: InkDoc?, base: NoteBase?, format: String? = null): EditorSaved = withContext(Dispatchers.IO) {
        val database = db()
        database.withTransaction {
            val dao = database.noteDao()
            val stored = if (mine.id == 0L) null else dao.getById(mine.id)
            val merged = NoteMerge.merge(base, mine, stored)
            // Coretan mengikuti baris isi yang akhirnya disimpan.
            val doc = if (ink != null && merged.storedContent) ink.remapped(mine.content, merged.note.content) else ink
            val row = doc?.takeIf { !it.isEmpty }?.let { NoteInk.of(mine.id, it) }
            val full = (row?.data?.size ?: 0) > NoteInk.MAX_BYTES
            // v3.0: isi sebelum perubahan ini disimpan sebagai versi, paling sering sekali sepuluh menit.
            if (stored != null && (stored.content != merged.note.content || doc != null)) book.keepVersion(database, stored, if (merged.copy != null) Notebook.SYNC else Notebook.AUTO)
            // Catatan yang barisnya hilang (dibuang dari laptop) ditulis lagi, bukan lenyap diam-diam.
            val id = if (stored == null) dao.insert(merged.note) else { dao.update(merged.note); mine.id }
            if (doc != null && !full) putInk(database, id, row)
            book.writeFormat(database, id, format.takeIf { !merged.storedContent }, if (doc != null && !full) doc.searchText() else null)
            val copy = merged.copy?.let { dao.insert(it) } ?: 0L
            EditorSaved(merged.note.copy(id = id), full, copy)
        }.also { com.notara.app.widget.NotesWidget.refresh(app) }
    }

    suspend fun noteById(id: Long): Note? = withContext(Dispatchers.IO) { AppDatabase.get(app).noteDao().getById(id) }

    suspend fun inkOf(noteId: Long): InkDoc = withContext(Dispatchers.IO) {
        if (noteId == 0L) InkDoc.EMPTY else db().inkDao().get(noteId)?.doc() ?: InkDoc.EMPTY
    }

    /** Isi catatan diganti di luar editor (laptop): coretan ikut disesuaikan ke baris barunya. */
    suspend fun saveNoteRemapped(note: Note): Long {
        val old = withContext(Dispatchers.IO) { if (note.id == 0L) null else db().noteDao().getById(note.id) }
        if (old == null || old.content == note.content) return saveNoteWithInk(note, null)
        val ink = inkOf(note.id)
        withContext(Dispatchers.IO) { db().let { d -> d.withTransaction { book.keepVersion(d, old, Notebook.SYNC) } } }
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
        if (event.id != 0L) school.follow(saved)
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
    internal suspend fun resyncFinanceReminders() {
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
            database.diaryDao().letterByReminder(reminderId) != null -> "letter"
            else -> null
        }
    }

    // ---------------- Jurnal (v3.1, lihat Diary) ----------------

    internal suspend fun linkReminder(currentId: Long?, anchor: Long?, repeat: RepeatType, title: String, description: String): Long? = syncLinkedReminder(currentId, anchor, repeat, title, description)
    internal suspend fun dropLinkedReminder(reminderId: Long?) = removeLinkedReminder(reminderId)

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

    /**
     * Tandai kebiasaan. Satu kebiasaan hanya punya satu tanda per hari (dijaga indeks unik di
     * database), jadi ditekan berkali-kali dari notifikasi, aplikasi, atau laptop tetap dihitung
     * sekali, termasuk untuk tanamannya. Hasilnya true bila tandanya benar-benar baru.
     */
    suspend fun setHabitDone(habitId: Long, dayKey: Int, done: Boolean): Boolean = withContext(Dispatchers.IO) {
        val dao = db().habitDao()
        val fresh = if (done) dao.insertCheck(HabitCheck(habitId = habitId, dayKey = dayKey)) != -1L
        else { dao.deleteCheck(habitId, dayKey); false }
        // Sudah dikerjakan: notifikasinya tidak perlu menunggu lagi.
        if (done && dayKey == CalendarMath.dayKey(System.currentTimeMillis())) {
            dao.getHabit(habitId)?.reminderId?.let { com.notara.app.reminder.Notifications.dismiss(app, it) }
        }
        WidgetUpdater.updateAll(app)
        fresh
    }

    suspend fun habitNameOf(reminderId: Long): String? = withContext(Dispatchers.IO) { db().habitDao().getHabitByReminder(reminderId)?.name }

    /**
     * v3.0: tombol Selesai di notifikasi. Kebiasaan ditandai untuk [dayKey] (hari notifikasinya
     * muncul), tugas ditandai selesai, pengingat sekali yang sempat ditunda dimatikan.
     */
    suspend fun finishFromNotification(reminderId: Long, dayKey: Int) = withContext(Dispatchers.IO) {
        val database = db()
        val habit = database.habitDao().getHabitByReminder(reminderId)
        val task = if (habit == null) database.studyDao().getTaskByReminder(reminderId) else null
        when {
            habit != null -> setHabitDone(habit.id, dayKey.takeIf { it > 0 } ?: CalendarMath.dayKey(System.currentTimeMillis()), true)
            task != null -> if (!task.done) setTaskDone(task.id, true)
            else -> database.reminderDao().getById(reminderId)?.let {
                if (it.repeatType == RepeatType.NONE && it.enabled) {
                    ReminderScheduler.cancel(app, it.id)
                    database.reminderDao().update(it.copy(enabled = false))
                }
            }
        }
        WidgetUpdater.updateAll(app)
    }

    /** v3.0: pengingat kebiasaan buatan versi lama masih menyimpan kalimat lama ("Kebiasaan: ..."). */
    suspend fun refreshHabitTexts() = withContext(Dispatchers.IO) {
        val database = db()
        database.habitDao().getHabits().forEach { habit ->
            val row = habit.reminderId?.let { database.reminderDao().getById(it) } ?: return@forEach
            val said = HabitPhrases.of(habit.name)
            if (row.title != said.title || row.description != said.body) database.reminderDao().update(row.copy(title = said.title, description = said.body))
        }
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

    internal suspend fun syncHabitReminder(habitId: Long) {
        val dao = db().habitDao()
        val habit = dao.getHabit(habitId) ?: return
        val anchor = if (habit.archived || !habit.hasReminder) null else {
            CalendarMath.startOfDay(System.currentTimeMillis()) + habit.remindMinutes * 60_000L
        }
        val said = HabitPhrases.of(habit.name)
        val id = syncLinkedReminder(habit.reminderId, anchor, RepeatType.DAILY, said.title, said.body)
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

    internal suspend fun syncTaskReminder(taskId: Long) {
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

        @Volatile
        private var instance: NotaraRepository? = null

        fun get(context: Context): NotaraRepository =
            instance ?: synchronized(this) {
                instance ?: NotaraRepository(context.applicationContext).also { instance = it }
            }
    }
}
