package com.notara.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.NoteFontList
import com.notara.app.data.UserFont
import com.notara.app.media.FontStore
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

/** Semua huruf dengan contohnya. [selected] = huruf yang sedang dipakai, null = campur. Yang diketuk dicoba dulu di halaman. */
@Composable
fun FontSheet(
    title: String, selected: String?, choices: EditorChoices, fonts: List<UserFont>, onImport: (android.net.Uri) -> Unit, onDelete: (UserFont) -> Unit,
    onDismiss: () -> Unit, onPick: (String) -> Unit
) {
    var removing by remember { mutableStateOf<UserFont?>(null) }
    // Banyak pengelola file tidak mengenali jenis huruf, jadi semua file boleh dipilih lalu diperiksa isinya.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onImport(uri) }
    val all = remember(fonts) { NoteFontList.builtIn.map { it.key } + fonts.map { NoteFontList.USER + it.key } }
    val top = (choices.favorites + choices.recent).distinct().filter { it in all }
    NtSheet(onDismissRequest = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { SheetTitle(title) }
            BarTextButton("Tambah huruf") { runCatching { picker.launch(FontStore.MIME_TYPES + "*/*") } }
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            fun group(header: String, keys: List<String>) {
                if (keys.isEmpty()) return
                item(key = header) { SectionHeader(header) }
                items(keys, key = { "$header/$it" }) { k ->
                    FontRow(
                        k, fontLabel(k, fonts), NoteFontList.find(k)?.about ?: "Huruf tambahanmu", k == selected, k in choices.favorites,
                        onStar = { choices.toggleFavorite(k) }, onDelete = fonts.firstOrNull { NoteFontList.USER + it.key == k }?.let { f -> { removing = f } }
                    ) { onPick(k) }
                }
            }
            group("Favorit dan terakhir dipakai", top)
            group("Semua huruf", all.filter { it !in top })
            item { Text(
                "Kamu bisa menambah file huruf TTF atau OTF milikmu. Hurufnya disimpan di Notara dan ikut backup.", fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel,
                modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 16.dp)
            ) }
        }
    }
    removing?.let { f ->
        NtAlert(
            "Hapus huruf ${f.name}?", "Tulisan yang memakainya tetap ada dan kembali ke huruf dasar catatannya.", confirmText = "Hapus huruf", destructive = true,
            onConfirm = { onDelete(f) }, onDismiss = { removing = null }
        )
    }
}

@Composable
private fun FontRow(key: String, label: String, note: String, on: Boolean, starred: Boolean, onStar: () -> Unit, onDelete: (() -> Unit)?, onClick: () -> Unit) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().rowClick(onClick = onClick).topDivider(Nt.space.page).padding(start = Nt.space.page, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (key == "naskh") "بِسْمِ اللَّهِ" else "Belajar hari ini 123", fontFamily = remember(key) { NoteFonts.family(key) }, fontSize = Nt.size.title,
                color = if (on) c.accent else c.label, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text("$label. $note", fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (on) Icon(Icons.Rounded.Check, "Dipakai", tint = c.accent, modifier = Modifier.padding(horizontal = 6.dp))
        if (onDelete != null) BarIconButton(Icons.Rounded.Delete, "Hapus $label", tint = c.secondaryLabel, onClick = onDelete)
        BarIconButton(if (starred) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (starred) "Hapus $label dari favorit" else "Jadikan $label favorit", tint = if (starred) c.accent else c.tertiaryLabel, onClick = onStar)
    }
}
