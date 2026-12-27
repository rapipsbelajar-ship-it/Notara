package com.notara.app.ui.aurora

import com.notara.app.ui.kit.softRadial
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.notara.app.data.Money
import com.notara.app.data.RollMath
import com.notara.app.ui.Motion
import com.notara.app.ui.reduceMotion
import com.notara.app.ui.trueMinus
import kotlin.math.floor

private const val ROLL_MS = 1150

/**
 * Nominal besar yang angkanya bergulir ke tempatnya. "Rp" lebih kecil, seperti lambang mata uang di papan harga.
 * Mengecil sendiri supaya nominal panjang tetap satu baris. Selalu berhenti tepat di [amount].
 */
@Composable
fun RollingAmount(amount: Long, style: TextStyle, size: TextUnit, color: Color, modifier: Modifier = Modifier, soft: Color = color) {
    val text = remember(amount) { Money.format(amount).trueMinus() }
    val head = remember(text) { text.takeWhile { !it.isDigit() } }
    val body = remember(text) { text.drop(head.length) }
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = text }) {
        val room = constraints.maxWidth.toFloat()
        val face = remember(style, size, head, body.length, room, density) {
            fun face(s: TextUnit) = Face(
                digits = List(10) { measurer.measure("$it", style.copy(fontSize = s)) }, dot = measurer.measure(".", style.copy(fontSize = s)),
                head = measurer.measure(head, style.copy(fontSize = s * 0.56f)), gap = with(density) { s.toPx() } * 0.10f
            )
            val full = face(size)
            val wide = full.width(body)
            if (wide <= room || wide <= 0f) full else face(size * (room / wide * 0.985f).coerceAtLeast(0.4f))
        }
        val still = !Motion.infinite || reduceMotion()
        val digits = remember(body) { body.filter { it.isDigit() }.map { it - '0' } }
        // Gerak berikutnya berangkat dari angka yang sedang tampil, bukan dari angka tujuan yang lama.
        var shown by remember { mutableStateOf<List<Float>>(if (still) digits.map { it.toFloat() } else emptyList()) }
        var wheels by remember { mutableStateOf(RollMath.wheels(shown, digits, up = true, first = shown.isEmpty())) }
        var last by remember { mutableStateOf(amount) }
        val time = remember { Animatable(if (still) 1f else 0f) }
        // Nominal baru sudah disusun tetapi jamnya belum diulang: tahan di awal, supaya angka tujuan tidak berkedip dulu.
        var armed by remember { mutableStateOf(false) }
        if (last != amount) {
            armed = !still
            shown = wheels.map { it.at(time.value) }
            wheels = RollMath.wheels(shown, digits, up = amount > last, first = false)
            last = amount
        }
        LaunchedEffect(amount) {
            if (still) { time.snapTo(1f); return@LaunchedEffect }
            time.snapTo(0f)
            armed = false
            time.animateTo(1f, tween(ROLL_MS, easing = LinearEasing))
        }
        val height = face.height
        val spill = with(density) { size.toPx() }
        Spacer(
            Modifier.width(with(density) { face.width(body).toDp() }).height(with(density) { height.toDp() }).drawBehind {
                val p = if (armed) 0f else time.value
                drawText(face.head, soft, Offset(0f, face.headTop))
                var x = face.head.size.width + face.gap
                var k = 0
                val done = p >= 1f
                clipRect(left = -spill, right = this.size.width + spill) {
                    body.forEach { ch ->
                        if (!ch.isDigit()) { drawText(face.dot, color, Offset(x, 0f)); x += face.dot.size.width; return@forEach }
                        val wheel = wheels.getOrNull(k)
                        val want = digits[k]
                        k++
                        val at = if (done || wheel == null) want.toFloat() else wheel.at(p)
                        val low = floor(at).toInt()
                        val part = at - low
                        fun glyph(d: Int, dy: Float, a: Float) {
                            val g = face.digits[d]
                            drawText(g, color, Offset(x + (face.cell - g.size.width) / 2f, dy), alpha = a)
                        }
                        if (part < 0.002f) glyph(low % 10, 0f, 1f)
                        else {
                            glyph(low % 10, -part * height, 1f - part * 0.75f)
                            glyph((low + 1) % 10, (1f - part) * height, 0.25f + part * 0.75f)
                        }
                        x += face.cell
                    }
                }
            }
        )
    }
}

/** Ukuran semua huruf nominal pada satu ukuran tulisan. */
private class Face(val digits: List<TextLayoutResult>, val dot: TextLayoutResult, val head: TextLayoutResult, val gap: Float) {
    /** Lebar tiap angka sama, jadi titiknya tidak bergeser selama bergulir. */
    val cell = digits.maxOf { it.size.width }.toFloat()
    val height = digits[0].size.height.toFloat()
    /** "Rp" berdiri di garis yang sama dengan angkanya. */
    val headTop = digits[0].firstBaseline - head.firstBaseline
    fun width(body: String) = head.size.width + gap + body.sumOf { (if (it.isDigit()) cell else dot.size.width.toFloat()).toDouble() }.toFloat()
}

/**
 * Nominal yang bisa disembunyikan. Saat disembunyikan angkanya mengabur lalu hilang; setelah itu yang tergambar hanya
 * bayangan kabur yang selalu sama, berapa pun nominalnya. Angka aslinya tidak disusun sama sekali.
 */
@Composable
fun VeiledAmount(amount: Long, hidden: Boolean, style: TextStyle, size: TextUnit, color: Color, soft: Color, modifier: Modifier = Modifier, veilColor: Color = color) {
    val veil by animateFloatAsState(if (hidden) 1f else 0f, tween(if (!Motion.infinite) 0 else 420), label = "tirai")
    val density = LocalDensity.current
    val line = with(density) { size.toDp() * 1.2f }
    Box(modifier.heightIn(min = line), contentAlignment = Alignment.CenterStart) {
        if (veil > 0f) Spacer(
            Modifier.width(line * 4.6f).height(line).graphicsLayer { alpha = veil }.clearAndSetSemantics { contentDescription = "Saldo disembunyikan" }.drawBehind {
                // Seperti tujuh angka yang dilihat dari balik kaca buram.
                val h = this.size.height
                val step = this.size.width / 7.6f
                for (i in 0 until 7) {
                    val at = Offset(step * (0.8f + i), h * (0.5f + 0.03f * ((i * 3) % 4 - 1.5f)))
                    val r = h * (0.44f + 0.05f * ((i * 5) % 3))
                    scale(0.74f, 1f, at) { drawCircle(softRadial(0f to veilColor.copy(alpha = 0.40f), 0.35f to veilColor.copy(alpha = 0.31f), 0.7f to veilColor.copy(alpha = 0.11f), 1f to veilColor.copy(alpha = 0f), center = at, radius = r), r, at) }
                }
            }
        )
        if (veil < 1f) RollingAmount(
            amount, style, size, color, soft = soft,
            modifier = Modifier.graphicsLayer {
                alpha = (1f - veil) * (1f - veil)
                val blur = veil * 26.dp.toPx()
                renderEffect = if (Build.VERSION.SDK_INT >= 31 && blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
            }.then(if (hidden) Modifier.clearAndSetSemantics { } else Modifier)
        )
    }
}
