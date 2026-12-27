package com.notara.app.ui.scene

import com.notara.app.ui.kit.softRadial
import com.notara.app.ui.kit.softLinear
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.LocalCovered
import com.notara.app.ui.loopsOn
import com.notara.app.ui.rememberFrameClock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * v3.1: pemandangan di halaman Jurnal. Langit, bukit, dan tanaman digambar sekali ke gambar siap pakai di latar
 * belakang; sesudahnya tiap gerakan hanya menggeser gambar itu dan menambah titik hujan atau kelopak. Geraknya paling
 * banyak 30 kali per detik, dan berhenti saat tergulir keluar layar, tertutup halaman lain, saat Notara di latar, atau bila animasi HP dimatikan.
 */
@Composable
fun MoodScene(mood: Int, hour: Int, modifier: Modifier = Modifier, /** Warna langit di balik sapaan, supaya tintanya bisa menyesuaikan. */ onSky: (Int) -> Unit = {}) {
    val paper = Nt.colors.groupedBackground.toArgb()
    val dark = Nt.colors.dark
    val glow = Nt.colors.glow
    val density = LocalDensity.current.density
    var size by remember { mutableStateOf(IntSize.Zero) }
    var visible by remember { mutableStateOf(true) }
    var picture by remember { mutableStateOf<ScenePicture?>(null) }
    val part = Hour.of(hour)
    LaunchedEffect(mood, part, size, paper, dark, density) {
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        val next = withContext(Dispatchers.Default) { ScenePicture(LandscapeArt.build(mood, part, size.width / density, size.height / density, paper, dark), min(density, MAX_SCALE)) }
        picture = next
        onSky(next.scene.behindText)
    }
    val loops = loopsOn()
    val covered = LocalCovered.current
    val clock = rememberFrameClock(loops && visible && !covered)
    val watch = if (!loops) Modifier else Modifier.onGloballyPositioned { val b = it.boundsInWindow(); visible = b.width > 0f && b.height > 0f }
    Box(modifier.onSizeChanged { size = it }.then(watch)) {
        Crossfade(picture, animationSpec = tween(1100, easing = Nt.motion.ease), label = "suasana") { p ->
            val time = { if (loops) clock.longValue / 1000f else STILL_AT }
            if (p != null && glow == null) Canvas(Modifier.fillMaxSize().graphicsLayer()) { drawScene(p, time(), paper) }
            // v3.3: di gaya Cahaya tidak ada kertas yang rata di belakangnya, jadi tepinya dibuat tembus dan langitnya ikut berwarna.
            if (p != null && glow != null) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                val whole = Rect(Offset.Zero, this.size)
                drawContext.canvas.saveLayer(whole, Paint())
                drawScene(p, time(), null)
                // Warnanya digelapkan dulu supaya langit malamnya tetap malam.
                val high = lerp(glow.high, Color(paper), 0.42f)
                val low = lerp(glow.low, Color(paper), 0.55f)
                drawRect(softLinear(0f to high.copy(alpha = 0.62f), 0.32f to low.copy(alpha = 0.40f), 0.72f to high.copy(alpha = 0.30f), 1f to high.copy(alpha = 0.34f), start = whole.topLeft, end = whole.bottomLeft), blendMode = BlendMode.SrcAtop)
                drawRect(softLinear(0f to Color.Transparent, 0.17f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent, start = whole.topLeft, end = whole.bottomLeft), blendMode = BlendMode.DstIn)
                drawContext.canvas.restore()
            }
        }
    }
}

/** Kepadatan gambar tertinggi: di layar yang lebih rapat bedanya tidak terlihat, tetapi memorinya jauh lebih hemat. */
private const val MAX_SCALE = 2.25f

/** Detik yang dipakai saat gambarnya diam. */
private const val STILL_AT = 5f
private const val SWAYS = 3

/** Pemandangan yang bagian diamnya sudah jadi gambar. */
internal class ScenePicture(val scene: Landscape, private val scale: Float) {
    /** Tanaman menempati bagian bawah saja, mulai dari sini. */
    val plantTop = scene.height * 0.44f
    private val frontTop = scene.height * 0.76f
    val sky = paint(0f, scene.height) { scene.sky.forEach { piece(it) } }
    val land = paint(0f, scene.height) { scene.land.forEach { piece(it) } }
    val plants = List(SWAYS) { k ->
        paint(plantTop, scene.height) {
            scene.plants.forEachIndexed { i, p -> if (i % SWAYS == k) translate(p.x, p.y) { p.shapes.forEach { piece(it) } } }
        }
    }
    val front = paint(frontTop, scene.height) { scene.front.forEach { piece(it) } }
    val frontAt = frontTop

    private fun paint(top: Float, bottom: Float, draw: DrawScope.() -> Unit): ImageBitmap {
        val w = ceil(scene.width * scale).toInt().coerceAtLeast(1)
        val h = ceil((bottom - top) * scale).toInt().coerceAtLeast(1)
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat())) {
            withTransform({ scale(scale, scale, Offset.Zero); translate(0f, -top) }) { draw() }
        }
        return image
    }
}

internal fun Outline.path(): Path = (native as? Path) ?: Path().also { p ->
    var i = 0
    fun n() = pts[i++]
    for (op in ops) when (op) {
        'M' -> p.moveTo(n(), n())
        'L' -> p.lineTo(n(), n())
        'Q' -> p.quadraticBezierTo(n(), n(), n(), n())
        'C' -> p.cubicTo(n(), n(), n(), n(), n(), n())
        else -> p.close()
    }
    native = p
}

private fun Ink.brush(): Brush = when (this) {
    is Ink.Flat -> androidx.compose.ui.graphics.SolidColor(Color(color))
    is Ink.Down -> Brush.verticalGradient(listOf(Color(top), Color(bottom)), from, to)
    is Ink.Glow -> softRadial(0f to Color(color), 0.25f to Color(fade(color, 0.64f)), 0.5f to Color(fade(color, 0.30f)), 0.75f to Color(fade(color, 0.08f)), 1f to Color(fade(color, 0f)), center = Offset(x, y), radius = r)
}

private fun DrawScope.piece(p: Piece) {
    if (p.stroke > 0f) drawPath(p.outline.path(), p.ink.brush(), style = Stroke(p.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    else drawPath(p.outline.path(), p.ink.brush())
}

/** Gambar seluruh pemandangan pada detik ke-[t]. */
internal fun DrawScope.drawScene(p: ScenePicture, t: Float, paper: Int?) {
    val s = p.scene
    val k = size.width / s.width
    fun DrawScope.image(image: ImageBitmap, top: Float) = drawImage(
        image, dstOffset = IntOffset(0, (top * k).roundToInt()), dstSize = IntSize(size.width.roundToInt(), (image.height * size.width / image.width).roundToInt()), filterQuality = FilterQuality.Medium
    )
    image(p.sky, 0f)
    scale(k, k, Offset.Zero) { s.clouds.forEach { drift(it, t) } }
    image(p.land, 0f)
    scale(k, k, Offset.Zero) { s.mist.forEach { drift(it, t) } }
    // Tepi atas melebur ke kertas.
    if (paper != null) drawRect(Brush.verticalGradient(listOf(Color(paper), Color(fade(paper, 0f))), 0f, size.height * 0.16f), size = Size(size.width, size.height * 0.16f))
    // Angin: gambar tanaman dimiringkan dari pangkalnya, makin tinggi makin jauh bergeser.
    p.plants.forEachIndexed { i, image ->
        val wind = (sin(t * (0.62f + 0.11f * i) + i * 2.1f) * 0.7f + sin(t * (1.45f + 0.2f * i) + i) * 0.3f) * 0.022f
        val base = size.height * 0.87f
        withTransform({ transform(Matrix().apply { values[Matrix.SkewX] = -wind; values[Matrix.TranslateX] = wind * base }) }) { image(image, p.plantTop) }
    }
    image(p.front, p.frontAt)
    scale(k, k, Offset.Zero) { s.motes.forEach { mote(it, s, t) } }
    if (paper != null) drawRect(Brush.verticalGradient(listOf(Color(fade(paper, 0f)), Color(paper)), size.height * 0.86f, size.height), Offset(0f, size.height * 0.86f), Size(size.width, size.height * 0.14f + 1f))
}

private fun DrawScope.drift(d: Drift, t: Float) {
    val x = (d.x + d.speed * t) % d.span - d.width
    if (x > size.width) return
    translate(x, d.y) {
        val ink = d.shape.ink
        if (ink is Ink.Glow) scale(1f, ink.y / ink.r, Offset.Zero) { drawCircle(Ink.Glow(ink.r, ink.r, ink.r, ink.color).brush(), ink.r, Offset(ink.r, ink.r)) }
        else piece(d.shape)
    }
}

private val leafMote = Outline().leaf(-0.5f, 0f, 1f, 0.52f, 0f)
private val upperWing = Outline().leaf(0f, 0f, 1f, 0.80f, -0.75f, 0.6f, 1f)
private val lowerWing = Outline().leaf(0f, 0f, 0.72f, 0.58f, 0.60f, 0.6f, 1f)

private fun DrawScope.mote(m: Mote, s: Landscape, t: Float) {
    val tau = 2 * PI.toFloat()
    val c = Color(m.color)
    when (m.kind) {
        Mote.Kind.RAIN -> {
            val y = (m.y + t * m.speed) % 1f * s.height
            val x = m.x * s.width * 1.1f - y * 0.10f
            drawLine(c, Offset(x, y), Offset(x - m.size * 0.12f, y + m.size), 0.9f, StrokeCap.Round)
        }
        Mote.Kind.LEAF, Mote.Kind.PETAL -> {
            val f = (m.y + t * m.speed) % 1f
            // Muncul dan hilang pelan di kedua ujung perjalanannya.
            val seen = min(1f, min(f, 1f - f) * 7f)
            val x = (m.x + sin(t * 0.5f + m.phase * tau) * m.sway + f * 0.10f) % 1f * s.width
            val y = (0.12f + f * 0.74f) * s.height
            val flat = 0.45f + 0.55f * abs(sin(t * 0.8f + m.phase * tau))
            withTransform({ translate(x, y); rotate(sin(t * 0.7f + m.phase * tau) * 60f + m.phase * 180f, Offset.Zero); scale(m.size, m.size * flat, Offset.Zero) }) { drawPath(leafMote.path(), c.copy(alpha = c.alpha * seen)) }
        }
        Mote.Kind.FIREFLY -> {
            val glow = (0.35f + 0.65f * (0.5f + 0.5f * sin(t * m.speed + m.phase * tau))).let { it * it }
            val at = Offset((m.x + sin(t * 0.31f * m.speed + m.phase * tau) * m.sway) * s.width, (m.y + sin(t * 0.23f + m.phase * 9f) * m.sway * 0.6f) * s.height)
            drawCircle(Ink.Glow(at.x, at.y, m.size * 5f, fade(m.color, 0.6f * glow)).brush(), m.size * 5f, at)
            drawCircle(c.copy(alpha = 0.3f + 0.7f * glow), m.size * 0.5f, at)
        }
        Mote.Kind.BUTTERFLY -> {
            // Terbang sebentar, lalu hinggap: kepaknya tidak terus-menerus.
            val busy = 0.5f + 0.5f * sin(t * 0.23f * m.speed + m.phase * tau)
            val flap = 0.55f + 0.42f * sin(t * (2.4f + 7f * busy))
            val x = (m.x + sin(t * 0.17f * m.speed + m.phase * tau) * m.sway + sin(t * 0.41f) * m.sway * 0.4f) * s.width
            val y = (m.y + sin(t * 0.29f * m.speed + m.phase * 5f) * m.sway * 0.8f) * s.height
            withTransform({ translate(x, y); rotate(-18f + 8f * sin(t * 0.4f + m.phase), Offset.Zero) }) {
                for (side in floatArrayOf(-1f, 1f)) withTransform({ scale(side * m.size * flap, m.size, Offset.Zero) }) {
                    drawPath(upperWing.path(), c); drawPath(lowerWing.path(), Color(mix(m.color, 0xFF7A4A2A.toInt(), 0.18f)))
                }
                drawOval(Color(mix(m.color, 0xFF3A2C22.toInt(), 0.8f)), Offset(-m.size * 0.06f, -m.size * 0.42f), Size(m.size * 0.12f, m.size * 0.86f))
            }
        }
    }
}
