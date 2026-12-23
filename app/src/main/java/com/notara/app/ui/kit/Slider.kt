package com.notara.app.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

/**
 * Pengatur geser 0..1. [wedge] = lintasannya berbentuk baji (tipis ke tebal) untuk ketebalan pena.
 * [onChange] dipanggil selama digeser, [onDone] sekali saat dilepas.
 */
@Composable
fun NtSlider(
    value: Float,
    description: String,
    modifier: Modifier = Modifier,
    wedge: Boolean = false,
    color: Color = Nt.colors.accent,
    onDone: () -> Unit = {},
    onChange: (Float) -> Unit
) {
    val c = Nt.colors
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    Canvas(
        modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { change(it.coerceIn(0f, 1f)); done(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val pad = 14.dp.toPx()
                    fun at(x: Float) = change(((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f))
                    down.consume()
                    at(down.position.x)
                    while (true) {
                        val p = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        at(p.position.x)
                        p.consume()
                        if (!p.pressed) break
                    }
                    done()
                }
            }
    ) {
        val pad = 14.dp.toPx()
        val mid = size.height / 2
        val span = size.width - pad * 2
        val x = pad + span * value.coerceIn(0f, 1f)
        val thin = (if (wedge) 0.8f else 2f) * density
        val grow = if (wedge) 7.dp.toPx() else 0f
        fun track(to: Float) = Path().apply {
            val h = thin + grow * (to - pad) / span
            moveTo(pad, mid - thin); lineTo(to, mid - h); lineTo(to, mid + h); lineTo(pad, mid + thin); close()
        }
        drawPath(track(size.width - pad), c.fill)
        drawPath(track(x), color)
        drawCircle(c.elevated, 13.dp.toPx(), Offset(x, mid))
        drawCircle(c.separator, 13.dp.toPx(), Offset(x, mid), style = Stroke(1.dp.toPx()))
        drawCircle(color, 5.dp.toPx(), Offset(x, mid))
    }
}
