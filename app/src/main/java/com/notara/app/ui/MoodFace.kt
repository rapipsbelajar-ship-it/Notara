package com.notara.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.rememberHaptics

val MoodLabels = listOf("Buruk", "Kurang", "Biasa", "Baik", "Senang")

/** Pigmen tiap mood, 1..5. */
@Composable
fun moodColor(mood: Int): Color {
    val c = Nt.colors
    return when (mood) { 1 -> c.red; 2 -> c.orange; 3 -> c.yellow; 4 -> c.teal; 5 -> c.green; else -> c.fill }
}

/** Wajah mood buatan Notara. [mood] 1..5; [filled] false = garis saja. */
@Composable
fun MoodFace(mood: Int, modifier: Modifier = Modifier, size: Dp = 36.dp, filled: Boolean = true) {
    val c = Nt.colors
    val pigment = moodColor(mood)
    val on by animateFloatAsState(if (filled) 1f else 0f, Nt.motion.move(), label = "face")
    val line by animateColorAsState(if (filled) c.onTint else c.secondaryLabel, Nt.motion.move(), label = "line")
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        if (on < 1f) drawCircle(c.tertiaryLabel.copy(alpha = 0.55f), r - 0.8.dp.toPx(), style = Stroke(1.4.dp.toPx()))
        if (on > 0f) drawCircle(pigment.copy(alpha = on), r)
        val eye = r * 0.1f
        // Mata turun sedikit saat sedih, mulut melengkung sesuai mood.
        val ey = center.y - r * (0.16f + 0.02f * mood)
        drawCircle(line, eye, Offset(center.x - r * 0.34f, ey))
        drawCircle(line, eye, Offset(center.x + r * 0.34f, ey))
        val bend = (mood - 3) / 2f
        val my = center.y + r * (0.32f - 0.08f * bend)
        val mouth = Path().apply {
            moveTo(center.x - r * 0.36f, my)
            quadraticBezierTo(center.x, my + r * 0.5f * bend, center.x + r * 0.36f, my)
        }
        drawPath(mouth, line, style = Stroke(r * 0.12f, cap = StrokeCap.Round))
    }
}

/** Lima wajah untuk dipilih. Mengetuk yang aktif membatalkannya (0). */
@Composable
fun MoodPicker(mood: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (value in 1..5) {
            val on = mood == value
            Column(
                Modifier.weight(1f)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { haptics.tick(); onPick(if (on) 0 else value) }
                    .clearAndSetSemantics {
                        contentDescription = MoodLabels[value - 1]; role = Role.RadioButton; selected = on
                        onClick { onPick(if (on) 0 else value); true }
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MoodFace(value, size = 42.dp, filled = on)
                Spacer(Modifier.height(6.dp))
                Text(MoodLabels[value - 1], fontSize = Nt.size.caption, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) c.label else c.secondaryLabel, maxLines = 1)
            }
        }
    }
}
