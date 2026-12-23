package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.Habit
import com.notara.app.data.HabitMath
import com.notara.app.data.JournalEntry
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionFooter
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.TimeWheels
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay
import java.util.Calendar

/** Ikon kebiasaan: (ikon, nomor warna). */
val HabitIcons: List<Pair<ImageVector, Int>> = listOf(
    Icons.Filled.WaterDrop to 0,
    Icons.Filled.FitnessCenter to 1,
    Icons.AutoMirrored.Filled.DirectionsRun to 2,
    Icons.AutoMirrored.Filled.MenuBook to 3,
    Icons.Filled.SelfImprovement to 4,
    Icons.Filled.Bedtime to 5,
    Icons.Filled.Medication to 6,
    Icons.Filled.Savings to 7,
    Icons.Filled.Spa to 8,
    Icons.Filled.LocalDrink to 9,
    Icons.Filled.Brush to 10,
    Icons.Filled.Star to 11
)

fun habitIcon(index: Int): ImageVector = HabitIcons[index.mod(HabitIcons.size)].first

@Composable
fun habitColor(index: Int): Color {
    val c = Nt.colors
    val palette = listOf(c.blue, c.orange, c.green, c.indigo, c.purple, c.teal, c.red, c.yellow, c.pink, c.teal, c.orange, c.accent)
    return palette[HabitIcons[index.mod(HabitIcons.size)].second % palette.size]
}

/**
 * v2.0: bagian "Diri": jurnal harian + mood (grafik mingguan) dan
 * kebiasaan harian (centang, hari beruntun, pengingat).
 */
@Composable
fun SelfScreen(
    vm: SelfViewModel,
    bottomPadding: Dp,
    onOpenSettings: () -> Unit,
    onOpenStudy: () -> Unit = {},
    // v2.3: Diri dibuka dari Hari ini (bukan tab lagi): tombol kembali di kiri atas.
    onBack: (() -> Unit)? = null
) {
    val section by vm.section.collectAsStateWithLifecycle()
    if (onBack != null) androidx.activity.compose.BackHandler { onBack() }
    var todayKey by remember { mutableIntStateOf(CalendarMath.dayKey(System.currentTimeMillis())) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { todayKey = CalendarMath.dayKey(System.currentTimeMillis()) }

    LargeTitleScreen(
        title = "Diri",
        plant = SectionPlant.SELF,
        modifier = Modifier.imePadding(),
        subtitle = when (section) { 0 -> "Jurnal & mood"; 1 -> "Kebiasaan harian"; else -> "Hari bersih & pemblokir" },
        bottomPadding = bottomPadding,
        leading = { if (onBack != null) com.notara.app.ui.kit.BackButton(onClick = onBack) },
        trailing = { BarIconButton(Icons.Filled.Settings, "Pengaturan") { onOpenSettings() } }
    ) {
        item(key = "segment") {
            NtSegmented(
                options = listOf("Jurnal", "Kebiasaan", "Jaga diri"),
                selected = section,
                onSelect = { vm.section.value = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        when (section) {
            0 -> journalItems(vm, todayKey)
            1 -> habitItems(vm, todayKey)
            else -> item(key = "guard") { SelfGuardSection(onOpenStudy = onOpenStudy) }
        }
    }
}

// ------------------------------------------------------------ Jurnal

private fun androidx.compose.foundation.lazy.LazyListScope.journalItems(vm: SelfViewModel, todayKey: Int) {
    item(key = "journal") { JournalSection(vm, todayKey) }
}

@Composable
private fun JournalSection(vm: SelfViewModel, todayKey: Int) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val entriesOrNull by vm.journal.collectAsStateWithLifecycle()
    val entries = entriesOrNull.orEmpty()
    var dayKey by rememberSaveable { mutableIntStateOf(todayKey) }
    if (dayKey > todayKey) dayKey = todayKey
    val entry = entries.firstOrNull { it.dayKey == dayKey }

    // Editor per hari: isi ikut berganti saat hari diganti.
    androidx.compose.runtime.key(dayKey, entriesOrNull == null) {
        var mood by rememberSaveable { mutableIntStateOf(entry?.mood ?: 0) }
        var text by rememberSaveable { mutableStateOf(entry?.text ?: "") }
        var dirty by remember { mutableStateOf(false) }
        val latest by rememberUpdatedState(Triple(dayKey, mood, text))
        val save = { if (dirty) { vm.saveJournal(latest.first, latest.second, latest.third); dirty = false } }
        LaunchedEffect(text, mood) {
            if (!dirty) return@LaunchedEffect
            delay(1_000)
            save()
        }
        DisposableEffect(Unit) { onDispose { save() } }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { save() }

        Column {
            // Pilih hari.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Hari sebelumnya") {
                    save(); dayKey = HabitMath.addDays(dayKey, -1)
                }
                val start = HabitMath.startOfDayKey(dayKey)
                Text(
                    if (dayKey == todayKey) "Hari ini" else Fmt.capitalized(Fmt.mediumDate(start)),
                    fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).bounceClick(pressedScale = 0.95f) { save(); dayKey = todayKey }
                )
                BarIconButton(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, "Hari berikutnya",
                    tint = if (dayKey < todayKey) c.accent else c.tertiaryLabel
                ) {
                    if (dayKey < todayKey) { save(); dayKey = HabitMath.addDays(dayKey, 1) }
                }
            }
            NtSection(header = "Bagaimana harimu?") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MoodFaces.forEachIndexed { i, face ->
                        val value = i + 1
                        val selected = mood == value
                        Column(
                            Modifier
                                .clip(Nt.shape.medium)
                                .background(if (selected) c.accent.copy(alpha = 0.16f) else Color.Transparent)
                                .bounceClick(pressedScale = 0.85f) {
                                    mood = if (selected) 0 else value
                                    dirty = true
                                    haptics.tick()
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(face, fontSize = if (selected) 32.sp else 28.sp)
                            Text(MoodLabels[i], fontSize = Nt.size.tiny, color = if (selected) c.accent else c.secondaryLabel)
                        }
                    }
                }
                SectionDivider()
                Box(Modifier.fillMaxWidth().heightIn(min = 150.dp).padding(16.dp)) {
                    if (text.isEmpty()) {
                        Text("Tulis apa saja: yang terjadi, yang disyukuri, yang mau diperbaiki besok…", fontSize = Nt.size.body, color = c.tertiaryLabel)
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(20_000); dirty = true },
                        textStyle = TextStyle(fontSize = Nt.size.body, lineHeight = 24.sp, color = c.label),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            SectionFooter("Tersimpan otomatis di HP ini.")
        }
    }

    // Grafik mood seminggu.
    val week = remember(entries, todayKey) { HabitMath.moodWeek(entries, todayKey) }
    val avg = HabitMath.averageMood(week.map { it.second })
    val streak = remember(entries, todayKey) { HabitMath.journalStreak(entries, todayKey) }
    NtSection(header = "Mood 7 hari terakhir") {
        // Grafik kosong tidak bercerita apa-apa; tampil setelah ada mood yang diisi.
        if (avg != null) {
            MoodChart(week, todayKey, onPick = { dayKey = it })
            SectionDivider()
        }
        NtRow(
            title = avg?.let { "Rata-rata ${MoodFaces[(Math.round(it).toInt() - 1).coerceIn(0, 4)]} " + String.format(java.util.Locale("id", "ID"), "%.1f", it) } ?: "Belum ada mood minggu ini",
            subtitle = if (streak > 0) "Jurnal $streak hari beruntun" else "Isi mood tiap hari untuk melihat polanya",
            icon = Icons.Filled.SelfImprovement,
            iconColor = c.purple
        )
    }

    // Entri sebelumnya.
    val past = remember(entries, todayKey) { entries.filter { it.dayKey != todayKey }.take(30) }
    if (past.isNotEmpty()) {
        NtSection(header = "Sebelumnya") {
            past.forEachIndexed { i, e ->
                if (i > 0) SectionDivider(56.dp)
                JournalRow(e) { dayKey = e.dayKey }
            }
        }
    }
}

@Composable
private fun JournalRow(e: JournalEntry, onClick: () -> Unit) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f) { onClick() }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (e.mood in 1..5) MoodFaces[e.mood - 1] else "📝", fontSize = Nt.size.display, modifier = Modifier.width(40.dp))
        Column(Modifier.weight(1f)) {
            Text(Fmt.capitalized(Fmt.mediumDate(HabitMath.startOfDayKey(e.dayKey))), fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = c.label)
            if (e.text.isNotBlank()) {
                Text(e.text.trim().replace('\n', ' '), fontSize = Nt.size.small, color = c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MoodChart(week: List<Pair<Int, Int>>, todayKey: Int, onPick: (Int) -> Unit) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().height(170.dp).padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        week.forEach { (day, mood) ->
            Column(
                Modifier.weight(1f).fillMaxHeight().bounceClick(pressedScale = 0.92f) { onPick(day) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(if (mood in 1..5) MoodFaces[mood - 1] else "·", fontSize = Nt.size.body, color = c.tertiaryLabel)
                Spacer(Modifier.height(4.dp))
                val fraction = if (mood in 1..5) mood / 5f else 0.04f
                val color = when (mood) {
                    1 -> c.red; 2 -> c.orange; 3 -> c.yellow; 4 -> c.teal; 5 -> c.green; else -> c.fill
                }
                Box(
                    Modifier
                        .width(22.dp)
                        .height((96f * fraction.coerceIn(0.04f, 1f)).dp)
                        .clip(Nt.shape.small)
                        .background(color)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    Fmt.weekdayShort(HabitMath.startOfDayKey(day)).take(3),
                    fontSize = Nt.size.tiny,
                    color = if (day == todayKey) c.accent else c.secondaryLabel,
                    fontWeight = if (day == todayKey) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

// ------------------------------------------------------------ Kebiasaan

private fun androidx.compose.foundation.lazy.LazyListScope.habitItems(vm: SelfViewModel, todayKey: Int) {
    item(key = "habits") { HabitsSection(vm, todayKey) }
}

@Composable
private fun HabitsSection(vm: SelfViewModel, todayKey: Int) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val habitsOrNull by vm.habits.collectAsStateWithLifecycle()
    val habits = habitsOrNull.orEmpty()
    val checks by vm.habitChecks.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Habit?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val days = remember(checks) { checks.groupBy({ it.habitId }, { it.dayKey }).mapValues { it.value.toSet() } }
    val active = habits.filter { !it.archived }
    val archived = habits.filter { it.archived }
    val last7 = remember(todayKey) { HabitMath.lastDays(todayKey, 7) }

    Column {
        if (habitsOrNull != null && active.isEmpty()) {
            NtSection {
                NtRow(
                    title = "Belum ada kebiasaan",
                    subtitle = "Contoh: minum air 8 gelas, olahraga 15 menit, baca 10 halaman",
                    icon = Icons.Filled.WaterDrop,
                    iconColor = c.blue
                )
            }
        }
        active.forEach { h ->
            val set = days[h.id].orEmpty()
            HabitCard(
                habit = h,
                days = set,
                todayKey = todayKey,
                last7 = last7,
                onToggle = { day, done -> vm.setHabitDone(h.id, day, done); haptics.tick() },
                onEdit = { editing = h }
            )
        }
        Spacer(Modifier.height(16.dp))
        NtFilledButton(
            "Tambah kebiasaan",
            modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
        ) { creating = true }
        if (archived.isNotEmpty()) {
            NtSection(header = "Diarsipkan") {
                archived.forEachIndexed { i, h ->
                    if (i > 0) SectionDivider(56.dp)
                    NtRow(
                        title = h.name,
                        subtitle = "Rekor ${HabitMath.bestStreak(days[h.id].orEmpty())} hari",
                        icon = habitIcon(h.iconIndex),
                        iconColor = c.gray,
                        chevron = true,
                        onClick = { editing = h }
                    )
                }
            }
        }
    }

    if (creating || editing != null) {
        HabitEditorSheet(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveHabit(it); creating = false; editing = null; haptics.success() },
            onDelete = { vm.deleteHabit(it); creating = false; editing = null }
        )
    }
}

@Composable
private fun HabitCard(
    habit: Habit,
    days: Set<Int>,
    todayKey: Int,
    last7: List<Int>,
    onToggle: (Int, Boolean) -> Unit,
    onEdit: () -> Unit
) {
    val c = Nt.colors
    val color = habitColor(habit.iconIndex)
    val doneToday = todayKey in days
    val streak = HabitMath.streak(days, todayKey)
    val best = HabitMath.bestStreak(days)
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(Nt.shape.large)
            .background(cellColor())
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) { Icon(habitIcon(habit.iconIndex), null, tint = color, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).bounceClick(pressedScale = 0.98f) { onEdit() }) {
                Text(habit.name, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val reminder = if (habit.hasReminder) " · 🔔 " + "%02d.%02d".format(habit.remindMinutes / 60, habit.remindMinutes % 60) else ""
                Text(
                    (if (streak > 0) "🔥 $streak hari" else "Mulai hari ini") + " · rekor $best" + reminder,
                    fontSize = Nt.size.footnote, color = c.secondaryLabel
                )
            }
            CheckCircle(doneToday, onToggle = { onToggle(todayKey, !doneToday) }, color = color, size = 30.dp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            last7.forEach { day ->
                val done = day in days
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        Fmt.weekdayShort(HabitMath.startOfDayKey(day)).take(3),
                        fontSize = Nt.size.tiny,
                        color = if (day == todayKey) c.accent else c.secondaryLabel
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (done) color else c.fill)
                            .bounceClick(pressedScale = 0.85f) { onToggle(day, !done) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            (day % 100).toString(),
                            fontSize = Nt.size.caption,
                            color = if (done) Nt.colors.onTint else c.secondaryLabel,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HabitEditorSheet(
    initial: Habit?,
    onDismiss: () -> Unit,
    onSave: (Habit) -> Unit,
    onDelete: (Habit) -> Unit
) {
    val c = Nt.colors
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var icon by rememberSaveable { mutableIntStateOf(initial?.iconIndex ?: 0) }
    var remind by rememberSaveable { mutableStateOf(initial?.hasReminder ?: false) }
    var minutes by rememberSaveable { mutableIntStateOf(initial?.remindMinutes?.takeIf { it >= 0 } ?: (8 * 60)) }
    var archived by rememberSaveable { mutableStateOf(initial?.archived ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
                SheetHeader(
                    title = if (initial == null) "Kebiasaan Baru" else "Kebiasaan",
                    confirmText = if (initial == null) "Tambah" else "Simpan",
                    confirmEnabled = name.isNotBlank(),
                    onCancel = onDismiss,
                    onConfirm = {
                        val base = initial ?: Habit(name = "")
                        onSave(
                            base.copy(
                                name = name.trim(),
                                iconIndex = icon,
                                remindMinutes = if (remind) minutes else Habit.NO_REMINDER,
                                archived = archived
                            )
                        )
                    }
                )
                NtSection {
                    CellTextField(name, { name = it.take(80) }, "Nama kebiasaan", big = true)
                }
                NtSection(header = "Ikon") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HabitIcons.indices.forEach { i ->
                            val selected = i == icon
                            val color = habitColor(i)
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) color else color.copy(alpha = 0.15f))
                                    .bounceClick(pressedScale = 0.85f) { icon = i },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(habitIcon(i), null, tint = if (selected) Nt.colors.onTint else color, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                NtSection(footer = if (remind) "Berbunyi setiap hari, kecuali sudah dicentang." else null) {
                    NtRow(
                        title = "Pengingat harian",
                        icon = Icons.Filled.Notifications,
                        iconColor = c.red,
                        trailing = { NtSwitch(remind, { remind = it }) }
                    )
                    if (remind) {
                        SectionDivider()
                        val base = remember { CalendarMath.startOfDay(System.currentTimeMillis()) }
                        TimeWheels(
                            millis = base + minutes * 60_000L,
                            onChange = { t ->
                                val cal = Calendar.getInstance().apply { timeInMillis = t }
                                minutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
                            },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
                if (initial != null) {
                    NtSection {
                        NtRow(
                            title = "Arsipkan",
                            subtitle = "Disembunyikan dari beranda, riwayat tetap ada",
                            icon = Icons.Filled.Archive,
                            iconColor = c.gray,
                            trailing = { NtSwitch(archived, { archived = it }) }
                        )
                    }
                    NtSection {
                        NtActionRow("Hapus Kebiasaan", color = c.red, centered = true) { confirmDelete = true }
                    }
                }
            }
        }
    }
    if (confirmDelete && initial != null) {
        NtAlert(
            title = "Hapus kebiasaan ini?",
            message = "Riwayat centangnya ikut terhapus.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { confirmDelete = false; onDelete(initial) },
            onDismiss = { confirmDelete = false }
        )
    }
}
