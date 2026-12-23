package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.FocusSession
import com.notara.app.data.StudyMath
import com.notara.app.data.Subject
import com.notara.app.guard.GuardActivity
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.topDivider
import kotlinx.coroutines.delay

/** Timer fokus: batangnya tumbuh satu daun tiap seperempat waktu. */
@Composable
internal fun FocusSection(vm: StudyViewModel) {
    val context = LocalContext.current
    val version by vm.guardVersion.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val end = remember(version) { GuardPrefs.focusEndAt(context) }
    val active = end > now
    // Berdetak tiap detik hanya saat timernya jalan; selain itu cukup tiap menit.
    LaunchedEffect(end, active) {
        while (Motion.infinite) {
            now = System.currentTimeMillis()
            delay(if (end > now) 1_000L else 30_000L)
        }
    }
    Column {
        if (active) RunningFocus(vm, version, end, now, subjects) else FocusSetup(vm, subjects)
        FocusLog(sessions, subjects, now)
    }
}

@Composable
private fun RunningFocus(vm: StudyViewModel, version: Int, end: Long, now: Long, subjects: List<Subject>) {
    val c = Nt.colors
    val context = LocalContext.current
    val serviceOn = rememberGuardServiceEnabled()
    val subject = remember(version, subjects) { GuardPrefs.focusSubjectId(context).let { id -> subjects.firstOrNull { it.id == id } } }
    val strict = remember(version) { GuardPrefs.focusStrict(context) }
    val apps = remember(version) { GuardPrefs.focusApps(context).size }
    val total = remember(version) { GuardPrefs.focusMinutes(context).coerceAtLeast(1) * 60_000L }
    val left = (end - now).coerceAtLeast(0)
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 30.dp, bottom = 26.dp)) {
        Text(subject?.name ?: "Lagi fokus", style = Nt.text.own, fontSize = Nt.size.title, color = c.label)
        Text(
            "%02d.%02d".format(left / 60_000, (left / 1000) % 60), style = Nt.text.number, fontSize = 88.sp, lineHeight = 100.sp,
            fontWeight = FontWeight.Medium, color = c.label, maxLines = 1
        )
        StemProgress(1f - left.toFloat() / total, steps = 4, description = "Sisa ${left / 60_000} menit")
        Text(
            "Selesai pukul ${Fmt.time(end)}" + if (apps > 0) ", $apps aplikasi dikunci" else "",
            fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 12.dp)
        )
    }
    if (apps > 0 && !serviceOn) {
        NtSection(footer = "Tanpa izin ini, aplikasi yang kamu pilih tidak bisa dikunci.") { GuardServiceRow("Untuk mengunci aplikasi selama fokus") }
    }
    NtSection(footer = if (strict) "Mode ketat: berhenti lebih cepat butuh meditasi atau PIN kontrol." else null) {
        NtActionRow(if (strict) "Buka lebih cepat" else "Akhiri fokus", color = c.red, centered = true) {
            if (strict) context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_UNLOCK, GuardActivity.ACTION_STOP_FOCUS))
            else vm.stopFocus()
        }
    }
}

@Composable
private fun FocusSetup(vm: StudyViewModel, subjects: List<Subject>) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val appsList by vm.apps.collectAsStateWithLifecycle()
    val serviceOn = rememberGuardServiceEnabled()
    var minutes by rememberSaveable { mutableIntStateOf(GuardPrefs.defaultFocusMinutes(context)) }
    var subjectId by rememberSaveable { mutableStateOf<Long?>(null) }
    val preset by vm.focusSubject.collectAsStateWithLifecycle()
    LaunchedEffect(preset) { preset?.let { subjectId = it; vm.focusSubject.value = null } }
    var lockApps by rememberSaveable { mutableStateOf(GuardPrefs.defaultFocusLock(context)) }
    var strict by rememberSaveable { mutableStateOf(GuardPrefs.defaultFocusStrict(context)) }
    var chosenApps by remember { mutableStateOf(GuardPrefs.defaultFocusApps(context)) }
    var picking by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$minutes", style = Nt.text.number, fontSize = 88.sp, lineHeight = 96.sp, fontWeight = FontWeight.Medium, color = c.label, maxLines = 1)
            Text("menit, selesai pukul ${Fmt.time(System.currentTimeMillis() + minutes * 60_000L)}", fontSize = Nt.size.callout, color = c.secondaryLabel)
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BarIconButton(Icons.Rounded.Add, "Tambah 5 menit", Modifier.clip(Nt.shape.medium).background(c.fill), enabled = minutes < 240) {
                minutes = (minutes + 5).coerceAtMost(240); haptics.tick()
            }
            BarIconButton(Icons.Rounded.Remove, "Kurangi 5 menit", Modifier.clip(Nt.shape.medium).background(c.fill), enabled = minutes > 5) {
                minutes = (minutes - 5).coerceAtLeast(5); haptics.tick()
            }
        }
    }
    ChipFlow(Modifier.padding(horizontal = Nt.space.page, vertical = 14.dp)) {
        listOf(15, 25, 45, 60, 90).forEach { m -> NtChip("$m", minutes == m, { minutes = m }) }
    }
    NtSection {
        MenuPickerRow(
            title = "Pelajaran", value = subjects.firstOrNull { it.id == subjectId }?.name ?: "Bebas",
            options = listOf<Pair<Long?, String>>(null to "Bebas") + subjects.map { it.id to it.name }, onPick = { subjectId = it }
        )
        SectionDivider()
        NtRow("Kunci aplikasi", subtitle = "Ditutup kalau dibuka selama fokus", trailing = { NtSwitch(lockApps, { lockApps = it }) })
        if (lockApps) {
            SectionDivider()
            NtRow("Aplikasi yang dikunci", value = if (chosenApps.isEmpty()) "Pilih" else "${chosenApps.size} aplikasi", chevron = true) { picking = true }
            SectionDivider()
            NtRow("Mode ketat", subtitle = "Berhenti lebih cepat butuh meditasi atau PIN", trailing = { NtSwitch(strict, { strict = it }) })
        }
    }
    if (lockApps && !serviceOn) {
        NtSection(
            footer = "Notara butuh izin Aksesibilitas untuk menutup aplikasi yang kamu kunci, dan bisa dimatikan lagi dari Pengaturan HP. " +
                "Kalau tombolnya abu-abu, buka Info aplikasi Notara, ketuk titik tiga, lalu Izinkan setelan terbatas."
        ) { GuardServiceRow("Untuk mengunci aplikasi selama fokus") }
    }
    NtFilledButton("Mulai fokus", Modifier.padding(horizontal = Nt.space.page, vertical = 22.dp).fillMaxWidth()) {
        haptics.success()
        GuardPrefs.setDefaultFocusLock(context, lockApps)
        GuardPrefs.setDefaultFocusStrict(context, strict)
        GuardPrefs.setDefaultFocusApps(context, chosenApps)
        vm.startFocus(minutes, subjects.firstOrNull { it.id == subjectId }, if (lockApps) chosenApps else emptySet(), lockApps && strict)
    }
    if (picking) {
        AppPickerSheet(
            title = "Kunci saat fokus", apps = appsList, initial = chosenApps, onLoad = { vm.loadApps() },
            onDismiss = { picking = false }, onDone = { chosenApps = it; picking = false }, footer = "aplikasi pengganggu di atas"
        )
    }
}

@Composable
private fun FocusLog(sessions: List<FocusSession>, subjects: List<Subject>, now: Long) {
    val c = Nt.colors
    val context = LocalContext.current
    val todayStart = CalendarMath.startOfDay(now)
    val today = remember(sessions, todayStart) { StudyMath.focusMinutes(sessions, todayStart, CalendarMath.addDays(todayStart, 1)) }
    val weekStart = remember(todayStart) { StudyMath.weekStart(todayStart) }
    val week = remember(sessions, weekStart) { StudyMath.focusMinutes(sessions, weekStart, CalendarMath.addDays(weekStart, 7)) }
    val streak = remember(sessions, todayStart) { StudyMath.focusStreak(sessions, CalendarMath.dayKey(todayStart)) }
    var target by remember { mutableIntStateOf(GuardPrefs.focusTargetMinutes(context)) }
    PageHeader("Hari ini", detail = "$today dari $target menit")
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
        StemProgress(today / target.toFloat(), description = "$today dari $target menit")
        Text(
            listOfNotNull("$week menit minggu ini", if (streak > 1) "$streak hari beruntun" else null).joinToString(", "),
            fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 10.dp)
        )
    }
    NtSection {
        MenuPickerRow(
            title = "Target sehari", value = "$target menit", options = listOf(15, 30, 45, 60, 90, 120, 180, 240).map { it to "$it menit" },
            onPick = { target = it; GuardPrefs.setFocusTargetMinutes(context, it) }
        )
    }
    val recent = sessions.filter { it.endedAt > 0 }.take(8)
    if (recent.isNotEmpty()) {
        PageHeader("Terakhir")
        recent.forEachIndexed { i, s -> SessionLine(s, subjects.firstOrNull { it.id == s.subjectId }, divider = i > 0) }
    }
}

@Composable
private fun SessionLine(s: FocusSession, subject: Subject?, divider: Boolean) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().then(if (divider) Modifier.topDivider(Nt.space.page) else Modifier).padding(horizontal = Nt.space.page, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(subjectColor(subject)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(subject?.name ?: "Fokus bebas", fontSize = Nt.size.body, color = c.label)
            Text(Fmt.capitalized(Fmt.relativeDay(s.startedAt)) + ", " + Fmt.time(s.startedAt), fontSize = Nt.size.footnote, color = c.secondaryLabel)
        }
        Text(
            if (s.completed) "${s.actualMinutes} menit" else "${s.actualMinutes} dari ${s.plannedMinutes} menit",
            fontSize = Nt.size.callout, color = if (s.completed) c.label else c.secondaryLabel
        )
    }
}
