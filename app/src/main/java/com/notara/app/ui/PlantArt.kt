package com.notara.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import kotlin.math.pow
import kotlin.math.sin

/*
 * v2.9: tanaman digambar ulang sebagai pelat botani: bidang datar dua nada, tulang daun tipis,
 * pigmen yang diredam, tumbuh langsung dari garis tanah. Semuanya Canvas buatan Notara. Bentuk
 * dibuat sekali lalu diperbesar dan diputar, jadi gerakannya tidak mengalokasikan apa pun.
 */

internal class PlantLook(val leaf: Color, val leafDark: Color, val vein: Color, val stem: Color, val petal: Color, val petalDark: Color, val heart: Color)

/** Urutannya sama dengan PlantMath.SpeciesNames. */
internal val PlantLooks = listOf(
    PlantLook(Color(0xFF6E9470), Color(0xFF4F7557), Color(0xFFB9CFAE), Color(0xFF5E7F5C), Color(0xFFE3B7B4), Color(0xFFC68C8C), Color(0xFF9A4F55)),
    PlantLook(Color(0xFF7FA089), Color(0xFF5C7E6B), Color(0xFFC6D6C2), Color(0xFF7FA089), Color(0xFFDD8C66), Color(0xFFB9603F), Color(0xFFF0D08E)),
    PlantLook(Color(0xFF5F8A5B), Color(0xFF426B45), Color(0xFFAFC89C), Color(0xFF7B6248), Color(0xFFF4EFE1), Color(0xFFDAD2BC), Color(0xFFDB9146)),
    PlantLook(Color(0xFF86A277), Color(0xFF63835B), Color(0xFFC9D6B4), Color(0xFF6B5445), Color(0xFFE9C3C4), Color(0xFFD49CA2), Color(0xFFA85866)),
    PlantLook(Color(0xFF8FA48F), Color(0xFF6E8772), Color(0xFFCBD6C6), Color(0xFF7D9479), Color(0xFF9A8AB8), Color(0xFF75669A), Color(0xFFBDB1D3)),
    PlantLook(Color(0xFF6F9358), Color(0xFF507343), Color(0xFFBCCF9E), Color(0xFF6B8A52), Color(0xFFE2B24C), Color(0xFFC48A2C), Color(0xFF5C4130))
)

private val DryLeaf = Color(0xFFB4A178)
private val DryPetal = Color(0xFFC4B49C)

/** Keadaan satu gambar (dihitung di composable, dibaca saat menggambar). */
internal class PlantFrame(
    val species: Int,
    /** 0..1 dari biji sampai mekar penuh. */
    val growth: Float,
    val stage: Int,
    val wilt: Float,
    /** Angin -1..1 (0 = diam). */
    val wind: Float,
    /** Fase 0..1 berulang (12 dtk) untuk kibasan daun dan kelopak jatuh. */
    val phase: Float,
    /** 0..1 kelopak membuka saat baru berbunga. */
    val bloom: Float,
    /** Goyang tambahan saat diketuk. */
    val wobble: Float,
    /** 0..1 animasi disiram (1 = tidak ada). */
    val water: Float,
    /** 0..1 perayaan naik tahap (1 = tidak ada). */
    val celebrate: Float,
    val loops: Boolean,
    val scene: Boolean,
    val hour: Int,
    val dark: Boolean
) {
    val look = PlantLooks[species % PlantLooks.size]
    val leaf = lerp(look.leaf, DryLeaf, wilt * 0.75f)
    val leafDark = lerp(look.leafDark, DryLeaf, wilt * 0.6f)
    val petal = lerp(look.petal, DryPetal, wilt * 0.7f)
    val petalDark = lerp(look.petalDark, DryPetal, wilt * 0.6f)
    /** Tinggi 0..1. Cepat di awal supaya hari-hari pertama sudah terasa. */
    val tall = growth.coerceIn(0f, 1f).pow(0.45f)
    /** 0 = belum berbunga, 0.5 = baru berbunga, 1 = mekar penuh. */
    val flower = if (stage >= 5) (0.5f + ((growth - 0.5f) / 0.25f).coerceIn(0f, 1f) * 0.5f) * bloom else 0f
}

internal enum class PlantLayer { BACK, PLANT }

/** Bentuk yang dipakai ulang antar gambar. Hanya dari thread utama. */
internal object PlantShapes {
    private val paths = HashMap<String, Path>()

    /** Berapa kali bentuk benar-benar dibuat (untuk tes). */
    var created = 0
        private set

    fun path(key: String, build: Path.() -> Unit): Path = paths.getOrPut(key) { created++; Path().apply(build) }
}

private class Geo(val cx: Float, val ground: Float, val s: Float) { val maxH = s * 0.9f }

private fun DrawScope.geoOf(scene: Boolean): Geo =
    if (scene) Geo(size.width / 2, size.height * 0.86f, minOf(size.width * 0.95f, size.height * 0.88f)) else Geo(size.width / 2, size.height - 1f, minOf(size.width * 1.1f, size.height))

// ---------------------------------------------------------------------- bentuk dasar

private enum class LeafKind(val half: Float) { HEART(0.5f), LANCE(0.17f), ROUND(0.3f), BROAD(0.36f), NARROW(0.075f) }

/** Daun sepanjang 1: pangkal di (0,0), ujung di (1,0). [half] = separuh bawah saja, untuk sisi gelap. */
private fun leafPath(kind: LeafKind, half: Boolean) = PlantShapes.path(kind.name + half) {
    val w = kind.half
    if (kind == LeafKind.HEART) {
        moveTo(0.1f, 0f)
        if (!half) { cubicTo(-0.14f, -0.3f, 0.12f, -0.58f, 0.44f, -0.42f); cubicTo(0.7f, -0.3f, 0.86f, -0.12f, 1f, 0f) } else lineTo(1f, 0f)
        cubicTo(0.86f, 0.12f, 0.7f, 0.3f, 0.44f, 0.42f)
        cubicTo(0.12f, 0.58f, -0.14f, 0.3f, 0.1f, 0f)
    } else {
        moveTo(0f, 0f)
        if (!half) cubicTo(0.18f, -w * 1.25f, 0.62f, -w * 1.2f, 1f, 0f) else lineTo(1f, 0f)
        cubicTo(0.62f, w * 1.2f, 0.18f, w * 1.25f, 0f, 0f)
    }
    close()
}

private val VeinStroke = Stroke(0.022f, cap = StrokeCap.Round)
private fun veinPath(kind: LeafKind) = PlantShapes.path("vein" + kind.name) {
    moveTo(if (kind == LeafKind.HEART) 0.12f else 0.04f, 0f); lineTo(0.9f, 0f)
    if (kind == LeafKind.HEART || kind == LeafKind.BROAD) for (k in 0..1) {
        val x = 0.26f + k * 0.24f
        moveTo(x, 0f); lineTo(x + 0.17f, -kind.half * 0.55f)
        moveTo(x, 0f); lineTo(x + 0.17f, kind.half * 0.55f)
    }
}

private fun DrawScope.leafAt(f: PlantFrame, kind: LeafKind, at: Offset, length: Float, angle: Float, flip: Boolean = false, vein: Boolean = true, light: Float = 0f) {
    if (length < 0.6f) return
    val a = droop(angle, f.wilt)
    withTransform({ translate(at.x, at.y); rotate(a, Offset.Zero); scale(length, if (flip) -length else length, Offset.Zero) }) {
        drawPath(leafPath(kind, false), if (light > 0f) lerp(f.leaf, f.look.vein, light) else f.leaf)
        drawPath(leafPath(kind, true), f.leafDark)
        if (vein) drawPath(veinPath(kind), f.look.vein.copy(alpha = 0.65f), style = VeinStroke)
    }
}

/** Layu: sudut ditarik ke arah jatuh (90 derajat), lewat sisi terdekat. */
private fun droop(angle: Float, wilt: Float): Float {
    if (wilt <= 0f) return angle
    var d = (90f - angle) % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return angle + d * wilt * 0.55f
}

private fun flutter(f: PlantFrame, i: Int): Float = if (f.loops) sin(f.phase * 2 * PI * 3 + i * 1.7).toFloat() * 2.2f + f.wind * 2f else 0f

/** Batang kubik dari tanah. Titik ujung ikut angin; layu menunduk. */
private class Stalk(val a: Offset, val b: Offset, val c: Offset, val d: Offset) {
    fun at(t: Float): Offset {
        val u = 1 - t
        val p = u * u * u; val q = 3 * u * u * t; val r = 3 * u * t * t; val s = t * t * t
        return Offset(p * a.x + q * b.x + r * c.x + s * d.x, p * a.y + q * b.y + r * c.y + s * d.y)
    }
    fun angle(t: Float): Float {
        val p = at((t - 0.02f).coerceAtLeast(0f)); val q = at((t + 0.02f).coerceAtMost(1f))
        return Math.toDegrees(atan2((q.y - p.y).toDouble(), (q.x - p.x).toDouble())).toFloat()
    }
}

/** [lean] = condong akhir (px), [bow] = lengkung di tengah (px). */
private fun stalk(f: PlantFrame, g: Geo, from: Offset, height: Float, lean: Float, bow: Float = 0f): Stalk {
    val push = (f.wind * 0.02f + f.wobble * 0.0028f) * height
    val sag = f.wilt * height
    val top = Offset(from.x + lean + push + sag * 0.1f * (if (lean < 0) -1 else 1), from.y - height + sag * 0.2f)
    return Stalk(from, Offset(from.x + bow, from.y - height * 0.36f), Offset(from.x + lean * 0.55f + bow + push * 0.5f, from.y - height * (0.74f + 0.1f * f.wilt)), top)
}

private fun DrawScope.drawStalk(s: Stalk, w0: Float, w1: Float, color: Color, upTo: Float = 1f) {
    var prev = s.a
    for (i in 1..14) {
        val t = i / 14f * upTo
        val p = s.at(t)
        drawLine(color, prev, p, w0 + (w1 - w0) * t, StrokeCap.Round)
        prev = p
    }
}

private fun polar(c: Offset, r: Float, deg: Float) = Offset(c.x + r * cos(deg * PI / 180).toFloat(), c.y + r * sin(deg * PI / 180).toFloat())

/** Bunga lima kelopak membulat, dilihat dari depan. */
private fun DrawScope.smallFlower(f: PlantFrame, c: Offset, r: Float, turn: Float, open: Float) {
    if (r * open < 0.8f) return
    val petal = PlantShapes.path("petal5") { moveTo(0f, 0f); cubicTo(0.1f, -0.46f, 0.72f, -0.58f, 0.92f, -0.16f); lineTo(0.84f, 0f); lineTo(0.92f, 0.16f); cubicTo(0.72f, 0.58f, 0.1f, 0.46f, 0f, 0f); close() }
    for (k in 0 until 5) withTransform({ translate(c.x, c.y); rotate(turn + k * 72f, Offset.Zero); scale(r * open, r * open, Offset.Zero) }) {
        drawPath(petal, if (k % 2 == 0) f.petal else lerp(f.petal, f.petalDark, 0.3f))
    }
    drawCircle(f.look.heart, r * 0.17f, c)
}

// ---------------------------------------------------------------------- lapisan

internal fun DrawScope.drawPlantLayer(f: PlantFrame, layer: PlantLayer) {
    val g = geoOf(f.scene)
    when (layer) {
        PlantLayer.BACK -> if (f.scene) drawBack(f, g)
        PlantLayer.PLANT -> {
            drawPlant(f, g)
            if (f.loops && f.stage >= 6 && f.wilt == 0f && f.scene) drawFallingPetals(f, g)
            if (f.water < 1f) drawRain(f, g)
            if (f.celebrate < 1f) drawBurst(f, g)
        }
    }
}

private class Sky(val paper: Color, val disc: Color)

private val Dawn = Sky(Color(0xFFEFE2D2), Color(0xFFE6B898))
private val Day = Sky(Color(0xFFE2E7D6), Color(0xFFF1E4BC))
private val Dusk = Sky(Color(0xFFEAD3C1), Color(0xFFD58D6B))
private val NightSky = Sky(Color(0xFF26302D), Color(0xFFD5D3BF))

/** Kertas berwarna jamnya, dengan matahari atau bulan sebagai satu bidang bulat. */
private fun DrawScope.drawBack(f: PlantFrame, g: Geo) {
    val sky = when (f.hour) { in 5..7 -> Dawn; in 8..15 -> Day; in 16..18 -> Dusk; else -> NightSky }
    val night = sky === NightSky
    val paper = if (f.dark && !night) lerp(sky.paper, Color(0xFF20261F), 0.84f) else sky.paper
    val disc = if (f.dark && !night) lerp(sky.disc, Color(0xFF20261F), 0.55f) else if (night) lerp(sky.disc, paper, 0.25f) else sky.disc
    drawRect(paper)
    val r = g.s * (if (night) 0.13f else 0.27f)
    val at = if (night) Offset(size.width * 0.76f, size.height * 0.22f) else Offset(g.cx + g.s * 0.2f, g.ground - g.s * 0.52f)
    drawCircle(disc, r, at)
    if (night) drawCircle(paper, r * 0.92f, Offset(at.x - r * 0.42f, at.y - r * 0.16f))
    drawSky(f, g, paper, night)
    val soil = lerp(paper, if (night || f.dark) Color(0xFF0F1411) else Color(0xFF8B8A66), if (night || f.dark) 0.45f else 0.24f)
    drawRect(soil, Offset(0f, g.ground), Size(size.width, size.height - g.ground))
    // Batu kecil di tanah, dan beberapa helai rumput di garisnya.
    val stone = lerp(soil, if (night || f.dark) Color(0xFF9AA394) else Color(0xFFFBFAF5), 0.22f)
    listOf(0.13f to 0.022f, 0.17f to 0.013f, 0.8f to 0.018f, 0.91f to 0.012f).forEachIndexed { i, (x, r) ->
        drawOval(stone, Offset(size.width * x, g.ground + g.s * (0.022f + 0.018f * (i % 2))), Size(g.s * r * 2, g.s * r * 1.2f))
    }
    val blade = lerp(soil, f.look.leafDark, 0.5f)
    for (i in 0 until 9) {
        val x = size.width * ((i * 0.618f + 0.13f) % 1f)
        if (abs(x - g.cx) < g.s * 0.1f) continue
        val h = g.s * (0.02f + 0.018f * (i % 3))
        for (k in -1..1) drawLine(blade, Offset(x, g.ground), Offset(x + k * h * 0.45f, g.ground - h * (1f - 0.2f * abs(k))), g.s * 0.005f, StrokeCap.Round)
    }
}

/** v3.0: bukit jauh, awan siang hari, dan bintang malam. Semuanya bidang polos yang tenang, tidak ikut bergerak. */
private fun DrawScope.drawSky(f: PlantFrame, g: Geo, paper: Color, night: Boolean) {
    if (night) {
        val star = lerp(paper, Color(0xFFE9E6D4), 0.62f)
        for (i in 0 until 20) {
            val x = size.width * ((i * 0.7549f + 0.07f) % 1f)
            val y = g.ground * (0.05f + 0.5f * ((i * 0.5698f + 0.2f) % 1f))
            // Tidak menimpa bulan.
            if (abs(x - size.width * 0.76f) < g.s * 0.2f && abs(y - size.height * 0.22f) < g.s * 0.2f) continue
            drawCircle(star, g.s * (0.0035f + 0.0022f * (i % 3)), Offset(x, y), alpha = 0.55f + 0.15f * (i % 3))
        }
    } else {
        val cloud = lerp(paper, if (f.dark) Color(0xFFB8BFAE) else Color(0xFFFDFCF6), if (f.dark) 0.1f else 0.7f)
        fun cloud(x: Float, y: Float, w: Float) {
            drawRoundRect(cloud, Offset(x - w / 2, y), Size(w, w * 0.2f), androidx.compose.ui.geometry.CornerRadius(w * 0.1f))
            drawCircle(cloud, w * 0.15f, Offset(x - w * 0.12f, y + w * 0.05f))
            drawCircle(cloud, w * 0.2f, Offset(x + w * 0.12f, y + w * 0.02f))
        }
        cloud(size.width * 0.17f, g.ground * 0.2f, g.s * 0.24f)
        cloud(size.width * 0.86f, g.ground * 0.13f, g.s * 0.17f)
    }
    // Dua punggung bukit; yang jauh lebih pucat.
    val tint = if (night || f.dark) Color(0xFF0F1411) else f.look.leaf
    fun ridge(up: Float, shift: Float, color: Color) = drawPath(Path().apply {
        val y = g.ground
        moveTo(0f, y)
        lineTo(0f, y - up * 0.7f)
        cubicTo(size.width * (0.18f + shift), y - up * 1.5f, size.width * (0.34f + shift), y - up * 0.2f, size.width * 0.55f, y - up * 0.6f)
        cubicTo(size.width * (0.72f - shift), y - up * 1.1f, size.width * (0.86f - shift), y - up * 1.25f, size.width, y - up * 0.5f)
        lineTo(size.width, y); close()
    }, color)
    ridge(g.s * 0.17f, 0f, lerp(paper, tint, if (night || f.dark) 0.16f else 0.1f))
    ridge(g.s * 0.1f, 0.1f, lerp(paper, tint, if (night || f.dark) 0.3f else 0.18f))
}

private fun DrawScope.drawPlant(f: PlantFrame, g: Geo) {
    val base = Offset(g.cx, g.ground)
    drawMound(f, g)
    when {
        f.stage <= 0 -> drawSeed(f, g)
        f.stage == 1 -> drawCotyledon(f, g, base)
        else -> when (f.species % PlantLooks.size) {
            0 -> drawHeartleaf(f, g, base)
            1 -> drawCactus(f, g, base)
            2 -> drawCitrus(f, g, base)
            3 -> drawSakura(f, g, base)
            4 -> drawLavender(f, g, base)
            else -> drawSunflower(f, g, base)
        }
    }
}

/** Gundukan tanah kecil, supaya tanaman tidak terlihat menempel di garis. */
private fun DrawScope.drawMound(f: PlantFrame, g: Geo) {
    val soil = if (f.dark || f.scene && (f.hour >= 19 || f.hour < 5)) Color(0xFF5B4B3B) else Color(0xFF8A7259)
    val mound = PlantShapes.path("mound") { moveTo(-1f, 0f); cubicTo(-0.62f, -0.04f, -0.5f, -0.3f, 0f, -0.3f); cubicTo(0.5f, -0.3f, 0.62f, -0.04f, 1f, 0f); close() }
    val w = g.s * (0.1f + 0.05f * f.tall)
    withTransform({ translate(g.cx, g.ground + 0.5f); scale(w, w, Offset.Zero) }) { drawPath(mound, soil) }
}

private fun DrawScope.drawSeed(f: PlantFrame, g: Geo) {
    val c = Offset(g.cx, g.ground - g.s * 0.036f)
    val r = g.s * 0.03f
    withTransform({ translate(c.x, c.y); rotate(-24f, Offset.Zero) }) {
        drawOval(Color(0xFFB98F5E), Offset(-r * 1.35f, -r), Size(r * 2.7f, r * 2f))
        drawOval(Color(0xFFD9B98A), Offset(-r * 0.9f, -r * 0.72f), Size(r * 1.1f, r * 0.7f))
    }
}

private fun DrawScope.drawCotyledon(f: PlantFrame, g: Geo, base: Offset) {
    val s = stalk(f, g, base, g.s * 0.13f, g.s * 0.012f)
    drawStalk(s, g.s * 0.014f, g.s * 0.011f, f.look.stem)
    leafAt(f, LeafKind.ROUND, s.d, g.s * 0.085f, -28f + flutter(f, 0), vein = false)
    leafAt(f, LeafKind.ROUND, s.d, g.s * 0.078f, -154f + flutter(f, 1), flip = true, vein = false, light = 0.25f)
}

// ---------------------------------------------------------------------- jenis tanaman

/** Rambatan berdaun hati; bunganya kecil bergerombol di ketiak daun atas. */
private fun DrawScope.drawHeartleaf(f: PlantFrame, g: Geo, base: Offset) {
    fun vine(height: Float, lean: Float, bow: Float, seed: Int, big: Float) {
        val s = stalk(f, g, base, height, lean, bow)
        drawStalk(s, g.s * 0.018f * big, g.s * 0.009f, f.look.stem)
        val n = (2 + f.tall * 5.2f * big).toInt()
        for (i in 0 until n) {
            val t = 0.26f + 0.7f * i / (n - 1).coerceAtLeast(1)
            val right = (i + seed) % 2 == 0
            val at = s.at(t)
            val reach = g.s * 0.045f * (1.25f - t * 0.5f)
            val tip = Offset(at.x + (if (right) reach else -reach), at.y - reach * 0.75f)
            drawLine(f.look.stem, at, tip, g.s * 0.007f, StrokeCap.Round)
            val fresh = ((f.tall * 1.25f - t * 0.55f) / 0.5f).coerceIn(0.35f, 1f)
            leafAt(f, LeafKind.HEART, tip, g.s * 0.175f * (1.12f - t * 0.42f) * fresh * (0.75f + 0.25f * big), (if (right) 14f - 34f * t else 166f + 34f * t) + flutter(f, i + seed), flip = !right, light = 0.18f * t)
            if (f.flower > 0f && t > 0.5f && i % 2 == 0) for (k in 0 until 3) {
                val c = Offset(tip.x + g.s * 0.034f * (k - 1), tip.y - g.s * (0.03f + 0.022f * (k % 2)))
                smallFlower(f, c, g.s * 0.032f, i * 31f + k * 24f, f.flower)
            }
        }
        leafAt(f, LeafKind.HEART, s.d, g.s * 0.09f, s.angle(1f) + flutter(f, 9), light = 0.35f)
    }
    val h = g.maxH * f.tall
    if (f.tall > 0.45f) vine(h * 0.68f, -g.s * 0.25f * f.tall, -g.s * 0.02f, 1, 0.8f)
    if (f.tall > 0.55f) vine(h * 0.6f, g.s * 0.28f * f.tall, g.s * 0.03f, 4, 0.75f)
    vine(h * 0.92f, g.s * 0.05f, -g.s * 0.045f, 0, 1f)
}

private fun DrawScope.capsule(color: Color, a: Offset, b: Offset, w: Float) = drawLine(color, a, b, w, StrokeCap.Round)

/** Kaktus berusuk; bunga senja mekar di pucuknya. */
private fun DrawScope.drawCactus(f: PlantFrame, g: Geo, base: Offset) {
    val h = g.maxH * (0.16f + 0.6f * f.tall)
    val w = g.s * (0.09f + 0.12f * f.tall)
    val lean = (f.wind * 0.006f + f.wobble * 0.0012f) * h + f.wilt * w * 0.5f
    fun trunk(a: Offset, b: Offset, width: Float) {
        capsule(f.leafDark, a, b, width)
        capsule(f.leaf, Offset(a.x - width * 0.09f, a.y), Offset(b.x - width * 0.09f, b.y), width * 0.8f)
        for (k in -1..1) {
            val x = k * width * 0.25f - width * 0.06f
            drawLine(f.look.vein.copy(alpha = 0.55f), Offset(a.x + x, a.y - width * 0.1f), Offset(b.x + x * 0.82f, b.y - width * (0.2f - 0.12f * abs(k))), g.s * 0.005f, StrokeCap.Round)
        }
        // Duri: tiga garis pendek di tiap simpul rusuk.
        val n = ((a.y - b.y) / (g.s * 0.07f)).toInt().coerceAtLeast(1)
        for (i in 0..n) for (k in -1..1) {
            val t = (i + 0.5f * abs(k)) / (n + 0.5f)
            val x = a.x + (b.x - a.x) * t + k * width * 0.25f * (1f - 0.18f * t) - width * 0.06f
            val y = a.y + (b.y - a.y) * t
            val l = g.s * 0.011f
            for (m in -1..1) drawLine(Color(0xFFF3EEDC), Offset(x, y), Offset(x + m * l, y - l * (1f - 0.35f * abs(m))), g.s * 0.0035f, StrokeCap.Round)
        }
    }
    val foot = Offset(base.x, base.y - w * 0.42f)
    val top = Offset(base.x + lean, base.y - h)
    fun arm(side: Float, at: Float, up: Float, grown: Float) {
        if (grown <= 0f) return
        val aw = w * 0.52f
        val from = Offset(foot.x + (top.x - foot.x) * at, foot.y + (top.y - foot.y) * at)
        val elbow = Offset(from.x + side * w * 0.98f * grown, from.y - aw * 0.1f)
        capsule(f.leafDark, from, elbow, aw * 0.96f)
        trunk(elbow, Offset(elbow.x + lean * 0.5f, elbow.y - h * up * grown), aw)
        if (f.flower > 0f) cactusFlower(f, Offset(elbow.x + lean * 0.5f, elbow.y - h * up * grown - aw * 0.42f), g.s * 0.055f * f.flower)
    }
    arm(1f, 0.34f, 0.3f, ((f.tall - 0.5f) / 0.3f).coerceIn(0f, 1f))
    arm(-1f, 0.5f, 0.24f, ((f.tall - 0.68f) / 0.27f).coerceIn(0f, 1f))
    trunk(foot, top, w)
    if (f.flower > 0f) cactusFlower(f, Offset(top.x, top.y - w * 0.44f), g.s * 0.1f * f.flower)
}

private fun DrawScope.cactusFlower(f: PlantFrame, c: Offset, r: Float) {
    val petal = PlantShapes.path("cactusPetal") { moveTo(0f, 0f); cubicTo(0.3f, -0.26f, 0.7f, -0.2f, 1f, 0f); cubicTo(0.7f, 0.2f, 0.3f, 0.26f, 0f, 0f); close() }
    for (row in 0..1) for (k in 0 until 7 - row * 2) {
        val spread = 150f - row * 50f
        val a = -90f - spread / 2 + spread * k / (6f - row * 2)
        val len = r * (1f - 0.12f * row)
        withTransform({ translate(c.x, c.y + r * 0.12f); rotate(a, Offset.Zero); scale(len, len, Offset.Zero) }) { drawPath(petal, if (row == 0) f.petalDark else f.petal) }
    }
    for (k in -1..1) drawCircle(f.look.heart, r * 0.08f, Offset(c.x + k * r * 0.16f, c.y - r * (0.5f - 0.08f * abs(k))))
}

/** Pohon jeruk kecil bertajuk bulat: bunga putih dulu, lalu buah. */
private fun DrawScope.drawCitrus(f: PlantFrame, g: Geo, base: Offset) {
    val h = g.maxH * f.tall * 0.92f
    val s = stalk(f, g, base, h * 0.62f, g.s * 0.02f, -g.s * 0.025f)
    drawStalk(s, g.s * (0.018f + 0.022f * f.tall), g.s * (0.01f + 0.01f * f.tall), f.look.stem)
    val crown = Offset(s.d.x, s.d.y - h * 0.08f)
    val rx = g.s * 0.33f * f.tall
    val ry = h * 0.36f
    for (k in 0..2) {
        val to = Offset(crown.x + rx * (0.5f * (k - 1)), crown.y - ry * (0.35f + 0.25f * (k % 2)))
        drawLine(f.look.stem, s.at(0.82f), to, g.s * 0.011f * (0.6f + 0.6f * f.tall), StrokeCap.Round)
    }
    val n = (6 + 34 * f.tall * f.tall).toInt()
    val len = g.s * (0.1f + 0.035f * f.tall)
    // Daun disusun spiral matahari: rata tanpa terlihat berbaris. Yang luar dulu, yang tengah di atasnya.
    for (i in n - 1 downTo 0) {
        val rad = kotlin.math.sqrt((i + 0.5f) / n)
        val a = i * 137.5f
        val c = Offset(crown.x + rx * rad * cos(a * PI / 180).toFloat() * 0.92f, crown.y - ry * 0.1f + ry * rad * sin(a * PI / 180).toFloat() * 0.88f)
        val out = Math.toDegrees(atan2((c.y - crown.y - ry * 0.5f).toDouble(), (c.x - crown.x).toDouble())).toFloat()
        leafAt(f, LeafKind.ROUND, polar(c, -len * 0.45f, out), len, out + (i % 3 - 1) * 16f + flutter(f, i), flip = i % 2 == 0, light = if (c.y < crown.y - ry * 0.2f) 0.22f else 0f)
    }
    if (f.flower <= 0f) return
    val fruit = ((f.flower - 0.7f) / 0.3f).coerceIn(0f, 1f)
    for (i in 0 until 9) {
        val a = i * 137.5f + 40f
        val rad = 0.3f + 0.58f * ((i * 0.37f) % 1f)
        val c = Offset(crown.x + rx * rad * cos(a * PI / 180).toFloat(), crown.y + ry * (rad * sin(a * PI / 180).toFloat() * 0.8f + 0.02f))
        if (i % 3 != 2 && fruit > 0f) {
            val r = g.s * 0.042f * (0.5f + 0.5f * fruit)
            drawCircle(lerp(lerp(f.look.leaf, f.look.heart, fruit), DryPetal, f.wilt * 0.5f), r, c)
            drawCircle(Color.White.copy(alpha = 0.28f), r * 0.24f, Offset(c.x - r * 0.34f, c.y - r * 0.36f))
            drawCircle(f.leafDark, r * 0.14f, Offset(c.x, c.y - r * 0.86f))
        } else smallFlower(f, c, g.s * 0.04f, a, f.flower)
    }
}

/** Sakura berbatang liuk: dahan kosong dan tunas daun, lalu gumpalan bunga. */
private fun DrawScope.drawSakura(f: PlantFrame, g: Geo, base: Offset) {
    val h = g.maxH * f.tall * 0.9f
    val push = (f.wind * 0.018f + f.wobble * 0.0024f) * h
    val sag = f.wilt * h * 0.1f
    val trunk = Stalk(base, Offset(base.x - g.s * 0.1f * f.tall, base.y - h * 0.34f), Offset(base.x + g.s * 0.13f * f.tall, base.y - h * 0.52f), Offset(base.x - g.s * 0.04f + push, base.y - h * 0.86f + sag))
    val w = g.s * (0.016f + 0.032f * f.tall)
    drawStalk(trunk, w, w * 0.3f, f.look.stem)
    fun branch(at: Float, side: Float, length: Float, rise: Float, seed: Int) {
        val grown = ((f.tall - at * 0.5f) / 0.45f).coerceIn(0f, 1f)
        if (grown <= 0.05f) return
        val a = trunk.at(at)
        val l = g.s * length * grown * f.tall
        val b = Stalk(a, Offset(a.x + side * l * 0.35f, a.y - l * rise * 0.15f), Offset(a.x + side * l * 0.65f, a.y - l * rise * 0.8f), Offset(a.x + side * l + push * 0.7f, a.y - l * rise + sag))
        drawStalk(b, w * 0.5f, w * 0.18f, f.look.stem)
        cluster(f, g, b, seed)
    }
    branch(0.42f, 1f, 0.4f, 0.55f, 1)
    branch(0.56f, -1f, 0.36f, 0.5f, 5)
    branch(0.72f, 1f, 0.3f, 0.75f, 9)
    branch(0.84f, -1f, 0.24f, 0.8f, 13)
    cluster(f, g, Stalk(trunk.at(0.8f), trunk.at(0.87f), trunk.at(0.93f), trunk.d), 17)
}

private fun DrawScope.cluster(f: PlantFrame, g: Geo, b: Stalk, seed: Int) {
    if (f.flower <= 0f) {
        for (i in 0 until 4) {
            val t = 0.35f + 0.65f * i / 3f
            leafAt(f, LeafKind.LANCE, b.at(t), g.s * 0.075f * (0.6f + 0.4f * f.tall), b.angle(t) + (if (i % 2 == 0) -48f else 46f) + flutter(f, i + seed), flip = i % 2 == 0, light = 0.2f)
        }
        return
    }
    for (i in 0 until 8) {
        val t = 0.3f + 0.72f * i / 7f
        val c = b.at(t.coerceAtMost(1f))
        val o = polar(c, g.s * 0.032f * (0.5f + (i * 0.43f + seed * 0.17f) % 1f), i * 137.5f + seed * 40f)
        if (i % 4 == 1) leafAt(f, LeafKind.LANCE, c, g.s * 0.05f, b.angle(t) + 50f, vein = false, light = 0.3f)
        smallFlower(f, o, g.s * (0.036f + 0.01f * (i % 3) / 2f), i * 53f + seed * 19f, f.flower)
    }
}

/** Rumpun lavender: daun sempit keperakan di bawah, bulir ungu di ujung tangkai. */
private fun DrawScope.drawLavender(f: PlantFrame, g: Geo, base: Offset) {
    val n = (3 + f.tall * 6.2f).toInt()
    val h = g.maxH * f.tall
    for (i in 0 until n) {
        // Dari luar ke tengah, jadi tangkai tengah yang paling tinggi ada di depan.
        val k = if (i % 2 == 0) (n - 1 - i) else -(n - 1 - i)
        val x = k / (n - 1).coerceAtLeast(1).toFloat()
        val s = stalk(f, g, Offset(base.x + x * g.s * 0.035f, base.y - 1f), h * (0.94f - 0.3f * x * x - 0.07f * (i % 3)), x * g.s * 0.34f * f.tall, -x * g.s * 0.01f)
        drawStalk(s, g.s * 0.01f, g.s * 0.007f, f.look.stem)
        for (j in 0 until 3) {
            val t = 0.1f + 0.13f * j
            leafAt(f, LeafKind.NARROW, s.at(t), g.s * 0.17f * (0.5f + 0.5f * f.tall), s.angle(t) + (if ((i + j) % 2 == 0) 26f else -26f) + flutter(f, i + j), vein = false, light = 0.15f * j)
        }
        val bud = if (f.flower > 0f) f.flower else ((f.tall - 0.5f) / 0.2f).coerceIn(0f, 1f) * 0.35f
        if (bud <= 0f) continue
        val rows = 7
        for (r in 0 until rows) {
            val t = 0.66f + 0.34f * r / (rows - 1)
            val p = s.at(t)
            val size = g.s * 0.021f * bud * (1.15f - 0.75f * r / rows)
            val a = s.angle(t)
            val tone = if (f.flower > 0f) (if (r % 2 == 0) f.petal else f.petalDark) else lerp(f.leaf, f.petalDark, 0.35f)
            for (side in -1..1) {
                val o = polar(p, size * 1.05f * abs(side), a + 90f * side)
                withTransform({ translate(o.x, o.y); rotate(a + side * 28f, Offset.Zero) }) { drawOval(if (side == 0) lerp(tone, f.look.heart, 0.35f) else tone, Offset(-size * 0.6f, -size * 0.62f), Size(size * 2.1f, size * 1.24f)) }
            }
        }
    }
}

/** Bunga matahari: satu batang tegap, daun lebar, kepala besar yang menunduk sedikit. */
private fun DrawScope.drawSunflower(f: PlantFrame, g: Geo, base: Offset) {
    val h = g.maxH * f.tall * 0.86f
    val s = stalk(f, g, base, h, g.s * 0.035f, -g.s * 0.03f)
    drawStalk(s, g.s * (0.014f + 0.018f * f.tall), g.s * (0.01f + 0.012f * f.tall), f.look.stem)
    val n = (2 + f.tall * 4.4f).toInt()
    for (i in 0 until n) {
        val t = 0.2f + 0.62f * i / (n - 1).coerceAtLeast(1)
        val right = i % 2 == 0
        leafAt(f, LeafKind.BROAD, s.at(t), g.s * 0.26f * (1.05f - 0.5f * t) * (0.45f + 0.55f * f.tall), (if (right) -18f - 14f * t else 198f + 14f * t) + flutter(f, i), flip = !right, light = 0.15f * t)
    }
    val c = Offset(s.d.x, s.d.y - g.s * 0.01f + f.wilt * g.s * 0.04f)
    if (f.flower <= 0f) {
        if (f.tall < 0.42f) { leafAt(f, LeafKind.BROAD, c, g.s * 0.09f, -62f, light = 0.3f); leafAt(f, LeafKind.BROAD, c, g.s * 0.09f, -122f, flip = true, light = 0.15f); return }
        // Kuncup hijau, ujung kelopaknya mulai mengintip.
        val r = g.s * 0.05f * f.tall
        for (k in 0 until 5) leafAt(f, LeafKind.LANCE, c, r * 1.9f, -90f + (k - 2) * 26f, vein = false, light = 0.12f * (k % 2))
        return
    }
    val r = g.s * 0.2f * (0.55f + 0.45f * f.flower)
    val petal = PlantShapes.path("sunPetal") { moveTo(0.25f, 0f); cubicTo(0.42f, -0.17f, 0.78f, -0.15f, 1f, 0f); cubicTo(0.78f, 0.15f, 0.42f, 0.17f, 0.25f, 0f); close() }
    for (row in 0..1) for (k in 0 until 16) {
        val a = k * 22.5f + row * 11.25f + f.wind * 1.5f
        val len = r * (1f - 0.12f * row)
        withTransform({ translate(c.x, c.y); rotate(a, Offset.Zero); scale(len, len, Offset.Zero) }) { drawPath(petal, if (row == 0) f.petalDark else f.petal) }
    }
    val heart = r * 0.42f
    drawCircle(f.look.heart, heart, c)
    val seedTone = lerp(f.look.heart, f.look.petal, 0.4f)
    for (i in 1 until 26) drawCircle(seedTone, heart * 0.05f, polar(c, heart * 0.88f * kotlin.math.sqrt(i / 26f), i * 137.5f))
}

// ---------------------------------------------------------------------- gerak sesaat

/** Dua tiga kelopak melayang turun saat mekar penuh. */
private fun DrawScope.drawFallingPetals(f: PlantFrame, g: Geo) {
    val petal = PlantShapes.path("fall") { moveTo(-0.5f, 0f); cubicTo(-0.2f, -0.42f, 0.3f, -0.36f, 0.5f, 0f); cubicTo(0.3f, 0.3f, -0.2f, 0.34f, -0.5f, 0f); close() }
    for (i in 0 until 3) {
        val t = (f.phase + i / 3f) % 1f
        val x = g.cx + g.s * ((i - 1) * 0.2f + 0.05f * sin(t * 9 + i).toFloat())
        val y = g.ground - g.maxH * 0.7f * (1f - t)
        val r = g.s * 0.02f
        val a = (if (t < 0.1f) t / 0.1f else if (t > 0.85f) (1f - t) / 0.15f else 1f).coerceIn(0f, 1f)
        withTransform({ translate(x, y); rotate(t * 260f + i * 70f, Offset.Zero); scale(r, r, Offset.Zero) }) { drawPath(petal, f.petal.copy(alpha = 0.85f * a)) }
    }
}

/** Disiram: tirai titik air singkat, lalu tanah menggelap dan merekah. */
private fun DrawScope.drawRain(f: PlantFrame, g: Geo) {
    val water = Color(0xFF7FA9B8)
    val fall = (f.water / 0.75f).coerceAtMost(1f)
    for (i in 0 until 20) {
        val delay = (i * 0.37f) % 0.45f
        val t = ((fall - delay) / 0.55f)
        if (t <= 0f || t >= 1f) continue
        val x = g.cx + g.s * (((i * 0.618f) % 1f) - 0.5f) * 0.56f
        val y = g.ground - g.maxH * (1f - t * t)
        drawLine(water.copy(alpha = 0.8f * (1f - t * 0.4f)), Offset(x, y), Offset(x, y + g.s * 0.03f), g.s * 0.008f, StrokeCap.Round)
    }
    val ripple = ((f.water - 0.45f) / 0.55f).coerceIn(0f, 1f)
    if (ripple > 0f && ripple < 1f) for (k in 0..1) {
        val w = g.s * (0.12f + 0.3f * ripple) * (1f - 0.35f * k)
        drawOval(water.copy(alpha = 0.55f * (1f - ripple)), Offset(g.cx - w, g.ground - w * 0.12f), Size(w * 2, w * 0.24f), style = Stroke(g.s * 0.006f))
    }
}

/** Naik tahap: selingkar daun kecil membuka lalu luruh. */
private fun DrawScope.drawBurst(f: PlantFrame, g: Geo) {
    val t = f.celebrate
    val c = Offset(g.cx, g.ground - g.maxH * f.tall * 0.55f)
    val r = g.s * (0.14f + 0.3f * t)
    val fade = (1f - t).coerceIn(0f, 1f)
    for (k in 0 until 10) {
        val a = k * 36f + 18f
        val p = polar(c, r, a)
        withTransform({ translate(p.x, p.y); rotate(a, Offset.Zero); val l = g.s * 0.055f * sin(t * PI).toFloat().coerceAtLeast(0.05f); scale(l, l, Offset.Zero) }) {
            drawPath(leafPath(LeafKind.ROUND, false), (if (k % 2 == 0) f.look.leaf else f.look.petal).copy(alpha = fade))
        }
    }
}
