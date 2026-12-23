package com.notara.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.notara.app.data.Crop
import com.notara.app.data.InkObject
import com.notara.app.data.NoteAttachment
import com.notara.app.media.AttachmentStore
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private class Ratio(val label: String, val value: Float?)

/** Potong gambar: yang disimpan hanya bagian mana yang tampil, jadi gambar aslinya selalu bisa dikembalikan. */
@Composable
fun CropDialog(o: InkObject, photo: NoteAttachment, onDismiss: () -> Unit, onDone: (Crop) -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(AttachmentStore.cached(photo.fileName, 1600), photo.fileName) {
        value = value ?: withContext(Dispatchers.IO) { AttachmentStore.loadBitmap(context, photo.fileName, 1600) }
    }
    val c = Nt.colors
    var crop by remember { mutableStateOf(o.crop) }
    var ratio by remember { mutableStateOf<Float?>(null) }
    val ratios = remember { listOf(Ratio("Bebas", null), Ratio("Asli", o.native), Ratio("1:1", 1f), Ratio("4:3", 4f / 3), Ratio("3:4", 3f / 4), Ratio("16:9", 16f / 9)) }

    /** Potongan terbesar berbentuk [r] di sekitar tengah potongan sekarang. */
    fun shaped(r: Float): Crop {
        val k = r / o.native
        var w = crop.width
        var h = w / k
        if (h > 1f || h > crop.height * 1.6f) { h = minOf(1f, crop.height); w = h * k }
        if (w > 1f) { w = 1f; h = w / k }
        val x = ((crop.left + crop.right) / 2 - w / 2).coerceIn(0f, 1f - w)
        val y = ((crop.top + crop.bottom) / 2 - h / 2).coerceIn(0f, 1f - h)
        return Crop(x, y, x + w, y + h)
    }

    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF10120F)).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                DarkButton("Batal", onDismiss)
                Text("Potong gambar", fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = Color.White)
                DarkButton("Selesai", bold = true) { onDone(crop) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(22.dp), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier.fillMaxSize().semantics { contentDescription = "Bingkai potong, tarik sudutnya" }.pointerInput(ratio) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val f = frame(Size(size.width.toFloat(), size.height.toFloat()), o.native)
                            val p = Offset((down.position.x - f.left) / f.width, (down.position.y - f.top) / f.height)
                            val rx = 34.dp.toPx() / f.width
                            val ry = 34.dp.toPx() / f.height
                            val left = abs(p.x - crop.left) < rx && abs(p.x - crop.left) <= abs(p.x - crop.right)
                            val right = !left && abs(p.x - crop.right) < rx
                            val top = abs(p.y - crop.top) < ry && abs(p.y - crop.top) <= abs(p.y - crop.bottom)
                            val bottom = !top && abs(p.y - crop.bottom) < ry
                            while (true) {
                                val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val d = Offset(ch.positionChange().x / f.width, ch.positionChange().y / f.height)
                                ch.consume()
                                crop = moved(crop, d, left, top, right, bottom, ratio?.let { it / o.native })
                            }
                        }
                    }
                ) {
                    val b = bitmap ?: return@Canvas
                    val f = frame(size, o.native)
                    drawImage(b, dstOffset = IntOffset(f.left.roundToInt(), f.top.roundToInt()), dstSize = IntSize(f.width.roundToInt(), f.height.roundToInt()), filterQuality = FilterQuality.Medium)
                    val r = Rect(f.left + crop.left * f.width, f.top + crop.top * f.height, f.left + crop.right * f.width, f.top + crop.bottom * f.height)
                    val shade = Color.Black.copy(alpha = 0.62f)
                    drawRect(shade, f.topLeft, Size(f.width, r.top - f.top))
                    drawRect(shade, Offset(f.left, r.bottom), Size(f.width, f.bottom - r.bottom))
                    drawRect(shade, Offset(f.left, r.top), Size(r.left - f.left, r.height))
                    drawRect(shade, Offset(r.right, r.top), Size(f.right - r.right, r.height))
                    for (i in 1..2) {
                        val line = Color.White.copy(alpha = 0.35f)
                        drawLine(line, Offset(r.left + r.width * i / 3, r.top), Offset(r.left + r.width * i / 3, r.bottom), density)
                        drawLine(line, Offset(r.left, r.top + r.height * i / 3), Offset(r.right, r.top + r.height * i / 3), density)
                    }
                    drawRect(Color.White, r.topLeft, r.size, style = Stroke(1.4f * density))
                    val arm = minOf(20 * density, r.width / 3, r.height / 3)
                    for ((x, dx) in listOf(r.left to 1f, r.right to -1f)) for ((y, dy) in listOf(r.top to 1f, r.bottom to -1f)) {
                        drawLine(Color.White, Offset(x - dx * 1.5f * density, y), Offset(x + dx * arm, y), 4 * density)
                        drawLine(Color.White, Offset(x, y - dy * 1.5f * density), Offset(x, y + dy * arm), 4 * density)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                ratios.forEach { r ->
                    val on = ratio == r.value
                    Text(
                        r.label, fontSize = Nt.size.small, color = if (on) Color(0xFF10120F) else Color.White,
                        modifier = Modifier.clip(CircleShape).background(if (on) Color(0xFFECE9DF) else Color.White.copy(alpha = 0.14f))
                            .bounceClick { ratio = r.value; r.value?.let { crop = shaped(it) } }.padding(horizontal = 15.dp, vertical = 11.dp)
                    )
                }
                Text(
                    "Utuhkan", fontSize = Nt.size.small, color = c.accent.takeIf { c.dark } ?: Color(0xFF9CC2A0),
                    modifier = Modifier.clip(CircleShape).bounceClick { ratio = null; crop = Crop.FULL }.padding(horizontal = 15.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@Composable
private fun DarkButton(text: String, onClick: () -> Unit) = DarkButton(text, false, onClick)

@Composable
private fun DarkButton(text: String, bold: Boolean, onClick: () -> Unit) = Text(
    text, fontSize = Nt.size.body, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, color = if (bold) Color(0xFF9CC2A0) else Color.White,
    modifier = Modifier.clip(Nt.shape.small).bounceClick(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp)
)

private fun frame(size: Size, native: Float): Rect {
    val w = minOf(size.width, size.height * native)
    val h = w / native
    return Rect(Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h))
}

/** [k] = lebar/tinggi potongan dalam satuan 0..1 bila bentuknya dikunci. */
private fun moved(c: Crop, d: Offset, left: Boolean, top: Boolean, right: Boolean, bottom: Boolean, k: Float?): Crop {
    val m = Crop.MIN
    if (!left && !top && !right && !bottom) {
        val x = d.x.coerceIn(-c.left, 1f - c.right)
        val y = d.y.coerceIn(-c.top, 1f - c.bottom)
        return Crop(c.left + x, c.top + y, c.right + x, c.bottom + y)
    }
    var l = if (left) (c.left + d.x).coerceIn(0f, c.right - m) else c.left
    var r = if (right) (c.right + d.x).coerceIn(c.left + m, 1f) else c.right
    var t = if (top) (c.top + d.y).coerceIn(0f, c.bottom - m) else c.top
    var b = if (bottom) (c.bottom + d.y).coerceIn(c.top + m, 1f) else c.bottom
    if (k != null) {
        // Sisi seberang tetap; ukuran mengikuti sisi yang ditarik.
        var w = if (left || right) r - l else (b - t) * k
        w = minOf(w, if (left) r else 1f - l, (if (top) b else 1f - t) * k).coerceAtLeast(maxOf(m, m * k))
        val h = w / k
        if (left) l = r - w else r = l + w
        if (top) t = b - h else b = t + h
        if (l < 0f || t < 0f || r > 1.0001f || b > 1.0001f) return c
    }
    return Crop(l, t, r.coerceAtMost(1f), b.coerceAtMost(1f))
}
