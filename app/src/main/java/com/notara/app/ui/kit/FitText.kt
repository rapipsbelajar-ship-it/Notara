package com.notara.app.ui.kit

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/**
 * Satu baris teks yang mengecil bila tempatnya kurang, paling kecil [minScale] kali. Dipakai di
 * tombol dan judul supaya di HP kecil atau huruf sistem besar kata-katanya tetap terbaca utuh.
 */
@Composable
fun FitText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, minScale: Float = 0.72f) {
    var scale by remember(text, style.fontSize) { mutableFloatStateOf(1f) }
    var ready by remember(text, style.fontSize) { mutableStateOf(false) }
    Text(
        text, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        style = if (scale == 1f) style else style.copy(fontSize = style.fontSize * scale),
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = {
            if (it.hasVisualOverflow && scale > minScale) scale = (scale * 0.94f).coerceAtLeast(minScale) else ready = true
        }
    )
}
