package com.notara.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.CalendarMath
import com.notara.app.data.DrawInput
import com.notara.app.data.Event
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.Budget
import com.notara.app.data.RecurringTx
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteText
import com.notara.app.finance.RecurringProcessor
import android.net.Uri
import com.notara.app.finance.NotificationAccess
import com.notara.app.data.Note
import com.notara.app.data.NoteExtras
import com.notara.app.data.NoteShelf
import com.notara.app.data.ShelfView
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Preferences
import com.notara.app.data.Reminder
import com.notara.app.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import com.notara.app.data.FinanceReport
import com.notara.app.data.ReceiptParser
import com.notara.app.data.ShareIntake
import com.notara.app.finance.ReceiptScanner
import com.notara.app.finance.ReportPdf
import com.notara.app.media.AttachmentStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/*
 * ViewModel v1.4. State layar tidak lagi hidup di dalam composable/Activity,
 * jadi rotasi layar atau ganti tema tidak mengulang query database, dan
 * Compose mengumpulkannya dengan collectAsStateWithLifecycle (berhenti
 * saat aplikasi di latar belakang).
 */

private const val STOP_TIMEOUT = 5_000L

/** Jalankan aksi database; bila gagal, catat dan kirim pesan singkat ke UI. */
private fun AndroidViewModel.launchSafe(
    repo: NotaraRepository,
    failMessage: String,
    block: suspend () -> Unit
) {
    // v1.9: simpan/hapus tidak ikut dibatalkan saat layar ditutup (mis. tombol Kembali
    // dua kali cepat), agar perubahan terakhir tetap tersimpan.
    viewModelScope.launch(NonCancellable) {
        runCatching { block() }.onFailure { error ->
            CrashReporter.logError(getApplication(), failMessage, error)
            repo.messages.tryEmit(failMessage)
        }
    }
}

// ------------------------------------------------------------------ App

/** Tema, kunci aplikasi, dan pengaturan. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Preferences(app)
    val repo = NotaraRepository.get(app)

    private val _themeMode = MutableStateFlow(prefs.themeMode)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _look = MutableStateFlow(prefs.look)
    val look: StateFlow<com.notara.app.data.Look> = _look.asStateFlow()
    fun setLook(v: com.notara.app.data.Look) { prefs.look = v; _look.value = v; com.notara.app.widget.WidgetUpdater.updateAll(getApplication()) }

    private val _glow = MutableStateFlow(prefs.glowIndex)
    val glowIndex: StateFlow<Int> = _glow.asStateFlow()
    fun setGlow(index: Int) { prefs.glowIndex = index; _glow.value = index }

    private val _movingLight = MutableStateFlow(prefs.movingLight)
    val movingLight: StateFlow<Boolean> = _movingLight.asStateFlow()
    fun setMovingLight(on: Boolean) { prefs.movingLight = on; _movingLight.value = on }

    private val _accent = MutableStateFlow(prefs.accentIndex)
    val accentIndex: StateFlow<Int> = _accent.asStateFlow()

    private val _glassBlur = MutableStateFlow(prefs.glassBlur)
    val glassBlur: StateFlow<Boolean> = _glassBlur.asStateFlow()

    private val _hasPin = MutableStateFlow(prefs.hasPin)
    val hasPin: StateFlow<Boolean> = _hasPin.asStateFlow()

    private val _biometric = MutableStateFlow(prefs.biometricEnabled)
    val biometricEnabled: StateFlow<Boolean> = _biometric.asStateFlow()

    /** Terkunci di awal bila PIN aktif. */
    private val _locked = MutableStateFlow(prefs.hasPin)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _lockedUntil = MutableStateFlow(prefs.lockedUntil)
    val lockedUntil: StateFlow<Long> = _lockedUntil.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    val pinLength: Int get() = prefs.pinLength

    private val _encrypted = MutableStateFlow<Boolean?>(null)
    val encrypted: StateFlow<Boolean?> = _encrypted.asStateFlow()

    val dbError: StateFlow<String?> = repo.dbError

    /** Waktu Activity terakhir masuk latar (untuk kunci ulang otomatis). */
    private var backgroundSince = 0L

    private val _drawInput = MutableStateFlow(prefs.drawInput)
    val drawInput: StateFlow<DrawInput> = _drawInput.asStateFlow()
    fun setDrawInput(v: DrawInput) { prefs.drawInput = v; _drawInput.value = v }

    /**
     * v3.0: perkenalan. Pemasangan baru yang database-nya belum ada langsung melihat sambutan; yang datang
     * dari versi lama, atau yang datanya sudah ada, cukup ditawari lewat kartu di Hari ini.
     */
    private val _setup = MutableStateFlow(prefs.setup ?: firstSetup(app).also { prefs.setup = it })
    val setup: StateFlow<com.notara.app.data.Setup> = _setup.asStateFlow()
    fun setSetup(s: com.notara.app.data.Setup) { prefs.setup = s; _setup.value = s }

    private fun firstSetup(app: Application): com.notara.app.data.Setup {
        val fresh = runCatching { !com.notara.app.data.DatabaseEncryption.exists(app) && !prefs.hasPin }.getOrDefault(false)
        return if (fresh) com.notara.app.data.Setup.NEW else com.notara.app.data.Setup.OFFER
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.themeMode = mode
        _themeMode.value = mode
    }

    fun setGlassBlur(on: Boolean) {
        prefs.glassBlur = on
        _glassBlur.value = on
    }

    fun setAccent(index: Int) {
        prefs.accentIndex = index
        _accent.value = index
    }

    fun setBiometric(enabled: Boolean) {
        prefs.biometricEnabled = enabled
        _biometric.value = enabled
    }

    fun refreshEncryptionStatus() {
        viewModelScope.launch { _encrypted.value = repo.encryptionStatus() }
    }

    /** Cek PIN di thread latar (PBKDF2 berat). [onResult] dipanggil di main thread. */
    fun verifyPin(pin: String, onResult: (Boolean) -> Unit) {
        if (_checking.value) return
        if (System.currentTimeMillis() < prefs.lockedUntil) {
            _lockedUntil.value = prefs.lockedUntil
            onResult(false)
            return
        }
        _checking.value = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { runCatching { prefs.checkPin(pin) }.getOrDefault(false) }
            if (ok) prefs.resetFailedAttempts() else prefs.recordFailedAttempt()
            _lockedUntil.value = prefs.lockedUntil
            _checking.value = false
            onResult(ok)
        }
    }

    fun unlock() {
        prefs.resetFailedAttempts()
        _lockedUntil.value = 0L
        _locked.value = false
    }

    fun lockNow() {
        if (prefs.hasPin) _locked.value = true
    }

    fun onAppBackground() {
        backgroundSince = System.currentTimeMillis()
    }

    /** Kunci lagi bila aplikasi ditinggal di latar lebih dari 60 detik. */
    fun onAppForeground() {
        val since = backgroundSince
        backgroundSince = 0L
        if (since > 0L && prefs.hasPin && System.currentTimeMillis() - since > 60_000L) {
            _locked.value = true
        }
    }

    /** Simpan PIN baru (setelah PIN lama diverifikasi bila ada). */
    fun setPin(pin: String, onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { prefs.setPin(pin) }
            _hasPin.value = true
            onDone()
        }
    }

    fun clearPin() {
        prefs.clearPin()
        _hasPin.value = false
        _biometric.value = false
        _locked.value = false
    }

    /** v1.6.2: catatan yang sedang memilih foto dari galeri Notara (0 = tertutup). */
    val galleryRequest = MutableStateFlow(0L)
    val galleryVersion = MutableStateFlow(0)

    /** Tab yang diminta dibuka dari notifikasi (-1 = tidak ada). */
    val openTabRequest = MutableStateFlow(-1)

    /** v1.9: izin notifikasi sudah diminta di sesi ini. */
    var notificationAsked = false

    /** v1.9: catat cepat dari widget ("EXPENSE", "INCOME", "SCAN"); null = tidak ada. */
    val quickAddRequest = MutableStateFlow<String?>(null)

    /** v2.0: catatan yang sedang merekam suara (0 = tidak ada). */
    val voiceRecordRequest = MutableStateFlow(0L)

    /** v2.0: simpan rekaman (dienkripsi) ke catatan [noteId]; file sementara dihapus. */
    fun saveVoice(noteId: Long, file: java.io.File, durationMs: Long) {
        val app = getApplication<Application>()
        viewModelScope.launch(NonCancellable) {
            val page = com.notara.app.data.Diary.pageOf(noteId)
            val ok = runCatching { if (page != null) repo.diary.addVoice(page, file, durationMs) else repo.addVoice(noteId, file, durationMs) }
                .onFailure { CrashReporter.logError(app, "Rekaman gagal disimpan", it) }
                .isSuccess
            withContext(Dispatchers.IO) { runCatching { file.delete() } }
            repo.messages.tryEmit(if (ok) "Rekaman disimpan" else "Rekaman gagal disimpan")
        }
    }

    // ------------------------------------------------------------ v1.8

    /** True selama teks foto struk sedang dibaca. */
    val receiptReading = MutableStateFlow(false)

    /** Hasil scan struk yang menunggu diperiksa di tab Keuangan. */
    val receiptResult = MutableStateFlow<ReceiptParser.Result?>(null)

    /** Catatan yang dibuka setelah kunci dibuka (mis. hasil Simpan cepat dari aplikasi lain). 0 = tidak ada. */
    val openNoteRequest = MutableStateFlow(0L)
    /** v3.2: minta sumber foto papan tulis untuk catatan ini (0 = catatannya dipilih nanti). Null = tidak ada. */
    val boardAsk = MutableStateFlow<Long?>(null)
    /** Foto papan tulis yang siap diluruskan. */
    val boardRequest = MutableStateFlow<BoardRequest?>(null)
    /** v3.0: PDF dari menu Bagikan, menunggu disimpan. */
    val pdfRequest = MutableStateFlow<android.net.Uri?>(null)

    /**
     * Baca struk dari [uri] (galeri/pemilih) atau [file] (hasil kamera, dihapus sesudahnya).
     * Jalan di viewModelScope agar tidak terputus saat layar diputar.
     */
    fun scanReceipt(uri: Uri?, file: java.io.File?) {
        if (receiptReading.value) return
        receiptReading.value = true
        val app = getApplication<Application>()
        viewModelScope.launch {
            val outcome = runCatching {
                val local = file ?: withContext(Dispatchers.IO) {
                    AttachmentStore.copyToInternal(app, requireNotNull(uri) { "Foto struk tidak ada" })
                }
                try {
                    ReceiptScanner.scan(app, local)
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) { runCatching { local.delete() } }
                }
            }
            receiptReading.value = false
            outcome
                .onSuccess { result ->
                    receiptResult.value = result
                    CrashReporter.log(app, "Scan struk: ${result.rows.size} baris, total ${if (result.total != null) "terbaca" else "tidak terbaca"}")
                }
                .onFailure { error ->
                    CrashReporter.logError(app, "Scan struk gagal", error)
                    repo.messages.tryEmit("Struk gagal dibaca: " + AttachmentStore.friendlyError(error))
                }
        }
    }

    /** Tulis laporan keuangan [monthStart] ke file pilihan pengguna. */
    fun exportReport(uri: Uri, monthStart: Long, format: ReportFormat) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = runCatching {
                val report = FinanceReport.build(repo.allFinance(), repo.allBudgets(), monthStart)
                withContext(Dispatchers.IO) {
                    val resolver = app.contentResolver
                    val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                        ?: resolver.openOutputStream(uri)
                        ?: error("Tidak bisa membuka file tujuan")
                    stream.use { out ->
                        val buffered = out.buffered()
                        when (format) {
                            ReportFormat.PDF -> ReportPdf.write(report, buffered)
                            ReportFormat.EXCEL -> FinanceReport.writeXlsx(report, buffered)
                        }
                        buffered.flush()
                    }
                }
            }.onFailure { CrashReporter.logError(app, "Ekspor laporan gagal", it) }.isSuccess
            repo.messages.tryEmit(
                if (ok) "Laporan ${FinanceReport.monthLabel(monthStart)} disimpan (${format.label})"
                else "Laporan gagal disimpan"
            )
        }
    }

    /**
     * Simpan isi dari menu Bagikan aplikasi lain sebagai catatan baru. Foto langsung
     * disalin selagi izin bacanya masih berlaku; catatan dibuka setelah kunci dibuka.
     */
    fun saveShared(subject: String?, text: String?, uris: List<Uri>) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                uris.take(ShareIntake.MAX_IMAGES).mapNotNull { uri ->
                    runCatching { AttachmentStore.copyToInternal(app, uri) }
                        .onFailure { CrashReporter.logError(app, "Foto bagikan gagal dibuka (${uri.scheme}://${uri.authority})", it) }
                        .getOrNull()
                }
            }
            if (text.isNullOrBlank() && subject.isNullOrBlank() && files.isEmpty()) {
                repo.messages.tryEmit(if (uris.isEmpty()) "Tidak ada teks atau foto untuk disimpan" else "Foto tidak bisa dibuka")
                return@launch
            }
            val draft = ShareIntake.draft(subject, text, files.size)
            val result = runCatching {
                val noteId = repo.saveNote(Note(title = draft.title, content = draft.content))
                var failed = 0
                files.forEach { f ->
                    runCatching { repo.addAttachmentFromFile(noteId, f) }
                        .onFailure { failed++; CrashReporter.logError(app, "Foto bagikan gagal disimpan", it) }
                }
                noteId to failed
            }
            withContext(Dispatchers.IO) { files.forEach { runCatching { it.delete() } } }
            result
                .onSuccess { (noteId, failed) ->
                    openNoteRequest.value = noteId
                    repo.messages.tryEmit(
                        if (failed > 0) "Disimpan ke catatan baru, $failed foto gagal" else "Disimpan ke catatan baru"
                    )
                }
                .onFailure {
                    CrashReporter.logError(app, "Simpan dari aplikasi lain gagal", it)
                    repo.messages.tryEmit("Gagal menyimpan ke Notara")
                }
        }
    }

    fun readDiagnosticLog(): String? = CrashReporter.readLog(getApplication())
    fun clearDiagnosticLog() = CrashReporter.clearLog(getApplication())
    fun readLastCrash(): String? = CrashReporter.readLastCrash(getApplication())
    fun clearLastCrash() = CrashReporter.clearLastCrash(getApplication())
}

// ---------------------------------------------------------------- Catatan

@OptIn(ExperimentalCoroutinesApi::class)
/** Pelengkap satu catatan yang dibaca bersama isinya. */
class NoteFiles(val ink: com.notara.app.data.InkDoc = com.notara.app.data.InkDoc.EMPTY, val format: String = "", val locked: Boolean = false)

class NotesViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val query = MutableStateFlow("")
    /** Folder yang sedang dibuka ("Sekolah/Matematika"); null = semua. */
    val folder = MutableStateFlow<String?>(null)
    val has = MutableStateFlow<Set<com.notara.app.data.NoteHas>>(emptySet())
    val tag = MutableStateFlow<String?>(null)

    /** Null = masih memuat. */
    val allNotes: StateFlow<List<Note>?> = repo.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)

    /** Isi di luar teks catatan: foto, rekaman, coretan, favorit, kunci, dan teks hasil baca foto. */
    val extras: StateFlow<Map<Long, NoteExtras>> = combine(repo.book.metas, repo.attachments, repo.voiceNotes, repo.inkInfo, repo.book.photoTexts) { metas, photos, voices, ink, texts ->
        val p = photos.groupBy { it.noteId }
        val v = voices.groupingBy { it.noteId }.eachCount()
        val s = ink.associateBy { it.noteId }
        (metas.keys + p.keys + v.keys + s.keys).associateWith { id ->
            NoteExtras(metas[id], p[id]?.size ?: 0, v[id] ?: 0, s[id]?.strokes ?: 0, p[id].orEmpty().mapNotNull { texts[it.id] }.joinToString("\n"))
        }
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), com.notara.app.data.EXTRAS_LOADING)

    val shelf: StateFlow<ShelfView> = repo.book.personal.map { ShelfView.decode(it[com.notara.app.data.PersonalKeys.NOTES_VIEW]) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), ShelfView())
    fun setShelf(v: ShelfView) = act("Pilihan gagal disimpan") { repo.book.put(com.notara.app.data.PersonalKeys.NOTES_VIEW, v.encode()) }

    val folders: StateFlow<List<NoteShelf.Folder>> = repo.notes.map { NoteShelf.folders(it) }.flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    private class Wish(val query: String, val folder: String?, val has: Set<com.notara.app.data.NoteHas>, val tag: String?, val sort: com.notara.app.data.NoteSort)

    val visibleNotes: StateFlow<List<Note>?> = combine(repo.notes, extras, combine(query, folder, has, tag, shelf) { q, f, h, t, v -> Wish(q, f, h, t, v.sort) }) { notes, extras, w ->
        if (extras === com.notara.app.data.EXTRAS_LOADING) return@combine null
        val terms = com.notara.app.data.GlobalSearch.terms(w.query)
        val none = NoteExtras.NONE
        val found = notes.filter { n ->
            val x = extras[n.id] ?: none
            (w.folder == null || NoteShelf.within(n, w.folder)) && (w.tag == null || n.category == w.tag || n.tagList.any { it.equals(w.tag, ignoreCase = true) }) &&
                w.has.all { NoteShelf.has(n, x, it) } && NoteShelf.matches(n, x, terms)
        }
        NoteShelf.sorted(found, w.sort)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)

    fun moveTo(note: Note, folder: String) = act("Folder gagal diganti") { repo.setFolder(note.id, NoteShelf.clean(folder)) }
    /** Ganti nama folder beserta subfoldernya; [to] kosong = isinya naik ke tingkat atas. */
    fun renameFolder(from: String, to: String) = act("Folder gagal diganti") {
        NoteShelf.rename(repo.notes.first(), from, to).forEach { repo.setFolder(it.id, it.folder) }
        if (folder.value?.let { it == from || it.startsWith("$from/") } == true) folder.value = NoteShelf.clean(to).ifEmpty { null }
    }

    val reminders: StateFlow<List<Reminder>> = repo.shownReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    fun save(note: Note, onSaved: (Long) -> Unit = {}) = launchSafe(repo, "Catatan gagal disimpan") {
        val id = repo.saveNote(note.copy(updatedAt = System.currentTimeMillis()))
        onSaved(id)
    }

    // ------------------------------------------------------------ v2.8: Tempat sampah

    /** Isi Tempat sampah, yang terakhir dihapus di atas. */
    val trash: StateFlow<List<Note>> = repo.trash
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    /** Catatan yang baru saja dihapus (untuk tombol Urungkan); null = tidak ada. */
    val justTrashed = MutableStateFlow<Note?>(null)

    /** Pindah ke Tempat sampah; bisa dipulihkan 30 hari. */
    fun delete(note: Note) = launchSafe(repo, "Catatan gagal dihapus") {
        repo.trashNote(note.id)
        justTrashed.value = note
    }

    fun restore(note: Note) = launchSafe(repo, "Catatan gagal dipulihkan") {
        repo.restoreNote(note.id)
        if (justTrashed.value?.id == note.id) justTrashed.value = null
    }

    fun purge(note: Note) = launchSafe(repo, "Catatan gagal dihapus") { repo.purgeNote(note) }

    fun emptyTrash() = launchSafe(repo, "Tempat sampah gagal dikosongkan") {
        repo.trash.first().forEach { repo.purgeNote(it) }
    }

    // ------------------------------------------------------------ v2.8: coretan & stiker

    /** Ringkasan coretan per catatan (ikon di daftar). */
    val inkInfo: StateFlow<Map<Long, com.notara.app.data.NoteInkInfo>> = repo.inkInfo.map { list -> list.associateBy { it.noteId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyMap())

    val stickers: StateFlow<List<com.notara.app.data.Sticker>> = repo.stickers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    /** Pelengkap isi catatan: coretan, format, dan kuncinya. Catatan baru memakai format bawaan pilihan pengguna. */
    suspend fun loadFiles(noteId: Long): NoteFiles {
        if (noteId == 0L) return NoteFiles(format = book.value(com.notara.app.data.PersonalKeys.NOTE_DEFAULT).orEmpty())
        val meta = book.meta(noteId)
        return NoteFiles(repo.inkOf(noteId), meta?.format.orEmpty(), meta?.locked == true)
    }

    /** Catatan terkunci yang sudah dibuka dengan PIN; dikosongkan lagi setelah Notara ditinggal. */
    var unlocked by mutableStateOf<Set<Long>>(emptySet())

    // ------------------------------------------------------------ v3.0

    val book = repo.book
    private fun <T> kotlinx.coroutines.flow.Flow<T>.held(first: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), first)

    val metas: StateFlow<Map<Long, com.notara.app.data.NoteMeta>> = book.metas.held(emptyMap())
    val templates: StateFlow<List<com.notara.app.data.UserTemplate>> = book.templates.held(emptyList())
    val photoTexts: StateFlow<Map<Long, String>> = book.photoTexts.held(emptyMap())
    val userFonts: StateFlow<List<com.notara.app.data.UserFont>> = book.fonts.held(emptyList())
    val personal: StateFlow<Map<String, String>> = book.personal.held(emptyMap())
    val links: StateFlow<List<com.notara.app.data.NoteLink>> = book.links.held(emptyList())
    val tasks: StateFlow<List<com.notara.app.data.SchoolTask>> = repo.schoolTasks.held(emptyList())
    val subjects: StateFlow<List<com.notara.app.data.Subject>> = repo.subjects.held(emptyList())

    val docs: StateFlow<List<com.notara.app.data.PdfDoc>> = book.docs.held(emptyList())
    fun setSubject(noteId: Long, subject: Long?) = act("Pelajaran gagal disimpan") { book.changeMeta(noteId) { it.copy(subjectId = subject) } }
    fun setTask(noteId: Long, task: Long, on: Boolean) = act("Tugas gagal dihubungkan") { book.link(noteId, task, on) }

    /** Jalankan perubahan kecil; gagal = pesan singkat. */
    fun act(fail: String, block: suspend () -> Unit) = launchSafe(repo, fail, block)
    fun say(message: String) { repo.messages.tryEmit(message) }

    fun setPersonal(key: String, value: String) { act("Pilihan gagal disimpan") { book.put(key, value) } }
    fun setFavorite(noteId: Long, on: Boolean) = act("Favorit gagal disimpan") { book.changeMeta(noteId) { it.copy(favorite = on) } }
    fun setLocked(noteId: Long, on: Boolean) = act("Kunci catatan gagal disimpan") {
        book.changeMeta(noteId) { it.copy(locked = on) }
        say(if (on) "Catatan dikunci. Isinya baru tampil setelah kuncimu dimasukkan" else "Kunci catatan dilepas")
    }
    fun setPhotoText(photo: Long, text: String) = act("Teks foto gagal disimpan") { book.putPhotoText(photo, text) }
    fun importFont(uri: android.net.Uri) {
        viewModelScope.launch {
            runCatching { book.addFont(uri) }
                .onSuccess { NoteFonts.forget(); say("Huruf ${it.name} ditambahkan") }
                .onFailure { say(it.message?.takeIf { m -> it is IllegalArgumentException && m.length < 120 } ?: "File ini bukan huruf TTF atau OTF yang bisa dipakai") }
        }
    }
    fun deleteFont(font: com.notara.app.data.UserFont) = act("Huruf gagal dihapus") { book.deleteFont(font); NoteFonts.forget() }
    fun deleteTemplate(t: com.notara.app.data.UserTemplate) { act("Template gagal dihapus") { book.deleteTemplate(t.id) } }
    fun saveTemplate(name: String, session: NoteSession) {
        val job = session.request()
        val editor = session.editor
        val format = editor.formatOf(editor.rich, editor.sheet)
        val ink = editor.ink
        act("Template gagal disimpan") { book.addTemplate(name, job.build(0).content, format, ink); say("Template $name disimpan") }
    }
    fun versions(noteId: Long) = book.versions(noteId)
    fun restoreVersion(v: com.notara.app.data.NoteVersionInfo, onDone: (Note, NoteFiles) -> Unit) = act("Versi lama gagal dikembalikan") {
        editorLock.withLock {
            if (!book.restoreVersion(v.id)) return@withLock
            val note = repo.noteById(v.noteId) ?: return@withLock
            onDone(note, loadFiles(v.noteId))
            say("Versi lama dikembalikan")
        }
    }

    /** Halaman ditutup: foto yang sudah dikeluarkan dari halaman dibuang, dan catatan yang jadi kosong dibersihkan. */
    fun tidy(session: NoteSession) {
        val id = session.noteId
        val drop = session.seen - session.editor.ink.photos
        if (id == 0L || drop.isEmpty() || session.discarded) return
        val job = session.request()
        act("Foto gagal dihapus") {
            editorLock.withLock {
                book.dropPhotos(id, drop)
                if (job.blank && !repo.hasFiles(id)) { if (job.fresh) repo.purgeNote(job.build(id)) else repo.trashNote(id) }
            }
        }
    }

    /** Siapkan file lalu buka lembar bagikan HP. */
    fun export(context: android.content.Context, session: NoteSession, kind: ExportKind, photos: Map<Long, NoteAttachment>, onDone: () -> Unit) {
        val note = session.note()
        val editor = session.editor
        val job = NoteExport.Job(note, editor.rich, editor.sheet, editor.ink, photos)
        viewModelScope.launch {
            runCatching { NoteExport.share(context, job, kind) }.onFailure {
                CrashReporter.logError(getApplication(), "Ekspor catatan gagal", it)
                say("Catatan gagal diekspor")
            }
            onDone()
        }
    }

    /** Salin stiker dari [uri] (WhatsApp / papan ketik) ke Notara, lalu [onReady]. */
    fun importSticker(uri: android.net.Uri, starred: Boolean? = null, release: () -> Unit = {}, onReady: (com.notara.app.data.Sticker) -> Unit = {}) =
        launchSafe(repo, "Stiker gagal diambil") {
            try {
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.notara.app.media.StickerFolder.bytes(getApplication(), uri)
                }
                onReady(repo.addSticker(bytes, starred))
            } finally {
                release()
            }
        }

    fun starSticker(key: String, starred: Boolean) = launchSafe(repo, "Bintang gagal disimpan") { repo.starSticker(key, starred) }
    fun touchSticker(key: String) = launchSafe(repo, "Stiker gagal diperbarui") { repo.touchSticker(key) }

    private val editorLock = Mutex()
    private val editorIds = com.notara.app.data.EditorSessions(app)

    /** Halaman catatan yang sedang terbuka; bertahan saat layar diputar, lengkap dengan riwayat urungkan. */
    var openNote: NoteSession? = null

    /** Catatan yang sudah sempat dibuat oleh sesi editor [session] sebelum aplikasi ditutup sistem. */
    fun sessionNote(session: Long): Long = editorIds.get(session)

    /**
     * Simpan dari editor. Satu sesi editor selalu menulis ke baris yang sama, jadi catatan baru
     * tidak terduplikasi walau disimpan berkali-kali cepat atau aplikasi sempat ditutup sistem.
     *
     * Catatan yang dikosongkan (tanpa foto/rekaman) tidak disimpan kosong. v2.8: isi
     * terakhirnya masuk Tempat sampah, kecuali catatan yang baru dibuat di sesi ini.
     */
    fun saveFromEditor(job: EditorSave, onResult: (EditorResult) -> Unit) {
        viewModelScope.launch(NonCancellable) {
            // Hasilnya dilaporkan sebelum kunci dilepas: simpan berikutnya selalu melihat keadaan terbaru.
            editorLock.withLock {
                val result = runCatching {
                    val id = if (job.noteId != 0L) job.noteId else editorIds.get(job.session)
                    if (job.blank && !repo.hasFiles(id)) {
                        if (id != 0L) {
                            if (job.fresh) repo.purgeNote(job.build(id)) else repo.trashNote(id)
                        }
                        editorIds.remove(job.session)
                        EditorResult.Cleared
                    } else {
                        // Satu kali pindah thread untuk semuanya: simpan saat aplikasi ditutup tidak bergantung pada
                        // thread layar yang mungkin sudah berhenti.
                        val (note, saved) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            val note = job.build(id)
                            note to repo.saveFromEditor(note, job.ink, job.base(), job.format())
                        }
                        if (id == 0L) editorIds.put(job.session, saved.note.id)
                        EditorResult.Saved(note, saved.note, saved.inkFull, saved.copyId != 0L)
                    }
                }
                result.onSuccess(onResult).onFailure { error ->
                    CrashReporter.logError(getApplication(), "Catatan gagal disimpan", error)
                    onResult(EditorResult.Failed)
                }
            }
        }
    }

    /** Hapus dari halaman catatan: tulisan terakhir disimpan dulu, baru pindah ke Tempat sampah. */
    fun deleteFromEditor(job: EditorSave) = launchSafe(repo, "Catatan gagal dihapus") {
        editorLock.withLock {
            val id = if (job.noteId != 0L) job.noteId else editorIds.get(job.session)
            if (id == 0L) return@withLock
            val note = job.build(id)
            if (!job.blank) runCatching { repo.saveFromEditor(note, job.ink, job.base(), job.format()) }
            repo.trashNote(id)
            justTrashed.value = note
        }
    }

    // ------------------------------------------------------------ v1.6

    /** Semua lampiran foto (untuk jumlah foto di daftar & halaman catatan). */
    val attachments: StateFlow<List<NoteAttachment>> = repo.attachments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    /** Semua tag yang pernah dipakai (saran di editor tag). */
    val allTags: StateFlow<List<String>> = repo.notes.map { notes ->
        notes.flatMap { it.tagList }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    // v2.0: rekaman suara catatan.
    val voiceNotes: StateFlow<List<com.notara.app.data.VoiceNote>> = repo.voiceNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    fun deleteVoice(voice: com.notara.app.data.VoiceNote) =
        launchSafe(repo, "Rekaman gagal dihapus") { repo.deleteVoice(voice) }

    fun deleteAttachment(attachment: NoteAttachment) =
        launchSafe(repo, "Foto gagal dihapus") { repo.deleteAttachment(attachment) }

    fun togglePin(note: Note) = launchSafe(repo, "Gagal menyematkan") {
        repo.saveNote(note.copy(pinned = !note.pinned))
    }
}

// -------------------------------------------------------------- Pengingat

class RemindersViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val reminders: StateFlow<List<Reminder>?> = repo.shownReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)

    val notes: StateFlow<List<Note>> = repo.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    /** id pengingat yang milik acara kalender (ditandai "Acara" di daftar). */
    val eventReminderIds: StateFlow<Set<Long>> = repo.events
        .map { events -> events.mapNotNull { it.reminderId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptySet())

    /** v1.9: id pengingat milik target tabungan / utang piutang (dikelola dari tab Keuangan). */
    val financeReminderIds: StateFlow<Set<Long>> = combine(repo.savingsGoals, repo.debts) { goals, debts ->
        (goals.mapNotNull { it.reminderId } + debts.mapNotNull { it.reminderId }).toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptySet())

    fun save(reminder: Reminder) = launchSafe(repo, "Pengingat gagal disimpan") { repo.saveReminder(reminder) }
    fun delete(reminder: Reminder) = launchSafe(repo, "Pengingat gagal dihapus") { repo.deleteReminder(reminder) }
    fun complete(reminder: Reminder) = launchSafe(repo, "Pengingat gagal diperbarui") { repo.completeReminder(reminder) }

    fun setEnabled(reminder: Reminder, enabled: Boolean) = launchSafe(repo, "Pengingat gagal diperbarui") {
        repo.setReminderEnabled(reminder, enabled)
    }

    /** Tunda [minutes] menit dari sekarang. */
    fun postpone(reminder: Reminder, minutes: Int) = launchSafe(repo, "Pengingat gagal ditunda") {
        repo.saveReminder(
            // v2.6: hanya bunyi kali ini yang ditunda; pengulangan tetap dari titik awalnya.
            com.notara.app.data.ReminderRepeat.anchored(reminder).copy(
                enabled = true,
                triggerAt = System.currentTimeMillis() + minutes * 60_000L
            )
        )
    }
}

// --------------------------------------------------------------- Kalender

/** Satu baris agenda di kalender: kemunculan acara atau pengingat. */
data class AgendaItem(
    val start: Long,
    val end: Long?,
    val title: String,
    val subtitle: String,
    val allDay: Boolean,
    val colorIndex: Int,
    val event: Event? = null,
    val reminder: Reminder? = null
)

class CalendarViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val events: StateFlow<List<Event>> = repo.events
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    val reminders: StateFlow<List<Reminder>> = repo.shownReminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    val selectedDay = MutableStateFlow(CalendarMath.startOfDay(System.currentTimeMillis()))

    /** 0 = Bulan, 1 = Minggu, 2 = Daftar. */
    val mode = MutableStateFlow(0)

    fun select(day: Long) {
        selectedDay.value = CalendarMath.startOfDay(day)
    }

    fun save(event: Event) = launchSafe(repo, "Acara gagal disimpan") { repo.saveEvent(event) }
    fun delete(event: Event) = launchSafe(repo, "Acara gagal dihapus") { repo.deleteEvent(event) }

    companion object {
        /**
         * Semua agenda pada [rangeStart, rangeEnd): kemunculan acara (termasuk
         * yang berulang) + pengingat aktif yang bukan milik acara.
         */
        fun agenda(
            events: List<Event>,
            reminders: List<Reminder>,
            rangeStart: Long,
            rangeEnd: Long
        ): List<AgendaItem> {
            val items = mutableListOf<AgendaItem>()
            val eventReminderIds = events.mapNotNull { it.reminderId }.toSet()
            events.forEach { e ->
                CalendarMath.occurrences(e.startAt, e.durationMillis, e.repeatType, rangeStart, rangeEnd)
                    .forEach { s ->
                        items += AgendaItem(
                            start = s,
                            end = e.endAt?.let { s + e.durationMillis },
                            title = e.title.ifBlank { "Acara baru" },
                            subtitle = e.location,
                            allDay = e.allDay,
                            colorIndex = e.colorIndex,
                            event = e
                        )
                    }
            }
            reminders.filter { it.enabled && it.id !in eventReminderIds }.forEach { r ->
                com.notara.app.data.ReminderRepeat.occurrences(r, rangeStart, rangeEnd).forEach { s ->
                    items += AgendaItem(
                        start = s,
                        end = null,
                        title = r.title.ifBlank { "Pengingat" },
                        subtitle = "Pengingat",
                        allDay = false,
                        colorIndex = -1,
                        reminder = r
                    )
                }
            }
            return items.sortedWith(compareBy<AgendaItem>({ !it.allDay }, { it.start }))
        }
    }
}

// --------------------------------------------------------------- Keuangan

/** v1.5: catatan keuangan + pengaturan catat otomatis dari notifikasi e-wallet. */
class FinanceViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)
    private val prefs = Preferences(app)

    /** Null = masih memuat. */
    val transactions: StateFlow<List<FinanceTx>?> = repo.finance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)

    /** Jumlah transaksi otomatis yang belum dicek (titik merah di tab). */
    val pendingCount: StateFlow<Int> = repo.finance
        .map { list -> list.count { it.pending } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), 0)

    /** Awal bulan yang sedang dilihat. */
    val month = MutableStateFlow(FinanceMath.monthStart(System.currentTimeMillis()))

    private val _autoLog = MutableStateFlow(prefs.autoLogEnabled)
    val autoLogEnabled: StateFlow<Boolean> = _autoLog.asStateFlow()

    private val _sources = MutableStateFlow(prefs.autoLogSources)
    val autoLogSources: StateFlow<Set<String>> = _sources.asStateFlow()

    private val _access = MutableStateFlow(NotificationAccess.isGranted(app))
    val accessGranted: StateFlow<Boolean> = _access.asStateFlow()

    fun refreshAccess() {
        _access.value = NotificationAccess.isGranted(getApplication())
    }

    fun setAutoLog(enabled: Boolean) {
        prefs.autoLogEnabled = enabled
        _autoLog.value = enabled
    }

    fun setSource(id: String, enabled: Boolean) {
        val next = if (enabled) _sources.value + id else _sources.value - id
        prefs.autoLogSources = next
        _sources.value = next
    }

    fun shiftMonth(delta: Int) {
        month.value = FinanceMath.addMonths(month.value, delta)
    }

    fun showMonthOf(millis: Long) {
        month.value = FinanceMath.monthStart(millis)
    }

    fun save(tx: FinanceTx) = launchSafe(repo, "Transaksi gagal disimpan") { repo.saveFinance(tx) }
    fun delete(tx: FinanceTx) = launchSafe(repo, "Transaksi gagal dihapus") { repo.deleteFinance(tx) }

    /** Simpan transaksi otomatis apa adanya (tandai sudah dicek). */
    fun confirm(tx: FinanceTx) = launchSafe(repo, "Transaksi gagal disimpan") {
        repo.saveFinance(tx.copy(pending = false))
    }

    // ------------------------------------------------------------ v1.6

    val budgets: StateFlow<List<Budget>> = repo.budgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    val recurring: StateFlow<List<RecurringTx>> = repo.recurring
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    fun saveBudget(budget: Budget) = launchSafe(repo, "Anggaran gagal disimpan") { repo.saveBudget(budget) }
    fun deleteBudget(budget: Budget) = launchSafe(repo, "Anggaran gagal dihapus") { repo.deleteBudget(budget) }

    fun saveRecurring(item: RecurringTx) = launchSafe(repo, "Transaksi rutin gagal disimpan") { repo.saveRecurring(item) }
    fun deleteRecurring(item: RecurringTx) = launchSafe(repo, "Transaksi rutin gagal dihapus") { repo.deleteRecurring(item) }
    fun logRecurringNow(item: RecurringTx) = launchSafe(repo, "Transaksi gagal dicatat") {
        repo.logRecurringNow(item)
        repo.messages.tryEmit("${item.name.ifBlank { "Transaksi" }} dicatat")
    }
    fun skipRecurring(item: RecurringTx) = launchSafe(repo, "Gagal melewati jatuh tempo") { repo.skipRecurring(item) }

    // ------------------------------------------------------------ v1.9

    val goals: StateFlow<List<com.notara.app.data.SavingsGoal>> = repo.savingsGoals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())
    val deposits: StateFlow<List<com.notara.app.data.SavingsDeposit>> = repo.savingsDeposits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())
    val debts: StateFlow<List<com.notara.app.data.Debt>> = repo.debts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())
    val debtPayments: StateFlow<List<com.notara.app.data.DebtPayment>> = repo.debtPayments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    fun saveGoal(goal: com.notara.app.data.SavingsGoal) =
        launchSafe(repo, "Target tabungan gagal disimpan") { repo.saveGoal(goal) }
    fun deleteGoal(goal: com.notara.app.data.SavingsGoal) =
        launchSafe(repo, "Target tabungan gagal dihapus") { repo.deleteGoal(goal) }
    fun addDeposit(deposit: com.notara.app.data.SavingsDeposit, goalName: String) =
        launchSafe(repo, "Setoran gagal disimpan") {
            repo.addDeposit(deposit)
            repo.messages.tryEmit(
                (if (deposit.amount >= 0) "Setoran " else "Pengambilan ") +
                    com.notara.app.data.Money.format(kotlin.math.abs(deposit.amount)) + " · " + goalName.ifBlank { "Target" }
            )
        }
    fun deleteDeposit(deposit: com.notara.app.data.SavingsDeposit) =
        launchSafe(repo, "Setoran gagal dihapus") { repo.deleteDeposit(deposit) }

    fun saveDebt(debt: com.notara.app.data.Debt) =
        launchSafe(repo, "Utang piutang gagal disimpan") { repo.saveDebt(debt) }
    fun deleteDebt(debt: com.notara.app.data.Debt) =
        launchSafe(repo, "Utang piutang gagal dihapus") { repo.deleteDebt(debt) }
    fun addDebtPayment(payment: com.notara.app.data.DebtPayment) =
        launchSafe(repo, "Pembayaran gagal disimpan") { repo.addDebtPayment(payment) }
    fun deleteDebtPayment(payment: com.notara.app.data.DebtPayment) =
        launchSafe(repo, "Pembayaran gagal dihapus") { repo.deleteDebtPayment(payment) }
    fun setDebtSettled(debt: com.notara.app.data.Debt, settled: Boolean) =
        launchSafe(repo, "Utang piutang gagal diperbarui") { repo.setDebtSettled(debt, settled) }

    init {
        // Proses jatuh tempo yang terlewat saat aplikasi dibuka.
        launchSafe(repo, "Transaksi rutin gagal diproses") {
            withContext(Dispatchers.IO) { RecurringProcessor.process(getApplication()) }
        }
    }
}
