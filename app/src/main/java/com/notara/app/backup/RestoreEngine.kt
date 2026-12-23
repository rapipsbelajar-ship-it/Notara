package com.notara.app.backup

import android.content.Context
import android.graphics.BitmapFactory
import androidx.room.withTransaction
import com.notara.app.CrashReporter
import com.notara.app.data.AppDatabase
import com.notara.app.data.InkDoc
import com.notara.app.data.LocalKeys
import com.notara.app.data.NotaraRepository
import com.notara.app.data.NoteInk
import com.notara.app.data.SecretVault
import com.notara.app.data.StreamGcm
import com.notara.app.finance.RecurringScheduler
import com.notara.app.media.AttachmentStore
import com.notara.app.media.MediaFiles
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
        val used = db.attachmentDao().getAll().map { it.fileName }.toSet() + db.voiceDao().getAll().map { it.fileName } + db.stickerDao().getAll().map { it.key + ".enc" }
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
        val keptPhotos = if (parsed.hasAttachments) photos.filter { it.noteId in localTrash }.map { it.copy(id = 0) } else photos.filter { it.noteId in newNoteIds }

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
                // Urutan hapus mengikuti kaitan: acara -> pengingat -> catatan.
                database.eventDao().deleteAll()
                database.reminderDao().deleteAll()
                noteDao.deleteAll()
                (parsed.notes + trashRows).forEach { noteDao.insert(it) }
                (restoredInks + keptInks).forEach { database.inkDao().put(it) }
                restoredStickers.forEach { s ->
                    val mine = database.stickerDao().get(s.key)
                    database.stickerDao().put(if (mine?.starred == true) s.copy(starred = true) else s)
                }
                parsed.reminders.forEach { database.reminderDao().insert(it) }
                parsed.events.forEach { database.eventDao().insert(it) }
                // Catatan diganti, jadi baris foto lama ikut terhapus (CASCADE); pasang foto dari backup.
                database.attachmentDao().deleteAll()
                (restoredPhotos + keptPhotos).forEach { database.attachmentDao().insert(it) }
                database.voiceDao().deleteAll()
                (restoredVoices + keptVoices).forEach { database.voiceDao().insert(it) }
                replaceFinance(database, parsed)
                replaceSelf(database, extras)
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
        VoiceStore.cleanupOrphans(context, database.voiceDao().getAll().map { it.fileName }.toSet())
        StickerStore.cleanupOrphans(context, database.stickerDao().getAll().map { it.key }.toSet())
        AttachmentStore.cleanupOrphans(context, database.attachmentDao().getAll().map { it.fileName }.toSet())
        tidy(context, "Pengingat kebiasaan") { database.habitDao().getHabits().forEach { repo.syncHabitReminder(it.id) } }
        tidy(context, "Pengingat tugas") { database.studyDao().getTasks().forEach { repo.syncTaskReminder(it.id) } }
        tidy(context, "Pengingat tabungan/utang") { repo.resyncFinanceReminders() }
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
        if (extras.hasJournal) {
            database.journalDao().deleteAll()
            extras.journal.forEach { database.journalDao().insert(it) }
        }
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

    private suspend fun tidy(context: Context, what: String, block: suspend () -> Unit) {
        runCatching { block() }.onFailure { CrashReporter.logError(context, "$what gagal dibuat ulang", it) }
    }

    private fun bounds(context: Context, file: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        MediaFiles.open(context, file)?.use { BitmapFactory.decodeStream(it, null, o) }
        return o.outWidth.coerceAtLeast(0) to o.outHeight.coerceAtLeast(0)
    }
}
