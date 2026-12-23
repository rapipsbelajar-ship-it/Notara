package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.Habit
import com.notara.app.data.HabitMath
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.TimeWheels
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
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


/** Daftar kebiasaan dengan riwayat sepekan. Ketuk lingkaran untuk menandai, ketuk nama untuk mengatur. */
@Composable
internal fun HabitsSection(vm: SelfViewModel, todayKey: Int, createRequest: Int, onCreateHandled: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val habitsOrNull by vm.habits.collectAsStateWithLifecycle()
    val habits = habitsOrNull.orEmpty()
    val checks by vm.habitChecks.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Habit?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(createRequest) { if (createRequest > 0) { creating = true; onCreateHandled() } }
    val days = remember(checks) { checks.groupBy({ it.habitId }, { it.dayKey }).mapValues { it.value.toSet() } }
    val active = habits.filter { !it.archived }
    val archived = habits.filter { it.archived }
    val last7 = remember(todayKey) { HabitMath.lastDays(todayKey, 7) }

    if (habitsOrNull != null && active.isEmpty()) EmptyState(
        "Mulai dari satu", "Pilih yang kecil dan mudah, misalnya segelas air tiap pagi. Tiap hari yang ditandai menumbuhkan daunnya.", action = "Buat kebiasaan"
    ) { creating = true }
    else {
        val done = active.count { todayKey in days[it.id].orEmpty() }
        if (active.isNotEmpty()) Text(
            if (done == active.size) "Semua beres hari ini." else "$done dari ${active.size} beres hari ini.",
            fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 10.dp)
        )
        active.forEachIndexed { i, h ->
            if (i > 0) Hairline(Modifier.padding(horizontal = Nt.space.page))
            HabitRow(h, days[h.id].orEmpty(), todayKey, last7, onToggle = { day, on -> vm.setHabitDone(h.id, day, on); if (on) haptics.success() else haptics.tap() }) { editing = h }
        }
        if (active.isNotEmpty()) MoreLink("Tambah kebiasaan", Modifier.padding(start = 12.dp, top = 8.dp)) { creating = true }
    }
    if (archived.isNotEmpty()) NtSection(header = "Diarsipkan") {
        archived.forEachIndexed { i, h ->
            if (i > 0) SectionDivider(56.dp)
            NtRow(h.name, subtitle = "Rekor ${HabitMath.bestStreak(days[h.id].orEmpty())} hari", icon = habitIcon(h.iconIndex), chevron = true, onClick = { editing = h })
        }
    }

    if (creating || editing != null) HabitEditorSheet(
        initial = editing, onDismiss = { creating = false; editing = null },
        onSave = { vm.saveHabit(it); creating = false; editing = null; haptics.success() },
        onDelete = { vm.deleteHabit(it); creating = false; editing = null }
    )
}

@Composable
private fun HabitRow(habit: Habit, days: Set<Int>, todayKey: Int, last7: List<Int>, onToggle: (Int, Boolean) -> Unit, onEdit: () -> Unit) {
    val c = Nt.colors
    val pigment = habitColor(habit.iconIndex)
    val today = todayKey in days
    val streak = HabitMath.streak(days, todayKey)
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp)) {
        Row(Modifier.padding(start = 16.dp, end = Nt.space.page), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clip(CircleShape).bounceClick(pressedScale = 0.92f, role = Role.Checkbox) { onToggle(todayKey, !today) }.semantics { contentDescription = habit.name + if (today) ", selesai hari ini" else ", belum hari ini" }) { HabitDot(today, habit.iconIndex, 46.dp) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).bounceClick(pressedScale = 0.98f, onClick = onEdit)) {
                Text(habit.name, fontSize = Nt.size.body, fontWeight = FontWeight.Medium, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val parts = buildList {
                    add(if (streak > 0) "$streak hari berturut-turut" else "Belum mulai")
                    HabitMath.bestStreak(days).let { if (it > streak) add("rekor $it") }
                    if (habit.hasReminder) add("diingatkan " + "%02d.%02d".format(habit.remindMinutes / 60, habit.remindMinutes % 60))
                }
                Text(parts.joinToString(" · "), fontSize = Nt.size.footnote, color = c.secondaryLabel)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 66.dp, end = 14.dp, top = 8.dp)) {
            last7.forEach { day ->
                val on = day in days
                val start = HabitMath.startOfDayKey(day)
                Column(
                    Modifier.weight(1f).bounceClick(pressedScale = 0.88f, role = Role.Checkbox) { onToggle(day, !on) }
                        .clearAndSetSemantics { contentDescription = Fmt.weekdayLong(start) + if (on) ", selesai" else ", belum"; role = Role.Checkbox; onClick { onToggle(day, !on); true } }
                        .padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(22.dp).clip(CircleShape).background(if (on) pigment else c.fill), contentAlignment = Alignment.Center) {
                        if (on) Icon(Icons.Rounded.Check, null, tint = c.onTint, modifier = Modifier.size(14.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(Fmt.weekdayShort(start).take(3), fontSize = Nt.size.tiny, color = if (day == todayKey) c.accent else c.secondaryLabel, fontWeight = if (day == todayKey) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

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

    NtSheet(
        onDismissRequest = onDismiss
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
                SheetHeader(
                    title = if (initial == null) "Kebiasaan baru" else "Kebiasaan",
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
                        NtActionRow("Hapus kebiasaan", color = c.red, centered = true) { confirmDelete = true }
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
