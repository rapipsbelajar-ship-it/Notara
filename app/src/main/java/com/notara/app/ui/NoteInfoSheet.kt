package com.notara.app.ui

import com.notara.app.ui.kit.topDivider
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.data.Subject
import com.notara.app.data.SchoolTask
import com.notara.app.data.PdfDoc
import com.notara.app.data.NoteShelf
import com.notara.app.data.Note
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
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
fun NoteInfoSheet(session: NoteSession, photoCount: Int, tagSuggestions: List<String>, ties: NoteTies, onDismiss: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 24.dp)) {
            SheetHeader(title = "Info catatan", confirmText = "Selesai", onCancel = onDismiss, onConfirm = onDismiss)
            NtSection(header = "Pengelompokan") {
                NtRow("Folder", value = session.folder.ifBlank { "Tanpa folder" }, chevron = true, onClick = { picking = true })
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
            NtSection(header = "Terhubung dengan") {
                if (ties.subjects.isNotEmpty()) {
                    MenuPickerRow(
                        title = "Pelajaran", value = ties.subjects.firstOrNull { it.id == ties.subject }?.name ?: "Tidak ada",
                        options = listOf<Pair<Long?, String>>(null to "Tidak ada") + ties.subjects.map { it.id to it.name }, onPick = ties.onSubject
                    )
                    SectionDivider()
                }
                val done = ties.tasks.filter { it.id in ties.linked }
                NtRow("Tugas dan ujian", value = when (done.size) { 0 -> "Tidak ada"; 1 -> done[0].title.take(24); else -> "${done.size} tugas" }, chevron = true, onClick = { linking = true })
                ties.docs.forEach { d ->
                    SectionDivider()
                    NtRow(d.title, subtitle = "Buka PDF berdampingan", icon = Icons.Rounded.PictureAsPdf, chevron = true, onClick = { onDismiss(); ties.onOpenDoc(d.id) })
                }
            }
            if (ties.backlinks.isNotEmpty()) NtSection(header = "Ditautkan dari") {
                ties.backlinks.forEachIndexed { i, n ->
                    if (i > 0) SectionDivider()
                    NtRow(n.title.ifBlank { "Tanpa judul" }, chevron = true, onClick = { onDismiss(); ties.onOpenNote(n.id) })
                }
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
    if (picking) FolderSheet(NoteShelf.clean(session.folder), ties.folders, onPick = { session.folder = it; picking = false }) { picking = false }
    if (linking) TaskLinkSheet(ties) { linking = false }
}

/** Hal lain yang berhubungan dengan catatan ini. */
class NoteTies(
    val folders: List<NoteShelf.Folder>, val subjects: List<Subject>, val subject: Long?, val onSubject: (Long?) -> Unit,
    val tasks: List<SchoolTask>, val linked: Set<Long>, val onTask: (Long, Boolean) -> Unit,
    val docs: List<PdfDoc>, val onOpenDoc: (Long) -> Unit, val backlinks: List<Note>, val onOpenNote: (Long) -> Unit
)

/** Hubungkan catatan ke tugas yang sudah ada; pengingatnya mengikuti tenggat tugasnya. */
@Composable
private fun TaskLinkSheet(ties: NoteTies, onDismiss: () -> Unit) {
    val c = Nt.colors
    val list = remember(ties.tasks) { ties.tasks.sortedWith(compareBy({ it.id !in ties.linked }, { it.done }, { if (it.hasDue) it.dueAt else Long.MAX_VALUE })) }
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle("Tugas dan ujian", if (list.isEmpty()) "Belum ada tugas. Tambahkan dulu di Belajar, bagian Tugas." else "Pengingatnya mengikuti tenggat tugas yang dihubungkan.")
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
            items(list, key = { it.id }) { t ->
                val on = t.id in ties.linked
                Row(Modifier.fillMaxWidth().rowClick { ties.onTask(t.id, !on) }.topDivider(Nt.space.page).padding(horizontal = Nt.space.page, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.title, fontSize = Nt.size.body, color = if (t.done) c.secondaryLabel else c.label)
                        Text(dueLabel(t), fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    }
                    NtSwitch(on, { ties.onTask(t.id, it) })
                }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp))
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
