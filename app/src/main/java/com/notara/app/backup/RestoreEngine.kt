package com.notara.app.backup

import android.content.Context
import android.graphics.BitmapFactory
import androidx.room.withTransaction
import com.notara.app.CrashReporter
import com.notara.app.data.AppDatabase
import com.notara.app.data.Backup
import com.notara.app.data.Backup30
import com.notara.app.data.Backup31
import com.notara.app.data.Flashcard
import com.notara.app.data.InkDoc
import com.notara.app.data.JournalMedia
import com.notara.app.data.JournalMove
import com.notara.app.data.LocalKeys
import com.notara.app.data.NotaraRepository
import com.notara.app.data.NoteInk
import com.notara.app.data.NoteLink
import com.notara.app.data.NoteMeta
import com.notara.app.data.NoteVersion
import com.notara.app.data.PdfDoc
import com.notara.app.data.PhotoText
import com.notara.app.data.Reminder
import com.notara.app.data.SchoolDesk
import com.notara.app.data.SecretVault
import com.notara.app.data.StreamGcm
import com.notara.app.data.UserFont
import com.notara.app.finance.RecurringScheduler
import com.notara.app.media.AttachmentStore
import com.notara.app.media.FontStore
import com.notara.app.media.MediaFiles
import com.notara.app.media.PdfStore
import com.notara.app.media.StickerStore
import com.notara.app.media.VoiceStore
import com.notara.app.reminder.ReminderScheduler
import com.notara.app.widget.WidgetUpdater
import java.io.File
import java.io.InputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Backup yang sudah dibaca dan terbukti utuh, menunggu persetujuan. Data di HP belum disentuh. */
class PreparedRestore internal constructor(val contents: BackupContents, internal val stage: RestoreStage) {
    fun discard() = stage.discard()
}

/** Tempat singgah media dari backup: files/restore, terenkripsi dengan kunci HP ini. */
internal class RestoreStage(private val context: Context) {
    class Item(val file: File, val size: Long, val sha256: ByteArray)

    private val dir = folder(context)
    private val items = HashMap<String, Item>()

    init {
        busy = true
        dir.deleteRecursively()
        dir.mkdirs()
    }

    fun add(input: InputStream): String {
        val name = UUID.randomUUID().toString().replace("-", "")
        val file = File(dir, name)
        val hash = MessageDigest.getInstance("SHA-256")
        val out = DigestOutputStream(StreamGcm.encrypting(file.outputStream().buffered(64 * 1024), LocalKeys.attachmentKey(context)), hash)
        val size = out.use { input.copyTo(it, 64 * 1024) }
        items[name] = Item(file, size, hash.digest())
        return name
    }

    operator fun get(name: String): Item = requireNotNull(items[name]) { "Media backup tidak ada" }

    /** Pindahkan ke tempat aslinya. Dicatat lebih dulu, jadi bisa dibersihkan bila aplikasi mati. */
    fun adopt(item: Item, target: File) {
        File(dir, JOURNAL).appendText(target.absolutePath + "\n")
        check(item.file.renameTo(target)) { "Media backup gagal dipindahkan" }
    }

    /** Seperti [adopt], untuk file yang disimpan tanpa enkripsi. */
    fun adoptPlain(item: Item, target: File) {
        File(dir, JOURNAL).appendText(target.absolutePath + "\n")
        requireNotNull(MediaFiles.open(context, item.file)) { "Media backup rusak" }.use { input -> target.outputStream().use { input.copyTo(it, 64 * 1024) } }
    }

    /** Hapus tempat singgah. [undo] juga menghapus yang sudah dipindahkan. */
    fun discard(undo: Boolean = false) {
        if (undo) adopted(dir).forEach { runCatching { it.delete() } }
        dir.deleteRecursively()
        items.clear()
        busy = false
    }

    companion object {
        private const val JOURNAL = "dipindahkan.txt"
        /** Pemulihan sedang berjalan di proses ini. */
        @Volatile var busy = false
        fun folder(context: Context) = File(context.applicationContext.filesDir, "restore")
        fun adopted(dir: File): List<File> = runCatching { File(dir, JOURNAL).readLines().filter { it.isNotBlank() }.map(::File) }.getOrDefault(emptyList())
    }
}

/**
 * v2.9: pemulihan dalam tiga tahap yang terpisah:
 * 1. [prepare] membaca dan membuktikan seluruh file, media ditaruh di tempat singgah.
 * 2. Pengguna melihat isinya dan menyetujui.
 * 3. [apply] mengganti data dalam satu transaksi database.
 * Gagal di tahap mana pun, data lama tetap seperti semula.
 */
object RestoreEngine {

    /** Null = file terenkripsi dan [keyFor] belum punya kuncinya. */
    suspend fun prepare(context: Context, open: () -> InputStream, keyFor: (ByteArray, Int) -> ByteArray?): PreparedRestore? =
        withContext(Dispatchers.IO) {
            val stage = RestoreStage(context)
            var ok = false
            try {
                val contents = open().use { input -> BackupReader.read(input, keyFor) { _, media -> stage.add(media) } } ?: return@withContext null
                ok = true
                PreparedRestore(contents, stage)
            } finally {
                if (!ok) stage.discard()
            }
        }

    suspend fun apply(context: Context, prepared: PreparedRestore) = withContext(NonCancellable + Dispatchers.IO) {
        val repo = NotaraRepository.get(context)
        repo.dataMutex.withLock {
            var done = false
            try {
                replaceAll(context, repo, prepared) { done = true }
            } finally {
                prepared.stage.discard(undo = !done)
                // Apa pun yang terjadi, alarm dipasang lagi sesuai isi database.
                runCatching { ReminderScheduler.rescheduleAll(context) }
                runCatching { RecurringScheduler.scheduleNext(context) }
                WidgetUpdater.updateAll(context)
            }
        }
    }

    /** Dipanggil saat aplikasi dibuka: bereskan pemulihan yang terputus karena aplikasi mati. */
    suspend fun recover(context: Context) = withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        SecretVault.finishRestore(context, SecretVault.rowsId(db.secretDao().getAll()))
        val dir = RestoreStage.folder(context)
        if (RestoreStage.busy || !dir.exists()) return@withContext
        val used = db.attachmentDao().getAll().map { it.fileName }.toSet() + db.voiceDao().getAll().map { it.fileName } + db.stickerDao().getAll().map { it.key + ".enc" } +
            db.learnDao().docs().map { it.fileName } + db.diaryDao().media().map { it.fileName } + db.fontDao().getAll().map { FontStore.file(context, it.key).name }
        RestoreStage.adopted(dir).filter { it.name !in used }.forEach { it.delete() }
        dir.deleteRecursively()
        CrashReporter.log(context, "Pemulihan yang terputus sudah dibereskan")
    }

    private suspend fun replaceAll(context: Context, repo: NotaraRepository, prepared: PreparedRestore, committed: () -> Unit) {
        val database = AppDatabase.get(context)
        val parsed = prepared.contents.parsed
        val stage = prepared.stage
        database.reminderDao().getAll().forEach { ReminderScheduler.cancel(context, it.id) }

        // Media dipindah ke tempat aslinya dulu; file lama belum dihapus.
        val restoredPhotos = parsed.attachments.map { a ->
            val item = stage[a.data]
            val name = AttachmentStore.newName()
            val target = AttachmentStore.file(context, name)
            stage.adopt(item, target)
            val (w, h) = if (a.meta.width > 0 && a.meta.height > 0) a.meta.width to a.meta.height else bounds(context, target)
            a.meta.copy(fileName = name, width = w, height = h, sizeBytes = item.size)
        }
        val restoredVoices = parsed.voices.orEmpty().map { v ->
            val item = stage[v.data]
            val name = UUID.randomUUID().toString().replace("-", "") + ".enc"
            stage.adopt(item, VoiceStore.file(context, name))
            v.meta.copy(fileName = name, sizeBytes = item.size)
        }
        val restoredStickers = parsed.v28.stickers.mapNotNull { s ->
            val item = stage[s.data]
            // Kunci stiker = sidik isinya. Yang tidak cocok bukan stiker yang ditunjuk catatan.
            if (StickerStore.keyOfDigest(item.sha256) != s.meta.key) return@mapNotNull null
            val target = StickerStore.file(context, s.meta.key)
            if (!target.exists()) stage.adopt(item, target)
            s.meta
        }

        val v30 = parsed.v30
        val restoredDocs = v30.docs.map { d ->
            val item = stage[d.data]
            val name = UUID.randomUUID().toString() + ".enc"
            stage.adopt(item, PdfStore.file(context, name))
            d.meta.copy(fileName = name, sizeBytes = item.size)
        }
        val restoredFonts = v30.fonts.mapNotNull { f ->
            val item = stage[f.data]
            if (item.sha256.joinToString("") { "%02x".format(it) }.take(f.meta.key.length) != f.meta.key) return@mapNotNull null
            val target = FontStore.file(context, f.meta.key)
            // Huruf disimpan polos supaya bisa dibuka Android langsung.
            if (!target.exists()) stage.adoptPlain(item, target)
            f.meta.copy(fileName = target.name, sizeBytes = item.size)
        }

        val v31 = parsed.v31
        val restoredJournal = v31.media.map { m ->
            val item = stage[m.data]
            val name = if (m.meta.voice) UUID.randomUUID().toString().replace("-", "") + ".enc" else AttachmentStore.newName()
            val target = if (m.meta.voice) VoiceStore.file(context, name) else AttachmentStore.file(context, name)
            stage.adopt(item, target)
            val (w, h) = if (m.meta.voice || m.meta.width > 0 && m.meta.height > 0) m.meta.width to m.meta.height else bounds(context, target)
            m.meta.copy(fileName = name, width = w, height = h, sizeBytes = item.size)
        }

        // Backup tanpa Tempat sampah: isi sampah di HP tidak ikut hilang, kecuali catatan yang sama
        // memang ada di backup (berarti dipulihkan jadi aktif).
        val noteDao = database.noteDao()
        val activeIds = parsed.notes.map { it.id }.toSet()
        val current = noteDao.getAll()
        val trashRows = if (parsed.v28.hasTrash) parsed.v28.trash else current.filter { it.deletedAt > 0L && it.id !in activeIds }
        val keptInks = if (parsed.v28.hasInks) {
            val localTrash = if (parsed.v28.hasTrash) emptyList() else trashRows
            localTrash.mapNotNull { database.inkDao().get(it.id) }
        } else {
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
        // Sampah HP yang dipertahankan membawa foto & rekamannya sendiri (id baru, supaya tidak
        // menimpa baris dari backup).
        val newNoteIds = activeIds + trashRows.map { it.id }
        val localTrash = if (parsed.v28.hasTrash) emptySet() else trashRows.map { it.id }.toSet()
        val voices = database.voiceDao().getAll()
        val photos = database.attachmentDao().getAll()
        val keptVoices = if (parsed.voices != null) voices.filter { it.noteId in localTrash }.map { it.copy(id = 0) } else voices.filter { it.noteId in newNoteIds }
        val keptPhotos = if (parsed.hasAttachments) photos.filter { it.noteId in localTrash } else photos.filter { it.noteId in newNoteIds }
        val takenPhotoIds = restoredPhotos.map { it.id }.toSet()
        val kept = KeptRows.of(database, newNoteIds, localTrash, v30.present)

        val extras = parsed.extras
        val secrets = if (!extras.hasSecret) null else {
            // Sampah brankas di HP dipertahankan bila kuncinya sama dan backup memang tanpa sampah.
            val sameKey = SecretVault.meta(context)?.verifier == extras.vault?.verifier
            val ids = extras.secretNotes.map { it.id }.toSet()
            extras.secretNotes + if (parsed.v28.hasTrash || !sameKey) emptyList() else database.secretDao().getAll().filter { it.deletedAt > 0L && it.id !in ids }
        }
        if (secrets != null) SecretVault.beginRestore(context, extras.vault!!, SecretVault.rowsId(secrets))

        try {
            database.withTransaction {
                val school = SchoolDesk.keep(database)
                // Urutan hapus mengikuti kaitan: acara -> pengingat -> catatan.
                database.eventDao().deleteAll()
                database.reminderDao().deleteAll()
                noteDao.deleteAll()
                (parsed.notes + trashRows).forEach { noteDao.insert(it) }
                restoredInks.forEach { database.inkDao().put(it) }
                restoredStickers.forEach { s ->
                    val mine = database.stickerDao().get(s.key)
                    database.stickerDao().put(if (mine?.starred == true) s.copy(starred = true) else s)
                }
                parsed.reminders.forEach { database.reminderDao().insert(it) }
                parsed.events.forEach { database.eventDao().insert(it) }
                // Catatan diganti, jadi baris foto lama ikut terhapus (CASCADE); pasang foto dari backup.
                database.attachmentDao().deleteAll()
                restoredPhotos.forEach { database.attachmentDao().insert(it) }
                // Foto HP yang nomornya sudah dipakai foto dari backup mendapat nomor baru, begitu juga gambar yang menunjuknya.
                val moved = HashMap<Long, Long>()
                keptPhotos.forEach { a -> if (a.id in takenPhotoIds) moved[a.id] = database.attachmentDao().insert(a.copy(id = 0)) else database.attachmentDao().insert(a) }
                keptInks.forEach { ink -> database.inkDao().put(if (moved.isEmpty()) ink else NoteInk.of(ink.noteId, ink.doc().rephotographed(moved))) }
                database.voiceDao().deleteAll()
                (restoredVoices + keptVoices).forEach { database.voiceDao().insert(it) }
                replaceFinance(database, parsed)
                replaceSelf(database, extras)
                SchoolDesk.replace(database, parsed.v32, school)
                replaceJournal(database, parsed, restoredJournal)
                // Paling akhir, karena menunjuk catatan, foto, mata pelajaran, dan tugas yang baru dipasang.
                replaceBook(database, v30, restoredDocs, restoredFonts, kept, moved)
                if (secrets != null) {
                    database.secretDao().deleteAll()
                    secrets.forEach { database.secretDao().insert(it) }
                }
            }
            committed()
        } finally {
            if (secrets != null) SecretVault.finishRestore(context, SecretVault.rowsId(database.secretDao().getAll()))
        }

        // Mulai sini data baru sudah aman: sisa pekerjaan hanya merapikan.
        val journalFiles = database.diaryDao().media().map { it.fileName }
        VoiceStore.cleanupOrphans(context, (database.voiceDao().getAll().map { it.fileName } + journalFiles).toSet())
        StickerStore.cleanupOrphans(context, database.stickerDao().getAll().map { it.key }.toSet())
        AttachmentStore.cleanupOrphans(context, (database.attachmentDao().getAll().map { it.fileName } + journalFiles).toSet())
        PdfStore.cleanupOrphans(context, database.learnDao().docs().map { it.fileName }.toSet())
        FontStore.cleanupOrphans(context, database.fontDao().getAll().map { it.key }.toSet())
        tidy(context, "Pengingat kebiasaan") { database.habitDao().getHabits().forEach { repo.syncHabitReminder(it.id) } }
        tidy(context, "Pengingat tugas") { database.studyDao().getTasks().forEach { repo.syncTaskReminder(it.id) } }
        tidy(context, "Pengingat tabungan/utang") { repo.resyncFinanceReminders() }
        tidy(context, "Pengingat surat") { repo.diary.resyncLetters() }
        tidy(context, "Pengingat dobel") { dropTwins(context, database) }
    }

    /** Yang melengkapi catatan di HP dan perlu dipasang lagi, karena ikut terhapus bersama catatan atau pelajarannya. */
    private class KeptRows(
        val metas: List<NoteMeta>, val versions: List<NoteVersion>, val links: List<NoteLink>, val photoTexts: List<PhotoText>, val cards: List<Flashcard>, val docs: List<PdfDoc>
    ) {
        companion object {
            suspend fun of(db: AppDatabase, notes: Set<Long>, trash: Set<Long>, replaced: Boolean): KeptRows {
                // Backup 3.0 mengganti semuanya, kecuali milik catatan di Tempat sampah HP yang dipertahankan.
                val mine = if (replaced) trash else notes
                val meta = db.metaDao()
                val photos = db.attachmentDao().getAll().filter { it.noteId in mine }.map { it.id }.toSet()
                return KeptRows(
                    meta.getAll().filter { it.noteId in mine }, meta.versionIdsBlocking().mapNotNull { meta.versionBlocking(it) }.filter { it.noteId in mine },
                    meta.links().filter { it.noteId in mine }, meta.photoTexts().filter { it.attachmentId in photos }, if (replaced) emptyList() else db.learnDao().cards(), if (replaced) emptyList() else db.learnDao().docs()
                )
            }
        }
    }

    private suspend fun replaceBook(db: AppDatabase, v30: Backup30.Data, docs: List<PdfDoc>, fonts: List<UserFont>, kept: KeptRows, moved: Map<Long, Long>) {
        val meta = db.metaDao()
        val learn = db.learnDao()
        val notes = db.noteDao().getAll().map { it.id }.toSet()
        val photos = db.attachmentDao().getAll().map { it.id }.toSet()
        val subjects = db.studyDao().getSubjects().map { it.id }.toSet()
        val tasks = db.studyDao().getTasks().map { it.id }.toSet()
        fun Long?.of(known: Set<Long>) = takeIf { it != null && it in known }
        (v30.metas + kept.metas).filter { it.noteId in notes }.forEach { meta.put(it.copy(subjectId = it.subjectId.of(subjects))) }
        v30.versions.forEach { meta.addVersion(it) }
        val taken = v30.versions.map { it.id }.toSet()
        kept.versions.filter { it.noteId in notes }.forEach { v ->
            val doc = v.ink?.takeIf { moved.isNotEmpty() }?.let { NoteInk.pack(InkDoc.decode(NoteInk.unpack(it)).rephotographed(moved).encode()) } ?: v.ink
            meta.addVersion(NoteVersion(if (v.id in taken) 0 else v.id, v.noteId, v.title, v.content, v.format, doc, v.createdAt, v.reason))
        }
        (v30.links + kept.links).filter { it.noteId in notes && it.taskId in tasks }.forEach { meta.addLink(it) }
        v30.photoTexts.filter { it.attachmentId in photos }.forEach { meta.putPhotoText(it) }
        val read = v30.photoTexts.map { it.attachmentId }.toSet()
        kept.photoTexts.map { it.copy(attachmentId = moved[it.attachmentId] ?: it.attachmentId) }.filter { it.attachmentId in photos && it.attachmentId !in read }.forEach { meta.putPhotoText(it) }
        if (v30.present) {
            meta.deleteTemplates()
            v30.templates.forEach { meta.addTemplate(it) }
            learn.deleteCards()
            v30.cards.forEach { learn.addCard(it.copy(noteId = it.noteId.of(notes), subjectId = it.subjectId.of(subjects))) }
            learn.deleteDocs()
            docs.forEach { learn.addDoc(it.copy(noteId = it.noteId.of(notes), subjectId = it.subjectId.of(subjects))) }
            v30.docInk.forEach { learn.putInk(it) }
            db.fontDao().deleteAll()
            fonts.forEach { db.fontDao().put(it) }
            // Pilihan jurnal yang tidak ada di backup tetap memakai yang di HP ini.
            val given = v30.personal.map { it.key }.toSet()
            val mine = db.personalDao().getAll().filter { it.key in Backup31.PersonalJournal && it.key !in given }
            db.personalDao().deleteAll()
            (v30.personal + mine).forEach { db.personalDao().put(it) }
            db.personalDao().deleteMemories()
            v30.memories.forEach { db.personalDao().putMemory(it) }
            db.personalDao().deleteUsage()
            v30.usage.forEach { db.personalDao().putUsage(it) }
        } else {
            // Kaitannya dilepas database saat catatan lama dihapus; sambungkan lagi yang catatannya masih ada.
            kept.cards.forEach { learn.updateCard(it.copy(noteId = it.noteId.of(notes), subjectId = it.subjectId.of(subjects))) }
            kept.docs.forEach { learn.updateDoc(it.copy(noteId = it.noteId.of(notes), subjectId = it.subjectId.of(subjects))) }
        }
    }

    /** Bagian yang tidak ada di backup lama tidak menghapus data sejenis di HP. */
    private suspend fun replaceFinance(database: AppDatabase, parsed: com.notara.app.data.Backup.Parsed) {
        if (parsed.hasFinance) {
            database.financeDao().deleteAll()
            parsed.finance.forEach { database.financeDao().insert(it) }
        }
        if (parsed.hasBudgets) {
            database.budgetDao().deleteAll()
            parsed.budgets.forEach { database.budgetDao().upsert(it) }
        }
        if (parsed.hasRecurring) {
            database.recurringDao().deleteAll()
            parsed.recurring.forEach { database.recurringDao().insert(it) }
        }
        val savings = database.savingsDao()
        if (parsed.hasGoals) {
            savings.deleteAllDeposits()
            savings.deleteAllGoals()
            parsed.goals.forEach { savings.insertGoal(it.copy(reminderId = null)) }
            parsed.deposits.forEach { savings.insertDeposit(it) }
        } else {
            // Pengingatnya sudah terhapus bersama semua pengingat.
            savings.getGoals().forEach { savings.updateGoal(it.copy(reminderId = null)) }
        }
        val debts = database.debtDao()
        if (parsed.hasDebts) {
            debts.deleteAllPayments()
            debts.deleteAllDebts()
            parsed.debts.forEach { debts.insertDebt(it.copy(reminderId = null)) }
            parsed.payments.forEach { debts.insertPayment(it) }
        } else {
            debts.getDebts().forEach { debts.updateDebt(it.copy(reminderId = null)) }
        }
    }

    private suspend fun replaceSelf(database: AppDatabase, extras: com.notara.app.data.Backup20.Extras) {
        val habits = database.habitDao()
        if (extras.hasHabits) {
            habits.deleteAllChecks()
            habits.deleteAllHabits()
            extras.habits.forEach { habits.insertHabit(it.copy(reminderId = null)) }
            extras.habitChecks.forEach { habits.insertCheck(it) }
        } else {
            habits.getHabits().forEach { habits.updateHabit(it.copy(reminderId = null)) }
        }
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

    /**
     * v3.1: jurnal. Backup tanpa jurnal tidak menyentuh jurnal di HP. Jurnal dari 3.0 ke bawah (satu tulisan per hari) diubah
     * ke bentuk baru, dan surat yang sudah ada di HP tetap ada.
     */
    private suspend fun replaceJournal(db: AppDatabase, parsed: Backup.Parsed, media: List<JournalMedia>) {
        val dao = db.diaryDao()
        val old = parsed.extras
        val reminders = db.reminderDao().getAll().map { it.id }.toSet()
        if (!parsed.v31.present) {
            // Baris pengingat di HP sudah diganti isi backup, jadi kaitan lamanya tidak berlaku.
            dao.letters().filter { it.reminderId != null }.forEach { dao.addLetter(it.copy(reminderId = null)) }
            if (!old.hasJournal) return
        }
        val fresh = if (parsed.v31.present) parsed.v31.pages to parsed.v31.logs else JournalMove.convert(old.journal, java.util.TimeZone.getDefault()).let { it.pages to it.logs }
        // Backup dibuat tanpa Tempat sampah: curhatan yang ada di "Baru dihapus" HP ini tetap ada.
        val ids = fresh.first.map { it.id }.toSet()
        val kept = if (parsed.v28.hasTrash && parsed.v31.present) emptyList() else dao.pages().filter { it.deletedAt > 0L && it.id !in ids }
        val keptIds = kept.map { it.id }.toSet()
        val keptMedia = dao.media().filter { it.pageId in keptIds }
        dao.deletePages()
        dao.deleteLogs()
        (fresh.first + kept).forEach { dao.addPage(it) }
        fresh.second.forEach { dao.addLog(it) }
        media.forEach { dao.addMedia(it) }
        keptMedia.forEach { dao.addMedia(it.copy(id = 0)) }
        if (parsed.v31.present) {
            dao.deleteLetters()
            parsed.v31.letters.forEach { dao.addLetter(it.copy(reminderId = it.reminderId?.takeIf { id -> id in reminders })) }
        }
    }

    /**
     * Pengingat milik kebiasaan, tugas, target, utang, dan surat dibuat ulang di atas, sedangkan baris lamanya ikut
     * di backup. Yang lama dibuang supaya tidak berbunyi dua kali.
     */
    private suspend fun dropTwins(context: Context, db: AppDatabase) {
        val owned = (db.habitDao().getHabits().map { it.reminderId } + db.studyDao().getTasks().map { it.reminderId } + db.savingsDao().getGoals().map { it.reminderId } +
            db.debtDao().getDebts().map { it.reminderId } + db.diaryDao().letters().map { it.reminderId }).filterNotNull().toSet()
        if (owned.isEmpty()) return
        val events = db.eventDao().getAll().mapNotNull { it.reminderId }.toSet()
        val all = db.reminderDao().getAll()
        fun mark(r: Reminder) = listOf(r.title, r.repeat, r.triggerAt / 60_000 % 1440)
        val mine = all.filter { it.id in owned }.map(::mark).toSet()
        all.filter { it.id !in owned && it.id !in events && it.noteId == null && mark(it) in mine }.forEach { ReminderScheduler.cancel(context, it.id); db.reminderDao().delete(it) }
    }

    private suspend fun tidy(context: Context, what: String, block: suspend () -> Unit) {
        runCatching { block() }.onFailure { CrashReporter.logError(context, "$what gagal dibuat ulang", it) }
    }

    private fun bounds(context: Context, file: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        MediaFiles.open(context, file)?.use { BitmapFactory.decodeStream(it, null, o) }
        return o.outWidth.coerceAtLeast(0) to o.outHeight.coerceAtLeast(0)
    }
}
