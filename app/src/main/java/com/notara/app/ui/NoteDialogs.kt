package com.notara.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.media.PhotoReader
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.GrowIndicator
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtSearchField
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

/** Alamat catatan lain di dalam tautan. */
object NoteLinks {
    const val PREFIX = "notara:note/"
    fun to(id: Long) = PREFIX + id
    fun idOf(url: String): Long? = if (url.startsWith(PREFIX)) url.removePrefix(PREFIX).toLongOrNull() else null

    /** Rapikan alamat yang diketik orang; null = bukan alamat yang bisa dibuka. */
    fun clean(typed: String): String? {
        val t = typed.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() || it == '(' || it == ')' }) return null
        val low = t.lowercase()
        return when {
            low.startsWith("https://") || low.startsWith("http://") || low.startsWith("mailto:") || low.startsWith("tel:") || t.startsWith(PREFIX) -> t
            Regex("[^@/]+@[^@/]+\\.[a-z]{2,}", RegexOption.IGNORE_CASE).matches(t) -> "mailto:$t"
            Regex("\\+?[0-9-]{7,16}").matches(t) -> "tel:$t"
            '.' in t.substringBefore('/') && !t.startsWith(".") -> "https://$t"
            else -> null
        }
    }

    fun open(context: Context, url: String) {
        if (clean(url) == null) return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Tidak ada aplikasi untuk membuka tautan ini", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Kolom isian di dalam dialog. */
@Composable
fun DialogField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), singleLine: Boolean = true) {
    val c = Nt.colors
    Box(modifier.padding(top = 10.dp).fillMaxWidth().clip(Nt.shape.small).background(c.fill).padding(horizontal = 14.dp, vertical = 13.dp)) {
        if (value.isEmpty()) Text(placeholder, fontSize = Nt.size.body, color = c.tertiaryLabel)
        BasicTextField(
            value, onChange, Modifier.fillMaxWidth(), singleLine = singleLine, textStyle = TextStyle(fontSize = Nt.size.body, color = c.label, fontFamily = Nt.font.sans),
            cursorBrush = SolidColor(c.accent), keyboardOptions = keyboard
        )
    }
}

@Composable
fun CaptionDialog(initial: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    NtDialog("Keterangan", onDismiss, confirmText = "Simpan", onConfirm = { onDone(text.trim().replace('\n', ' ').take(200)) }) {
        DialogField(text, { text = it }, "mis. Bagan daur air")
    }
}

/** Alamat untuk teks terpilih, atau tautan baru dengan tulisannya. */
@Composable
fun LinkDialog(current: String, needsLabel: Boolean, onDismiss: () -> Unit, onRemove: () -> Unit, onDone: (url: String, label: String) -> Unit) {
    var url by rememberSaveable { mutableStateOf(current.takeIf { NoteLinks.idOf(it) == null }.orEmpty()) }
    var label by rememberSaveable { mutableStateOf("") }
    val clean = NoteLinks.clean(url)
    NtDialog(if (current.isEmpty()) "Tautan" else "Ubah tautan", onDismiss, buttons = {
        if (current.isNotEmpty()) BarTextButton("Lepas", color = Nt.colors.red, onClick = onRemove)
        BarTextButton("Batal", color = Nt.colors.secondaryLabel, onClick = onDismiss)
        BarTextButton("Simpan", bold = true, enabled = clean != null) { clean?.let { onDone(it, label.trim()) } }
    }) {
        DialogField(url, { url = it }, "Alamat web, email, atau nomor telepon", keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
        if (needsLabel) DialogField(label, { label = it }, "Tulisan yang tampil (boleh kosong)")
    }
}

/** Pilih catatan untuk ditautkan. Catatan terkunci hanya tampil judulnya. */
@Composable
fun NotePickerSheet(title: String, notes: List<Note>, onDismiss: () -> Unit, onPick: (Note) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(notes, query) { notes.filter { query.isBlank() || it.title.contains(query.trim(), true) }.take(200) }
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle(title)
        NtSearchField(query, { query = it }, Modifier.padding(horizontal = Nt.space.page, vertical = 6.dp), placeholder = "Cari judul catatan")
        LazyColumn(Modifier.fillMaxWidth().height(420.dp).imePadding()) {
            items(shown, key = { it.id }) { n ->
                Column(Modifier.fillMaxWidth().rowClick { onPick(n) }.topDivider(Nt.space.page).padding(horizontal = Nt.space.page, vertical = 12.dp)) {
                    Text(n.title.ifBlank { "Tanpa judul" }, fontSize = Nt.size.body, color = Nt.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(n.folder, Fmt.mediumDate(n.updatedAt)).filter { it.isNotBlank() }.joinToString(" · "), fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel, maxLines = 1)
                }
            }
            if (shown.isEmpty()) item { Text("Tidak ada catatan yang cocok", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(Nt.space.page)) }
        }
    }
}

/** Bilah cari dan ganti di atas halaman. */
@Composable
fun FindBar(editor: NoteEditorState, onSeek: () -> Unit, onReplaced: (Int) -> Unit, onClose: () -> Unit) {
    val c = Nt.colors
    var query by rememberSaveable { mutableStateOf("") }
    var with by rememberSaveable { mutableStateOf("") }
    var replacing by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(query, editor.rich) { editor.find(query); if (editor.found.isNotEmpty()) onSeek() }
    fun go(by: Int) { editor.findNext(by); onSeek() }
    Column(Modifier.fillMaxWidth().background(c.bar)) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(Nt.shape.small).background(c.fill).padding(horizontal = 12.dp, vertical = 10.dp)) {
                if (query.isEmpty()) Text("Cari di catatan", fontSize = Nt.size.body, color = c.tertiaryLabel)
                BasicTextField(
                    query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true, textStyle = TextStyle(fontSize = Nt.size.body, color = c.label, fontFamily = Nt.font.sans),
                    cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { go(1) })
                )
            }
            Text(
                if (query.isEmpty()) "" else if (editor.found.isEmpty()) "0" else "${editor.foundAt + 1}/${editor.found.size}", style = Nt.text.number, fontSize = Nt.size.footnote,
                color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 8.dp)
            )
            BarIconButton(Icons.Rounded.KeyboardArrowUp, "Hasil sebelumnya", enabled = editor.found.isNotEmpty()) { go(-1) }
            BarIconButton(Icons.Rounded.KeyboardArrowDown, "Hasil berikutnya", enabled = editor.found.isNotEmpty()) { go(1) }
            BarIconButton(Icons.Rounded.FindReplace, if (replacing) "Sembunyikan ganti" else "Ganti teks", tint = if (replacing) c.accent else c.label) { replacing = !replacing }
            BarIconButton(Icons.Rounded.Close, "Tutup pencarian", onClick = onClose)
        }
        if (replacing) Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).clip(Nt.shape.small).background(c.fill).padding(horizontal = 12.dp, vertical = 10.dp)) {
                if (with.isEmpty()) Text("Ganti dengan", fontSize = Nt.size.body, color = c.tertiaryLabel)
                BasicTextField(with, { with = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(fontSize = Nt.size.body, color = c.label, fontFamily = Nt.font.sans), cursorBrush = SolidColor(c.accent))
            }
            BarTextButton("Ganti", enabled = editor.found.isNotEmpty()) { editor.replaceFound(with); onReplaced(1); onSeek() }
            BarTextButton("Semua", enabled = editor.found.isNotEmpty()) { onReplaced(editor.replaceAll(with)) }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
        Hairline()
    }
}

/** Teks dari foto, dibaca di HP hanya saat diminta. */
@Composable
fun PhotoTextSheet(photo: NoteAttachment, known: String?, onRead: (String) -> Unit, onDismiss: () -> Unit, onInsert: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val c = Nt.colors
    val read by produceState<Result<String>?>(known?.takeIf { it.isNotBlank() }?.let { Result.success(it) }, photo.id) {
        if (value == null) value = runCatching { PhotoReader.read(context, photo.fileName) }.onSuccess(onRead)
    }
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle("Teks dari gambar", "Dibaca di HP ini, tanpa internet. Setelah dibaca, gambarnya juga ketemu saat kamu mencari kata di dalamnya.")
        val text = read?.getOrNull()
        when {
            read == null -> Row(Modifier.fillMaxWidth().padding(36.dp), Arrangement.Center, Alignment.CenterVertically) {
                GrowIndicator()
                Text("Membaca gambar…", fontSize = Nt.size.body, color = c.secondaryLabel, modifier = Modifier.padding(start = 12.dp))
            }
            text.isNullOrBlank() -> Text(
                if (text == null) "Gambar ini gagal dibaca. Coba lagi dengan foto yang lebih terang." else "Tidak ada teks yang terbaca. Tulisan tangan dan huruf Arab belum bisa dibaca dari foto.",
                fontSize = Nt.size.body, color = c.label, modifier = Modifier.padding(Nt.space.page)
            )
            else -> {
                SelectionContainer(Modifier.padding(horizontal = Nt.space.sheet, vertical = 8.dp).fillMaxWidth().heightIn(max = 340.dp).clip(Nt.shape.medium).background(c.fill).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text(text, fontSize = Nt.size.body, color = c.label)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
                    NtFilledButton("Salin", Modifier.weight(1f), quiet = true) { clipboard.setText(AnnotatedString(text)); Toast.makeText(context, "Teks disalin", Toast.LENGTH_SHORT).show() }
                    NtFilledButton("Tulis di catatan", Modifier.weight(1f)) { onInsert(text) }
                }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
    }
}
