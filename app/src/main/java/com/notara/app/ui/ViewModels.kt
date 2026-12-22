package com.notara.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.Budget
import com.notara.app.data.RecurringTx
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteText
import com.notara.app.finance.RecurringProcessor
import com.notara.app.backup.AutoBackup
import com.notara.app.data.BackupCrypto
import android.net.Uri
import com.notara.app.finance.NotificationAccess
import com.notara.app.data.Note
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
import kotlinx.coroutines.flow.flatMapLatest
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

/** v1.9: batas ukuran file backup yang dibaca saat import (mencegah HP kehabisan memori). */
private const val MAX_IMPORT_BYTES = 200L * 1024 * 1024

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

    // ------------------------------------------------- Backup otomatis (v1.6)

    // v1.9: status backup (membuka kunci Keystore) dibaca di latar, bukan saat aplikasi dibuka.
    private val _backup = MutableStateFlow(
        AutoBackup.State(null, null, AutoBackup.Frequency.OFF, false, 0L, true, null)
    )
    val backupState: StateFlow<AutoBackup.State> = _backup.asStateFlow()

    /** v2.6: false sampai status backup pertama kali terbaca (ajakan tidak berkedip saat dibuka). */
    private val _backupLoaded = MutableStateFlow(false)
    val backupLoaded: StateFlow<Boolean> = _backupLoaded.asStateFlow()

    init { refreshBackupState() }

    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

    fun refreshBackupState() {
        viewModelScope.launch {
            _backup.value = withContext(Dispatchers.IO) { AutoBackup.state(getApplication()) }
            _backupLoaded.value = true
        }
    }

    fun setBackupFolder(uri: Uri) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AutoBackup.setFolder(getApplication(), uri) }
            refreshBackupState()
        }
    }

    fun setBackupFrequency(frequency: AutoBackup.Frequency) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AutoBackup.setFrequency(getApplication(), frequency) }
            refreshBackupState()
        }
    }

    /** Kata sandi baru (PBKDF2 berat, di thread latar). [onDone] menerima pesan. */
    fun setBackupPassword(password: String, onDone: (String) -> Unit) {
        _backupBusy.value = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) {
                runCatching { AutoBackup.setPassword(getApplication(), password) }
                    .onFailure { CrashReporter.logError(getApplication(), "Gagal mengatur kata sandi backup", it) }
                    .getOrDefault(false)
            }
            _backupBusy.value = false
            refreshBackupState()
            onDone(if (ok) "Kata sandi backup disimpan" else "Kata sandi gagal disimpan")
        }
    }

    fun runBackupNow(onDone: (String) -> Unit) {
        if (_backupBusy.value) return
        _backupBusy.value = true
        viewModelScope.launch {
            val result = AutoBackup.runOnce(getApplication())
            _backupBusy.value = false
            refreshBackupState()
            onDone(result.fold({ it }, { it.message ?: "Backup gagal" }))
        }
    }

    fun snoozeBackupPrompt() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                AutoBackup.snoozePrompt(getApplication(), System.currentTimeMillis() + com.notara.app.backup.BackupPrompt.SNOOZE_LATER)
            }
            refreshBackupState()
        }
    }

    /**
     * v2.6: langkah terakhir panduan backup: simpan kata sandi (bila diisi), nyalakan jadwal,
     * lalu langsung buat backup pertama supaya terbukti jalan. [onDone] menerima hasilnya.
     */
    fun finishBackupSetup(password: String?, frequency: AutoBackup.Frequency, onDone: (Boolean, String) -> Unit) {
        if (_backupBusy.value) return
        _backupBusy.value = true
        viewModelScope.launch {
            val saved = password == null || withContext(Dispatchers.Default) {
                runCatching { AutoBackup.setPassword(getApplication(), password) }
                    .onFailure { CrashReporter.logError(getApplication(), "Gagal mengatur kata sandi backup", it) }
                    .getOrDefault(false)
            }
            val result = if (!saved) Result.failure(Exception("Kata sandi gagal disimpan")) else {
                withContext(Dispatchers.IO) { AutoBackup.setFrequency(getApplication(), frequency) }
                AutoBackup.runOnce(getApplication())
            }
            _backupBusy.value = false
            refreshBackupState()
            onDone(result.isSuccess, result.fold({ it }, { it.message ?: "Backup gagal" }))
        }
    }

    fun resetBackup() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { AutoBackup.reset(getApplication()) }
            refreshBackupState()
        }
    }

    /** v1.9: export backup JSON ke file pilihan pengguna, ditulis bertahap. */
    fun exportBackup(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(NonCancellable) {
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    val resolver = app.contentResolver
                    // "wt" mengosongkan file lama dulu; tanpa itu sebagian penyedia file
                    // menyisakan ekor file lama dan backup jadi rusak.
                    val out = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                        ?: resolver.openOutputStream(uri)
                        ?: error("Tidak bisa membuka file tujuan")
                    out.use { repo.exportTo(it) }
                }
            }.onFailure { CrashReporter.logError(app, "Export backup gagal", it) }.isSuccess
            repo.messages.tryEmit(if (ok) "Backup berhasil diexport" else "Export gagal")
        }
    }

    /** v1.9: import backup dari file pilihan pengguna (JSON atau .ntbak terenkripsi). */
    fun importBackup(uri: Uri) {
        if (_importBusy.value) {
            repo.messages.tryEmit("Import sebelumnya masih berjalan")
            return
        }
        val app = getApplication<Application>()
        _importBusy.value = true
        viewModelScope.launch(NonCancellable) {
            val message = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    val size = runCatching {
                        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
                            ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L } ?: -1L
                    }.getOrDefault(-1L)
                    if (size > MAX_IMPORT_BYTES) return@withContext null
                    app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("File tidak bisa dibaca")
                } ?: return@runCatching "File terlalu besar untuk backup Notara"
                // v1.6: file backup terenkripsi (.ntbak) minta kata sandi dulu.
                if (BackupCrypto.isEncryptedBackup(bytes)) {
                    _pendingEncrypted.value = bytes
                    return@runCatching null
                }
                val text = String(bytes, Charsets.UTF_8)
                if (!text.trimStart().startsWith("{")) return@runCatching "File itu bukan backup Notara"
                importSummary(repo.importJson(text))
            }.getOrElse {
                CrashReporter.logError(app, "Import backup gagal", it)
                "Import gagal: file backup tidak valid"
            }
            _importBusy.value = false
            if (message != null) repo.messages.tryEmit(message)
        }
    }

    /** File backup terenkripsi yang menunggu kata sandi untuk diimport. */
    private val _pendingEncrypted = MutableStateFlow<ByteArray?>(null)
    val pendingEncryptedImport: StateFlow<ByteArray?> = _pendingEncrypted.asStateFlow()

    private val _importBusy = MutableStateFlow(false)
    val importBusy: StateFlow<Boolean> = _importBusy.asStateFlow()

    fun offerEncryptedImport(bytes: ByteArray) {
        _pendingEncrypted.value = bytes
    }

    fun cancelEncryptedImport() {
        _pendingEncrypted.value = null
    }

    /**
     * Coba buka backup terenkripsi. [password] null = pakai kunci tersimpan
     * (backup dari HP ini dengan kata sandi yang sama). [onResult] menerima
     * pesan, atau null bila kata sandi diperlukan/salah.
     */
    fun importEncrypted(password: String?, onResult: (message: String?, wrongPassword: Boolean) -> Unit) {
        val bytes = _pendingEncrypted.value ?: return
        // v1.9: jangan jalan dua kali bersamaan (mis. layar diputar saat import berjalan).
        if (_importBusy.value) return
        _importBusy.value = true
        viewModelScope.launch {
            val app = getApplication<Application>()
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val plain = if (password == null) {
                        val key = AutoBackup.savedKeyFor(app, bytes) ?: return@runCatching null
                        BackupCrypto.decryptWithKey(bytes, key)
                    } else {
                        BackupCrypto.decrypt(bytes, password)
                    }
                    String(plain, Charsets.UTF_8)
                }
            }
            val text = outcome.getOrNull()
            val error = outcome.exceptionOrNull()
            if (text == null) {
                _importBusy.value = false
                if (error != null && error !is BackupCrypto.WrongPasswordException) {
                    CrashReporter.logError(app, "Backup terenkripsi tidak bisa dibuka", error)
                    _pendingEncrypted.value = null
                    onResult("File backup rusak atau bukan backup Notara", false)
                } else {
                    onResult(null, error is BackupCrypto.WrongPasswordException)
                }
                return@launch
            }
            val message = runCatching {
                val parsed = withContext(NonCancellable) { repo.importJson(text) }
                importSummary(parsed)
            }.getOrElse {
                CrashReporter.logError(app, "Import backup terenkripsi gagal", it)
                "Import gagal: isi backup tidak valid"
            }
            _importBusy.value = false
            _pendingEncrypted.value = null
            onResult(message, false)
        }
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
            val ok = runCatching { repo.addVoice(noteId, file, durationMs) }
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

/** Ringkasan hasil import untuk Toast. */
fun importSummary(parsed: com.notara.app.data.Backup.Parsed): String =
    "Import berhasil: ${parsed.notes.size} catatan, ${parsed.reminders.size} pengingat, " +
        "${parsed.events.size} acara" +
        (if (parsed.hasFinance) ", ${parsed.finance.size} transaksi" else "") +
        (if (parsed.hasBudgets && parsed.budgets.isNotEmpty()) ", ${parsed.budgets.size} anggaran" else "") +
        (if (parsed.hasRecurring && parsed.recurring.isNotEmpty()) ", ${parsed.recurring.size} transaksi rutin" else "") +
        (if (parsed.hasAttachments && parsed.attachments.isNotEmpty()) ", ${parsed.attachments.size} foto" else "") +
        (if (parsed.hasGoals && parsed.goals.isNotEmpty()) ", ${parsed.goals.size} target tabungan" else "") +
        (if (parsed.hasDebts && parsed.debts.isNotEmpty()) ", ${parsed.debts.size} utang piutang" else "")

// ---------------------------------------------------------------- Catatan

const val FILTER_PINNED = "__terpin__"

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val query = MutableStateFlow("")
    val filter = MutableStateFlow<String?>(null)

    /** Null = masih memuat. */
    val allNotes: StateFlow<List<Note>?> = repo.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)

    val visibleNotes: StateFlow<List<Note>?> = combine(
        query.flatMapLatest { repo.searchNotes(it) },
        filter
    ) { notes, f -> notes.filter { matchesFilter(it, f) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)

    val reminders: StateFlow<List<Reminder>> = repo.reminders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

    /** Chip filter: kategori, folder, tag yang ada. */
    val filterOptions: StateFlow<List<String>> = repo.notes.map { notes ->
        buildList {
            notes.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
                .forEach { add("Kategori: $it") }
            notes.map { it.folder }.filter { it.isNotBlank() }.distinct().sorted()
                .forEach { add("Folder: $it") }
            notes.flatMap { it.tagList }.distinct().sorted().forEach { add("Tag: $it") }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), emptyList())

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

    suspend fun loadInk(noteId: Long): com.notara.app.data.InkDoc = repo.inkOf(noteId)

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
    private val editorIds = mutableMapOf<Long, Long>()

    /**
     * Simpan dari editor. Satu sesi editor ([session]) selalu menulis ke
     * baris yang sama, jadi catatan baru tidak terduplikasi walau disimpan
     * berkali-kali cepat. [ink] null = coretan tidak berubah.
     *
     * Catatan yang dikosongkan ([blank], tanpa foto/rekaman) tidak disimpan kosong. v2.8: isi
     * terakhirnya masuk Tempat sampah, kecuali catatan yang baru dibuat di sesi ini ([fresh]).
     */
    fun saveFromEditor(
        session: Long, note: Note, ink: com.notara.app.data.InkDoc?, blank: Boolean, fresh: Boolean, onSaved: (Long) -> Unit = {}
    ) = launchSafe(repo, "Catatan gagal disimpan") {
        editorLock.withLock {
            val id = if (note.id != 0L) note.id else editorIds[session] ?: 0L
            if (blank && !repo.hasFiles(id)) {
                if (id != 0L) {
                    if (fresh) repo.purgeNote(note.copy(id = id)) else repo.trashNote(id)
                }
                editorIds.remove(session)
                onSaved(0L)
            } else {
                val saved = repo.saveNoteWithInk(note.copy(id = id, updatedAt = System.currentTimeMillis()), ink)
                editorIds[session] = saved
                onSaved(saved)
            }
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

    /**
     * Pastikan catatan dari editor punya id (dipakai sebelum menambah foto ke
     * catatan baru yang mungkin masih kosong). [onReady] dipanggil dengan id-nya.
     */
    fun ensureSaved(session: Long, note: Note, ink: com.notara.app.data.InkDoc?, onReady: (Long) -> Unit) =
        launchSafe(repo, "Catatan gagal disimpan") {
            editorLock.withLock {
                val existing = if (note.id != 0L) note.id else editorIds[session] ?: 0L
                val id = repo.saveNoteWithInk(note.copy(id = existing, updatedAt = System.currentTimeMillis()), ink)
                editorIds[session] = id
                onReady(id)
            }
        }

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

    companion object {
        fun matchesFilter(note: Note, f: String?): Boolean = when {
            f == null -> true
            f == FILTER_PINNED -> note.pinned
            f.startsWith("Kategori: ") -> note.category == f.removePrefix("Kategori: ")
            f.startsWith("Folder: ") -> note.folder == f.removePrefix("Folder: ")
            f.startsWith("Tag: ") -> f.removePrefix("Tag: ") in note.tagList
            else -> true
        }
    }
}

// -------------------------------------------------------------- Pengingat

class RemindersViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val reminders: StateFlow<List<Reminder>?> = repo.reminders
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

    val reminders: StateFlow<List<Reminder>> = repo.reminders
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
