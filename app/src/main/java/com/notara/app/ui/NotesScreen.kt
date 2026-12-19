package com.notara.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Note
import com.notara.app.data.NoteText
import com.notara.app.data.Reminder
import com.notara.app.ui.ios.SectionRadius
import com.notara.app.ui.ios.BarIconButton
import com.notara.app.ui.ios.BoldSectionHeader
import com.notara.app.ui.ios.EmptyState
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.IosChip
import com.notara.app.ui.ios.IosContextMenu
import com.notara.app.ui.ios.IosSearchField
import com.notara.app.ui.ios.LargeTitleScreen
import com.notara.app.ui.ios.MenuAction
import com.notara.app.ui.ios.SectionHeader
import com.notara.app.ui.ios.SwipeAction
import com.notara.app.ui.ios.SwipeRow
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.cellColor
import com.notara.app.ui.ios.groupedCell
import com.notara.app.ui.ios.rememberAppear
import com.notara.app.ui.ios.rowClick

/**
 * Tab "Catatan" v1.4, bergaya aplikasi Catatan/Pengingat iOS:
 * judul besar + sapaan, kolom cari, chip filter, kartu ringkas 2x2,
 * "Lanjutkan" (catatan terakhir diubah) yang bisa digeser, lalu daftar
 * berkelompok: Disematkan dan per tanggal. Baris bisa digeser (sematkan /
 * hapus) atau ditekan lama untuk menu konteks.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotesScreen(
    vm: NotesViewModel,
    bottomPadding: Dp,
    onOpenNote: (Long) -> Unit,
    onNewNote: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenCalendar: () -> Unit,
    onSearchAll: () -> Unit = {},
    // v2.0: catatan rahasia (tekan lama judul, atau ikon gembok bila pintasan ditampilkan).
    onOpenVault: () -> Unit = {},
    showVaultShortcut: Boolean = false
) {
    val c = Ios.colors
    val context = LocalContext.current
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val allNotes by vm.allNotes.collectAsStateWithLifecycle()
    val visible by vm.visibleNotes.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val filterOptions by vm.filterOptions.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    val photoCounts = remember(attachments) { attachments.groupingBy { it.noteId }.eachCount() }

    var pendingDelete by remember { mutableStateOf<Note?>(null) }
    val appear = rememberAppear()

    val notes = allNotes.orEmpty()
    val browsing = query.isBlank() && filter == null
    val count = notes.size

    LargeTitleScreen(
        title = "Catatan",
        subtitle = "${Fmt.greeting()} · $count catatan",
        bottomPadding = bottomPadding,
        onTitleLongClick = onOpenVault,
        trailing = {
            if (showVaultShortcut) {
                BarIconButton(Icons.Filled.Lock, "Catatan rahasia", onClick = onOpenVault)
            }
            // v1.8: cari di semua data (catatan, pengingat, acara, transaksi).
            BarIconButton(Icons.Filled.TravelExplore, "Cari di semua data", onClick = onSearchAll)
            BarIconButton(Icons.Outlined.EditNote, "Catatan baru", onClick = onNewNote)
        }
    ) {
        item(key = "search") {
            IosSearchField(
                query = query,
                onQueryChange = { vm.query.value = it },
                placeholder = "Cari catatan",
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        item(key = "chips") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IosChip("Semua", filter == null, { vm.filter.value = null })
                IosChip("Disematkan", filter == FILTER_PINNED, {
                    vm.filter.value = if (filter == FILTER_PINNED) null else FILTER_PINNED
                })
                filterOptions.forEach { f ->
                    IosChip(f.substringAfter(": "), filter == f, {
                        vm.filter.value = if (filter == f) null else f
                    })
                }
            }
        }

        if (browsing && allNotes != null) {
            item(key = "summary") {
                SummaryGrid(
                    notes = notes,
                    reminders = reminders,
                    appear = appear,
                    onAll = { vm.filter.value = null },
                    onPinned = { vm.filter.value = FILTER_PINNED },
                    onReminders = onOpenReminders,
                    onCalendar = onOpenCalendar
                )
            }

            val recent = notes.sortedByDescending { it.updatedAt }.take(8)  // daftar kecil, murah
            if (recent.size >= 2) {
                item(key = "continue-title") { BoldSectionHeader("Lanjutkan") }
                item(key = "continue") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recent, key = { "r${it.id}" }) { note ->
                            RecentCard(note) { onOpenNote(note.id) }
                        }
                    }
                }
            }
        }

        val list = visible
        when {
            list == null -> Unit
            notes.isEmpty() -> item(key = "empty") {
                EmptyState(
                    Icons.Filled.NoteAlt,
                    "Belum ada catatan",
                    "Ketuk ikon pena di kanan atas untuk menulis catatan pertama."
                )
            }
            list.isEmpty() -> item(key = "no-result") {
                EmptyState(Icons.Filled.NoteAlt, "Tidak ada hasil", "Coba kata kunci atau filter lain.")
            }
            else -> {
                val groups: List<Pair<String, List<Note>>> = if (browsing) {
                    val pinned = list.filter { it.pinned }
                    val others = list.filterNot { it.pinned }.sortedByDescending { it.updatedAt }
                    buildList {
                        if (pinned.isNotEmpty()) add("Disematkan" to pinned)
                        others.groupBy { Fmt.noteGroup(it.updatedAt) }.forEach { (k, v) -> add(k to v) }
                    }
                } else {
                    listOf("${list.size} hasil" to list)
                }
                groups.forEach { (header, groupNotes) ->
                    item(key = "h-$header") {
                        SectionHeader(header, Modifier.animateItem())
                    }
                    itemsIndexed(groupNotes, key = { _, n -> "n${n.id}" }) { index, note ->
                        NoteRow(
                            note = note,
                            modifier = Modifier
                                .animateItem()
                                .groupedCell(index, groupNotes.size),
                            photoCount = photoCounts[note.id] ?: 0,
                            onOpen = { onOpenNote(note.id) },
                            onTogglePin = { vm.togglePin(note) },
                            onShare = { shareNote(context, note) },
                            onDelete = { pendingDelete = note }
                        )
                    }
                }
                item(key = "count") {
                    Text(
                        "${list.size} catatan",
                        fontSize = 13.sp,
                        color = c.secondaryLabel,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }

    pendingDelete?.let { note ->
        IosAlert(
            title = "Hapus catatan ini?",
            message = "\"${note.title.ifBlank { "Tanpa judul" }}\" akan dihapus permanen. Pengingat yang terkait tetap ada.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.delete(note) },
            onDismiss = { pendingDelete = null }
        )
    }
}

/** Bagikan catatan sebagai teks lewat lembar bagikan Android. */
fun shareNote(context: Context, note: Note) {
    val text = buildString {
        if (note.title.isNotBlank()) append(note.title).append("\n\n")
        append(note.content)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, note.title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(send, "Bagikan catatan")) }
}

/** Baris pertama isi catatan tanpa tanda markdown (untuk pratinjau). */
fun notePreview(note: Note): String =
    note.content.lines()
        .map { line ->
            line.trim()
                .removePrefix("- [ ]").removePrefix("- [x]").removePrefix("- [X]")
                .trimStart('#', '>', '-', '*', ' ')
                .replace("**", "").replace("~~", "").replace("`", "")
                .trim()
        }
        .firstOrNull { it.isNotEmpty() }
        ?: "Tidak ada teks tambahan"

@Composable
private fun NoteRow(
    note: Note,
    modifier: Modifier,
    photoCount: Int,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val c = Ios.colors
    var menu by remember { mutableStateOf(false) }
    // v1.9: pratinjau & progres checklist dihitung sekali per isi catatan.
    val preview = remember(note.title, note.content) { notePreview(note) }
    val progress = remember(note.content) { NoteText.checklistProgress(note.content) }
    Box(modifier) {
        SwipeRow(
            startActions = listOf(
                SwipeAction(
                    if (note.pinned) "Lepas" else "Sematkan",
                    Icons.Filled.PushPin,
                    c.orange,
                    onTogglePin
                )
            ),
            endActions = listOf(
                SwipeAction("Hapus", Icons.Filled.Delete, c.red, onDelete),
                SwipeAction("Bagikan", Icons.Filled.Share, c.blue, onShare)
            )
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(cellColor())
                    .rowClick(onLongClick = { menu = true }, onClick = onOpen)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (note.pinned) {
                            Icon(
                                Icons.Filled.PushPin,
                                contentDescription = "Disematkan",
                                tint = c.orange,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            note.title.ifBlank { "Tanpa judul" },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(Modifier.padding(top = 2.dp)) {
                        Text(
                            Fmt.noteDate(note.updatedAt),
                            fontSize = 15.sp,
                            color = c.label.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            preview,
                            fontSize = 15.sp,
                            color = c.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // v1.6: progres checklist & jumlah foto ikut tampil.
                    val (done, total) = progress
                    val meta = listOfNotNull(
                        total.takeIf { it > 0 }?.let { "☑ $done/$it" },
                        photoCount.takeIf { it > 0 }?.let { "$it foto" },
                        note.folder.takeIf { it.isNotBlank() },
                        note.category.takeIf { it.isNotBlank() }
                    ) + note.tagList.map { "#$it" }
                    if (meta.isNotEmpty()) {
                        Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Folder, null, tint = c.tertiaryLabel, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                meta.joinToString("  ·  "),
                                fontSize = 13.sp,
                                color = c.secondaryLabel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        IosContextMenu(
            expanded = menu,
            onDismiss = { menu = false },
            actions = listOf(
                MenuAction(
                    if (note.pinned) "Lepas sematan" else "Sematkan",
                    if (note.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                    onClick = onTogglePin
                ),
                MenuAction("Bagikan", Icons.Filled.Share, onClick = onShare),
                MenuAction("Hapus", Icons.Filled.Delete, destructive = true, onClick = onDelete)
            )
        )
    }
}

private data class Summary(
    val label: String,
    val count: String,
    val icon: ImageVector,
    val color: Color,
    val detail: String?,
    val onClick: () -> Unit
)

/** Kartu ringkas 2x2 ala "smart list" Pengingat iOS. */
@Composable
private fun SummaryGrid(
    notes: List<Note>,
    reminders: List<Reminder>,
    appear: () -> Float,
    onAll: () -> Unit,
    onPinned: () -> Unit,
    onReminders: () -> Unit,
    onCalendar: () -> Unit
) {
    val c = Ios.colors
    val now = System.currentTimeMillis()
    val active = reminders.filter { it.enabled }
    val next = active.filter { it.triggerAt >= now }.minByOrNull { it.triggerAt }
    val todayCount = active.count { Fmt.isToday(it.triggerAt) }
    val items = listOf(
        Summary("Semua", notes.size.toString(), Icons.AutoMirrored.Filled.Notes, c.gray, null, onAll),
        Summary("Disematkan", notes.count { it.pinned }.toString(), Icons.Filled.PushPin, c.orange, null, onPinned),
        Summary("Hari ini", todayCount.toString(), Icons.Filled.CalendarToday, c.blue, "pengingat", onCalendar),
        Summary(
            "Berikutnya",
            if (next == null) "–" else Fmt.time(next.triggerAt),
            Icons.Filled.Notifications,
            c.red,
            next?.let { "${it.title.ifBlank { "Pengingat" }} · ${Fmt.relativeDay(it.triggerAt)}" },
            onReminders
        )
    )
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp)
            .graphicsLayer {
                val a = appear()
                alpha = a
                translationY = (1f - a) * 24f
            },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { s -> SummaryTile(s, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SummaryTile(s: Summary, modifier: Modifier) {
    val c = Ios.colors
    Column(
        modifier
            .clip(RoundedCornerShape(SectionRadius))
            .background(cellColor())
            .bounceClick(onClick = s.onClick)
            .heightIn(min = 82.dp)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(s.color),
                contentAlignment = Alignment.Center
            ) {
                Icon(s.icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(s.count, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = c.label, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(s.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.secondaryLabel)
        AnimatedVisibility(s.detail != null, enter = fadeIn(), exit = fadeOut()) {
            Text(
                s.detail.orEmpty(),
                fontSize = 12.sp,
                color = c.tertiaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Kartu catatan terbaru (gulir horizontal) dengan pratinjau isi. */
@Composable
private fun RecentCard(note: Note, onClick: () -> Unit) {
    val c = Ios.colors
    Column(
        Modifier
            .width(158.dp)
            .height(170.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cellColor())
            .bounceClick(onClick = onClick)
            .animateContentSize()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(12.dp)
        ) {
            Text(
                note.content.ifBlank { " " }.take(220),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = c.secondaryLabel,
                maxLines = 7,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(c.fill.copy(alpha = c.fill.alpha * 0.6f))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                note.title.ifBlank { "Tanpa judul" },
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(Fmt.noteDate(note.updatedAt), fontSize = 12.sp, color = c.secondaryLabel)
        }
    }
}
