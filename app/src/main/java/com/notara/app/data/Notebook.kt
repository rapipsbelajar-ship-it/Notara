package com.notara.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.notara.app.CrashReporter
import com.notara.app.media.AttachmentStore
import com.notara.app.media.FontStore
import com.notara.app.media.PdfStore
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

/** Kunci baris di tabel personal. */
object PersonalKeys {
    const val PROFILE = "profile"
    const val AVATAR = "avatar"
    /** Huruf dan kertas bawaan catatan baru ([NoteFormat.encode] tanpa isi). */
    const val NOTE_DEFAULT = "note.default"
    const val FONT_FAVORITES = "font.favorites"
    const val FONT_RECENT = "font.recent"
    const val TOOLS = "editor.tools"
    /** Sejak kapan centang kebiasaan ikut menyiram tanaman (epoch millis). */
    const val PLANT_HABITS = "plant.habitsFrom"
    /** Hari-hari menulis jurnal yang menyiram tanaman ([PlantMath.withDay]). */
    const val PLANT_JOURNAL = "plant.journalDays"
    const val JOURNAL = "journal.settings"
    /** Kategori penyebab buatan sendiri ([Causes.encodeOwn]). */
    const val JOURNAL_CAUSES = "journal.causes"
    /** Huruf dan kertas untuk curhatan baru. */
    const val JOURNAL_SHEET = "journal.sheet"
    const val NOTES_VIEW = "notes.view"
    /** Saklar saran ([SmartSettings]). */
    const val SMART = "smart"
    /** Awal pekan yang ringkasannya sudah dilihat atau ditutup. */
    const val WEEK_SEEN = "smart.week"
    /** Saran yang ditolak: "kunci@waktu" per baris. */
    const val REFUSED = "smart.refused"
}

/**
 * v3.0: yang melengkapi catatan: format, riwayat versi, template, kaitan tugas, kartu hafalan, PDF,
 * huruf, dan profil. Dipisah dari [NotaraRepository] supaya masing-masing tetap mudah dibaca.
 */
class Notebook internal constructor(private val app: Context, private val mutex: Mutex) {
    private fun db() = AppDatabase.get(app)

    private fun <T> watch(default: T, block: (AppDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(block(db())) }.catch { CrashReporter.logError(app, "Gagal membaca database", it); emit(default) }.flowOn(Dispatchers.IO)

    private suspend fun <T> io(block: suspend (AppDatabase) -> T): T = withContext(Dispatchers.IO) { block(db()) }

    val metas: Flow<Map<Long, NoteMeta>> = watch(emptyList()) { it.metaDao().observeAll() }.map { l -> l.associateBy { it.noteId } }
    val templates: Flow<List<UserTemplate>> = watch(emptyList()) { it.metaDao().observeTemplates() }
    val links: Flow<List<NoteLink>> = watch(emptyList()) { it.metaDao().observeLinks() }
    val photoTexts: Flow<Map<Long, String>> = watch(emptyList()) { it.metaDao().observePhotoTexts() }.map { l -> l.associate { it.attachmentId to it.text } }
    val cards: Flow<List<Flashcard>> = watch(emptyList()) { it.learnDao().observeCards() }
    val docs: Flow<List<PdfDoc>> = watch(emptyList()) { it.learnDao().observeDocs() }
    val fonts: Flow<List<UserFont>> = watch(emptyList()) { it.fontDao().observeAll() }
    val personal: Flow<Map<String, String>> = watch(emptyList()) { it.personalDao().observeAll() }.map { l -> l.associate { it.key to it.value } }
    val memories: Flow<Map<String, Memory>> = watch(emptyList()) { it.personalDao().observeMemories() }.map { l -> l.associateBy { it.key } }
    val usage: Flow<List<UsageStat>> = watch(emptyList()) { it.personalDao().observeUsage() }
    fun versions(noteId: Long): Flow<List<NoteVersionInfo>> = watch(emptyList()) { it.metaDao().observeVersions(noteId) }

    // ------------------------------------------------------------ keterangan catatan

    suspend fun meta(noteId: Long): NoteMeta? = if (noteId == 0L) null else io { it.metaDao().get(noteId) }

    suspend fun changeMeta(noteId: Long, change: (NoteMeta) -> NoteMeta) = io { d ->
        d.withTransaction {
            if (d.noteDao().getById(noteId) == null) return@withTransaction
            val old = d.metaDao().get(noteId) ?: NoteMeta(noteId)
            d.metaDao().put(change(old).copy(updatedAt = System.currentTimeMillis()))
        }
        // Yang baru dikunci langsung hilang dari widget.
        com.notara.app.widget.NotesWidget.refresh(app)
    }

    /** Ditulis bersama isi catatannya, di dalam transaksi yang sama. */
    internal suspend fun writeFormat(d: AppDatabase, noteId: Long, format: String?, search: String?) {
        if (format == null && search == null) return
        val old = d.metaDao().get(noteId)
        val next = (old ?: NoteMeta(noteId)).let { it.copy(format = format ?: it.format, searchText = search ?: it.searchText) }
        if (next != (old ?: NoteMeta(noteId, updatedAt = next.updatedAt))) d.metaDao().put(next.copy(updatedAt = System.currentTimeMillis()))
    }

    // ------------------------------------------------------------ riwayat versi

    /** Simpan keadaan [note] yang sekarang ada di database sebagai versi. */
    internal suspend fun keepVersion(d: AppDatabase, note: Note, reason: String, always: Boolean = false, now: Long = System.currentTimeMillis()) {
        if (note.content.isBlank() && d.inkDao().get(note.id) == null) return
        val dao = d.metaDao()
        val list = dao.versions(note.id)
        if (!always && list.isNotEmpty() && now - list.first().createdAt < VERSION_GAP) return
        dao.addVersion(
            NoteVersion(0, note.id, note.title, note.content, dao.get(note.id)?.format.orEmpty(), d.inkDao().get(note.id)?.data, now, reason)
        )
        // Yang terlama dibuang; versi tidak boleh membuat database membengkak.
        list.drop(MAX_VERSIONS - 1).forEach { dao.deleteVersion(it.id) }
    }

    suspend fun version(id: Long): NoteVersion? = io { it.metaDao().version(id) }

    /** Kembalikan isi lama. Isi yang sekarang disimpan dulu sebagai versi, jadi selalu bisa dibatalkan. */
    suspend fun restoreVersion(id: Long): Boolean = io { d ->
        d.withTransaction {
            val v = d.metaDao().version(id) ?: return@withTransaction false
            val note = d.noteDao().getById(v.noteId) ?: return@withTransaction false
            keepVersion(d, note, RESTORE, always = true)
            d.noteDao().update(note.copy(title = v.title, content = v.content, updatedAt = System.currentTimeMillis()))
            val old = d.metaDao().get(v.noteId) ?: NoteMeta(v.noteId)
            d.metaDao().put(old.copy(format = v.format, updatedAt = System.currentTimeMillis()))
            val doc = v.ink?.let { InkDoc.decode(NoteInk.unpack(it)) }
            if (doc == null || doc.isEmpty) d.inkDao().delete(v.noteId) else d.inkDao().put(NoteInk.of(v.noteId, doc))
            true
        }
    }

    // ------------------------------------------------------------ foto di halaman

    /**
     * Foto yang dikeluarkan dari halaman. Dibuang permanen, kecuali masih dipakai salah satu versi lama;
     * yang itu cukup ditandai supaya tidak muncul lagi sendiri.
     */
    suspend fun dropPhotos(noteId: Long, ids: Set<Long>) = io { d ->
        mutex.withLock {
            val ink = d.inkDao().get(noteId)?.doc() ?: InkDoc.EMPTY
            val gone = ids - ink.photos
            if (gone.isEmpty()) return@withLock
            val kept = d.metaDao().versions(noteId).flatMap { v -> d.metaDao().version(v.id)?.ink?.let { InkDoc.decode(NoteInk.unpack(it)).photos }.orEmpty() }.toSet()
            d.attachmentDao().getForNote(noteId).filter { it.id in gone && it.id !in kept }.forEach { d.attachmentDao().delete(it); AttachmentStore.delete(app, it.fileName) }
            val hidden = gone intersect kept
            if (hidden.isNotEmpty()) d.inkDao().put(NoteInk.of(noteId, ink.without(hidden)))
        }
    }

    suspend fun putPhotoText(attachmentId: Long, text: String) = io { it.metaDao().putPhotoText(PhotoText(attachmentId, text.take(20_000))) }

    // ------------------------------------------------------------ template dan kaitan

    suspend fun addTemplate(name: String, content: String, format: String, ink: InkDoc): Long = io { d ->
        // Foto milik catatan asalnya tidak ikut; tabel, rumus, dan coretan ikut.
        val items = ink.items.filterNot { it is InkObject && it.kind == ObjectKind.IMAGE || it is InkStroke && it.host != 0 }
        val doc = InkDoc(items, ink.look)
        d.metaDao().addTemplate(UserTemplate(0, name.trim().ifEmpty { "Template" }, content, format, if (doc.items.isEmpty()) null else NoteInk.pack(doc.encode())))
    }
    suspend fun deleteTemplate(id: Long) = io { it.metaDao().deleteTemplate(id) }

    suspend fun link(noteId: Long, taskId: Long, on: Boolean) = io { if (on) it.metaDao().addLink(NoteLink(noteId, taskId)) else it.metaDao().deleteLink(noteId, taskId) }

    // ------------------------------------------------------------ kartu hafalan

    suspend fun saveCard(card: Flashcard): Long = io { d -> if (card.id == 0L) d.learnDao().addCard(card) else { d.learnDao().updateCard(card); card.id } }
    suspend fun saveCards(cards: List<Flashcard>) = io { d -> d.withTransaction { cards.forEach { d.learnDao().addCard(it) } } }
    suspend fun deleteCard(id: Long) = io { it.learnDao().deleteCard(id) }

    // ------------------------------------------------------------ PDF

    suspend fun importPdf(uri: Uri): Long = io { d -> mutex.withLock { d.learnDao().addDoc(PdfStore.import(app, uri)) } }
    suspend fun doc(id: Long): PdfDoc? = io { it.learnDao().doc(id) }
    suspend fun updateDoc(doc: PdfDoc) = io { it.learnDao().updateDoc(doc) }
    suspend fun deleteDoc(doc: PdfDoc) = io { it.learnDao().deleteDoc(doc.id); PdfStore.delete(app, doc.fileName) }
    suspend fun pdfInk(docId: Long): Map<Int, InkDoc> = io { d -> d.learnDao().ink(docId).associate { it.page to it.doc() } }
    suspend fun savePdfInk(docId: Long, page: Int, ink: InkDoc) = io { d ->
        if (ink.isEmpty) d.learnDao().deleteInk(docId, page) else d.learnDao().putInk(PdfInk(docId, page, NoteInk.pack(ink.encode())))
    }

    // ------------------------------------------------------------ pilihan pribadi

    suspend fun value(key: String): String? = io { it.personalDao().get(key) }
    suspend fun put(key: String, value: String) = io { if (value.isEmpty()) it.personalDao().delete(key) else it.personalDao().put(PersonalValue(key, value)) }

    // ------------------------------------------------------------ ingatan lokal

    suspend fun putMemory(m: Memory) = io { it.personalDao().putMemory(m.copy(updatedAt = System.currentTimeMillis())) }

    /** Hapus semua yang dipelajari. Hitungan berikutnya hanya memakai data mulai sekarang; kebiasaan dan riwayatnya tidak disentuh. */
    suspend fun forgetAll(now: Long = System.currentTimeMillis()) = io { d ->
        d.withTransaction {
            d.personalDao().deleteMemories(); d.personalDao().deleteUsage(); d.personalDao().delete(PersonalKeys.REFUSED)
            val s = SmartSettings.decode(d.personalDao().get(PersonalKeys.SMART))
            d.personalDao().put(PersonalValue(PersonalKeys.SMART, s.copy(since = now).encode()))
        }
    }

    /** Hitung satu kali [kind] dibuka. Hanya nama bagian dan jamnya, disimpan 90 hari. */
    suspend fun countUse(kind: String, now: Long = System.currentTimeMillis()) = io { d ->
        if (!SmartSettings.decode(d.personalDao().get(PersonalKeys.SMART)).learn) return@io
        val day = CalendarMath.dayKey(now)
        val hour = StudyMath.minuteOfDay(now) / 60
        d.withTransaction {
            val dao = d.personalDao()
            dao.putUsage(UsageStat(kind, day.toLong(), hour, (dao.usageCount(kind, day.toLong(), hour) ?: 0) + 1))
            dao.pruneUsage(HabitMath.addDays(day, -90).toLong())
        }
    }

    suspend fun addFont(uri: Uri): UserFont = io { d -> mutex.withLock { FontStore.import(app, uri).also { d.fontDao().put(it) } } }
    suspend fun deleteFont(font: UserFont) = io { d -> d.fontDao().delete(font.key); FontStore.file(app, font.key).delete() }

    companion object {
        const val MAX_VERSIONS = 20
        /** Selama terus menulis, versi disimpan paling sering sekali dalam selang ini. */
        const val VERSION_GAP = 10 * 60_000L
        const val AUTO = "AUTO"
        const val RESTORE = "RESTORE"
        const val SYNC = "SYNC"
    }
}

/** Teks di dalam tabel, rumus, dan keterangan gambar, untuk pencarian. */
fun InkDoc.searchText(): String = objects.joinToString("\n") { o ->
    listOf(o.caption, when (o.kind) { ObjectKind.TABLE -> TableData.decode(o.text).plain(); ObjectKind.MATH -> o.text; ObjectKind.IMAGE -> "" }).filter { it.isNotBlank() }.joinToString("\n")
}.trim()
