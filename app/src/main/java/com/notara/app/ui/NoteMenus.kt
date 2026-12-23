package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CoPresent
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Code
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.NoteTemplate
import com.notara.app.data.NoteVersionInfo
import com.notara.app.data.Notebook
import com.notara.app.data.RichText
import com.notara.app.data.UserTemplate
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

/** Satu pilihan berbentuk petak: ikon di atas, nama di bawah. */
class Tile(val icon: ImageVector, val label: String, val on: Boolean = false, val onClick: () -> Unit)

/** Petak-petak pilihan, [columns] sebaris. */
@Composable
fun TileGrid(tiles: List<Tile>, columns: Int = 4, modifier: Modifier = Modifier) {
    val c = Nt.colors
    Column(modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet), Arrangement.spacedBy(8.dp)) {
        tiles.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { t ->
                    Column(
                        Modifier.weight(1f).heightIn(min = 78.dp).clip(Nt.shape.medium).background(if (t.on) c.accentWash else com.notara.app.ui.kit.cellColor())
                            .bounceClick(onClick = t.onClick).padding(horizontal = 4.dp, vertical = 11.dp),
                        Arrangement.Center, Alignment.CenterHorizontally
                    ) {
                        Icon(t.icon, null, tint = if (t.on) c.accent else c.label, modifier = Modifier.size(24.dp))
                        Text(t.label, fontSize = Nt.size.caption, color = if (t.on) c.accent else c.label, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

class PhotoSources(val onGallery: () -> Unit, val onCamera: () -> Unit, val onSystem: () -> Unit, val onBoard: () -> Unit)

/** Semua yang bisa disisipkan ke halaman, dikelompokkan. */
@Composable
fun InsertSheet(photos: PhotoSources, onTool: (EditorTool) -> Unit, onTemplates: () -> Unit, onDismiss: () -> Unit) {
    fun tool(t: EditorTool) = Tile(t.icon, t.label) { onDismiss(); onTool(t) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 26.dp)) {
            SheetTitle("Sisipkan")
            TileGrid(listOf(
                Tile(Icons.Rounded.PhotoLibrary, "Galeri") { onDismiss(); photos.onGallery() }, Tile(Icons.Rounded.PhotoCamera, "Kamera") { onDismiss(); photos.onCamera() },
                Tile(Icons.Rounded.Image, "Foto lewat sistem") { onDismiss(); photos.onSystem() }, tool(EditorTool.VOICE), tool(EditorTool.DICTATE),
                Tile(Icons.Rounded.CoPresent, "Papan tulis") { onDismiss(); photos.onBoard() }
            ))
            SectionHeader("Isi")
            TileGrid(listOf(tool(EditorTool.TABLE), tool(EditorTool.MATH), tool(EditorTool.STICKER), tool(EditorTool.DIVIDER)))
            SectionHeader("Tulisan")
            TileGrid(listOf(tool(EditorTool.LINK), tool(EditorTool.NOTE), tool(EditorTool.BLOCK), Tile(Icons.Rounded.Dashboard, "Template") { onDismiss(); onTemplates() }))
        }
    }
}

/** Yang bisa dilakukan pada catatan yang sedang dibuka. */
class NoteMenuActions(
    val onRead: () -> Unit, val onFocus: () -> Unit, val onFind: () -> Unit, val onInfo: () -> Unit, val onVersions: () -> Unit, val onFavorite: () -> Unit, val onLock: () -> Unit,
    val onTemplate: () -> Unit, val onExport: () -> Unit, val onDelete: () -> Unit
)

@Composable
fun NoteMenuSheet(session: NoteSession, favorite: Boolean, locked: Boolean, reading: Boolean, extra: List<Tile>, actions: NoteMenuActions, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    val rich = session.editor.rich
    val words = remember(rich) { countWords(rich.text) }
    fun then(run: () -> Unit): () -> Unit = { onDismiss(); run() }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp)) {
            TileGrid(listOf(
                Tile(if (session.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, if (session.pinned) "Disematkan" else "Sematkan", session.pinned) { haptics.tick(); session.pinned = !session.pinned },
                Tile(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorit", favorite) { haptics.tick(); actions.onFavorite() },
                Tile(Icons.Rounded.MenuBook, if (reading) "Mode tulis" else "Mode baca", reading, then(actions.onRead)),
                Tile(Icons.Rounded.CenterFocusStrong, "Mode fokus", false, then(actions.onFocus))
            ))
            NtSection {
                NtRow("Info, folder, dan tag", icon = Icons.Rounded.Info, value = "$words kata", chevron = true, onClick = then(actions.onInfo))
                SectionDivider(56.dp)
                NtRow("Cari dan ganti", icon = Icons.Rounded.Search, onClick = then(actions.onFind))
                SectionDivider(56.dp)
                extra.forEach { x ->
                    NtRow(x.label, icon = x.icon, chevron = true, onClick = x.onClick)
                    SectionDivider(56.dp)
                }
                NtRow("Riwayat versi", icon = Icons.Rounded.History, chevron = true, onClick = then(actions.onVersions))
                SectionDivider(56.dp)
                NtRow(if (locked) "Lepas kunci catatan" else "Kunci catatan ini", icon = if (locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock, onClick = then(actions.onLock))
                SectionDivider(56.dp)
                NtRow("Simpan sebagai template", icon = Icons.Rounded.Dashboard, onClick = then(actions.onTemplate))
                if (session.progress.second > 0) {
                    SectionDivider(56.dp)
                    NtRow("Hapus semua centang", icon = Icons.Rounded.CheckCircleOutline, onClick = then { session.editor.uncheckAll(); haptics.tap() })
                    SectionDivider(56.dp)
                    NtRow("Pindah yang selesai ke bawah", icon = Icons.Rounded.Checklist, onClick = then { session.editor.checkedToBottom(); haptics.tap() })
                }
            }
            NtSection {
                NtRow("Bagikan atau ekspor", icon = Icons.Rounded.IosShare, chevron = true, onClick = then(actions.onExport))
                SectionDivider(56.dp)
                NtRow("Hapus catatan", icon = Icons.Rounded.Delete, iconColor = Nt.colors.red, titleColor = Nt.colors.red, onClick = then(actions.onDelete))
            }
        }
    }
}

enum class ExportKind(val label: String, val detail: String, val icon: ImageVector) {
    TEXT("Teks", "Tulisannya saja, untuk pesan atau email", Icons.Rounded.TextSnippet),
    PDF("PDF", "Sama seperti halamannya, lengkap dengan gambar dan coretan", Icons.Rounded.PictureAsPdf),
    MARKDOWN("Markdown", "File .md dengan judul, daftar, dan tabel", Icons.Rounded.Code),
    TXT("File TXT", "File teks biasa", Icons.Rounded.Description)
}

@Composable
fun ExportSheet(busy: Boolean, onDismiss: () -> Unit, onPick: (ExportKind) -> Unit) {
    NtSheet(onDismissRequest = onDismiss, dismissable = !busy) {
        SheetTitle("Bagikan atau ekspor", if (busy) "Menyiapkan file…" else null)
        NtSection(Modifier.padding(bottom = 26.dp)) {
            ExportKind.entries.forEachIndexed { i, k ->
                if (i > 0) SectionDivider(56.dp)
                NtRow(k.label, subtitle = k.detail, icon = k.icon, enabled = !busy, onClick = { onPick(k) })
            }
        }
    }
}

/** Atur alat yang tampil di bilah cepat dan urutannya. */
@Composable
fun ToolsSheet(choices: EditorChoices, onDismiss: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val used = choices.tools
    val rest = EditorTool.entries.filter { it !in used }
    NtSheet(onDismissRequest = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { SheetTitle("Bilah alat", "Pilih yang paling sering kamu pakai, maksimal ${EditorTool.MAX}. Yang lain tetap ada di Aa dan +.") }
            if (used != EditorTool.DEFAULT) BarTextButton("Kembalikan") { haptics.tap(); choices.setTools(EditorTool.DEFAULT) }
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(bottom = 20.dp)) {
            itemsIndexed(used, key = { _, t -> t.key }) { i, t ->
                Row(Modifier.fillMaxWidth().animateItem().padding(start = Nt.space.page, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon, null, tint = c.accent, modifier = Modifier.size(22.dp))
                    Text(t.label, fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
                    fun move(by: Int) { haptics.tick(); choices.setTools(used.toMutableList().apply { add(i + by, removeAt(i)) }) }
                    BarIconButton(Icons.Rounded.KeyboardArrowUp, "Naikkan ${t.label}", enabled = i > 0) { move(-1) }
                    BarIconButton(Icons.Rounded.KeyboardArrowDown, "Turunkan ${t.label}", enabled = i < used.size - 1) { move(1) }
                    BarIconButton(Icons.Rounded.CheckCircle, "Lepas ${t.label}", tint = c.accent) { haptics.tick(); choices.setTools(used - t) }
                }
            }
            item(key = "rest") { SectionHeader("Belum dipakai") }
            items(rest, key = { it.key }) { t ->
                val full = used.size >= EditorTool.MAX
                Row(Modifier.fillMaxWidth().animateItem().rowClick(enabled = !full) { haptics.tick(); choices.setTools(used + t) }.padding(start = Nt.space.page, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(t.icon, null, tint = c.secondaryLabel, modifier = Modifier.size(22.dp))
                    Text(t.label, fontSize = Nt.size.body, color = if (full) c.tertiaryLabel else c.label, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
                    Box(Modifier.size(44.dp), Alignment.Center) { Icon(Icons.Rounded.RadioButtonUnchecked, null, tint = c.tertiaryLabel, modifier = Modifier.size(23.dp)) }
                }
            }
        }
    }
}

/** Kerangka bawaan dan buatan sendiri. */
@Composable
fun TemplateSheet(own: List<UserTemplate>, onDelete: (UserTemplate) -> Unit, onDismiss: () -> Unit, onOwn: (UserTemplate) -> Unit, onPick: (NoteTemplate) -> Unit) {
    var removing by remember { mutableStateOf<UserTemplate?>(null) }
    NtSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            item { SheetTitle("Template", "Kerangka siap isi. Di catatan yang sudah berisi, templatenya ditambahkan di kursor.") }
            if (own.isNotEmpty()) item { SectionHeader("Buatanmu") }
            items(own, key = { "own${it.id}" }) { t ->
                Row(Modifier.fillMaxWidth().rowClick { onOwn(t) }.topDivider(Nt.space.page).padding(start = Nt.space.page, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t.name, fontSize = Nt.size.body, color = Nt.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
                    BarIconButton(Icons.Rounded.DeleteOutline, "Hapus template ${t.name}", tint = Nt.colors.secondaryLabel) { removing = t }
                }
            }
            item { SectionHeader("Bawaan") }
            items(NoteTemplate.entries, key = { it.name }) { t ->
                Column(Modifier.fillMaxWidth().rowClick { onPick(t) }.topDivider(Nt.space.page).padding(horizontal = Nt.space.page, vertical = 11.dp)) {
                    Text(t.label, fontSize = Nt.size.body, color = Nt.colors.label)
                    Text(t.detail, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel)
                }
            }
        }
    }
    removing?.let { t -> NtAlert("Hapus template ${t.name}?", "Catatan yang pernah dibuat darinya tidak berubah.", confirmText = "Hapus template", destructive = true, onConfirm = { onDelete(t) }, onDismiss = { removing = null }) }
}

/** Isi lama catatan ini. Ketuk untuk melihatnya, lalu kembalikan bila perlu. */
@Composable
fun VersionsSheet(versions: List<NoteVersionInfo>?, onDismiss: () -> Unit, onRestore: (NoteVersionInfo) -> Unit) {
    val c = Nt.colors
    var open by remember { mutableStateOf<NoteVersionInfo?>(null) }
    val v = open
    NtSheet(onDismissRequest = onDismiss) {
        if (v == null) {
            SheetTitle("Riwayat versi", "Notara menyimpan sampai ${Notebook.MAX_VERSIONS} versi terakhir selama kamu menulis.")
            when {
                versions == null -> Box(Modifier.height(120.dp))
                versions.isEmpty() -> Text("Belum ada versi lama. Versi pertama tersimpan setelah catatan ini diubah lagi nanti.", fontSize = Nt.size.body, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 24.dp))
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    items(versions, key = { it.id }) { x ->
                        val words = remember(x.id) { countWords(x.content) }
                        NtRow(
                            Fmt.capitalized(Fmt.mediumDate(x.createdAt)) + ", " + Fmt.time(x.createdAt), chevron = true, modifier = Modifier.topDivider(16.dp), onClick = { open = x },
                            subtitle = "$words kata" + when (x.reason) { Notebook.RESTORE -> " · sebelum versi lama dikembalikan"; Notebook.SYNC -> " · sebelum diganti dari laptop"; else -> "" }
                        )
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(Icons.Rounded.Close, "Kembali ke daftar versi", Modifier.padding(start = 8.dp)) { open = null }
                Text(Fmt.mediumDate(v.createdAt) + ", " + Fmt.time(v.createdAt), fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f).padding(start = 6.dp))
                BarTextButton("Kembalikan", bold = true) { onRestore(v) }
            }
            Column(Modifier.padding(horizontal = Nt.space.sheet, vertical = 8.dp).fillMaxWidth().heightIn(max = 460.dp).clip(Nt.shape.medium).background(c.background).verticalScroll(rememberScrollState()).padding(18.dp)) {
                if (v.title.isNotBlank()) Text(v.title, style = Nt.text.own, color = c.label, modifier = Modifier.padding(bottom = 8.dp))
                Text(remember(v.id) { RichText.plain(v.content).take(20_000) }.ifBlank { "Hanya coretan atau gambar" }, fontSize = Nt.size.body, color = c.label)
            }
            Text("Isi yang sekarang disimpan dulu sebagai versi, jadi kamu selalu bisa kembali.", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 10.dp))
        }
        Box(Modifier.height(20.dp))
    }
}
