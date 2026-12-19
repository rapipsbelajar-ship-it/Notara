package com.notara.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.finance.NotificationAccess
import com.notara.app.data.Note
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Preferences
import com.notara.app.data.Reminder
import com.notara.app.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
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

/** Jalankan aksi database; bila gagal, catat dan kirim pesan singkat ke UI. */
private fun AndroidViewModel.launchSafe(
    repo: NotaraRepository,
    failMessage: String,
    block: suspend () -> Unit
) {
    viewModelScope.launch {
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

    fun readDiagnosticLog(): String? = CrashReporter.readLog(getApplication())
    fun clearDiagnosticLog() = CrashReporter.clearLog(getApplication())
    fun readLastCrash(): String? = CrashReporter.readLastCrash(getApplication())
    fun clearLastCrash() = CrashReporter.clearLastCrash(getApplication())
}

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

    fun delete(note: Note) = launchSafe(repo, "Catatan gagal dihapus") { repo.deleteNote(note) }

    private val editorLock = Mutex()
    private val editorIds = mutableMapOf<Long, Long>()

    /**
     * Simpan dari editor. Satu sesi editor ([session]) selalu menulis ke
     * baris yang sama, jadi catatan baru tidak terduplikasi walau disimpan
     * berkali-kali cepat. Catatan yang dikosongkan dihapus (ala Catatan iOS).
     */
    fun saveFromEditor(session: Long, note: Note, onSaved: (Long) -> Unit = {}) =
        launchSafe(repo, "Catatan gagal disimpan") {
            editorLock.withLock {
                val id = if (note.id != 0L) note.id else editorIds[session] ?: 0L
                if (note.title.isBlank() && note.content.isBlank()) {
                    if (id != 0L) repo.deleteNote(note.copy(id = id))
                    editorIds.remove(session)
                    onSaved(0L)
                } else {
                    val saved = repo.saveNote(note.copy(id = id, updatedAt = System.currentTimeMillis()))
                    editorIds[session] = saved
                    onSaved(saved)
                }
            }
        }

    fun togglePin(note: Note) = launchSafe(repo, "Gagal menyematkan") {
        repo.saveNote(note.copy(pinned = !note.pinned))
    }

    fun toggleChecklist(note: Note, lineIndex: Int, checked: Boolean) =
        launchSafe(repo, "Checklist gagal disimpan") {
            repo.saveNote(
                note.copy(
                    content = toggleChecklistLine(note.content, lineIndex, checked),
                    updatedAt = System.currentTimeMillis()
                )
            )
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

    fun save(reminder: Reminder) = launchSafe(repo, "Pengingat gagal disimpan") { repo.saveReminder(reminder) }
    fun delete(reminder: Reminder) = launchSafe(repo, "Pengingat gagal dihapus") { repo.deleteReminder(reminder) }
    fun complete(reminder: Reminder) = launchSafe(repo, "Pengingat gagal diperbarui") { repo.completeReminder(reminder) }

    fun setEnabled(reminder: Reminder, enabled: Boolean) = launchSafe(repo, "Pengingat gagal diperbarui") {
        val now = System.currentTimeMillis()
        // Mengaktifkan lagi pengingat sekali yang sudah lewat: geser ke besok jam yang sama.
        val trigger = if (enabled && reminder.triggerAt < now) {
            var t = reminder.triggerAt
            while (t < now) t = CalendarMath.addDays(t, 1)
            t
        } else reminder.triggerAt
        repo.saveReminder(reminder.copy(enabled = enabled, triggerAt = trigger))
    }

    /** Tunda [minutes] menit dari sekarang. */
    fun postpone(reminder: Reminder, minutes: Int) = launchSafe(repo, "Pengingat gagal ditunda") {
        repo.saveReminder(
            reminder.copy(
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
                CalendarMath.occurrences(r.triggerAt, 0L, r.repeatType, rangeStart, rangeEnd).forEach { s ->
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
}
