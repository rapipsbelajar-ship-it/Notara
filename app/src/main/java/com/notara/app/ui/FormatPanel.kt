package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.CharLook
import com.notara.app.data.LineKind
import com.notara.app.data.NoteFontList
import com.notara.app.data.NoteSheet
import com.notara.app.data.Paper
import com.notara.app.data.PaperKind
import com.notara.app.data.PaperTone
import com.notara.app.data.TextAlign
import com.notara.app.data.UserFont
import com.notara.app.ui.NoteEditorState.FontScope
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlin.math.roundToInt

/**
 * v3.0: panel huruf dan format di bawah halaman, menggantikan papan ketik sementara. Halamannya tetap
 * terlihat, jadi setiap pilihan langsung tampak hasilnya pada teks yang dipilih.
 *
 * v3.2: jenis huruf dicoba dulu di halaman, lalu diterapkan ke teks terpilih atau seluruh catatan.
 */
@Composable
fun FormatPanel(
    editor: NoteEditorState, choices: EditorChoices, fonts: List<UserFont>, startTab: Int, onAllFonts: (whole: Boolean) -> Unit, onTools: (() -> Unit)?, onSay: (String) -> Unit, onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Nt.colors
    var tab by rememberSaveable(startTab) { mutableIntStateOf(startTab) }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        val trial = editor.trial
        if (trial != null) TrialBar(editor, trial, choices, fonts, onSay, onClose)
        else Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            NtSegmented(listOf("Huruf", "Warna", "Paragraf", "Halaman"), tab, { tab = it }, Modifier.weight(1f))
            ToolIcon(Icons.Rounded.Close, "Tutup panel", onClick = onClose)
        }
        editor.applied?.let { AppliedRow(appliedText(fontLabel(it.key, fonts), it.scope, choices.what)) }
        // Bilah percobaan lebih tinggi; isinya yang mengalah supaya halamannya tidak terdorong.
        Column(Modifier.fillMaxWidth().height(if (trial != null || editor.applied != null) 244.dp else 286.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 14.dp)) {
            when (tab) {
                0 -> LetterTab(editor, choices, fonts, { onAllFonts(false) }, onTools)
                1 -> ColorTab(editor)
                2 -> ParagraphTab(editor)
                else -> PageTab(editor, choices, fonts) { onAllFonts(true) }
            }
        }
    }
}

/** "Lora dipakai di seluruh catatan". */
fun appliedText(font: String, scope: FontScope, what: String): String = when (scope) {
    FontScope.SELECTION -> "$font dipakai di teks terpilih"
    FontScope.WHOLE -> "$font dipakai di seluruh $what"
    FontScope.NEXT -> "$font dipakai mulai ketikan berikutnya"
}

/** Tutup panel tanpa menerapkan huruf yang sedang dicoba: hurufnya kembali, dan itu dikatakan. */
fun leaveFontTrial(editor: NoteEditorState, fonts: List<UserFont>, say: (String) -> Unit) {
    val key = editor.trial?.key
    if (editor.dropFont() && key != null) say("${fontLabel(key, fonts)} belum diterapkan, jadi hurufnya kembali seperti semula")
}

/** Sedang mencoba huruf: pilih untuk bagian mana, lalu Terapkan. */
@Composable
private fun TrialBar(editor: NoteEditorState, trial: NoteEditorState.FontTrial, choices: EditorChoices, fonts: List<UserFont>, onSay: (String) -> Unit, onClose: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val label = fontLabel(trial.key, fonts)
    Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 14.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BarTextButton("Batal") { haptics.tap(); editor.dropFont() }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Mencoba", fontSize = Nt.size.caption, color = c.secondaryLabel)
            Text(label, fontFamily = remember(trial.key) { NoteFonts.family(trial.key) }, fontSize = Nt.size.callout, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.clip(CircleShape).background(c.accentFill).bounceClick {
                haptics.success()
                choices.used(trial.key)
                val done = editor.applyFont()
                // Belum ada yang berubah di halaman: langsung siap mengetik dengan huruf itu.
                if (done?.scope == FontScope.NEXT) { onSay(appliedText(label, done.scope, choices.what)); onClose() }
            }.heightIn(min = 40.dp).padding(horizontal = 18.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) { Text("Terapkan", fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = c.onAccent, maxLines = 1) }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        Text("Untuk", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(end = 3.dp))
        val picked = editor.selStart != editor.selEnd
        if (picked) NtChip("Teks terpilih", trial.scope == FontScope.SELECTION, { editor.tryFont(trial.key, FontScope.SELECTION) })
        NtChip("Seluruh ${choices.what}", trial.scope == FontScope.WHOLE, { editor.tryFont(trial.key, FontScope.WHOLE) })
        if (!picked) NtChip("Ketikan berikutnya", trial.scope == FontScope.NEXT, { editor.tryFont(trial.key, FontScope.NEXT) })
    }
}

/** Tanda huruf sudah benar-benar dipakai. */
@Composable
private fun AppliedRow(text: String) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp).clip(Nt.shape.medium).background(c.accentWash)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.CheckCircle, null, tint = c.accent, modifier = Modifier.size(19.dp))
        Text(text, fontSize = Nt.size.callout, color = c.label, modifier = Modifier.padding(start = 9.dp))
    }
}

@Composable
private fun PanelLabel(text: String) = Text(text, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp))

/** Nilai dengan tombol kurang dan tambah. */
@Composable
fun Stepper(label: String, value: String, modifier: Modifier = Modifier, onLess: () -> Unit, onMore: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 18.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = Nt.size.callout, color = c.label, modifier = Modifier.weight(1f))
        ToolIcon(Icons.Rounded.Remove, "Kurangi $label".lowercase().replaceFirstChar { it.uppercase() }) { haptics.tick(); onLess() }
        Text(
            value, style = Nt.text.number, fontSize = Nt.size.callout, color = c.label, maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(min = 62.dp)
        )
        ToolIcon(Icons.Rounded.Add, "Tambah $label".lowercase().replaceFirstChar { it.uppercase() }) { haptics.tick(); onMore() }
    }
}

/** Kartu satu huruf: contoh "Aa" dengan huruf itu sendiri. [on] = sedang dipakai, [tried] = sedang dicoba. */
@Composable
private fun FontCard(label: String, key: String, on: Boolean, tried: Boolean, onClick: () -> Unit) {
    val c = Nt.colors
    val state = if (tried) ", sedang dicoba" else if (on) ", dipakai" else ""
    Box(
        Modifier.width(92.dp).clip(Nt.shape.medium).background(if (on || tried) c.accentWash else c.fill)
            .then(if (tried) Modifier.border(2.dp, c.accent, Nt.shape.medium) else Modifier)
            .bounceClick(onClick = onClick).semantics { contentDescription = "Huruf $label$state" }
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (key == "naskh") "أبج" else "Aa", fontFamily = remember(key) { NoteFonts.family(key) }, fontSize = Nt.size.title, color = if (on || tried) c.accent else c.label, maxLines = 1)
            Text(label, fontSize = Nt.size.caption, color = if (on || tried) c.accent else c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
        }
        if (on) Icon(Icons.Rounded.CheckCircle, null, tint = c.accent, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp))
    }
}

fun fontLabel(key: String, fonts: List<UserFont>): String =
    NoteFontList.find(key)?.label ?: fonts.firstOrNull { NoteFontList.USER + it.key == key }?.name ?: "Huruf tidak ada"

@Composable
private fun LetterTab(editor: NoteEditorState, choices: EditorChoices, fonts: List<UserFont>, onAllFonts: () -> Unit, onTools: (() -> Unit)?) {
    val haptics = rememberHaptics()
    val none = remember { EditorCommands() }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(EditorTool.BOLD, EditorTool.ITALIC, EditorTool.UNDERLINE, EditorTool.STRIKE, EditorTool.CODE).forEach { t ->
            ToolIcon(t.icon, t.label, on = t.isOn(editor)) { haptics.tick(); t.use(editor, none) }
        }
        ToolDivider()
        listOf(LineKind.TEXT to "Biasa", LineKind.H1 to "Judul", LineKind.H2 to "Subjudul", LineKind.H3 to "Judul kecil").forEach { (k, label) ->
            NtChip(label, selected = editor.activeKind == k, onClick = { haptics.tick(); if (editor.activeKind != k) editor.setKind(k) }, modifier = Modifier.padding(horizontal = 3.dp))
        }
    }
    val now = editor.activeLook { it.font }
    val base = editor.sheet.base
    val shown = now?.ifEmpty { base.font }
    PanelLabel((if (editor.selStart != editor.selEnd) "Huruf teks terpilih: " else "Huruf sekarang: ") + (shown?.let { fontLabel(it, fonts) } ?: "campur") + ". Ketuk untuk mencoba.")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Urutannya tetap selama panel terbuka, supaya kartunya tidak berpindah saat huruf diterapkan.
        val first = remember(choices.favorites) { (choices.favorites + choices.recent).distinct() }
        val rest = NoteFontList.builtIn.map { it.key } + fonts.map { NoteFontList.USER + it.key }
        (first + rest).distinct().filter { k -> NoteFontList.find(k) != null || fonts.any { NoteFontList.USER + it.key == k } }.take(9).forEach { k ->
            val t = editor.trial
            FontCard(fontLabel(k, fonts), k, shown == k, t?.key == k) { haptics.tick(); if (t == null) editor.tryFont(k) else editor.tryFont(k, t.scope) }
        }
        Column(
            Modifier.width(92.dp).height(72.dp).clip(Nt.shape.medium).background(Nt.colors.fill).bounceClick(onClick = onAllFonts),
            Arrangement.Center, Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.ExpandMore, null, tint = Nt.colors.accent, modifier = Modifier.size(22.dp))
            Text("Semua huruf", fontSize = Nt.size.caption, color = Nt.colors.accent)
        }
    }
    val size = editor.activeLook { it.size }
    val shownSize = size?.let { if (it > 0) it else if (base.size > 0) base.size else DEFAULT_SIZE }
    fun resize(to: Int) = editor.setLook("ukuran") { it.copy(size = to.coerceIn(CharLook.MIN_SIZE, CharLook.MAX_SIZE)) }
    Spacer(Modifier.height(6.dp))
    Stepper("Ukuran", shownSize?.toString() ?: "Campur", onLess = { resize((shownSize ?: DEFAULT_SIZE) - if ((shownSize ?: 0) > 32) 4 else 1) }, onMore = { resize((shownSize ?: DEFAULT_SIZE) + if ((shownSize ?: 0) >= 32) 4 else 1) })
    val font = NoteFontList.find(shown.orEmpty())
    val weights = font?.weights ?: listOf(400, 700)
    val weight = editor.activeLook { it.weight }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        weights.forEach { w -> NtChip(NoteFontList.weightName(w), selected = (weight ?: -1).let { if (it == 0) (if (base.weight > 0) base.weight else 400) else it } == w, onClick = { haptics.tick(); editor.setLook { it.copy(weight = if (w == 400 && base.weight == 0) 0 else w) } }) }
    }
    val letter = editor.activeLook { it.spacing }
    Stepper("Jarak huruf", letter?.let { spacingText(it) } ?: "Campur", onLess = { editor.setLook("jarak") { it.copy(spacing = (it.spacing - 1).coerceAtLeast(-10)) } }, onMore = { editor.setLook("jarak") { it.copy(spacing = (it.spacing + 1).coerceAtMost(50)) } })
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween) {
        BarTextButton("Hapus format") { haptics.tap(); editor.clearFormat() }
        if (onTools != null) BarTextButton("Atur bilah alat", onClick = onTools)
    }
}

/** Ukuran yang ditulis di panel untuk huruf bawaan (16,5 dibulatkan). */
const val DEFAULT_SIZE = 16

private fun spacingText(v: Int) = if (v == 0) "Normal" else (if (v > 0) "+" else "−") + kotlin.math.abs(v)

@Composable
private fun ColorTab(editor: NoteEditorState) {
    val haptics = rememberHaptics()
    PanelLabel("Warna huruf")
    ColorRow(editor.activeLook { it.color } ?: -1, allowNone = false) { v -> haptics.tick(); editor.setLook { it.copy(color = v) } }
    PanelLabel("Stabilo di belakang huruf")
    ColorRow(editor.activeLook { it.mark } ?: -1, allowNone = true) { v -> haptics.tick(); editor.setLook { it.copy(mark = v) } }
    Text(
        "Warna di palet menyesuaikan tema terang dan gelap. Warna buatan sendiri selalu sama.", fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
    )
}

/** Baris bulatan warna: 0 = ikut tulisan (atau kosong), 1..7 palet, dan warna sendiri. */
@Composable
fun ColorRow(selected: Int, allowNone: Boolean, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val c = Nt.colors
    var custom by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        InkColorNames.forEachIndexed { i, name ->
            val on = selected == i
            Box(
                Modifier.size(46.dp).bounceClick(pressedScale = 0.85f) { onPick(i) }.semantics { contentDescription = (if (i == 0 && allowNone) "Tanpa stabilo" else name) + if (on) ", dipilih" else "" },
                contentAlignment = Alignment.Center
            ) {
                if (on) Box(Modifier.size(38.dp).border(2.dp, c.accent, CircleShape))
                if (i == 0 && allowNone) Icon(Icons.Rounded.Block, null, tint = c.secondaryLabel, modifier = Modifier.size(26.dp))
                else Box(Modifier.size(28.dp).clip(CircleShape).background(if (allowNone) markColor(c, i).copy(alpha = 0.6f) else inkColor(c, i)))
            }
        }
        val own = selected !in -1..7
        Box(
            Modifier.size(46.dp).bounceClick(pressedScale = 0.85f) { custom = true }.semantics { contentDescription = "Warna sendiri" + if (own) ", dipilih" else "" },
            contentAlignment = Alignment.Center
        ) {
            if (own) Box(Modifier.size(38.dp).border(2.dp, c.accent, CircleShape))
            Box(Modifier.size(28.dp).clip(CircleShape).background(if (own) Brush.linearGradient(listOf(inkColor(c, selected), inkColor(c, selected))) else Rainbow), contentAlignment = Alignment.Center) {
                if (!own) Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(17.dp))
            }
        }
    }
    if (custom) ColorPickerDialog(if (own(selected)) selected else null, { custom = false }) { custom = false; onPick(it) }
}

private fun own(v: Int) = v !in -1..7
val Rainbow = Brush.sweepGradient(listOf(Color(0xFFE0564A), Color(0xFFE0A33C), Color(0xFF6DAA4F), Color(0xFF3E9C9C), Color(0xFF4C74C9), Color(0xFFA057B5), Color(0xFFE0564A)))

@Composable
private fun ParagraphTab(editor: NoteEditorState) {
    val haptics = rememberHaptics()
    val none = remember { EditorCommands() }
    val para = editor.activePara
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(
            Triple(TextAlign.START, Icons.AutoMirrored.Rounded.FormatAlignLeft, "Rata kiri"), Triple(TextAlign.CENTER, Icons.Rounded.FormatAlignCenter, "Rata tengah"),
            Triple(TextAlign.END, Icons.AutoMirrored.Rounded.FormatAlignRight, "Rata kanan")
        ).forEach { (a, icon, label) -> ToolIcon(icon, label, on = para.align == a) { haptics.tick(); editor.setPara { it.copy(align = a) } } }
        ToolDivider()
        listOf(EditorTool.BULLET, EditorTool.NUMBER, EditorTool.CHECK, EditorTool.QUOTE, EditorTool.BLOCK, EditorTool.OUTDENT, EditorTool.INDENT).forEach { t ->
            ToolIcon(t.icon, t.label, on = t.isOn(editor)) { haptics.tick(); t.use(editor, none) }
        }
    }
    val gap = if (para.lineGap > 0) para.lineGap else if (editor.sheet.base.lineGap > 0) editor.sheet.base.lineGap else 100
    val snap = editor.sheet.paper.sits
    if (!snap) {
        Stepper("Jarak baris", "%.1f".format(java.util.Locale("id"), gap / 100f), Modifier.padding(top = 8.dp), onLess = { editor.setPara("baris") { it.copy(lineGap = (gap - 10).coerceAtLeast(80)) } }, onMore = { editor.setPara("baris") { it.copy(lineGap = (gap + 10).coerceAtMost(300)) } })
        val space = if (para.space > 0) para.space else editor.sheet.base.space
        Stepper("Jarak paragraf", space.toString(), onLess = { editor.setPara("paragraf") { it.copy(space = (space - 2).coerceAtLeast(0)) } }, onMore = { editor.setPara("paragraf") { it.copy(space = (space + 2).coerceAtMost(60)) } })
    } else Text(
        "Di kertas bergaris, jarak baris mengikuti garisnya. Ubah jarak garis di tab Halaman.", fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
    )
}

@Composable
private fun PageTab(editor: NoteEditorState, choices: EditorChoices, fonts: List<UserFont>, onAllFonts: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val sheet = editor.sheet
    val paper = sheet.paper
    fun paper(next: Paper) { haptics.tick(); editor.changeSheet(sheet.copy(paper = next), "kertas") }
    PanelLabel("Kertas")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(7.dp)) {
        PaperKind.entries.forEach { k -> NtChip(k.label, selected = paper.kind == k, onClick = { paper(paper.copy(kind = k)) }) }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val index = LocalAccentIndex.current
        PaperTone.entries.forEach { t ->
            val on = paper.tone == t
            val color = remember(t, c, index) { paperColors(t, c, index).background }
            Column(Modifier.widthIn(min = 64.dp).bounceClick { paper(paper.copy(tone = t)) }.semantics { contentDescription = "Warna kertas ${t.label}" + if (on) ", dipilih" else "" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(color).border(if (on) 2.dp else 1.dp, if (on) c.accent else c.separator, CircleShape))
                Text(t.label, fontSize = Nt.size.caption, color = if (on) c.accent else c.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    if (paper.ruled) {
        Stepper("Jarak garis", paper.gap.toString(), onLess = { paper(paper.copy(gap = (paper.gap - 2).coerceAtLeast(Paper.MIN_GAP))) }, onMore = { paper(paper.copy(gap = (paper.gap + 2).coerceAtMost(Paper.MAX_GAP))) })
        if (paper.kind == PaperKind.LINED || paper.kind == PaperKind.CORNELL) SwitchRow("Tulisan duduk di garis", paper.snap) { paper(paper.copy(snap = it)) }
    }
    PanelLabel("Huruf seluruh ${choices.what}")
    val base = sheet.base
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).bounceClick(onClick = onAllFonts).padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("Jenis huruf", fontSize = Nt.size.callout, color = c.label)
        Text(fontLabel(editor.shownSheet.base.font, fonts), fontSize = Nt.size.callout, color = c.accent)
    }
    val size = if (base.size > 0) base.size else DEFAULT_SIZE
    Stepper("Ukuran dasar", size.toString(), onLess = { editor.changeSheet(sheet.copy(base = base.copy(size = (size - 1).coerceAtLeast(CharLook.MIN_SIZE))), "dasar") }, onMore = { editor.changeSheet(sheet.copy(base = base.copy(size = (size + 1).coerceAtMost(CharLook.MAX_SIZE))), "dasar") })
    SwitchRow("Rata kiri dan kanan", base.justify) { editor.changeSheet(sheet.copy(base = base.copy(justify = it))) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.SpaceBetween) {
        val same = choices.sheet == sheet
        BarTextButton(if (same) "Sudah jadi bawaan" else "Jadikan bawaan ${choices.what} baru", enabled = !same) { haptics.success(); choices.setSheet(sheet) }
        if (sheet != NoteSheet.NONE) BarTextButton("Kembalikan") { haptics.tap(); editor.changeSheet(NoteSheet.NONE) }
    }
}

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically
) {
    Text(label, fontSize = Nt.size.callout, color = Nt.colors.label, modifier = Modifier.weight(1f))
    NtSwitch(on, onChange)
}
