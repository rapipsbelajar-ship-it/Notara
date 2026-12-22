package com.notara.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v2.5: gambar tanaman Jaga diri versi baru. Semua digambar sendiri dengan Canvas
 * (desain asli Notara, tanpa aset luar): daun bergradasi dengan tulang daun, batang
 * meruncing yang melengkung tertiup angin, bunga berlapis yang mekar perlahan, pot
 * keramik berkilau per jenis, dan pemandangan langit yang mengikuti jam (pagi, siang,
 * senja, malam berbintang).
 */
internal class PlantLook(
    val leaf: Color,
    val leafDark: Color,
    val leafLight: Color,
    val petal: Color,
    val petalDark: Color,
    val center: Color,
    val potLight: Color,
    val pot: Color,
    val potDark: Color,
    val potBand: Color,
    val form: Int
)

internal val PlantLooks = listOf(
    // Daun Hati: tanaman rambat berdaun hati, bunga bintang merah muda bergerombol.
    PlantLook(Color(0xFF43C46F), Color(0xFF1F7A45), Color(0xFF9BE8A8), Color(0xFFFF8FB8), Color(0xFFE0457E), Color(0xFFB0124F),
        Color(0xFFF0A27C), Color(0xFFD7724A), Color(0xFF9E4A2B), Color(0xFFF6C3A3), 0),
    // Kaktus Senja: kaktus berusuk dengan duri, bunga jingga senja.
    PlantLook(Color(0xFF5DBB8F), Color(0xFF2E7A5B), Color(0xFFA6E3C4), Color(0xFFFFA25A), Color(0xFFF0603A), Color(0xFFFFD45C),
        Color(0xFF7FD3D0), Color(0xFF3AA6A8), Color(0xFF1F6F74), Color(0xFFE9F7F2), 1),
    // Jeruk Mungil: pohon kecil berdaun mengkilap, bunga putih lalu buah jeruk.
    PlantLook(Color(0xFF3FAE4E), Color(0xFF1E6B2C), Color(0xFF9FDC8E), Color(0xFFFFFFFF), Color(0xFFE8E2D0), Color(0xFFFFC23A),
        Color(0xFFFBFBF7), Color(0xFFE4E6E9), Color(0xFFB1B7C0), Color(0xFF4D8FD6), 2),
    // Sakura Mini: batang bonsai berliuk, awan bunga merah muda.
    PlantLook(Color(0xFF82C27A), Color(0xFF4E8A47), Color(0xFFC6EBB5), Color(0xFFFFC6DA), Color(0xFFFF8DB2), Color(0xFFD9466F),
        Color(0xFFF7EEE4), Color(0xFFE6D6C3), Color(0xFFB59C82), Color(0xFFF3A9C2), 3),
    // Lavender: rumpun daun keperakan, bulir bunga ungu.
    PlantLook(Color(0xFF8FB89A), Color(0xFF5B8768), Color(0xFFCDE3D2), Color(0xFFA785F2), Color(0xFF6E4BD6), Color(0xFF4A2FA8),
        Color(0xFFD4C6F2), Color(0xFFB09BE3), Color(0xFF7863B8), Color(0xFFF2ECFF), 4),
    // Bunga Matahari: batang tegap, daun lebar, kepala bunga besar.
    PlantLook(Color(0xFF5BB84A), Color(0xFF2F7A2A), Color(0xFFB7E49A), Color(0xFFFFD02E), Color(0xFFF29A12), Color(0xFF6B3E1E),
        Color(0xFFFFE08A), Color(0xFFF2B53B), Color(0xFFB8791E), Color(0xFF3E7DBE), 5)
)

private val WiltLeaf = Color(0xFFB79D5C)
private val WiltPetal = Color(0xFFCDBBA0)

/** Keadaan satu gambar (dihitung di composable, dibaca saat menggambar). */
internal class PlantFrame(
    val look: PlantLook,
    val growth: Float,
    val stage: Int,
    val wilt: Float,
    /** Angin -1..1 (0 = diam). */
    val wind: Float,
    /** Fase 0..1 berulang (12 dtk) untuk kibasan daun, kelip, kelopak jatuh. */
    val phase: Float,
    /** Fase 0..1 berulang lambat (90 dtk) untuk awan. */
    val slow: Float,
    /** 0..1 kelopak membuka. */
    val bloom: Float,
    /** Goyang tambahan (derajat) saat diketuk. */
    val wobble: Float,
    /** 0..1 animasi disiram (1 = tidak ada). */
    val water: Float,
    /** 0..1 perayaan naik tahap (1 = tidak ada). */
    val celebrate: Float,
    val loops: Boolean,
    val scene: Boolean,
    val hour: Int
)

// ------------------------------------------------------------------ Geometri

private class Geo(val cx: Float, val ground: Float, val s: Float) {
    val potH = s * 0.235f
    val potTopW = s * 0.33f
    val potBotW = s * 0.24f
    val rimH = s * 0.058f
    val rimW = potTopW * 1.12f
    val potTop = ground - potH
    val soil = Offset(cx, potTop + rimH * 0.35f)
    val maxH = s * 0.6f
}

private fun bez(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val u = 1f - t
    return Offset(u * u * p0.x + 2 * u * t * p1.x + t * t * p2.x, u * u * p0.y + 2 * u * t * p1.y + t * t * p2.y)
}

private fun bezAngle(p0: Offset, p1: Offset, p2: Offset, t: Float): Float {
    val dx = 2 * (1 - t) * (p1.x - p0.x) + 2 * t * (p2.x - p1.x)
    val dy = 2 * (1 - t) * (p1.y - p0.y) + 2 * t * (p2.y - p1.y)
    return Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
}

/** Batang meruncing sepanjang kurva kuadrat, gelap di pangkal, lebih terang di ujung. */
private fun DrawScope.taperedStem(p0: Offset, p1: Offset, p2: Offset, w0: Float, w1: Float, from: Color, to: Color) {
    val n = 16
    var prev = p0
    for (i in 1..n) {
        val t = i / n.toFloat()
        val p = bez(p0, p1, p2, t)
        drawLine(lerp(from, to, t), prev, p, strokeWidth = w0 + (w1 - w0) * t, cap = StrokeCap.Round)
        prev = p
    }
    // Kilap tipis di sisi kiri batang.
    prev = p0
    for (i in 1..n) {
        val t = i / n.toFloat()
        val p = bez(p0, p1, p2, t)
        val off = (w0 + (w1 - w0) * t) * 0.22f
        drawLine(Color.White.copy(alpha = 0.16f), Offset(prev.x - off, prev.y), Offset(p.x - off, p.y), strokeWidth = (w0 + (w1 - w0) * t) * 0.22f, cap = StrokeCap.Round)
        prev = p
    }
}

// ---------------------------------------------------------------------- Simpanan bentuk

/**
 * v2.6: bentuk & gradasi yang dipakai ulang antar gambar. Dulu tiap daun dan kelopak membuat
 * Path dan gradasi baru di setiap gambar (ratusan per detik per tanaman). Bentuk disimpan
 * berukuran 1 lalu diperbesar saat digambar. Hanya dipakai dari thread utama.
 */
internal object PlantShapes {
    private const val MAX = 160
    private val paths = HashMap<Any, Path>()
    private val brushes = HashMap<Any, Brush>()

    /** Berapa kali sesuatu benar-benar dibuat (untuk tes). */
    var created = 0
        private set

    fun path(key: Any, build: Path.() -> Unit): Path = paths[key] ?: Path().apply(build).also {
        if (paths.size >= MAX) paths.clear()
        paths[key] = it; created++
    }

    fun brush(key: Any, build: () -> Brush): Brush = brushes[key] ?: build().also {
        if (brushes.size >= MAX) brushes.clear()
        brushes[key] = it; created++
    }
}

private data class LeafKey(val kind: Int, val half: Boolean)
private data class PetalKey(val open: Float, val notch: Boolean)
private data class ColorKey(val a: Color, val b: Color, val c: Color)

// ---------------------------------------------------------------------- Daun

/** Jenis daun. */
private const val HEART = 0
private const val LANCE = 1
private const val ROUND = 2
private const val NARROW = 3
private const val BROAD = 4

private fun leafWidth(kind: Int): Float = when (kind) { HEART -> 0.5f; LANCE -> 0.3f; ROUND -> 0.48f; NARROW -> 0.12f; else -> 0.55f }

/** Bentuk daun sepanjang 1, pangkal di (0,0), ujung di (1,0). */
private fun leafPath(kind: Int): Path = PlantShapes.path(LeafKey(kind, false)) {
    val w = leafWidth(kind)
    when (kind) {
        HEART, BROAD -> {
            moveTo(0.06f, 0f)
            cubicTo(-0.1f, -w * 0.95f, 0.55f, -w * 1.15f, 1f, 0f)
            cubicTo(0.55f, w * 1.15f, -0.1f, w * 0.95f, 0.06f, 0f)
        }
        ROUND -> {
            moveTo(0f, 0f)
            cubicTo(0.1f, -w * 1.15f, 0.98f, -w * 1.05f, 1f, 0f)
            cubicTo(0.98f, w * 1.05f, 0.1f, w * 1.15f, 0f, 0f)
        }
        else -> {
            moveTo(0f, 0f)
            cubicTo(0.28f, -w * 1.1f, 0.72f, -w * 0.8f, 1f, 0f)
            cubicTo(0.72f, w * 0.8f, 0.28f, w * 1.1f, 0f, 0f)
        }
    }
    close()
}

private fun lowerHalf(kind: Int): Path = PlantShapes.path(LeafKey(kind, true)) {
    val w = leafWidth(kind)
    moveTo(0.04f, 0f)
    lineTo(1f, 0f)
    when (kind) {
        HEART, BROAD -> cubicTo(0.55f, w * 1.15f, -0.1f, w * 0.95f, 0.06f, 0f)
        ROUND -> cubicTo(0.98f, w * 1.05f, 0.1f, w * 1.15f, 0f, 0f)
        else -> cubicTo(0.72f, w * 0.8f, 0.28f, w * 1.1f, 0f, 0f)
    }
    close()
}

private val LeafShade = Color.Black.copy(alpha = 0.13f)

/** Satu daun: gradasi pangkal-ujung, sisi bawah lebih gelap, tulang daun terang. */
private fun DrawScope.drawLeaf(at: Offset, l: Float, angle: Float, base: Color, dark: Color, light: Color, kind: Int) {
    if (l <= 0.5f) return
    withTransform({
        translate(at.x, at.y)
        rotate(angle, Offset.Zero)
    }) {
        val tip = lerp(base, light, 0.45f)
        val fill = PlantShapes.brush(ColorKey(dark, base, tip)) { Brush.linearGradient(listOf(dark, base, tip), Offset.Zero, Offset(1f, 0f)) }
        withTransform({ scale(l, l, Offset.Zero) }) {
            drawPath(leafPath(kind), fill)
            drawPath(lowerHalf(kind), LeafShade)
        }
        val vein = lerp(base, light, 0.75f).copy(alpha = 0.7f)
        drawLine(vein, Offset(l * 0.04f, 0f), Offset(l * 0.86f, 0f), strokeWidth = max(1f, l * 0.035f), cap = StrokeCap.Round)
        if (kind == HEART || kind == BROAD || kind == ROUND) {
            val w = l * 0.42f
            for (k in 1..3) {
                val x = l * (0.18f + 0.2f * k)
                drawLine(vein.copy(alpha = 0.4f), Offset(x, 0f), Offset(x + l * 0.12f, -w * (0.55f - 0.1f * k)), strokeWidth = max(0.8f, l * 0.02f), cap = StrokeCap.Round)
                drawLine(vein.copy(alpha = 0.4f), Offset(x, 0f), Offset(x + l * 0.12f, w * (0.55f - 0.1f * k)), strokeWidth = max(0.8f, l * 0.02f), cap = StrokeCap.Round)
            }
        }
    }
}

// --------------------------------------------------------------------- Bunga

/** Bunga berkelopak (5–8) dengan kelopak meruncing yang membuka sesuai [open]. */
private fun DrawScope.blossom(
    c: Offset, r: Float, petal: Color, dark: Color, mid: Color, open: Float,
    petals: Int = 5, notch: Boolean = false, spin: Float = 0f
) {
    if (r <= 0.5f) return
    val o = open.coerceIn(0f, 1f)
    val petalPath = PlantShapes.path(PetalKey(o, notch)) {
        val len = 0.35f + 0.65f * o
        val wid = 0.25f + 0.25f * o
        moveTo(0f, 0f)
        cubicTo(len * 0.3f, -wid, len * 0.9f, -wid * 0.9f, len, if (notch) -wid * 0.18f else 0f)
        if (notch) lineTo(len * 0.86f, 0f)
        if (notch) lineTo(len, wid * 0.18f)
        cubicTo(len * 0.9f, wid * 0.9f, len * 0.3f, wid, 0f, 0f)
        close()
    }
    // Gradasinya sepanjang kelopak yang sedang terbuka, jadi ikut kunci [o].
    val fill = PlantShapes.brush(ColorKey(dark, petal, Color(o, 0f, 0f))) {
        Brush.linearGradient(listOf(dark, petal, lerp(petal, Color.White, 0.25f)), Offset.Zero, Offset(0.35f + 0.65f * o, 0f))
    }
    for (i in 0 until petals) {
        val ang = spin + 360f * i / petals
        withTransform({
            translate(c.x, c.y)
            rotate(ang, Offset.Zero)
            scale(r, r, Offset.Zero)
        }) {
            drawPath(petalPath, fill)
        }
    }
    val heart = lerp(mid, Color.White, 0.35f)
    val heartFill = PlantShapes.brush(ColorKey(heart, mid, mid)) { Brush.radialGradient(listOf(heart, mid), Offset(-0.08f, -0.08f), 0.32f) }
    withTransform({
        translate(c.x, c.y)
        scale(r, r, Offset.Zero)
    }) { drawCircle(heartFill, 0.26f, Offset.Zero) }
    for (i in 0 until 5) {
        val a = 2 * PI * i / 5 + 0.4
        drawCircle(lerp(mid, Color.White, 0.6f), r * 0.045f, Offset(c.x + (cos(a) * r * 0.16f).toFloat(), c.y + (sin(a) * r * 0.16f).toFloat()))
    }
}

private val StarKeys = List(5) { "star$it" }

private fun starPetal(k: Int): Path = PlantShapes.path(StarKeys[k]) {
    val a = 2 * PI * k / 5 - PI / 2
    val a1 = a + PI / 5
    val a2 = a - PI / 5
    moveTo(cos(a).toFloat(), sin(a).toFloat())
    lineTo((cos(a1) * 0.42f).toFloat(), (sin(a1) * 0.42f).toFloat())
    lineTo(0f, 0f)
    lineTo((cos(a2) * 0.42f).toFloat(), (sin(a2) * 0.42f).toFloat())
    close()
}

/** Gerombol bunga bintang kecil (Daun Hati). */
private fun DrawScope.starCluster(c: Offset, r: Float, petal: Color, dark: Color, mid: Color, open: Float) {
    val spots = listOf(0f to 0f, -0.55f to 0.25f, 0.55f to 0.25f, -0.3f to -0.4f, 0.32f to -0.42f, -0.62f to -0.18f, 0.64f to -0.15f)
    val n = (3 + (open * 4).toInt()).coerceAtMost(spots.size)
    val fill = PlantShapes.brush("star" to ColorKey(dark, petal, mid)) {
        Brush.radialGradient(listOf(dark, petal, lerp(petal, Color.White, 0.3f)), Offset.Zero, 1f)
    }
    for (i in 0 until n) {
        val (dx, dy) = spots[i]
        val p = Offset(c.x + dx * r, c.y + dy * r)
        val rr = r * 0.42f * (0.6f + 0.4f * open)
        withTransform({
            translate(p.x, p.y)
            scale(rr, rr, Offset.Zero)
        }) { for (k in 0 until 5) drawPath(starPetal(k), fill) }
        drawCircle(mid, rr * 0.2f, p)
        drawCircle(Color.White.copy(alpha = 0.7f), rr * 0.08f, Offset(p.x - rr * 0.05f, p.y - rr * 0.05f))
    }
}

/** Kepala bunga matahari: dua lapis kelopak + piringan biji spiral. */
private fun DrawScope.sunflowerHead(c: Offset, r: Float, look: PlantLook, open: Float, tilt: Float, wilt: Float) {
    val petal = lerp(look.petal, WiltPetal, wilt * 0.7f)
    val dark = lerp(look.petalDark, WiltPetal, wilt * 0.6f)
    withTransform({ scale(1f, 0.82f + 0.18f * (1f - abs(tilt)), c) }) {
        blossom(c, r * 1.05f, dark, lerp(dark, Color.Black, 0.2f), look.center, open, petals = 18, spin = 10f)
        blossom(c, r * 0.95f, petal, dark, look.center, open, petals = 18)
        val disc = r * 0.5f
        drawCircle(Brush.radialGradient(listOf(Color(0xFF9A6234), look.center, Color(0xFF3A200F)), c, disc), disc, c)
        val golden = 137.508 * PI / 180
        for (i in 1..70) {
            val rr = disc * 0.92f * sqrt(i / 70f)
            val a = i * golden
            drawCircle(Color(0xFF2A1608).copy(alpha = 0.55f), max(0.6f, disc * 0.045f), Offset(c.x + (cos(a) * rr).toFloat(), c.y + (sin(a) * rr).toFloat()))
        }
        drawCircle(Color.White.copy(alpha = 0.12f), disc * 0.55f, Offset(c.x - disc * 0.25f, c.y - disc * 0.3f))
    }
}

private fun DrawScope.fruit(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC56B), Color(0xFFFF9A1F), Color(0xFFD96A06)), Offset(c.x - r * 0.35f, c.y - r * 0.35f), r * 1.4f), r, c)
    drawCircle(Color.White.copy(alpha = 0.45f), r * 0.22f, Offset(c.x - r * 0.38f, c.y - r * 0.4f))
    drawCircle(Color(0xFF3B6E1F), r * 0.12f, Offset(c.x, c.y - r * 0.92f))
}

private fun DrawScope.sparkle(c: Offset, r: Float, color: Color) {
    if (r <= 0f) return
    val p = PlantShapes.path("sparkle") {
        moveTo(0f, -1f)
        quadraticTo(0f, 0f, 1f, 0f)
        quadraticTo(0f, 0f, 0f, 1f)
        quadraticTo(0f, 0f, -1f, 0f)
        quadraticTo(0f, 0f, 0f, -1f)
        close()
    }
    withTransform({
        translate(c.x, c.y)
        scale(r, r, Offset.Zero)
    }) { drawPath(p, color) }
}

// ----------------------------------------------------------------- Pemandangan

/** Angka acak tetap 0..1 dari indeks (untuk posisi bintang & rumput). */
private fun hash01(i: Int): Float {
    val v = sin(i * 12.9898 + 78.233) * 43758.5453
    return (v - kotlin.math.floor(v)).toFloat()
}

private class Sky(val top: Color, val bottom: Color, val night: Boolean, val sunColor: Color, val sunY: Float)

private fun skyFor(hour: Int): Sky = when (hour) {
    in 5..6 -> Sky(Color(0xFF8FA6E0), Color(0xFFFFC9A8), false, Color(0xFFFFB46B), 0.42f)
    in 7..15 -> Sky(Color(0xFF6FB6F2), Color(0xFFCDEBFF), false, Color(0xFFFFE27A), 0.2f)
    in 16..18 -> Sky(Color(0xFF7A6FC8), Color(0xFFFFA77A), false, Color(0xFFFF8A4C), 0.4f)
    else -> Sky(Color(0xFF0E1838), Color(0xFF2B2F6B), true, Color(0xFFF3F0DA), 0.2f)
}

private fun DrawScope.cloud(c: Offset, r: Float, color: Color) {
    drawCircle(color, r, c)
    drawCircle(color, r * 0.78f, Offset(c.x - r * 0.95f, c.y + r * 0.2f))
    drawCircle(color, r * 0.85f, Offset(c.x + r * 0.95f, c.y + r * 0.15f))
    drawRoundRect(color, Offset(c.x - r * 1.6f, c.y + r * 0.1f), Size(r * 3.2f, r * 0.8f), CornerRadius(r * 0.4f))
}

/** Langit, matahari/bulan, bukit, dan tanah: tidak bergerak, cukup digambar sekali. */
private fun DrawScope.drawSceneStill(f: PlantFrame, g: Geo) {
    val w = size.width
    val h = size.height
    val sky = skyFor(f.hour)
    val grey = Color(0xFF8E9399)
    val top = lerp(sky.top, grey, f.wilt * 0.35f)
    val bottom = lerp(sky.bottom, grey, f.wilt * 0.35f)
    drawRect(Brush.verticalGradient(listOf(top, bottom), 0f, h * 0.8f))

    // Matahari / bulan dengan pendar.
    val sun = Offset(w * 0.82f, h * sky.sunY)
    val sr = g.s * 0.07f
    drawCircle(Brush.radialGradient(listOf(sky.sunColor.copy(alpha = 0.45f), Color.Transparent), sun, sr * 3.4f), sr * 3.4f, sun)
    drawCircle(sky.sunColor, sr, sun)
    if (sky.night) {
        drawCircle(top, sr * 0.86f, Offset(sun.x + sr * 0.42f, sun.y - sr * 0.22f))
    }

    // Bukit di kejauhan.
    val hillFar = lerp(Color(0xFF7FB98A), top, if (sky.night) 0.55f else 0.3f)
    val hillNear = lerp(Color(0xFF5FA36C), top, if (sky.night) 0.6f else 0.15f)
    drawPath(Path().apply {
        moveTo(0f, h * 0.7f)
        cubicTo(w * 0.2f, h * 0.55f, w * 0.38f, h * 0.6f, w * 0.55f, h * 0.66f)
        cubicTo(w * 0.72f, h * 0.72f, w * 0.85f, h * 0.56f, w, h * 0.62f)
        lineTo(w, h); lineTo(0f, h); close()
    }, lerp(hillFar, grey, f.wilt * 0.3f))
    drawPath(Path().apply {
        moveTo(0f, h * 0.78f)
        cubicTo(w * 0.3f, h * 0.68f, w * 0.6f, h * 0.8f, w, h * 0.72f)
        lineTo(w, h); lineTo(0f, h); close()
    }, lerp(hillNear, grey, f.wilt * 0.3f))

    // Tanah berumput tempat pot berdiri.
    val groundTop = g.ground - g.s * 0.05f
    val grass = if (sky.night) Color(0xFF2E5A3C) else Color(0xFF6DBA5A)
    drawRect(
        Brush.verticalGradient(listOf(lerp(grass, grey, f.wilt * 0.35f), lerp(grass, Color(0xFF3B2A1A), 0.45f)), groundTop, h),
        Offset(0f, groundTop), Size(w, h - groundTop)
    )
}

/** Bagian pemandangan yang bergerak: bintang, awan, rumput, kunang-kunang. */
private fun DrawScope.drawSceneMoving(f: PlantFrame, g: Geo) {
    val w = size.width
    val h = size.height
    val sky = skyFor(f.hour)
    if (sky.night) {
        // Bintang berkelip.
        for (i in 0 until 22) {
            val x = hash01(i * 2 + 1) * w
            val y = (0.03f + hash01(i * 2 + 7) * 0.97f) * h * 0.55f
            val tw = if (f.loops) (0.55f + 0.45f * sin((f.phase * 6 + i * 0.37f) * 2 * PI).toFloat()) else 0.8f
            drawCircle(Color.White.copy(alpha = 0.25f + 0.55f * tw), g.s * (0.004f + 0.003f * (i % 3)), Offset(x, y))
        }
    } else {
        // Awan berarak pelan.
        val cloudColor = Color.White.copy(alpha = if (f.hour in 7..15) 0.85f else 0.55f)
        val span = w + g.s * 0.6f
        cloud(Offset(((0.15f + f.slow) % 1f) * span - g.s * 0.3f, h * 0.3f), g.s * 0.055f, cloudColor)
        cloud(Offset(((0.62f + f.slow * 0.7f) % 1f) * span - g.s * 0.3f, h * 0.4f), g.s * 0.04f, cloudColor.copy(alpha = cloudColor.alpha * 0.8f))
    }

    val groundTop = g.ground - g.s * 0.05f
    val grass = if (sky.night) Color(0xFF2E5A3C) else Color(0xFF6DBA5A)
    // Rumpun rumput kecil tak beraturan (bukan pagar rata).
    val bladeLight = lerp(grass, Color.White, 0.18f)
    val bladeDark = lerp(grass, Color.Black, 0.18f)
    var x = g.s * 0.03f
    var i = 0
    while (x < w) {
        val potGap = abs(x - g.cx) < g.potBotW * 0.8f
        if (!potGap) {
            for (k in -1..1) {
                val bh = g.s * (0.012f + 0.02f * hash01(i * 3 + k + 5)) * (if (k == 0) 1.2f else 0.8f)
                val lean = f.wind * g.s * 0.01f + k * g.s * 0.008f
                val bx = x + k * g.s * 0.006f
                drawLine(if (k == 0) bladeLight else bladeDark, Offset(bx, groundTop + 3f), Offset(bx + lean, groundTop + 3f - bh), strokeWidth = max(1f, g.s * 0.005f), cap = StrokeCap.Round)
            }
        }
        x += g.s * (0.05f + 0.06f * hash01(i + 11))
        i++
    }

    // Kunang-kunang di malam hari.
    if (sky.night && f.loops) {
        for (k in 0 until 6) {
            val t = (f.phase * (1 + k % 2) + k / 6f) % 1f
            val p = Offset(
                w * (0.12f + 0.76f * ((k * 0.37f + 0.1f) % 1f)) + sin(t * 2 * PI).toFloat() * g.s * 0.06f,
                h * (0.45f + 0.3f * ((k * 0.53f) % 1f)) + cos(t * 4 * PI).toFloat() * g.s * 0.03f
            )
            val a = 0.35f + 0.65f * abs(sin(t * 3 * PI).toFloat())
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF59D).copy(alpha = a * 0.6f), Color.Transparent), p, g.s * 0.03f), g.s * 0.03f, p)
            drawCircle(Color(0xFFFFF9C4).copy(alpha = a), g.s * 0.006f, p)
        }
    }
}

// ----------------------------------------------------------------------- Pot

private fun DrawScope.drawPot(f: PlantFrame, g: Geo) {
    val look = f.look
    // Bayangan lembut di bawah pot.
    for (k in 0 until 3) {
        val sw = g.potBotW * (1.5f + 0.25f * k)
        drawOval(Color.Black.copy(alpha = 0.09f), Offset(g.cx - sw / 2, g.ground - g.s * (0.016f + 0.006f * k)), Size(sw, g.s * (0.035f + 0.012f * k)))
    }
    val bodyTop = g.potTop + g.rimH * 0.7f
    val body = Path().apply {
        moveTo(g.cx - g.potTopW / 2, bodyTop)
        lineTo(g.cx + g.potTopW / 2, bodyTop)
        cubicTo(g.cx + g.potTopW / 2, bodyTop + g.potH * 0.45f, g.cx + g.potBotW / 2 + g.s * 0.01f, g.ground - g.potH * 0.1f, g.cx + g.potBotW / 2, g.ground)
        lineTo(g.cx - g.potBotW / 2, g.ground)
        cubicTo(g.cx - g.potBotW / 2 - g.s * 0.01f, g.ground - g.potH * 0.1f, g.cx - g.potTopW / 2, bodyTop + g.potH * 0.45f, g.cx - g.potTopW / 2, bodyTop)
        close()
    }
    drawPath(body, Brush.horizontalGradient(listOf(look.potLight, look.pot, look.pot, look.potDark), g.cx - g.potTopW / 2, g.cx + g.potTopW / 2))
    // Pita hiasan.
    val bandY = bodyTop + g.potH * 0.38f
    val bandH = g.potH * 0.11f
    val bandL = g.potTopW * 0.47f
    drawPath(Path().apply {
        moveTo(g.cx - bandL, bandY)
        lineTo(g.cx + bandL, bandY)
        lineTo(g.cx + bandL * 0.97f, bandY + bandH)
        lineTo(g.cx - bandL * 0.97f, bandY + bandH)
        close()
    }, look.potBand.copy(alpha = 0.85f))
    for (k in 0 until 5) {
        val dx = (k - 2) * bandL * 0.38f
        drawCircle(look.pot.copy(alpha = 0.55f), bandH * 0.22f, Offset(g.cx + dx, bandY + bandH / 2))
    }
    // Kilap vertikal di sisi kiri.
    drawLine(Color.White.copy(alpha = 0.32f), Offset(g.cx - g.potTopW * 0.33f, bodyTop + g.potH * 0.12f), Offset(g.cx - g.potBotW * 0.36f, g.ground - g.potH * 0.12f), strokeWidth = g.s * 0.014f, cap = StrokeCap.Round)
    // Bibir pot.
    val rimTop = g.potTop
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(look.potLight, Color.White, 0.2f), look.pot), rimTop, rimTop + g.rimH),
        Offset(g.cx - g.rimW / 2, rimTop), Size(g.rimW, g.rimH), CornerRadius(g.rimH * 0.45f)
    )
    drawLine(Color.White.copy(alpha = 0.45f), Offset(g.cx - g.rimW * 0.42f, rimTop + g.rimH * 0.25f), Offset(g.cx + g.rimW * 0.1f, rimTop + g.rimH * 0.25f), strokeWidth = g.s * 0.008f, cap = StrokeCap.Round)
    // Tanah.
    val soilW = g.rimW * 0.9f
    drawOval(
        Brush.radialGradient(listOf(Color(0xFF6B4A33), Color(0xFF3E2A1C)), g.soil, soilW / 2),
        Offset(g.cx - soilW / 2, g.soil.y - g.rimH * 0.28f), Size(soilW, g.rimH * 0.6f)
    )
    if (look.form == 1) {
        // Kerikil putih untuk kaktus.
        val pebbles = listOf(-0.32f, -0.18f, 0.2f, 0.33f, 0.05f)
        pebbles.forEachIndexed { k, dx ->
            drawOval(Color(0xFFEDEBE6), Offset(g.cx + dx * soilW - g.s * 0.012f, g.soil.y - g.rimH * (0.05f + 0.05f * (k % 2))), Size(g.s * 0.026f, g.s * 0.016f))
        }
    } else {
        for (k in 0 until 6) {
            val dx = ((k * 0.37f) % 1f - 0.5f) * soilW * 0.8f
            drawCircle(Color(0xFF8A6648).copy(alpha = 0.7f), g.s * 0.005f, Offset(g.cx + dx, g.soil.y + ((k % 3) - 1) * g.rimH * 0.08f))
        }
    }
}

// ---------------------------------------------------------------- Tanaman

/**
 * v2.6: gambar dibagi empat lapis agar yang diam tidak digambar ulang tiap gerakan:
 * pemandangan diam, pemandangan bergerak, pot, lalu tanaman & efeknya.
 */
internal enum class PlantLayer { SCENE_STILL, SCENE_MOVING, POT, PLANT }

private fun DrawScope.geoOf(scene: Boolean): Geo {
    val w = size.width
    val h = size.height
    return Geo(w / 2f, if (scene) h * 0.9f else h * 0.97f, if (scene) min(w, h * 1.05f) else min(w, h))
}

internal fun DrawScope.drawPlantLayer(f: PlantFrame, layer: PlantLayer) {
    val g = geoOf(f.scene)
    when (layer) {
        PlantLayer.SCENE_STILL -> if (f.scene) drawSceneStill(f, g)
        PlantLayer.SCENE_MOVING -> {
            if (f.scene) drawSceneMoving(f, g)
            drawStageGlow(f, g)
        }
        // Pot dulu, tanaman di atasnya, karena pangkal batang tertanam di tanah (bagian atas pot).
        PlantLayer.POT -> drawPot(f, g)
        PlantLayer.PLANT -> drawPlant(f, g)
    }
}

private fun DrawScope.drawStageGlow(f: PlantFrame, g: Geo) {
    val s = g.s
    // Cahaya lembut di belakang tanaman saat naik tahap.
    if (f.celebrate < 1f) {
        val glowC = Offset(g.cx, g.potTop - g.maxH * 0.35f)
        val a = (1f - f.celebrate)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3B0).copy(alpha = 0.7f * a), Color.Transparent), glowC, s * (0.25f + 0.3f * f.celebrate)), s * (0.25f + 0.3f * f.celebrate), glowC)
    }
}

private fun DrawScope.drawPlant(f: PlantFrame, g: Geo) {
    val bounce = if (f.water < 1f) 1f + 0.035f * sin(f.water * 4 * PI).toFloat() * (1f - f.water) else 1f
    val pop = if (f.celebrate < 1f) 1f + 0.12f * sin(f.celebrate * PI).toFloat() else 1f
    val base = Offset(g.cx, g.potTop + g.rimH * 0.3f)

    withTransform({
        scale(pop, pop * bounce, base)
        rotate(f.wind * 1.4f + f.wobble, base)
    }) {
        if (f.stage <= 0) drawSeed(f, g, base) else when (f.look.form) {
            1 -> drawCactus(f, g, base)
            2 -> drawCitrus(f, g, base)
            3 -> drawSakura(f, g, base)
            4 -> drawLavender(f, g, base)
            5 -> drawSunflower(f, g, base)
            else -> drawHeartVine(f, g, base)
        }
    }
    if (f.stage >= 1 && f.look.form == 0 && f.stage >= 4) drawTrailingVine(f, g)

    drawParticles(f, g, base)
    if (f.water < 1f) drawWatering(f, g)
    if (f.celebrate < 1f) drawCelebration(f, g, base)
}

private fun leafColors(f: PlantFrame): Triple<Color, Color, Color> {
    val k = f.wilt
    return Triple(
        lerp(f.look.leaf, WiltLeaf, k * 0.75f),
        lerp(f.look.leafDark, lerp(WiltLeaf, Color(0xFF6B5A33), 0.5f), k * 0.65f),
        lerp(f.look.leafLight, WiltLeaf, k * 0.6f)
    )
}

/** Kibasan per daun (derajat). */
private fun flutter(f: PlantFrame, i: Int): Float =
    if (!f.loops) 0f else sin((f.phase * 3 + i * 0.27f) * 2 * PI).toFloat() * (2.5f + 2f * abs(f.wind))

/** Sudut daun saat layu: condong ke bawah (90°). */
private fun droop(angle: Float, wilt: Float): Float {
    val target = 90f
    var a = angle
    while (a > 180f) a -= 360f
    while (a < -180f) a += 360f
    return a + (target - a) * wilt * 0.45f
}

private fun DrawScope.drawSeed(f: PlantFrame, g: Geo, base: Offset) {
    val r = g.s * 0.03f
    val glow = if (f.loops) 0.5f + 0.5f * sin(f.phase * 4 * PI).toFloat() else 0.5f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFB8F5A0).copy(alpha = 0.35f * glow), Color.Transparent), base, r * 3f), r * 3f, base)
    drawOval(
        Brush.linearGradient(listOf(Color(0xFFC79A6B), Color(0xFF7A5232)), Offset(base.x - r, base.y - r), Offset(base.x + r, base.y + r)),
        Offset(base.x - r, base.y - r * 0.9f), Size(r * 2f, r * 1.3f)
    )
    drawLine(Color(0xFF5A3A22), Offset(base.x - r * 0.2f, base.y - r * 0.85f), Offset(base.x + r * 0.15f, base.y - r * 0.25f), strokeWidth = max(1f, r * 0.12f), cap = StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = 0.35f), r * 0.22f, Offset(base.x - r * 0.45f, base.y - r * 0.55f))
}

/** Kecambah umum: dua daun lembaga bulat di batang pendek melengkung. */
private fun DrawScope.drawSprout(f: PlantFrame, g: Geo, base: Offset, height: Float) {
    val (leaf, dark, light) = leafColors(f)
    val top = Offset(base.x + f.wind * height * 0.1f, base.y - height)
    val ctrl = Offset(base.x - height * 0.18f, base.y - height * 0.5f)
    taperedStem(base, ctrl, top, g.s * 0.016f, g.s * 0.011f, dark, leaf)
    val l = g.s * 0.075f
    drawLeaf(top, l, droop(-25f, f.wilt) + flutter(f, 1), leaf, dark, light, ROUND)
    drawLeaf(top, l, droop(205f, f.wilt) + flutter(f, 2), leaf, dark, light, ROUND)
}

/** Daun Hati. */
private fun DrawScope.drawHeartVine(f: PlantFrame, g: Geo, base: Offset) {
    val stemH = g.maxH * (0.12f + 0.88f * f.growth)
    if (f.stage == 1) { drawSprout(f, g, base, stemH.coerceAtLeast(g.s * 0.08f)); return }
    val (leaf, dark, light) = leafColors(f)
    val lean = f.wind * stemH * 0.07f + f.wilt * stemH * 0.18f
    val top = Offset(base.x + lean, base.y - stemH * (1f - f.wilt * 0.12f))
    val ctrl = Offset(base.x - stemH * 0.12f, base.y - stemH * 0.55f)
    // Batang kedua di tahap rimbun.
    if (f.stage >= 4) {
        val top2 = Offset(base.x - stemH * 0.32f + lean, base.y - stemH * 0.62f)
        val ctrl2 = Offset(base.x - stemH * 0.05f, base.y - stemH * 0.35f)
        taperedStem(base, ctrl2, top2, g.s * 0.016f, g.s * 0.008f, dark, leaf)
        for (i in 0 until 5) {
            val t = 0.3f + 0.7f * i / 5f
            val p = bez(base, ctrl2, top2, t)
            val right = i % 2 == 0
            drawLeaf(p, g.s * (0.1f - 0.008f * i), droop(if (right) -20f else 200f, f.wilt) + flutter(f, i + 20), leaf, dark, light, HEART)
        }
        if (f.stage >= 6) starCluster(top2, g.s * 0.07f, lerpPetal(f), lerpPetalDark(f), f.look.center, f.bloom)
    }
    taperedStem(base, ctrl, top, g.s * 0.02f, g.s * 0.009f, dark, leaf)
    val leaves = when (f.stage) { 2 -> 4; 3 -> 5; 4 -> 7; else -> 8 }
    for (i in 0 until leaves) {
        val t = 0.16f + 0.8f * (i + 1f) / (leaves + 1f)
        val p = bez(base, ctrl, top, t)
        val ang = bezAngle(base, ctrl, top, t)
        val right = i % 2 == 0
        // Tangkai daun keluar miring ke atas, daun hati menggantung keluar darinya.
        val petAng = Math.toRadians((if (right) ang + 55f else ang - 55f).toDouble())
        val pet = g.s * 0.035f
        val q = Offset(p.x + (cos(petAng) * pet).toFloat(), p.y + (sin(petAng) * pet).toFloat())
        drawLine(dark, p, q, strokeWidth = max(1f, g.s * 0.007f), cap = StrokeCap.Round)
        val side = if (right) ang + 105f else ang - 105f + 360f
        val len = g.s * (0.12f - 0.03f * t) * (0.8f + 0.2f * (f.stage / 6f))
        drawLeaf(q, len, droop(side, f.wilt) + flutter(f, i), if (i % 3 == 1) lerp(leaf, dark, 0.25f) else leaf, dark, light, HEART)
    }
    drawLeaf(top, g.s * 0.06f, droop(-70f, f.wilt) + flutter(f, 40), leaf, dark, light, HEART)
    drawLeaf(top, g.s * 0.05f, droop(250f, f.wilt) + flutter(f, 41), leaf, dark, light, HEART)
    if (f.stage >= 5) starCluster(Offset(top.x, top.y - g.s * 0.02f), g.s * (if (f.stage >= 6) 0.09f else 0.07f), lerpPetal(f), lerpPetalDark(f), f.look.center, f.bloom)
}

/** Sulur Daun Hati yang menjuntai keluar dari bibir pot (tahap rimbun ke atas). */
private fun DrawScope.drawTrailingVine(f: PlantFrame, g: Geo) {
    val (leaf, dark, light) = leafColors(f)
    val start = Offset(g.cx + g.rimW * 0.38f, g.potTop + g.rimH * 0.2f)
    val sway = f.wind * g.s * 0.02f
    val end = Offset(g.cx + g.rimW * 0.62f + sway, g.potTop + g.potH * (0.55f + 0.25f * (f.stage - 4) / 2f))
    val ctrl = Offset(g.cx + g.rimW * 0.75f, g.potTop - g.s * 0.02f)
    taperedStem(start, ctrl, end, g.s * 0.01f, g.s * 0.005f, dark, leaf)
    for (i in 0 until 5) {
        val t = 0.2f + 0.8f * i / 5f
        val p = bez(start, ctrl, end, t)
        drawLeaf(p, g.s * 0.055f, droop(if (i % 2 == 0) 20f else 150f, f.wilt) + flutter(f, 60 + i), leaf, dark, light, HEART)
    }
}

private fun lerpPetal(f: PlantFrame) = lerp(f.look.petal, WiltPetal, f.wilt * 0.7f)
private fun lerpPetalDark(f: PlantFrame) = lerp(f.look.petalDark, WiltPetal, f.wilt * 0.6f)

/** Kaktus Senja. */
private fun DrawScope.drawCactus(f: PlantFrame, g: Geo, base: Offset) {
    val k = f.wilt
    val body = lerp(f.look.leaf, WiltLeaf, k * 0.7f)
    val dark = lerp(f.look.leafDark, WiltLeaf, k * 0.6f)
    val light = lerp(f.look.leafLight, WiltLeaf, k * 0.5f)
    val h = g.maxH * (0.1f + 0.75f * f.growth)
    val bw = g.s * (0.07f + 0.06f * (f.stage / 6f))
    fun capsule(x: Float, yBottom: Float, width: Float, height: Float) {
        drawRoundRect(
            Brush.horizontalGradient(listOf(light, body, body, dark), x - width / 2, x + width / 2),
            Offset(x - width / 2, yBottom - height), Size(width, height), CornerRadius(width / 2)
        )
        // Rusuk + duri.
        for (r in -1..1) {
            val rx = x + r * width * 0.24f
            drawLine(dark.copy(alpha = 0.45f), Offset(rx, yBottom - height + width * 0.35f), Offset(rx, yBottom - width * 0.15f), strokeWidth = max(1f, width * 0.035f), cap = StrokeCap.Round)
            var yy = yBottom - height + width * 0.5f + (r + 1) * width * 0.12f
            while (yy < yBottom - width * 0.25f) {
                val spine = Color(0xFFFFFBEA).copy(alpha = 0.6f)
                drawCircle(spine, max(0.6f, width * 0.018f), Offset(rx, yy))
                drawLine(spine, Offset(rx, yy), Offset(rx - width * 0.06f, yy - width * 0.05f), strokeWidth = max(0.6f, width * 0.012f), cap = StrokeCap.Round)
                drawLine(spine, Offset(rx, yy), Offset(rx + width * 0.06f, yy - width * 0.05f), strokeWidth = max(0.6f, width * 0.012f), cap = StrokeCap.Round)
                yy += width * 0.42f
            }
        }
    }
    if (f.stage == 1) {
        val r = g.s * 0.035f
        drawCircle(Brush.radialGradient(listOf(light, body, dark), Offset(base.x - r * 0.3f, base.y - r * 1.2f), r * 1.4f), r, Offset(base.x, base.y - r * 0.7f))
        for (a in 0 until 6) {
            val ang = PI + PI * a / 5
            val p = Offset(base.x + (cos(ang) * r).toFloat(), base.y - r * 0.7f + (sin(ang) * r).toFloat())
            drawLine(Color(0xFFFFFBEA), p, Offset(p.x + (cos(ang) * r * 0.35f).toFloat(), p.y + (sin(ang) * r * 0.35f).toFloat()), strokeWidth = 1.2f)
        }
        return
    }
    val bodyH = h.coerceAtLeast(bw * 1.3f)
    // Lengan.
    if (f.stage >= 3) {
        val ay = base.y - bodyH * 0.45f
        val armW = bw * 0.6f
        val armH = bodyH * 0.38f
        drawRoundRect(body, Offset(base.x, ay - armW * 0.5f), Size(bw * 0.95f, armW), CornerRadius(armW / 2))
        capsule(base.x + bw * 0.78f, ay + armW * 0.4f, armW, armH)
    }
    if (f.stage >= 4) {
        val ay = base.y - bodyH * 0.32f
        val armW = bw * 0.55f
        val armH = bodyH * 0.3f
        drawRoundRect(body, Offset(base.x - bw * 0.95f, ay - armW * 0.5f), Size(bw * 0.95f, armW), CornerRadius(armW / 2))
        capsule(base.x - bw * 0.75f, ay + armW * 0.4f, armW, armH)
    }
    capsule(base.x, base.y + bw * 0.05f, bw, bodyH)
    if (f.stage >= 5 && k < 0.95f) {
        val r = g.s * (if (f.stage >= 6) 0.06f else 0.048f)
        val topC = Offset(base.x, base.y - bodyH - r * 0.15f)
        blossom(topC, r * 1.15f, lerpPetalDark(f), lerp(lerpPetalDark(f), Color.Black, 0.15f), f.look.center, f.bloom, petals = 8, spin = 22f)
        blossom(topC, r, lerpPetal(f), lerpPetalDark(f), f.look.center, f.bloom, petals = 8)
        if (f.stage >= 6) {
            val arm = Offset(base.x + bw * 0.78f, base.y - bodyH * 0.45f - bodyH * 0.38f + bw * 0.2f)
            blossom(arm, r * 0.7f, lerpPetal(f), lerpPetalDark(f), f.look.center, f.bloom, petals = 7)
        }
    }
}

/** Jeruk Mungil. */
private fun DrawScope.drawCitrus(f: PlantFrame, g: Geo, base: Offset) {
    val stemH = g.maxH * (0.12f + 0.88f * f.growth)
    if (f.stage == 1) { drawSprout(f, g, base, stemH.coerceAtLeast(g.s * 0.08f)); return }
    val (leaf, dark, light) = leafColors(f)
    val lean = f.wind * stemH * 0.05f + f.wilt * stemH * 0.12f
    if (f.stage <= 3) {
        val top = Offset(base.x + lean, base.y - stemH)
        val ctrl = Offset(base.x + stemH * 0.08f, base.y - stemH * 0.5f)
        taperedStem(base, ctrl, top, g.s * 0.016f, g.s * 0.008f, dark, leaf)
        val n = if (f.stage == 2) 5 else 8
        for (i in 0 until n) {
            val t = 0.3f + 0.7f * (i + 1f) / (n + 1f)
            val p = bez(base, ctrl, top, t)
            val ang = bezAngle(base, ctrl, top, t)
            drawLeaf(p, g.s * 0.11f * (1.1f - t * 0.4f), droop(if (i % 2 == 0) ang + 60f else ang - 60f, f.wilt) + flutter(f, i), leaf, dark, light, LANCE)
        }
        drawLeaf(top, g.s * 0.07f, droop(-80f, f.wilt) + flutter(f, 30), leaf, dark, light, LANCE)
        return
    }
    // Pohon kecil: batang kayu + mahkota daun membulat.
    val trunkTop = Offset(base.x + lean * 0.6f, base.y - stemH * 0.48f)
    taperedStem(base, Offset(base.x - stemH * 0.06f, base.y - stemH * 0.25f), trunkTop, g.s * 0.03f, g.s * 0.018f, Color(0xFF6B4A2E), Color(0xFF8A6440))
    val crownC = Offset(base.x + lean, base.y - stemH * 0.72f)
    val rx = stemH * (0.38f + 0.06f * (f.stage - 4))
    val ry = stemH * 0.3f
    taperedStem(trunkTop, Offset(trunkTop.x + rx * 0.2f, trunkTop.y - ry * 0.3f), Offset(crownC.x + rx * 0.45f, crownC.y - ry * 0.2f), g.s * 0.016f, g.s * 0.008f, Color(0xFF7A5536), Color(0xFF8A6440))
    taperedStem(trunkTop, Offset(trunkTop.x - rx * 0.2f, trunkTop.y - ry * 0.35f), Offset(crownC.x - rx * 0.45f, crownC.y - ry * 0.3f), g.s * 0.016f, g.s * 0.008f, Color(0xFF7A5536), Color(0xFF8A6440))
    // Mahkota: gumpalan daun bertumpuk (gelap di bawah, terang di atas), lalu daun lepas di tepinya.
    val crownTop = lerp(leaf, light, 0.35f)
    val crownFill = PlantShapes.brush("crown" to ColorKey(crownTop, leaf, dark)) {
        Brush.radialGradient(listOf(crownTop, leaf, dark), Offset(-0.3f, -0.4f), 1.4f)
    }
    val blobs = listOf(0f to 0.15f, -0.5f to 0.25f, 0.5f to 0.25f, -0.3f to -0.25f, 0.32f to -0.28f, 0f to -0.45f, -0.65f to -0.05f, 0.66f to -0.02f)
    blobs.forEachIndexed { bi, (bx, by) ->
        val bc = Offset(crownC.x + bx * rx, crownC.y + by * ry)
        val br = ry * (0.62f - 0.04f * (bi % 3))
        withTransform({
            translate(bc.x, bc.y)
            scale(br, br, Offset.Zero)
        }) { drawCircle(crownFill, 1f, Offset.Zero) }
    }
    val count = if (f.stage >= 5) 30 else 22
    for (i in 0 until count) {
        val a = 2 * PI * i / count * 2.3
        val rr = 0.35f + 0.65f * ((i * 0.618f) % 1f)
        val p = Offset(crownC.x + (cos(a) * rx * rr).toFloat(), crownC.y + (sin(a) * ry * rr).toFloat())
        val ang = Math.toDegrees(a).toFloat() + 20f
        drawLeaf(p, g.s * 0.085f, droop(ang, f.wilt) + flutter(f, i), if (i % 4 == 0) lerp(leaf, light, 0.25f) else leaf, dark, light, LANCE)
    }
    if (f.stage == 5) {
        for (i in 0 until 6) {
            val a = 2 * PI * i / 6 + 0.5
            val p = Offset(crownC.x + (cos(a) * rx * 0.6f).toFloat(), crownC.y + (sin(a) * ry * 0.6f).toFloat())
            blossom(p, g.s * 0.028f, lerpPetal(f), lerpPetalDark(f), f.look.center, f.bloom)
        }
    }
    if (f.stage >= 6) {
        val spots = listOf(-0.5f to 0.35f, 0.42f to 0.48f, 0.05f to 0.7f, -0.15f to 0.05f, 0.55f to -0.05f)
        spots.forEach { (dx, dy) ->
            fruit(Offset(crownC.x + dx * rx, crownC.y + dy * ry), g.s * 0.032f * (0.6f + 0.4f * f.bloom))
        }
        blossom(Offset(crownC.x - rx * 0.35f, crownC.y - ry * 0.55f), g.s * 0.026f, lerpPetal(f), lerpPetalDark(f), f.look.center, f.bloom)
    }
}

/** Sakura Mini. */
private fun DrawScope.drawSakura(f: PlantFrame, g: Geo, base: Offset) {
    val stemH = g.maxH * (0.12f + 0.82f * f.growth)
    if (f.stage == 1) { drawSprout(f, g, base, stemH.coerceAtLeast(g.s * 0.08f)); return }
    val (leaf, dark, light) = leafColors(f)
    val bark = Color(0xFF6E4636)
    val barkLight = Color(0xFF9A6A55)
    val lean = f.wind * stemH * 0.05f + f.wilt * stemH * 0.1f
    val top = Offset(base.x + stemH * 0.12f + lean, base.y - stemH)
    val ctrl = Offset(base.x - stemH * 0.35f, base.y - stemH * 0.5f)
    taperedStem(base, ctrl, top, g.s * (0.022f + 0.014f * f.stage / 6f), g.s * 0.008f, bark, barkLight)
    val tips = mutableListOf(top)
    if (f.stage >= 3) {
        val b1 = bez(base, ctrl, top, 0.55f)
        val e1 = Offset(b1.x + stemH * 0.4f + lean, b1.y - stemH * 0.18f)
        taperedStem(b1, Offset(b1.x + stemH * 0.2f, b1.y + stemH * 0.02f), e1, g.s * 0.014f, g.s * 0.006f, bark, barkLight)
        tips += e1
    }
    if (f.stage >= 4) {
        val b2 = bez(base, ctrl, top, 0.75f)
        val e2 = Offset(b2.x - stemH * 0.34f + lean, b2.y - stemH * 0.12f)
        taperedStem(b2, Offset(b2.x - stemH * 0.15f, b2.y + stemH * 0.02f), e2, g.s * 0.012f, g.s * 0.005f, bark, barkLight)
        tips += e2
    }
    // Daun kecil di ujung-ujung cabang (berkurang saat berbunga penuh).
    val leafPer = when (f.stage) { 2 -> 4; 3, 4 -> 5; 5 -> 3; else -> 2 }
    tips.forEachIndexed { ti, tip ->
        for (i in 0 until leafPer) {
            val ang = -150f + 300f * i / leafPer + ti * 30f
            drawLeaf(tip, g.s * 0.065f, droop(ang, f.wilt) + flutter(f, ti * 10 + i), leaf, dark, light, ROUND)
        }
    }
    if (f.stage >= 5) {
        val per = if (f.stage >= 6) 6 else 3
        tips.forEachIndexed { ti, tip ->
            for (i in 0 until per) {
                val a = 2 * PI * i / per + ti
                val d = g.s * (if (f.stage >= 6) 0.06f else 0.035f) * (0.4f + 0.6f * ((i * 0.618f) % 1f))
                val p = Offset(tip.x + (cos(a) * d).toFloat(), tip.y + (sin(a) * d * 0.8f).toFloat())
                blossom(p, g.s * 0.034f, lerpPetal(f), lerpPetalDark(f), f.look.center, f.bloom, notch = true, spin = (i * 23f + ti * 11f))
            }
        }
    }
}

/** Lavender. */
private fun DrawScope.drawLavender(f: PlantFrame, g: Geo, base: Offset) {
    val stemH = g.maxH * (0.12f + 0.8f * f.growth)
    val (leaf, dark, light) = leafColors(f)
    // Rumpun daun keperakan di pangkal.
    val clump = when (f.stage) { 1 -> 3; 2 -> 6; 3 -> 8; else -> 11 }
    for (i in 0 until clump) {
        val ang = -165f + 150f * i / (clump - 1).coerceAtLeast(1)
        drawLeaf(base, g.s * (0.08f + 0.03f * min(f.stage, 4) / 4f) * (0.8f + 0.2f * ((i * 0.618f) % 1f)), droop(ang, f.wilt) + flutter(f, i), leaf, dark, light, NARROW)
    }
    if (f.stage < 3) return
    val stems = when (f.stage) { 3 -> 3; 4 -> 5; 5 -> 6; else -> 8 }
    val purple = lerpPetal(f)
    val purpleDark = lerpPetalDark(f)
    for (i in 0 until stems) {
        val spread = (i - (stems - 1) / 2f) / ((stems - 1) / 2f).coerceAtLeast(1f)
        val sh = stemH * (0.78f + 0.22f * ((i * 0.618f) % 1f))
        val sway = f.wind * sh * 0.06f + (if (f.loops) sin((f.phase * 3 + i * 0.21f) * 2 * PI).toFloat() * sh * 0.025f else 0f)
        val top = Offset(base.x + spread * sh * 0.42f + sway + f.wilt * sh * 0.25f * (if (spread >= 0) 1 else -1), base.y - sh * (1f - f.wilt * 0.2f))
        val ctrl = Offset(base.x + spread * sh * 0.1f, base.y - sh * 0.5f)
        taperedStem(base, ctrl, top, g.s * 0.008f, g.s * 0.005f, dark, leaf)
        // Bulir bunga di 35% atas tangkai.
        val buds = if (f.stage >= 6) 9 else if (f.stage >= 5) 7 else 4
        for (k in 0 until buds) {
            val t = 0.68f + 0.32f * k / (buds - 1).coerceAtLeast(1)
            val p = bez(base, ctrl, top, t)
            val ang = bezAngle(base, ctrl, top, t)
            val col = if (f.stage >= 5) lerp(purpleDark, purple, k / buds.toFloat()) else lerp(dark, purple, 0.35f)
            val r = g.s * (0.014f - 0.005f * k / buds) * (if (f.stage >= 5) 1f else 0.75f)
            withTransform({ translate(p.x, p.y); rotate(ang, Offset.Zero) }) {
                drawOval(col, Offset(-r, -r * 1.7f), Size(r * 2f, r * 1.4f))
                drawOval(col, Offset(-r, r * 0.3f), Size(r * 2f, r * 1.4f))
            }
        }
    }
}

/** Bunga Matahari. */
private fun DrawScope.drawSunflower(f: PlantFrame, g: Geo, base: Offset) {
    val stemH = g.maxH * (0.12f + 0.9f * f.growth)
    if (f.stage == 1) { drawSprout(f, g, base, stemH.coerceAtLeast(g.s * 0.08f)); return }
    val (leaf, dark, light) = leafColors(f)
    val lean = f.wind * stemH * 0.05f + f.wilt * stemH * 0.15f
    val top = Offset(base.x + lean + stemH * 0.04f, base.y - stemH * (1f - f.wilt * 0.08f))
    val ctrl = Offset(base.x - stemH * 0.06f, base.y - stemH * 0.5f)
    taperedStem(base, ctrl, top, g.s * 0.026f, g.s * 0.014f, dark, leaf)
    val pairs = (f.stage).coerceAtMost(5)
    for (i in 0 until pairs) {
        val t = 0.2f + 0.65f * i / pairs.coerceAtLeast(1)
        val p = bez(base, ctrl, top, t)
        val len = g.s * (0.15f - 0.015f * i)
        drawLeaf(p, len, droop(if (i % 2 == 0) -15f else 195f, f.wilt) + flutter(f, i), leaf, dark, light, BROAD)
        if (f.stage >= 4) drawLeaf(p, len * 0.7f, droop(if (i % 2 == 0) 200f else -20f, f.wilt) + flutter(f, i + 9), lerp(leaf, dark, 0.2f), dark, light, BROAD)
    }
    when {
        f.stage >= 5 -> {
            val r = g.s * (if (f.stage >= 6) 0.12f else 0.085f)
            val headC = Offset(top.x + r * 0.15f, top.y - r * 0.2f + f.wilt * r * 0.6f)
            sunflowerHead(headC, r, f.look, if (f.stage >= 6) f.bloom else f.bloom * 0.65f, -0.15f + f.wilt * 0.5f, f.wilt)
        }
        f.stage >= 3 -> {
            // Kuncup tertutup kelopak hijau.
            val r = g.s * 0.04f
            blossom(top, r, lerp(leaf, dark, 0.3f), dark, Color(0xFF7A9A3A), 0.3f, petals = 9)
            drawCircle(Brush.radialGradient(listOf(light, leaf), top, r * 0.55f), r * 0.45f, top)
        }
        else -> drawLeaf(top, g.s * 0.07f, droop(-90f, f.wilt) + flutter(f, 40), leaf, dark, light, BROAD)
    }
}

// ------------------------------------------------------------- Partikel & efek

private fun DrawScope.drawParticles(f: PlantFrame, g: Geo, base: Offset) {
    if (!f.loops || f.wilt > 0.6f || f.stage < 5) return
    val topY = g.potTop - g.maxH * (0.5f + 0.4f * f.growth)
    // Kelopak jatuh pelan (Daun Hati & Sakura).
    if (f.look.form == 0 || f.look.form == 3) {
        val n = if (f.stage >= 6) 6 else 3
        for (i in 0 until n) {
            val t = (f.phase * 2 + i / n.toFloat()) % 1f
            val x = g.cx + ((i * 0.618f) % 1f - 0.5f) * g.s * 0.6f + sin((t * 2 + i) * 2 * PI).toFloat() * g.s * 0.04f
            val y = topY + t * (g.ground - topY)
            val a = (1f - t) * 0.9f
            withTransform({ translate(x, y); rotate(t * 720f + i * 40f, Offset.Zero) }) {
                drawOval(f.look.petal.copy(alpha = a), Offset(-g.s * 0.012f, -g.s * 0.007f), Size(g.s * 0.024f, g.s * 0.014f))
            }
        }
    }
    // Kilau kecil saat mekar penuh.
    if (f.stage >= 6) {
        for (i in 0 until 5) {
            val t = (f.phase * 3 + i * 0.2f) % 1f
            val a = sin(t * PI).toFloat()
            val p = Offset(g.cx + ((i * 0.43f) % 1f - 0.5f) * g.s * 0.55f, topY + ((i * 0.29f) % 1f) * g.maxH * 0.6f)
            sparkle(p, g.s * 0.018f * a, Color(0xFFFFF7C2).copy(alpha = a))
        }
    }
}

/** Gembor menyiram: masuk, miring, air mengucur ke tanah, cipratan, lalu pergi. */
private fun DrawScope.drawWatering(f: PlantFrame, g: Geo) {
    val t = f.water
    val appear = (t / 0.15f).coerceIn(0f, 1f) * ((1f - t) / 0.15f).coerceIn(0f, 1f)
    val tilt = when {
        t < 0.15f -> 0f
        t < 0.3f -> (t - 0.15f) / 0.15f
        t < 0.8f -> 1f
        else -> ((0.95f - t) / 0.15f).coerceIn(0f, 1f)
    }
    val canC = Offset(g.cx - g.s * 0.34f, g.potTop - g.s * 0.32f)
    val cw = g.s * 0.16f
    val ch = g.s * 0.12f
    val spoutTip = Offset(canC.x + cw * 0.95f, canC.y - ch * 0.35f)
    val body = Color(0xFF4FB0C6)
    withTransform({
        translate(-(1f - appear) * g.s * 0.2f, 0f)
        rotate(tilt * 32f, canC)
    }) {
        // Cerat.
        drawLine(lerp(body, Color.Black, 0.15f), Offset(canC.x + cw * 0.35f, canC.y + ch * 0.2f), spoutTip, strokeWidth = g.s * 0.018f, cap = StrokeCap.Round)
        drawOval(lerp(body, Color.White, 0.3f).copy(alpha = appear), Offset(spoutTip.x - g.s * 0.015f, spoutTip.y - g.s * 0.02f), Size(g.s * 0.03f, g.s * 0.04f))
        // Gagang.
        drawArc(lerp(body, Color.Black, 0.2f).copy(alpha = appear), 150f, 220f, false, Offset(canC.x - cw * 0.65f, canC.y - ch * 0.55f), Size(cw * 0.55f, ch * 0.9f), style = Stroke(g.s * 0.016f, cap = StrokeCap.Round))
        drawRoundRect(
            Brush.horizontalGradient(listOf(lerp(body, Color.White, 0.35f), body, lerp(body, Color.Black, 0.2f)), canC.x - cw / 2, canC.x + cw / 2),
            Offset(canC.x - cw / 2, canC.y - ch / 2), Size(cw, ch), CornerRadius(g.s * 0.025f), alpha = appear
        )
        drawRoundRect(Color.White.copy(alpha = 0.35f * appear), Offset(canC.x - cw / 2, canC.y - ch / 2 + ch * 0.18f), Size(cw, ch * 0.12f))
    }
    // Aliran tetes air (dihitung di koordinat dunia dari ujung cerat yang sudah miring).
    if (t in 0.25f..0.85f) {
        val ang = Math.toRadians(32.0 * tilt)
        val dx = spoutTip.x - canC.x
        val dy = spoutTip.y - canC.y
        val tip = Offset(
            canC.x + (dx * cos(ang) - dy * sin(ang)).toFloat(),
            canC.y + (dx * sin(ang) + dy * cos(ang)).toFloat()
        )
        val target = Offset(g.cx - g.s * 0.04f, g.soil.y)
        for (i in 0 until 12) {
            val p = ((t - 0.25f) / 0.6f * 3f + i / 12f) % 1f
            val x = tip.x + (target.x - tip.x) * p
            val y = tip.y + (target.y - tip.y) * p * p + (-g.s * 0.05f) * p * (1 - p)
            drawCircle(Color(0xFF7FD3FF).copy(alpha = 0.9f), g.s * (0.008f + 0.004f * (i % 2)), Offset(x, y))
        }
    }
    // Cipratan & riak di tanah.
    if (t in 0.4f..1f) {
        val q = (t - 0.4f) / 0.6f
        val c = Offset(g.cx - g.s * 0.04f, g.soil.y)
        drawOval(Color(0xFF9EDCFF).copy(alpha = 0.6f * (1 - q)), Offset(c.x - g.s * 0.09f * q - 4f, c.y - g.s * 0.015f * q - 2f), Size(g.s * 0.18f * q + 8f, g.s * 0.03f * q + 4f), style = Stroke(2f))
        for (i in 0 until 4) {
            val a = PI + PI * (i + 0.5) / 4
            val d = g.s * 0.06f * q
            drawCircle(Color(0xFF9EDCFF).copy(alpha = 1f - q), g.s * 0.007f, Offset(c.x + (cos(a) * d).toFloat(), c.y + (sin(a) * d * 1.4f).toFloat()))
        }
    }
}

/** Ledakan kilau saat tanaman naik tahap. */
private fun DrawScope.drawCelebration(f: PlantFrame, g: Geo, base: Offset) {
    val t = f.celebrate
    val c = Offset(g.cx, g.potTop - g.maxH * (0.25f + 0.45f * f.growth))
    val a = 1f - t
    drawCircle(Color(0xFFFFE680).copy(alpha = 0.6f * a), g.s * (0.08f + 0.35f * t), c, style = Stroke(g.s * 0.01f * a + 1f))
    for (i in 0 until 12) {
        val ang = 2 * PI * i / 12
        val d = g.s * (0.06f + 0.32f * t)
        val p = Offset(c.x + (cos(ang) * d).toFloat(), c.y + (sin(ang) * d).toFloat())
        sparkle(p, g.s * 0.022f * a, (if (i % 2 == 0) Color(0xFFFFF3A0) else f.look.petal).copy(alpha = a))
    }
}
