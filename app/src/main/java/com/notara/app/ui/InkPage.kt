package com.notara.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import com.notara.app.data.DrawInput
import com.notara.app.data.InkDoc
import com.notara.app.data.InkFrame
import com.notara.app.data.InkItem
import com.notara.app.data.InkSticker
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.ui.kit.Nt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Coretan langsung di halaman catatan. Stabilo digambar di BELAKANG tulisan (hurufnya tetap
 * tajam), pena & spidol di depan, stiker di antaranya.
 *
 * v2.9: lapisan coretan tidak lagi setinggi catatannya. Setiap lapisan hanya setinggi layar dan
 * menggambar ke luar batasnya, jadi catatan yang sangat panjang tidak melewati batas ukuran
 * Compose, dan menggulir tidak menggambar ulang goresan yang tidak terlihat.
 */

/** Letak halaman: kolom tulisan (px) dan pembuat [InkFrame] sesuai tata letak terakhir. */
@Stable
class PageGeometry(private val state: NoteEditorState, val scroll: ScrollState) {
    /** Atas kotak tulisan, dari atas halaman. */
    var bodyTop by mutableFloatStateOf(0f)
    /** Lebar kolom halaman, dan jaraknya dari tepi kiri layar (kolomnya di tengah). */
    var width by mutableIntStateOf(0)
    val left: Int get() = ((viewportWidth - width) / 2).coerceAtLeast(0)
    /** Ukuran bagian yang terlihat. */
    var viewport by mutableIntStateOf(0)
    var viewportWidth by mutableIntStateOf(0)

    fun frame(density: Float): InkFrame = InkFrame((width / density).roundToInt()) { para ->
        if (para == InkItem.HEADER) 0f else (bodyTop + state.paraTop(para)) / density
    }

    /** Baris catatan terdekat dengan ketinggian [y] px (atau [InkItem.HEADER] di atas isi). */
    fun paraAt(y: Float): Int = if (y < bodyTop) InkItem.HEADER else state.paraAt(y - bodyTop)

    /** Posisi gulir dibulatkan per setengah layar: yang digambar cukup berganti tiap setengah layar. */
    private val step by derivedStateOf { if (viewport == 0) 0 else scroll.value / (viewport / 2).coerceAtLeast(1) }

    /** Bagian halaman (px) yang perlu digambar: layar sekarang dan sekitarnya. */
    fun window(): ClosedFloatingPointRange<Float> {
        val h = viewport.coerceAtLeast(1).toFloat()
        return (step * h / 2 - h * 0.75f)..(step * h / 2 + h * 2.25f)
    }

    private fun InkItem.reach(): Pair<Float, Float> = when (this) {
        is InkStroke -> top - width to bottom + width
        is InkSticker -> y - size to y + size
    }

    fun inside(item: InkItem, frame: InkFrame, density: Float, window: ClosedFloatingPointRange<Float>): Boolean {
        val k = frame.scale(item)
        val top = frame.topOf(item.para)
        val (a, b) = item.reach()
        return (top + b * k) * density >= window.start && (top + a * k) * density <= window.endInclusive
    }

    /** Bawah coretan/stiker paling bawah (px). */
    fun inkBottom(density: Float): Float {
        val f = frame(density)
        return state.ink.items.maxOfOrNull { item ->
            val k = f.scale(item)
            f.topOf(item.para) + k * when (item) {
                is InkStroke -> item.bottom + item.width
                is InkSticker -> item.y + item.size / 2
            }
        }?.times(density) ?: 0f
    }
}

/** Titik-titik goresan jadi garis halus (melengkung lewat titik tengah antar titik). */
private fun smooth(n: Int, x: (Int) -> Float, y: (Int) -> Float): Path = Path().apply {
    moveTo(x(0), y(0))
    if (n == 1) { lineTo(x(0) + 0.1f, y(0)); return@apply }
    for (i in 1 until n) quadraticTo(x(i - 1), y(i - 1), (x(i - 1) + x(i)) / 2, (y(i - 1) + y(i)) / 2)
    lineTo(x(n - 1), y(n - 1))
}

private fun DrawScope.strokePath(path: Path, tool: InkTool, color: Color, widthPx: Float) {
    val marker = tool == InkTool.HIGHLIGHT
    drawPath(
        path, color, alpha = if (marker) 0.38f else 1f,
        style = Stroke(widthPx, cap = if (marker) StrokeCap.Butt else StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/** Goresan yang sedang ditarik jari. Garisnya disambung per titik, bukan dirangkai ulang dari awal. */
@Stable
class LiveStroke {
    val points = ArrayList<Offset>()
    internal val path = Path()
    var tool by mutableStateOf<InkTool?>(null)
        private set
    var tick by mutableIntStateOf(0)
        private set
    var eraser by mutableStateOf<Offset?>(null)

    fun start(at: Offset, tool: InkTool) {
        points.clear()
        path.rewind()
        points += at
        path.moveTo(at.x, at.y)
        this.tool = tool
        tick++
    }

    fun add(at: Offset) {
        val last = points.last()
        if (at == last) return
        path.quadraticTo(last.x, last.y, (last.x + at.x) / 2, (last.y + at.y) / 2)
        points += at
        tick++
    }

    fun clear() {
        points.clear()
        path.rewind()
        tool = null
        eraser = null
        tick++
    }
}

/** Satu lapis coretan tersimpan: stabilo ([highlight]) atau pena & spidol. */
@Composable
fun InkLayer(state: NoteEditorState, page: PageGeometry, highlight: Boolean, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val paths = remember(LocalDensity.current.density, page.width) { IdentityHashMap<InkStroke, Path>() }
    Spacer(
        modifier.graphicsLayer().drawBehind {
            state.layoutTick
            val ink = state.ink
            if (ink.isEmpty || page.width == 0) return@drawBehind
            val d = density
            val frame = page.frame(d)
            val window = page.window()
            if (paths.size > ink.items.size + 64) paths.keys.retainAll(ink.items.filterIsInstance<InkStroke>().toSet())
            ink.items.forEach { item ->
                if (item !is InkStroke || (item.tool == InkTool.HIGHLIGHT) != highlight || !page.inside(item, frame, d, window)) return@forEach
                val k = frame.scale(item)
                val path = paths.getOrPut(item) { smooth(item.xs.size, { item.xs[it] / 10f * k * d }, { item.ys[it] / 10f * k * d }) }
                translate(0f, frame.topOf(item.para) * d) { strokePath(path, item.tool, inkColor(c, item.color), item.width * k * d) }
            }
        }
    )
}

/** Goresan yang sedang ditarik, di lapisannya sendiri supaya coretan lain tidak ikut digambar ulang. */
@Composable
fun LiveInk(live: LiveStroke, brush: InkBrush, highlight: Boolean, modifier: Modifier = Modifier) {
    val c = Nt.colors
    Spacer(
        modifier.graphicsLayer().drawBehind {
            live.tick
            val tool = live.tool
            if (tool != null && (tool == InkTool.HIGHLIGHT) == highlight && live.points.isNotEmpty()) {
                val color = inkColor(c, brush.colorOf(tool))
                val w = brush.width * density
                if (live.points.size == 1 && !highlight) drawCircle(color, w / 2, live.points[0])
                else strokePath(live.path, tool, color, w)
            }
            if (!highlight) live.eraser?.let {
                val r = brush.width * density / 2
                drawCircle(c.label.copy(alpha = 0.08f), r, it)
                drawCircle(c.label.copy(alpha = 0.5f), r, it, style = Stroke(1.5f * density))
            }
        }
    )
}

/** Apa yang sedang dilakukan sentuhan di mode coret. */
private enum class InkTouch { DRAW, SCROLL, REST }

/**
 * Menangkap sentuhan di mode coret, dipasang di atas bagian halaman yang terlihat. Siapa yang
 * mencoret dan siapa yang menggulir ditentukan [input]; dua jari selalu menggulir. Telapak tangan
 * yang menempel tidak menghalangi stylus: stylus bisa turun-naik berkali-kali selama tangan diam.
 */
fun Modifier.inkInput(
    state: NoteEditorState, page: PageGeometry, live: LiveStroke, brush: InkBrush, input: () -> DrawInput, scope: CoroutineScope, fling: FlingBehavior
): Modifier = pointerInput(state, page) {
    val pen = InkPen(state, page, live, brush, density)
    var gliding: Job? = null
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        gliding?.cancel()
        val fingerDraws = when (input()) {
            DrawInput.AUTO -> !brush.stylusSeen
            DrawInput.STYLUS -> false
            DrawInput.ANY -> true
        }
        val velocity = VelocityTracker()
        var mode = InkTouch.SCROLL
        if (down.isStylus || fingerDraws) { pen.begin(down); mode = InkTouch.DRAW }
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            event.changes.firstOrNull { it.isStylus && it.pressed && !it.previousPressed && it.id != pen.pointer }?.let {
                if (mode == InkTouch.DRAW) pen.cancel()
                pen.begin(it)
                mode = InkTouch.DRAW
            }
            if (mode == InkTouch.DRAW && !pen.stylus && pressed.size >= 2) { pen.cancel(); mode = InkTouch.SCROLL }
            when (mode) {
                InkTouch.DRAW -> {
                    val change = event.changes.firstOrNull { it.id == pen.pointer }
                    if (change != null && change.pressed) pen.move(change)
                    else { pen.finish(); mode = InkTouch.REST }
                }
                InkTouch.SCROLL -> if (pressed.isNotEmpty()) {
                    page.scroll.dispatchRawDelta(-pressed.map { it.positionChange().y }.average().toFloat())
                    velocity.addPosition(pressed[0].uptimeMillis, pressed[0].position)
                }
                InkTouch.REST -> Unit
            }
            event.changes.forEach { it.consume() }
            if (pressed.isEmpty()) break
        }
        if (mode == InkTouch.SCROLL) {
            val v = velocity.calculateVelocity().y
            if (abs(v) > 200 * density) gliding = scope.launch { page.scroll.scroll { with(fling) { performFling(-v) } } }
        }
    }
}

private val PointerInputChange.isStylus: Boolean get() = type == PointerType.Stylus || type == PointerType.Eraser

/** Satu goresan (atau hapusan) dari turun sampai naik. */
private class InkPen(
    private val state: NoteEditorState, private val page: PageGeometry, private val live: LiveStroke, private val brush: InkBrush, private val d: Float
) {
    var pointer: PointerId? = null
        private set
    var stylus = false
        private set
    private var tool: InkTool? = null
    private var before = state.snapshot()
    private var frame = page.frame(d)
    private var shift = Offset.Zero

    private var lastAt = 0L
    private var lastPara = 0
    private var lastBox: Rect? = null

    fun begin(down: PointerInputChange) {
        pointer = down.id
        stylus = down.isStylus
        if (stylus) brush.stylusSeen = true
        tool = if (down.type == PointerType.Eraser) null else brush.tool
        before = state.snapshot()
        frame = page.frame(d)
        // Halaman tidak bergulir selama satu goresan, jadi pergeserannya cukup dihitung sekali.
        shift = Offset(-page.left.toFloat(), page.scroll.value.toFloat())
        val at = down.position + shift
        tool?.let { live.start(at, it) } ?: erase(at)
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun move(change: PointerInputChange) {
        if (tool == null) erase(change.position + shift) else {
            change.historical.forEach { live.add(it.position + shift) }
            live.add(change.position + shift)
        }
    }

    private fun erase(at: Offset) {
        live.eraser = at
        val next = state.ink.erased(at.x / d, at.y / d, brush.width / 2, frame)
        if (next !== state.ink) state.previewInk(next)
    }

    fun cancel() {
        live.clear()
        if (tool == null && state.ink !== before.ink) state.previewInk(before.ink)
        pointer = null
    }

    fun finish() {
        val tool = tool
        pointer = null
        if (tool == null) {
            val after = state.ink
            if (after !== before.ink) state.commit(before, state.rich, after, null)
        } else if (live.points.isNotEmpty()) stroke(tool)
        live.clear()
    }

    private fun stroke(tool: InkTool) {
        val w = brush.width
        val raw = live.points.map { it.x / d to it.y / d }
        val pts = if (tool == InkTool.HIGHLIGHT) InkDoc.straightened(raw) else raw
        val box = Rect(pts.minOf { it.first } - w, pts.minOf { it.second } - w, pts.maxOf { it.first } + w, pts.maxOf { it.second } + w)
        val now = android.os.SystemClock.uptimeMillis()
        // Goresan pena/spidol yang menyambung gambar sebelumnya ikut tambatannya, supaya
        // satu gambar tidak tercerai-berai saat teks di sekitarnya berubah.
        val near = tool != InkTool.HIGHLIGHT && now - lastAt < 4_000 && lastPara < state.rich.lines.size &&
            lastBox?.inflate(20f)?.overlaps(box) == true
        val para = if (near) lastPara else page.paraAt(box.center.y * d)
        state.addInk(InkDoc.stroke(tool, brush.colorOf(tool), w, (page.width / d).roundToInt(), pts, para, frame.topOf(para)))
        if (tool != InkTool.HIGHLIGHT) {
            lastAt = now
            lastPara = para
            lastBox = if (near) lastBox?.let { a ->
                Rect(minOf(a.left, box.left), minOf(a.top, box.top), maxOf(a.right, box.right), maxOf(a.bottom, box.bottom))
            } else box
        }
        brush.drew()
    }
}
