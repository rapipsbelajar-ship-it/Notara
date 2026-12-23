package com.notara.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.notara.app.data.DrawInput
import com.notara.app.data.InkDoc
import com.notara.app.data.InkFrame
import com.notara.app.data.InkItem
import com.notara.app.data.InkObject
import com.notara.app.data.InkSticker
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.data.ObjectBox
import com.notara.app.data.ObjectKind
import com.notara.app.data.Shapes
import com.notara.app.data.TextAlign
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/*
 * Coretan langsung di halaman catatan. Stabilo digambar di BELAKANG tulisan (hurufnya tetap
 * tajam), pena & spidol di depan, gambar dan stiker di antaranya.
 *
 * v2.9: lapisan coretan tidak lagi setinggi catatannya. Setiap lapisan hanya setinggi layar dan
 * menggambar ke luar batasnya, jadi catatan yang sangat panjang tidak melewati batas ukuran
 * Compose, dan menggulir tidak menggambar ulang goresan yang tidak terlihat.
 */

/** Ukuran halaman dan letak baris-barisnya (dp, letak baris dari atas kotak tulisan). */
internal class BodyMetrics(
    val width: Float, val top: Float, val left: Float, val column: Float, val unit: Float,
    val paraTop: (Int) -> Float, val paraBottom: (Int) -> Float, val reserved: (Int) -> Float
) {
    fun box(o: InkObject, items: List<InkItem>): ObjectBox {
        if (!o.inline) {
            val w = width.roundToInt()
            val k = if (o.page > 0 && w in 1 until o.page) w.toFloat() / o.page else 1f
            val size = o.measure(column, k)
            val y = if (o.para == InkItem.HEADER) 0f else top + paraTop(o.para)
            return ObjectBox(o, o.x * k, y + o.y * k, size.w, size.h)
        }
        val size = o.measure(column, unit)
        // Ruangnya ada di dasar paragraf; beberapa gambar di paragraf yang sama disusun ke bawah.
        var y = top + if (o.para == InkItem.HEADER) 0f else paraBottom(o.para) - reserved(o.para)
        for (other in items) {
            if (other is InkObject && other.id == o.id) break
            if (other is InkObject && other.inline && other.para == o.para) y += other.measure(column, unit).reserve(unit)
        }
        val cx = when (o.align) {
            TextAlign.START -> left + size.boundW / 2
            TextAlign.CENTER -> left + column / 2
            TextAlign.END -> left + column - size.boundW / 2
        }
        return ObjectBox(o, cx, y + InkObject.GAP * unit + size.boundH / 2, size.w, size.h)
    }
}

/** Letak halaman: kolom tulisan (px) dan pembuat [InkFrame] sesuai tata letak terakhir. */
@Stable
class PageGeometry(private val state: NoteEditorState, val scroll: ScrollState) {
    /** Atas kotak tulisan, dari atas halaman; kiri dan lebarnya dari tepi halaman. */
    var bodyTop by mutableFloatStateOf(0f)
    var bodyLeft by mutableFloatStateOf(0f)
    var bodyWidth by mutableFloatStateOf(0f)
    /** Lebar kolom halaman, dan jaraknya dari tepi kiri layar (kolomnya di tengah). */
    var width by mutableIntStateOf(0)
    val left: Int get() = ((viewportWidth - width) / 2).coerceAtLeast(0)
    /** Ukuran bagian yang terlihat. */
    var viewport by mutableIntStateOf(0)
    var viewportWidth by mutableIntStateOf(0)
    /** Pengecilan halaman bercoret supaya muat (1 = asli). */
    var unit by mutableFloatStateOf(1f)

    /** v3.0: pembesaran saat mencoret, dan gesernya (px layar, dari kiri-atas). */
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)

    fun resetZoom() { zoom = 1f; pan = Offset.Zero }

    /** Titik di layar (px dari kiri-atas bagian yang terlihat) ke titik halaman. */
    fun toPage(p: Offset): Offset = Offset((p.x - pan.x) / zoom - left, (p.y - pan.y) / zoom + scroll.value)
    fun toScreen(p: Offset): Offset = Offset((p.x + left) * zoom + pan.x, (p.y - scroll.value) * zoom + pan.y)

    /** Geser isi sejauh [by] px layar, dan besarkan [by2] kali di sekitar [center]. */
    fun move(by: Offset, times: Float = 1f, center: Offset = Offset.Zero) {
        val next = (zoom * times).coerceIn(1f, MAX_ZOOM)
        val k = next / zoom
        zoom = next
        var x = center.x - (center.x - pan.x) * k + by.x
        var y = center.y - (center.y - pan.y) * k + by.y
        x = x.coerceIn(viewportWidth * (1 - next), 0f)
        // Yang melewati tepi atas-bawah layar diteruskan ke gulir halaman.
        val low = viewport * (1 - next)
        val over = if (y > 0f) y else if (y < low) y - low else 0f
        if (over != 0f) { y -= over; scroll.dispatchRawDelta(-over / next) }
        pan = Offset(x, y)
    }

    /** Besarkan satu gambar sampai hampir selebar layar, supaya mudah dicoret. */
    fun zoomTo(box: ObjectBox, density: Float) {
        val w = box.w * density
        val h = box.h * density
        if (w <= 0f || h <= 0f || viewport == 0) return
        val top = (box.cy - box.h / 2) * density
        scroll.dispatchRawDelta(top - 24 * density - scroll.value)
        zoom = minOf(viewportWidth * 0.94f / w, viewport * 0.86f / h).coerceIn(1f, MAX_ZOOM)
        val c = Offset(box.cx * density, box.cy * density)
        pan = Offset(
            (viewportWidth / 2f - (c.x + left) * zoom).coerceIn(viewportWidth * (1 - zoom), 0f),
            (viewport / 2f - (c.y - scroll.value) * zoom).coerceIn(viewport * (1 - zoom), 0f)
        )
    }

    fun frame(density: Float): InkFrame {
        val boxes = HashMap<Int, ObjectBox?>()
        return InkFrame((width / density).roundToInt(), { id -> if (id in boxes) boxes[id] else state.ink.obj(id)?.let { box(it, density) }.also { boxes[id] = it } }) { para ->
            if (para == InkItem.HEADER) 0f else (bodyTop + state.paraTop(para)) / density
        }
    }

    /** Letak satu gambar, tabel, atau rumus di halaman (dp). */
    fun box(o: InkObject, density: Float): ObjectBox = BodyMetrics(
        width / density, bodyTop / density, bodyLeft / density, bodyWidth / density, unit,
        { state.paraTop(it) / density }, { state.paraBottom(it) / density }, { (state.view?.reservedFor(it) ?: 0) / density }
    ).box(o, state.ink.items)

    /** Baris catatan terdekat dengan ketinggian [y] px (atau [InkItem.HEADER] di atas isi). */
    fun paraAt(y: Float): Int = if (y < bodyTop) InkItem.HEADER else state.paraAt(y - bodyTop)

    /** Tempat gambar bila dilepas di ketinggian [y] px: di bawah baris nomor sekian ([InkItem.HEADER] = paling atas). */
    fun dropAt(y: Float): Int {
        val p = paraAt(y)
        if (p == InkItem.HEADER) return p
        val top = bodyTop + state.paraTop(p)
        val text = state.view?.span(state.starts()[p])?.second?.let { bodyTop + it } ?: top
        return if (y < (top + text) / 2) p - 1 else p
    }

    /** Ketinggian garis sisip untuk [dropAt], px dari atas halaman. */
    fun dropLine(para: Int): Float = bodyTop + if (para == InkItem.HEADER) 0f else state.paraBottom(para) - (state.view?.reservedFor(para) ?: 0)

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
        is InkObject -> 0f to 0f
    }

    fun inside(item: InkItem, frame: InkFrame, density: Float, window: ClosedFloatingPointRange<Float>): Boolean {
        if (item is InkObject) {
            val b = frame.boxOf(item.id) ?: return false
            val r = hypot(b.w, b.h) / 2
            return (b.cy + r + InkObject.CAPTION) * density >= window.start && (b.cy - r) * density <= window.endInclusive
        }
        val k = frame.scale(item)
        val top = frame.topOf(item.para)
        val (a, b) = item.reach()
        return (top + b * k) * density >= window.start && (top + a * k) * density <= window.endInclusive
    }

    /** Bawah coretan, stiker, atau gambar melayang paling bawah (px). */
    fun inkBottom(density: Float): Float {
        val f = frame(density)
        return state.ink.items.maxOfOrNull { item ->
            val k = f.scale(item)
            when (item) {
                is InkStroke -> if (item.host != 0) 0f else f.topOf(item.para) + k * (item.bottom + item.width)
                is InkSticker -> f.topOf(item.para) + k * (item.y + item.size / 2)
                is InkObject -> if (item.inline) 0f else f.boxOf(item.id)?.let { it.cy + it.item.measure(1f, k).boundH / 2 } ?: 0f
            }
        }?.times(density) ?: 0f
    }

    companion object { const val MAX_ZOOM = 4f }
}

/** Goresan yang sedang ditarik jari. Garisnya disambung per titik, bukan dirangkai ulang dari awal. */
@Stable
class LiveStroke {
    val points = ArrayList<Offset>()
    val widths = ArrayList<Int>()
    internal val path = Path()
    private var base = 0f
    var tool by mutableStateOf<InkTool?>(null)
        private set
    var tick by mutableIntStateOf(0)
        private set
    var eraser by mutableStateOf<Offset?>(null)
    /** Lingkaran laso yang sedang ditarik. */
    var lasso by mutableStateOf(false)

    fun start(at: Offset, tool: InkTool?, widthPx: Float, width: Int) {
        clear()
        points += at
        widths += width
        base = widthPx
        path.moveTo(at.x, at.y)
        if (tool?.varies == true) path.addOval(Rect(at, widthPx * width / 200f))
        this.tool = tool
        lasso = tool == null
        tick++
    }

    fun add(at: Offset, width: Int) {
        val last = points.last()
        if (at == last) return
        if (tool?.varies == true) path.addTaper(last.x, last.y, base * widths.last() / 100f, at.x, at.y, base * width / 100f)
        else path.quadraticTo(last.x, last.y, (last.x + at.x) / 2, (last.y + at.y) / 2)
        points += at
        widths += width
        tick++
    }

    fun clear() {
        points.clear()
        widths.clear()
        path.rewind()
        tool = null
        eraser = null
        lasso = false
        tick++
    }
}

/** Satu lapis coretan tersimpan: stabilo ([highlight]) atau pena & spidol. Yang di atas gambar digambar gambarnya. */
@Composable
fun InkLayer(state: NoteEditorState, page: PageGeometry, highlight: Boolean, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val paths = remember(page) { InkPaths() }
    Spacer(
        modifier.graphicsLayer().drawBehind {
            state.layoutTick
            val ink = state.ink
            if (ink.items.isEmpty() || page.width == 0) return@drawBehind
            val d = density
            val frame = page.frame(d)
            val window = page.window()
            paths.trim(ink.items.filterIsInstance<InkStroke>())
            ink.items.forEach { item ->
                if (item !is InkStroke || item.host != 0 || (item.tool == InkTool.HIGHLIGHT) != highlight || !page.inside(item, frame, d, window)) return@forEach
                val k = frame.scale(item) * d
                val path = paths.get(item, k)
                translate(0f, frame.topOf(item.para) * d) { inkStroke(item, path, k, c) }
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
                val color = toolColor(c, tool, brush.colorOf(tool))
                val w = brush.width * density
                if (live.points.size == 1 && !tool.varies && !highlight) drawCircle(color, w / 2, live.points[0], alpha = brush.opacityOf(tool) / 100f)
                else inkPath(live.path, tool, color, w, brush.opacityOf(tool), tool.varies)
            }
            if (!highlight && live.lasso && live.points.size > 1) {
                drawPath(live.path, c.accent.copy(alpha = 0.08f))
                drawPath(live.path, c.accent, style = Stroke(1.6f * density, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6 * density, 5 * density))))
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
private enum class InkTouch { DRAW, SCROLL, REST, RULER, LASSO }

/**
 * Menangkap sentuhan di mode coret, dipasang di atas bagian halaman yang terlihat. Siapa yang
 * mencoret dan siapa yang menggulir ditentukan [input]; dua jari selalu menggeser dan membesarkan. Telapak
 * tangan yang menempel tidak menghalangi stylus: stylus bisa turun-naik berkali-kali selama tangan diam.
 */
fun Modifier.inkInput(
    state: NoteEditorState, page: PageGeometry, live: LiveStroke, brush: InkBrush, lasso: LassoSelection, ruler: RulerState,
    input: () -> DrawInput, colors: () -> NotaraColors, scope: CoroutineScope, fling: FlingBehavior
): Modifier = pointerInput(state, page) {
    val pen = InkPen(state, page, live, brush, lasso, ruler, density, colors)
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
        when {
            ruler.visible && ruler.grabs(down.position, density) -> mode = InkTouch.RULER
            brush.lasso && lasso.grab(page.toPage(down.position), density, page.zoom) -> mode = InkTouch.LASSO
            down.isStylus || fingerDraws -> { pen.begin(down); mode = InkTouch.DRAW }
        }
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (mode == InkTouch.DRAW || mode == InkTouch.SCROLL || mode == InkTouch.REST) {
                event.changes.firstOrNull { it.isStylus && it.pressed && !it.previousPressed && it.id != pen.pointer }?.let {
                    if (mode == InkTouch.DRAW) pen.cancel()
                    pen.begin(it)
                    mode = InkTouch.DRAW
                }
                if (mode == InkTouch.DRAW && !pen.stylus && pressed.size >= 2) { pen.cancel(); mode = InkTouch.SCROLL }
            }
            when (mode) {
                InkTouch.DRAW -> {
                    val change = event.changes.firstOrNull { it.id == pen.pointer }
                    if (change != null && change.pressed) pen.move(change)
                    else { pen.finish(); mode = InkTouch.REST }
                }
                InkTouch.SCROLL -> if (pressed.isNotEmpty()) {
                    val moved = pressed.map { it.positionChange() }
                    val by = moved.fold(Offset.Zero) { a, b -> a + b } / pressed.size.toFloat()
                    if (pressed.size >= 2) {
                        val now = hypot(pressed[0].position.x - pressed[1].position.x, pressed[0].position.y - pressed[1].position.y)
                        val was = hypot(pressed[0].previousPosition.x - pressed[1].previousPosition.x, pressed[0].previousPosition.y - pressed[1].previousPosition.y)
                        val center = (pressed[0].position + pressed[1].position) / 2f
                        page.move(by, if (was > 24 * density) now / was else 1f, center)
                    } else page.move(by)
                    velocity.addPosition(pressed[0].uptimeMillis, pressed[0].position)
                }
                InkTouch.RULER -> ruler.drag(pressed, density)
                InkTouch.LASSO -> pressed.firstOrNull { it.id == down.id }?.let { lasso.drag(it.positionChange() / page.zoom / density, state, page, density) }
                InkTouch.REST -> Unit
            }
            event.changes.forEach { it.consume() }
            if (pressed.isEmpty()) break
        }
        if (mode == InkTouch.LASSO) lasso.settle(state, page, density)
        if (mode == InkTouch.SCROLL && page.zoom == 1f) {
            val v = velocity.calculateVelocity().y
            if (abs(v) > 200 * density) gliding = scope.launch { page.scroll.scroll { with(fling) { performFling(-v) } } }
        }
    }
}

private val PointerInputChange.isStylus: Boolean get() = type == PointerType.Stylus || type == PointerType.Eraser

/** Satu goresan (atau hapusan, atau laso) dari turun sampai naik. */
private class InkPen(
    private val state: NoteEditorState, private val page: PageGeometry, private val live: LiveStroke, private val brush: InkBrush,
    private val lasso: LassoSelection, private val ruler: RulerState, private val d: Float, private val colors: () -> NotaraColors
) {
    var pointer: PointerId? = null
        private set
    var stylus = false
        private set
    private var tool: InkTool? = null
    private var selecting = false
    private var before = state.snapshot()
    private var frame = page.frame(d)
    private var edge: RulerEdge? = null

    private var lastAt = 0L
    private var lastPara = 0
    private var lastBox: Rect? = null
    private var movedAt = 0L
    private var time = 0L

    fun begin(down: PointerInputChange) {
        pointer = down.id
        stylus = down.isStylus
        if (stylus) brush.stylusSeen = true
        selecting = brush.lasso && down.type != PointerType.Eraser
        tool = if (down.type == PointerType.Eraser || selecting) null else brush.tool
        lasso.clear()
        before = state.snapshot()
        frame = page.frame(d)
        edge = if (tool != null && ruler.visible) ruler.edgeNear(down.position, d) else null
        movedAt = down.uptimeMillis
        time = down.uptimeMillis
        val at = place(down.position)
        when {
            selecting -> live.start(at, null, 0f, 100)
            tool != null -> live.start(at, tool!!, brush.width * d, if (tool!!.varies) inkWidth(tool!!, force(down), 0f, null) else 100)
            else -> erase(at)
        }
    }

    /** Titik halaman; bila menempel di penggaris, digeser ke tepinya. */
    private fun place(p: Offset) = page.toPage(edge?.snap(p) ?: p)

    private fun force(p: PointerInputChange): Float? = if (stylus) p.pressure else null

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    fun move(change: PointerInputChange) {
        if (tool == null && !selecting) { erase(place(change.position)); return }
        change.historical.forEach { add(place(it.position), it.uptimeMillis, force(change)) }
        add(place(change.position), change.uptimeMillis, force(change))
    }

    private fun add(at: Offset, now: Long, pressure: Float?) {
        val last = live.points.last()
        val far = hypot(at.x - last.x, at.y - last.y) / d
        if (far > 1.2f) movedAt = now
        val t = tool
        // Kecepatan dalam dp per milidetik.
        val w = if (t?.varies == true) inkWidth(t, pressure, far / (now - time).coerceAtLeast(1), live.widths.last()) else 100
        time = now
        live.add(at, w)
    }

    private fun erase(at: Offset) {
        live.eraser = at
        val next = state.ink.erased(at.x / d, at.y / d, brush.width / 2, frame, whole = brush.wholeStroke)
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
        when {
            selecting -> lasso.choose(state, frame, live.points.map { it.x / d to it.y / d }, d)
            tool == null -> {
                val after = state.ink
                if (after !== before.ink) state.commit(before, state.rich, after, null)
            }
            live.points.isNotEmpty() -> stroke(tool)
        }
        live.clear()
    }

    private fun stroke(tool: InkTool) {
        val w = brush.width
        val raw = live.points.map { it.x / d to it.y / d }
        val held = time - movedAt > 450
        // Dirapikan bila diminta, atau bila ujung goresannya ditahan sebentar.
        val shape = if (tool != InkTool.HIGHLIGHT && edge == null && (brush.shapes || held)) Shapes.recognize(raw) else null
        val pts = shape?.points ?: if (tool == InkTool.HIGHLIGHT && edge == null) InkDoc.straightened(raw) else if (edge != null && raw.size > 2) listOf(raw.first(), raw.last()) else raw
        val widths = if (!tool.varies) null else if (shape != null || edge != null) List(pts.size) { 100 } else taper(live.widths)
        val box = Rect(pts.minOf { it.first } - w, pts.minOf { it.second } - w, pts.maxOf { it.first } + w, pts.maxOf { it.second } + w)
        val now = android.os.SystemClock.uptimeMillis()
        val para = if (joins(tool, now, box)) lastPara else page.paraAt(box.center.y * d)
        val made = InkDoc.stroke(tool, brush.colorOf(tool), w, (page.width / d).roundToInt(), pts, para, frame.topOf(para), brush.opacityOf(tool), widths, exact = shape != null)
        // Goresan yang sebagian besar di atas gambar menempel ke gambar itu dan ikut ke mana pun ia pergi.
        val host = hostOf(state, page, d, pts)
        // Gambarnya tidak ikut berganti tema, jadi warnanya dicatat persis seperti yang terlihat saat dicoret.
        if (host != null) {
            val seen = made.with(color = toolColor(colors(), tool, made.color).toArgb())
            state.addInk(InkDoc.hosted(seen, host, frame.points(made), w)); brush.drew(); return
        }
        state.addInk(made)
        if (tool != InkTool.HIGHLIGHT) {
            val near = joins(tool, now, box)
            lastAt = now
            lastPara = para
            lastBox = if (near) lastBox?.let { a ->
                Rect(minOf(a.left, box.left), minOf(a.top, box.top), maxOf(a.right, box.right), maxOf(a.bottom, box.bottom))
            } else box
        }
        brush.drew()
    }

    /**
     * Goresan pena yang menyambung gambar sebelumnya ikut tambatannya, supaya satu gambar tidak
     * tercerai-berai saat teks di sekitarnya berubah.
     */
    private fun joins(tool: InkTool, now: Long, box: Rect) = tool != InkTool.HIGHLIGHT && now - lastAt < 4_000 && lastPara < state.rich.lines.size &&
        lastBox?.inflate(20f)?.overlaps(box) == true

    /** Ujung goresan pena menipis. */
    private fun taper(w: List<Int>): List<Int> = w.mapIndexed { i, v -> val tail = w.size - 1 - i; if (w.size > 6 && tail < 4) v * (4 + tail * 1) / 8 else v }
}

/** Gambar paling depan yang menampung sebagian besar titik-titik ini, atau null. */
internal fun hostOf(state: NoteEditorState, page: PageGeometry, density: Float, points: List<Pair<Float, Float>>): ObjectBox? {
    val images = state.ink.items.filter { it is InkObject && it.kind == ObjectKind.IMAGE }
    if (images.isEmpty()) return null
    return images.asReversed().firstNotNullOfOrNull { o ->
        val b = page.box(o as InkObject, density)
        b.takeIf { points.count { p -> b.contains(p.first, p.second) } >= points.size * 0.7f }
    }
}
