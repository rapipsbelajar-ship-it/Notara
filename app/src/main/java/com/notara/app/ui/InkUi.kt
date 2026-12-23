package com.notara.app.ui

import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.notara.app.data.InkDoc
import com.notara.app.data.InkFrame
import com.notara.app.data.InkItem
import com.notara.app.data.InkSticker
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.media.StickerStore
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.bounceClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/*
 * v2.8: coretan spidol & stiker langsung di halaman catatan. Stabilo digambar di BELAKANG
 * tulisan (hurufnya tetap tajam), pena & spidol di depan, stiker di antaranya.
 */

val InkColorNames = listOf("Tinta", "Merah", "Oranye", "Kuning", "Hijau", "Biru", "Ungu", "Merah muda")

/** Warna coretan mengikuti tema: "Tinta" = warna tulisan, jadi tetap terbaca di gelap & terang. */
fun inkColor(c: NotaraColors, index: Int): Color = when (index) {
    1 -> c.red
    2 -> c.orange
    3 -> c.yellow
    4 -> c.green
    5 -> c.blue
    6 -> c.purple
    7 -> c.pink
    else -> c.label
}

/** Alat yang dipilih di bilah coret. Warna & tebal diingat per alat. */
@Stable
class InkBrush {
    var active by mutableStateOf(false)
    /** Null = penghapus. */
    var tool by mutableStateOf<InkTool?>(InkTool.MARKER)
    private val colors = androidx.compose.runtime.mutableStateMapOf(InkTool.PEN to 0, InkTool.MARKER to 1, InkTool.HIGHLIGHT to 3)
    private val sizes = androidx.compose.runtime.mutableStateMapOf<InkTool?, Int>(InkTool.PEN to 1, InkTool.MARKER to 1, InkTool.HIGHLIGHT to 1, null to 1)

    fun colorOf(t: InkTool): Int = colors[t] ?: 0
    var color: Int
        get() = tool?.let { colorOf(it) } ?: 0
        set(v) { tool?.let { colors[it] = v } }
    var size: Int
        get() = sizes[tool] ?: 1
        set(v) { sizes[tool] = v }

    /** Tebal goresan (dp) untuk pilihan [size]. */
    fun width(size: Int = this.size): Float = when (tool) {
        InkTool.PEN -> floatArrayOf(1.4f, 2.4f, 4f)[size]
        InkTool.MARKER -> floatArrayOf(4f, 7f, 12f)[size]
        InkTool.HIGHLIGHT -> floatArrayOf(12f, 20f, 30f)[size]
        null -> floatArrayOf(8f, 14f, 24f)[size]
    }
}

/** Letak halaman: atas kotak teks (px) dan pembuat [InkFrame] sesuai tata letak terakhir. */
@Stable
class PageGeometry(private val state: NoteEditorState) {
    var bodyTop by mutableFloatStateOf(0f)
    var width by mutableIntStateOf(0)
    var viewport by mutableIntStateOf(0)

    fun frame(density: Float): InkFrame = InkFrame((width / density).roundToInt()) { para ->
        if (para == InkItem.HEADER) 0f else (bodyTop + state.paraTop(para)) / density
    }

    /** Baris catatan terdekat dengan ketinggian [y] px (atau [InkItem.HEADER] di atas isi). */
    fun paraAt(y: Float): Int = if (y < bodyTop) InkItem.HEADER else state.paraAt(y - bodyTop)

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
    for (i in 1 until n) {
        val mx = (x(i - 1) + x(i)) / 2
        val my = (y(i - 1) + y(i)) / 2
        quadraticTo(x(i - 1), y(i - 1), mx, my)
    }
    lineTo(x(n - 1), y(n - 1))
}

private fun DrawScope.strokePath(path: Path, tool: InkTool, color: Color, widthPx: Float) {
    val alpha = when (tool) {
        InkTool.HIGHLIGHT -> 0.42f
        else -> 1f
    }
    val cap = if (tool == InkTool.HIGHLIGHT) StrokeCap.Butt else StrokeCap.Round
    drawPath(path, color, alpha = alpha, style = Stroke(widthPx, cap = cap, join = StrokeJoin.Round))
}

/** Goresan yang sedang ditarik jari. */
@Stable
class LiveStroke {
    val points = ArrayList<Offset>()
    var tool by mutableStateOf<InkTool?>(null)
    var tick by mutableIntStateOf(0)
    var eraser by mutableStateOf<Offset?>(null)
    fun clear() { points.clear(); tool = null; tick++ }
}

/** Satu lapis coretan: stabilo ([highlight]) atau pena & spidol. */
@Composable
fun BoxScope.InkLayer(state: NoteEditorState, page: PageGeometry, live: LiveStroke, brush: InkBrush, highlight: Boolean, scroll: ScrollState) {
    val c = Nt.colors
    val paths = remember(LocalDensity.current.density) { IdentityHashMap<InkStroke, Path>() }
    Canvas(Modifier.matchParentSize()) {
        state.layoutTick
        val d = density
        val frame = page.frame(d)
        val from = scroll.value - 64 * d
        val to = scroll.value + (if (page.viewport > 0) page.viewport else size.height.toInt()) + 64 * d
        val ink = state.ink
        if (paths.size > ink.items.size + 64) paths.keys.retainAll(ink.items.filterIsInstance<InkStroke>().toSet())
        ink.items.forEach { item ->
            if (item !is InkStroke || (item.tool == InkTool.HIGHLIGHT) != highlight) return@forEach
            val k = frame.scale(item)
            val top = frame.topOf(item.para) * d
            if (top + item.bottom * k * d < from || top + item.top * k * d > to) return@forEach
            val path = paths.getOrPut(item) { smooth(item.xs.size, { item.xs[it] / 10f * k * d }, { item.ys[it] / 10f * k * d }) }
            translate(0f, top) { strokePath(path, item.tool, inkColor(c, item.color), item.width * k * d) }
        }
        live.tick
        val tool = live.tool
        if (tool != null && (tool == InkTool.HIGHLIGHT) == highlight && live.points.isNotEmpty()) {
            val p = live.points
            strokePath(smooth(p.size, { p[it].x }, { p[it].y }), tool, inkColor(c, brush.colorOf(tool)), brush.width() * d)
        }
        if (!highlight) live.eraser?.let {
            drawCircle(c.label.copy(alpha = 0.10f), brush.width() * d, it)
            drawCircle(c.label.copy(alpha = 0.55f), brush.width() * d, it, style = Stroke(1.5f * d))
        }
    }
}

/**
 * Menangkap jari saat mode coret: satu jari menggores, dua jari menggulir halaman. Bila stylus
 * pernah dipakai, jari hanya menggulir (telapak tangan tidak ikut mencoret).
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Modifier.inkInput(state: NoteEditorState, page: PageGeometry, live: LiveStroke, brush: InkBrush, scroll: ScrollState, onFirstStroke: () -> Unit): Modifier =
    pointerInput(state, page) {
        var stylus = false
        var lastAt = 0L
        var lastPara = 0
        var lastBox: androidx.compose.ui.geometry.Rect? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            if (down.type == PointerType.Stylus || down.type == PointerType.Eraser) stylus = true
            var scrolling = stylus && down.type == PointerType.Touch
            val tool = if (down.type == PointerType.Eraser) null else brush.tool
            val d = density
            val before = state.snapshot()
            val frame = page.frame(d)

            fun erase(at: Offset) {
                live.eraser = at
                val next = state.ink.erased(at.x / d, at.y / d, brush.width(), frame)
                if (next !== state.ink) state.previewInk(next)
            }

            fun cancel() {
                live.clear()
                live.eraser = null
                if (tool == null && state.ink !== before.ink) state.previewInk(before.ink)
            }

            if (!scrolling) {
                if (tool == null) erase(down.position) else { live.points.clear(); live.points += down.position; live.tool = tool; live.tick++ }
            }
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (!scrolling && pressed.size >= 2) { cancel(); scrolling = true }
                if (scrolling) {
                    if (pressed.isNotEmpty()) scroll.dispatchRawDelta(-pressed.map { it.positionChange().y }.average().toFloat())
                    event.changes.forEach { it.consume() }
                } else {
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change != null) {
                        if (change.pressed) {
                            if (tool == null) erase(change.position) else {
                                change.historical.forEach { live.points += it.position }
                                live.points += change.position
                                live.tick++
                            }
                        }
                        change.consume()
                    }
                }
                if (pressed.isEmpty()) break
            }
            if (!scrolling) {
                if (tool == null) {
                    val after = state.ink
                    if (after !== before.ink) state.commit(before, state.rich, after, null)
                } else if (live.points.isNotEmpty()) {
                    val pts = live.points.toList()
                    val w = brush.width() * d
                    val box = androidx.compose.ui.geometry.Rect(
                        pts.minOf { it.x } - w, pts.minOf { it.y } - w, pts.maxOf { it.x } + w, pts.maxOf { it.y } + w
                    )
                    val now = android.os.SystemClock.uptimeMillis()
                    // Goresan pena/spidol yang menyambung gambar sebelumnya ikut tambatannya, supaya
                    // satu gambar tidak tercerai-berai saat teks di sekitarnya berubah.
                    val near = lastBox?.let { it.inflate(20 * d).overlaps(box) } == true && now - lastAt < 4_000 && tool != InkTool.HIGHLIGHT &&
                        lastPara < state.rich.lines.size
                    val para = if (near) lastPara else page.paraAt(box.center.y)
                    val stroke = InkDoc.stroke(tool, brush.colorOf(tool), brush.width(), (page.width / d).roundToInt(), pts.map { it.x / d to it.y / d }, para, frame.topOf(para))
                    state.changeInk(state.ink + stroke)
                    if (tool != InkTool.HIGHLIGHT) {
                        lastAt = now
                        lastPara = para
                        lastBox = if (near) lastBox?.let { a ->
                            androidx.compose.ui.geometry.Rect(minOf(a.left, box.left), minOf(a.top, box.top), maxOf(a.right, box.right), maxOf(a.bottom, box.bottom))
                        } else box
                    }
                    onFirstStroke()
                }
            }
            live.clear()
            live.eraser = null
        }
    }

// ---------------------------------------------------------------- Stiker

/** Gambar stiker; yang bergerak dimainkan bila [play]. */
@Composable
fun StickerImage(key: String, animated: Boolean, modifier: Modifier = Modifier, play: Boolean = true) {
    val context = LocalContext.current
    val moving = animated && play && loopsOn()
    if (moving) {
        val drawable by produceState<android.graphics.drawable.Drawable?>(null, key) {
            value = withContext(Dispatchers.IO) { StickerStore.animated(context, key) }
        }
        val ready = drawable
        if (ready != null) {
            AndroidView(
                factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER; isClickable = false } },
                update = { v ->
                    if (v.drawable !== ready) v.setImageDrawable(ready)
                    (ready as? android.graphics.drawable.Animatable)?.start()
                },
                onRelease = { (it.drawable as? android.graphics.drawable.Animatable)?.stop() },
                modifier = modifier
            )
            return
        }
    }
    val bitmap by produceState<ImageBitmap?>(StickerStore.cached(key), key) {
        value = StickerStore.cached(key) ?: withContext(Dispatchers.IO) { StickerStore.bitmap(context, key) }
    }
    val b = bitmap
    if (b != null) Image(b, contentDescription = "Stiker", contentScale = ContentScale.Fit, modifier = modifier) else Box(modifier)
}

/** Stiker di halaman: ketuk untuk memilih, lalu geser, besarkan, putar, beri bintang, atau hapus. */
@Composable
fun StickerLayer(
    state: NoteEditorState, page: PageGeometry, selected: InkSticker?, onSelect: (InkSticker?) -> Unit,
    animatedKeys: Set<String>, starred: Set<String>, onStar: (String, Boolean) -> Unit
) {
    val density = LocalDensity.current.density
    // Hitung ulang letak setiap tata letak teks berubah.
    @Suppress("UNUSED_VARIABLE") val tick = state.layoutTick
    // Saat catatan baru dibuka, letak isi belum diketahui: tunggu, jangan tampil di tempat yang salah.
    if (page.bodyTop <= 0f || page.width == 0) return
    val frame = page.frame(density)
    state.ink.items.filterIsInstance<InkSticker>().forEachIndexed { index, s ->
        androidx.compose.runtime.key(index, s.key) {
            PlacedSticker(
                s, frame, density, { state.layoutTick }, selected === s, s.key in animatedKeys, s.key in starred,
                onSelect = { onSelect(s) },
                onChange = { x, y, size, rotation ->
                    val para = page.paraAt(y * density)
                    val next = InkSticker(s.key, x, y - frame.topOf(para), size, rotation, para, (page.width / density).roundToInt())
                    state.changeInk(state.ink.replace(s, next))
                    onSelect(next)
                },
                onDelete = { state.changeInk(state.ink.replace(s, null)); onSelect(null) },
                onStar = { onStar(s.key, s.key !in starred) }
            )
        }
    }
}

@Composable
private fun PlacedSticker(
    s: InkSticker, frame: InkFrame, density: Float, tick: () -> Int, selected: Boolean, animated: Boolean, starred: Boolean,
    onSelect: () -> Unit, onChange: (Float, Float, Float, Float) -> Unit, onDelete: () -> Unit, onStar: () -> Unit
) {
    val c = Nt.colors
    val k = frame.scale(s)
    // Perubahan sementara selama jari bergerak; disimpan saat dilepas.
    var move by remember(s) { mutableStateOf(Offset.Zero) }
    var zoom by remember(s) { mutableFloatStateOf(1f) }
    var turn by remember(s) { mutableFloatStateOf(0f) }
    val size = (s.size * k * zoom).coerceIn(MIN_STICKER, MAX_STICKER)
    val pad = 18f
    val outer = size + pad * 2
    // Membaca keadaan terakhir saat jari dilepas, bukan saat terakhir digambar.
    val done = {
        onChange(
            s.x * k + move.x, frame.topOf(s.para) + s.y * k + move.y,
            (s.size * k * zoom).coerceIn(MIN_STICKER, MAX_STICKER), (s.rotation + turn) % 360f
        )
    }
    Box(
        Modifier
            // Letaknya dihitung saat penataan (setelah teks tertata) dan tanpa lapisan gambar sendiri,
            // jadi stiker selalu tergambar bersama halamannya sejak catatan dibuka.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(placeable.width, placeable.height) {
                    tick()
                    val cx = s.x * k + move.x
                    val cy = frame.topOf(s.para) + s.y * k + move.y
                    placeable.place(((cx - outer / 2) * density).roundToInt(), ((cy - outer / 2) * density).roundToInt())
                }
            }
            .size(outer.dp)
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .size(size.dp)
                .drawWithContent { rotate(s.rotation + turn) { this@drawWithContent.drawContent() } }
                .then(if (selected) Modifier.border(1.5.dp, c.accent.copy(alpha = 0.75f), Nt.shape.small) else Modifier)
        ) { StickerImage(s.key, animated, Modifier.fillMaxSize()) }
        // Sentuhan di atas gambar, tidak ikut berputar supaya arah gesernya wajar.
        Box(
            Modifier
                .align(Alignment.Center)
                .size(size.dp)
                .semantics {
                    contentDescription = if (selected) "Stiker dipilih" else "Stiker, ketuk untuk mengatur"
                    if (!selected) onClick { onSelect(); true }
                }
                .then(
                    if (!selected) Modifier.pointerInput(s) { detectTapGestures { onSelect() } }
                    else Modifier
                        .pointerInput(s) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                while (true) if (awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final).changes.none { it.pressed }) break
                                if (move != Offset.Zero || zoom != 1f || turn != 0f) done()
                            }
                        }
                        .pointerInput(s) {
                            detectTransformGestures { _, pan, z, r ->
                                move += pan / density
                                zoom = (zoom * z).coerceIn(MIN_STICKER / (s.size * k), MAX_STICKER / (s.size * k))
                                turn += r
                            }
                        }
                )
        )
        if (selected) {
            StickerButton(Icons.Rounded.Close, "Hapus stiker", Modifier.align(Alignment.TopStart), c.red, onDelete)
            StickerButton(
                if (starred) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                if (starred) "Lepas bintang" else "Beri bintang", Modifier.align(Alignment.TopEnd), c.orange, onStar
            )
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(c.accent)
                    .semantics { contentDescription = "Besarkan dan putar stiker" }
                    .pointerInput(s) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            val half = s.size * k / 2
                            var v = Offset(half, half)
                            val v0 = v
                            while (true) {
                                val e = awaitPointerEvent()
                                val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                                // Pegangannya ikut bergeser saat stiker membesar; hitung dari gerak jari di layar.
                                v += ch.positionChange() / density
                                ch.consume()
                                if (!ch.pressed) break
                                zoom = (hypot(v.x, v.y) / hypot(v0.x, v0.y)).coerceIn(MIN_STICKER / (s.size * k), MAX_STICKER / (s.size * k))
                                turn = ((atan2(v.y, v.x) - atan2(v0.y, v0.x)) * 180 / PI).toFloat()
                            }
                            if (zoom != 1f || turn != 0f) done()
                        }
                    },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.OpenInFull, null, tint = Color.White, modifier = Modifier.size(15.dp).graphicsLayer { rotationZ = 90f }) }
        }
    }
}

const val MIN_STICKER = 40f
const val MAX_STICKER = 320f

@Composable
private fun StickerButton(icon: ImageVector, label: String, modifier: Modifier, color: Color, onClick: () -> Unit) {
    Box(
        modifier.size(30.dp).clip(CircleShape).background(Nt.colors.elevated).border(1.dp, Nt.colors.separator, CircleShape)
            .bounceClick(pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = color, modifier = Modifier.size(17.dp)) }
}

// ------------------------------------------------------------ Bilah coret

/** Bilah alat saat mencoret: alat bergambar, tebal, lalu warna. */
@Composable
fun InkToolbar(brush: InkBrush, hint: Boolean, modifier: Modifier = Modifier) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        if (hint) {
            Text(
                "Satu jari mencoret, dua jari menggulir", fontSize = Nt.size.footnote, color = c.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp)
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolButton("Pena", brush.tool == InkTool.PEN, { brush.tool = InkTool.PEN }) { penArt(inkColor(c, brush.colorOf(InkTool.PEN)), c) }
            ToolButton("Spidol", brush.tool == InkTool.MARKER, { brush.tool = InkTool.MARKER }) { markerArt(inkColor(c, brush.colorOf(InkTool.MARKER)), c) }
            ToolButton("Stabilo", brush.tool == InkTool.HIGHLIGHT, { brush.tool = InkTool.HIGHLIGHT }) { highlighterArt(inkColor(c, brush.colorOf(InkTool.HIGHLIGHT)), c) }
            ToolButton("Penghapus", brush.tool == null, { brush.tool = null }) { eraserArt(c) }
            Spacer(Modifier.weight(1f))
            val names = listOf("Tipis", "Sedang", "Tebal")
            for (i in 0..2) {
                val on = brush.size == i
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (on) c.fill else Color.Transparent)
                        .bounceClick(pressedScale = 0.85f) { brush.size = i }
                        .semantics { contentDescription = names[i] + if (on) ", dipilih" else "" },
                    contentAlignment = Alignment.Center
                ) { Box(Modifier.size((6 + i * 6).dp).clip(CircleShape).background(if (on) c.label else c.tertiaryLabel)) }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            val enabled = brush.tool != null
            InkColorNames.forEachIndexed { i, name ->
                val on = enabled && brush.color == i
                val color = inkColor(c, i)
                Box(
                    Modifier.size(38.dp).clip(CircleShape)
                        .bounceClick(enabled = enabled, pressedScale = 0.85f) { brush.color = i }
                        .semantics { contentDescription = name + if (on) ", dipilih" else "" }
                        .graphicsLayer { alpha = if (enabled) 1f else 0.3f },
                    contentAlignment = Alignment.Center
                ) {
                    if (on) Box(Modifier.size(34.dp).border(2.5.dp, color, CircleShape))
                    Box(Modifier.size(24.dp).clip(CircleShape).background(color))
                }
            }
        }
    }
}

@Composable
private fun ToolButton(label: String, selected: Boolean, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    val lift by androidx.compose.animation.core.animateDpAsState(if (selected) 0.dp else 14.dp, label = "tool")
    Box(
        Modifier.width(48.dp).height(58.dp).clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .bounceClick(onClick = onClick)
            .semantics { contentDescription = label + if (selected) ", dipilih" else "" }
    ) {
        Canvas(Modifier.align(Alignment.TopCenter).absoluteOffset(y = lift).width(30.dp).height(62.dp)) { art() }
    }
}

// Alat digambar sendiri: badan alat dengan ujung sesuai jenisnya, berwarna tinta yang dipilih.
private fun DrawScope.toolBody(top: Float, w: Float, c: NotaraColors, band: Color) {
    val body = if (c.dark) Color(0xFF3A4640) else Color(0xFFDCE5DD)
    val left = (size.width - w) / 2
    drawRoundRect(body, Offset(left, top), Size(w, size.height - top), CornerRadius(3.dp.toPx()))
    drawRect(lerp(body, Color.White, 0.18f), Offset(left + w * 0.16f, top), Size(w * 0.18f, size.height - top))
    drawRect(band, Offset(left, top + 9.dp.toPx()), Size(w, 5.dp.toPx()))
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
    cone(9 * u, 20 * u, 4.5f * u, 12 * u, if (c.dark) Color(0xFF8E9A93) else Color(0xFFB4BFB7))
    toolBody(20 * u, 14 * u, c, ink)
}

private fun DrawScope.markerArt(ink: Color, c: NotaraColors) {
    val u = 1.dp.toPx()
    drawRoundRect(ink, Offset(size.width / 2 - 4 * u, 4 * u), Size(8 * u, 10 * u), CornerRadius(4 * u))
    cone(11 * u, 19 * u, 11 * u, 18 * u, if (c.dark) Color(0xFF8E9A93) else Color(0xFFB4BFB7))
    toolBody(19 * u, 20 * u, c, ink)
}

private fun DrawScope.highlighterArt(ink: Color, c: NotaraColors) {
    val u = 1.dp.toPx()
    val x = size.width / 2
    drawPath(Path().apply { moveTo(x - 6 * u, 8 * u); lineTo(x + 6 * u, 3 * u); lineTo(x + 6 * u, 14 * u); lineTo(x - 6 * u, 14 * u); close() }, ink)
    cone(13 * u, 19 * u, 14 * u, 22 * u, if (c.dark) Color(0xFF8E9A93) else Color(0xFFB4BFB7))
    toolBody(19 * u, 23 * u, c, ink)
}

private fun DrawScope.eraserArt(c: NotaraColors) {
    val u = 1.dp.toPx()
    drawRoundRect(Color(0xFFE58A9B), Offset(size.width / 2 - 10 * u, 5 * u), Size(20 * u, 20 * u), CornerRadius(7 * u))
    toolBody(19 * u, 22 * u, c, if (c.dark) Color(0xFF8E9A93) else Color(0xFFB4BFB7))
}
