package com.notara.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.notara.app.data.InkLook
import com.notara.app.data.LineKind
import com.notara.app.ui.kit.Nt
import kotlin.math.roundToInt

/** Ukuran dasar tulisan catatan; catatan bercoret dari 2.8 memakai ukuran lamanya. */
private fun baseSize(look: InkLook) = if (look.inter) 16.5f else 17f

/** Ukuran huruf di layar ini dalam persen dari ukuran dasar (pengaturan ukuran huruf HP). */
@Composable
fun textScalePercent(): Int = with(LocalDensity.current) { (16.5f.sp.toPx() / density / 16.5f * 100).toInt() }

/** Yang dilaporkan kotak tulis ke halamannya. */
class TextBoxEvents(
    val onSticker: ((Uri, () -> Unit) -> Unit)? = null,
    val onCheckTap: () -> Unit = {},
    val onFull: () -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onLinkNote: (() -> Unit)? = null,
    val onBehindTap: ((Float, Float) -> Boolean)? = null
)

/** Kotak tulis catatan di dalam Compose. Tingginya mengikuti isi (minimal [minHeight]). */
@Composable
fun RichTextBox(
    state: NoteEditorState,
    placeholder: String,
    minHeight: Dp,
    modifier: Modifier = Modifier,
    /** Halaman dikecilkan supaya muat (1 = ukuran asli). */
    zoom: Float = 1f,
    readOnly: Boolean = false,
    events: TextBoxEvents = TextBoxEvents()
) {
    val c = Nt.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val scale = textScalePercent()
    state.textScale = scale
    NoteFonts.init(context)
    val ink by remember(state) { derivedStateOf { state.ink.look } }
    val sheet by remember(state) { derivedStateOf { state.shownSheet } }
    val unit = density.density * zoom
    val base = sheet.base
    val sizeUnit = unit * (if (ink.scale > 0) ink.scale else scale) / 100f
    val palette = remember(c) { InkColorNames.indices.map { inkColor(c, it).toArgb() } }
    val marks = remember(c) { InkColorNames.indices.map { markColor(c, it).toArgb() } }
    val look = RichLook(
        text = if (base.color != 0) inkColor(c, base.color).toArgb() else c.label.toArgb(),
        muted = c.secondaryLabel.toArgb(), faint = c.tertiaryLabel.toArgb(),
        accent = c.accent.toArgb(), onAccent = c.onTint.toArgb(), rule = c.accent.copy(alpha = 0.55f).toArgb(), codeFill = c.fill.toArgb(),
        unit = unit, textPx = (if (base.size > 0) base.size.toFloat() else baseSize(ink)) * sizeUnit,
        leadingPx = (if (ink.inter) 5f else 4f) * unit, sizeUnit = sizeUnit, base = base, legacy = !ink.inter, palette = palette, marks = marks,
        snapPx = if (sheet.paper.sits) paperGapPx(sheet.paper, unit).toFloat() else 0f
    )
    val minPx = with(density) { minHeight.roundToPx() }
    val empty by remember(state) { derivedStateOf { state.rich.text.isEmpty() && state.rich.lines[0].kind == LineKind.TEXT && state.ink.objects.isEmpty() } }
    Box(modifier.fillMaxWidth()) {
        if (empty && !readOnly) Text(
            placeholder, color = c.tertiaryLabel, fontSize = if (base.size > 0) (base.size * zoom).sp else Nt.size.body,
            // v3.1: petunjuknya memakai huruf yang nanti dipakai menulis.
            fontFamily = if (base.font.isEmpty()) null else NoteFonts.family(base.font)
        )
        AndroidView(
            factory = { RichEditText(it) },
            update = { v ->
                v.onSticker = events.onSticker
                v.onCheckTap = events.onCheckTap
                v.onFull = events.onFull
                v.onLink = events.onLink
                v.onLinkNote = events.onLinkNote
                v.onBehindTap = events.onBehindTap
                if (v.minHeight != minPx) v.minHeight = minPx
                v.setReading(readOnly)
                v.bind(state, look)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
    DisposableEffect(state) { onDispose { state.view = null } }
}

/** Jarak garis kertas dalam piksel bulat, dipakai bersama oleh kertas dan tulisannya. */
fun paperGapPx(paper: com.notara.app.data.Paper, unit: Float): Int = (paper.gap * unit).roundToInt().coerceAtLeast(8)
