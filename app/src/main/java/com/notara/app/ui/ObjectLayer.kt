package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign as UiAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.notara.app.data.InkItem
import com.notara.app.data.InkObject
import com.notara.app.data.InkStroke
import com.notara.app.data.NoteAttachment
import com.notara.app.data.ObjectBox
import com.notara.app.data.ObjectKind
import com.notara.app.data.ObjectPlace
import com.notara.app.data.TableData
import com.notara.app.data.TextAlign
import com.notara.app.media.AttachmentStore
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Benda yang sedang diatur dan gerakannya selama jari masih menempel. */
@Stable
class ObjectSelection {
    var id by mutableIntStateOf(0)
        private set
    /** Gambar di antara paragraf sedang diangkat: gesernya (dp) dan baris tujuannya. */
    var lift by mutableStateOf<Offset?>(null)
        internal set
    var target by mutableStateOf<Int?>(null)
        internal set
    /** Keterangan kecil selama ditarik: "75%" atau "15°". */
    var hint by mutableStateOf("")
        internal set
    /** Tinggi jari di layar (px) selama mengangkat, untuk menggulir di tepi. */
    internal var finger = 0f

    fun select(next: Int) { id = next; settle() }
    fun clear() = select(0)
    internal fun settle() { lift = null; target = null; hint = "" }
}

private const val PAD = 30f

/**
 * v3.0: gambar, tabel, dan rumus di halaman. Hanya yang dekat dengan layar yang dibuat. [behind] = lapisan
 * di belakang tulisan.
 */
@Composable
fun ObjectLayer(
    state: NoteEditorState, page: PageGeometry, photos: Map<Long, NoteAttachment>, behind: Boolean, active: Boolean,
    onSelect: (InkObject) -> Unit, onOpen: (InkObject) -> Unit
) {
    val density = LocalDensity.current.density
    if (page.bodyTop <= 0f || page.width == 0 || page.bodyWidth <= 0f) return
    val shown by remember(state, page, density) {
        derivedStateOf {
            state.layoutTick
            val frame = page.frame(density)
            val window = page.window()
            state.ink.items.filter { it is InkObject && (it.place == ObjectPlace.BEHIND) == behind && page.inside(it, frame, density, window) }.map { it as InkObject }
        }
    }
    shown.forEach { o ->
        androidx.compose.runtime.key(o.id) { PlacedObject(state, page, o, photos[o.ref], density, active, onSelect, onOpen) }
    }
}

@Composable
private fun PlacedObject(
    state: NoteEditorState, page: PageGeometry, o: InkObject, photo: NoteAttachment?, density: Float, active: Boolean,
    onSelect: (InkObject) -> Unit, onOpen: (InkObject) -> Unit
) {
    val c = Nt.colors
    val size = remember(o, page.bodyWidth, page.unit, page.width) { page.box(o, density) }
    val label = when (o.kind) { ObjectKind.IMAGE -> "Gambar"; ObjectKind.TABLE -> "Tabel"; ObjectKind.MATH -> "Rumus" }
    val side = hypot(size.w, size.h)
    Box(
        // Letaknya dihitung saat penataan, setelah teks tertata, jadi gambar selalu bersama barisnya.
        Modifier.layout { m, constraints ->
            val p = m.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(0, 0) {
                state.layoutTick
                val b = page.box(o, density)
                p.place((b.cx * density - p.width / 2f).roundToInt(), (b.cy * density - p.height / 2f).roundToInt())
            }
        }.size(side.dp)
    ) {
        ObjectArt(state, o, size, photo, c, Modifier.align(Alignment.Center).size(size.w.dp, size.h.dp))
        Box(
            Modifier.align(Alignment.Center).size(size.w.dp, size.h.dp)
                .semantics {
                    contentDescription = label + (if (o.caption.isBlank()) "" else ": ${o.caption}") + ", ketuk untuk mengatur"
                    onClick { onSelect(o); true }
                }
                .then(if (active) Modifier.pointerInput(o.id) {
                    detectTapGestures(onDoubleTap = { onOpen(state.ink.obj(o.id) ?: o) }, onTap = { onSelect(state.ink.obj(o.id) ?: o) })
                } else Modifier)
        )
    }
    if (o.caption.isNotBlank()) Text(
        o.caption, fontSize = Nt.size.footnote * page.unit, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = UiAlign.Center,
        modifier = Modifier.layout { m, constraints ->
            val p = m.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(0, 0) {
                state.layoutTick
                val b = page.box(o, density)
                val bound = o.measure(page.bodyWidth / density, page.unit).boundH
                p.place((b.cx * density - p.width / 2f).roundToInt(), ((b.cy + bound / 2 + 3 * page.unit) * density).roundToInt())
            }
        }.width(maxOf(size.w, 160f).coerceAtMost(page.bodyWidth / density).dp)
    )
}

/** Isi bendanya: gambar (dengan potongan dan coretannya), tabel, atau rumus. */
@Composable
private fun ObjectArt(state: NoteEditorState, o: InkObject, box: ObjectBox, photo: NoteAttachment?, c: NotaraColors, modifier: Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    when (o.kind) {
        ObjectKind.IMAGE -> {
            // Dimuat setajam yang terlihat; potongan yang diperbesar perlu gambar lebih rapat.
            val need = (box.w * density / o.shown().width).roundToInt()
            val side = listOf(320, 800, 1600).firstOrNull { it >= need * 0.8f } ?: 2400
            val loaded by produceState(photo?.let { AttachmentStore.cached(it.fileName, side) }, photo?.fileName, side) {
                val name = photo?.fileName ?: return@produceState
                value = AttachmentStore.cached(name, side) ?: withContext(Dispatchers.IO) { AttachmentStore.loadBitmap(context, name, side) } ?: value
            }
            val bitmap = loaded
            val paths = remember(o.id) { InkPaths() }
            val rounded = remember { androidx.compose.ui.graphics.Path() }
            Spacer(modifier.drawBehind {
                rotate(o.rotation) {
                    val r = CornerRadius(minOf(8 * density, this.size.minDimension / 6))
                    if (bitmap == null) { drawRoundRect(c.fill, cornerRadius = r); return@rotate }
                    rounded.rewind()
                    rounded.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, this.size.width, this.size.height, r))
                    clipPath(rounded) {
                        drawPhoto(bitmap, o)
                        drawHosted(state.ink.items, o, paths, c)
                    }
                }
            })
        }
        ObjectKind.TABLE -> {
            val ref = o.native * 100
            val painter = remember(o.text, c, state.shownSheet.base.font, ref, density) {
                TablePainter(TableData.decode(o.text), ref * density, density, state.shownSheet.base.font, c.label.toArgb(), c.separator.toArgb(), c.accentWash.toArgb())
            }
            Spacer(modifier.drawBehind {
                rotate(o.rotation) {
                    val k = minOf(this.size.width / (ref * density), this.size.height / painter.height)
                    scale(k, Offset.Zero) { drawIntoCanvas { painter.draw(it.nativeCanvas) } }
                }
            })
        }
        ObjectKind.MATH -> {
            val made = remember(o.text, c, density) { MathPainter(c.label.toArgb()).layout(o.text, MATH_SIZE * density) }
            Spacer(modifier.drawBehind {
                rotate(o.rotation) {
                    val k = minOf(this.size.width / (made.width + 16 * density), this.size.height / (made.height + 12 * density))
                    translate(this.size.width / 2 - made.width * k / 2, this.size.height / 2 - made.height * k / 2) {
                        scale(k, Offset.Zero) { drawIntoCanvas { made.draw(it.nativeCanvas, 0f, made.ascent) } }
                    }
                }
            })
        }
    }
}

/** Ukuran huruf rumus (dp) pada ukuran alaminya. */
const val MATH_SIZE = 21f

internal fun DrawScope.drawPhoto(bitmap: ImageBitmap, o: InkObject) {
    val s = o.shown()
    val from = IntOffset((s.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1), (s.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1))
    val area = IntSize((s.width * bitmap.width).roundToInt().coerceIn(1, bitmap.width - from.x), (s.height * bitmap.height).roundToInt().coerceIn(1, bitmap.height - from.y))
    drawImage(bitmap, from, area, IntOffset.Zero, IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)), filterQuality = FilterQuality.Medium)
}

/** Coretan yang menempel di gambar [o], ikut potongan dan ukurannya. */
internal fun DrawScope.drawHosted(items: List<com.notara.app.data.InkItem>, o: InkObject, paths: InkPaths, c: NotaraColors) {
    val s = o.shown()
    val k = size.width / (s.width * InkObject.UNITS)
    translate(-s.left * InkObject.UNITS * k, -s.top * InkObject.UNITS / o.native * k) {
        items.forEach { if (it is InkStroke && it.host == o.id) inkStroke(it, paths.get(it, k), k, c) }
    }
}

private enum class Grip { MOVE, CORNER, EDGE_X, EDGE_Y, TURN }

/**
 * Bingkai benda terpilih: tarik sudut untuk ukuran, sisi untuk bentuk (bila perbandingannya dilepas), bulatan
 * atas untuk memutar, dan badannya untuk memindahkan. Dua jari membesarkan dan memutar sekaligus. Satu
 * gerakan = satu langkah urungkan.
 */
@Composable
fun ObjectFrame(state: NoteEditorState, page: PageGeometry, selection: ObjectSelection, onOpen: (InkObject) -> Unit) {
    val o = state.ink.obj(selection.id) ?: return
    val c = Nt.colors
    val haptics = rememberHaptics()
    val density = LocalDensity.current.density
    val box = remember(o, page.bodyWidth, page.unit, page.width) { page.box(o, density) }
    val side = hypot(box.w, box.h) + PAD * 2 + 26f

    LaunchedEffect(selection.lift != null) {
        // Diangkat ke tepi layar: halamannya ikut bergulir.
        while (selection.lift != null) {
            withFrameNanos { }
            val edge = 70 * density
            val by = when { selection.finger < edge -> selection.finger - edge; selection.finger > page.viewport - edge -> selection.finger - page.viewport + edge; else -> 0f }
            if (by == 0f) continue
            val was = page.scroll.value
            page.scroll.dispatchRawDelta(by * 0.16f)
            val moved = page.scroll.value - was
            if (moved != 0) selection.lift = selection.lift?.plus(Offset(0f, moved / density))
        }
    }

    selection.target?.let { para ->
        // Garis sisip: di sinilah gambarnya akan ditaruh.
        Spacer(Modifier.layout { m, constraints ->
            val p = m.measure(constraints.copy(minHeight = 0))
            layout(0, 0) { state.layoutTick; p.place(page.bodyLeft.roundToInt(), page.dropLine(para).roundToInt()) }
        }.width((page.bodyWidth / density).dp).size((page.bodyWidth / density).dp, 3.dp).background(c.accent, Nt.shape.small))
    }

    Box(
        Modifier.layout { m, constraints ->
            val p = m.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(0, 0) {
                state.layoutTick
                val b = page.box(o, density)
                val lift = selection.lift ?: Offset.Zero
                p.place(((b.cx + lift.x) * density - p.width / 2f).roundToInt(), ((b.cy + lift.y) * density - p.height / 2f).roundToInt())
            }
        }.size(side.dp)
    ) {
        Spacer(Modifier.fillMaxSize().drawBehind {
            val w = box.w * density
            val h = box.h * density
            val tl = Offset(size.width / 2 - w / 2, size.height / 2 - h / 2)
            rotate(o.rotation) {
                if (selection.lift != null) drawRoundRect(c.accent.copy(alpha = 0.16f), tl, Size(w, h), CornerRadius(8 * density))
                drawRect(c.accent, tl, Size(w, h), style = Stroke(1.6f * density))
                drawLine(c.accent, Offset(size.width / 2, tl.y), Offset(size.width / 2, tl.y - 24 * density), 1.6f * density)
                handle(c, Offset(size.width / 2, tl.y - 26 * density), round = true)
                for (x in listOf(tl.x, tl.x + w)) for (y in listOf(tl.y, tl.y + h)) handle(c, Offset(x, y), round = false)
                if (o.free) {
                    handle(c, Offset(tl.x, size.height / 2), round = true); handle(c, Offset(tl.x + w, size.height / 2), round = true)
                    handle(c, Offset(size.width / 2, tl.y + h), round = true)
                }
            }
        })
        Box(
            Modifier.fillMaxSize()
                .semantics { contentDescription = "Bingkai gambar terpilih" }
                .pointerInput(o.id) {
                    detectTapGestures(onDoubleTap = { state.ink.obj(o.id)?.let(onOpen) }) { at ->
                        // Ketukan di luar bingkai melepas pilihan.
                        val now = state.ink.obj(o.id)
                        if (now == null || gripAt((at - Offset(size.width / 2f, size.height / 2f)) / density, now, page.box(now, density)) == null) selection.clear()
                    }
                }
                .pointerInput(o.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val from = state.ink.obj(o.id) ?: return@awaitEachGesture
                        val start = page.box(from, density)
                        val before = state.snapshot()
                        val center = Offset(size.width / 2f, size.height / 2f)
                        var v = (down.position - center) / density
                        val v0 = v
                        val grip = gripAt(v0, from, start) ?: return@awaitEachGesture
                        var moved = false
                        var pinch = 1f
                        var spin = 0f
                        var last = from
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2 && grip == Grip.MOVE) {
                                val (a, b) = pressed
                                val was = b.previousPosition - a.previousPosition
                                val now = b.position - a.position
                                pinch *= (now.getDistance() / was.getDistance().coerceAtLeast(1f))
                                spin += ((atan2(now.y, now.x) - atan2(was.y, was.x)) * 180 / PI).toFloat().let { if (it > 180) it - 360 else if (it < -180) it + 360 else it }
                                selection.settle()
                                last = scaled(from, start, pinch, page, density).copy(rotation = upright(from.rotation + spin))
                                selection.hint = hintOf(last)
                                state.previewInk(state.ink.put(last))
                                moved = true
                            } else {
                                val ch = pressed.firstOrNull { it.id == down.id } ?: pressed[0]
                                v += ch.positionChange() / density
                                val by = v - v0
                                if (!moved && by.getDistance() < 6f) continue
                                moved = true
                                if (pinch == 1f && spin == 0f) when (grip) {
                                    Grip.MOVE -> if (from.inline) {
                                        selection.lift = by
                                        selection.finger = (start.cy + v0.y + by.y) * density - page.scroll.value
                                        val to = page.dropAt((start.cy + (selection.lift?.y ?: by.y) + v0.y) * density)
                                        val now = if (to == from.para || to == from.para - 1 && to == InkItem.HEADER) from.para else to
                                        if (selection.target != now) { if (selection.target != null) haptics.tick(); selection.target = now }
                                    } else { last = floated(from, start, by, page, density, state); state.previewInk(state.ink.put(last)) }
                                    Grip.TURN -> {
                                        val turn = ((atan2(v.y, v.x) - atan2(v0.y, v0.x)) * 180 / PI).toFloat()
                                        last = from.copy(rotation = upright(from.rotation + turn))
                                        selection.hint = hintOf(last, turning = true)
                                        state.previewInk(state.ink.put(last))
                                    }
                                    else -> {
                                        val next = resized(from, start, grip, v0, by, page, density)
                                        if (next.size != last.size && InkObject.PRESETS.any { it.first == next.size }) haptics.tick()
                                        last = next
                                        selection.hint = hintOf(last)
                                        state.previewInk(state.ink.put(last))
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                        val lift = selection.lift
                        if (lift != null) {
                            // Dilepas di kiri, tengah, atau kanan kolom: ratanya ikut.
                            val x = (start.cx + lift.x - page.bodyLeft / density) / (page.bodyWidth / density)
                            val align = if (from.size > 0.86f || abs(lift.x) < 24f) from.align else if (x < 0.36f) TextAlign.START else if (x > 0.64f) TextAlign.END else TextAlign.CENTER
                            last = from.copy(para = selection.target ?: from.para, align = align)
                            state.previewInk(state.ink.put(last))
                        }
                        selection.settle()
                        if (moved) state.commit(before, state.rich, state.ink, null)
                    }
                }
        )
        if (selection.hint.isNotEmpty()) Text(
            selection.hint, fontSize = Nt.size.small, color = c.onAccent,
            modifier = Modifier.align(Alignment.Center).clip(Nt.shape.small).background(c.accentFill).padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

private fun DrawScope.handle(c: NotaraColors, at: Offset, round: Boolean) {
    val r = 6.5f * density
    if (round) { drawCircle(c.onTint, r, at); drawCircle(c.accent, r, at, style = Stroke(1.8f * density)) }
    else {
        val o = at - Offset(r, r)
        drawRoundRect(c.onTint, o, Size(r * 2, r * 2), CornerRadius(3 * density))
        drawRoundRect(c.accent, o, Size(r * 2, r * 2), CornerRadius(3 * density), style = Stroke(1.8f * density))
    }
}

private fun hintOf(o: InkObject, turning: Boolean = false): String {
    if (turning) return "${(o.rotation.roundToInt() % 360 + 360) % 360}°"
    return if (o.inline) "${(o.size * 100).roundToInt()}%" else "${o.size.roundToInt()}"
}

/** Putaran yang nyaris tegak dirapikan jadi tegak. */
private fun upright(angle: Float): Float {
    val a = (angle % 360 + 360) % 360
    return (listOf(0f, 90f, 180f, 270f, 360f).firstOrNull { abs(a - it) < 4f } ?: a) % 360
}

private fun local(v: Offset, angle: Float): Offset {
    val a = angle * PI / 180
    return Offset((v.x * cos(a) + v.y * sin(a)).toFloat(), (-v.x * sin(a) + v.y * cos(a)).toFloat())
}

private fun gripAt(v: Offset, o: InkObject, b: ObjectBox): Grip? {
    val p = local(v, o.rotation)
    val w = b.w / 2
    val h = b.h / 2
    // Benda kecil: daerah pegangannya mengecil supaya badannya tetap bisa digeser.
    val reach = minOf(24f, maxOf(14f, minOf(w, h) * 0.8f))
    return when {
        hypot(p.x, p.y + h + 26f) < 26f -> Grip.TURN
        abs(abs(p.x) - w) < reach && abs(abs(p.y) - h) < reach -> Grip.CORNER
        o.free && abs(abs(p.x) - w) < 20f && abs(p.y) < h -> Grip.EDGE_X
        o.free && abs(p.y - h) < 20f && abs(p.x) < w -> Grip.EDGE_Y
        abs(p.x) <= w + 6f && abs(p.y) <= h + 6f -> Grip.MOVE
        else -> null
    }
}

private fun share(px: Float, column: Float): Float {
    val s = (px / column).coerceIn(InkObject.MIN_SHARE, 1f)
    return InkObject.PRESETS.firstOrNull { abs(it.first - s) < 0.018f }?.first ?: s
}

private fun scaled(from: InkObject, box: ObjectBox, k: Float, page: PageGeometry, density: Float): InkObject {
    val column = page.bodyWidth / density
    return if (from.inline) from.copy(size = share(column * from.size * k, column))
    else from.copy(size = (from.size * k).coerceIn(InkObject.MIN_FLOAT, page.width / density * 1.5f))
}

private fun resized(from: InkObject, box: ObjectBox, grip: Grip, v0: Offset, by: Offset, page: PageGeometry, density: Float): InkObject {
    val column = page.bodyWidth / density
    val p = local(v0, from.rotation)
    val d = local(by, from.rotation)
    val sx = if (p.x < 0) -1f else 1f
    val sy = if (p.y < 0) -1f else 1f
    // Gambar di tengah tumbuh ke dua sisi, jadi tepinya tetap berada di bawah jari.
    val grow = if (from.inline && from.align == TextAlign.CENTER) 2f else 1f
    var w = box.w
    var h = box.h
    when {
        grip == Grip.EDGE_X -> w += d.x * sx * grow
        grip == Grip.EDGE_Y -> h += d.y
        from.free -> { w += d.x * sx * grow; h += d.y * sy }
        else -> {
            val k = 1 + (d.x * sx * grow * w + d.y * sy * h) / (w * w + h * h)
            w *= k; h *= k
        }
    }
    w = w.coerceAtLeast(24f)
    h = h.coerceAtLeast(24f)
    if (from.inline) {
        // Lebar yang tersimpan dihitung sebelum dikecilkan karena putaran.
        val shrink = box.w / (column * from.size.coerceIn(InkObject.MIN_SHARE, 1f))
        return from.copy(size = share(w / shrink, column), aspect = if (from.free) (w / h).coerceIn(0.1f, 10f) else from.aspect)
    }
    val unit = box.w / from.size
    w = w.coerceIn(InkObject.MIN_FLOAT * unit, page.width / density * 1.5f)
    val aspect = if (from.free) (w / h).coerceIn(0.1f, 10f) else from.aspect
    // Sudut seberangnya tetap di tempat.
    val dw = (w - box.w) / 2 * sx
    val dh = (w / aspect - box.h) / 2 * sy
    val a = from.rotation * PI / 180
    val mx = (dw * cos(a) - dh * sin(a)).toFloat()
    val my = (dw * sin(a) + dh * cos(a)).toFloat()
    return from.copy(size = w / unit, aspect = aspect, x = from.x + mx / unit, y = from.y + my / unit)
}

/** Pindahkan benda melayang sejauh [by] dp; tambatannya ikut baris terdekat. */
private fun floated(from: InkObject, box: ObjectBox, by: Offset, page: PageGeometry, density: Float, state: NoteEditorState): InkObject {
    val wide = page.width / density
    val cx = (box.cx + by.x).coerceIn(0f, wide)
    val cy = (box.cy + by.y).coerceAtLeast(box.h * 0.2f)
    val para = page.paraAt(cy * density)
    return from.copy(x = cx, y = cy - page.frame(density).topOf(para), size = box.w, para = para, page = wide.roundToInt())
}

/** Ubah letak terhadap tulisan tanpa mengubah tempatnya di layar. */
fun InkObject.placed(place: ObjectPlace, page: PageGeometry, density: Float): InkObject {
    if (place == this.place) return this
    val b = page.box(this, density)
    if (place == ObjectPlace.INLINE) return copy(place = place, para = page.dropAt((b.cy - b.h / 2) * density), size = share(b.w, page.bodyWidth / density), x = 0f, y = 0f, page = 0)
    if (!inline) return copy(place = place)
    // Ruangnya di antara paragraf hilang, jadi gambar ditaruh menindih baris di atasnya.
    val para = this.para.coerceAtLeast(0)
    return copy(place = place, para = para, x = b.cx, y = b.h / 2 + 8f, size = b.w, page = (page.width / density).roundToInt())
}
