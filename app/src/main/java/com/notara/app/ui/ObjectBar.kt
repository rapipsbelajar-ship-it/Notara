package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ShortText
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.notara.app.data.Crop
import com.notara.app.data.InkObject
import com.notara.app.data.ObjectKind
import com.notara.app.data.ObjectPlace
import com.notara.app.data.TextAlign
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.rememberHaptics
import kotlin.math.abs

/** Yang dibuka dari bilah benda. */
class ObjectActions(
    val onOpen: (InkObject) -> Unit, val onCrop: (InkObject) -> Unit, val onCaption: (InkObject) -> Unit, val onAnnotate: (InkObject) -> Unit,
    val onReplace: (InkObject) -> Unit, val onText: (InkObject) -> Unit, val onStraighten: (InkObject) -> Unit, val onEdit: (InkObject) -> Unit, val onDelete: (InkObject) -> Unit
)

/** Bilah saat gambar, tabel, atau rumus dipilih: ukuran di atas, letak dan tindakan di bawah. */
@Composable
fun ObjectBar(state: NoteEditorState, page: PageGeometry, selection: ObjectSelection, actions: ObjectActions, modifier: Modifier = Modifier) {
    val o = state.ink.obj(selection.id) ?: return
    val c = Nt.colors
    val density = LocalDensity.current.density
    val haptics = rememberHaptics()
    var more by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf(false) }
    val image = o.kind == ObjectKind.IMAGE
    fun put(next: InkObject) { haptics.tick(); state.putObject(next) }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        if (o.inline) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            InkObject.PRESETS.forEach { (share, label) ->
                NtChip("$label ${(share * 100).toInt()}%", selected = abs(o.size - share) < 0.01f, onClick = { put(o.copy(size = share)) })
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolIcon(Icons.Rounded.Delete, "Hapus dari halaman") { haptics.tap(); actions.onDelete(o) }
            if (!image) ToolIcon(Icons.Rounded.Edit, if (o.kind == ObjectKind.TABLE) "Edit tabel" else "Edit rumus", accent = true) { actions.onEdit(o) }
            Line()
            if (o.inline) {
                ToolIcon(Icons.AutoMirrored.Rounded.FormatAlignLeft, "Rata kiri", o.align == TextAlign.START) { put(o.copy(align = TextAlign.START)) }
                ToolIcon(Icons.Rounded.FormatAlignCenter, "Rata tengah", o.align == TextAlign.CENTER) { put(o.copy(align = TextAlign.CENTER)) }
                ToolIcon(Icons.AutoMirrored.Rounded.FormatAlignRight, "Rata kanan", o.align == TextAlign.END) { put(o.copy(align = TextAlign.END)) }
                Line()
            }
            if (image) {
                ToolIcon(Icons.Rounded.Crop, "Potong gambar") { actions.onCrop(o) }
                ToolIcon(Icons.Rounded.Draw, "Coret di atas gambar", accent = true) { actions.onAnnotate(o) }
            }
            ToolIcon(Icons.Rounded.ShortText, "Keterangan", o.caption.isNotBlank()) { actions.onCaption(o) }
            Box {
                ToolIcon(Icons.AutoMirrored.Rounded.WrapText, "Letak terhadap tulisan: ${o.place.label}") { place = true }
                NtContextMenu(place, { place = false }, ObjectPlace.entries.map { p ->
                    MenuAction(p.label, when (p) { ObjectPlace.INLINE -> Icons.AutoMirrored.Rounded.WrapText; ObjectPlace.FRONT -> Icons.Rounded.FlipToFront; ObjectPlace.BEHIND -> Icons.Rounded.FlipToBack }) {
                        put(o.placed(p, page, density))
                    }
                })
            }
            Box {
                ToolIcon(Icons.Rounded.MoreHoriz, "Pilihan lain") { more = true }
                NtContextMenu(more, { more = false }, listOfNotNull(
                    if (image) MenuAction("Layar penuh", Icons.Rounded.Fullscreen) { actions.onOpen(o) } else null,
                    MenuAction("Putar 90°", Icons.Rounded.RotateRight) { put(o.copy(rotation = (o.rotation + 90f) % 360f)) },
                    MenuAction("Gandakan", Icons.Rounded.ContentCopy) {
                        val copy = if (o.inline) o else o.copy(x = o.x + 24f, y = o.y + 24f)
                        haptics.tick()
                        selection.select(state.insertObject(copy).id)
                    },
                    if (image) MenuAction("Ganti gambar", Icons.Rounded.SwapHoriz) { actions.onReplace(o) } else null,
                    if (image) MenuAction("Luruskan foto papan", Icons.Rounded.Transform) { actions.onStraighten(o) } else null,
                    if (image) MenuAction("Ambil teks dari gambar", Icons.Rounded.DocumentScanner) { actions.onText(o) } else null,
                    if (image) MenuAction(if (o.free) "Kunci perbandingan sisi" else "Lepas perbandingan sisi", if (o.free) Icons.Rounded.Lock else Icons.Rounded.LockOpen) {
                        put(if (o.free) o.copy(free = false, aspect = o.natural) else o.copy(free = true))
                    } else null,
                    if (image && !o.crop.isFull) MenuAction("Tampilkan gambar utuh", Icons.Rounded.AspectRatio) { put(o.copy(crop = Crop.FULL).let { it.copy(aspect = it.natural, free = false) }) } else null,
                    if (o.rotation != 0f) MenuAction("Tegakkan lagi", Icons.Rounded.RestartAlt) { put(o.copy(rotation = 0f)) } else null
                ))
            }
        }
    }
}

@Composable
private fun Line() = Box(Modifier.padding(horizontal = 5.dp).width(1.dp).height(24.dp).background(Nt.colors.separator))
