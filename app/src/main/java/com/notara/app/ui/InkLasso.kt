package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.notara.app.data.InkDoc
import com.notara.app.data.InkFrame
import com.notara.app.data.InkItem
import com.notara.app.data.InkStroke
import com.notara.app.data.Shapes
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtContextMenu
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Goresan yang dipilih dengan laso: digeser, dibesarkan, diputar, disalin, atau dihapus bersama. */
@Stable
class LassoSelection {
    private class Picked(val index: Int, val stroke: InkStroke, val points: List<Pair<Float, Float>>, val width: Float)

    private var picked: List<Picked> = emptyList()
    /** Coretan terakhir yang dibuat pilihan ini; bila berbeda, pilihannya sudah basi. */
    private var doc by mutableStateOf<InkDoc?>(null)
    private var base = Rect.Zero
    private var before: NoteEditorState.Snapshot? = null
    var move by mutableStateOf(Offset.Zero)
        private set
    var scale by mutableFloatStateOf(1f)
        private set
    var turn by mutableFloatStateOf(0f)
        private set
    private var handle = false
    private var arm = Offset.Zero

    fun active(state: NoteEditorState): Boolean = picked.isNotEmpty() && doc === state.ink
    fun clear() { picked = emptyList(); doc = null; reset() }
    private fun reset() { move = Offset.Zero; scale = 1f; turn = 0f }

    /** Kotak pilihan sekarang (dp halaman), sebelum diputar. */
    val bounds: Rect get() = Rect(base.center + move, 1f).let { Rect(it.center.x - base.width * scale / 2, it.center.y - base.height * scale / 2, it.center.x + base.width * scale / 2, it.center.y + base.height * scale / 2) }

    fun choose(state: NoteEditorState, frame: InkFrame, poly: List<Pair<Float, Float>>, density: Float) {
        clear()
        if (poly.isEmpty()) return
        val w = poly.maxOf { it.first } - poly.minOf { it.first }
        val h = poly.maxOf { it.second } - poly.minOf { it.second }
        val tap = hypot(w, h) < 14f
        var found = state.ink.items.withIndex().mapNotNull { (i, s) ->
            if (s !is InkStroke) return@mapNotNull null
            val pts = frame.points(s)
            val hit = if (pts.isEmpty()) false else if (tap) pts.any { hypot(it.first - poly[0].first, it.second - poly[0].second) < 14f }
            else pts.count { Shapes.inside(it.first, it.second, poly) } >= pts.size * 0.6f
            if (hit) Picked(i, s, pts, s.width * frame.unit(s)) else null
        }
        if (tap) found = found.takeLast(1)
        pick(state, found)
    }

    private fun pick(state: NoteEditorState, found: List<Picked>) {
        picked = found
        if (found.isEmpty()) return
        doc = state.ink
        val all = found.flatMap { p -> p.points.map { it to p.width / 2 } }
        base = Rect(all.minOf { it.first.first - it.second }, all.minOf { it.first.second - it.second }, all.maxOf { it.first.first + it.second }, all.maxOf { it.first.second + it.second })
        reset()
    }

    /** Pegangan ada di sudut kanan bawah kotak. */
    private fun corner(): Offset {
        val b = bounds
        val v = Offset(b.width / 2, b.height / 2)
        val a = turn * PI / 180
        return b.center + Offset((v.x * cos(a) - v.y * sin(a)).toFloat(), (v.x * sin(a) + v.y * cos(a)).toFloat())
    }

    fun grab(pagePx: Offset, density: Float, zoom: Float): Boolean {
        if (picked.isEmpty()) return false
        val p = pagePx / density
        handle = (p - corner()).getDistance() < 26f / zoom
        arm = p - bounds.center
        before = null
        return handle || bounds.inflate(10f).contains(p)
    }

    fun drag(by: Offset, state: NoteEditorState, page: PageGeometry, density: Float) {
        if (!active(state)) return
        if (before == null) before = state.snapshot()
        if (handle) {
            val v = arm + by
            val s = (v.getDistance() / arm.getDistance().coerceAtLeast(1f)).coerceIn(0.5f, 2f)
            scale = (scale * s).coerceIn(0.1f, 12f)
            turn += ((atan2(v.y, v.x) - atan2(arm.y, arm.x)) * 180 / PI).toFloat().let { if (it > 180) it - 360 else if (it < -180) it + 360 else it }
            arm = v
        } else move += by
        state.previewInk(applied(before!!.ink, page, density, false, state))
        doc = state.ink
    }

    fun settle(state: NoteEditorState, page: PageGeometry, density: Float) {
        val from = before ?: return
        before = null
        val next = applied(from.ink, page, density, true, state)
        state.previewInk(next)
        state.commit(from, state.rich, next, null)
        rebase(state, page, density)
    }

    private fun rebase(state: NoteEditorState, page: PageGeometry, density: Float) {
        val frame = page.frame(density)
        pick(state, picked.mapNotNull { p ->
            (state.ink.items.getOrNull(p.index) as? InkStroke)?.let { Picked(p.index, it, frame.points(it), it.width * frame.unit(it)) }
        }.filter { it.points.isNotEmpty() })
    }

    private fun changed(p: Picked, page: PageGeometry, density: Float, frame: InkFrame, host: Boolean, state: NoteEditorState, shift: Offset = Offset.Zero): InkStroke {
        val a = turn * PI / 180
        val c = base.center
        val to = c + move + shift
        val cs = cos(a).toFloat() * scale
        val sn = sin(a).toFloat() * scale
        val pts = p.points.map { (x, y) -> to.x + (x - c.x) * cs - (y - c.y) * sn to to.y + (x - c.x) * sn + (y - c.y) * cs }
        val para = page.paraAt(to.y * density).coerceAtLeast(InkItem.HEADER)
        val top = frame.topOf(para)
        val s = p.stroke.with(
            para = para, page = (page.width / density).roundToInt(), host = 0, width = p.width * scale,
            xs = IntArray(pts.size) { (pts[it].first * 10).roundToInt() }, ys = IntArray(pts.size) { ((pts[it].second - top) * 10).roundToInt() }
        )
        val box = if (host) hostOf(state, page, density, pts) else null
        return if (box == null) s else InkDoc.hosted(s, box, pts, p.width * scale)
    }

    private fun applied(from: InkDoc, page: PageGeometry, density: Float, host: Boolean, state: NoteEditorState): InkDoc {
        val frame = page.frame(density)
        val at = picked.associateBy { it.index }
        return from.with(from.items.mapIndexed { i, item -> at[i]?.let { changed(it, page, density, frame, host, state) } ?: item })
    }

    fun delete(state: NoteEditorState) {
        if (!active(state)) return
        val gone = picked.map { it.index }.toSet()
        state.changeInk(state.ink.with(state.ink.items.filterIndexed { i, _ -> i !in gone }))
        clear()
    }

    fun duplicate(state: NoteEditorState, page: PageGeometry, density: Float) {
        if (!active(state)) return
        val frame = page.frame(density)
        val copies = picked.map { changed(it, page, density, frame, true, state, Offset(18f, 18f)) }
        val from = state.ink.items.size
        state.changeInk(state.ink.with(state.ink.items + copies))
        val now = page.frame(density)
        pick(state, copies.mapIndexed { i, s -> Picked(from + i, s, now.points(s), s.width * now.unit(s)) })
    }

    fun recolor(state: NoteEditorState, page: PageGeometry, density: Float, color: Int) {
        if (!active(state)) return
        val at = picked.map { it.index }.toSet()
        state.changeInk(state.ink.with(state.ink.items.mapIndexed { i, s -> if (i in at && s is InkStroke) s.with(color = color) else s }))
        rebase(state, page, density)
    }
}

/** Bingkai pilihan laso dan tombol-tombolnya, digambar di koordinat layar. */
@Composable
fun LassoOverlay(state: NoteEditorState, page: PageGeometry, lasso: LassoSelection, modifier: Modifier = Modifier) {
    if (!lasso.active(state)) return
    val c = Nt.colors
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    var colors by remember { mutableStateOf(false) }
    Box(modifier) {
        Spacer(Modifier.matchParentSize().drawBehind {
            val b = lasso.bounds
            val a = page.toScreen(b.topLeft * d)
            val z = page.toScreen(b.bottomRight * d)
            val pad = 6 * density
            rotate(lasso.turn, (a + z) / 2f) {
                drawRoundRect(
                    c.accent, a - Offset(pad, pad), Size(z.x - a.x + pad * 2, z.y - a.y + pad * 2), CornerRadius(6 * density),
                    style = Stroke(1.4f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * density, 5 * density)))
                )
                drawCircle(c.accent, 9 * density, z + Offset(pad, pad))
                drawCircle(c.onTint, 3.4f * density, z + Offset(pad, pad))
            }
        })
        val b = lasso.bounds
        val top = page.toScreen(Offset(b.left, b.top) * d)
        val bottom = page.toScreen(Offset(b.left, b.bottom) * d)
        val y = if (top.y > 66 * d) top.y - 62 * d else (bottom.y + 18 * d).coerceAtMost(page.viewport - 56 * d)
        Row(
            Modifier.offset { IntOffset(top.x.coerceIn(8 * d, (page.viewportWidth - 152 * d).coerceAtLeast(8 * d)).roundToInt(), y.roundToInt()) }
                .shadow(6.dp, Nt.shape.medium).clip(Nt.shape.medium).background(c.elevated).padding(2.dp)
        ) {
            Box {
                ToolIcon(Icons.Rounded.Palette, "Warna coretan terpilih") { colors = true }
                NtContextMenu(colors, { colors = false }, InkColorNames.mapIndexed { i, n -> MenuAction(n) { lasso.recolor(state, page, d, i) } })
            }
            ToolIcon(Icons.Rounded.ContentCopy, "Gandakan coretan") { lasso.duplicate(state, page, d) }
            ToolIcon(Icons.Rounded.Delete, "Hapus coretan terpilih") { lasso.delete(state) }
        }
    }
}

/** Tepi penggaris tempat goresan menempel (koordinat layar). */
class RulerEdge(private val at: Offset, private val dir: Offset) {
    fun snap(p: Offset): Offset {
        val t = (p.x - at.x) * dir.x + (p.y - at.y) * dir.y
        return at + dir * t
    }
}

/** Penggaris di atas halaman: satu jari menggeser, dua jari memutar. Goresan di dekat tepinya jadi lurus. */
@Stable
class RulerState {
    var visible by mutableStateOf(false)
    var center by mutableStateOf(Offset.Unspecified)
    var angle by mutableFloatStateOf(0f)

    fun toggle(page: PageGeometry) {
        visible = !visible
        if (visible) { center = Offset(page.viewportWidth / 2f, page.viewport * 0.45f); angle = 0f }
    }

    private fun dir(): Offset = (angle * PI / 180).let { Offset(cos(it).toFloat(), sin(it).toFloat()) }
    private fun across(p: Offset): Float { val u = dir(); return -(p.x - center.x) * u.y + (p.y - center.y) * u.x }

    fun grabs(p: Offset, density: Float) = abs(across(p)) <= HALF * density - 2 * density

    fun edgeNear(p: Offset, density: Float): RulerEdge? {
        val v = across(p)
        if (abs(v) > (HALF + 26) * density) return null
        val u = dir()
        val side = if (v < 0) -HALF * density else HALF * density
        return RulerEdge(center + Offset(-u.y, u.x) * side, u)
    }

    fun drag(pressed: List<PointerInputChange>, density: Float) {
        if (pressed.isEmpty()) return
        if (pressed.size >= 2) {
            val (a, b) = pressed
            val now = atan2(b.position.y - a.position.y, b.position.x - a.position.x)
            val was = atan2(b.previousPosition.y - a.previousPosition.y, b.previousPosition.x - a.previousPosition.x)
            var turn = ((now - was) * 180 / PI).toFloat()
            if (turn > 180) turn -= 360 else if (turn < -180) turn += 360
            angle += turn
            center += (a.positionChange() + b.positionChange()) / 2f
        } else center += pressed[0].positionChange()
    }

    /** Sudut yang dibaca orang: 0..179 derajat, hampir bulat dirapikan. */
    val shown: Int get() = (((-angle).roundToInt() % 180) + 180) % 180

    companion object { const val HALF = 34f }
}

@Composable
fun RulerOverlay(ruler: RulerState, modifier: Modifier = Modifier) {
    if (!ruler.visible) return
    val c = Nt.colors
    val measurer = rememberTextMeasurer(cacheSize = 32)
    Spacer(modifier.drawBehind {
        val u = density
        val half = RulerState.HALF * u
        val long = (size.width + size.height)
        val at = ruler.center
        rotate(ruler.angle, at) {
            drawRect(c.elevated.copy(alpha = 0.86f), Offset(at.x - long, at.y - half), Size(long * 2, half * 2))
            drawLine(c.accent, Offset(at.x - long, at.y - half), Offset(at.x + long, at.y - half), 1.2f * u)
            drawLine(c.accent, Offset(at.x - long, at.y + half), Offset(at.x + long, at.y + half), 1.2f * u)
            // Satu milimeter = 1/25,4 inci, dan satu inci = 160 dp.
            val mm = 160f / 25.4f * u
            val from = (-long / mm).toInt()
            val style = TextStyle(fontSize = Nt.size.tiny, color = c.secondaryLabel, fontFamily = Nt.font.sans)
            for (i in from..-from) {
                val x = at.x + i * mm
                val tall = if (i % 10 == 0) 13 * u else if (i % 5 == 0) 9 * u else 5 * u
                drawLine(c.secondaryLabel, Offset(x, at.y - half), Offset(x, at.y - half + tall), 0.8f * u)
                if (i % 10 == 0 && abs(i) <= 120) {
                    val t = measurer.measure("${abs(i / 10)}", style)
                    drawText(t, topLeft = Offset(x - t.size.width / 2, at.y - half + 14 * u))
                }
            }
            val label = measurer.measure("${ruler.shown}°", TextStyle(fontSize = Nt.size.small, color = c.accent, fontFamily = Nt.font.sans))
            drawText(label, topLeft = Offset(at.x - label.size.width / 2, at.y + half - label.size.height - 5 * u))
        }
    })
}
