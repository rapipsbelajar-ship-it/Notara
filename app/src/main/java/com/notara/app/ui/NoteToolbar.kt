package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.TextFormat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notara.app.data.LineKind
import com.notara.app.data.RichStyle
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick

@Composable
fun UndoButtons(editor: NoteEditorState, visible: Boolean, onUse: () -> Unit) {
    val c = Nt.colors
    AnimatedVisibility(visible, enter = fadeIn(Nt.motion.quick()), exit = fadeOut(Nt.motion.quick())) {
        Row {
            BarIconButton(Icons.AutoMirrored.Rounded.Undo, "Urungkan", tint = if (editor.canUndo) c.label else c.tertiaryLabel) { onUse(); editor.undo() }
            BarIconButton(Icons.AutoMirrored.Rounded.Redo, "Ulangi", tint = if (editor.canRedo) c.label else c.tertiaryLabel) { onUse(); editor.redo() }
        }
    }
}

/** Tombol ikon di bilah bawah. [on] = formatnya aktif di kursor. */
@Composable
fun ToolIcon(icon: ImageVector, label: String, on: Boolean = false, accent: Boolean = false, onClick: () -> Unit) {
    val c = Nt.colors
    Box(
        Modifier.size(44.dp).clip(Nt.shape.small).background(if (on || accent) c.accentWash else Color.Transparent)
            .bounceClick(pressedScale = 0.88f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = if (on) "$label, aktif" else label, tint = if (on || accent) c.accent else c.label, modifier = Modifier.size(23.dp)) }
}

/** Pilihan jenis baris yang ditulis dengan bentuknya sendiri, jadi hasilnya terlihat sebelum dipilih. */
@Composable
private fun KindChoice(label: String, style: TextStyle, on: Boolean, onClick: () -> Unit) {
    val c = Nt.colors
    Box(
        Modifier.height(44.dp).clip(Nt.shape.small).background(if (on) c.accentWash else Color.Transparent)
            .bounceClick(onClick = onClick).semantics { contentDescription = if (on) "$label, aktif" else label }.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, style = style, color = if (on) c.accent else c.label, maxLines = 1) }
}

@Composable
private fun Divider() = Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(24.dp).background(Nt.colors.separator))

/**
 * Bilah di bawah halaman catatan, satu baris. "Aa" menukar isinya dengan pilihan format (bisa
 * digeser ke samping); memilih teks juga langsung memunculkannya.
 */
@Composable
fun NoteToolbar(
    editor: NoteEditorState, formatOnly: Boolean, onCommand: () -> Unit, modifier: Modifier = Modifier,
    extras: @Composable () -> Unit = {}
) {
    val c = Nt.colors
    var open by rememberSaveable { mutableStateOf(formatOnly) }
    val selecting = editor.selStart != editor.selEnd
    LaunchedEffect(selecting) { if (selecting) open = true }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        AnimatedContent(open || formatOnly, transitionSpec = { fadeIn(Nt.motion.quick()) togetherWith fadeOut(Nt.motion.quick()) }, label = "tools") { formatting ->
            if (formatting) Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!formatOnly) {
                    Box(Modifier.padding(start = 8.dp)) { ToolIcon(Icons.Rounded.Close, "Tutup format") { onCommand(); open = false } }
                    Divider()
                }
                FormatChoices(editor, onCommand, Modifier.weight(1f))
            } else Row(
                Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                ToolIcon(Icons.Rounded.TextFormat, "Format teks") { onCommand(); open = true }
                // Hanya menyala saat menulis, supaya halaman baca tetap tenang.
                ToolIcon(Icons.Rounded.CheckCircleOutline, "Checklist", editor.focused && editor.activeKind.isCheck) {
                    onCommand()
                    editor.toggleKind(LineKind.CHECK)
                    if (!editor.focused) editor.view?.openKeyboard()
                }
                extras()
            }
        }
    }
}

@Composable
private fun FormatChoices(editor: NoteEditorState, onCommand: () -> Unit, modifier: Modifier) {
    val kind = editor.activeKind
    val style = editor.activeStyle
    val lit = editor.focused
    val act = { block: () -> Unit -> { onCommand(); block() } }
    Row(modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        ToolIcon(Icons.Rounded.FormatBold, "Tebal", style and RichStyle.BOLD != 0, onClick = act { editor.toggleStyle(RichStyle.BOLD) })
        ToolIcon(Icons.Rounded.FormatItalic, "Miring", style and RichStyle.ITALIC != 0, onClick = act { editor.toggleStyle(RichStyle.ITALIC) })
        ToolIcon(Icons.Rounded.FormatStrikethrough, "Coret teks", style and RichStyle.STRIKE != 0, onClick = act { editor.toggleStyle(RichStyle.STRIKE) })
        Divider()
        KindChoice("Judul", TextStyle(fontFamily = Nt.font.serif, fontWeight = FontWeight.Bold, fontSize = Nt.size.title), lit && kind == LineKind.H1, act { editor.setKind(LineKind.H1) })
        KindChoice("Subjudul", TextStyle(fontFamily = Nt.font.serif, fontWeight = FontWeight.Bold, fontSize = Nt.size.heading), lit && (kind == LineKind.H2 || kind == LineKind.H3), act { editor.setKind(LineKind.H2) })
        Divider()
        ToolIcon(Icons.AutoMirrored.Rounded.FormatListBulleted, "Daftar", lit && kind == LineKind.BULLET, onClick = act { editor.toggleKind(LineKind.BULLET) })
        ToolIcon(Icons.Rounded.CheckCircleOutline, "Daftar centang", lit && kind.isCheck, onClick = act { editor.toggleKind(LineKind.CHECK) })
        if (lit && (kind == LineKind.BULLET || kind.isCheck || kind == LineKind.QUOTE)) {
            ToolIcon(Icons.AutoMirrored.Rounded.FormatIndentIncrease, "Masukkan ke dalam", onClick = act { editor.indent(2) })
            ToolIcon(Icons.AutoMirrored.Rounded.FormatIndentDecrease, "Keluarkan", onClick = act { editor.indent(-2) })
        }
        ToolIcon(Icons.Rounded.FormatQuote, "Kutipan", lit && kind == LineKind.QUOTE, onClick = act { editor.toggleKind(LineKind.QUOTE) })
        ToolIcon(Icons.Rounded.Code, "Kode", style and RichStyle.CODE != 0, onClick = act { editor.toggleStyle(RichStyle.CODE) })
    }
}
