package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import com.notara.app.data.JournalStats
import com.notara.app.data.CalendarMath
import com.notara.app.data.DaySummary
import com.notara.app.data.Event
import com.notara.app.data.FinanceMath
import com.notara.app.data.HabitMath
import com.notara.app.data.Money
import com.notara.app.data.PlantMath
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import com.notara.app.data.Smart
import com.notara.app.data.ExamMath
import com.notara.app.data.StudyMath
import com.notara.app.data.TodayPart
import com.notara.app.features.Extras
import com.notara.app.finance.FinanceUiPrefs
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.TopBar
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.leaf
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import kotlinx.coroutines.delay

/**
 * Hari ini: sapaan dan ringkasan satu kalimat di atas, lalu bagian-bagian menurut susunan pengguna
 * ([com.notara.app.data.TodayLayout]). Tiap bagian menampilkan yang perlu sekarang; sisanya satu ketukan.
 */
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    bottomPadding: Dp,
    onOpenSettings: () -> Unit,
    onSearch: () -> Unit,
    onOpenEvent: (Event) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenFinance: () -> Unit,
    /** Bagian Diri: 0 jurnal, 1 kebiasaan, 2 jaga diri. */
    onOpenSelf: (Int) -> Unit,
    onOpenStudy: (Int) -> Unit = {},
    journal: JournalViewModel, journalClosed: Boolean = false, onWriteJournal: () -> Unit = {},
    personal: PersonalViewModel,
    onProfile: (ProfilePage) -> Unit = {},
    /** Pengguna versi lama yang belum pernah ditawari perkenalan. */
    offer: Boolean = false, onOffer: () -> Unit = {}, onOfferClose: () -> Unit = {},
    backupCard: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val avatar by personal.avatar.collectAsStateWithLifecycle()
    val smart by personal.view.collectAsStateWithLifecycle()
    val smartOn by personal.settings.collectAsStateWithLifecycle()
    val weekSeen by personal.weekSeen.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val owned by vm.ownedReminderIds.collectAsStateWithLifecycle()
    val todayKey by vm.todayKey.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val extras by Extras.changes(context).collectAsStateWithLifecycle()
    val studyOn = remember(extras) { Extras.study(context) }
    var arranging by rememberSaveable { mutableStateOf(false) }

    // Jam berjalan, untuk "berikutnya", "terlewat", dan pergantian hari.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    OnNewDay { now = System.currentTimeMillis(); vm.refreshDay() }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = System.currentTimeMillis(); vm.refreshDay() } }

    val dayStart = remember(todayKey) { HabitMath.startOfDayKey(todayKey) }
    val items = remember(events, reminders, owned, dayStart, now) {
        val mine = reminders.orEmpty().filter { it.id !in owned }
        val end = CalendarMath.addDays(dayStart, 1)
        val eventReminders = events.mapNotNull { it.reminderId }.toSet()
        dayItems(
            overdue = mine.filter { it.enabled && it.repeatType == RepeatType.NONE && it.triggerAt < dayStart },
            agenda = CalendarViewModel.agenda(events, mine, dayStart, end),
            finished = mine.filter { !it.enabled && it.triggerAt in dayStart until end && it.id !in eventReminders },
            now = now
        )
    }

    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 90 } }
    val barAlpha by androidx.compose.animation.core.animateFloatAsState(if (collapsed) 1f else 0f, Nt.motion.quick(), label = "bar")

    Box(Modifier.fillMaxSize().background(Nt.colors.groupedBackground).imePadding()) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(top = statusTop + 8.dp, bottom = bottomPadding + 24.dp)) {
            item(key = "head") { DayHead(vm, personal, studyOn, dayStart, now, items, loaded = reminders != null, showPlant = TodayPart.PLANT !in layout.hidden, onOpenPlant = { onOpenSelf(2) }) }
            // Paling banyak satu kartu, yang paling penting dulu, supaya rencana hari ini tetap terlihat.
            val week = smart?.let { v -> weekCard(v, now) }?.takeIf { smartOn.weekly && weekSeen != null && it.from != weekSeen }
            val idea = smart?.ideas?.firstOrNull()
            when {
                backupCard != null -> item(key = "backup") { backupCard() }
                offer -> item(key = "offer") {
                    SlimCard(Icons.Rounded.Spa, "Mau Notara lebih pas buat kamu?", "Isi nama, ritme hari, dan kebiasaan. Data dan susunanmu tidak berubah.", "Atur sebentar", onOffer, "Tidak usah", onOfferClose)
                }
                week != null -> item(key = "week") {
                    SlimCard(Icons.Rounded.Insights, Smart.headline(week, StudyMath.dayOfWeek(now) <= 2), "Ringkasan pekanmu sudah siap", "Lihat", { personal.seeWeek(week.from); onProfile(ProfilePage.WEEK) }, "Tutup ringkasan", { personal.seeWeek(week.from) })
                }
                idea != null -> item(key = idea.key) {
                    SlimCard(Icons.Rounded.Lightbulb, idea.text, idea.why, "Ya, atur", { personal.accept(idea, vm::setLayout) }, "Jangan sarankan ini", { personal.refuse(idea) })
                }
            }
            layout.visible.forEach { part ->
                if (part == TodayPart.PLANT || part == TodayPart.STUDY && !studyOn) return@forEach
                item(key = part.name) {
                    Column {
                        when (part) {
                            TodayPart.CAPTURE -> QuickCapture(vm, Modifier.padding(top = 18.dp))
                            TodayPart.AGENDA -> {
                                PageHeader("Rencana", action = "Kalender", onAction = onOpenCalendar)
                                if (items.isNotEmpty()) DayStem(items, now, onDone = vm::completeReminder, onOpenReminder = onOpenReminder, onOpenEvent = onOpenEvent)
                                else if (reminders != null) Text(
                                    "Kosong. Ketuk + kalau ada yang perlu diingat.", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel,
                                    modifier = Modifier.padding(horizontal = Nt.space.page)
                                )
                            }
                            TodayPart.HABITS -> HabitsPart(vm, todayKey) { onOpenSelf(1) }
                            TodayPart.STUDY -> StudyPart(vm, now, dayStart, onOpenStudy)
                            TodayPart.MOOD -> MoodPart(journal, todayKey, journalClosed, onWriteJournal) { onOpenSelf(0) }
                            TodayPart.MONEY -> MoneyPart(vm, dayStart, onOpenFinance)
                            TodayPart.PLANT -> Unit
                        }
                    }
                }
            }
            item(key = "arrange") {
                Row(
                    Modifier.padding(start = 12.dp, top = 28.dp).clip(CircleShape).bounceClick { arranging = true }.padding(horizontal = 8.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, null, tint = Nt.colors.secondaryLabel, modifier = Modifier.size(18.dp))
                    Text("Atur halaman ini", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        TopBar(
            title = "Hari ini", alpha = { barAlpha },
            trailing = {
                BarIconButton(Icons.Rounded.Search, "Cari di semua data", onClick = onSearch)
                BarIconButton(Icons.Rounded.Settings, "Pengaturan", onClick = onOpenSettings)
                Box(Modifier.size(44.dp).clip(CircleShape).bounceClick(pressedScale = 0.9f) { onProfile(ProfilePage.MAIN) }.semantics { contentDescription = "Profil" }, contentAlignment = Alignment.Center) { AvatarView(avatar, 32.dp) }
            }
        )
    }
    if (arranging) TodayLayoutSheet(vm) { arranging = false }
}

/** Kartu ringkasan muncul dari Minggu sore sampai Selasa, untuk pekan yang baru saja lewat. */
private fun weekCard(v: PersonalViewModel.View, now: Long): Smart.Week? {
    val day = StudyMath.dayOfWeek(now)
    val w = when { day == 7 && StudyMath.minuteOfDay(now) >= 17 * 60 -> v.week; day <= 2 -> v.lastWeek; else -> return null }
    return w.takeIf { !it.isEmpty }
}

/** Tanggal, sapaan, dan ringkasan; tanamannya berdiri di garis tanah di kanan. */
@Composable
private fun DayHead(vm: TodayViewModel, personal: PersonalViewModel, studyOn: Boolean, dayStart: Long, now: Long, items: List<DayItem>, loaded: Boolean, showPlant: Boolean, onOpenPlant: () -> Unit) {
    val c = Nt.colors
    val clean by vm.cleanEvents.collectAsStateWithLifecycle()
    val waters by vm.plantWaters.collectAsStateWithLifecycle()
    val garden = remember(clean, waters, dayStart) { PlantMath.garden(clean, now, waters) }
    val plant = garden.plant.takeIf { showPlant && garden.started }
    val summary = remember(items, now) {
        val open = items.filter { it.state == DayItem.State.NEXT || it.state == DayItem.State.LATER }
        val next = open.firstOrNull()?.let { DaySummary.Next(it.title, if (it.allDay) null else Fmt.time(it.at), if (it.allDay) null else ((it.at - now) / 60_000L).toInt()) }
        DaySummary.of(open.size, items.count { it.state == DayItem.State.DONE }, items.count { it.state == DayItem.State.LATE }, next)
    }
    val profile by personal.profile.collectAsStateWithLifecycle()
    val settings by personal.settings.collectAsStateWithLifecycle()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val checks by vm.habitChecks.collectAsStateWithLifecycle()
    val tasks by vm.schoolTasks.collectAsStateWithLifecycle()
    val slots by vm.classSlots.collectAsStateWithLifecycle()
    val line = remember(profile, settings.greeting, items, habits, checks, tasks, slots, studyOn, now) {
        if (!settings.greeting) summary else {
            val key = CalendarMath.dayKey(dayStart)
            val open = items.filter { it.state == DayItem.State.NEXT || it.state == DayItem.State.LATER }
            val active = habits.filter { !it.archived }.map { it.id }.toSet()
            val minute = StudyMath.minuteOfDay(now)
            Smart.line(
                profile,
                Smart.Facts(
                    tasksDue = if (studyOn) tasks.count { !it.done && it.hasDue && it.dueAt < CalendarMath.addDays(dayStart, 1) } else 0,
                    lessons = if (studyOn) StudyMath.slotsOn(slots, StudyMath.dayOfWeek(now)).count { it.endMinute > minute } else 0,
                    plans = open.size, habitsDone = checks.count { it.dayKey == key && it.habitId in active }, habits = active.size, focusMinutes = 0,
                    next = open.firstOrNull()?.let { i ->
                        val left = ((i.at - now) / 60_000L).toInt()
                        i.title.trim().trimEnd('.', '!', '?') + if (i.allDay) ", sepanjang hari" else if (left <= 0) ", sekarang" else if (left < 60) ", $left menit lagi" else ", pukul ${Fmt.time(i.at)}"
                    },
                    late = items.count { it.state == DayItem.State.LATE }
                ), minute / 60, minute % 60
            )
        }
    }
    val hello = Fmt.greeting().let { g -> profile.firstName.let { if (it.isEmpty()) g else "$g, $it" } }
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
        Text(Fmt.capitalized(Fmt.weekdayLong(dayStart)) + ", " + Fmt.dayMonthLong(dayStart), fontSize = Nt.size.callout, fontWeight = FontWeight.Medium, color = c.secondaryLabel, modifier = Modifier.heightIn(min = 40.dp).padding(top = 9.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(bottom = 14.dp)) {
                Text(hello, style = MaterialTheme.typography.displaySmall, color = c.label, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(6.dp))
                // Tinggi dua baris disediakan sejak awal supaya isi di bawahnya tidak melompat saat data termuat.
                Text(if (loaded) line else " ", fontSize = Nt.size.body, color = c.secondaryLabel, minLines = 2, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            if (plant != null) PlantCanvas(
                species = plant.species, growth = plant.growth, stage = plant.stage, wilt = plant.wilt,
                modifier = Modifier.padding(start = 6.dp).size(width = 112.dp, height = 132.dp).clip(Nt.shape.medium).bounceClick(onClick = onOpenPlant), animated = false
            )
        }
        Hairline(color = if (plant != null) c.stem.copy(alpha = 0.6f) else c.separator)
        if (plant != null) Text(
            "${plant.speciesName}, ${plant.stageName.lowercase()}", fontSize = Nt.size.caption, color = c.secondaryLabel, textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp)
        )
    }
}

// ------------------------------------------------------------------ kebiasaan

@Composable
private fun HabitsPart(vm: TodayViewModel, todayKey: Int, onOpen: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val checks by vm.habitChecks.collectAsStateWithLifecycle()
    val active = remember(habits) { habits.filter { !it.archived } }
    val done = remember(checks, todayKey) { checks.filter { it.dayKey == todayKey }.map { it.habitId }.toSet() }
    val count = active.count { it.id in done }
    PageHeader(
        "Kebiasaan", detail = when { active.isEmpty() -> null; count == active.size -> "beres semua"; else -> "$count dari ${active.size}" },
        action = if (active.isEmpty()) "Mulai satu" else "Semua", onAction = onOpen
    )
    if (active.isEmpty()) {
        Text("Minum air, olahraga, baca sepuluh halaman. Satu saja dulu.", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page))
        return
    }
    // Urutannya tetap; kebiasaan tidak berpindah tempat saat dicentang.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp)) {
        active.forEach { h ->
            val on = h.id in done
            Column(
                Modifier.width(78.dp).bounceClick(pressedScale = 0.94f) { if (on) haptics.tap() else haptics.success(); vm.toggleHabit(h.id, !on) }
                    .clearAndSetSemantics {
                        contentDescription = h.name + if (on) ", selesai" else ", belum"
                        role = Role.Checkbox
                        onClick { vm.toggleHabit(h.id, !on); true }
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HabitDot(on, h.iconIndex)
                Spacer(Modifier.height(7.dp))
                Text(
                    h.name, fontSize = Nt.size.caption, lineHeight = Nt.size.caption * 1.25f, color = if (on) c.secondaryLabel else c.label, textAlign = TextAlign.Center,
                    minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

/** Lingkaran kebiasaan. Yang selesai terisi pigmennya dan menumbuhkan sehelai daun. */
@Composable
fun HabitDot(done: Boolean, iconIndex: Int, size: Dp = 52.dp) {
    val c = Nt.colors
    val pigment = habitColor(iconIndex)
    val v by androidx.compose.animation.core.animateFloatAsState(if (done) 1f else 0f, Nt.motion.grow(), label = "habit")
    Box(
        Modifier.size(size + 8.dp).drawBehind {
            val r = size.toPx() / 2
            leaf(center + Offset(r * 0.62f, -r * 0.62f), r * 0.8f * v, -38f, c.leaf)
            drawCircle(c.fill, r)
            drawCircle(pigment, r * v.coerceIn(0f, 1f))
        },
        contentAlignment = Alignment.Center
    ) { Icon(if (done) Icons.Rounded.Check else habitIcon(iconIndex), null, tint = if (done) c.onTint else pigment, modifier = Modifier.size(size * 0.46f)) }
}

// ------------------------------------------------------------------ belajar

@Composable
private fun StudyPart(vm: TodayViewModel, now: Long, dayStart: Long, onOpen: (Int) -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val slots by vm.classSlots.collectAsStateWithLifecycle()
    val tasks by vm.schoolTasks.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val version by vm.guardVersion.collectAsStateWithLifecycle()
    val focusEnd = remember(version, now) { GuardPrefs.focusEndAt(context) }
    val target = remember(version) { GuardPrefs.focusTargetMinutes(context) }
    val minutes = remember(sessions, dayStart) { StudyMath.focusMinutes(sessions, dayStart, CalendarMath.addDays(dayStart, 1)) }
    val week = remember(sessions, dayStart) { StudyMath.weekStart(dayStart).let { StudyMath.focusMinutes(sessions, it, CalendarMath.addDays(it, 7)) } }
    val today = StudyMath.dayOfWeek(now)
    val todaySlots = remember(slots, today) { StudyMath.slotsOn(slots, today) }
    val states = remember(todaySlots, now) { StudyMath.todayStates(todaySlots, StudyMath.minuteOfDay(now)) }
    val due = remember(tasks, now) { StudyMath.forToday(tasks, now) }

    PageHeader("Belajar", action = if (focusEnd > now) "Lihat timer" else "Mulai fokus", onAction = { onOpen(0) })
    Column(Modifier.fillMaxWidth().rowClick { onOpen(0) }.padding(horizontal = Nt.space.page, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$minutes", style = Nt.text.amount, fontSize = Nt.size.display, color = c.label)
            Text(" dari $target menit", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(bottom = 5.dp).weight(1f))
            Text(if (focusEnd > now) "fokus sampai ${Fmt.time(focusEnd)}" else "$week menit pekan ini", fontSize = Nt.size.footnote, color = if (focusEnd > now) c.accent else c.secondaryLabel, modifier = Modifier.padding(bottom = 6.dp))
        }
        Spacer(Modifier.height(8.dp))
        StemProgress(minutes / target.toFloat(), description = "$minutes dari $target menit fokus")
    }
    // Pelajaran: yang sedang berjalan dan berikutnya saja; sisanya di halaman Belajar.
    states.filter { it.second == StudyMath.SlotState.NOW || it.second == StudyMath.SlotState.NEXT }.forEach { (slot, state) ->
        SlotLine(slot, subjects.firstOrNull { it.id == slot.subjectId }, state) { onOpen(1) }
    }
    val exams by vm.exams.collectAsStateWithLifecycle()
    val topics by vm.examTopics.collectAsStateWithLifecycle()
    // Ujian terdekat, dua minggu sebelumnya sampai harinya.
    exams.firstOrNull { it.at >= now && ExamMath.daysLeft(it.at, now) <= 14 }?.let { exam ->
        val mine = remember(topics, tasks, exam.id) { topics.filter { it.examId == exam.id }.mapNotNull { t -> tasks.firstOrNull { it.id == t.taskId } } }
        ExamLine(exam, subjects.firstOrNull { it.id == exam.subjectId }, mine, now, divided = false) { onOpen(StudyTab.EXAMS.id) }
    }
    due.take(3).forEach { t -> TaskLine(t, subjects.firstOrNull { it.id == t.subjectId }, now, onToggle = { haptics.success(); vm.completeTask(t) }) { onOpen(2) } }
    if (due.size > 3) MoreLink("${due.size - 3} tugas lagi", Modifier.padding(start = 12.dp)) { onOpen(2) }
    val cards by vm.cardsDue.collectAsStateWithLifecycle()
    val waiting = remember(cards, now) { cards.count { it <= now } }
    if (waiting > 0) MoreLink("$waiting kartu hafalan menunggu diulang", Modifier.padding(start = 12.dp)) { onOpen(3) }
}

// ------------------------------------------------------------------ mood

@Composable
private fun MoodPart(vm: JournalViewModel, todayKey: Int, closed: Boolean, onWrite: () -> Unit, onOpen: () -> Unit) {
    val c = Nt.colors
    val pages by vm.pages.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val opened = vm.unlocked
    val written = remember(pages, todayKey, opened) { JournalStats.shielded(pages.orEmpty().filter { it.dayKey == todayKey }, opened) }
    val day = remember(written, logs, todayKey) { JournalStats.days(written, logs.filter { it.dayKey == todayKey })[todayKey] }
    // Jurnal yang dikunci tidak memperlihatkan apa pun di sini, hanya pilihan yang baru saja diketuk.
    var just by rememberSaveable(todayKey) { mutableIntStateOf(0) }
    PageHeader("Bagaimana harimu?", action = if (closed || written.isEmpty()) "Tulis curhatan" else "Jurnal", onAction = if (closed || written.isEmpty()) onWrite else onOpen)
    MoodPicker(if (closed) just else day?.mood ?: 0, Modifier.padding(horizontal = 12.dp)) { just = it; vm.logMood(todayKey, it) }
    // Isi curhatan tidak ditampilkan di beranda, karena halaman ini paling sering terlihat orang lain.
    if (closed || written.isEmpty()) return
    Text(
        if (written.size == 1) "1 curhatan hari ini" else "${written.size} curhatan hari ini", fontSize = Nt.size.callout, color = c.secondaryLabel,
        modifier = Modifier.fillMaxWidth().rowClick(onClick = onOpen).padding(horizontal = Nt.space.page, vertical = 10.dp)
    )
}

// ------------------------------------------------------------------ keuangan

@Composable
private fun MoneyPart(vm: TodayViewModel, dayStart: Long, onOpen: () -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    val finance by vm.finance.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val recurring by vm.recurring.collectAsStateWithLifecycle()
    val debts by vm.debts.collectAsStateWithLifecycle()
    val payments by vm.debtPayments.collectAsStateWithLifecycle()
    val ui by FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val hidden = remember(ui) { FinanceUiPrefs.hideAmounts(context) }
    val monthStart = remember(dayStart) { FinanceMath.monthStart(dayStart) }
    val month = remember(finance, monthStart) { FinanceMath.summary(finance, monthStart, FinanceMath.addMonths(monthStart, 1)) }
    val spent = remember(finance, dayStart) { FinanceMath.summary(finance, dayStart, CalendarMath.addDays(dayStart, 1)).expense }
    val budget = remember(finance, budgets, monthStart) { if (budgets.isEmpty()) null else FinanceMath.budgetTotals(FinanceMath.budgetStatus(finance, budgets, monthStart)) }
    val bills = remember(recurring, debts, payments, dayStart) { upcomingBills(recurring, debts, payments, dayStart) }
    fun money(v: Long) = if (hidden) "Rp $AmountMask" else Money.format(v).trueMinus()

    PageHeader("Keuangan", action = "Buka", onAction = onOpen)
    Column(Modifier.fillMaxWidth().rowClick(onClick = onOpen).padding(horizontal = Nt.space.page, vertical = 2.dp)) {
        if (budget != null) {
            val (limit, used) = budget
            val left = limit - used
            Text(if (left >= 0) "Sisa anggaran bulan ini" else "Lewat dari anggaran", fontSize = Nt.size.callout, color = c.secondaryLabel)
            Text(money(kotlin.math.abs(left)), style = Nt.text.amount, fontSize = Nt.size.display, color = if (left >= 0) c.label else c.red)
            Spacer(Modifier.height(8.dp))
            val f = if (limit <= 0) 0f else used.toFloat() / limit
            StemProgress(f, color = if (f >= 1f) c.red else if (f >= 0.8f) c.orange else c.accent, description = "Terpakai ${(f * 100).toInt()} persen")
        } else {
            Text("Keluar bulan ini", fontSize = Nt.size.callout, color = c.secondaryLabel)
            Text(money(month.expense), style = Nt.text.amount, fontSize = Nt.size.display, color = c.label)
        }
        Text("Hari ini ${money(spent)}", style = Nt.text.number, fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 8.dp))
    }
    bills.take(2).forEach { b ->
        NtRow(
            b.title, modifier = Modifier.padding(horizontal = 4.dp), subtitle = b.whenLabel, icon = if (b.isDebt) Icons.Rounded.AccountBalanceWallet else Icons.Rounded.Repeat,
            iconColor = if (b.daysLeft < 0) c.red else if (b.daysLeft <= 2) c.orange else c.secondaryLabel, value = money(b.amount), onClick = onOpen
        )
    }
    if (bills.size > 2) MoreLink("${bills.size - 2} tagihan lagi", Modifier.padding(start = 12.dp), onOpen)
}
