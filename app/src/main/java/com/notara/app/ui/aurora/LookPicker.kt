package com.notara.app.ui.aurora

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.notara.app.data.Look
import com.notara.app.ui.auroraColors
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.notaraColors

/** Dua gaya sebagai gambar kecil layarnya, jadi bedanya terlihat sebelum dipilih. */
@Composable
fun LookPicker(look: Look, glow: Int, dark: Boolean, accent: Int, onPick: (Look) -> Unit) {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Look.entries.forEach { l ->
            val on = l == look
            val palette = remember(l, glow, dark, accent) { if (l == Look.AURORA) auroraColors(glow) else notaraColors(dark, accent) }
            Column(
                Modifier.weight(1f).bounceClick(pressedScale = 0.98f) { if (!on) onPick(l) }.semantics(mergeDescendants = true) { selected = on; contentDescription = "Gaya ${l.label}" }
            ) {
                Canvas(
                    Modifier.fillMaxWidth().height(150.dp).clip(Nt.shape.large)
                        .border(if (on) 2.dp else 1.dp, if (on) c.accent else c.separator, Nt.shape.large)
                ) { sketch(palette) }
                Text(l.label, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = if (on) c.accent else c.label, modifier = Modifier.padding(start = 6.dp, top = 8.dp))
                Text(l.hint, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

private fun DrawScope.sketch(c: NotaraColors) {
    drawRect(c.groupedBackground)
    val glow = c.glow
    if (glow != null) {
        drawRect(Brush.radialGradient(0f to glow.high.copy(alpha = 0.95f), 1f to glow.high.copy(alpha = 0f), center = Offset(size.width * 0.3f, 0f), radius = size.width * 0.95f))
        drawRect(Brush.radialGradient(0f to glow.low.copy(alpha = 0.7f), 1f to glow.low.copy(alpha = 0f), center = Offset(size.width, size.height * 0.3f), radius = size.width * 0.7f))
    }
    val u = size.width / 100f
    fun bar(x: Float, y: Float, w: Float, h: Float, color: androidx.compose.ui.graphics.Color, r: Float = h / 2) = drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u))
    bar(9f, 12f, 40f, 6f, c.label)
    bar(9f, 22f, 26f, 3f, c.secondaryLabel)
    if (glow != null) {
        drawRoundRect(Brush.linearGradient(listOf(c.accentFill, c.accent)), Offset(9f * u, 33f * u), Size(82f * u, 30f * u), CornerRadius(6f * u))
        bar(15f, 52f, 34f, 5f, c.label)
    } else {
        bar(9f, 33f, 82f, 30f, c.cell, 6f)
        bar(15f, 40f, 44f, 3.4f, c.label)
        bar(15f, 48f, 30f, 3f, c.secondaryLabel)
    }
    bar(9f, 71f, 60f, 3f, c.secondaryLabel)
    val bottom = size.height - 9f * u
    drawRoundRect(if (glow != null) c.elevated else if (c.dark) c.elevated else c.cell, Offset(9f * u, bottom - 13f * u), Size(64f * u, 13f * u), CornerRadius(6.5f * u))
    drawCircle(c.accentFill, 5f * u, Offset(17f * u, bottom - 6.5f * u))
    for (i in 1..4) drawCircle(c.secondaryLabel, 1.6f * u, Offset((17f + 12f * i) * u, bottom - 6.5f * u))
    drawCircle(if (glow != null) c.label else c.accentFill, 6.5f * u, Offset(84f * u, bottom - 6.5f * u))
}
