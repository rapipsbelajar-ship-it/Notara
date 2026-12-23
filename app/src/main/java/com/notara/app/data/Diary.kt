package com.notara.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.notara.app.CrashReporter
import com.notara.app.media.AttachmentStore
import com.notara.app.media.VoiceStore
import java.io.File
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * v3.1: semua urusan jurnal: curhatan, suasana hati, foto dan rekamannya, surat untuk diri sendiri, dan pilihannya.
 * Galat yang dicatat tidak pernah memuat isi jurnal.
 */
class Diary internal constructor(private val app: Context, private val mutex: Mutex, private val repo: NotaraRepository) {
    private fun db() = AppDatabase.get(app)

    private fun <T> watch(default: T, block: (AppDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(block(db())) }.catch { CrashReporter.logError(app, "Gagal membaca jurnal", it); repo.dbError.value = it.message ?: it.javaClass.simpleName; emit(default) }.flowOn(Dispatchers.IO)

    private suspend fun <T> io(block: suspend (DiaryDao) -> T): T = withContext(Dispatchers.IO) { block(db().diaryDao()) }

    val pages: Flow<List<JournalPage>> = watch(emptyList()) { it.diaryDao().observePages() }
    val trash: Flow<List<JournalPage>> = watch(emptyList()) { it.diaryDao().observeTrash() }
    val logs: Flow<List<MoodLog>> = watch(emptyList()) { it.diaryDao().observeLogs() }
    val media: Flow<Map<Long, List<JournalMedia>>> = watch(emptyList()) { it.diaryDao().observeMedia() }.map { l -> l.groupBy { it.pageId } }
    val letters: Flow<List<FutureLetter>> = watch(emptyList()) { it.diaryDao().observeLetters() }
    val settings: Flow<JournalSettings> get() = repo.book.personal.map { JournalSettings.decode(it[PersonalKeys.JOURNAL]) }
    val ownCauses: Flow<List<String>> get() = repo.book.personal.map { Causes.decodeOwn(it[PersonalKeys.JOURNAL_CAUSES]) }

    suspend fun page(id: Long): JournalPage? = if (id == 0L) null else io { it.page(id) }
    suspend fun bornAt(createdAt: Long): Long = io { it.bornAt(createdAt) } ?: 0L
    suspend fun mediaOf(pageId: Long): List<JournalMedia> = if (pageId == 0L) emptyList() else io { it.mediaOf(pageId) }
    suspend fun pagesOn(dayKey: Int): List<JournalPage> = io { it.pagesOn(dayKey) }
    suspend fun logsOn(dayKey: Int): List<MoodLog> = io { it.logsOn(dayKey) }

    suspend fun currentSettings(): JournalSettings = JournalSettings.decode(repo.book.value(PersonalKeys.JOURNAL))
    suspend fun setSettings(change: (JournalSettings) -> JournalSettings) = repo.book.put(PersonalKeys.JOURNAL, change(currentSettings()).encode())

    suspend fun addCause(name: String): String? {
        val key = Causes.own(name) ?: return null
        if (key.startsWith(Causes.OWN)) repo.book.put(PersonalKeys.JOURNAL_CAUSES, Causes.encodeOwn(Causes.decodeOwn(repo.book.value(PersonalKeys.JOURNAL_CAUSES)) + key))
        return key
    }

    suspend fun removeCause(key: String) = repo.book.put(PersonalKeys.JOURNAL_CAUSES, Causes.encodeOwn(Causes.decodeOwn(repo.book.value(PersonalKeys.JOURNAL_CAUSES)).filter { it != key }))

    // ------------------------------------------------------------ curhatan

    /** Simpan satu curhatan; hasilnya nomornya. [counts] = ikut menyiram tanaman hari itu. */
    suspend fun save(page: JournalPage, counts: Boolean = false): Long = io { dao ->
        val now = System.currentTimeMillis()
        // Suasana hati yang baru saja dipilih di halaman Jurnal lalu dilanjutkan menulis adalah satu catatan, bukan dua.
        if (page.id == 0L && page.mood in 1..5) dao.logsOn(page.dayKey).lastOrNull()?.takeIf { it.mood == page.mood && page.at - it.at in 0..3 * SAME_MOMENT }?.let { dao.deleteLog(it.id) }
        val id = if (page.id == 0L) dao.addPage(page.copy(createdAt = if (page.createdAt > 0) page.createdAt else now, updatedAt = now)) else {
            // Tanda yang diatur dari tempat lain (favorit, kunci, sampah) tidak ditimpa isi halaman yang masih terbuka.
            val stored = dao.page(page.id)
            if (stored == null) dao.addPage(page.copy(updatedAt = now))
            else { dao.updatePage(page.copy(favorite = stored.favorite, locked = stored.locked, recall = stored.recall, deletedAt = stored.deletedAt, createdAt = stored.createdAt, updatedAt = now)); page.id }
        }
        if (counts) water(CalendarMath.dayKey(now))
        id
    }

    suspend fun change(id: Long, change: (JournalPage) -> JournalPage) = io { dao -> dao.page(id)?.let { dao.updatePage(change(it).copy(id = id, updatedAt = System.currentTimeMillis())) }; Unit }

    /** Pindah ke "Baru dihapus" selama [NotaraRepository.TRASH_DAYS] hari. */
    suspend fun trash(id: Long) = io { it.setPageDeleted(id, System.currentTimeMillis()) }
    suspend fun restore(id: Long) = io { it.setPageDeleted(id, 0L) }

    /** Hapus permanen, termasuk foto dan rekamannya. */
    suspend fun purge(id: Long) = io { dao ->
        val files = dao.mediaOf(id)
        dao.deletePage(id)
        files.forEach(::drop)
    }

    suspend fun purgeExpired(now: Long) = io { it.trashedBefore(now - NotaraRepository.TRASH_DAYS * 86_400_000L) }.forEach { purge(it) }

    /** Curhatan baru yang batal ditulis: tidak perlu mampir ke "Baru dihapus". */
    suspend fun discardEmpty(id: Long) = io { dao -> dao.page(id)?.let { p -> if (!p.hasWords && p.mood == 0 && p.emotions.isEmpty() && p.causes.isEmpty() && dao.mediaOf(id).isEmpty()) dao.deletePage(id) }; Unit }

    private fun drop(m: JournalMedia) = if (m.voice) VoiceStore.delete(app, m.fileName) else AttachmentStore.delete(app, m.fileName)

    // ------------------------------------------------------------ foto dan suara

    suspend fun addPhoto(pageId: Long, uri: Uri): Long = keepPhoto(pageId) { AttachmentStore.importFromUri(app, uri) }
    suspend fun addPhotoFile(pageId: Long, file: File): Long = keepPhoto(pageId) { AttachmentStore.importFromFile(app, file) }

    private suspend fun keepPhoto(pageId: Long, import: () -> AttachmentStore.Saved): Long = io { dao ->
        mutex.withLock {
            checkNotNull(dao.page(pageId)) { "Curhatannya sudah tidak ada" }
            val s = import()
            try { dao.addMedia(JournalMedia(pageId = pageId, voice = false, fileName = s.fileName, width = s.width, height = s.height, sizeBytes = s.sizeBytes)) } catch (e: Exception) { AttachmentStore.delete(app, s.fileName); throw e }
        }
    }

    suspend fun addVoice(pageId: Long, recording: File, durationMs: Long): Long = io { dao ->
        mutex.withLock {
            checkNotNull(dao.page(pageId)) { "Curhatannya sudah tidak ada" }
            val (name, size) = VoiceStore.saveFromFile(app, recording)
            try { dao.addMedia(JournalMedia(pageId = pageId, voice = true, fileName = name, durationMs = durationMs, sizeBytes = size)) } catch (e: Exception) { VoiceStore.delete(app, name); throw e }
        }
    }

    suspend fun deleteMedia(media: JournalMedia) = io { it.deleteMedia(media.id); drop(media) }

    // ------------------------------------------------------------ suasana hati

    /**
     * Catat suasana hati untuk [dayKey]. Yang diubah dalam [SAME_MOMENT] menit terakhir dianggap memperbaiki pilihan
     * yang sama; selebihnya jadi catatan baru, supaya perubahan dalam sehari tetap terlihat.
     */
    suspend fun logMood(dayKey: Int, mood: Int, emotions: String, now: Long = System.currentTimeMillis()): Long = io { dao ->
        val today = CalendarMath.dayKey(now)
        val at = if (dayKey == today) now else HabitMath.startOfDayKey(dayKey) + 20 * 60 * 60_000L
        val last = dao.logsOn(dayKey).lastOrNull()
        val same = last != null && (if (dayKey == today) now - last.at in 0..SAME_MOMENT else true)
        if (mood !in 1..5) { if (same) dao.deleteLog(last!!.id); 0L }
        else dao.addLog(MoodLog(id = if (same) last!!.id else 0, dayKey = dayKey, at = if (same) last!!.at else at, offsetMin = offset(at), mood = mood, emotions = emotions))
    }

    suspend fun deleteLog(id: Long) = io { it.deleteLog(id) }

    // ------------------------------------------------------------ tanaman

    /** Menulis menyiram tanaman sekali sehari. Hanya tanggalnya yang dicatat. */
    private suspend fun water(dayKey: Int) {
        val old = repo.book.value(PersonalKeys.PLANT_JOURNAL)
        val next = PlantMath.withDay(old, dayKey)
        if (next != old) repo.book.put(PersonalKeys.PLANT_JOURNAL, next)
    }

    // ------------------------------------------------------------ surat

    suspend fun letter(id: Long): FutureLetter? = io { it.letter(id) }

    suspend fun saveLetter(letter: FutureLetter): Long = io { dao ->
        val now = System.currentTimeMillis()
        val stored = if (letter.id == 0L) null else dao.letter(letter.id)
        val id = dao.addLetter(letter.copy(reminderId = stored?.reminderId, createdAt = stored?.createdAt ?: now, updatedAt = now))
        ring(id)
        id
    }

    /** Suratnya dibuka: pengingatnya tidak diperlukan lagi. */
    suspend fun openLetter(id: Long) = io { dao ->
        dao.letter(id)?.let { l -> if (l.openedAt == 0L) { dao.addLetter(l.copy(openedAt = System.currentTimeMillis())); ring(id) } }
        Unit
    }

    suspend fun deleteLetter(id: Long) = io { dao -> dao.letter(id)?.let { repo.dropLinkedReminder(it.reminderId); dao.deleteLetter(id) }; Unit }

    suspend fun ownsReminder(reminderId: Long): Boolean = io { it.letterByReminder(reminderId) != null }

    private suspend fun ring(id: Long) {
        val dao = db().diaryDao()
        val l = dao.letter(id) ?: return
        val at = if (l.openedAt == 0L) Letters.ringAt(l.openDay).takeIf { it > System.currentTimeMillis() } else null
        val reminder = repo.linkReminder(l.reminderId, at, RepeatType.NONE, Letters.RING_TITLE, Letters.RING_BODY)
        if (reminder != l.reminderId) dao.addLetter(l.copy(reminderId = reminder))
    }

    /** Setelah pemulihan backup atau pindah zona waktu. */
    suspend fun resyncLetters() = io { it.letters() }.forEach { ring(it.id) }

    // ------------------------------------------------------------ hapus semua

    /** Semua curhatan, suasana hati, foto, rekaman, dan surat dihapus permanen. Pilihan dan tanaman tetap. */
    suspend fun wipe() = io { dao ->
        val files = dao.media()
        dao.letters().forEach { repo.dropLinkedReminder(it.reminderId) }
        db().withTransaction { dao.deleteAllMedia(); dao.deletePages(); dao.deleteLogs(); dao.deleteLetters() }
        files.forEach(::drop)
        // Sisa halaman database lama ditimpa, jadi isinya tidak tertinggal di file.
        runCatching { db().openHelper.writableDatabase.run { query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }; execSQL("VACUUM") } }
        Unit
    }

    companion object {
        const val SAME_MOMENT = 10 * 60_000L

        /** Pemilih foto dan perekam mengenali catatan dari nomornya; curhatan memakai nomor negatif di bawah ini. */
        private const val OWNER = -1_000L
        fun ownerOf(pageId: Long): Long = OWNER - pageId
        fun pageOf(owner: Long): Long? = if (owner < OWNER) OWNER - owner else null

        fun offset(at: Long): Int = TimeZone.getDefault().getOffset(at) / 60_000

        /** Curhatan kosong untuk hari [dayKey]; hari yang sudah lewat ditaruh pukul 20.00. */
        fun blank(dayKey: Int, now: Long = System.currentTimeMillis()): JournalPage {
            val at = if (dayKey == CalendarMath.dayKey(now)) now else HabitMath.startOfDayKey(dayKey) + 20 * 60 * 60_000L
            return JournalPage(dayKey = dayKey, at = at, offsetMin = offset(at), createdAt = now, updatedAt = now)
        }
    }
}
