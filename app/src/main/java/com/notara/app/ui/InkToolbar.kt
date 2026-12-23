package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.notara.app.data.DrawInput
import com.notara.app.data.InkTool
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics

/**
 * Bilah saat mencoret, dua baris: alat di atas, warna (atau tebal) di bawah. Tebal dibuka lewat
 * tombol titik, jadi pilihan yang jarang dipakai tidak memenuhi bilah.
 */
@Composable
fun InkToolbar(brush: InkBrush, input: DrawInput, onInput: (DrawInput) -> Unit, onType: () -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var sizing by remember { mutableStateOf(false) }
    var inputMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        if (brush.hint) {
            Text(
                if (input == DrawInput.STYLUS) "Stylus mencoret, jari menggulir halaman" else "Satu jari mencoret, dua jari menggulir halaman",
                style = Nt.text.number, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(start = 18.dp, top = 9.dp)
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolIcon(Icons.Rounded.Keyboard, "Kembali mengetik", onClick = onType)
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                val pick = { t: InkTool? ->
                    haptics.tick()
                    // Alat yang sama diketuk lagi: atur tebalnya.
                    if (brush.tool == t && t != null) sizing = !sizing else { brush.use(t); sizing = false }
                }
                ToolButton("Pena", brush.tool == InkTool.PEN, { pick(InkTool.PEN) }) { penArt(inkColor(c, brush.colorOf(InkTool.PEN)), c) }
                ToolButton("Spidol", brush.tool == InkTool.MARKER, { pick(InkTool.MARKER) }) { markerArt(inkColor(c, brush.colorOf(InkTool.MARKER)), c) }
                ToolButton("Stabilo", brush.tool == InkTool.HIGHLIGHT, { pick(InkTool.HIGHLIGHT) }) { highlighterArt(inkColor(c, brush.colorOf(InkTool.HIGHLIGHT)), c) }
                ToolButton("Penghapus", brush.tool == null, { pick(null) }) { eraserArt(c) }
            }
            Box {
                ToolIcon(Icons.Rounded.TouchApp, "Yang mencoret: ${input.label}") { inputMenu = true }
                NtContextMenu(
                    expanded = inputMenu, onDismiss = { inputMenu = false },
                    actions = DrawInput.entries.map { m -> MenuAction(m.label, if (m == input) Icons.Rounded.Check else null) { onInput(m) } }
                )
            }
        }
        Hairline(startInset = 0.dp, color = c.separator.copy(alpha = c.separator.alpha * 0.6f))
        AnimatedContent(sizing || brush.tool == null, Modifier.fillMaxWidth().height(50.dp), transitionSpec = { fadeIn(Nt.motion.quick()) togetherWith fadeOut(Nt.motion.quick()) }, label = "ink") { size ->
            Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (size) {
                    if (brush.tool != null) SizeDot(brush, open = true) { haptics.tick(); sizing = false }
                    ThicknessSlider(brush, Modifier.weight(1f).padding(horizontal = 10.dp))
                } else {
                    InkColorNames.forEachIndexed { i, name ->
                        InkDot(inkColor(c, i), name, brush.color == i, Modifier.weight(1f)) { haptics.tick(); brush.color = i }
                    }
                    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(22.dp).background(c.separator))
                    SizeDot(brush, open = false) { haptics.tick(); sizing = true }
                }
            }
        }
    }
}

@Composable
private fun InkDot(color: Color, name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val size by animateDpAsState(if (on) 30.dp else 22.dp, Nt.motion.quick(), label = "dot")
    Box(
        modifier.height(44.dp).bounceClick(pressedScale = 0.85f, onClick = onClick).semantics { contentDescription = name + if (on) ", dipilih" else "" },
        contentAlignment = Alignment.Center
    ) {
        if (on) Box(Modifier.size(size).border(2.dp, color, CircleShape))
        Box(Modifier.size(if (on) 20.dp else size).clip(CircleShape).background(color))
    }
}

/** Titik sebesar goresannya: menunjukkan tebal sekarang dan membuka pengaturnya. */
@Composable
private fun SizeDot(brush: InkBrush, open: Boolean, onClick: () -> Unit) {
    val c = Nt.colors
    val color = brush.tool?.let { inkColor(c, brush.colorOf(it)) } ?: c.secondaryLabel
    Box(
        Modifier.size(44.dp).bounceClick(pressedScale = 0.85f, onClick = onClick)
            .semantics { contentDescription = if (open) "Kembali ke warna" else "Tebal goresan" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(32.dp)) {
            drawCircle(if (open) c.accentWash else c.fill)
            val r = (brush.width * density / 2).coerceIn(1.2f * density, size.width * 0.42f)
            drawCircle(color, r)
        }
    }
}

/** Pengatur tebal berbentuk baji: kiri tipis, kanan tebal, persis seperti hasilnya. */
@Composable
private fun ThicknessSlider(brush: InkBrush, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val color = brush.tool?.let { inkColor(c, brush.colorOf(it)) } ?: c.secondaryLabel
    Canvas(
        modifier.height(44.dp)
            .semantics {
                contentDescription = if (brush.tool == null) "Besar penghapus" else "Tebal goresan"
                progressBarRangeInfo = ProgressBarRangeInfo(brush.level, 0f..1f)
                setProgress { brush.level = it; brush.keepLevel(); true }
            }
            .pointerInput(brush) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val pad = 14.dp.toPx()
                    fun at(x: Float) { brush.level = (x - pad) / (size.width - pad * 2) }
                    down.consume()
                    at(down.position.x)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        at(change.position.x)
                        change.consume()
                        if (!change.pressed) break
                    }
                    brush.keepLevel()
                }
            }
    ) {
        val pad = 14.dp.toPx()
        val mid = size.height / 2
        val thick = 7.dp.toPx()
        val x = pad + (size.width - pad * 2) * brush.level
        fun wedge(to: Float) = Path().apply {
            val h = thick * (to - pad) / (size.width - pad * 2)
            moveTo(pad, mid - 0.8f * density); lineTo(to, mid - h - 0.8f * density); lineTo(to, mid + h + 0.8f * density); lineTo(pad, mid + 0.8f * density); close()
        }
        drawPath(wedge(size.width - pad), c.fill)
        drawPath(wedge(x), color)
        drawCircle(c.elevated, 13.dp.toPx(), Offset(x, mid))
        drawCircle(c.separator, 13.dp.toPx(), Offset(x, mid), style = Stroke(1.dp.toPx()))
        drawCircle(color, 5.dp.toPx(), Offset(x, mid))
    }
}

@Composable
private fun ToolButton(label: String, selected: Boolean, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    val lift by animateDpAsState(if (selected) 2.dp else 13.dp, Nt.motion.settle(), label = "tool")
    Box(
        Modifier.width(50.dp).height(50.dp).clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .bounceClick(onClick = onClick)
            .semantics { contentDescription = label + if (selected) ", dipilih" else "" }
    ) {
        Canvas(Modifier.align(Alignment.TopCenter).absoluteOffset(y = lift).width(30.dp).height(62.dp)) { art() }
    }
}

// Alat digambar sendiri: badan alat dengan ujung sesuai jenisnya, berwarna tinta yang dipilih.
private fun metal(c: NotaraColors) = if (c.dark) Color(0xFF969A8B) else Color(0xFFB9B9A8)

private fun DrawScope.toolBody(top: Float, w: Float, c: NotaraColors, band: Color) {
    val body = if (c.dark) Color(0xFF434A40) else Color(0xFFDFE0D1)
    val left = (size.width - w) / 2
    drawRoundRect(body, Offset(left, top), Size(w, size.height - top), CornerRadius(3.dp.toPx()))
    drawRect(lerp(body, Color.White, 0.16f), Offset(left + w * 0.16f, top), Size(w * 0.18f, size.height - top))
    drawRect(band, Offset(left, top + 8.dp.toPx()), Size(w, 5.dp.toPx()))
}

private fun DrawScope.cone(top: Float, bottom: Float, wTop: Float, wBottom: Float, color: Color) {
    val x = size.width / 2
    drawPath(Path().apply {
        moveTo(x - wTop / 2, top); lineTo(x + wTop / 2, top); lineTo(x + wBottom / 2, bottom); lineTo(x - wBottom / 2, bottom); close()
    }, color)
}

private fun DrawScope.penArt(ink: Color, c: NotaraColors) {
    val u = 1.dp.toPx()
    cone(3 * u, 9 * u, 1.6f * u, 4.5f * u, ink)
    cone(9 * u, 20 * u, 4.5f * u, 12 * u, metal(c))
    toolBody(20 * u, 14 * u, c, ink)
}

private fun DrawScope.markerArt(ink: Color, c: NotaraColors) {
    val u = 1.dp.toPx()
    drawRoundRect(ink, Offset(size.width / 2 - 4 * u, 4 * u), Size(8 * u, 10 * u), CornerRadius(4 * u))
    cone(11 * u, 19 * u, 11 * u, 18 * u, metal(c))
    toolBody(19 * u, 20 * u, c, ink)
}

private fun DrawScope.highlighterArt(ink: Color, c: NotaraColors) {
    val u = 1.dp.toPx()
    val x = size.width / 2
    drawPath(Path().apply { moveTo(x - 6 * u, 8 * u); lineTo(x + 6 * u, 3 * u); lineTo(x + 6 * u, 14 * u); lineTo(x - 6 * u, 14 * u); close() }, ink)
    cone(13 * u, 19 * u, 14 * u, 22 * u, metal(c))
    toolBody(19 * u, 23 * u, c, ink)
}

private fun DrawScope.eraserArt(c: NotaraColors) {
    val u = 1.dp.toPx()
    drawRoundRect(if (c.dark) Color(0xFFC98F86) else Color(0xFFDDA79C), Offset(size.width / 2 - 10 * u, 5 * u), Size(20 * u, 20 * u), CornerRadius(7 * u))
    toolBody(19 * u, 22 * u, c, metal(c))
}
