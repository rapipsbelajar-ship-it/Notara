package com.notara.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.notara.app.data.NoteText
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader

/** Keterangan catatan: folder, tag, sematan, dan angka-angkanya. */
@Composable
fun NoteInfoSheet(session: NoteSession, photoCount: Int, tagSuggestions: List<String>, onDismiss: () -> Unit) {
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 24.dp)) {
            SheetHeader(title = "Info catatan", confirmText = "Selesai", onCancel = onDismiss, onConfirm = onDismiss)
            NtSection(header = "Pengelompokan") {
                SheetTextRow("Folder", session.folder, "mis. Sekolah") { session.folder = it }
                SectionDivider()
                SheetTextRow("Kategori", session.category, "mis. Pribadi") { session.category = it }
                SectionDivider()
                NtRow(title = "Sematkan di atas daftar", trailing = { NtSwitch(session.pinned, { session.pinned = it }) })
            }
            NtSection(header = "Tag", footer = "Tekan Enter atau koma setelah mengetik. Ketuk tag untuk menghapusnya.") {
                TagEditor(
                    tags = NoteText.parseTags(session.tags), suggestions = tagSuggestions,
                    onChange = { session.tags = NoteText.joinTags(it) }
                )
            }
            val rich = session.editor.rich
            val words = remember(rich) { countWords(rich.text) }
            val (done, total) = session.progress
            NtSection(header = "Isi") {
                NtRow("Jumlah kata", value = words.toString())
                SectionDivider()
                NtRow("Jumlah huruf", value = rich.text.length.toString())
                if (total > 0) { SectionDivider(); NtRow("Checklist", value = "$done dari $total selesai") }
                if (photoCount > 0) { SectionDivider(); NtRow("Foto", value = photoCount.toString()) }
                if (session.noteId != 0L) {
                    SectionDivider()
                    NtRow("Dibuat", value = Fmt.mediumDate(session.createdAt) + ", " + Fmt.time(session.createdAt))
                    SectionDivider()
                    NtRow("Diubah", value = Fmt.mediumDate(session.updatedAt) + ", " + Fmt.time(session.updatedAt))
                }
            }
        }
    }
}

/** Jumlah kata tanpa membuat salinan potongan teksnya. */
internal fun countWords(text: String): Int {
    var n = 0
    var inside = false
    for (ch in text) {
        val space = ch.isWhitespace()
        if (!space && !inside) n++
        inside = !space
    }
    return n
}

@Composable
fun SheetTextRow(label: String, value: String, placeholder: String, onChange: (String) -> Unit) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = Nt.size.body, color = c.label, modifier = Modifier.width(104.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, fontSize = Nt.size.body, color = c.tertiaryLabel)
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(fontSize = Nt.size.body, color = c.label, fontFamily = Nt.font.sans),
                cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
