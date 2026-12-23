package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.notara.app.data.InkObject
import com.notara.app.data.MathTex
import com.notara.app.data.ObjectKind
import com.notara.app.data.TableData
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics

/** Benda tabel dari [data], dengan bentuk yang pas untuk kolom selebar [column] dp. */
fun tableObject(old: InkObject?, data: TableData, fontKey: String, column: Float): InkObject {
    // Lebar acuan menentukan besar huruf tabel relatif terhadap lebarnya; kolom yang banyak butuh ruang lebih.
    val ref = maxOf(column.coerceIn(240f, 560f), data.columns * 84f)
    val base = old ?: InkObject(0, ObjectKind.TABLE)
    return base.copy(text = data.encode(), native = ref / 100, aspect = TablePainter.aspect(data, fontKey, ref))
}

/** Sunting isi tabel. Lembarnya bisa digeser ke samping bila kolomnya banyak. */
@Composable
fun TableSheet(initial: TableData?, onDismiss: () -> Unit, onDone: (TableData) -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var text by rememberSaveable { mutableStateOf((initial ?: TableData.empty()).encode()) }
    val data = remember(text) { TableData.decode(text) }
    var row by remember { mutableIntStateOf(0) }
    var col by remember { mutableIntStateOf(0) }
    fun put(next: TableData) { text = next.encode() }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().imePadding().padding(bottom = 16.dp)) {
            SheetHeader("Tabel", confirmText = if (initial == null) "Sisipkan" else "Simpan", onCancel = onDismiss) { onDone(data) }
            Column(
                Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet, vertical = 6.dp)
            ) {
                Column(Modifier.clip(Nt.shape.small).border(1.dp, c.separator, Nt.shape.small)) {
                    data.rows.forEachIndexed { r, cells ->
                        Row(Modifier.height(IntrinsicSize.Min).background(if (r == 0 && data.header) c.accentWash else androidx.compose.ui.graphics.Color.Transparent)) {
                            cells.forEachIndexed { k, cell ->
                                val on = r == row && k == col
                                BasicTextField(
                                    value = cell, onValueChange = { put(data.with(r, k, it.take(2_000))) },
                                    textStyle = TextStyle(fontSize = Nt.size.callout, color = c.label, fontFamily = Nt.font.sans, fontWeight = if (r == 0 && data.header) FontWeight.SemiBold else FontWeight.Normal),
                                    cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    modifier = Modifier.width(116.dp).fillMaxHeight().heightIn(min = 44.dp).border(if (on) 1.5.dp else 0.5.dp, if (on) c.accent else c.separator)
                                        .onFocusChanged { if (it.isFocused) { row = r; col = k } }
                                        .semantics { contentDescription = "Baris ${r + 1}, kolom ${k + 1}" }.padding(horizontal = 9.dp, vertical = 11.dp)
                                )
                            }
                        }
                    }
                }
            }
            NtSection {
                CountRow("Baris", data.rows.size, onLess = { haptics.tick(); put(data.removeRow(row.coerceAtMost(data.rows.size - 1))); row = row.coerceIn(0, (data.rows.size - 2).coerceAtLeast(0)) }) {
                    if (data.rows.size < TableData.MAX_ROWS) { haptics.tick(); put(data.addRow(row + 1)); row++ }
                }
                CountRow("Kolom", data.columns, onLess = { haptics.tick(); put(data.removeColumn(col.coerceAtMost(data.columns - 1))); col = col.coerceIn(0, (data.columns - 2).coerceAtLeast(0)) }) {
                    if (data.columns < TableData.MAX_COLUMNS) { haptics.tick(); put(data.addColumn(col + 1)); col++ }
                }
                NtRow("Baris pertama jadi judul", trailing = { NtSwitch(data.header, { put(data.copy(header = it)) }) })
            }
            Text(
                "Tombol kurang menghapus baris atau kolom yang sedang dipilih.", fontSize = Nt.size.footnote, color = c.secondaryLabel,
                modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun CountRow(label: String, n: Int, onLess: () -> Unit, onMore: () -> Unit) = NtRow(label, trailing = {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ToolIcon(Icons.Rounded.Remove, "Kurangi ${label.lowercase()}", onClick = onLess)
        Text(n.toString(), style = Nt.text.number, fontSize = Nt.size.body, color = Nt.colors.label, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(34.dp))
        ToolIcon(Icons.Rounded.Add, "Tambah ${label.lowercase()}", onClick = onMore)
    }
})

/** Benda rumus dari [tex]; ukurannya mengikuti panjang rumusnya, maksimal selebar kolom. */
fun mathObject(old: InkObject?, tex: String, column: Float): InkObject {
    val made = MathPainter(0).layout(tex, MATH_SIZE * 2)
    val w = made.width / 2 + 16
    val h = made.height / 2 + 12
    val base = old ?: InkObject(0, ObjectKind.MATH)
    return base.copy(text = tex, aspect = (w / h).coerceIn(0.05f, 20f), size = if (base.inline) (w / column).coerceIn(InkObject.MIN_SHARE, 1f) else w)
}

private class Snippet(val label: String, val tex: String)

private val Snippets = listOf(
    Snippet("Pecahan", "\\frac{#}{ }"), Snippet("Pangkat", "^{#}"), Snippet("Indeks", "_{#}"), Snippet("Akar", "\\sqrt{#}"), Snippet("Akar n", "\\sqrt[3]{#}"),
    Snippet("Jumlah", "\\sum_{#}^{ }"), Snippet("Integral", "\\int_{#}^{ }"), Snippet("Limit", "\\lim_{x \\to #}"), Snippet("Matriks", "\\begin{pmatrix} # & \\\\  &  \\end{pmatrix}"),
    Snippet("Kasus", "\\begin{cases} # & \\\\  &  \\end{cases}"), Snippet("Vektor", "\\vec{#}")
)
private val Symbols = listOf(
    "×" to "\\times ", "÷" to "\\div ", "±" to "\\pm ", "·" to "\\cdot ", "≠" to "\\neq ", "≤" to "\\leq ", "≥" to "\\geq ", "≈" to "\\approx ", "→" to "\\to ", "⇒" to "\\Rightarrow ",
    "∞" to "\\infty ", "π" to "\\pi ", "α" to "\\alpha ", "β" to "\\beta ", "γ" to "\\gamma ", "θ" to "\\theta ", "λ" to "\\lambda ", "Δ" to "\\Delta ", "Σ" to "\\Sigma ", "Ω" to "\\Omega ",
    "∈" to "\\in ", "∪" to "\\cup ", "∩" to "\\cap ", "°" to "^\\circ "
)

/** Tulis rumus LaTeX dengan hasil yang langsung terlihat. Semuanya digambar di HP, tanpa internet. */
@Composable
fun MathSheet(initial: String?, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val density = LocalDensity.current.density
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial.orEmpty(), TextRange(initial.orEmpty().length))) }
    val tex = field.text
    val parsed = remember(tex) { MathTex.parse(tex) }
    val made = remember(tex, c, density) { MathPainter(c.label.toArgb()).layout(tex, 26 * density) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun insert(t: String) {
        haptics.tick()
        val a = field.selection.min
        val b = field.selection.max
        // "#" = tempat kursor; teks yang sedang dipilih masuk ke sana.
        val picked = tex.substring(a, b)
        val put = t.replace("#", picked)
        val caret = if ('#' in t) a + t.indexOf('#') + picked.length else a + put.length
        field = TextFieldValue(tex.replaceRange(a, b, put), TextRange(caret))
    }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            SheetHeader("Rumus", confirmText = if (initial == null) "Sisipkan" else "Simpan", confirmEnabled = tex.isNotBlank() && !parsed.broken, onCancel = onDismiss) { onDone(tex.trim()) }
            Box(Modifier.padding(horizontal = Nt.space.sheet).fillMaxWidth().height(120.dp).clip(Nt.shape.medium).background(c.background), contentAlignment = Alignment.Center) {
                if (tex.isBlank()) Text("Hasilnya tampil di sini", fontSize = Nt.size.callout, color = c.tertiaryLabel)
                else Spacer(Modifier.fillMaxWidth().fillMaxHeight().padding(12.dp).semantics { contentDescription = "Hasil rumus" }.drawBehind {
                    val k = minOf(1f, size.width / made.width, size.height / made.height)
                    translate((size.width - made.width * k) / 2, (size.height - made.height * k) / 2) {
                        scale(k, Offset.Zero) { drawIntoCanvas { made.draw(it.nativeCanvas, 0f, made.ascent) } }
                    }
                })
            }
            val problem = when {
                parsed.unknown.isNotEmpty() -> "Belum dikenali: " + parsed.unknown.distinct().take(3).joinToString(", ")
                parsed.broken -> "Kurung kurawalnya belum lengkap"
                else -> null
            }
            Text(
                problem ?: "Tulis LaTeX, atau susun dari tombol di bawah", fontSize = Nt.size.footnote, color = if (problem == null) c.secondaryLabel else c.orange,
                modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 8.dp)
            )
            BasicTextField(
                value = field, onValueChange = { field = it }, cursorBrush = SolidColor(c.accent),
                textStyle = TextStyle(fontSize = Nt.size.body, color = c.label, fontFamily = remember { NoteFonts.family("jetbrains") }),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                modifier = Modifier.padding(horizontal = Nt.space.sheet).fillMaxWidth().clip(Nt.shape.medium).background(c.fill).focusRequester(focus)
                    .semantics { contentDescription = "Tulisan rumus" }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 14.dp)
            )
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                Snippets.forEach { s -> MathKey(s.label) { insert(s.tex) } }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet), Arrangement.spacedBy(8.dp)) {
                Symbols.forEach { (label, t) -> MathKey(label, wide = false) { insert(t) } }
            }
        }
    }
}

@Composable
private fun MathKey(label: String, wide: Boolean = true, onClick: () -> Unit) {
    val c = Nt.colors
    Box(Modifier.heightIn(min = 44.dp).clip(Nt.shape.small).background(c.fill).bounceClick(onClick = onClick).padding(horizontal = if (wide) 14.dp else 16.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = if (wide) Nt.size.callout else Nt.size.heading, color = c.label, maxLines = 1)
    }
}
