package com.notara.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.Avatar
import com.notara.app.data.CalendarMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.FocusSession
import com.notara.app.data.Habit
import com.notara.app.data.HabitCheck
import com.notara.app.data.Memory
import com.notara.app.data.NotaraRepository
import com.notara.app.data.PersonalKeys
import com.notara.app.data.Preferences
import com.notara.app.data.Profile
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import com.notara.app.data.SchoolTask
import com.notara.app.data.SetupPlan
import com.notara.app.data.Smart
import com.notara.app.data.SmartSettings
import com.notara.app.data.StarterHabit
import com.notara.app.data.StudyMath
import com.notara.app.data.TodayPart
import com.notara.app.features.Extras
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Kunci ingatan. */
object MemoryKeys {
    const val STUDY = "jam.belajar"
    fun habit(id: Long) = "jam.kebiasaan:$id"
}

/** v3.0: profil, perkenalan, dan saran yang dihitung di HP. */
@OptIn(FlowPreview::class)
class PersonalViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)
    private val book = repo.book
    private val prefs = Preferences(app)

    private fun <T> state(flow: Flow<T>, initial: T): StateFlow<T> = flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    private val values = book.personal.distinctUntilChanged()
    val profile: StateFlow<Profile> = state(values.map { Profile.decode(it[PersonalKeys.PROFILE]) }.distinctUntilChanged(), Profile())
    val avatar: StateFlow<Avatar> = state(values.map { Avatar.decode(it[PersonalKeys.AVATAR]) }.distinctUntilChanged(), Avatar.Plant(0))
    val settings: StateFlow<SmartSettings> = state(values.map { SmartSettings.decode(it[PersonalKeys.SMART]) }.distinctUntilChanged(), SmartSettings())

    /** null = belum terbaca, jadi kartunya belum boleh muncul. */
    val weekSeen: StateFlow<Long?> = state(values.map { it[PersonalKeys.WEEK_SEEN]?.toLongOrNull() ?: 0L }.distinctUntilChanged(), null)
    fun seeWeek(from: Long) = safe("Pilihan gagal disimpan") { book.put(PersonalKeys.WEEK_SEEN, "$from") }

    private class Own(val profile: Profile, val settings: SmartSettings, val refused: Map<String, Long>, val memories: Map<String, Memory>)
    private class Work(val habits: List<Habit>, val checks: List<HabitCheck>, val sessions: List<FocusSession>, val tasks: List<SchoolTask>, val finance: List<FinanceTx>)

    private class Input(val own: Own, val work: Work, val reminders: List<Reminder>, val usage: List<com.notara.app.data.UsageStat>)

    /** Semua yang dihitung sekali jalan di thread latar; null = belum selesai dihitung. */
    class View(
        val trends: List<Smart.HabitTrend>, val study: Smart.Usual?, val ideas: List<Smart.Idea>, val week: Smart.Week, val lastWeek: Smart.Week,
        /** Yang tampil di halaman ingatan. */
        val facts: List<Fact>
    )
    class Fact(val key: String, val title: String, val usual: Smart.Usual?, val memory: Memory?)

    private val own: Flow<Own> = combine(values, book.memories) { v, m ->
        Own(Profile.decode(v[PersonalKeys.PROFILE]), SmartSettings.decode(v[PersonalKeys.SMART]), refused(v[PersonalKeys.REFUSED]), m)
    }
    private val work: Flow<Work> = combine(repo.habits, repo.habitChecks, repo.focusSessions, repo.schoolTasks, repo.finance) { h, c, s, t, f -> Work(h, c, s, t, f) }

    /** Dihitung ulang paling cepat 300 ms setelah data terakhir berubah, dan hanya selama ada layar yang memakainya. */
    val view: StateFlow<View?> = state(
        combine(own, work, repo.reminders, book.usage) { o, w, r, u -> Input(o, w, r, u) }.debounce(300).map { compute(it.own, it.work, it.reminders, it.usage) }.flowOn(Dispatchers.Default), null
    )

    private fun compute(o: Own, w: Work, reminders: List<Reminder>, usage: List<com.notara.app.data.UsageStat>, now: Long = System.currentTimeMillis()): View {
        val s = o.settings
        val active = w.habits.filter { !it.archived }
        val byHabit = w.checks.groupBy { it.habitId }
        val trends = active.map { h -> Smart.habitTrend(h, byHabit[h.id].orEmpty(), now, if (s.learn) s.since else now, o.memories[MemoryKeys.habit(h.id)]) }
        val starts = w.sessions.filter { it.actualMinutes >= 5 }.map { it.startedAt }
        val study = if (!s.learn) null else Smart.recall(o.memories[MemoryKeys.STUDY], starts, now, s.since)
        val studyOn = Extras.study(getApplication())
        val ideas = if (!s.learn || !s.ideas) emptyList()
        else Smart.ideas(o.profile, trends, reminders, study, studyOn, prefs.todayLayout, prefs.todayArrangedAt, usage, o.refused, now)
        val start = StudyMath.weekStart(now)
        val money = if (s.spending) w.finance else null
        fun week(at: Long, until: Long) = Smart.week(at, until, w.sessions, w.tasks, w.habits, w.checks, money)
        val facts = buildList {
            if (starts.isNotEmpty() || MemoryKeys.STUDY in o.memories) add(Fact(MemoryKeys.STUDY, "Mulai belajar", study, o.memories[MemoryKeys.STUDY]))
            trends.forEach { t -> val k = MemoryKeys.habit(t.habit.id); if (byHabit[t.habit.id] != null || k in o.memories) add(Fact(k, t.habit.name, t.usual, o.memories[k])) }
        }
        return View(trends, study, ideas, week(start, now), week(CalendarMath.addDays(start, -7), start), facts)
    }

    private fun safe(fail: String, block: suspend () -> Unit) = viewModelScope.launch(NonCancellable) {
        runCatching { block() }.onFailure { CrashReporter.logError(getApplication(), fail, it); repo.messages.tryEmit(fail) }
    }

    fun saveProfile(p: Profile) = safe("Profil gagal disimpan") { book.put(PersonalKeys.PROFILE, p.encode()) }
    fun changeProfile(change: (Profile) -> Profile) = safe("Profil gagal disimpan") {
        book.put(PersonalKeys.PROFILE, change(Profile.decode(book.value(PersonalKeys.PROFILE))).encode())
    }
    fun setAvatar(a: Avatar) = safe("Gambar profil gagal disimpan") { book.put(PersonalKeys.AVATAR, Avatar.encode(a)) }

    /** Foto dari galeri dipotong persegi di tengah dan dikecilkan ke 256 piksel, lalu disimpan di database terenkripsi. */
    fun setPhoto(uri: Uri) = safe("Foto profil gagal dibuka") {
        val text = withContext(Dispatchers.IO) { smallSquare(uri) }
        book.put(PersonalKeys.AVATAR, Avatar.encode(Avatar.Photo(text)))
    }

    private fun smallSquare(uri: Uri): String {
        val app = getApplication<Application>()
        val temp = com.notara.app.media.AttachmentStore.copyToInternal(app, uri)
        val saved = try { com.notara.app.media.AttachmentStore.decodeUpright(temp, 512) } finally { temp.delete() }
        val side = minOf(saved.width, saved.height)
        val square = Bitmap.createBitmap(saved, (saved.width - side) / 2, (saved.height - side) / 2, side, side)
        val small = Bitmap.createScaledBitmap(square, 256, 256, true)
        val out = ByteArrayOutputStream()
        small.compress(Bitmap.CompressFormat.JPEG, 86, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun setSettings(change: (SmartSettings) -> SmartSettings) = safe("Pilihan gagal disimpan") {
        book.put(PersonalKeys.SMART, change(SmartSettings.decode(book.value(PersonalKeys.SMART))).encode())
    }

    // ------------------------------------------------------------ saran

    private fun refused(text: String?): Map<String, Long> =
        text.orEmpty().lineSequence().filter { '@' in it }.associate { it.substringBeforeLast('@') to (it.substringAfterLast('@').toLongOrNull() ?: 0L) }

    fun refuse(idea: Smart.Idea) = safe("Pilihan gagal disimpan") {
        val now = System.currentTimeMillis()
        val next = refused(book.value(PersonalKeys.REFUSED)).filterValues { now - it < 60 * 86_400_000L } + (idea.key to now)
        book.put(PersonalKeys.REFUSED, next.entries.joinToString("\n") { "${it.key}@${it.value}" })
    }

    /** Jalankan saran yang disetujui. Hanya dipanggil dari tombolnya. */
    fun accept(idea: Smart.Idea, onLayout: (com.notara.app.data.TodayLayout) -> Unit = {}) = safe("Saran gagal dijalankan") {
        suspend fun daily(title: String, minute: Int) {
            val now = System.currentTimeMillis()
            val at = CalendarMath.startOfDay(now) + minute * 60_000L
            repo.saveReminder(Reminder(title = title, triggerAt = if (at > now) at else CalendarMath.addDays(at, 1), repeat = RepeatType.DAILY.name))
        }
        when (idea) {
            is Smart.Idea.MoveHabit -> { repo.saveHabit(idea.habit.copy(remindMinutes = idea.to)); repo.messages.tryEmit("${idea.habit.name} diingatkan ${StudyMath.clock(idea.to)}") }
            is Smart.Idea.AddHabitReminder -> { repo.saveHabit(idea.habit.copy(remindMinutes = idea.at)); repo.messages.tryEmit("${idea.habit.name} diingatkan ${StudyMath.clock(idea.at)}") }
            is Smart.Idea.StudyReminder -> { daily("Waktunya belajar", idea.at); repo.messages.tryEmit("Pengingat belajar dipasang ${StudyMath.clock(idea.at)}") }
            is Smart.Idea.SleepReminder -> { daily("Siap-siap tidur", idea.at); repo.messages.tryEmit("Pengingat tidur dipasang ${StudyMath.clock(idea.at)}") }
            is Smart.Idea.RaisePart -> withContext(Dispatchers.Main) {
                val l = prefs.todayLayout
                val from = l.movable.indexOf(idea.part)
                val to = l.movable.indexOfFirst { it != TodayPart.CAPTURE && it !in l.hidden }
                if (from > 0 && to >= 0) onLayout(l.move(from, to))
            }
        }
    }

    // ------------------------------------------------------------ ingatan

    fun correct(key: String, minute: Int) = safe("Ingatan gagal disimpan") { book.putMemory(old(key).copy(value = "$minute", source = Memory.USER, enabled = true)) }
    fun enable(key: String, on: Boolean) = safe("Ingatan gagal disimpan") { book.putMemory(old(key).copy(enabled = on)) }
    /** Lupakan satu hal: koreksinya dibuang dan hitungannya mulai lagi dari sekarang. */
    fun forget(key: String) = safe("Ingatan gagal dihapus") { book.putMemory(Memory(key, since = System.currentTimeMillis())) }
    fun forgetAll() = safe("Ingatan gagal dihapus") { book.forgetAll() }
    private suspend fun old(key: String): Memory = book.memories.first()[key] ?: Memory(key)

    fun used(kind: String) { viewModelScope.launch { runCatching { book.countUse(kind) } } }

    // ------------------------------------------------------------ perkenalan

    /** Jalankan yang tertulis di ringkasan: profil, susunan, dan kebiasaan baru. Tidak ada data lama yang diubah. */
    fun finishSetup(p: Profile, plan: SetupPlan, reorder: Boolean, onLayout: (com.notara.app.data.TodayLayout) -> Unit, onDone: () -> Unit) = viewModelScope.launch(NonCancellable) {
        runCatching {
            book.put(PersonalKeys.PROFILE, p.encode())
            val current = prefs.todayLayout
            onLayout(if (reorder) plan.layout else current.copy(hidden = plan.layout.hidden))
            Extras.setStudy(getApplication(), plan.study)
            val existing = repo.habits.first().map { it.name.trim().lowercase() }.toSet()
            plan.habits.forEach { (h, minute) ->
                if (h.label.lowercase() !in existing) repo.saveHabit(Habit(name = h.label, iconIndex = h.icon, remindMinutes = minute ?: Habit.NO_REMINDER))
            }
        }.onFailure { CrashReporter.logError(getApplication(), "Perkenalan gagal disimpan", it); repo.messages.tryEmit("Sebagian pilihan gagal disimpan") }
        onDone()
    }

    /** Kebiasaan yang sudah ada, supaya tidak ditawarkan dua kali. */
    val habitNames: StateFlow<Set<String>> = state(repo.habits.map { l -> l.map { it.name.trim().lowercase() }.toSet() }.onStart { emit(emptySet()) }, emptySet())

    // ------------------------------------------------------------ angka di profil

    class Totals(val notes: Int, val tasksDone: Int, val focusMinutes: Int, val habitChecks: Int, val firstAt: Long)

    val totals: StateFlow<Totals?> = state(
        combine(repo.notes, repo.schoolTasks, repo.focusSessions, repo.habitChecks) { n, t, s, c ->
            Totals(n.size, t.count { it.done }, s.sumOf { it.actualMinutes }, c.size, listOfNotNull(n.minOfOrNull { it.createdAt }, c.minOfOrNull { it.createdAt }).minOrNull() ?: 0L)
        }.flowOn(Dispatchers.Default), null
    )
}

/** Gambar profil yang disimpan sebagai teks. */
internal fun Avatar.Photo.bitmap(): Bitmap? = runCatching { Base64.decode(base64, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()
