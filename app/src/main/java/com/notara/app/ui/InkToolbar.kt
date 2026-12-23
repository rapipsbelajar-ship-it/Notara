package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.notara.app.data.DrawInput
import com.notara.app.data.InkTool
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtSlider
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlin.math.roundToInt

/** Yang dibuka atau diubah dari bilah coret di luar alatnya sendiri. */
class InkCommands(
    val onType: () -> Unit, val onResetZoom: () -> Unit,
    /** Yang null tidak ditampilkan (halaman PDF tidak punya kertas, penggaris, dan laso). */
    val onPaper: (() -> Unit)? = null, val onRuler: (() -> Unit)? = null, val lasso: Boolean = true,
    val typeIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.Keyboard, val typeLabel: String = "Kembali mengetik"
)

/**
 * Bilah saat mencoret, dua baris: alat di atas, warna (atau tebal dan kepekatan) di bawah. Tebal dibuka lewat
 * tombol titik, dan yang jarang dipakai ada di menu pengaturannya.
 */
@Composable
fun InkToolbar(
    brush: InkBrush, input: DrawInput, onInput: (DrawInput) -> Unit, ruler: Boolean, zoomed: Boolean, commands: InkCommands, modifier: Modifier = Modifier
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var sizing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        if (brush.hint) {
            Text(
                if (input == DrawInput.STYLUS) "Stylus mencoret, jari menggulir halaman" else "Satu jari mencoret, dua jari menggeser dan membesarkan",
                style = Nt.text.number, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(start = 18.dp, top = 9.dp)
            )
        }
        val pick = { t: InkTool? ->
            haptics.tick()
            // Alat yang sama diketuk lagi: atur tebalnya.
            if (brush.tool == t && t != null && !brush.lasso) sizing = !sizing else { brush.use(t); sizing = false }
        }
        val tools: @Composable (Modifier) -> Unit = { m ->
            Row(m.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                InkTool.entries.forEach { t ->
                    ToolButton(t.label, brush.tool == t && !brush.lasso, { pick(t) }) { toolArt(t, toolColor(c, t, brush.colorOf(t)), c) }
                }
                ToolButton("Penghapus", brush.tool == null && !brush.lasso, { pick(null) }) { eraserArt(c) }
                if (commands.lasso) ToolButton("Laso, pilih coretan", brush.lasso, { haptics.tick(); sizing = false; brush.useLasso() }) { lassoArt(c) }
                if (brush.presets.isNotEmpty()) {
                    ToolDivider()
                    brush.presets.forEach { p ->
                        val on = !brush.lasso && brush.asPreset == p
                        ToolButton("Favorit: ${p.tool.label.lowercase()}", on, { haptics.tick(); sizing = false; brush.apply(p) }, small = true) { toolArt(p.tool, toolColor(c, p.tool, p.color).copy(alpha = 1f), c) }
                    }
                }
            }
        }
        val more: @Composable () -> Unit = {
            Box {
                ToolIcon(Icons.Rounded.Tune, "Pengaturan coret") { menu = true }
                fun mark(on: Boolean) = if (on) Icons.Rounded.Check else null
                NtContextMenu(
                    expanded = menu, onDismiss = { menu = false },
                    actions = listOfNotNull(
                        commands.onRuler?.let { MenuAction("Penggaris", if (ruler) Icons.Rounded.Check else Icons.Rounded.Straighten) { it() } },
                        MenuAction("Rapikan bentuk", if (brush.shapes) Icons.Rounded.Check else Icons.Rounded.Category) { brush.useShapes(!brush.shapes) },
                        MenuAction("Hapus satu goresan utuh", if (brush.wholeStroke) Icons.Rounded.Check else Icons.Rounded.CleaningServices) { brush.eraseWhole(!brush.wholeStroke) },
                        commands.onPaper?.let { MenuAction("Kertas dan huruf", Icons.Rounded.Description) { it() } }
                    ) + (if (zoomed) listOf(MenuAction("Kembalikan ukuran layar", Icons.Rounded.ZoomOutMap) { commands.onResetZoom() }) else emptyList()) +
                        DrawInput.entries.map { m -> MenuAction(m.label, mark(m == input) ?: Icons.Rounded.TouchApp) { onInput(m) } }
                )
            }
        }
        val ink: @Composable (Modifier) -> Unit = { m ->
            val mode = when { brush.lasso -> InkRow.LASSO; sizing || brush.tool == null -> InkRow.SIZE; else -> InkRow.COLORS }
            AnimatedContent(mode, m.height(50.dp), transitionSpec = { fadeIn(Nt.motion.quick()) togetherWith fadeOut(Nt.motion.quick()) }, label = "ink") { row ->
                Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    when (row) {
                        InkRow.LASSO -> Text(
                            "Lingkari coretan untuk memindah, memutar, atau mengubah ukurannya", fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 2,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        InkRow.SIZE -> {
                            if (brush.tool != null) SizeDot(brush, open = true) { haptics.tick(); sizing = false }
                            ThicknessSlider(brush, Modifier.weight(1f).padding(horizontal = 8.dp))
                            if (brush.tool != null) {
                                OpacitySlider(brush, Modifier.weight(1f).padding(horizontal = 8.dp))
                                val saved = brush.asPreset in brush.presets
                                ToolIcon(if (saved) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (saved) "Hapus dari favorit" else "Simpan sebagai alat favorit", on = saved) {
                                    haptics.success(); brush.togglePreset()
                                }
                            }
                        }
                        InkRow.COLORS -> {
                            var custom by remember { mutableStateOf(false) }
                            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                                val dot = Modifier.width(41.dp)
                                InkColorNames.forEachIndexed { i, name -> InkDot(if (brush.tool == InkTool.HIGHLIGHT) markColor(c, i) else inkColor(c, i), name, brush.color == i, dot) { haptics.tick(); brush.color = i } }
                                brush.customs.forEach { v -> InkDot(inkColor(c, v), "Warna sendiri", brush.color == v, dot) { haptics.tick(); brush.color = v } }
                                Box(
                                    dot.height(44.dp).bounceClick(pressedScale = 0.85f) { custom = true }.semantics { contentDescription = "Buat warna sendiri" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.size(22.dp).clip(CircleShape).background(Rainbow), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                            if (custom) ColorPickerDialog(brush.color.takeIf { it !in 0..7 }, { custom = false }) { custom = false; brush.addCustom(it) }
                            Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(22.dp).background(c.separator))
                            SizeDot(brush, open = false) { haptics.tick(); sizing = true }
                        }
                    }
                }
            }
        }
        // HP dimiringkan atau tablet: satu baris saja, supaya halamannya tetap luas.
        if (LocalConfiguration.current.screenWidthDp >= 600) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(commands.typeIcon, commands.typeLabel, onClick = commands.onType)
                tools(Modifier.weight(1.1f).padding(horizontal = 8.dp))
                Box(Modifier.width(1.dp).height(22.dp).background(c.separator))
                ink(Modifier.weight(1f))
                more()
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolIcon(commands.typeIcon, commands.typeLabel, onClick = commands.onType)
                tools(Modifier.weight(1f).padding(horizontal = 4.dp))
                more()
            }
            Hairline(startInset = 0.dp, color = c.separator.copy(alpha = c.separator.alpha * 0.6f))
            ink(Modifier.fillMaxWidth())
        }
    }
}

private enum class InkRow { COLORS, SIZE, LASSO }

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
    val color = brush.tool?.let { toolColor(c, it, brush.colorOf(it)) } ?: c.secondaryLabel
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
    NtSlider(
        value = brush.level, description = if (brush.tool == null) "Besar penghapus" else "Tebal goresan", modifier = modifier, wedge = true,
        color = brush.tool?.let { toolColor(c, it, brush.colorOf(it)) } ?: c.secondaryLabel, onChange = { brush.level = it }, onDone = { brush.keepLevel() }
    )
}

/** Kepekatan 10..100 persen; tulisannya ikut memudar supaya jelas akibatnya. */
@Composable
private fun OpacitySlider(brush: InkBrush, modifier: Modifier = Modifier) {
    val c = Nt.colors
    NtSlider(
        value = (brush.opacity - 10) / 90f, description = "Kepekatan ${brush.opacity} persen", modifier = modifier,
        color = brush.tool?.let { toolColor(c, it, brush.colorOf(it)).copy(alpha = brush.opacity / 100f) } ?: c.secondaryLabel,
        onChange = { brush.opacity = 10 + (it * 90).roundToInt() }, onDone = { brush.keepLevel() }
    )
}

@Composable
private fun ToolButton(label: String, selected: Boolean, onClick: () -> Unit, small: Boolean = false, art: DrawScope.() -> Unit) {
    val lift by animateDpAsState(if (selected) 2.dp else 13.dp, Nt.motion.settle(), label = "tool")
    Box(
        Modifier.width(if (small) 38.dp else 46.dp).height(50.dp).clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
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

private fun DrawScope.toolArt(tool: InkTool, ink: Color, c: NotaraColors) = when (tool) {
    InkTool.PEN -> penArt(ink, c)
    InkTool.FOUNTAIN -> fountainArt(ink, c)
    InkTool.PENCIL -> pencilArt(ink, c)
    InkTool.MARKER -> markerArt(ink, c)
    InkTool.HIGHLIGHT -> highlighterArt(ink, c)
}

private fun DrawScope.fountainArt(ink: Color, c: NotaraColors) {
    val u = 1.dp.toPx()
    val x = size.width / 2
    // Mata pena: lancip, melebar, lalu menyempit ke lehernya.
    drawPath(Path().apply {
        moveTo(x, 2 * u); cubicTo(x + 2 * u, 8 * u, x + 6.5f * u, 11 * u, x + 5 * u, 19 * u)
        lineTo(x - 5 * u, 19 * u); cubicTo(x - 6.5f * u, 11 * u, x - 2 * u, 8 * u, x, 2 * u); close()
    }, metal(c))
    drawLine(ink, Offset(x, 3 * u), Offset(x, 12 * u), 1.4f * u)
    drawCircle(ink, 1.6f * u, Offset(x, 13 * u))
    toolBody(19 * u, 13 * u, c, ink)
}

private fun DrawScope.pencilArt(ink: Color, c: NotaraColors) {
    val u = 1.dp.toPx()
    cone(3 * u, 8 * u, 1.2f * u, 4.6f * u, ink)
    cone(8 * u, 19 * u, 4.6f * u, 14 * u, if (c.dark) Color(0xFFB59B72) else Color(0xFFE2C79C))
    val x = size.width / 2
    drawRect(ink, Offset(x - 7 * u, 19 * u), Size(14 * u, size.height - 19 * u))
    drawRect(lerp(ink, Color.White, 0.25f), Offset(x - 2.4f * u, 19 * u), Size(4.8f * u, size.height - 19 * u))
}

private fun DrawScope.lassoArt(c: NotaraColors) {
    val u = 1.dp.toPx()
    val x = size.width / 2
    drawOval(
        c.accent, Offset(x - 11 * u, 5 * u), Size(22 * u, 17 * u),
        style = androidx.compose.ui.graphics.drawscope.Stroke(2 * u, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4 * u, 3 * u)))
    )
    drawPath(Path().apply { moveTo(x - 4 * u, 21 * u); cubicTo(x - 9 * u, 27 * u, x + 3 * u, 29 * u, x - 2 * u, 38 * u) }, c.accent, style = androidx.compose.ui.graphics.drawscope.Stroke(2 * u))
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
