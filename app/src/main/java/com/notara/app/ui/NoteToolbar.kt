package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.TextFormat
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.notara.app.data.LineKind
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
        Modifier.size(46.dp).clip(Nt.shape.small).background(if (on || accent) c.accentWash else Color.Transparent)
            .bounceClick(pressedScale = 0.88f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = if (on) "$label, aktif" else label, tint = if (on || accent) c.accent else c.label, modifier = Modifier.size(23.dp)) }
}

@Composable
internal fun ToolDivider() = Box(Modifier.padding(horizontal = 5.dp).width(1.dp).height(24.dp).background(Nt.colors.separator))

/**
 * Bilah di bawah halaman catatan, satu baris. Di tengahnya alat pilihan pengguna; saat ada teks terpilih
 * atau kursor di dalam daftar, alat yang paling dibutuhkan muncul lebih dulu. "Aa" membuka semua
 * pengaturan huruf, "+" semua yang bisa disisipkan.
 */
@Composable
fun NoteToolbar(
    editor: NoteEditorState, tools: List<EditorTool>, commands: EditorCommands, panelOpen: Boolean, onPanel: () -> Unit, onInsert: () -> Unit, onDraw: () -> Unit,
    onCommand: () -> Unit, modifier: Modifier = Modifier
) {
    val c = Nt.colors
    val list by remember(editor) { derivedStateOf { editor.focused && (editor.activeKind.isList || editor.activeKind == LineKind.QUOTE) } }
    val selecting by remember(editor) { derivedStateOf { editor.selStart != editor.selEnd } }
    val shown = remember(tools, list, selecting) {
        val first = when {
            selecting -> listOf(EditorTool.BOLD, EditorTool.ITALIC, EditorTool.UNDERLINE, EditorTool.MARK, EditorTool.COLOR, EditorTool.LINK)
            list -> listOf(EditorTool.INDENT, EditorTool.OUTDENT)
            else -> emptyList()
        }
        first + tools.filter { it !in first }
    }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolIcon(Icons.Rounded.TextFormat, "Huruf dan format", on = panelOpen) { onCommand(); onPanel() }
            ToolDivider()
            AnimatedContent(shown, Modifier.weight(1f), transitionSpec = { fadeIn(Nt.motion.quick()) togetherWith fadeOut(Nt.motion.quick()) }, label = "tools") { row ->
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { t ->
                        // Hanya menyala saat menulis, supaya halaman baca tetap tenang.
                        ToolIcon(t.icon, t.label, on = editor.focused && t.isOn(editor)) {
                            onCommand()
                            t.use(editor, commands)
                            if (!editor.focused && t in Typing) editor.view?.openKeyboard()
                        }
                    }
                }
            }
            ToolDivider()
            ToolIcon(Icons.Rounded.Add, "Sisipkan") { onCommand(); onInsert() }
            ToolIcon(Icons.Rounded.Draw, "Tulis tangan", accent = true, onClick = onDraw)
        }
    }
}

private val Typing = setOf(EditorTool.CHECK, EditorTool.BULLET, EditorTool.NUMBER, EditorTool.HEADING, EditorTool.QUOTE, EditorTool.BLOCK, EditorTool.DIVIDER)

/** Bilah ringkas untuk catatan rahasia: hanya format yang tersimpan di dalam teksnya sendiri. */
@Composable
fun SimpleToolbar(editor: NoteEditorState, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val none = remember { EditorCommands() }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        Row(Modifier.fillMaxWidth().height(56.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Private.forEach { t -> ToolIcon(t.icon, t.label, on = editor.focused && t.isOn(editor)) { t.use(editor, none) } }
        }
    }
}

private val Private = listOf(
    EditorTool.BOLD, EditorTool.ITALIC, EditorTool.STRIKE, EditorTool.HEADING, EditorTool.BULLET, EditorTool.NUMBER, EditorTool.CHECK,
    EditorTool.INDENT, EditorTool.OUTDENT, EditorTool.QUOTE, EditorTool.CODE, EditorTool.DIVIDER
)
