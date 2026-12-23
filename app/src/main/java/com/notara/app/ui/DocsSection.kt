package com.notara.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.School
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.PdfDoc
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.GrowIndicator
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

/** Dokumen PDF yang disimpan di Notara. */
@Composable
internal fun DocsSection(vm: LearnViewModel, newDoc: Int, onOpen: (Long) -> Unit) {
    val c = Nt.colors
    val all by vm.docs.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<PdfDoc?>(null) }
    var moving by remember { mutableStateOf<PdfDoc?>(null) }
    var removing by remember { mutableStateOf<PdfDoc?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.import(uri, onOpen) }
    fun pick() { runCatching { picker.launch(arrayOf("application/pdf")) }.onFailure { vm.say("Tidak ada aplikasi file di HP ini") } }
    LaunchedEffect(newDoc) { if (newDoc > 0) pick() }
    val docs = all ?: return
    if (vm.importing) Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        GrowIndicator()
        Text("Menyimpan PDF…", fontSize = Nt.size.body, color = c.secondaryLabel, modifier = Modifier.padding(start = 12.dp))
    }
    if (docs.isEmpty() && !vm.importing) {
        EmptyState("Belum ada PDF", "Simpan modul, buku, atau soal di sini, lalu baca, stabilo, dan catat di sebelahnya tanpa internet.", action = "Tambah PDF", onAction = ::pick)
        return
    }
    Column(Modifier.padding(top = 10.dp)) {
        docs.forEachIndexed { i, d ->
            var menu by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().rowClick { onOpen(d.id) }.then(if (i > 0) Modifier.topDivider(Nt.space.page + 56.dp) else Modifier).padding(start = Nt.space.page, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(42.dp).clip(Nt.shape.small).background(c.accentWash), Alignment.Center) { Icon(Icons.Rounded.PictureAsPdf, null, tint = c.accent, modifier = Modifier.size(22.dp)) }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(d.title, fontSize = Nt.size.body, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(subjects.firstOrNull { it.id == d.subjectId }?.name, if (d.lastPage > 0) "Halaman ${d.lastPage + 1} dari ${d.pages}" else "${d.pages} halaman").joinToString(" · "),
                        fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    BarIconButton(Icons.Rounded.MoreHoriz, "Pilihan untuk ${d.title}", tint = c.secondaryLabel) { menu = true }
                    NtContextMenu(menu, { menu = false }, listOfNotNull(
                        MenuAction("Ganti nama", Icons.Rounded.Edit) { renaming = d },
                        if (subjects.isEmpty()) null else MenuAction("Pilih pelajaran", Icons.Rounded.School) { moving = d },
                        MenuAction("Hapus", Icons.Rounded.Delete, destructive = true) { removing = d }
                    ))
                }
            }
        }
    }
    renaming?.let { d ->
        var name by rememberSaveable(d.id) { mutableStateOf(d.title) }
        NtDialog("Ganti nama PDF", { renaming = null }, confirmText = "Simpan", confirmEnabled = name.isNotBlank(), onConfirm = { vm.update(d.id) { it.copy(title = name.trim()) }; renaming = null }) { DialogField(name, { name = it.take(120) }, "Nama PDF") }
    }
    moving?.let { d ->
        NtSheet(onDismissRequest = { moving = null }) {
            SheetTitle("Pelajaran")
            NtSection(Modifier.padding(bottom = 26.dp)) {
                (listOf(null) + subjects).forEachIndexed { i, s ->
                    if (i > 0) SectionDivider()
                    NtRow(s?.name ?: "Tidak ada", value = if (d.subjectId == s?.id) "Dipilih" else null, onClick = { vm.update(d.id) { it.copy(subjectId = s?.id) }; moving = null })
                }
            }
        }
    }
    removing?.let { d -> NtAlert("Hapus ${d.title}?", "PDF dan coretannya dihapus dari Notara. Berkas aslinya di HP dan catatan pasangannya tetap ada.", confirmText = "Hapus", destructive = true, onConfirm = { vm.delete(d) }, onDismiss = { removing = null }) }
}
