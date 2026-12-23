package com.notara.app.ui

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.notara.app.data.DrawInput
import com.notara.app.data.InkDoc
import com.notara.app.data.InkFrame
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.data.PaperTone
import com.notara.app.data.Shapes
import com.notara.app.media.PageSource
import com.notara.app.ui.kit.Nt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Satuan coretan di PDF: seperseribu lebar halaman, jadi sama di layar mana pun. */
internal const val PDF_UNITS = 1000

/** Hanya halaman di sekitar yang terlihat yang digambar; gambarnya disimpan sebatas [CACHE_BYTES]. */
class PdfImages(val source: PageSource) {
    private val lock = Mutex()
    private val cache = object : LruCache<String, ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun cached(index: Int, width: Int): ImageBitmap? = cache.get("$index@$width")
    /** Gambar halaman ini dengan ukuran apa pun yang masih tersimpan, untuk ditampilkan sambil menunggu yang tajam. */
    fun any(index: Int): ImageBitmap? = cache.snapshot().entries.lastOrNull { it.key.startsWith("$index@") }?.value

    suspend fun load(index: Int, width: Int): ImageBitmap? = cached(index, width) ?: withContext(Dispatchers.IO) {
        lock.withLock { cached(index, width) ?: runCatching { source.render(index, width).asImageBitmap() }.getOrNull()?.also { cache.put("$index@$width", it) } }
    }

    /** Gambar sekali pakai yang tidak disimpan (ekspor, baca teks). */
    suspend fun once(index: Int, width: Int): Bitmap = withContext(Dispatchers.IO) { lock.withLock { source.render(index, width) } }
    suspend fun size(index: Int): Pair<Int, Int> = withContext(Dispatchers.IO) { lock.withLock { source.size(index) } }
    suspend fun close() = withContext(Dispatchers.IO) { lock.withLock { cache.evictAll(); source.close() } }

    companion object {
        /** Kira-kira empat halaman tajam di HP biasa, dan tidak pernah lebih dari seperenam memori aplikasi. */
        val CACHE_BYTES: Int = (Runtime.getRuntime().maxMemory() / 6).coerceIn(16L * 1024 * 1024, 72L * 1024 * 1024).toInt()
        const val MAX_WIDTH = 2200
    }
}

/** Letak, pembesaran, dan coretan dokumen yang sedang dibaca. */
@Stable
class PdfPageState(val images: PdfImages, startPage: Int, ink: Map<Int, InkDoc>, private val firstRatio: Float, private val onInk: (Int, InkDoc) -> Unit) {
    val count = images.source.count
    val list = LazyListState(startPage.coerceIn(0, (count - 1).coerceAtLeast(0)))
    var viewport by mutableStateOf(IntSize.Zero)
    var zoom by mutableFloatStateOf(1f)
        private set
    var pan by mutableFloatStateOf(0f)
        private set
    private val ratios = mutableStateMapOf<Int, Float>()
    /** Tinggi dibagi lebar. Sebelum diketahui, dianggap sama dengan halaman pertama. */
    fun ratio(index: Int): Float = ratios[index] ?: firstRatio
    fun learn(index: Int, w: Int, h: Int) { if (w > 0) (h.toFloat() / w).let { if (abs(it - ratio(index)) > 0.002f) ratios[index] = it } }

    val page: Int by derivedStateOf {
        val info = list.layoutInfo
        val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
        info.visibleItemsInfo.lastOrNull { it.offset <= mid }?.index ?: list.firstVisibleItemIndex
    }

    val width: Float get() = viewport.width * zoom

    fun resetZoom() = scale(1 / zoom, Offset(viewport.width / 2f, viewport.height / 2f))

    /** Besarkan [times] kali dengan [center] tetap di tempatnya. */
    fun scale(times: Float, center: Offset) {
        val next = (zoom * times).coerceIn(1f, MAX_ZOOM)
        val k = next / zoom
        if (k == 1f) return
        val index = list.firstVisibleItemIndex
        val into = list.firstVisibleItemScrollOffset
        zoom = next
        pan = (center.x - (center.x - pan) * k).coerceIn(viewport.width * (1 - next), 0f)
        list.requestScrollToItem(index, ((into + center.y) * k - center.y).roundToInt().coerceAtLeast(0))
    }

    fun slide(dx: Float) { pan = (pan + dx).coerceIn(viewport.width * (1 - zoom), 0f) }

    // ------------------------------------------------------------ coretan

    private val docs = mutableStateMapOf<Int, InkDoc>().apply { putAll(ink) }
    fun ink(index: Int): InkDoc = docs[index] ?: InkDoc.EMPTY
    val marked: Set<Int> get() = docs.filterValues { !it.isEmpty }.keys
    val allInk: Map<Int, InkDoc> get() = docs.toMap()

    private class Step(val page: Int, val before: InkDoc, val after: InkDoc)
    private val done = ArrayDeque<Step>()
    private val undone = ArrayDeque<Step>()
    private var steps by mutableIntStateOf(0)
    val canUndo: Boolean get() = steps >= 0 && done.isNotEmpty()
    val canRedo: Boolean get() = steps >= 0 && undone.isNotEmpty()

    fun preview(index: Int, doc: InkDoc) { docs[index] = doc }
    fun commit(index: Int, before: InkDoc, after: InkDoc) {
        docs[index] = after
        if (before === after) return
        done.addLast(Step(index, before, after))
        if (done.size > 100) done.removeFirst()
        undone.clear()
        steps++
        onInk(index, after)
    }
    fun undo(): Int? = done.removeLastOrNull()?.let { undone.addLast(it); docs[it.page] = it.before; steps++; onInk(it.page, it.before); it.page }
    fun redo(): Int? = undone.removeLastOrNull()?.let { done.addLast(it); docs[it.page] = it.after; steps++; onInk(it.page, it.after); it.page }

    /** Halaman di titik layar [p], beserta letaknya. */
    fun hit(p: Offset): Triple<Int, Offset, Float>? {
        val info = list.layoutInfo
        val y = p.y + info.viewportStartOffset
        val item = info.visibleItemsInfo.firstOrNull { y >= it.offset && y <= it.offset + it.size } ?: return null
        return Triple(item.index, Offset(pan, (item.offset - info.viewportStartOffset).toFloat()), item.size.toFloat())
    }

    companion object { const val MAX_ZOOM = 5f }
}

/** Halaman-halaman PDF dari atas ke bawah. Dua jari membesarkan; saat [brush] aktif satu jari mencoret. */
@Composable
fun PdfPages(state: PdfPageState, brush: InkBrush, live: LiveStroke, input: DrawInput, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val scope = rememberCoroutineScope()
    val fling = ScrollableDefaults.flingBehavior()
    val latestInput by rememberUpdatedState(input)
    val latestTap by rememberUpdatedState(onTap)
    var target by remember { mutableStateOf<Offset?>(null) }
    // Gambar tajam baru dibuat setelah jarinya berhenti membesarkan.
    var sharp by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(state.zoom) { delay(220); sharp = state.zoom }

    Box(modifier.clipToBounds().background(if (c.dark) Color(0xFF14170F) else Color(0xFFDDDDD0)).onSizeChanged { state.viewport = it }) {
        if (state.viewport.width > 0) {
            LazyColumn(
                Modifier.fillMaxSize().then(
                    if (brush.active) Modifier.semantics { contentDescription = "Halaman PDF untuk dicoret" }.pdfDraw(state, brush, live, { latestInput }, scope, fling) { target = it }
                    else Modifier.pdfRead(state) { latestTap() }
                ),
                state = state.list, userScrollEnabled = !brush.active, verticalArrangement = Arrangement.spacedBy(GAP.dp), contentPadding = PaddingValues(bottom = GAP.dp),
                horizontalAlignment = Alignment.Start
            ) {
                items(state.count, key = { it }) { i -> PdfPage(state, i, sharp) }
            }
            // Goresan yang sedang ditarik digambar terpisah, supaya halamannya tidak ikut digambar ulang.
            val at = target
            if (brush.active && at != null) OnPaper(PaperTone.WHITE) {
                Box(Modifier.requiredWidth(1.dp).height(1.dp).graphicsLayer { translationX = at.x; translationY = at.y; scaleX = state.zoom; scaleY = state.zoom; transformOrigin = TransformOrigin(0f, 0f) }) {
                    LiveInk(live, brush, highlight = true, Modifier.matchParentSize())
                    LiveInk(live, brush, highlight = false, Modifier.matchParentSize())
                }
            }
        }
    }
}

private const val GAP = 10

@Composable
private fun PdfPage(state: PdfPageState, index: Int, sharp: Float) {
    val wide = state.width
    val high = wide * state.ratio(index)
    val target = (state.viewport.width * sharp).roundToInt().coerceIn(1, PdfImages.MAX_WIDTH)
    var image by remember(index) { mutableStateOf(state.images.any(index)) }
    LaunchedEffect(index, target) { state.images.load(index, target)?.let { image = it; state.learn(index, it.width, it.height) } }
    val paths = remember(index) { InkPaths() }
    OnPaper(PaperTone.WHITE) {
        val c = Nt.colors
        Box(
            // Lebarnya boleh melewati layar; geserannya ikut [PdfPageState.pan].
            Modifier.sheet(wide, high) { state.pan }.background(Color.White)
                .semantics { contentDescription = "Halaman ${index + 1}" }
                .drawBehind {
                    image?.let { drawImage(it, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium) }
                    val ink = state.ink(index)
                    val k = size.width / PDF_UNITS
                    val strokes = ink.items.filterIsInstance<InkStroke>()
                    paths.trim(strokes)
                    // Stabilo selalu di bawah pena, dan tembus pandang supaya hurufnya tetap terbaca.
                    strokes.forEach { s -> if (s.tool == InkTool.HIGHLIGHT) inkStroke(s, paths.get(s, k), k, c) }
                    strokes.forEach { s -> if (s.tool != InkTool.HIGHLIGHT) inkStroke(s, paths.get(s, k), k, c) }
                }
        )
    }
}

/** Ukuran pasti dalam piksel, digeser [x]; lebarnya boleh melewati layar. */
private fun Modifier.sheet(width: Float, height: Float, x: () -> Float): Modifier = layout { measurable, limits ->
    val w = width.roundToInt().coerceAtLeast(1)
    val h = height.roundToInt().coerceAtLeast(1)
    val page = measurable.measure(Constraints.fixed(w, h))
    layout(limits.constrainWidth(w), h) { page.place(x().roundToInt(), 0) }
}

/**
 * Membaca: cubit untuk membesarkan, geser ke samping saat besar, ketuk dua kali untuk membesarkan atau kembali.
 * Kuncinya harus berbeda dari [pdfDraw]: dengan kunci yang sama, Compose meneruskan penangkap sentuhan yang lama
 * walau modifier-nya sudah berganti, jadi jari tetap mencoret sesudah Selesai.
 */
private fun Modifier.pdfRead(state: PdfPageState, onTap: () -> Unit): Modifier = pointerInput(state, "baca") {
    var lastTap = 0L
    var lastAt = Offset.Zero
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var moved = false
        var pinched = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                pinched = true
                pinch(state, pressed)
                event.changes.forEach { it.consume() }
            } else if (pressed.size == 1) {
                if (pinched) event.changes.forEach { it.consume() }
                else {
                    if ((pressed[0].position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (state.zoom > 1f) state.slide(pressed[0].positionChange().x)
                }
            }
            if (pressed.isEmpty()) {
                val up = event.changes.first()
                if (!moved && !pinched && up.uptimeMillis - down.uptimeMillis < 300) {
                    if (up.uptimeMillis - lastTap < 300 && (up.position - lastAt).getDistance() < 48 * density) {
                        if (state.zoom > 1.05f) state.resetZoom() else state.scale(2.2f, up.position)
                        lastTap = 0L
                    } else { lastTap = up.uptimeMillis; lastAt = up.position; onTap() }
                }
                break
            }
        }
    }
}

private fun pinch(state: PdfPageState, pressed: List<androidx.compose.ui.input.pointer.PointerInputChange>) {
    val (a, b) = pressed
    val now = hypot(a.position.x - b.position.x, a.position.y - b.position.y)
    val was = hypot(a.previousPosition.x - b.previousPosition.x, a.previousPosition.y - b.previousPosition.y)
    val by = (a.positionChange() + b.positionChange()) / 2f
    state.slide(by.x)
    state.list.dispatchRawDelta(-by.y)
    if (was > 1f && now > 1f) state.scale(now / was, (a.position + b.position) / 2f)
}

/** Mencoret satu halaman; dua jari menggulir dan membesarkan, dan jari menggulir bila yang mencoret hanya stylus. */
private fun Modifier.pdfDraw(
    state: PdfPageState, brush: InkBrush, live: LiveStroke, input: () -> DrawInput, scope: kotlinx.coroutines.CoroutineScope, fling: FlingBehavior, onTarget: (Offset?) -> Unit
): Modifier = pointerInput(state, "coret") {
    var gliding: Job? = null
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        gliding?.cancel()
        val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
        if (stylus) brush.stylusSeen = true
        val draws = stylus || when (input()) { DrawInput.AUTO -> !brush.stylusSeen; DrawInput.STYLUS -> false; DrawInput.ANY -> true }
        val hit = state.hit(down.position)
        var pen = if (draws && hit != null) PdfPen(state, brush, live, hit, density, stylus, down.type == PointerType.Eraser) else null
        val velocity = VelocityTracker()
        var pinched = false
        down.consume()
        pen?.let { onTarget(hit!!.second); it.begin(down.position, down.uptimeMillis, if (stylus) down.pressure else null) }
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2 && pen?.stylus != true) { pen?.cancel(); pen = null; pinched = true; pinch(state, pressed) }
            else {
                val change = event.changes.firstOrNull { it.id == down.id }
                val p = pen
                if (p != null && change != null && change.pressed) {
                    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                    change.historical.forEach { p.move(it.position, it.uptimeMillis, if (stylus) change.pressure else null) }
                    p.move(change.position, change.uptimeMillis, if (stylus) change.pressure else null)
                } else if (p == null && pressed.size == 1 && !pinched) {
                    val by = pressed[0].positionChange()
                    if (state.zoom > 1f) state.slide(by.x)
                    state.list.dispatchRawDelta(-by.y)
                    velocity.addPosition(pressed[0].uptimeMillis, pressed[0].position)
                }
            }
            event.changes.forEach { it.consume() }
            if (pressed.isEmpty()) break
        }
        if (pen != null) pen.finish()
        else if (!pinched) {
            val v = velocity.calculateVelocity().y
            if (abs(v) > 200 * density) gliding = scope.launch { state.list.scroll { with(fling) { performFling(-v) } } }
        }
        onTarget(null)
    }
}

/** Satu goresan atau hapusan di satu halaman. Titiknya dalam px halaman sebelum dibesarkan. */
private class PdfPen(
    private val state: PdfPageState, private val brush: InkBrush, private val live: LiveStroke, hit: Triple<Int, Offset, Float>, private val d: Float, val stylus: Boolean, eraser: Boolean
) {
    private val index = hit.first
    private val origin = hit.second
    private val zoom = state.zoom
    private val tool: InkTool? = if (eraser) null else brush.tool
    private val before = state.ink(index)
    /** px halaman -> satuan coretan. */
    private val unit = PDF_UNITS / state.viewport.width.toFloat()
    private val bottom = hit.third / zoom
    private val frame = InkFrame(PDF_UNITS) { 0f }
    private var movedAt = 0L
    private var time = 0L

    private fun place(p: Offset) = Offset(((p.x - origin.x) / zoom).coerceIn(0f, state.viewport.width.toFloat()), ((p.y - origin.y) / zoom).coerceIn(0f, bottom))

    fun begin(p: Offset, now: Long, pressure: Float?) {
        movedAt = now; time = now
        val at = place(p)
        if (tool == null) erase(at) else live.start(at, tool, brush.width * d, if (tool.varies) inkWidth(tool, pressure, 0f, null) else 100)
    }

    fun move(p: Offset, now: Long, pressure: Float?) {
        val at = place(p)
        if (tool == null) { erase(at); return }
        val last = live.points.last()
        val far = hypot(at.x - last.x, at.y - last.y) / d
        if (far > 1.2f) movedAt = now
        val w = if (tool.varies) inkWidth(tool, pressure, far / (now - time).coerceAtLeast(1), live.widths.last()) else 100
        time = now
        live.add(at, w)
    }

    private fun erase(at: Offset) {
        live.eraser = at
        val now = state.ink(index)
        val next = now.erased(at.x * unit, at.y * unit, brush.width * d * unit / 2, frame, whole = brush.wholeStroke)
        if (next !== now) state.preview(index, next)
    }

    fun cancel() { live.clear(); if (tool == null) state.preview(index, before) }

    fun finish() {
        val tool = tool
        if (tool == null) state.commit(index, before, state.ink(index))
        else if (live.points.isNotEmpty()) {
            val raw = live.points.map { it.x / d to it.y / d }
            val held = time - movedAt > 450
            val shape = if (tool != InkTool.HIGHLIGHT && (brush.shapes || held)) Shapes.recognize(raw) else null
            val pts = shape?.points ?: if (tool == InkTool.HIGHLIGHT) InkDoc.straightened(raw) else raw
            val widths = if (!tool.varies) null else if (shape != null) List(pts.size) { 100 } else live.widths.toList()
            val k = d * unit
            val made = InkDoc.stroke(tool, brush.colorOf(tool), brush.width * k, PDF_UNITS, pts.map { it.first * k to it.second * k }, 0, 0f, brush.opacityOf(tool), widths, exact = shape != null)
            state.commit(index, before, before + made)
            brush.drew()
        }
        live.clear()
    }
}
