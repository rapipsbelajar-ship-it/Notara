package com.notara.app.ui

import com.notara.app.ui.kit.rowPaper
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Note
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.TitleTabs
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

private enum class ReminderFilter(val label: String) { ALL("Semua"), TODAY("Hari ini"), SCHEDULED("Terjadwal"), DONE("Selesai") }

/**
 * Pengingat, dikelompokkan per hari. Lingkaran untuk menyelesaikan, geser untuk tunda atau hapus,
 * tekan lama untuk pilihan lain. v2.9: empat kotak besar jadi satu baris saringan, jadi pengingat
 * terdekat langsung terlihat.
 */
@Composable
fun RemindersScreen(
    vm: RemindersViewModel,
    bottomPadding: Dp,
    createRequest: Int,
    onCreateHandled: () -> Unit,
    onOpenCalendarAt: (Long) -> Unit,
    onSearch: () -> Unit = {},
    openRequest: Reminder? = null,
    onOpenHandled: () -> Unit = {},
    // v1.9: pengingat setoran tabungan / jatuh tempo utang dibuka di tab Keuangan.
    onOpenFinance: () -> Unit = {},
    titleTabs: TitleTabs? = null
) {
    val haptics = rememberHaptics()
    val remindersOrNull by vm.reminders.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val eventIds by vm.eventReminderIds.collectAsStateWithLifecycle()
    val financeIds by vm.financeReminderIds.collectAsStateWithLifecycle()
    val notesById = remember(notes) { notes.associateBy { it.id } }
    val reminders = remindersOrNull.orEmpty()

    var filter by rememberSaveable { mutableStateOf(ReminderFilter.ALL) }
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<Reminder?>(null) }

    LaunchedEffect(createRequest) { if (createRequest > 0) { creating = true; onCreateHandled() } }
    LaunchedEffect(openRequest) { if (openRequest != null) { creating = false; editing = openRequest; onOpenHandled() } }

    val now = System.currentTimeMillis()
    val lists = remember(reminders, now / 60_000L) { ReminderLists(reminders, now) }

    LargeTitleScreen(
        title = "Pengingat",
        titleTabs = titleTabs,
        bottomPadding = bottomPadding + 24.dp,
        trailingSpace = if (rememberPlusHidden()) 104.dp else 60.dp,
        trailing = {
            BarIconButton(Icons.Rounded.Search, "Cari di semua data", onClick = onSearch)
            if (rememberPlusHidden()) BarIconButton(Icons.Rounded.Add, "Pengingat baru") { creating = true }
        }
    ) {
        if (reminders.isNotEmpty()) item(key = "filter") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReminderFilter.entries.forEach { f ->
                    val n = lists.count(f.ordinal)
                    NtChip(if (n > 0) "${f.label} $n" else f.label, filter == f, { filter = f })
                }
            }
        }
        val shown = lists.groups(filter.ordinal)
        if (remindersOrNull != null && shown.isEmpty()) item(key = "empty") {
            when {
                filter == ReminderFilter.DONE -> EmptyState("Belum ada yang selesai", "Pengingat yang dicentang pindah ke sini.")
                filter == ReminderFilter.TODAY && reminders.isNotEmpty() -> EmptyState("Hari ini lowong", "Tidak ada pengingat yang jatuh hari ini.")
                else -> EmptyState(
                    "Belum ada pengingat", "Tulis saja \"bayar kos besok jam 7\". Tetap berbunyi walau Notara ditutup.",
                    action = "Buat pengingat", onAction = { creating = true }
                )
            }
        }
        shown.forEach { (header, items) ->
            item(key = "h-$header") { SectionHeader(header) }
            itemsIndexed(items, key = { _, r -> "r${r.id}" }) { index, reminder ->
                val isEvent = reminder.id in eventIds
                val isFinance = reminder.id in financeIds
                ReminderRow(
                    reminder = reminder, late = header == LATE, isEvent = isEvent, isFinance = isFinance,
                    linkedNote = reminder.noteId?.let { notesById[it] },
                    modifier = Modifier.animateItem().then(if (index > 0) Modifier.topDivider(62.dp) else Modifier),
                    onToggleDone = { if (reminder.enabled) vm.complete(reminder) else vm.setEnabled(reminder, true) },
                    onOpen = {
                        when {
                            isEvent -> onOpenCalendarAt(reminder.triggerAt)
                            isFinance -> onOpenFinance()
                            else -> editing = reminder
                        }
                    },
                    onPostpone = { minutes -> haptics.tap(); vm.postpone(reminder, minutes) },
                    onDelete = { pendingDelete = reminder }
                )
            }
        }
    }

    // v1.9: lembar baru untuk pengingat lain (isian lama tidak terbawa).
    if (creating || editing != null) androidx.compose.runtime.key(editing?.id ?: -1L) {
        ReminderEditorSheet(
            initial = editing, notes = notes,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.save(it); haptics.success(); creating = false; editing = null },
            onDelete = { creating = false; editing = null; pendingDelete = it }
        )
    }
    pendingDelete?.let { r ->
        NtAlert(
            title = "Hapus pengingat?", message = "\"${r.title.ifBlank { "Pengingat" }}\" dan alarmnya dihapus permanen.",
            confirmText = "Hapus pengingat", destructive = true, onConfirm = { vm.delete(r) }, onDismiss = { pendingDelete = null }
        )
    }
}

private const val LATE = "Terlewat"

/** Pengingat per saringan, sudah dikelompokkan per hari. */
private class ReminderLists(all: List<Reminder>, now: Long) {
    private val active = all.filter { it.enabled }.sortedBy { it.triggerAt }
    private val late = active.filter { it.triggerAt < now }
    private val coming = active.filter { it.triggerAt >= now }
    private val today = coming.filter { Fmt.isToday(it.triggerAt) }
    private val done = all.filterNot { it.enabled }.sortedByDescending { it.triggerAt }

    fun count(filter: Int): Int = when (filter) { 0 -> late.size + coming.size; 1 -> late.size + today.size; 2 -> coming.size; else -> done.size }

    fun groups(filter: Int): List<Pair<String, List<Reminder>>> = buildList {
        if (filter <= 1 && late.isNotEmpty()) add(LATE to late)
        when (filter) {
            0, 2 -> coming.groupBy { Fmt.capitalized(Fmt.relativeDay(it.triggerAt)) }.forEach { add(it.key to it.value) }
            1 -> if (today.isNotEmpty()) add("Hari ini" to today)
        }
        // Yang selesai tidak ikut memenuhi daftar utama, cukup beberapa yang terakhir.
        if (filter == 0 && done.isNotEmpty()) add("Selesai" to done.take(5))
        if (filter == 3 && done.isNotEmpty()) add("Selesai" to done)
    }
}

@Composable
private fun ReminderRow(
    reminder: Reminder, late: Boolean, isEvent: Boolean, isFinance: Boolean, linkedNote: Note?, modifier: Modifier,
    onToggleDone: () -> Unit, onOpen: () -> Unit, onPostpone: (Int) -> Unit, onDelete: () -> Unit
) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val snoozes = remember(menu) { com.notara.app.reminder.ReminderPrefs.snoozes(context) }
    val done = !reminder.enabled
    Box(modifier) {
        SwipeRow(
            endActions = listOf(
                SwipeAction("Hapus", Icons.Rounded.Delete, c.red, onDelete),
                SwipeAction("Tunda", Icons.Rounded.Snooze, c.orange) { onPostpone(snoozes.last()) }
            ),
            startActions = listOf(SwipeAction(if (done) "Aktifkan" else "Selesai", Icons.Rounded.CheckCircle, c.green, onToggleDone))
        ) {
            Row(
                Modifier.fillMaxWidth().background(rowPaper()).rowClick(onLongClick = { menu = true }, onClick = onOpen)
                    .heightIn(min = 60.dp).padding(start = 12.dp, end = Nt.space.page, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CheckCircle(checked = done, onToggle = onToggleDone, label = reminder.title.ifBlank { "Pengingat" })
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        reminder.title.ifBlank { "Pengingat" }, fontSize = Nt.size.body, color = if (done) c.secondaryLabel else c.label,
                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    if (reminder.description.isNotBlank()) Text(
                        reminder.description, fontSize = Nt.size.small, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    val source = when {
                        isEvent -> Icons.Rounded.Event to "Acara kalender"
                        isFinance -> Icons.Rounded.AccountBalanceWallet to "Keuangan"
                        linkedNote != null -> Icons.Rounded.NoteAlt to linkedNote.title.ifBlank { "Catatan" }
                        else -> null
                    }
                    if (reminder.repeatType != RepeatType.NONE || reminder.alarm || source != null) Row(
                        Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (reminder.alarm) Mark(Icons.Rounded.Alarm, "Alarm", c.orange)
                        if (reminder.repeatType != RepeatType.NONE) Mark(Icons.Rounded.Repeat, reminder.repeatType.label, c.secondaryLabel)
                        if (source != null) Mark(source.first, source.second, c.secondaryLabel)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        Fmt.time(reminder.triggerAt), style = Nt.text.number, fontSize = Nt.size.body, fontWeight = FontWeight.Medium,
                        color = if (late) c.red else if (done) c.secondaryLabel else c.label
                    )
                    if (late || done) Text(Fmt.capitalized(Fmt.relativeDay(reminder.triggerAt)), fontSize = Nt.size.footnote, color = if (late) c.red else c.secondaryLabel)
                }
            }
        }
        NtContextMenu(
            expanded = menu, onDismiss = { menu = false },
            actions = listOf(
                MenuAction(
                    when { isEvent -> "Buka di kalender"; isFinance -> "Buka di Keuangan"; else -> "Ubah" },
                    if (isEvent) Icons.Rounded.Event else Icons.Rounded.Edit, onClick = onOpen
                ),
                MenuAction(if (done) "Aktifkan lagi" else "Tandai selesai", Icons.Rounded.CheckCircle, onClick = onToggleDone),
                *snoozes.map { m -> MenuAction("Tunda ${com.notara.app.data.SnoozeChoices.longLabel(m)}", Icons.Rounded.Snooze) { onPostpone(m) } }.toTypedArray(),
                MenuAction("Hapus", Icons.Rounded.Delete, destructive = true, onClick = onDelete)
            )
        )
    }
}

@Composable
private fun Mark(icon: ImageVector, text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = Nt.size.footnote, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
