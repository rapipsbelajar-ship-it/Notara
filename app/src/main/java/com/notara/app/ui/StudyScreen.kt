package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.ClassSlot
import com.notara.app.data.FocusSession
import com.notara.app.data.SchoolTask
import com.notara.app.data.StudyMath
import com.notara.app.data.Subject
import com.notara.app.guard.GuardActivity
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.ColorDotChoice
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionFooter
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.TimeWheels
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.groupedCell
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay
import java.util.Calendar

/** Warna mata pelajaran (pakai warna acara kalender). */
@Composable
fun subjectColor(subject: Subject?) = if (subject == null) Nt.colors.gray else eventColor(subject.colorIndex)

/**
 * v2.1: Belajar = timer fokus (dengan mode fokus ketat), jadwal pelajaran mingguan,
 * dan tugas per mata pelajaran. Dibuka dari Hari ini (menutupi tab).
 */
@Composable
fun StudyScreen(vm: StudyViewModel, bottomPadding: Dp, onClose: () -> Unit) {
    val c = Nt.colors
    val section by vm.section.collectAsStateWithLifecycle()
    var newTask by remember { mutableIntStateOf(0) }
    BackHandler { onClose() }
    LargeTitleScreen(
        title = "Belajar",
        plant = SectionPlant.SCHEDULE,
        subtitle = listOf("Timer fokus", "Jadwal pelajaran", "Tugas")[section.coerceIn(0, 2)],
        modifier = Modifier.imePadding(),
        bottomPadding = bottomPadding + 24.dp,
        leading = {
            Row(
                Modifier.clip(Nt.shape.small).bounceClick { onClose() }.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = c.accent, modifier = Modifier.size(32.dp))
                Text("Kembali", color = c.accent, fontSize = Nt.size.body)
            }
        },
        trailing = {
            if (section == 2) BarIconButton(Icons.Filled.Add, "Tugas baru") { newTask++ }
        }
    ) {
        item(key = "segment") {
            NtSegmented(
                options = listOf("Fokus", "Jadwal", "Tugas"),
                selected = section,
                onSelect = { vm.section.value = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        when (section) {
            0 -> item(key = "focus") { FocusSection(vm) }
            1 -> item(key = "schedule") { ScheduleSection(vm) }
            else -> tasksItems(vm, newTask)
        }
    }
}

// ================================================================== Fokus

@Composable
private fun FocusSection(vm: StudyViewModel) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val version by vm.guardVersion.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val appsList by vm.apps.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val end = remember(version, now) { GuardPrefs.focusEndAt(context) }
    val active = end > now
    val serviceOn = rememberGuardServiceEnabled()

    if (active) {
        val subjectId = remember(version) { GuardPrefs.focusSubjectId(context) }
        val subject = subjects.firstOrNull { it.id == subjectId }
        val strict = remember(version) { GuardPrefs.focusStrict(context) }
        val apps = remember(version) { GuardPrefs.focusApps(context).size }
        val total = remember(version) { GuardPrefs.focusMinutes(context).coerceAtLeast(1) * 60_000L }
        val left = (end - now).coerceAtLeast(0)
        NtSection {
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(subject?.name ?: "Lagi fokus", fontSize = Nt.size.body, color = subjectColor(subject), fontWeight = FontWeight.SemiBold)
                Text(
                    "%02d:%02d".format(left / 60_000, (left / 1000) % 60),
                    fontSize = 72.sp, fontWeight = FontWeight.Bold, color = c.label
                )
                Box(Modifier.padding(horizontal = 40.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(c.fill)) {
                    Box(
                        Modifier.fillMaxWidth((1f - left.toFloat() / total).coerceIn(0f, 1f)).height(6.dp)
                            .clip(CircleShape).background(subjectColor(subject))
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Selesai pukul ${Fmt.time(end)}" + if (apps > 0) " · $apps aplikasi dikunci" else "",
                    fontSize = Nt.size.small, color = c.secondaryLabel
                )
            }
        }
        if (apps > 0 && !serviceOn) {
            NtSection(footer = "Tanpa izin ini, aplikasi yang kamu pilih tidak bisa dikunci.") {
                GuardServiceRow("Untuk mengunci aplikasi selama fokus")
            }
        }
        NtSection(footer = if (strict) "Mode ketat: berhenti lebih cepat butuh push up atau PIN kontrol." else null) {
            if (strict) {
                NtActionRow("Buka lebih cepat", color = c.red, centered = true) {
                    context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_UNLOCK, GuardActivity.ACTION_STOP_FOCUS))
                }
            } else {
                NtActionRow("Akhiri fokus", color = c.red, centered = true) { vm.stopFocus() }
            }
        }
    } else {
        var minutes by rememberSaveable { mutableIntStateOf(GuardPrefs.defaultFocusMinutes(context)) }
        var subjectId by rememberSaveable { mutableStateOf<Long?>(null) }
        var lockApps by rememberSaveable { mutableStateOf(GuardPrefs.defaultFocusLock(context)) }
        var strict by rememberSaveable { mutableStateOf(GuardPrefs.defaultFocusStrict(context)) }
        var chosenApps by remember { mutableStateOf(GuardPrefs.defaultFocusApps(context)) }
        var picking by remember { mutableStateOf(false) }
        NtSection {
            Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(Icons.Filled.Remove) { minutes = (minutes - 5).coerceAtLeast(5); haptics.tick() }
                    Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$minutes", fontSize = 64.sp, fontWeight = FontWeight.Bold, color = c.label)
                        Text("menit", fontSize = Nt.size.callout, color = c.secondaryLabel)
                    }
                    RoundIcon(Icons.Filled.Add) { minutes = (minutes + 5).coerceAtMost(240); haptics.tick() }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 25, 45, 60, 90).forEach { m -> NtChip("$m mnt", minutes == m, { minutes = m }) }
                }
            }
        }
        NtSection {
            MenuPickerRow(
                title = "Pelajaran",
                value = subjects.firstOrNull { it.id == subjectId }?.name ?: "Bebas",
                options = listOf<Pair<Long?, String>>(null to "Bebas") + subjects.map { it.id to it.name },
                onPick = { subjectId = it },
                icon = Icons.AutoMirrored.Filled.MenuBook,
                iconColor = c.indigo
            )
            SectionDivider(56.dp)
            NtRow("Kunci aplikasi", subtitle = "Ditutup bila dibuka selama fokus", icon = Icons.Filled.Lock, iconColor = c.red, trailing = {
                NtSwitch(lockApps, { lockApps = it })
            })
            if (lockApps) {
                SectionDivider(56.dp)
                NtRow(
                    "Aplikasi yang dikunci",
                    icon = Icons.Filled.Apps, iconColor = c.orange,
                    value = if (chosenApps.isEmpty()) "Pilih" else "${chosenApps.size} aplikasi",
                    chevron = true
                ) { picking = true }
                SectionDivider(56.dp)
                NtRow("Mode ketat", subtitle = "Berhenti lebih cepat butuh push up atau PIN", icon = Icons.Filled.Timer, iconColor = c.purple, trailing = {
                    NtSwitch(strict, { strict = it })
                })
            }
        }
        if (lockApps && !serviceOn) {
            NtSection(footer = "Notara butuh izin Aksesibilitas untuk menutup aplikasi yang kamu kunci. Izin ini bisa kamu matikan lagi kapan saja dari Pengaturan HP. Bila tombolnya abu-abu, buka Info aplikasi Notara › titik tiga › Izinkan setelan terbatas.") {
                GuardServiceRow("Untuk mengunci aplikasi selama fokus")
            }
        }
        NtFilledButton(
            "Mulai fokus",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp).fillMaxWidth()
        ) {
            haptics.success()
            GuardPrefs.setDefaultFocusLock(context, lockApps)
            GuardPrefs.setDefaultFocusStrict(context, strict)
            GuardPrefs.setDefaultFocusApps(context, chosenApps)
            vm.startFocus(minutes, subjects.firstOrNull { it.id == subjectId }, if (lockApps) chosenApps else emptySet(), lockApps && strict)
        }
        if (picking) {
            AppPickerSheet(
                title = "Kunci saat fokus",
                apps = appsList,
                initial = chosenApps,
                onLoad = { vm.loadApps() },
                onDismiss = { picking = false },
                onDone = { chosenApps = it; picking = false },
                footer = "aplikasi pengganggu di atas"
            )
        }
    }

    // ---------------- Statistik & riwayat
    val todayStart = CalendarMath.startOfDay(now)
    val todayMin = remember(sessions, todayStart) { StudyMath.focusMinutes(sessions, todayStart, CalendarMath.addDays(todayStart, 1)) }
    val weekStart = remember(todayStart) { StudyMath.weekStart(todayStart) }
    val weekMin = remember(sessions, weekStart) { StudyMath.focusMinutes(sessions, weekStart, CalendarMath.addDays(weekStart, 7)) }
    val streak = remember(sessions, todayStart) { StudyMath.focusStreak(sessions, CalendarMath.dayKey(todayStart)) }
    NtSection(header = "Catatan fokus") {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("$todayMin", "mnt hari ini")
            Stat("$weekMin", "mnt minggu ini")
            Stat("$streak", "hari beruntun")
        }
    }
    val recent = sessions.filter { it.endedAt > 0 }.take(8)
    if (recent.isNotEmpty()) {
        NtSection(header = "Terakhir") {
            recent.forEachIndexed { i, s ->
                if (i > 0) SectionDivider(16.dp)
                SessionLine(s, subjects.firstOrNull { it.id == s.subjectId })
            }
        }
    }
}

@Composable
private fun SessionLine(s: FocusSession, subject: Subject?) {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(subjectColor(subject)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(subject?.name ?: "Fokus bebas", fontSize = Nt.size.body, color = c.label)
            Text(Fmt.capitalized(Fmt.relativeDay(s.startedAt)) + " · " + Fmt.time(s.startedAt), fontSize = Nt.size.footnote, color = c.secondaryLabel)
        }
        Text(
            if (s.completed) "${s.actualMinutes} mnt ✓" else "${s.actualMinutes}/${s.plannedMinutes} mnt",
            fontSize = Nt.size.callout, color = if (s.completed) c.green else c.secondaryLabel
        )
    }
}

@Composable
private fun Stat(value: String, label: String) {
    val c = Nt.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = Nt.size.display, fontWeight = FontWeight.Bold, color = c.label)
        Text(label, fontSize = Nt.size.caption, color = c.secondaryLabel)
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val c = Nt.colors
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(c.fill).bounceClick(pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = c.accent, modifier = Modifier.size(26.dp)) }
}

// ================================================================== Jadwal

@Composable
private fun ScheduleSection(vm: StudyViewModel) {
    val c = Nt.colors
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val slots by vm.slots.collectAsStateWithLifecycle()
    val today = remember { StudyMath.dayOfWeek(System.currentTimeMillis()) }
    var day by rememberSaveable { mutableIntStateOf(today) }
    var editing by remember { mutableStateOf<ClassSlot?>(null) }
    var creating by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    val daySlots = remember(slots, day) { StudyMath.slotsOn(slots, day) }
    val nowMinute = StudyMath.minuteOfDay(System.currentTimeMillis())

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudyMath.DayShort.forEachIndexed { i, name ->
            val d = i + 1
            val count = slots.count { it.dayOfWeek == d }
            NtChip(if (count > 0) "$name · $count" else name, day == d, { day = d })
        }
    }
    if (subjects.isEmpty()) {
        NtSection(footer = "Mulai dengan menambah mata pelajaranmu, lalu isi jam pelajarannya per hari.") {
            NtRow("Tambah mata pelajaran", icon = Icons.Filled.School, iconColor = c.indigo, chevron = true) { managing = true }
        }
    } else {
        NtSection(header = StudyMath.DayNames[day - 1] + if (day == today) " (hari ini)" else "") {
            if (daySlots.isEmpty()) {
                NtRow("Belum ada jam pelajaran", subtitle = "Libur? Atau tambah di bawah", icon = Icons.Filled.Today, iconColor = c.gray)
            }
            val states = if (day == today) StudyMath.todayStates(daySlots, nowMinute).toMap() else emptyMap()
            daySlots.forEachIndexed { i, s ->
                if (i > 0) SectionDivider(16.dp)
                SlotLine(s, subjects.firstOrNull { it.id == s.subjectId }, states[s]) { editing = s }
            }
        }
        NtSection {
            NtRow("Tambah jam pelajaran", icon = Icons.Filled.Add, iconColor = c.green) { creating = true }
            SectionDivider(56.dp)
            NtRow("Mata pelajaran", value = "${subjects.size}", icon = Icons.Filled.School, iconColor = c.indigo, chevron = true) { managing = true }
        }
    }
    if (creating || editing != null) {
        SlotEditorSheet(
            initial = editing,
            defaultDay = day,
            subjects = subjects,
            allSlots = slots,
            onAddSubject = { name, done -> vm.saveSubject(Subject(name = name, colorIndex = subjects.size % EventColorNames.size), done) },
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveSlot(it); creating = false; editing = null; day = it.dayOfWeek },
            onDelete = { vm.deleteSlot(it); editing = null }
        )
    }
    if (managing) {
        SubjectsSheet(vm, subjects, onDismiss = { managing = false })
    }
}

@Composable
fun SlotLine(slot: ClassSlot, subject: Subject?, state: StudyMath.SlotState?, onClick: (() -> Unit)?) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f, enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(56.dp)) {
            Text(StudyMath.clock(slot.startMinute), fontSize = Nt.size.callout, color = if (state == StudyMath.SlotState.DONE) c.tertiaryLabel else c.label, fontWeight = FontWeight.Medium)
            Text(StudyMath.clock(slot.endMinute), fontSize = Nt.size.footnote, color = c.secondaryLabel)
        }
        Box(Modifier.width(4.dp).height(36.dp).clip(CircleShape).background(subjectColor(subject)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                subject?.name ?: "Pelajaran", fontSize = Nt.size.body,
                color = if (state == StudyMath.SlotState.DONE) c.secondaryLabel else c.label,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val sub = listOf(slot.room, subject?.teacher.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1)
        }
        when (state) {
            StudyMath.SlotState.NOW -> Pill("Sekarang", c.green)
            StudyMath.SlotState.NEXT -> Pill("Berikutnya", c.accent)
            else -> {}
        }
    }
}

@Composable
private fun Pill(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text, fontSize = Nt.size.caption, fontWeight = FontWeight.SemiBold, color = color,
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.15f)).padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

private fun minuteMillis(minute: Int): Long = CalendarMath.startOfDay(System.currentTimeMillis()) + minute * 60_000L
private fun millisMinute(millis: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotEditorSheet(
    initial: ClassSlot?,
    defaultDay: Int,
    subjects: List<Subject>,
    allSlots: List<ClassSlot>,
    onAddSubject: (String, (Long) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ClassSlot) -> Unit,
    onDelete: (ClassSlot) -> Unit
) {
    val c = Nt.colors
    val lastEnd = remember { StudyMath.slotsOn(allSlots, defaultDay).lastOrNull()?.endMinute }
    var subjectId by rememberSaveable { mutableStateOf(initial?.subjectId ?: subjects.firstOrNull()?.id) }
    var day by rememberSaveable { mutableIntStateOf(initial?.dayOfWeek ?: defaultDay) }
    var start by rememberSaveable { mutableIntStateOf(initial?.startMinute ?: (lastEnd ?: 7 * 60)) }
    var end by rememberSaveable { mutableIntStateOf(initial?.endMinute ?: ((lastEnd ?: 7 * 60) + 90)) }
    var room by rememberSaveable { mutableStateOf(initial?.room ?: "") }
    var editTime by remember { mutableIntStateOf(0) } // 0 tutup, 1 mulai, 2 selesai
    var newSubject by remember { mutableStateOf(false) }
    val draft = ClassSlot(id = initial?.id ?: 0, subjectId = subjectId ?: 0, dayOfWeek = day, startMinute = start, endMinute = end, room = room.trim())
    val valid = subjectId != null && StudyMath.validSlot(start, end)
    val clash = remember(allSlots, day, start, end) { StudyMath.clashes(allSlots, draft) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
                SheetHeader(
                    title = if (initial == null) "Jam Pelajaran" else "Ubah Jam",
                    confirmText = if (initial == null) "Tambah" else "Simpan",
                    confirmEnabled = valid,
                    onCancel = onDismiss,
                    onConfirm = { onSave(draft.copy(createdAt = initial?.createdAt ?: System.currentTimeMillis())) }
                )
                NtSection {
                    MenuPickerRow(
                        title = "Pelajaran",
                        value = subjects.firstOrNull { it.id == subjectId }?.name ?: "Pilih",
                        options = subjects.map { it.id to it.name } + (-1L to "+ Mata pelajaran baru"),
                        onPick = { if (it == -1L) newSubject = true else subjectId = it },
                        icon = Icons.Filled.School,
                        iconColor = c.indigo
                    )
                    SectionDivider()
                    CellTextField(room, { room = it.take(40) }, "Ruang (opsional)")
                }
                NtSection(header = "Hari") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudyMath.DayShort.forEachIndexed { i, name -> NtChip(name, day == i + 1, { day = i + 1 }) }
                    }
                }
                NtSection(
                    header = "Jam",
                    footer = when {
                        !StudyMath.validSlot(start, end) -> "Jam selesai harus setelah jam mulai."
                        clash.isNotEmpty() -> "Bentrok dengan jam lain di hari yang sama (" +
                            clash.joinToString { StudyMath.clock(it.startMinute) + "–" + StudyMath.clock(it.endMinute) } + ")."
                        else -> null
                    }
                ) {
                    NtRow("Mulai", value = StudyMath.clock(start), chevron = true) { editTime = if (editTime == 1) 0 else 1 }
                    if (editTime == 1) {
                        TimeWheels(minuteMillis(start), { t ->
                            val m = millisMinute(t)
                            val dur = (end - start).coerceAtLeast(15)
                            start = m
                            end = (m + dur).coerceAtMost(24 * 60)
                        }, Modifier.padding(vertical = 8.dp))
                    }
                    SectionDivider()
                    NtRow("Selesai", value = StudyMath.clock(end), chevron = true) { editTime = if (editTime == 2) 0 else 2 }
                    if (editTime == 2) {
                        TimeWheels(minuteMillis(end.coerceAtMost(24 * 60 - 1)), { t -> end = millisMinute(t) }, Modifier.padding(vertical = 8.dp))
                    }
                }
                if (initial != null) {
                    NtSection { NtActionRow("Hapus Jam Pelajaran", color = c.red, centered = true) { onDelete(initial) } }
                }
            }
        }
    }
    if (newSubject) {
        SubjectEditorSheet(
            initial = null,
            onDismiss = { newSubject = false },
            onSave = { s -> onAddSubject(s.name) { id -> subjectId = id }; newSubject = false },
            onDelete = {}
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubjectsSheet(vm: StudyViewModel, subjects: List<Subject>, onDismiss: () -> Unit) {
    val c = Nt.colors
    var editing by remember { mutableStateOf<Subject?>(null) }
    var creating by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = "Mata Pelajaran", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                NtSection {
                    subjects.forEachIndexed { i, s ->
                        if (i > 0) SectionDivider(48.dp)
                        Row(
                            Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f) { editing = s }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(16.dp).clip(CircleShape).background(subjectColor(s)))
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.name, fontSize = Nt.size.body, color = c.label)
                                if (s.teacher.isNotBlank()) Text(s.teacher, fontSize = Nt.size.footnote, color = c.secondaryLabel)
                            }
                        }
                    }
                    if (subjects.isNotEmpty()) SectionDivider(48.dp)
                    NtRow("Tambah mata pelajaran", icon = Icons.Filled.Add, iconColor = c.green) { creating = true }
                }
            }
        }
    }
    if (creating || editing != null) {
        SubjectEditorSheet(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { s ->
                vm.saveSubject(if (editing == null) s.copy(colorIndex = s.colorIndex) else s)
                creating = false; editing = null
            },
            onDelete = { vm.deleteSubject(it); editing = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubjectEditorSheet(initial: Subject?, onDismiss: () -> Unit, onSave: (Subject) -> Unit, onDelete: (Subject) -> Unit) {
    val c = Nt.colors
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var teacher by rememberSaveable { mutableStateOf(initial?.teacher ?: "") }
    var color by rememberSaveable { mutableIntStateOf(initial?.colorIndex ?: 4) }
    var confirmDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
                SheetHeader(
                    title = if (initial == null) "Mapel Baru" else "Mata Pelajaran",
                    confirmText = if (initial == null) "Tambah" else "Simpan",
                    confirmEnabled = name.isNotBlank(),
                    onCancel = onDismiss,
                    onConfirm = { onSave((initial ?: Subject(name = "")).copy(name = name.trim(), teacher = teacher.trim(), colorIndex = color)) }
                )
                NtSection {
                    CellTextField(name, { name = it.take(40) }, "Nama, mis. Matematika", big = true)
                    SectionDivider()
                    CellTextField(teacher, { teacher = it.take(40) }, "Guru / dosen (opsional)")
                }
                NtSection(header = "Warna") {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        EventColorNames.indices.forEach { i -> ColorDotChoice(eventColor(i), color == i) { color = i } }
                    }
                }
                if (initial != null) {
                    NtSection(footer = "Jam pelajarannya ikut terhapus. Tugasnya tetap ada tanpa mata pelajaran.") {
                        NtActionRow("Hapus Mata Pelajaran", color = c.red, centered = true) { confirmDelete = true }
                    }
                }
            }
        }
    }
    if (confirmDelete && initial != null) {
        NtAlert(
            title = "Hapus ${initial.name}?",
            message = "Jam pelajarannya ikut terhapus.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { onDelete(initial) },
            onDismiss = { confirmDelete = false }
        )
    }
}

// ================================================================== Tugas

private fun LazyListScope.tasksItems(vm: StudyViewModel, newTask: Int) {
    item(key = "tasks") { TasksSection(vm, newTask) }
}

@Composable
private fun TasksSection(vm: StudyViewModel, newTask: Int) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<SchoolTask?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(newTask) { if (newTask > 0) creating = true }
    val now = System.currentTimeMillis()
    val shown = remember(tasks, filter) { tasks.filter { filter == null || it.subjectId == filter } }
    val groups = remember(shown, now / 60_000) { StudyMath.grouped(shown, now) }

    if (subjects.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NtChip("Semua", filter == null, { filter = null })
            subjects.forEach { s -> NtChip(s.name, filter == s.id, { filter = s.id }) }
        }
    }
    if (groups.isEmpty()) {
        NtSection(footer = "Catat PR, tugas, dan ujian beserta tenggatnya. Notara bisa mengingatkan sebelum tenggat.") {
            NtRow("Tambah tugas", icon = Icons.Filled.Add, iconColor = c.green) { creating = true }
        }
    }
    groups.forEach { (group, list) ->
        if (group == StudyMath.TaskGroup.DONE) {
            NtSection(header = "${group.title} (${list.size})") {
                NtRow(if (showDone) "Sembunyikan" else "Tampilkan", titleColor = c.accent) { showDone = !showDone }
                if (showDone) list.take(30).forEach { t ->
                    SectionDivider(52.dp)
                    TaskLine(t, subjects.firstOrNull { it.id == t.subjectId }, now, onToggle = { vm.setTaskDone(t, false) }) { editing = t }
                }
            }
        } else {
            NtSection(header = group.title) {
                list.forEachIndexed { i, t ->
                    if (i > 0) SectionDivider(52.dp)
                    TaskLine(t, subjects.firstOrNull { it.id == t.subjectId }, now, onToggle = {
                        haptics.success(); vm.setTaskDone(t, true)
                    }) { editing = t }
                }
            }
        }
    }
    if (creating || editing != null) {
        TaskEditorSheet(
            initial = editing,
            subjects = subjects,
            defaultSubject = filter,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveTask(it); creating = false; editing = null },
            onDelete = { vm.deleteTask(it); editing = null }
        )
    }
}

/** Label tenggat singkat: "Hari ini 21.00", "Rab, 24 Des 07.00", "Tanpa tenggat". */
fun dueLabel(task: SchoolTask): String =
    if (!task.hasDue) "Tanpa tenggat" else Fmt.capitalized(Fmt.relativeDay(task.dueAt)) + " · " + Fmt.time(task.dueAt)

@Composable
fun TaskLine(task: SchoolTask, subject: Subject?, now: Long, onToggle: () -> Unit, onOpen: (() -> Unit)?) {
    val c = Nt.colors
    val late = !task.done && task.hasDue && task.dueAt < now
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CheckCircle(task.done, onToggle = onToggle, color = subjectColor(subject))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).bounceClick(pressedScale = 0.98f, enabled = onOpen != null) { onOpen?.invoke() }) {
            Text(
                task.title, fontSize = Nt.size.body,
                color = if (task.done) c.secondaryLabel else c.label,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(subject?.name, dueLabel(task)).joinToString(" · ") + if (task.hasReminder && !task.done) " · 🔔" else "",
                fontSize = Nt.size.footnote, color = if (late) c.red else c.secondaryLabel, maxLines = 1
            )
        }
    }
}

private val RemindOptions = listOf(
    SchoolTask.NO_REMINDER to "Tidak ada",
    0 to "Saat tenggat",
    60 to "1 jam sebelum",
    180 to "3 jam sebelum",
    24 * 60 to "1 hari sebelum",
    2 * 24 * 60 to "2 hari sebelum"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditorSheet(
    initial: SchoolTask?,
    subjects: List<Subject>,
    defaultSubject: Long?,
    onDismiss: () -> Unit,
    onSave: (SchoolTask) -> Unit,
    onDelete: (SchoolTask) -> Unit
) {
    val c = Nt.colors
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var notes by rememberSaveable { mutableStateOf(initial?.notes ?: "") }
    var subjectId by rememberSaveable { mutableStateOf(initial?.subjectId ?: defaultSubject) }
    var hasDue by rememberSaveable { mutableStateOf(initial?.hasDue ?: true) }
    var due by rememberSaveable {
        mutableLongStateOf(initial?.dueAt?.takeIf { it > 0 } ?: (CalendarMath.addDays(CalendarMath.startOfDay(System.currentTimeMillis()), 1) + 7 * 60 * 60_000L))
    }
    var remind by rememberSaveable { mutableIntStateOf(initial?.remindBefore ?: 24 * 60) }
    var done by rememberSaveable { mutableStateOf(initial?.done ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
                SheetHeader(
                    title = if (initial == null) "Tugas Baru" else "Tugas",
                    confirmText = if (initial == null) "Tambah" else "Simpan",
                    confirmEnabled = title.isNotBlank(),
                    onCancel = onDismiss,
                    onConfirm = {
                        val base = initial ?: SchoolTask(title = "")
                        onSave(
                            base.copy(
                                title = title.trim(), notes = notes.trim(), subjectId = subjectId,
                                dueAt = if (hasDue) due else 0,
                                remindBefore = if (hasDue) remind else SchoolTask.NO_REMINDER,
                                done = done,
                                doneAt = if (done) (base.doneAt.takeIf { it > 0 } ?: System.currentTimeMillis()) else 0
                            )
                        )
                    }
                )
                NtSection {
                    CellTextField(title, { title = it.take(120) }, "Judul, mis. PR hal. 45 no. 1-10", big = true)
                    SectionDivider()
                    CellTextField(notes, { notes = it }, "Catatan", singleLine = false, minHeight = 70)
                }
                NtSection {
                    MenuPickerRow(
                        title = "Pelajaran",
                        value = subjects.firstOrNull { it.id == subjectId }?.name ?: "Tidak ada",
                        options = listOf<Pair<Long?, String>>(null to "Tidak ada") + subjects.map { it.id to it.name },
                        onPick = { subjectId = it },
                        icon = Icons.Filled.School,
                        iconColor = c.indigo
                    )
                }
                NtSection(footer = if (hasDue && remind >= 0 && due - remind * 60_000L < System.currentTimeMillis()) "Waktu pengingatnya sudah lewat, jadi tidak akan berbunyi." else null) {
                    NtRow("Tenggat", icon = Icons.Filled.Today, iconColor = c.red, trailing = { NtSwitch(hasDue, { hasDue = it }) })
                    if (hasDue) {
                        SectionDivider(56.dp)
                        DateTimeRows("Waktu", due, { due = it }, icon = null)
                        SectionDivider(56.dp)
                        MenuPickerRow(
                            title = "Ingatkan",
                            value = RemindOptions.firstOrNull { it.first == remind }?.second ?: "Tidak ada",
                            options = RemindOptions,
                            onPick = { remind = it },
                            icon = Icons.Filled.Notifications,
                            iconColor = c.orange
                        )
                    }
                }
                if (initial != null) {
                    NtSection {
                        NtRow("Selesai", trailing = { NtSwitch(done, { done = it }) })
                    }
                    NtSection { NtActionRow("Hapus Tugas", color = c.red, centered = true) { confirmDelete = true } }
                }
            }
        }
    }
    if (confirmDelete && initial != null) {
        NtAlert(
            title = "Hapus tugas ini?",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { onDelete(initial) },
            onDismiss = { confirmDelete = false }
        )
    }
}
