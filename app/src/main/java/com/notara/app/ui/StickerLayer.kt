package com.notara.app.ui

import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.notara.app.data.InkFrame
import com.notara.app.data.InkSticker
import com.notara.app.media.StickerStore
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtContextMenu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

const val MIN_STICKER = 40f
const val MAX_STICKER = 320f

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

/** Stiker mana yang sedang diatur, dan ukuran sementaranya selama digeser. */
class StickerSelection {
    var item by mutableStateOf<InkSticker?>(null)
        private set
    internal var move by mutableStateOf(Offset.Zero)
    internal var zoom by mutableFloatStateOf(1f)
    internal var turn by mutableFloatStateOf(0f)

    fun select(next: InkSticker?) {
        item = next
        settle()
    }

    internal fun settle() {
        move = Offset.Zero
        zoom = 1f
        turn = 0f
    }

    internal val moved: Boolean get() = move != Offset.Zero || zoom != 1f || turn != 0f

    /** Putaran yang nyaris tegak dirapikan jadi tegak. */
    internal fun angle(base: Float): Float {
        val a = ((base + turn) % 360f + 360f) % 360f
        val near = listOf(0f, 90f, 180f, 270f, 360f).firstOrNull { abs(a - it) < 4f }
        return if (turn == 0f) base else (near ?: a) % 360f
    }
}

/**
 * Stiker di halaman: ketuk untuk memilih, lalu geser, besarkan, atau putar. Dipasang di dalam
 * halaman yang bergulir. v2.9: hanya stiker yang dekat dengan layar yang dibuat, jadi stiker
 * bergerak yang tidak terlihat tidak ikut jalan.
 */
@Composable
fun StickerLayer(state: NoteEditorState, page: PageGeometry, selection: StickerSelection, onSelect: (InkSticker) -> Unit, animatedKeys: Set<String>) {
    val density = LocalDensity.current.density
    // Saat catatan baru dibuka, letak isi belum diketahui: tunggu, jangan tampil di tempat yang salah.
    if (page.bodyTop <= 0f || page.width == 0) return
    val shown by remember(state, page, density) {
        derivedStateOf {
            state.layoutTick
            val frame = page.frame(density)
            val window = page.window()
            state.ink.items.withIndex().filter { (_, it) -> it is InkSticker && page.inside(it, frame, density, window) }
        }
    }
    val frame = page.frame(density)
    shown.forEach { (index, item) ->
        val s = item as InkSticker
        androidx.compose.runtime.key(index, s.key) {
            PlacedSticker(
                s, frame, density, { state.layoutTick }, if (selection.item === s) selection else null, s.key in animatedKeys,
                onSelect = { onSelect(s) },
                onChange = { x, y, size, rotation -> selection.select(state.placeSticker(page, density, s, x, y, size, rotation)) }
            )
        }
    }
}

/** Taruh ulang stiker [s] di titik halaman ([x], [y]) dp; selalu ada bagian yang tetap terlihat di halaman. */
private fun NoteEditorState.placeSticker(page: PageGeometry, density: Float, s: InkSticker, x: Float, y: Float, size: Float, rotation: Float): InkSticker {
    val width = page.width / density
    val inside = size * 0.3f
    val cx = x.coerceIn(inside, (width - inside).coerceAtLeast(inside))
    val cy = y.coerceAtLeast(inside)
    val para = page.paraAt(cy * density)
    val next = InkSticker(s.key, cx, cy - page.frame(density).topOf(para), size, rotation, para, width.roundToInt())
    changeInk(ink.replace(s, next))
    return next
}

@Composable
private fun PlacedSticker(
    s: InkSticker, frame: InkFrame, density: Float, tick: () -> Int, selection: StickerSelection?, animated: Boolean,
    onSelect: () -> Unit, onChange: (Float, Float, Float, Float) -> Unit
) {
    val c = Nt.colors
    val k = frame.scale(s)
    val selected = selection != null
    fun size() = (s.size * k * (selection?.zoom ?: 1f)).coerceIn(MIN_STICKER, MAX_STICKER)
    val size = size()
    val outer = size + PAD * 2
    // Membaca keadaan terakhir saat jari dilepas, bukan saat terakhir digambar.
    val done = {
        val m = selection
        if (m != null && m.moved) onChange(s.x * k + m.move.x, frame.topOf(s.para) + s.y * k + m.move.y, size(), m.angle(s.rotation))
    }
    Box(
        Modifier
            // Letaknya dihitung saat penataan (setelah teks tertata) dan tanpa lapisan gambar sendiri,
            // jadi stiker selalu tergambar bersama halamannya sejak catatan dibuka.
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(0, 0) {
                    tick()
                    val m = selection?.move ?: Offset.Zero
                    val cx = s.x * k + m.x
                    val cy = frame.topOf(s.para) + s.y * k + m.y
                    placeable.place(((cx - outer / 2) * density).roundToInt(), ((cy - outer / 2) * density).roundToInt())
                }
            }
            .size(outer.dp)
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .size(size.dp)
                .drawWithContent { rotate(selection?.angle(s.rotation) ?: s.rotation) { this@drawWithContent.drawContent() } }
                .then(if (selected) Modifier.border(1.5.dp, c.accent, Nt.shape.small) else Modifier)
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
                    if (selection == null) Modifier.pointerInput(s) { detectTapGestures { onSelect() } }
                    else Modifier
                        .pointerInput(s) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                while (true) if (awaitPointerEvent(PointerEventPass.Final).changes.none { it.pressed }) break
                                done()
                            }
                        }
                        .pointerInput(s) {
                            detectTransformGestures { _, pan, z, r ->
                                selection.move += pan / density
                                selection.zoom = (selection.zoom * z).coerceIn(MIN_STICKER / (s.size * k), MAX_STICKER / (s.size * k))
                                selection.turn += r
                            }
                        }
                )
        )
        if (selection != null) Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(40.dp)
                .semantics { contentDescription = "Besarkan dan putar stiker" }
                .pointerInput(s) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val half = s.size * k / 2
                        val v0 = Offset(half, half)
                        var v = v0
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            // Pegangannya ikut bergeser saat stiker membesar; hitung dari gerak jari di layar.
                            v += ch.positionChange() / density
                            ch.consume()
                            if (!ch.pressed) break
                            selection.zoom = (hypot(v.x, v.y) / hypot(v0.x, v0.y)).coerceIn(MIN_STICKER / (s.size * k), MAX_STICKER / (s.size * k))
                            selection.turn = ((atan2(v.y, v.x) - atan2(v0.y, v0.x)) * 180 / PI).toFloat()
                        }
                        done()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(c.accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.OpenInFull, null, tint = c.onTint, modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = 90f })
            }
        }
    }
}

private const val PAD = 20f

/** Bilah saat satu stiker dipilih: ukuran, bintang, hapus, dan pilihan lain. */
@Composable
fun StickerBar(
    state: NoteEditorState, page: PageGeometry, selection: StickerSelection, starred: Boolean, onStar: () -> Unit, modifier: Modifier = Modifier
) {
    val c = Nt.colors
    val density = LocalDensity.current.density
    val s = selection.item ?: return
    var menu by remember { mutableStateOf(false) }
    fun change(size: Float = s.size, rotation: Float = s.rotation) {
        val frame = page.frame(density)
        val k = frame.scale(s)
        selection.select(state.placeSticker(page, density, s, s.x * k, frame.topOf(s.para) + s.y * k, size * k, rotation))
    }
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            ToolIcon(Icons.Rounded.Delete, "Hapus stiker") { state.changeInk(state.ink.replace(s, null)); selection.select(null) }
            // Selama digeser hanya tampilannya yang berubah; satu langkah urungkan dicatat saat dilepas.
            val shown = (s.size * selection.zoom).coerceIn(MIN_STICKER, MAX_STICKER)
            Slider(
                value = shown, valueRange = MIN_STICKER..MAX_STICKER,
                onValueChange = { selection.zoom = it / s.size },
                onValueChangeFinished = { if (selection.zoom != 1f) change(size = (s.size * selection.zoom).coerceIn(MIN_STICKER, MAX_STICKER)) },
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.fill),
                modifier = Modifier.weight(1f).padding(horizontal = 10.dp).semantics { contentDescription = "Ukuran stiker" }
            )
            ToolIcon(if (starred) Icons.Rounded.Star else Icons.Outlined.StarOutline, if (starred) "Lepas bintang" else "Beri bintang", on = starred, onClick = onStar)
            Box {
                ToolIcon(Icons.Rounded.MoreHoriz, "Pilihan stiker lain") { menu = true }
                NtContextMenu(
                    expanded = menu, onDismiss = { menu = false },
                    actions = listOf(
                        MenuAction("Gandakan", Icons.Rounded.ContentCopy) {
                            val copy = s.copy(x = (s.x + 24f).coerceAtMost((page.width / density - 24f).coerceAtLeast(24f)), y = s.y + 24f)
                            state.addInk(copy)
                            selection.select(copy)
                        },
                        MenuAction("Taruh paling depan", Icons.Rounded.FlipToFront) { state.changeInk(state.ink.restack(s, front = true)) },
                        MenuAction("Taruh paling belakang", Icons.Rounded.FlipToBack) { state.changeInk(state.ink.restack(s, front = false)) },
                        MenuAction("Tegakkan lagi", Icons.Rounded.RestartAlt) { if (s.rotation != 0f) change(rotation = 0f) }
                    )
                )
            }
        }
    }
}
