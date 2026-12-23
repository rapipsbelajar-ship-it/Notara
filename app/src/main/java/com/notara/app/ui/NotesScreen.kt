package com.notara.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Note
import com.notara.app.data.NoteInkInfo
import com.notara.app.data.NoteText
import com.notara.app.data.RichText
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtSearchField
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

/**
 * Daftar catatan di atas kertas: judul serif, dua baris isi, dan garis tipis di antaranya. Baris bisa
 * digeser (sematkan, bagikan, hapus) atau ditahan untuk menu.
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

    val plusUi by com.notara.app.finance.FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val plusHidden = rememberPlusHidden()

    LargeTitleScreen(
        title = "Catatan",
        bottomPadding = bottomPadding,
        onTitleLongClick = onOpenVault,
        trailing = {
            if (showVaultShortcut) BarIconButton(Icons.Rounded.Lock, "Catatan rahasia", onClick = onOpenVault)
            BarIconButton(Icons.Rounded.Search, "Cari di semua data", onClick = onSearchAll)
            if (plusHidden) BarIconButton(Icons.Rounded.Add, "Catatan baru", tint = c.accent, onClick = onNewNote)
        }
    ) {
        if (notes.isNotEmpty() || !browsing) item(key = "search") {
            NtSearchField(query, { vm.query.value = it }, Modifier.padding(top = 4.dp, bottom = 12.dp), placeholder = "Cari di ${notes.size} catatan")
        }
        if (filterOptions.isNotEmpty() || notes.any { it.pinned } || filter != null) item(key = "chips") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NtChip("Semua", filter == null, { vm.filter.value = null })
                NtChip("Disematkan", filter == FILTER_PINNED, { vm.filter.value = if (filter == FILTER_PINNED) null else FILTER_PINNED })
                filterOptions.forEach { f -> NtChip(f.substringAfter(": "), filter == f, { vm.filter.value = if (filter == f) null else f }) }
            }
        }

        // Lembar yang terakhir disentuh. Di koleksi kecil isinya sama dengan daftar di bawahnya, jadi tidak tampil.
        if (browsing && allNotes != null && notes.size >= RECENT_FROM) {
            val recent = notes.sortedByDescending { it.updatedAt }.take(6)
            item(key = "continue-title") { PageHeader("Lanjutkan") }
            item(key = "continue") {
                LazyRow(contentPadding = PaddingValues(horizontal = Nt.space.sheet), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recent, key = { "r${it.id}" }) { note -> RecentCard(note, photoCounts[note.id] ?: 0, inkInfo[note.id]) { onOpenNote(note.id) } }
                }
            }
        }

        val list = visible
        when {
            list == null -> Unit
            notes.isEmpty() -> item(key = "empty") {
                EmptyState("Halaman pertama masih kosong", "Tulis apa saja: daftar belanja, rangkuman, atau ide yang lewat.", action = "Tulis catatan", onAction = onNewNote)
            }
            list.isEmpty() -> item(key = "no-result") {
                EmptyState("Tidak ketemu", "Coba kata lain, atau cari di semua data lewat kaca pembesar di atas.")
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
                    item(key = "h-$header") { SectionHeader(header, Modifier.animateItem()) }
                    itemsIndexed(groupNotes, key = { _, n -> "n${n.id}" }) { index, note ->
                        NoteRow(
                            note = note,
                            modifier = Modifier.animateItem().then(if (index > 0) Modifier.topDivider(Nt.space.page) else Modifier),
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

        // Hanya muncul bila ada isinya.
        if (browsing && trash.isNotEmpty()) item(key = "trash") {
            Row(
                Modifier.animateItem().padding(top = 26.dp).fillMaxWidth().rowClick(onClick = onOpenTrash).padding(horizontal = Nt.space.page, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Delete, null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Tempat sampah", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.weight(1f))
                Text(trash.size.toString(), style = Nt.text.number, fontSize = Nt.size.callout, color = c.secondaryLabel)
            }
        }
    }
}

private const val RECENT_FROM = 7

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

/** Awal isi catatan tanpa tanda markdown, untuk pratinjau dua baris. */
fun notePreview(note: Note): String =
    RichText.parse(note.content.take(1_200).lineSequence().take(30).joinToString("\n")).text.lineSequence()
        .map { it.trim() }.filter { it.isNotEmpty() }.take(3)
        .fold(StringBuilder()) { out, line -> if (out.isNotEmpty()) out.append(if (out.last() in ".,:;!?") " " else " · "); out.append(line) }.take(220).toString().ifEmpty { "Tidak ada teks" }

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
                    Icons.Rounded.PushPin,
                    c.accent,
                    onTogglePin
                )
            ),
            endActions = listOf(
                SwipeAction("Hapus", Icons.Rounded.Delete, c.red, onDelete),
                SwipeAction("Bagikan", Icons.Rounded.Share, c.blue, onShare)
            )
        ) {
            Column(
                Modifier.fillMaxWidth().background(c.groupedBackground).rowClick(onLongClick = { menu = true }, onClick = onOpen)
                    .padding(horizontal = Nt.space.page, vertical = 13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        note.title.ifBlank { "Tanpa judul" }, style = Nt.text.own, color = if (note.title.isBlank()) c.secondaryLabel else c.label,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    if (note.pinned) Icon(Icons.Rounded.PushPin, "Disematkan", tint = c.accent, modifier = Modifier.padding(start = 8.dp).size(15.dp))
                }
                Text(preview, fontSize = Nt.size.callout, color = c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                val (done, total) = progress
                val place = listOf(note.folder, note.category).filter { it.isNotBlank() } + note.tagList.map { "#$it" }
                Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Fmt.noteDate(note.updatedAt), fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    Spacer(Modifier.width(12.dp))
                    NoteBadges(done, total, photoCount, ink)
                    if (place.isNotEmpty()) Text(place.joinToString("  "), fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        NtContextMenu(
            expanded = menu,
            onDismiss = { menu = false },
            actions = listOf(
                MenuAction(
                    if (note.pinned) "Lepas sematan" else "Sematkan",
                    if (note.pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin,
                    onClick = onTogglePin
                ),
                MenuAction("Bagikan", Icons.Rounded.Share, onClick = onShare),
                MenuAction("Hapus", Icons.Rounded.Delete, destructive = true, onClick = onDelete)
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
    if (total > 0) badge(Icons.Rounded.CheckCircleOutline, "$done/$total", "Checklist", if (done == total) c.green else c.secondaryLabel)
    if (photos > 0) badge(Icons.Outlined.Image, photos.toString(), "Foto")
    if (ink != null && ink.strokes > 0) badge(Icons.Outlined.Draw, null, "Ada coretan")
    if (ink != null && ink.stickers > 0) badge(Icons.Outlined.EmojiEmotions, null, "Ada stiker")
}

/** Lembar kecil catatan terbaru dengan isi yang sudah jadi. */
@Composable
private fun RecentCard(note: Note, photos: Int, ink: NoteInkInfo?, onClick: () -> Unit) {
    val c = Nt.colors
    val preview = remember(note.content, c) { previewText(note.content.take(600), c.label, c.tertiaryLabel) }
    Column(
        Modifier.width(150.dp).height(176.dp).bounceClick(onClick = onClick).clip(Nt.shape.medium).background(c.cell).border(1.dp, c.separator, Nt.shape.medium).padding(14.dp)
    ) {
        Text(note.title.ifBlank { "Tanpa judul" }, style = Nt.text.own, fontSize = Nt.size.body, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp)) {
            if (preview.isNotEmpty()) Text(preview, fontSize = Nt.size.caption, color = c.secondaryLabel, maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            NoteBadges(0, 0, photos, ink)
            Text(Fmt.noteDate(note.updatedAt), fontSize = Nt.size.caption, color = c.secondaryLabel, maxLines = 1)
        }
    }
}
