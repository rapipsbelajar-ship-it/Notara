package com.notara.app.ui

import android.app.Application
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.CalendarMath
import com.notara.app.data.Diary
import com.notara.app.data.FutureLetter
import com.notara.app.data.Guides
import com.notara.app.data.JournalMedia
import com.notara.app.data.JournalPage
import com.notara.app.data.JournalSettings
import com.notara.app.data.Keys
import com.notara.app.data.MoodLog
import com.notara.app.data.NotaraRepository
import com.notara.app.data.NoteSheet
import com.notara.app.data.PersonalKeys
import com.notara.app.data.Profile
import com.notara.app.data.TextBase
import com.notara.app.data.VoiceNote
import com.notara.app.data.NoteAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Keterangan simpan di halaman curhatan. */
enum class DiaryStatus { IDLE, WRITING, SAVED, FAILED }

/**
 * v3.1: satu curhatan yang sedang ditulis. Bertahan saat layar diputar; bila aplikasi ditutup sistem, dibangun lagi dari
 * titipan kecil atau dari database, yang selalu diisi tiap beberapa detik selama menulis.
 */
@Stable
class DiarySession private constructor(val key: Long, val fresh: Boolean, page: JournalPage, private var saved: JournalPage?) {
    constructor(key: Long, page: JournalPage) : this(key, page.id == 0L, page, page.takeIf { it.id != 0L })

    private var base = page
    var id by mutableLongStateOf(page.id)
        private set
    val editor = NoteEditorState(page.text, format = page.format)
    var title by mutableStateOf(TextFieldValue(page.title, TextRange(page.title.length)))
    var mood by mutableIntStateOf(page.mood)
    var emotions by mutableStateOf(page.emotions)
    var causes by mutableStateOf(page.causes)
    var selfNote by mutableStateOf(page.selfNote)
    var template by mutableStateOf(page.template)
    var dayKey by mutableIntStateOf(page.dayKey)
        private set
    var at by mutableLongStateOf(page.at)
        private set
    var offsetMin by mutableIntStateOf(page.offsetMin)
        private set

    var status by mutableStateOf(DiaryStatus.IDLE)
    /** Dibangun dari titipan sebelum nomornya sempat ikut: mungkin sudah pernah tersimpan. */
    internal var orphan = false
    fun adopt(id: Long) { this.id = id; orphan = false }
    /** Sudah dihapus dari halaman ini: jangan disimpan lagi. */
    var discarded = false
    val createdAt get() = base.createdAt

    /** Belum ada tulisan sendiri; pertanyaan panduan yang belum dijawab tidak dihitung. */
    val blank: Boolean by derivedStateOf { title.text.isBlank() && selfNote.isBlank() && (editor.isEmpty || (editor.ink.items.isEmpty() && Guides.unanswered(editor.rich.text))) }

    /** Pindah ke jam lain menurut zona waktu HP sekarang. */
    fun moveTo(millis: Long) { at = millis; offsetMin = Diary.offset(millis); dayKey = CalendarMath.dayKey(millis) }

    fun page(): JournalPage = base.copy(
        id = id, dayKey = dayKey, at = at, offsetMin = offsetMin, title = title.text.trim(), text = editor.markdown(), format = editor.formatOf(editor.rich, editor.sheet),
        mood = mood, emotions = emotions, causes = causes, selfNote = selfNote.trim(), template = template
    )

    fun dirty(now: JournalPage = page()): Boolean = !discarded && now.copy(updatedAt = 0) != saved?.copy(updatedAt = 0)

    fun stored(id: Long, page: JournalPage) { this.id = id; saved = page.copy(id = id); if (page().copy(id = id) == saved) status = DiaryStatus.SAVED }

    /** Titipan untuk dibuka lagi; null bila terlalu besar, karena isinya sudah ada di database. */
    private fun bundle(): ArrayList<Any?>? = page().let { p ->
        if (p.text.length + p.format.length + p.selfNote.length > NoteSession.MAX_BUNDLE) return null
        arrayListOf(key, fresh, id, p.dayKey, p.at, p.offsetMin, p.title, p.text, p.format, p.mood, p.emotions, p.causes, p.selfNote, p.template, p.createdAt)
    }

    companion object {
        fun saver(live: () -> DiarySession?): Saver<DiarySession, Any> = Saver(save = { it.bundle() }, restore = { v -> live() ?: restore(v as List<*>) })

        private fun restore(v: List<*>): DiarySession = DiarySession(
            v[0] as Long, v[1] as Boolean,
            JournalPage(
                id = v[2] as Long, dayKey = v[3] as Int, at = v[4] as Long, offsetMin = v[5] as Int, title = v[6] as String, text = v[7] as String, format = v[8] as String, mood = v[9] as Int,
                emotions = v[10] as String, causes = v[11] as String, selfNote = v[12] as String, template = v[13] as String, createdAt = v[14] as Long, updatedAt = 0
            ),
            // Belum tentu sempat tersimpan: dianggap berubah, jadi ditulis sekali lagi.
            null
        ).also { it.orphan = it.id == 0L }
    }
}

/** v3.1: bagian Jurnal di tab Diri, halaman menulis, riwayat, surat, dan pilihannya. */
class JournalViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)
    private val diary = repo.diary

    private fun <T> state(flow: Flow<T>, initial: T): StateFlow<T> = flow.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** null = belum terbaca. */
    val pages: StateFlow<List<JournalPage>?> = state(diary.pages, null)
    val trash: StateFlow<List<JournalPage>> = state(diary.trash, emptyList())
    val logs: StateFlow<List<MoodLog>> = state(diary.logs, emptyList())
    val media: StateFlow<Map<Long, List<JournalMedia>>> = state(diary.media, emptyMap())
    val letters: StateFlow<List<FutureLetter>> = state(diary.letters, emptyList())
    /** null = belum terbaca, jadi isi jurnal belum boleh tampil. */
    val settings: StateFlow<JournalSettings?> = state(diary.settings, null)
    val ownCauses: StateFlow<List<String>> = state(diary.ownCauses, emptyList())
    val name: StateFlow<String> = state(repo.book.personal.map { Profile.decode(it[PersonalKeys.PROFILE]).firstName }, "")
    /** Pilihan "Sapaan sesuai harimu" di Profil: dimatikan = tidak ada tanggapan setelah suasana hati dipilih. */
    val talks: StateFlow<Boolean> = state(repo.book.personal.map { com.notara.app.data.SmartSettings.decode(it[PersonalKeys.SMART]).greeting }, true)
    private val personal: StateFlow<Map<String, String>> = state(repo.book.personal, emptyMap())

    /** Bagian yang dibuka di halaman riwayat: 0 riwayat, 1 perjalanan emosi. */
    var shelf by mutableIntStateOf(0)

    // ------------------------------------------------------------ kunci

    /** Seluruh jurnal sudah dibuka dengan PIN di kunjungan ini. */
    var opened by mutableStateOf(false)
    /** Curhatan terkunci yang sudah dibuka di kunjungan ini. */
    var unlocked by mutableStateOf(emptySet<Long>())
    fun relock() { opened = false; unlocked = emptySet() }

    fun saveSettings(change: (JournalSettings) -> JournalSettings) = safe("Pilihan gagal disimpan") { diary.setSettings(change) }

    // ------------------------------------------------------------ menulis

    /** Halaman yang sedang terbuka; hanya untuk melanjutkan saat layar diputar. */
    var session: DiarySession? = null
    private val writing = Mutex()

    suspend fun load(id: Long): JournalPage? = diary.page(id)
    suspend fun bornAt(createdAt: Long): Long = diary.bornAt(createdAt)

    val choicesFlow: StateFlow<Map<String, String>> get() = personal
    fun choices(values: Map<String, String>) = EditorChoices(values, PersonalKeys.JOURNAL_SHEET, START, "curhatan") { k, v -> safe("Pilihan gagal disimpan") { repo.book.put(k, v) } }
    /** Huruf dan kertas curhatan baru, dibaca langsung supaya tidak menunggu daftar pilihan. */
    suspend fun newSheet(): NoteSheet = repo.book.value(PersonalKeys.JOURNAL_SHEET)?.let { choices(mapOf(PersonalKeys.JOURNAL_SHEET to it)).sheet } ?: START

    /**
     * Simpan [s]. Satu halaman selalu menulis ke baris yang sama: simpan berikutnya menunggu yang sebelumnya selesai.
     * Halaman baru yang masih kosong tidak ditulis, kecuali [force] (foto dan rekaman butuh nomornya).
     * [onDone] menerima nomornya, 0 = tidak tersimpan.
     */
    fun save(s: DiarySession, force: Boolean = false, onDone: (Long) -> Unit = {}) {
        if (s.discarded || (s.id == 0L && s.blank && !force)) return onDone(s.id)
        viewModelScope.launch(NonCancellable) {
            writing.withLock {
                find(s)
                val page = s.page()
                if (s.discarded || (s.id != 0L && !s.dirty(page))) { onDone(s.id); return@withLock }
                val id = runCatching { diary.save(page, counts = s.fresh && page.hasWords) }
                    .onFailure { CrashReporter.logError(getApplication(), "Curhatan gagal disimpan", it); s.status = DiaryStatus.FAILED }.getOrDefault(0L)
                if (id != 0L) s.stored(id, page)
                onDone(id)
            }
        }
    }

    /** Setelah aplikasi ditutup sistem: cari baris yang sudah sempat ditulis, supaya tidak tersimpan dua kali. */
    private suspend fun find(s: DiarySession) { if (s.orphan) runCatching { diary.bornAt(s.createdAt) }.onSuccess { s.adopt(it) } }

    /** Halaman ditutup. Yang hanya berisi suasana hati jadi catatan suasana hati, dan yang kosong tidak disimpan. */
    fun leave(s: DiarySession, hasMedia: Boolean) {
        session = null
        if (s.discarded) return
        if (!s.blank || hasMedia || (!s.fresh && s.id != 0L)) { save(s); return }
        safe("Suasana hati gagal disimpan") {
            writing.withLock {
                find(s)
                if (s.causes.isNotEmpty()) { diary.save(s.page()); return@withLock }
                if (s.id != 0L) diary.purge(s.id)
                if (s.mood in 1..5) { diary.logMood(s.dayKey, s.mood, s.emotions, s.at.coerceAtMost(System.currentTimeMillis())); repo.messages.tryEmit("Suasana hatimu dicatat") }
            }
        }
    }

    fun delete(s: DiarySession) {
        s.discarded = true
        session = null
        if (s.id != 0L || s.orphan) safe("Curhatan gagal dihapus") { writing.withLock { find(s); if (s.id == 0L) Unit else if (s.blank && s.fresh) diary.purge(s.id) else { diary.trash(s.id); repo.messages.tryEmit(TRASHED) } } }
    }

    fun trash(id: Long) = safe("Curhatan gagal dihapus") { diary.trash(id); repo.messages.tryEmit(TRASHED) }
    fun restore(id: Long) = safe("Curhatan gagal dikembalikan") { diary.restore(id) }
    fun purge(id: Long) = safe("Curhatan gagal dihapus") { diary.purge(id) }
    fun change(id: Long, change: (JournalPage) -> JournalPage) = safe("Curhatan gagal diperbarui") { diary.change(id, change) }
    fun deleteMedia(m: JournalMedia) = safe(if (m.voice) "Rekaman gagal dihapus" else "Foto gagal dihapus") { diary.deleteMedia(m) }

    fun addCause(label: String, onAdded: (String) -> Unit) = safe("Kategori gagal disimpan") { diary.addCause(label)?.let { k -> withContext(Dispatchers.Main) { onAdded(k) } } }
    fun removeCause(key: String) = safe("Kategori gagal dihapus") { diary.removeCause(key) }

    // ------------------------------------------------------------ suasana hati

    fun logMood(dayKey: Int, mood: Int, emotions: String = "") = safe("Suasana hati gagal disimpan") { diary.logMood(dayKey, mood, emotions) }
    fun deleteLog(id: Long) = safe("Suasana hati gagal dihapus") { diary.deleteLog(id) }

    // ------------------------------------------------------------ surat

    /** [onDone] menerima false bila gagal, supaya suratnya tetap di layar dan bisa disegel lagi. */
    fun saveLetter(letter: FutureLetter, onDone: (Boolean) -> Unit) = safe("Surat gagal disimpan") {
        val saved = runCatching { diary.saveLetter(letter) }
        withContext(Dispatchers.Main) { onDone(saved.isSuccess) }
        saved.getOrThrow()
    }
    fun openLetter(id: Long) = safe("Surat gagal dibuka") { diary.openLetter(id) }
    fun deleteLetter(id: Long) = safe("Surat gagal dihapus") { diary.deleteLetter(id) }

    fun wipe(onDone: () -> Unit) = safe("Jurnal gagal dihapus") { writing.withLock { session?.discarded = true; diary.wipe() }; withContext(Dispatchers.Main) { onDone() } }

    fun say(message: String) { repo.messages.tryEmit(message) }

    /** Pesan galatnya umum saja: isi jurnal tidak pernah masuk catatan galat. */
    private fun safe(fail: String, block: suspend () -> Unit) {
        viewModelScope.launch(NonCancellable) {
            runCatching { block() }.onFailure { CrashReporter.logError(getApplication(), fail, it); repo.messages.tryEmit(fail) }
        }
    }

    companion object {
        /** Curhatan baru memakai huruf buku; bisa diganti dan dijadikan bawaan lain. */
        val START = NoteSheet(TextBase(font = "lora", size = 17))
        private const val TRASHED = "Dipindah ke Baru dihapus, bisa dikembalikan 30 hari"
    }
}

/** Foto curhatan untuk penampil foto yang dipakai bersama catatan. */
fun JournalMedia.asPhoto() = NoteAttachment(id = id, noteId = 0, fileName = fileName, width = width, height = height, sizeBytes = sizeBytes, createdAt = createdAt)
/** Rekaman curhatan untuk pemutar yang sama; nomornya negatif supaya tidak tertukar dengan rekaman catatan. */
fun JournalMedia.asVoice() = VoiceNote(id = -id, noteId = 0, fileName = fileName, durationMs = durationMs, sizeBytes = sizeBytes, createdAt = createdAt)

/** Emosi dalam satu baris: "Lelah, cemas". */
fun feelingText(emotions: String, max: Int = 3): String {
    val all = Keys.split(emotions).mapNotNull { com.notara.app.data.Feelings.label(it) }
    return (all.take(max).joinToString(", ").lowercase().replaceFirstChar { it.uppercase() }) + if (all.size > max) " +${all.size - max}" else ""
}
