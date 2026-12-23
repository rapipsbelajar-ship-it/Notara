package com.notara.app.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.CleanEvent
import com.notara.app.data.ClassSlot
import com.notara.app.data.Exam
import com.notara.app.data.ExamTopic
import com.notara.app.data.FocusSession
import com.notara.app.data.Grade
import com.notara.app.data.GradePlan
import com.notara.app.data.NotaraRepository
import com.notara.app.data.SchoolTask
import com.notara.app.data.SelfText
import com.notara.app.data.Subject
import com.notara.app.guard.FocusController
import com.notara.app.guard.GuardPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STOP_TIMEOUT_21 = 5_000L

private fun AndroidViewModel.launchSafe21(repo: NotaraRepository, failMessage: String, block: suspend () -> Unit) {
    viewModelScope.launch(NonCancellable) {
        runCatching { block() }.onFailure { error ->
            CrashReporter.logError(getApplication(), failMessage, error)
            repo.messages.tryEmit(failMessage)
        }
    }
}

/** Aplikasi terpasang (untuk dipilih dikunci saat fokus / diblokir). */
data class InstalledApp(val packageName: String, val label: String, val icon: Bitmap?)

/** v2.1: Belajar = timer fokus, jadwal pelajaran, tugas. */
class StudyViewModel(app: Application) : AndroidViewModel(app) {
    val repo = NotaraRepository.get(app)

    private fun <T> state(flow: Flow<T>, initial: T): StateFlow<T> =
        flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_21), initial)

    val subjects: StateFlow<List<Subject>> = state(repo.subjects, emptyList())
    val slots: StateFlow<List<ClassSlot>> = state(repo.classSlots, emptyList())
    val tasks: StateFlow<List<SchoolTask>> = state(repo.schoolTasks, emptyList())
    val sessions: StateFlow<List<FocusSession>> = state(repo.focusSessions, emptyList())

    // v3.2. Null = belum terbaca.
    val grades: StateFlow<List<Grade>?> = state(repo.school.grades, null)
    val gradePlans: StateFlow<Map<Long, GradePlan>> = state(repo.school.plans, emptyMap())
    val exams: StateFlow<List<Exam>?> = state(repo.school.exams, null)
    val examTopics: StateFlow<List<ExamTopic>> = state(repo.school.topics, emptyList())

    fun saveGrade(grade: Grade) = launchSafe21(repo, "Nilai gagal disimpan") { repo.school.saveGrade(grade) }
    fun deleteGrade(id: Long) = launchSafe21(repo, "Nilai gagal dihapus") { repo.school.deleteGrade(id) }
    fun savePlan(plan: GradePlan) = launchSafe21(repo, "Target gagal disimpan") { repo.school.savePlan(plan) }
    fun saveExam(exam: Exam, topics: List<String>) = launchSafe21(repo, "Ujian gagal disimpan") { repo.school.saveExam(exam, topics) }
    fun replanExam(id: Long) = launchSafe21(repo, "Materi gagal disusun ulang") { repo.school.replan(id); repo.messages.tryEmit("Materi yang belum selesai dibagi lagi sampai hari ujian") }
    fun deleteExam(id: Long) = launchSafe21(repo, "Ujian gagal dihapus") { repo.school.deleteExam(id) }

    /** Pelajaran yang langsung terpilih saat timer fokus dibuka dari halaman ujian. */
    val focusSubject = MutableStateFlow<Long?>(null)

    /** Bagian yang dibuka, lihat [StudyTab]. */
    val section = MutableStateFlow(0)

    /** Naik setiap pengaturan penjaga berubah (status fokus). */
    val guardVersion: StateFlow<Int> = GuardPrefs.changes(app)

    fun saveSubject(subject: Subject, onSaved: (Long) -> Unit = {}) {
        viewModelScope.launch(NonCancellable) {
            runCatching { repo.saveSubject(subject) }
                .onSuccess { id -> withContext(Dispatchers.Main) { onSaved(id) } }
                .onFailure {
                    CrashReporter.logError(getApplication(), "Mata pelajaran gagal disimpan", it)
                    repo.messages.tryEmit("Mata pelajaran gagal disimpan")
                }
        }
    }

    fun deleteSubject(subject: Subject) = launchSafe21(repo, "Mata pelajaran gagal dihapus") { repo.deleteSubject(subject) }
    fun saveSlot(slot: ClassSlot) = launchSafe21(repo, "Jam pelajaran gagal disimpan") { repo.saveSlot(slot) }
    fun deleteSlot(slot: ClassSlot) = launchSafe21(repo, "Jam pelajaran gagal dihapus") { repo.deleteSlot(slot) }
    fun saveTask(task: SchoolTask) = launchSafe21(repo, "Tugas gagal disimpan") { repo.saveTask(task) }
    fun setTaskDone(task: SchoolTask, done: Boolean) = launchSafe21(repo, "Tugas gagal diperbarui") { repo.setTaskDone(task.id, done) }
    fun deleteTask(task: SchoolTask) = launchSafe21(repo, "Tugas gagal dihapus") { repo.deleteTask(task) }
    fun deleteSession(session: FocusSession) = launchSafe21(repo, "Riwayat fokus gagal dihapus") { repo.deleteFocusSession(session) }

    fun startFocus(minutes: Int, subject: Subject?, apps: Set<String>, strict: Boolean) =
        launchSafe21(repo, "Timer fokus gagal dimulai") {
            val app = getApplication<Application>()
            GuardPrefs.setDefaultFocusMinutes(app, minutes)
            FocusController.start(app, minutes, subject?.id, subject?.name, apps, strict)
        }

    /** Akhiri fokus tanpa tantangan (hanya bila mode ketat mati). */
    fun stopFocus() = launchSafe21(repo, "Timer fokus gagal dihentikan") {
        FocusController.finish(getApplication(), "STOP", completed = false)
    }

    // ------------------------------------------------------------ Daftar aplikasi

    val apps = MutableStateFlow<List<InstalledApp>?>(null)

    fun loadApps() {
        if (apps.value != null) return
        viewModelScope.launch(Dispatchers.IO) {
            apps.value = installedApps(getApplication())
        }
    }

    companion object {
        /** Aplikasi yang biasanya bikin lupa waktu (disarankan duluan). */
        val DistractingApps = setOf(
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.instagram.android",
            "com.google.android.youtube", "com.facebook.katana", "com.facebook.lite", "com.twitter.android",
            "com.snapchat.android", "com.mobile.legends", "com.dts.freefireth", "com.dts.freefiremax",
            "com.tencent.ig", "com.miHoYo.GenshinImpact", "com.roblox.client", "com.reddit.frontpage",
            "org.telegram.messenger", "com.netflix.mediaclient", "tv.twitch.android.app", "com.discord",
            "com.shopee.id", "com.tokopedia.tkpd", "com.lazada.android", "com.pinterest", "com.vanced.android.youtube"
        )

        fun installedApps(context: android.content.Context): List<InstalledApp> = runCatching {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val list = pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            val iconPx = (40 * context.resources.displayMetrics.density).toInt().coerceAtLeast(24)
            list.map { it.activityInfo.packageName }
                .distinct()
                .filter { it != context.packageName }
                .mapNotNull { pkg ->
                    runCatching {
                        val info = pm.getApplicationInfo(pkg, 0)
                        val icon = runCatching { pm.getApplicationIcon(info).toBitmap(iconPx, iconPx) }.getOrNull()
                        InstalledApp(pkg, pm.getApplicationLabel(info).toString(), icon)
                    }.getOrNull()
                }
                .sortedWith(compareBy({ it.packageName !in DistractingApps }, { it.label.lowercase() }))
        }.getOrDefault(emptyList())
    }
}

/** v2.1: Diri › Jaga diri (hari bersih, lagi kepengen, pemblokir). */
class GuardViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    val plantWaters: StateFlow<List<Long>> =
        repo.plantWaters.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_21), emptyList())
    val cleanEvents: StateFlow<List<CleanEvent>> =
        repo.cleanEvents.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_21), emptyList())
    val reasons: StateFlow<SelfText?> =
        repo.selfText(SelfText.CLEAN_REASONS).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_21), null)
    val guardVersion: StateFlow<Int> = GuardPrefs.changes(app)
    val apps = MutableStateFlow<List<InstalledApp>?>(null)

    fun start() = launchSafe21(repo, "Hari bersih gagal dimulai") { repo.addCleanEvent(CleanEvent.START) }
    fun reset() = launchSafe21(repo, "Hari bersih gagal diulang") { repo.addCleanEvent(CleanEvent.RESET) }
    fun urge(note: String) = launchSafe21(repo, "Catatan gagal disimpan") { repo.addCleanEvent(CleanEvent.URGE, note) }
    fun undo(event: CleanEvent) = launchSafe21(repo, "Gagal dibatalkan") { repo.deleteCleanEvent(event) }
    fun saveReasons(text: String) = launchSafe21(repo, "Alasan gagal disimpan") { repo.saveSelfText(SelfText.CLEAN_REASONS, text) }

    /** Mulai hitung dari tanggal [at] (mis. sudah bersih sejak beberapa hari lalu). */
    fun startAt(at: Long) = launchSafe21(repo, "Hari bersih gagal dimulai") { repo.addCleanEvent(CleanEvent.START, at = at) }

    fun loadApps() {
        if (apps.value != null) return
        viewModelScope.launch(Dispatchers.IO) { apps.value = StudyViewModel.installedApps(getApplication()) }
    }

    fun setControlPin(pin: String, onDone: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.Default) { GuardPrefs.setControlPin(getApplication(), pin) }
            onDone()
        }
    }
}
