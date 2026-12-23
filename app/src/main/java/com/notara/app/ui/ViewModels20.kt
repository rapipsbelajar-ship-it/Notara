package com.notara.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.Budget
import com.notara.app.data.CalendarMath
import com.notara.app.data.Debt
import com.notara.app.data.DebtPayment
import com.notara.app.data.Event
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceTx
import com.notara.app.data.Habit
import com.notara.app.data.HabitCheck
import com.notara.app.data.JournalEntry
import com.notara.app.data.Note
import com.notara.app.data.NotaraRepository
import com.notara.app.data.QuickParser
import com.notara.app.data.RecurringTx
import com.notara.app.data.Reminder
import com.notara.app.data.SecretCrypto
import com.notara.app.data.SecretNote
import com.notara.app.data.SecretVault
import com.notara.app.data.TxType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STOP_TIMEOUT_20 = 5_000L

/** Simpan/hapus yang tidak ikut batal saat layar ditutup; galat dicatat & ditampilkan. */
private fun AndroidViewModel.launchSafe20(
    repo: NotaraRepository,
    failMessage: String,
    block: suspend () -> Unit
) {
    viewModelScope.launch(NonCancellable) {
        runCatching { block() }.onFailure { error ->
            CrashReporter.logError(getApplication(), failMessage, error)
            repo.messages.tryEmit(failMessage)
        }
    }
}

// ------------------------------------------------------------ Hari ini

/** v2.0: beranda "Hari ini" + ketik bebas. */
class TodayViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    private fun <T> state(flow: kotlinx.coroutines.flow.Flow<T>, initial: T): StateFlow<T> =
        flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_20), initial)

    val events: StateFlow<List<Event>> = state(repo.events, emptyList())
    val reminders: StateFlow<List<Reminder>?> = state(repo.reminders, null)
    val habits: StateFlow<List<Habit>> = state(repo.habits, emptyList())
    val habitChecks: StateFlow<List<HabitCheck>> = state(repo.habitChecks, emptyList())
    val journal: StateFlow<List<JournalEntry>> = state(repo.journal, emptyList())
    val finance: StateFlow<List<FinanceTx>> = state(repo.finance, emptyList())
    val budgets: StateFlow<List<Budget>> = state(repo.budgets, emptyList())
    val recurring: StateFlow<List<RecurringTx>> = state(repo.recurring, emptyList())
    val debts: StateFlow<List<Debt>> = state(repo.debts, emptyList())
    val debtPayments: StateFlow<List<DebtPayment>> = state(repo.debtPayments, emptyList())

    // v2.1: pelajaran & tugas.
    val subjects: StateFlow<List<com.notara.app.data.Subject>> = state(repo.subjects, emptyList())
    val classSlots: StateFlow<List<com.notara.app.data.ClassSlot>> = state(repo.classSlots, emptyList())
    val schoolTasks: StateFlow<List<com.notara.app.data.SchoolTask>> = state(repo.schoolTasks, emptyList())
    val guardVersion: StateFlow<Int> = com.notara.app.guard.GuardPrefs.changes(app)
    /** v3.0: kapan tiap kartu hafalan ditanyakan lagi. */
    val cardsDue: StateFlow<List<Long>> = state(repo.book.cards.map { l -> l.map { it.dueAt } }, emptyList())

    // v2.9: tanaman di samping sapaan, menit fokus, dan susunan halaman.
    val cleanEvents: StateFlow<List<com.notara.app.data.CleanEvent>> = state(repo.cleanEvents, emptyList())
    val plantWaters: StateFlow<List<Long>> = state(repo.plantWaters, emptyList())
    val sessions: StateFlow<List<com.notara.app.data.FocusSession>> = state(repo.focusSessions, emptyList())
    private val prefs = com.notara.app.data.Preferences(app)
    private val _layout = MutableStateFlow(prefs.todayLayout)
    val layout: StateFlow<com.notara.app.data.TodayLayout> = _layout
    fun setLayout(l: com.notara.app.data.TodayLayout) { prefs.todayLayout = l; _layout.value = l }

    fun completeTask(task: com.notara.app.data.SchoolTask) = launchSafe20(repo, "Tugas gagal diperbarui") {
        repo.setTaskDone(task.id, !task.done)
    }

    /** Id pengingat yang milik kebiasaan/target/utang/tugas (tidak diulang di daftar pengingat). */
    val ownedReminderIds: StateFlow<Set<Long>> = state(
        combine(repo.habits, repo.savingsGoals, repo.debts, repo.schoolTasks) { h, g, d, t ->
            (h.mapNotNull { it.reminderId } + g.mapNotNull { it.reminderId } + d.mapNotNull { it.reminderId } +
                t.mapNotNull { it.reminderId }).toSet()
        },
        emptySet()
    )

    /** Tanggal yang sedang ditampilkan (berubah sendiri saat lewat tengah malam). */
    val todayKey = MutableStateFlow(CalendarMath.dayKey(System.currentTimeMillis()))

    fun refreshDay() {
        todayKey.value = CalendarMath.dayKey(System.currentTimeMillis())
    }

    fun toggleHabit(habitId: Long, done: Boolean) = launchSafe20(repo, "Kebiasaan gagal diperbarui") {
        repo.setHabitDone(habitId, CalendarMath.dayKey(System.currentTimeMillis()), done)
    }

    fun setMood(mood: Int) = launchSafe20(repo, "Mood gagal disimpan") {
        val key = CalendarMath.dayKey(System.currentTimeMillis())
        val current = repo.journalFor(key)
        repo.saveJournal(key, mood, current?.text.orEmpty())
    }

    fun completeReminder(reminder: Reminder) = launchSafe20(repo, "Pengingat gagal diperbarui") {
        repo.completeReminder(reminder)
    }

    fun parse(text: String): QuickParser.Result = QuickParser.parse(text)

    /** Simpan hasil ketik bebas (sudah dicek pengguna). [onSaved] menerima pesan singkat. */
    fun saveQuick(result: QuickParser.Result, onSaved: (String) -> Unit) {
        viewModelScope.launch(NonCancellable) {
            val message = runCatching {
                val now = System.currentTimeMillis()
                when (result.kind) {
                    QuickParser.Kind.EXPENSE, QuickParser.Kind.INCOME -> {
                        val type = if (result.kind == QuickParser.Kind.INCOME) TxType.INCOME else TxType.EXPENSE
                        val amount = requireNotNull(result.amount) { "Nominal kosong" }
                        repo.saveFinance(
                            FinanceTx(
                                type = type.name,
                                amount = amount,
                                category = result.category.ifBlank { FinanceCatalog.defaultCategory(type) },
                                wallet = "Tunai",
                                note = result.title,
                                occurredAt = result.at ?: now
                            )
                        )
                        "${type.label} ${com.notara.app.data.Money.format(amount)} dicatat di Keuangan"
                    }
                    QuickParser.Kind.EVENT -> {
                        val start = result.at ?: now
                        repo.saveEvent(
                            if (result.allDay) Event(
                                title = result.title,
                                startAt = CalendarMath.startOfDay(start),
                                allDay = true,
                                repeat = result.repeat.name
                            ) else Event(
                                title = result.title,
                                startAt = start,
                                endAt = start + 60 * 60_000L,
                                repeat = result.repeat.name,
                                alertMinutes = 15
                            )
                        )
                        "Acara ditambahkan ke Kalender"
                    }
                    QuickParser.Kind.REMINDER -> {
                        repo.saveReminder(
                            Reminder(title = result.title, triggerAt = result.at ?: (now + 60 * 60_000L), repeat = result.repeat.name)
                        )
                        "Pengingat dipasang · " + Fmt.reminderTime(result.at ?: now)
                    }
                    QuickParser.Kind.NOTE -> {
                        val text = result.input.trim()
                        val firstLine = text.lineSequence().firstOrNull().orEmpty()
                        val note = if (text.length <= 80 && !text.contains('\n')) Note(title = text, content = "")
                        else Note(title = firstLine.take(80), content = text)
                        repo.saveNote(note)
                        "Disimpan ke Catatan"
                    }
                }
            }.getOrElse {
                CrashReporter.logError(getApplication(), "Simpan ketik bebas gagal", it)
                "Gagal menyimpan"
            }
            withContext(Dispatchers.Main) { onSaved(message) }
        }
    }
}

// ------------------------------------------------------------ Diri

/** v2.0: bagian "Diri": jurnal, mood, kebiasaan. */
class SelfViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val journal: StateFlow<List<JournalEntry>?> = repo.journal
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_20), null)
    val habits: StateFlow<List<Habit>?> = repo.habits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_20), null)
    val habitChecks: StateFlow<List<HabitCheck>> = repo.habitChecks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_20), emptyList())

    /** 0 = Jurnal, 1 = Kebiasaan. */
    val section = MutableStateFlow(0)

    fun saveJournal(dayKey: Int, mood: Int, text: String) = launchSafe20(repo, "Jurnal gagal disimpan") {
        repo.saveJournal(dayKey, mood, text)
    }

    fun saveHabit(habit: Habit) = launchSafe20(repo, "Kebiasaan gagal disimpan") { repo.saveHabit(habit) }
    fun deleteHabit(habit: Habit) = launchSafe20(repo, "Kebiasaan gagal dihapus") { repo.deleteHabit(habit) }
    fun setHabitDone(habitId: Long, dayKey: Int, done: Boolean) = launchSafe20(repo, "Kebiasaan gagal diperbarui") {
        repo.setHabitDone(habitId, dayKey, done)
    }
}

// ------------------------------------------------------------ Catatan rahasia

/** Satu catatan rahasia yang sudah dibuka (hanya di memori). */
data class OpenSecret(val note: SecretNote, val title: String, val body: String)

/** v2.0: brankas catatan rahasia dengan PIN sendiri. */
class VaultViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val isOpen: StateFlow<Boolean> = SecretVault.open

    private val _setUp = MutableStateFlow(SecretVault.isSetUp(app))
    val setUp: StateFlow<Boolean> = _setUp.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _shortcut = MutableStateFlow(SecretVault.showShortcut(app))
    val shortcut: StateFlow<Boolean> = _shortcut.asStateFlow()

    /** Catatan yang sudah didekripsi; null = brankas tertutup / masih membuka. */
    private val _notes = MutableStateFlow<List<OpenSecret>?>(null)
    val notes: StateFlow<List<OpenSecret>?> = _notes.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repo.secretNotes, SecretVault.open) { list, open -> list to open }.collect { (list, open) ->
                val key = SecretVault.key()
                _notes.value = if (!open || key == null) null else withContext(Dispatchers.Default) {
                    list.map { n ->
                        runCatching { SecretCrypto.decryptContent(key, n.payload) }
                            .map { OpenSecret(n, it.title, it.body) }
                            .getOrElse { OpenSecret(n, "(tidak bisa dibuka)", "") }
                    }
                }
            }
        }
    }

    fun refreshSetUp() {
        _setUp.value = SecretVault.isSetUp(getApplication())
    }

    fun lockedUntil(): Long = SecretVault.lockedUntil(getApplication())

    fun create(pin: String, onDone: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            withContext(Dispatchers.Default) { SecretVault.setUp(getApplication(), pin) }
            _setUp.value = true
            _busy.value = false
            onDone()
        }
    }

    fun unlock(pin: String, onResult: (Boolean) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { runCatching { SecretVault.unlock(getApplication(), pin) }.getOrDefault(false) }
            _busy.value = false
            onResult(ok)
        }
    }

    fun close() = SecretVault.close()

    fun setShortcut(show: Boolean) {
        SecretVault.setShowShortcut(getApplication(), show)
        _shortcut.value = show
    }

    private val saveLock = kotlinx.coroutines.sync.Mutex()
    /** Sesi editor -> id catatan baru (agar simpan otomatis tidak membuat catatan ganda). */
    private val sessionIds = HashMap<Long, Long>()

    /** Simpan dari editor [session]; [id] 0 = catatan baru. */
    fun save(session: Long, id: Long, title: String, body: String) {
        val key = SecretVault.key()?.copyOf() ?: return
        launchSafe20(repo, "Catatan rahasia gagal disimpan") {
            saveLock.lock()
            try {
                val payload = withContext(Dispatchers.Default) { SecretCrypto.encryptContent(key, SecretCrypto.Content(title, body)) }
                val now = System.currentTimeMillis()
                val targetId = if (id != 0L) id else sessionIds[session] ?: 0L
                val existing = repo.allSecrets().firstOrNull { it.id == targetId }
                val newId = repo.saveSecret(existing?.copy(payload = payload, updatedAt = now) ?: SecretNote(payload = payload))
                if (targetId == 0L) sessionIds[session] = newId
            } finally {
                saveLock.unlock()
                key.fill(0)
            }
        }
    }

    /** v2.8: ke sampah brankas (30 hari). Catatan baru yang langsung dikosongkan dihapus saja. */
    fun deleteSession(session: Long, id: Long, keep: Boolean = true) = launchSafe20(repo, "Catatan rahasia gagal dihapus") {
        saveLock.lock()
        try {
            val targetId = if (id != 0L) id else sessionIds[session] ?: return@launchSafe20
            if (keep) repo.setSecretTrashed(targetId, true)
            else repo.allSecrets().firstOrNull { it.id == targetId }?.let { repo.deleteSecret(it) }
        } finally {
            saveLock.unlock()
        }
    }

    fun restore(note: SecretNote) = launchSafe20(repo, "Catatan rahasia gagal dipulihkan") { repo.setSecretTrashed(note.id, false) }

    /** Hapus permanen dari sampah brankas. */
    fun delete(note: SecretNote) = launchSafe20(repo, "Catatan rahasia gagal dihapus") { repo.deleteSecret(note) }

    /** Pindahkan catatan biasa ke brankas (judul & isi saja), lalu catatan aslinya dihapus. */
    fun moveIn(note: Note, onDone: (Boolean) -> Unit) {
        val key = SecretVault.key() ?: return onDone(false)
        viewModelScope.launch(NonCancellable) {
            val ok = runCatching {
                val payload = withContext(Dispatchers.Default) {
                    SecretCrypto.encryptContent(key, SecretCrypto.Content(note.title, note.content))
                }
                repo.saveSecret(SecretNote(payload = payload, createdAt = note.createdAt))
                // Permanen: salinan polosnya tidak boleh tertinggal di Tempat sampah.
                repo.purgeNote(note)
            }.onFailure { CrashReporter.logError(getApplication(), "Pindah ke rahasia gagal", it) }.isSuccess
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    /** Ganti PIN rahasia: semua catatan dienkripsi ulang dengan kunci baru. */
    fun changePin(newPin: String, onDone: (Boolean) -> Unit) {
        val oldKey = SecretVault.key()?.copyOf() ?: return onDone(false)
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch(NonCancellable) {
            val ok = runCatching {
                val current = repo.allSecrets()
                val contents = withContext(Dispatchers.Default) { current.map { it to SecretCrypto.decryptContent(oldKey, it.payload) } }
                val prepared = withContext(Dispatchers.Default) { SecretVault.prepare(newPin) }
                val reencrypted = withContext(Dispatchers.Default) {
                    contents.map { (n, content) -> n.copy(payload = SecretCrypto.encryptContent(prepared.key, content)) }
                }
                // Catatan ditulis ulang dulu; kunci baru baru dipakai setelah semuanya berhasil.
                repo.replaceSecrets(reencrypted)
                SecretVault.commit(getApplication(), prepared)
            }.onFailure { CrashReporter.logError(getApplication(), "Ganti PIN rahasia gagal", it) }.isSuccess
            oldKey.fill(0)
            _busy.value = false
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    /** Lupa PIN rahasia: brankas & semua isinya dihapus. */
    fun reset(onDone: () -> Unit) {
        viewModelScope.launch(NonCancellable) {
            runCatching { repo.wipeSecrets() }
            SecretVault.reset(getApplication())
            _setUp.value = false
            withContext(Dispatchers.Main) { onDone() }
        }
    }
}
