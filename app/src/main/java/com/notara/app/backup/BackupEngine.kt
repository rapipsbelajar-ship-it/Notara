package com.notara.app.backup

import android.content.Context
import com.notara.app.CrashReporter
import com.notara.app.data.AppDatabase
import com.notara.app.data.Backup
import com.notara.app.data.Backup20
import com.notara.app.data.Backup21
import com.notara.app.data.Backup28
import com.notara.app.data.Backup30
import com.notara.app.data.Backup31
import com.notara.app.data.Backup32
import com.notara.app.data.JournalMedia
import com.notara.app.data.BackupCrypto
import com.notara.app.data.NotaraRepository
import com.notara.app.data.SecretVault
import com.notara.app.media.AttachmentStore
import com.notara.app.media.FontStore
import com.notara.app.media.MediaFiles
import com.notara.app.media.PdfStore
import com.notara.app.media.StickerStore
import com.notara.app.media.VoiceStore
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Tujuan backup. [reopen] membuka lagi file yang sudah ditulis untuk dicek; null = tidak bisa. */
class BackupTarget(val name: String, val open: () -> OutputStream, val reopen: () -> InputStream?)

/** Kunci file terenkripsi, sudah diturunkan dari kata sandi. */
class BackupKey(val key: ByteArray, val salt: ByteArray, val iterations: Int) {
    companion object {
        /** Berat (PBKDF2): panggil di thread latar. */
        fun fromPassword(password: String): BackupKey {
            val salt = BackupCrypto.newSalt()
            return BackupKey(BackupCrypto.deriveKey(password, salt), salt, BackupCrypto.ITERATIONS)
        }
    }
}

/**
 * v2.9: satu jalur untuk semua backup (manual, otomatis, terenkripsi, JSON). Semua ditulis
 * mengalir, tanpa batas ukuran, dan media yang gagal selalu masuk [BackupReport].
 */
object BackupEngine {

    /** Perkiraan isi dan ukuran, dari ukuran yang tercatat di database (tanpa membuka file). */
    suspend fun estimate(context: Context): BackupEstimate = withContext(Dispatchers.IO) {
        val db = AppDatabase.get(context)
        val content = content(context, includeTrash = true, includeJournal = true)
        val trash = db.noteDao().idsBlocking(true).toSet()
        val photos = content.photos.orEmpty()
        val voices = content.voices.orEmpty()
        val stickers = content.stickers.orEmpty()
        val journal = content.journal!!
        val journalText = journal.pages.sumOf { it.text.length + it.title.length + it.format.length + 420L } + journal.logs.size * 130L + journal.letters.sumOf { it.text.length + 220L }
        val lost = photos.filterNot { AttachmentStore.file(context, it.fileName).exists() }.map { missing(db, MediaKind.PHOTO, it.id.toString(), it.noteId) } +
            voices.filterNot { VoiceStore.file(context, it.fileName).exists() }.map { missing(db, MediaKind.VOICE, it.id.toString(), it.noteId) } +
            stickers.filterNot { StickerStore.exists(context, it.key) }.map { MissingMedia(MediaKind.STICKER, it.key, "") } +
            content.v30.docs.filterNot { PdfStore.file(context, it.fileName).exists() }.map { MissingMedia(MediaKind.PDF, it.id.toString(), it.title) } +
            journal.media.filterNot { journalFile(context, it).exists() }.map { MissingMedia(if (it.voice) MediaKind.JOURNAL_VOICE else MediaKind.JOURNAL_PHOTO, it.id.toString(), OWNER_JOURNAL) }
        val counts = BackupCounts.of(content, db.noteDao().idsBlocking(false).size, trash.size, db.inkDao().noteIdsBlocking().size)
        val rows = counts.total - counts[BackupCounts.NOTES] - counts[BackupCounts.TRASH]
        BackupEstimate(
            counts = counts,
            textBytes = db.noteDao().textSize() + db.inkDao().dataSize() + (counts.total + rows) * 220L + journalText,
            mediaBytes = photos.sumOf { it.sizeBytes } + voices.sumOf { it.sizeBytes } + stickers.sumOf { it.sizeBytes } +
                content.v30.docs.sumOf { it.sizeBytes } + content.v30.fonts.sumOf { it.sizeBytes } + journal.media.sumOf { it.sizeBytes },
            trashNotes = trash.size,
            trashMediaBytes = photos.filter { it.noteId in trash }.sumOf { it.sizeBytes } + voices.filter { it.noteId in trash }.sumOf { it.sizeBytes },
            journalTextBytes = journalText,
            journalMediaBytes = journal.media.sumOf { it.sizeBytes },
            lost = lost
        )
    }

    /**
     * Buat satu backup. [key] null = JSON yang bisa dibaca siapa saja. [progress] 0..1.
     * Melempar galat bila backup gagal; file setengah jadi harus dihapus pemanggil.
     */
    suspend fun create(
        context: Context,
        target: BackupTarget,
        key: BackupKey?,
        includeTrash: Boolean,
        includeJournal: Boolean = true,
        progress: (Float) -> Unit = {}
    ): BackupReport = withContext(Dispatchers.IO) {
        NotaraRepository.get(context).dataMutex.withLock {
            val db = AppDatabase.get(context)
            val content = content(context, includeTrash, includeJournal)
            val source = source(context, content)
            val owner = { kind: MediaKind, id: String -> if (kind == MediaKind.JOURNAL_PHOTO || kind == MediaKind.JOURNAL_VOICE) OWNER_JOURNAL else missing(db, kind, id, noteOf(content, kind, id)).owner }
            val total = (content.photos.orEmpty().sumOf { it.sizeBytes } + content.voices.orEmpty().sumOf { it.sizeBytes } +
                content.stickers.orEmpty().sumOf { it.sizeBytes } + content.v30.docs.sumOf { it.sizeBytes } + content.v30.fonts.sumOf { it.sizeBytes } + content.journal?.media.orEmpty().sumOf { it.sizeBytes }).coerceAtLeast(1L)
            val written = Counting(target.open())
            val missing: List<MissingMedia>
            written.use { file ->
                if (key != null) {
                    BackupCrypto.sealing(file, key.key, key.salt, key.iterations).use { sealed ->
                        missing = BackupArchive.write(sealed, content, source, owner) { progress(WRITE_SHARE * it / total) }
                    }
                } else {
                    val gone = mutableListOf<MissingMedia>()
                    var done = 0L
                    val writer = file.writer(Charsets.UTF_8).buffered(64 * 1024)
                    Backup.writeJson(writer, content) { kind, id ->
                        source.open(kind, id).also {
                            if (it == null) gone += MissingMedia(kind, id, owner(kind, id)) else { done += it.available(); progress(WRITE_SHARE * done / total) }
                        }
                    }
                    writer.flush()
                    missing = gone
                }
            }
            missing.forEach { CrashReporter.log(context, "Backup: ${it.kind.label} ${it.id} tidak terbaca, tidak ikut") }
            progress(WRITE_SHARE)

            // Buka lagi file yang baru ditulis dan cocokkan isinya sampai byte terakhir.
            val counts = verify(target, key) { progress(WRITE_SHARE + (1 - WRITE_SHARE) * it / written.size.coerceAtLeast(1L)) }
            progress(1f)
            BackupReport(
                fileName = target.name,
                at = System.currentTimeMillis(),
                encrypted = key != null,
                trashIncluded = includeTrash,
                journalIncluded = includeJournal,
                counts = counts ?: BackupCounts.of(content, db.noteDao().idsBlocking(false).size, if (includeTrash) db.noteDao().idsBlocking(true).size else 0, content.inks.count()),
                missing = missing,
                fileBytes = written.size,
                verified = counts != null
            )
        }
    }

    /** Null = file tidak bisa dibuka lagi (sebagian penyimpanan awan). Isinya tidak cocok = galat. */
    private fun verify(target: BackupTarget, key: BackupKey?, progress: (Float) -> Unit): BackupCounts? {
        val input = runCatching { target.reopen() }.getOrNull() ?: return null
        val sink = ByteArray(64 * 1024)
        var read = 0L
        val counted = object : java.io.FilterInputStream(input) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) { read += it; progress(read.toFloat()) } }
        }
        return counted.use {
            BackupReader.read(it, { _, _ -> key?.key }) { _, media -> while (media.read(sink) >= 0) Unit; "ada" }
        }?.counts
    }

    /** Semua baris data. Isi catatan & coretan dibaca malas, satu per satu. */
    private suspend fun content(context: Context, includeTrash: Boolean, includeJournal: Boolean): Backup.Content {
        val db = AppDatabase.get(context)
        val trashed = db.noteDao().idsBlocking(true).toSet()
        fun keeps(noteId: Long) = includeTrash || noteId !in trashed
        return Backup.Content(
            notes = lazyRows({ db.noteDao().idsBlocking(false) }) { db.noteDao().getBlocking(it) },
            trash = if (includeTrash) lazyRows({ db.noteDao().idsBlocking(true) }) { db.noteDao().getBlocking(it) } else null,
            inks = lazyRows({ db.inkDao().noteIdsBlocking().filter(::keeps) }) { id -> db.inkDao().getBlocking(id)?.let { Backup28.Ink(id, it.doc().encode()) } },
            reminders = db.reminderDao().getAll(),
            events = db.eventDao().getAll(),
            finance = db.financeDao().getAll(),
            budgets = db.budgetDao().getAll(),
            recurring = db.recurringDao().getAll(),
            goals = db.savingsDao().getGoals(),
            deposits = db.savingsDao().getDeposits(),
            debts = db.debtDao().getDebts(),
            payments = db.debtDao().getPayments(),
            extras = Backup20.Extras(
                habits = db.habitDao().getHabits(),
                habitChecks = db.habitDao().getChecks(),
                secretNotes = db.secretDao().getAll().filter { includeTrash || it.deletedAt == 0L },
                vault = SecretVault.meta(context),
                v21 = Backup21.Data(
                    subjects = db.studyDao().getSubjects(),
                    slots = db.studyDao().getSlots(),
                    tasks = db.studyDao().getTasks(),
                    sessions = db.focusDao().getAll(),
                    cleanEvents = db.cleanDao().getEvents(),
                    texts = db.cleanDao().getTexts()
                )
            ),
            photos = db.attachmentDao().getAll().filter { keeps(it.noteId) },
            voices = db.voiceDao().getAll().filter { keeps(it.noteId) },
            stickers = db.stickerDao().getAll(),
            v30 = Backup30.Content(
                metas = db.metaDao().getAll().filter { keeps(it.noteId) },
                versions = lazyRows({ db.metaDao().versionIdsBlocking() }) { id -> db.metaDao().versionBlocking(id)?.takeIf { keeps(it.noteId) } },
                templates = db.metaDao().templates(),
                links = db.metaDao().links().filter { keeps(it.noteId) },
                photoTexts = db.metaDao().photoTexts(),
                cards = db.learnDao().cards(),
                docs = db.learnDao().docs(),
                docInk = db.learnDao().allInk(),
                fonts = db.fontDao().getAll(),
                personal = db.personalDao().getAll().filter { includeJournal || it.key !in Backup31.PersonalJournal },
                memories = db.personalDao().memories(),
                usage = db.personalDao().usage()
            ),
            journal = if (!includeJournal) null else {
                val pages = db.diaryDao().pages().filter { includeTrash || it.deletedAt == 0L }
                val ids = pages.map { it.id }.toSet()
                Backup31.Content(pages, db.diaryDao().logs(), db.diaryDao().letters(), db.diaryDao().media().filter { it.pageId in ids })
            },
            v32 = db.schoolDao().let { Backup32.Content(it.grades(), it.plans(), it.exams(), it.topics()) }
        )
    }

    private fun <T : Any> lazyRows(ids: () -> List<Long>, get: (Long) -> T?): Iterable<T> =
        Iterable { ids().asSequence().mapNotNull(get).iterator() }

    private fun source(context: Context, content: Backup.Content): MediaSource {
        val photos = content.photos.orEmpty().associate { it.id.toString() to it.fileName }
        val voices = content.voices.orEmpty().associate { it.id.toString() to it.fileName }
        val docs = content.v30.docs.associate { it.id.toString() to it.fileName }
        val journal = content.journal?.media.orEmpty().associateBy { it.id.toString() }
        return MediaSource { kind, id ->
            // Huruf tidak dienkripsi di HP (bukan data pribadi), jadi dibaca langsung.
            if (kind == MediaKind.FONT) return@MediaSource FontStore.file(context, id).takeIf { it.exists() }?.inputStream()
            val file: File? = when (kind) {
                MediaKind.PHOTO -> photos[id]?.let { AttachmentStore.file(context, it) }
                MediaKind.VOICE -> voices[id]?.let { VoiceStore.file(context, it) }
                MediaKind.STICKER -> StickerStore.file(context, id)
                MediaKind.PDF -> docs[id]?.let { PdfStore.file(context, it) }
                MediaKind.JOURNAL_PHOTO, MediaKind.JOURNAL_VOICE -> journal[id]?.let { journalFile(context, it) }
                MediaKind.FONT -> null
            }
            file?.let { MediaFiles.open(context, it) }
        }
    }

    private fun journalFile(context: Context, m: JournalMedia): File = if (m.voice) VoiceStore.file(context, m.fileName) else AttachmentStore.file(context, m.fileName)
    private const val OWNER_JOURNAL = "Jurnal"

    private fun noteOf(content: Backup.Content, kind: MediaKind, id: String): Long = when (kind) {
        MediaKind.PHOTO -> content.photos?.firstOrNull { it.id.toString() == id }?.noteId
        MediaKind.VOICE -> content.voices?.firstOrNull { it.id.toString() == id }?.noteId
        MediaKind.PDF -> content.v30.docs.firstOrNull { it.id.toString() == id }?.noteId
        MediaKind.STICKER, MediaKind.FONT, MediaKind.JOURNAL_PHOTO, MediaKind.JOURNAL_VOICE -> null
    } ?: 0L

    private fun missing(db: AppDatabase, kind: MediaKind, id: String, noteId: Long) =
        MissingMedia(kind, id, if (noteId == 0L) "" else db.noteDao().getBlocking(noteId)?.title?.ifBlank { "Tanpa judul" }.orEmpty())

    private class Counting(private val out: OutputStream) : OutputStream() {
        var size = 0L
        override fun write(b: Int) { out.write(b); size++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); size += len }
        override fun flush() = out.flush()
        override fun close() = out.close()
    }

    /** Bagian bilah progres untuk menulis; sisanya untuk mengecek ulang. */
    private const val WRITE_SHARE = 0.7f
}
