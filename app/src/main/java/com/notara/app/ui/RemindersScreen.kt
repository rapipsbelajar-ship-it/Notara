package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Note
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.SectionRadius
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.groupedCell
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick

private enum class SmartList(val title: String) { TODAY("Hari ini"), SCHEDULED("Terjadwal"), ALL("Semua"), DONE("Selesai") }

/**
 * Tab "Pengingat" v1.4 ala aplikasi Pengingat iOS: kartu daftar pintar
 * (Hari ini, Terjadwal, Semua, Selesai), lingkaran centang untuk
 * menyelesaikan, geser untuk tunda/hapus, tekan lama untuk menu, dan
 * lembar editor dengan kalender + roda jam di tempat.
 */
@Composable
fun RemindersScreen(
    vm: RemindersViewModel,
    bottomPadding: Dp,
    createRequest: Int,
    onCreateHandled: () -> Unit,
    onOpenCalendarAt: (Long) -> Unit,
    // v1.8: pencarian global
    onSearch: () -> Unit = {},
    openRequest: Reminder? = null,
    onOpenHandled: () -> Unit = {},
    // v1.9: pengingat setoran tabungan / jatuh tempo utang dibuka di tab Keuangan.
    onOpenFinance: () -> Unit = {},
    // v2.3: tab Jadwal (Pengingat · Kalender) memakai judul berupa pilihan.
    titleTabs: com.notara.app.ui.kit.TitleTabs? = null
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val remindersOrNull by vm.reminders.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val eventIds by vm.eventReminderIds.collectAsStateWithLifecycle()
    val financeIds by vm.financeReminderIds.collectAsStateWithLifecycle()
    // v1.9: cari catatan terkait lewat peta, bukan pencarian ulang per baris.
    val notesById = remember(notes) { notes.associateBy { it.id } }
    val reminders = remindersOrNull.orEmpty()

    var list by rememberSaveable { mutableStateOf(SmartList.ALL) }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Reminder?>(null) }

    LaunchedEffect(createRequest) {
        if (createRequest > 0) {
            creating = true
            onCreateHandled()
        }
    }
    LaunchedEffect(openRequest) {
        if (openRequest != null) {
            creating = false
            editing = openRequest
            onOpenHandled()
        }
    }

    val now = System.currentTimeMillis()
    val active = reminders.filter { it.enabled }.sortedBy { it.triggerAt }
    val done = reminders.filterNot { it.enabled }.sortedByDescending { it.triggerAt }
    val today = active.filter { Fmt.isToday(it.triggerAt) || it.triggerAt < now }
    val scheduled = active.filter { it.triggerAt >= now }

    LargeTitleScreen(
        title = "Pengingat",
        plant = SectionPlant.SCHEDULE,
        titleTabs = titleTabs,
        subtitle = if (active.isEmpty()) "Semua beres" else "${active.size} aktif",
        bottomPadding = bottomPadding + 56.dp,
        trailing = {
            BarIconButton(Icons.Filled.Search, "Cari di semua data", onClick = onSearch)
            BarIconButton(Icons.Filled.AddCircle, "Pengingat baru") { creating = true }
        }
    ) {
        item(key = "smart") {
            Column(
                Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmartTile("Hari ini", today.size, Icons.Filled.CalendarToday, c.blue, list == SmartList.TODAY, Modifier.weight(1f)) { list = SmartList.TODAY }
                    SmartTile("Terjadwal", scheduled.size, Icons.Filled.CalendarMonth, c.red, list == SmartList.SCHEDULED, Modifier.weight(1f)) { list = SmartList.SCHEDULED }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmartTile("Semua", reminders.size, Icons.Filled.Inbox, c.gray, list == SmartList.ALL, Modifier.weight(1f)) { list = SmartList.ALL }
                    SmartTile("Selesai", done.size, Icons.Filled.CheckCircle, c.green, list == SmartList.DONE, Modifier.weight(1f)) { list = SmartList.DONE }
                }
            }
        }

        val shown: List<Pair<String, List<Reminder>>> = when (list) {
            SmartList.TODAY -> listOf("Hari ini" to today)
            SmartList.SCHEDULED -> scheduled.groupBy { Fmt.capitalized(Fmt.relativeDay(it.triggerAt)) }.toList()
            SmartList.ALL -> buildList {
                val overdue = active.filter { it.triggerAt < now }
                if (overdue.isNotEmpty()) add("Terlewat" to overdue)
                scheduled.groupBy { Fmt.capitalized(Fmt.relativeDay(it.triggerAt)) }.forEach { add(it.key to it.value) }
                if (done.isNotEmpty()) add("Selesai" to done)
            }
            SmartList.DONE -> listOf("Selesai" to done)
        }.filter { it.second.isNotEmpty() }

        item(key = "list-title") {
            Text(
                list.title,
                fontSize = Nt.size.display,
                fontWeight = FontWeight.Bold,
                color = when (list) {
                    SmartList.TODAY -> c.blue
                    SmartList.SCHEDULED -> c.red
                    SmartList.ALL -> c.label
                    SmartList.DONE -> c.green
                },
                modifier = Modifier.padding(start = 20.dp, top = 24.dp)
            )
        }

        if (remindersOrNull != null && shown.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    if (list == SmartList.DONE) "Belum ada yang selesai" else "Tidak ada pengingat",
                    "Ketuk + untuk membuat pengingat. Notifikasi berbunyi walau aplikasi ditutup."
                )
            }
        }

        shown.forEach { (header, items) ->
            item(key = "h-$header") { SectionHeader(header, Modifier.animateItem()) }
            itemsIndexed(items, key = { _, r -> "r${r.id}" }) { index, reminder ->
                val linkedNote = reminder.noteId?.let { id -> notesById[id] }
                val isEvent = reminder.id in eventIds
                val isFinance = reminder.id in financeIds
                ReminderRow(
                    reminder = reminder,
                    isEvent = isEvent,
                    isFinance = isFinance,
                    linkedNote = linkedNote,
                    modifier = Modifier.animateItem().groupedCell(index, items.size, dividerInset = 56.dp),
                    onToggleDone = {
                        if (reminder.enabled) vm.complete(reminder) else vm.setEnabled(reminder, true)
                    },
                    onOpen = {
                        when {
                            isEvent -> onOpenCalendarAt(reminder.triggerAt)
                            isFinance -> onOpenFinance()
                            else -> editing = reminder
                        }
                    },
                    onPostpone = { minutes ->
                        haptics.tap()
                        vm.postpone(reminder, minutes)
                    },
                    onDelete = { pendingDelete = reminder }
                )
            }
        }

        item(key = "new-row") {
            Row(
                Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .clip(Nt.shape.small)
                    .bounceClick { creating = true }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.AddCircle, null, tint = c.accent, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pengingat Baru", color = c.accent, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (creating || editing != null) {
        // v1.9: lembar baru untuk pengingat lain (isian lama tidak terbawa).
        androidx.compose.runtime.key(editing?.id ?: -1L) {
        ReminderEditorSheet(
            initial = editing,
            notes = notes,
            onDismiss = { creating = false; editing = null },
            onSave = { r ->
                vm.save(r)
                haptics.success()
                creating = false; editing = null
            },
            onDelete = { r ->
                creating = false; editing = null
                pendingDelete = r
            }
        )
        }
    }

    pendingDelete?.let { r ->
        NtAlert(
            title = "Hapus pengingat?",
            message = "\"${r.title.ifBlank { "Pengingat" }}\" dan alarmnya akan dihapus.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.delete(r) },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun SmartTile(
    label: String,
    count: Int,
    icon: ImageVector,
    color: Color,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val c = Nt.colors
    val border by animateColorAsState(if (selected) color else Color.Transparent, label = "tileBorder")
    // v2.5: ikon tile terpilih memantul membesar.
    val iconScale by androidx.compose.animation.core.animateFloatAsState(
        if (selected) 1.15f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = androidx.compose.animation.core.Spring.StiffnessMedium),
        label = "tileIcon"
    )
    Column(
        modifier
            .entrance()
            .clip(Nt.shape.large)
            .background(cellColor())
            .then(Modifier.background(border.copy(alpha = if (selected) (if (c.dark) 0.14f else 0.24f) else 0f)))
            .bounceClick(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(32.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale }.clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Nt.colors.onTint, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(animatedInt(count).toString(), fontSize = Nt.size.display, fontWeight = FontWeight.Bold, color = c.label)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = c.secondaryLabel)
    }
}

@Composable
private fun ReminderRow(
    reminder: Reminder,
    isEvent: Boolean,
    linkedNote: Note?,
    isFinance: Boolean = false,
    modifier: Modifier,
    onToggleDone: () -> Unit,
    onOpen: () -> Unit,
    onPostpone: (Int) -> Unit,
    onDelete: () -> Unit
) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val overdue = reminder.enabled && reminder.triggerAt < System.currentTimeMillis()
    Box(modifier) {
        SwipeRow(
            endActions = listOf(
                SwipeAction("Hapus", Icons.Filled.Delete, c.red, onDelete),
                SwipeAction("Tunda", Icons.Filled.Snooze, c.orange) { onPostpone(60) }
            ),
            startActions = listOf(
                SwipeAction(if (reminder.enabled) "Selesai" else "Aktifkan", Icons.Filled.CheckCircle, c.green, onToggleDone)
            )
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(cellColor())
                    .rowClick(onLongClick = { menu = true }, onClick = onOpen)
                    .heightIn(min = 56.dp)
                    .padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CheckCircle(
                    checked = !reminder.enabled,
                    onToggle = onToggleDone,
                    color = if (isEvent) c.red else c.accent
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        reminder.title.ifBlank { "Pengingat" },
                        fontSize = Nt.size.body,
                        color = if (reminder.enabled) c.label else c.secondaryLabel,
                        textDecoration = if (reminder.enabled) TextDecoration.None else TextDecoration.LineThrough,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (reminder.description.isNotBlank()) {
                        Text(
                            reminder.description,
                            fontSize = Nt.size.small,
                            color = c.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        Text(
                            Fmt.reminderTime(reminder.triggerAt),
                            fontSize = Nt.size.small,
                            color = if (overdue) c.red else c.secondaryLabel
                        )
                        if (reminder.repeatType != RepeatType.NONE) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Filled.Repeat, null, tint = c.secondaryLabel, modifier = Modifier.size(13.dp))
                            Text(" " + reminder.repeatType.label, fontSize = Nt.size.small, color = c.secondaryLabel)
                        }
                        if (reminder.alarm) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Filled.Alarm, null, tint = c.orange, modifier = Modifier.size(13.dp))
                            Text(" Alarm", fontSize = Nt.size.small, color = c.orange)
                        }
                    }
                    if (isEvent || isFinance || linkedNote != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                            Icon(
                                when {
                                    isEvent -> Icons.Filled.Event
                                    isFinance -> Icons.Filled.AccountBalanceWallet
                                    else -> Icons.Filled.NoteAlt
                                },
                                null,
                                tint = c.accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                when {
                                    isEvent -> "Acara kalender"
                                    isFinance -> "Keuangan"
                                    else -> linkedNote?.title?.ifBlank { "Catatan" } ?: "Catatan"
                                },
                                fontSize = Nt.size.footnote,
                                color = c.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        NtContextMenu(
            expanded = menu,
            onDismiss = { menu = false },
            actions = listOf(
                MenuAction(
                    when {
                        isEvent -> "Buka di kalender"
                        isFinance -> "Buka di Keuangan"
                        else -> "Edit"
                    },
                    if (isEvent) Icons.Filled.Event else Icons.Filled.Edit,
                    onClick = onOpen
                ),
                MenuAction(if (reminder.enabled) "Tandai selesai" else "Aktifkan lagi", Icons.Filled.CheckCircle, onClick = onToggleDone),
                MenuAction("Tunda 10 menit", Icons.Filled.Snooze) { onPostpone(10) },
                MenuAction("Tunda 1 jam", Icons.Filled.Alarm) { onPostpone(60) },
                MenuAction("Hapus", Icons.Filled.Delete, destructive = true, onClick = onDelete)
            )
        )
    }
}

/** Waktu awal pengingat baru: jam bulat berikutnya. */
private fun defaultTrigger(): Long {
    val hourMs = 60 * 60_000L
    return (System.currentTimeMillis() / hourMs + 1) * hourMs
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderEditorSheet(
    initial: Reminder?,
    notes: List<Note>,
    onDismiss: () -> Unit,
    onSave: (Reminder) -> Unit,
    onDelete: (Reminder) -> Unit
) {
    val c = Nt.colors
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var description by rememberSaveable { mutableStateOf(initial?.description ?: "") }
    var triggerAt by rememberSaveable { mutableStateOf(initial?.triggerAt ?: defaultTrigger()) }
    var repeat by rememberSaveable { mutableStateOf(initial?.repeatType ?: RepeatType.NONE) }
    var noteId by rememberSaveable { mutableStateOf(initial?.noteId) }
    var enabled by rememberSaveable { mutableStateOf(initial?.enabled ?: true) }
    // v2.1: suara sendiri untuk pengingat ini (null = suara pengingat bawaan).
    var soundUri by rememberSaveable { mutableStateOf(initial?.soundUri) }
    // v2.4: mode alarm (layar penuh, nada dering terus sampai dimatikan).
    var alarm by rememberSaveable { mutableStateOf(initial?.alarm ?: false) }
    var pickSound by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // v2.6: tanggal asli pengulangan (tanggal 31 tetap 31 walau bunyi berikutnya 28 Februari).
    val anchorAt = remember(initial, triggerAt, repeat) {
        com.notara.app.data.ReminderRepeat.anchorAfterEdit(initial, triggerAt, repeat)
    }
    val past = repeat == RepeatType.NONE && triggerAt < System.currentTimeMillis()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = if (initial == null) "Pengingat Baru" else "Detail",
                    confirmText = if (initial == null) "Tambah" else "Simpan",
                    confirmEnabled = title.isNotBlank(),
                    onCancel = onDismiss,
                    onConfirm = {
                        val base = initial ?: Reminder(title = "", triggerAt = triggerAt)
                        onSave(
                            base.copy(
                                title = title.trim(),
                                description = description.trim(),
                                triggerAt = triggerAt,
                                repeat = repeat.name,
                                noteId = noteId,
                                enabled = enabled,
                                soundUri = soundUri,
                                alarm = alarm,
                                anchorAt = anchorAt
                            )
                        )
                    }
                )
                NtSection {
                    CellTextField(title, { title = it }, "Judul", big = true)
                    SectionDivider()
                    CellTextField(description, { description = it }, "Keterangan", singleLine = false, minHeight = 70)
                }
                NtSection(
                    footer = if (past) "Waktunya sudah lewat. Pengingat sekali tidak akan berbunyi; pilih waktu yang akan datang."
                    else com.notara.app.data.ReminderRepeat.shortMonthNote(anchorAt, repeat)
                ) {
                    DateTimeRows("Waktu", triggerAt, { triggerAt = it })
                    SectionDivider(56.dp)
                    MenuPickerRow(
                        title = "Ulangi",
                        value = repeatLabel(repeat),
                        options = RepeatOptions,
                        onPick = { repeat = it },
                        icon = Icons.Filled.Repeat,
                        iconColor = c.gray
                    )
                }
                NtSection {
                    MenuPickerRow(
                        title = "Catatan terkait",
                        value = noteId?.let { id -> notes.firstOrNull { it.id == id }?.title?.ifBlank { "Tanpa judul" } } ?: "Tidak ada",
                        options = listOf<Pair<Long?, String>>(null to "Tidak ada") +
                            notes.map { it.id to it.title.ifBlank { "Tanpa judul" } },
                        onPick = { noteId = it },
                        icon = Icons.Filled.NoteAlt,
                        iconColor = c.orange
                    )
                    SectionDivider(56.dp)
                    NtRow(
                        title = "Aktif",
                        icon = Icons.Filled.Notifications,
                        iconColor = c.red,
                        trailing = { NtSwitch(enabled, { enabled = it }) }
                    )
                    SectionDivider(56.dp)
                    NtRow(
                        title = "Bunyi seperti alarm",
                        subtitle = if (alarm) "Layar penuh, nada dering terus sampai kamu matikan" else "Mati: notifikasi biasa",
                        icon = Icons.Filled.Alarm,
                        iconColor = c.orange,
                        trailing = { NtSwitch(alarm, { alarm = it }) }
                    )
                    SectionDivider(56.dp)
                    NtRow(
                        title = "Suara",
                        value = if (soundUri == null) (if (alarm) "Nada alarm HP" else "Bawaan") else com.notara.app.sound.SoundStore.label(context, soundUri),
                        icon = Icons.Filled.MusicNote,
                        iconColor = c.pink,
                        chevron = true,
                        onClick = { pickSound = true }
                    )
                }
                if (initial != null) {
                    NtSection {
                        NtActionRow("Hapus Pengingat", color = c.red, centered = true) { onDelete(initial) }
                    }
                }
            }
        }
    }
    if (pickSound) {
        SoundPickerSheet(
            title = "Suara pengingat ini",
            target = "reminder_edit",
            current = soundUri,
            kindLabel = "suara pengingat ini",
            onDismiss = { pickSound = false },
            onPick = { soundUri = it; pickSound = false }
        )
    }
}
