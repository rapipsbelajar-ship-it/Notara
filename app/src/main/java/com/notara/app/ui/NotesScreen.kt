package com.notara.app.ui

import com.notara.app.ui.kit.rowPaper
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.rememberSaveable
import com.notara.app.data.NoteExtras
import com.notara.app.data.NoteHas
import com.notara.app.data.NoteShelf
import com.notara.app.data.NoteSort
import com.notara.app.data.ShelfView
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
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
 * digeser (sematkan, bagikan, hapus) atau ditahan untuk menu. v3.0: folder bertingkat, tampilan kotak,
 * urutan, dan saringan menurut isi.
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
    val folder by vm.folder.collectAsStateWithLifecycle()
    val has by vm.has.collectAsStateWithLifecycle()
    val tag by vm.tag.collectAsStateWithLifecycle()
    val shelf by vm.shelf.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val extras by vm.extras.collectAsStateWithLifecycle()
    val allNotes by vm.allNotes.collectAsStateWithLifecycle()
    val visible by vm.visibleNotes.collectAsStateWithLifecycle()
    val inkInfo by vm.inkInfo.collectAsStateWithLifecycle()
    val trash by vm.trash.collectAsStateWithLifecycle()

    val notes = allNotes.orEmpty()
    val browsing = query.isBlank() && folder == null && has.isEmpty() && tag == null
    val tags = remember(notes) { (notes.map { it.category }.filter { it.isNotBlank() }.distinct().sorted() + notes.flatMap { it.tagList }.distinct().sorted()).distinct().take(24) }
    var tuning by rememberSaveable { mutableStateOf(false) }
    var moving by remember { mutableStateOf<Note?>(null) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = folder != null || has.isNotEmpty() || tag != null) {
        if (has.isNotEmpty() || tag != null) { vm.has.value = emptySet(); vm.tag.value = null } else vm.folder.value = folder?.substringBeforeLast('/', "")?.ifEmpty { null }
    }

    val plusUi by com.notara.app.finance.FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val plusHidden = rememberPlusHidden()
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    val actions = remember(vm, context) {
        NoteRowActions(
            open = onOpenNote, pin = vm::togglePin, favorite = { n, on -> vm.setFavorite(n.id, on) }, move = { moving = it },
            share = { shareNote(context, it) }, delete = vm::delete
        )
    }

    LargeTitleScreen(
        title = folder?.substringAfterLast('/') ?: "Catatan",
        subtitle = folder?.takeIf { '/' in it }?.substringBeforeLast('/')?.replace("/", " / "),
        bottomPadding = bottomPadding,
        onTitleLongClick = onOpenVault,
        leading = if (folder == null) null else ({ BackButton { vm.folder.value = folder?.substringBeforeLast('/', "")?.ifEmpty { null } } }),
        trailing = {
            if (showVaultShortcut) BarIconButton(Icons.Rounded.Lock, "Catatan rahasia", onClick = onOpenVault)
            if (folder != null) BarIconButton(Icons.Rounded.DriveFileRenameOutline, "Ganti nama folder") { renaming = folder }
            if (notes.isNotEmpty()) BarIconButton(Icons.Rounded.Tune, "Tampilan dan saringan", tint = if (has.isEmpty()) c.label else c.accent) { tuning = true }
            BarIconButton(Icons.Rounded.Search, "Cari di semua data", onClick = onSearchAll)
            if (plusHidden) BarIconButton(Icons.Rounded.Add, "Catatan baru", tint = c.accent, onClick = onNewNote)
        }
    ) {
        if (notes.isNotEmpty() || !browsing) item(key = "search") {
            NtSearchField(query, { vm.query.value = it }, Modifier.padding(top = 4.dp, bottom = 12.dp), placeholder = if (folder == null) "Cari di ${notes.size} catatan" else "Cari di folder ini")
        }
        val children = NoteShelf.children(folders, folder)
        if (children.isNotEmpty() || tags.isNotEmpty() || has.isNotEmpty() || notes.any { it.pinned || extras[it.id]?.favorite == true }) item(key = "chips") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NtChip(if (folder == null) "Semua" else "Semua di sini", has.isEmpty() && tag == null, { vm.has.value = emptySet(); vm.tag.value = null })
                val quick = buildList {
                    if (NoteHas.FAVORITE in has || notes.any { extras[it.id]?.favorite == true }) add(NoteHas.FAVORITE)
                    if (NoteHas.PINNED in has || notes.any { it.pinned }) add(NoteHas.PINNED)
                    addAll(has.filter { it != NoteHas.FAVORITE && it != NoteHas.PINNED })
                }
                quick.forEach { h -> NtChip(h.label, h in has, { vm.has.value = if (h in has) has - h else has + h }) }
                children.forEach { f -> NtChip(f.name, false, { vm.folder.value = f.path }, icon = Icons.Rounded.FolderOpen) }
                tags.forEach { t -> NtChip("#$t", tag == t, { vm.tag.value = if (tag == t) null else t }) }
            }
        }

        // Lembar yang terakhir disentuh. Di koleksi kecil isinya sama dengan daftar di bawahnya, jadi tidak tampil.
        if (browsing && !shelf.grid && shelf.sort == NoteSort.EDITED && visible != null && notes.size >= RECENT_FROM) {
            val recent = notes.sortedByDescending { it.updatedAt }.take(6)
            item(key = "continue-title") { PageHeader("Lanjutkan") }
            item(key = "continue") {
                LazyRow(contentPadding = PaddingValues(horizontal = Nt.space.sheet), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recent, key = { "r${it.id}" }) { note -> NoteCard(note, extras[note.id] ?: NoteExtras.NONE, inkInfo[note.id], Modifier.width(150.dp), actions, menu = false) }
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
                EmptyState("Tidak ketemu", if (has.isNotEmpty() || tag != null) "Belum ada catatan yang cocok dengan saringan ini." else "Coba kata lain, atau cari di semua data lewat kaca pembesar di atas.")
            }
            else -> {
                val byDate = query.isBlank() && shelf.sort != NoteSort.TITLE
                val groups: List<Pair<String, List<Note>>> = buildList {
                    val pinned = if (query.isBlank() && NoteHas.PINNED !in has) list.filter { it.pinned } else emptyList()
                    val others = if (pinned.isEmpty()) list else list.filterNot { it.pinned }
                    if (pinned.isNotEmpty()) add("Disematkan" to pinned)
                    if (byDate) others.groupBy { Fmt.noteGroup(if (shelf.sort == NoteSort.CREATED) it.createdAt else it.updatedAt) }.forEach { (k, v) -> add(k to v) }
                    else if (others.isNotEmpty()) add((if (query.isBlank()) "${others.size} catatan" else "${others.size} hasil") to others)
                }
                groups.forEach { (header, groupNotes) ->
                    item(key = "h-$header") { SectionHeader(header, Modifier.animateItem()) }
                    if (shelf.grid) {
                        val columns = if (wide) 3 else 2
                        itemsIndexed(groupNotes.chunked(columns), key = { _, r -> "g${r.first().id}" }) { _, row ->
                            Row(Modifier.animateItem().fillMaxWidth().padding(horizontal = Nt.space.sheet, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { note -> NoteCard(note, extras[note.id] ?: NoteExtras.NONE, inkInfo[note.id], Modifier.weight(1f), actions, menu = true) }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else itemsIndexed(groupNotes, key = { _, n -> "n${n.id}" }) { index, note ->
                        NoteRow(
                            note = note, extra = extras[note.id] ?: NoteExtras.NONE, ink = inkInfo[note.id], showFolder = folder == null || NoteShelf.clean(note.folder) != folder, actions = actions,
                            modifier = Modifier.animateItem().then(if (index > 0) Modifier.topDivider(Nt.space.page) else Modifier)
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
    if (tuning) ShelfSheet(shelf, has, onShelf = vm::setShelf, onHas = { vm.has.value = it }) { tuning = false }
    moving?.let { n -> FolderSheet(NoteShelf.clean(n.folder), folders, onPick = { vm.moveTo(n, it); moving = null }) { moving = null } }
    renaming?.let { from ->
        var name by rememberSaveable(from) { mutableStateOf(from) }
        NtDialog("Ganti nama folder", { renaming = null }, confirmText = "Simpan", confirmEnabled = NoteShelf.clean(name).let { it.isNotEmpty() && it != from }, onConfirm = { vm.renameFolder(from, name); renaming = null }) {
            DialogField(name, { name = it.take(120) }, "mis. Sekolah/Matematika")
            Text("Catatan dan subfolder di dalamnya ikut pindah.", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** Yang bisa dilakukan pada satu catatan dari daftar. */
@Immutable
private class NoteRowActions(
    val open: (Long) -> Unit, val pin: (Note) -> Unit, val favorite: (Note, Boolean) -> Unit, val move: (Note) -> Unit, val share: (Note) -> Unit, val delete: (Note) -> Unit
)

@Composable
private fun NoteRowActions.menu(note: Note, x: NoteExtras): List<MenuAction> = listOfNotNull(
    MenuAction(if (note.pinned) "Lepas sematan" else "Sematkan", if (note.pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin) { pin(note) },
    MenuAction(if (x.favorite) "Keluarkan dari favorit" else "Jadikan favorit", if (x.favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline) { favorite(note, !x.favorite) },
    MenuAction("Pindah folder", Icons.Rounded.FolderOpen) { move(note) },
    if (x.locked) null else MenuAction("Bagikan", Icons.Rounded.Share) { share(note) },
    MenuAction("Hapus", Icons.Rounded.Delete, destructive = true) { delete(note) }
)

/** Tampilan, urutan, dan saringan menurut isi. */
@Composable
private fun ShelfSheet(view: ShelfView, has: Set<NoteHas>, onShelf: (ShelfView) -> Unit, onHas: (Set<NoteHas>) -> Unit, onDismiss: () -> Unit) {
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            SheetTitle("Tampilan catatan")
            NtSegmented(listOf("Daftar", "Kotak"), if (view.grid) 1 else 0, { onShelf(view.copy(grid = it == 1)) }, Modifier.padding(horizontal = Nt.space.page, vertical = 8.dp))
            NtSection(header = "Urutkan") {
                NoteSort.entries.forEachIndexed { i, s ->
                    if (i > 0) SectionDivider()
                    NtRow(s.label, trailing = { CheckCircle(view.sort == s, null) }, onClick = { onShelf(view.copy(sort = s)) })
                }
            }
            PageHeader("Hanya yang berisi", action = if (has.isEmpty()) null else "Hapus", onAction = { onHas(emptySet()) })
            Chips { NoteHas.entries.forEach { h -> NtChip(h.label, h in has, { onHas(if (h in has) has - h else has + h) }) } }
        }
    }
}

/** Pilih folder tujuan, atau tulis yang baru. "Sekolah/Matematika" membuat folder di dalam folder. */
@Composable
fun FolderSheet(current: String, folders: List<NoteShelf.Folder>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val c = Nt.colors
    var fresh by rememberSaveable { mutableStateOf("") }
    NtSheet(onDismissRequest = onDismiss) {
        SheetHeader("Pindah folder", confirmText = "Buat", confirmEnabled = NoteShelf.clean(fresh).isNotEmpty(), onCancel = onDismiss, onConfirm = { onPick(NoteShelf.clean(fresh)) })
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            NtSection(footer = "Pakai garis miring untuk folder di dalam folder, misalnya Sekolah/Matematika.") { CellTextField(fresh, { fresh = it.take(120) }, "Folder baru") }
            NtSection {
                NtRow("Tanpa folder", trailing = { if (current.isEmpty()) Icon(Icons.Rounded.Check, "Dipilih", tint = c.accent) }, onClick = { onPick("") })
                folders.forEach { f ->
                    SectionDivider((16 + 18 * f.depth).dp)
                    NtRow(f.name, Modifier.padding(start = (18 * f.depth).dp), icon = Icons.Rounded.FolderOpen, value = "${f.count}", trailing = { if (f.path == current) Icon(Icons.Rounded.Check, "Dipilih", tint = c.accent) }, onClick = { onPick(f.path) })
                }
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
private fun NoteRow(note: Note, extra: NoteExtras, ink: NoteInkInfo?, showFolder: Boolean, actions: NoteRowActions, modifier: Modifier) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val locked = extra.locked
    // v1.9: pratinjau & progres checklist dihitung sekali per isi catatan. Isi yang terkunci tidak pernah dibaca di sini.
    val preview = remember(note.content, locked) { if (locked) "Terkunci" else notePreview(note) }
    val progress = remember(note.content, locked) { if (locked) 0 to 0 else NoteText.checklistProgress(note.content) }
    Box(modifier) {
        SwipeRow(
            startActions = listOf(SwipeAction(if (note.pinned) "Lepas" else "Sematkan", Icons.Rounded.PushPin, c.accent) { actions.pin(note) }),
            endActions = listOfNotNull(
                SwipeAction("Hapus", Icons.Rounded.Delete, c.red) { actions.delete(note) },
                if (locked) null else SwipeAction("Bagikan", Icons.Rounded.Share, c.blue) { actions.share(note) }
            )
        ) {
            Column(
                Modifier.fillMaxWidth().background(rowPaper()).rowClick(onLongClick = { menu = true }, onClick = { actions.open(note.id) })
                    .padding(horizontal = Nt.space.page, vertical = 13.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        note.title.ifBlank { "Tanpa judul" }, style = Nt.text.own, color = if (note.title.isBlank()) c.secondaryLabel else c.label,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    if (extra.favorite) Icon(Icons.Rounded.Star, "Favorit", tint = c.orange, modifier = Modifier.padding(start = 8.dp).size(16.dp))
                    if (note.pinned) Icon(Icons.Rounded.PushPin, "Disematkan", tint = c.accent, modifier = Modifier.padding(start = 8.dp).size(15.dp))
                }
                Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (locked) Icon(Icons.Rounded.Lock, null, tint = c.secondaryLabel, modifier = Modifier.padding(end = 6.dp).size(14.dp))
                    Text(preview, fontSize = Nt.size.callout, color = c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                // Cukup kapan, di mana, dan isinya apa. Tag dan alamat lengkap folder ada di dalam catatannya.
                val place = NoteShelf.clean(note.folder).substringAfterLast('/').ifEmpty { note.category }.takeIf { showFolder && it.isNotBlank() }
                Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Fmt.noteDate(note.updatedAt) + if (place == null) "" else " · $place", fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(12.dp))
                    NoteBadges(progress.first, progress.second, extra, ink)
                }
            }
        }
        NtContextMenu(expanded = menu, onDismiss = { menu = false }, actions = actions.menu(note, extra))
    }
}

/** Ikon kecil isi catatan: centang, foto, rekaman, coretan, stiker. */
@Composable
private fun NoteBadges(done: Int, total: Int, x: NoteExtras, ink: NoteInkInfo?) {
    val c = Nt.colors
    @Composable
    fun badge(icon: ImageVector, text: String?, label: String, tint: Color = c.secondaryLabel) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(14.dp))
        if (text != null) Text(text, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(start = 3.dp))
        Spacer(Modifier.width(10.dp))
    }
    if (total > 0) badge(Icons.Rounded.CheckCircleOutline, "$done/$total", "Checklist", if (done == total) c.green else c.secondaryLabel)
    if (x.photos > 0) badge(Icons.Outlined.Image, null, "${x.photos} foto")
    if (x.voices > 0) badge(Icons.Outlined.Mic, null, "Ada rekaman")
    if (ink != null && ink.strokes > 0) badge(Icons.Outlined.Draw, null, "Ada coretan")
    if (ink != null && ink.stickers > 0 && x.photos == 0) badge(Icons.Outlined.EmojiEmotions, null, "Ada stiker")
}

/** Lembar kecil catatan dengan isi yang sudah jadi. Dipakai di "Lanjutkan" dan tampilan kotak. */
@Composable
private fun NoteCard(note: Note, extra: NoteExtras, ink: NoteInkInfo?, modifier: Modifier, actions: NoteRowActions, menu: Boolean) {
    val c = Nt.colors
    var open by remember { mutableStateOf(false) }
    val locked = extra.locked
    val preview = remember(note.content, c, locked) { if (locked) null else previewText(note.content.take(600), c.label, c.tertiaryLabel) }
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().height(176.dp).bounceClick(onLongClick = if (menu) ({ open = true }) else null, onClick = { actions.open(note.id) })
                .clip(Nt.shape.medium).background(c.cell).border(1.dp, c.separator, Nt.shape.medium).padding(14.dp)
        ) {
            Row {
                Text(note.title.ifBlank { "Tanpa judul" }, style = Nt.text.own, fontSize = Nt.size.body, color = if (note.title.isBlank()) c.secondaryLabel else c.label, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (menu && extra.favorite) Icon(Icons.Rounded.Star, "Favorit", tint = c.orange, modifier = Modifier.padding(start = 6.dp, top = 3.dp).size(14.dp))
                if (menu && note.pinned) Icon(Icons.Rounded.PushPin, "Disematkan", tint = c.accent, modifier = Modifier.padding(start = 6.dp, top = 3.dp).size(14.dp))
            }
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp)) {
                if (locked) Icon(Icons.Rounded.Lock, "Terkunci", tint = c.secondaryLabel, modifier = Modifier.size(18.dp))
                else if (!preview.isNullOrEmpty()) Text(preview, fontSize = Nt.size.caption, color = c.secondaryLabel, maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                NoteBadges(0, 0, extra, ink)
                Text(Fmt.noteDate(note.updatedAt), fontSize = Nt.size.caption, color = c.secondaryLabel, maxLines = 1)
            }
        }
        if (menu) NtContextMenu(expanded = open, onDismiss = { open = false }, actions = actions.menu(note, extra))
    }
}
