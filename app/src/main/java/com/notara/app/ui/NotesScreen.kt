package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Image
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Note
import com.notara.app.data.NoteInkInfo
import com.notara.app.data.NoteText
import com.notara.app.data.RichText
import com.notara.app.ui.kit.SectionRadius
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BoldSectionHeader
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtSearchField
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.groupedCell
import com.notara.app.ui.kit.rowClick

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
    showVaultShortcut: Boolean = false,
    // v2.8: Tempat sampah.
    onOpenTrash: () -> Unit = {}
) {
    val c = Nt.colors
    val context = LocalContext.current
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val allNotes by vm.allNotes.collectAsStateWithLifecycle()
    val visible by vm.visibleNotes.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val filterOptions by vm.filterOptions.collectAsStateWithLifecycle()
    val attachments by vm.attachments.collectAsStateWithLifecycle()
    val photoCounts = remember(attachments) { attachments.groupingBy { it.noteId }.eachCount() }

    val inkInfo by vm.inkInfo.collectAsStateWithLifecycle()
    val trash by vm.trash.collectAsStateWithLifecycle()

    val notes = allNotes.orEmpty()
    val browsing = query.isBlank() && filter == null
    val count = notes.size

    LargeTitleScreen(
        title = "Catatan",
        plant = SectionPlant.NOTES,
        subtitle = if (count == 0) Fmt.greeting() else "$count catatan",
        bottomPadding = bottomPadding,
        onTitleLongClick = onOpenVault,
        trailing = {
            if (showVaultShortcut) {
                BarIconButton(Icons.Filled.Lock, "Catatan rahasia", onClick = onOpenVault)
            }
            // v1.8: cari di semua data (catatan, pengingat, acara, transaksi).
            BarIconButton(Icons.Filled.Search, "Cari di semua data", onClick = onSearchAll)
            BarIconButton(Icons.Outlined.EditNote, "Catatan baru", onClick = onNewNote)
        }
    ) {
        item(key = "search") {
            NtSearchField(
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
                NtChip("Semua", filter == null, { vm.filter.value = null })
                NtChip("Disematkan", filter == FILTER_PINNED, {
                    vm.filter.value = if (filter == FILTER_PINNED) null else FILTER_PINNED
                })
                filterOptions.forEach { f ->
                    NtChip(f.substringAfter(": "), filter == f, {
                        vm.filter.value = if (filter == f) null else f
                    })
                }
            }
        }

        if (browsing && allNotes != null) {
            // v2.3: kotak ringkasan (Semua/Disematkan/Hari ini/Berikutnya) dibuang: isinya
            // sudah ada di chip di atas dan di Hari ini/Jadwal. Catatan jadi lebih lega.
            val recent = notes.sortedByDescending { it.updatedAt }.take(8)  // daftar kecil, murah
            // v2.8: di koleksi kecil isinya sama persis dengan daftar di bawahnya.
            if (notes.size >= 5) {
                item(key = "continue-title") { BoldSectionHeader("Lanjutkan") }
                item(key = "continue") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recent, key = { "r${it.id}" }) { note ->
                            RecentCard(note, photoCounts[note.id] ?: 0, inkInfo[note.id]) { onOpenNote(note.id) }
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
                    "Belum ada catatan",
                    "Ketuk ikon pena di kanan atas untuk menulis catatan pertama."
                )
            }
            list.isEmpty() -> item(key = "no-result") {
                EmptyState("Tidak ada hasil", "Coba kata kunci atau filter lain.")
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
                            ink = inkInfo[note.id],
                            onOpen = { onOpenNote(note.id) },
                            onTogglePin = { vm.togglePin(note) },
                            onShare = { shareNote(context, note) },
                            onDelete = { vm.delete(note) }
                        )
                    }
                }
            }
        }

        // v2.8: Tempat sampah, hanya muncul bila ada isinya.
        if (browsing && trash.isNotEmpty()) item(key = "trash") {
            Row(
                Modifier.animateItem().padding(top = 22.dp).groupedCell(0, 1)
                    .rowClick(onClick = onOpenTrash).padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Delete, null, tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text("Tempat sampah", fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f))
                Text(trash.size.toString(), fontSize = Nt.size.body, color = c.secondaryLabel)
            }
        }
    }
}

/** Bagikan catatan sebagai teks lewat lembar bagikan Android. */
fun shareNote(context: Context, note: Note) {
    val text = buildString {
        if (note.title.isNotBlank()) append(note.title).append("\n\n")
        append(RichText.plain(note.content))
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
    RichText.parse(note.content.lineSequence().take(30).joinToString("\n")).text.lineSequence()
        .map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: "Tidak ada teks tambahan"

@Composable
private fun NoteRow(
    note: Note,
    modifier: Modifier,
    photoCount: Int,
    ink: NoteInkInfo?,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val c = Nt.colors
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
                            fontSize = Nt.size.body,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(Modifier.padding(top = 2.dp)) {
                        Text(
                            Fmt.noteDate(note.updatedAt),
                            fontSize = Nt.size.callout,
                            color = c.label.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            preview,
                            fontSize = Nt.size.callout,
                            color = c.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // v1.6: progres checklist & jumlah foto ikut tampil. v2.8: satu ikon per isi.
                    val (done, total) = progress
                    val place = listOf(note.folder, note.category).filter { it.isNotBlank() } + note.tagList.map { "#$it" }
                    if (total > 0 || photoCount > 0 || ink != null || place.isNotEmpty()) {
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            NoteBadges(done, total, photoCount, ink)
                            if (place.isNotEmpty()) Text(
                                place.joinToString("  ·  "),
                                fontSize = Nt.size.footnote,
                                color = c.secondaryLabel,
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

/** Ikon kecil isi catatan: centang, foto, coretan, stiker. */
@Composable
private fun NoteBadges(done: Int, total: Int, photos: Int, ink: NoteInkInfo?) {
    val c = Nt.colors
    @Composable
    fun badge(icon: ImageVector, text: String?, label: String, tint: Color = c.secondaryLabel) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(14.dp))
        if (text != null) Text(text, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(start = 3.dp))
        Spacer(Modifier.width(10.dp))
    }
    if (total > 0) badge(Icons.Filled.CheckCircleOutline, "$done/$total", "Checklist", if (done == total) c.green else c.secondaryLabel)
    if (photos > 0) badge(Icons.Outlined.Image, photos.toString(), "Foto")
    if (ink != null && ink.strokes > 0) badge(Icons.Outlined.Draw, null, "Ada coretan")
    if (ink != null && ink.stickers > 0) badge(Icons.Outlined.EmojiEmotions, null, "Ada stiker")
}

/** Kartu catatan terbaru (gulir horizontal) dengan pratinjau isi yang sudah jadi. */
@Composable
private fun RecentCard(note: Note, photos: Int, ink: NoteInkInfo?, onClick: () -> Unit) {
    val c = Nt.colors
    val preview = remember(note.content, c) { previewText(note.content, c.label, c.tertiaryLabel) }
    Column(
        Modifier
            .width(158.dp)
            .height(164.dp)
            .clip(Nt.shape.large)
            .background(cellColor())
            .bounceClick(onClick = onClick)
            .padding(14.dp)
    ) {
        Text(
            note.title.ifBlank { "Tanpa judul" },
            fontSize = Nt.size.callout,
            fontWeight = FontWeight.SemiBold,
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp)) {
            if (preview.isNotEmpty()) Text(
                preview,
                fontSize = Nt.size.caption,
                lineHeight = 17.sp,
                color = c.secondaryLabel,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NoteBadges(0, 0, photos, ink)
            Text(Fmt.noteDate(note.updatedAt), fontSize = Nt.size.caption, color = c.tertiaryLabel, maxLines = 1)
        }
    }
}
