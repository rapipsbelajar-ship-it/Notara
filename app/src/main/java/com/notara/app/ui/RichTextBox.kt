package com.notara.app.ui

import android.content.Context
import android.graphics.Typeface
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
import androidx.core.content.res.ResourcesCompat
import com.notara.app.R
import com.notara.app.data.InkLook
import com.notara.app.data.LineKind
import com.notara.app.ui.kit.Nt

/** Huruf catatan 2.9: Inter untuk isi, Caladea untuk judul di dalam tulisan. */
private object NoteFonts {
    private var cached: RichFonts? = null
    val system = RichFonts(Typeface.DEFAULT, null, null)

    fun bundled(context: Context): RichFonts = cached ?: runCatching {
        fun font(id: Int) = ResourcesCompat.getFont(context, id)!!
        RichFonts(font(R.font.inter_regular), font(R.font.inter_semibold), font(R.font.caladea_bold))
    }.getOrDefault(system).also { cached = it }
}

/** Ukuran dasar tulisan catatan; catatan bercoret dari 2.8 memakai ukuran lamanya. */
private fun baseSize(look: InkLook) = if (look.inter) 16.5f else 17f

/** Ukuran huruf di layar ini dalam persen dari ukuran dasar (pengaturan ukuran huruf HP). */
@Composable
fun textScalePercent(): Int = with(LocalDensity.current) { (16.5f.sp.toPx() / density / 16.5f * 100).toInt() }

/** Kotak tulis catatan di dalam Compose. Tingginya mengikuti isi (minimal [minHeight]). */
@Composable
fun RichTextBox(
    state: NoteEditorState,
    placeholder: String,
    minHeight: Dp,
    modifier: Modifier = Modifier,
    /** Halaman dikecilkan supaya muat (1 = ukuran asli). */
    zoom: Float = 1f,
    onSticker: ((Uri, () -> Unit) -> Unit)? = null,
    onCheckTap: () -> Unit = {},
    onFull: () -> Unit = {}
) {
    val c = Nt.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val scale = textScalePercent()
    state.textScale = scale
    val ink by remember(state) { derivedStateOf { state.ink.look } }
    val unit = density.density * zoom
    val look = RichLook(
        text = c.label.toArgb(), muted = c.secondaryLabel.toArgb(), faint = c.tertiaryLabel.toArgb(),
        accent = c.accent.toArgb(), onAccent = c.onTint.toArgb(), rule = c.accent.copy(alpha = 0.55f).toArgb(), codeFill = c.fill.toArgb(),
        unit = unit, textPx = baseSize(ink) * unit * (if (ink.scale > 0) ink.scale else scale) / 100f,
        leadingPx = (if (ink.inter) 5f else 4f) * unit,
        fonts = if (ink.inter) NoteFonts.bundled(context) else NoteFonts.system
    )
    val minPx = with(density) { minHeight.roundToPx() }
    val empty by remember(state) { derivedStateOf { state.rich.text.isEmpty() && state.rich.lines[0].kind == LineKind.TEXT } }
    Box(modifier.fillMaxWidth()) {
        if (empty) Text(placeholder, fontSize = Nt.size.body, color = c.tertiaryLabel)
        AndroidView(
            factory = { RichEditText(it) },
            update = { v ->
                v.onSticker = onSticker
                v.onCheckTap = onCheckTap
                v.onFull = onFull
                if (v.minHeight != minPx) v.minHeight = minPx
                v.bind(state, look)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
    DisposableEffect(state) { onDispose { state.view = null } }
}
