package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtDialog

/** Pilih warna sendiri: bidang warna, lintasan rona, dan kode heksnya. Hasilnya ARGB pekat. */
@Composable
fun ColorPickerDialog(initial: Int?, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val c = Nt.colors
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial ?: 0xFF4F7A54.toInt(), it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var bright by remember { mutableFloatStateOf(start[2]) }
    val color = Color.hsv(hue.coerceIn(0f, 360f), sat, bright)
    var typed by remember { mutableStateOf<String?>(null) }
    val hex = typed ?: "%06X".format(color.toArgb() and 0xFFFFFF)
    NtDialog("Warna sendiri", onDismiss, confirmText = "Pakai", onConfirm = { onPick(color.toArgb()) }) {
        Box(
            Modifier.fillMaxWidth().height(172.dp).clip(Nt.shape.medium).semantics { contentDescription = "Bidang warna" }
                .pointerInput(Unit) {
                    fun put(p: Offset) { typed = null; sat = (p.x / size.width).coerceIn(0f, 1f); bright = 1f - (p.y / size.height).coerceIn(0f, 1f) }
                    awaitEachGesture { val d = awaitFirstDown(); d.consume(); put(d.position); drag(d.id) { it.consume(); put(it.position) } }
                }
                .drawBehind {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val at = Offset(sat * size.width, (1 - bright) * size.height)
                    drawCircle(color, 10.dp.toPx(), at)
                    drawCircle(Color.White, 10.dp.toPx(), at, style = Stroke(2.5.dp.toPx()))
                }
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(34.dp).semantics { contentDescription = "Rona warna" }
                .pointerInput(Unit) {
                    fun put(x: Float) { typed = null; hue = (x / size.width).coerceIn(0f, 1f) * 360f }
                    awaitEachGesture { val d = awaitFirstDown(); d.consume(); put(d.position.x); drag(d.id) { it.consume(); put(it.position.x) } }
                }
                .drawBehind {
                    val h = 14.dp.toPx()
                    drawRoundRect(
                        Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.85f, 0.95f) }), Offset(0f, (size.height - h) / 2),
                        androidx.compose.ui.geometry.Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(h / 2)
                    )
                    val x = (hue / 360f * size.width).coerceIn(12.dp.toPx(), size.width - 12.dp.toPx())
                    drawCircle(Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f), 12.dp.toPx(), Offset(x, size.height / 2))
                    drawCircle(Color.White, 12.dp.toPx(), Offset(x, size.height / 2), style = Stroke(2.5.dp.toPx()))
                }
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(color).border(1.dp, c.separator, CircleShape))
            Text("Kode #", fontSize = Nt.size.callout, color = c.secondaryLabel)
            BasicTextField(
                value = hex, singleLine = true, cursorBrush = SolidColor(c.accent), textStyle = TextStyle(fontSize = Nt.size.body, color = c.label, fontFamily = Nt.font.sans),
                onValueChange = { t ->
                    val clean = t.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                    typed = clean
                    if (clean.length == 6) {
                        val hsv = FloatArray(3)
                        android.graphics.Color.colorToHSV(0xFF000000.toInt() or clean.toInt(16), hsv)
                        hue = hsv[0]; sat = hsv[1]; bright = hsv[2]
                    }
                },
                modifier = Modifier.width(96.dp).clip(Nt.shape.small).background(c.fill).padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }
    }
}
