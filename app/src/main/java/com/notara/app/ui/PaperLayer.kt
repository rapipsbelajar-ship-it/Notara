package com.notara.app.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import com.notara.app.data.Paper
import com.notara.app.data.PaperKind
import com.notara.app.data.PaperTone
import com.notara.app.ui.kit.LocalNotaraColors
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt

/** Warna halaman untuk kertas [tone]. Kertas terang selalu memakai tinta gelap, dan sebaliknya. */
fun paperColors(tone: PaperTone, current: NotaraColors, accentIndex: Int): NotaraColors = when (tone) {
    PaperTone.DEFAULT -> current
    PaperTone.WHITE -> notaraColors(false, accentIndex).copy(background = Color(0xFFFFFFFF), fill = Color(0xFFEDEDE8))
    PaperTone.CREAM -> notaraColors(false, accentIndex).copy(background = Color(0xFFF7EFDC), fill = Color(0xFFEADFC4), separator = Color(0xFFDDD0B2))
    PaperTone.SAGE -> notaraColors(false, accentIndex).copy(background = Color(0xFFE9F0E2), fill = Color(0xFFD8E3CE), separator = Color(0xFFC6D4BB))
    PaperTone.DARK -> notaraColors(true, accentIndex).copy(background = Color(0xFF1D211C))
}

/** Isi halaman memakai warna kertasnya; bilah di luar halaman tetap warna aplikasi. */
@Composable
fun OnPaper(tone: PaperTone, content: @Composable () -> Unit) {
    val now = Nt.colors
    val index = LocalAccentIndex.current
    CompositionLocalProvider(LocalNotaraColors provides remember(tone, now, index) { paperColors(tone, now, index) }, content = content)
}

/** Jarak garis kiri Cornell dari tepi halaman (dp), dan tinggi bagian ringkasannya. */
const val CORNELL_CUE = 92f

/** Garis kertas di belakang tulisan. Seperti lapisan coretan, tingginya hanya setinggi layar. */
@Composable
fun PaperLayer(paper: Paper, page: PageGeometry, modifier: Modifier = Modifier) {
    if (!paper.ruled) return
    val c = Nt.colors
    Spacer(modifier.graphicsLayer().drawBehind {
        val w = page.window()
        paperLines(paper, page.unit, w.start.coerceAtLeast(0f), w.endInclusive, page.width.toFloat(), page.bodyTop, c)
    })
}

/** Garis [paper] dari [from] sampai [to] px. Sejajar dengan dasar tulisan, jadi dihitung dari atas kotak tulisan [base]. */
internal fun DrawScope.paperLines(paper: Paper, unit: Float, from: Float, to: Float, wide: Float, base: Float, c: NotaraColors) {
    val rule = (if (c.dark) Color(0xFF7E93A6) else Color(0xFF5C84A8)).copy(alpha = if (c.dark) 0.26f else 0.3f)
    val gap = paperGapPx(paper, density * unit).toFloat()
    fun first(step: Float): Float { val n = kotlin.math.ceil((from - base) / step); return base + n * step }
    val thin = 1f.coerceAtLeast(0.8f * density)
    when (paper.kind) {
        PaperKind.PLAIN -> Unit
        PaperKind.LINED, PaperKind.CORNELL -> {
            var y = first(gap)
            while (y < to) { if (y >= base) drawLine(rule, Offset(0f, y), Offset(wide, y), thin); y += gap }
            if (paper.kind == PaperKind.LINED) return
            val x = CORNELL_CUE * density * unit
            drawLine(c.red.copy(alpha = if (c.dark) 0.42f else 0.4f), Offset(x, base.coerceAtLeast(from)), Offset(x, to), 1.4f * density)
        }
        PaperKind.GRID -> {
            val step = gap * 0.75f
            var y = first(step)
            while (y < to) { drawLine(rule, Offset(0f, y), Offset(wide, y), thin); y += step }
            var x = (wide % step) / 2
            while (x < wide) { drawLine(rule, Offset(x, from), Offset(x, to), thin); x += step }
        }
        PaperKind.DOTS -> {
            val step = gap * 0.75f
            val r = 1.15f * density
            var y = first(step)
            while (y < to) {
                var x = (wide % step) / 2
                while (x < wide) { drawCircle(rule.copy(alpha = rule.alpha * 1.9f), r, Offset(x, y)); x += step }
                y += step
            }
        }
    }
}
