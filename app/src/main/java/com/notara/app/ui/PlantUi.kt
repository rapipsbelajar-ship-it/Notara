package com.notara.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.PlantMath
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.bounceClick
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * v2.4: tanaman di Jaga diri. Gambar dibuat sendiri dengan Canvas (tanpa aset luar),
 * bentuknya berubah per tahap tumbuh, warnanya memudar saat layu.
 */
private class Look(val leaf: Color, val leafDark: Color, val flower: Color, val center: Color, val form: Int)

private val Looks = listOf(
    Look(Color(0xFF3DBE6A), Color(0xFF23864A), Color(0xFFFF7AA8), Color(0xFFFFE08A), 0), // Daun Hati
    Look(Color(0xFF5FB58E), Color(0xFF3B8064), Color(0xFFFF9F45), Color(0xFFFFD36B), 1), // Kaktus Senja
    Look(Color(0xFF4CAF50), Color(0xFF2E7D32), Color(0xFFFFFFFF), Color(0xFFFF9800), 2), // Jeruk Mungil
    Look(Color(0xFF7CB87A), Color(0xFF6D4C41), Color(0xFFFFB7CF), Color(0xFFFF6FA0), 3), // Sakura Mini
    Look(Color(0xFF8DB38B), Color(0xFF5E8A5C), Color(0xFF9C7BEA), Color(0xFF7A55D6), 4), // Lavender
    Look(Color(0xFF58B35A), Color(0xFF357A38), Color(0xFFFFC928), Color(0xFF6D4C21), 5)  // Bunga Matahari
)

private val Wilted = Color(0xFFB59B5A)

/**
 * v2.4: animasi tanpa akhir (goyang tanaman, denyut alarm). Dimatikan oleh tes gambar layar
 * (Robolectric menunggu tampilan diam, dan animasi tanpa akhir membuatnya menunggu selamanya).
 */
object Motion {
    @Volatile
    var infinite: Boolean = true
}

@Composable
fun PlantCanvas(
    species: Int,
    growth: Float,
    stage: Int,
    wilt: Int,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    waterSignal: Int = 0
) {
    val look = Looks[species % Looks.size]
    val sway = if (animated && Motion.infinite) {
        val t = rememberInfiniteTransition(label = "plantSway")
        t.animateFloat(-1.6f, 1.6f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "sway").value
    } else 0f
    val wiltLevel by animateFloatAsState((wilt / PlantMath.WILT_DAYS.toFloat()).coerceIn(0f, 1f), label = "wilt")
    val shownGrowth by animateFloatAsState(growth, tween(900), label = "growth")
    // Tetesan air saat disiram (setiap kali hitungan siram bertambah).
    val drops = remember { Animatable(1f) }
    var lastSignal by remember { mutableStateOf(waterSignal) }
    LaunchedEffect(waterSignal) {
        if (waterSignal > lastSignal) {
            drops.snapTo(0f)
            drops.animateTo(1f, tween(1400, easing = LinearEasing))
        }
        lastSignal = waterSignal
    }
    Canvas(modifier) {
        drawPlant(look, shownGrowth, stage, wiltLevel, sway)
        if (drops.value < 1f) drawDrops(drops.value)
    }
}

private fun DrawScope.drawDrops(t: Float) {
    val color = Color(0xFF4FB3FF)
    for (i in 0 until 5) {
        val x = size.width * (0.35f + 0.075f * i)
        val y = size.height * (0.05f + t * 0.55f) + (i % 2) * 14f
        val a = (1f - t).coerceIn(0f, 1f)
        drawCircle(color.copy(alpha = a), radius = size.minDimension * 0.022f, center = Offset(x, y))
    }
}

private fun DrawScope.drawPlant(look: Look, growth: Float, stage: Int, wilt: Float, sway: Float) {
    val w = size.width
    val h = size.height
    val leaf = lerp(look.leaf, Wilted, wilt * 0.75f)
    val leafDark = lerp(look.leafDark, Wilted, wilt * 0.6f)
    val flower = lerp(look.flower, Color(0xFFC9B79C), wilt * 0.7f)

    // Pot tanah liat.
    val potTop = h * 0.74f
    val potW = w * 0.34f
    val pot = Path().apply {
        moveTo(w / 2 - potW / 2, potTop)
        lineTo(w / 2 + potW / 2, potTop)
        lineTo(w / 2 + potW * 0.38f, h * 0.98f)
        lineTo(w / 2 - potW * 0.38f, h * 0.98f)
        close()
    }
    drawPath(pot, Brush.verticalGradient(listOf(Color(0xFFD9774A), Color(0xFFB2552F)), startY = potTop, endY = h))
    drawRoundRect(Color(0xFFE38B5C), Offset(w / 2 - potW * 0.56f, potTop - h * 0.035f), Size(potW * 1.12f, h * 0.06f), androidx.compose.ui.geometry.CornerRadius(8f, 8f))
    drawOval(Color(0xFF5A3A25), Offset(w / 2 - potW * 0.48f, potTop - h * 0.03f), Size(potW * 0.96f, h * 0.035f))

    val base = Offset(w / 2, potTop - h * 0.015f)
    if (stage == 0) {
        // Biji kecil di tanah.
        drawOval(Color(0xFF8D6E4A), Offset(base.x - 10f, base.y - 12f), Size(20f, 13f))
        return
    }
    val maxH = h * 0.66f
    val stemH = maxH * (0.12f + 0.88f * growth)
    val droop = wilt * 18f

    withTransform({ rotate(sway + droop * 0.3f, base) }) {
        when (look.form) {
            1 -> drawCactus(base, stemH, leaf, leafDark, flower, look.center, stage, wilt)
            4 -> drawLavender(base, stemH, leaf, flower, stage, wilt)
            5 -> drawSunflower(base, stemH, leaf, leafDark, flower, look.center, stage, droop)
            else -> drawLeafy(base, stemH, leaf, leafDark, flower, look.center, stage, droop, look.form)
        }
    }
}

private fun DrawScope.leafShape(at: Offset, length: Float, angleDeg: Float, color: Color, heart: Boolean) {
    rotate(angleDeg, at) {
        val p = Path().apply {
            moveTo(at.x, at.y)
            if (heart) {
                cubicTo(at.x + length * 0.2f, at.y - length * 0.55f, at.x + length * 0.95f, at.y - length * 0.45f, at.x + length, at.y)
                cubicTo(at.x + length * 0.95f, at.y + length * 0.45f, at.x + length * 0.2f, at.y + length * 0.55f, at.x, at.y)
            } else {
                quadraticTo(at.x + length * 0.5f, at.y - length * 0.32f, at.x + length, at.y)
                quadraticTo(at.x + length * 0.5f, at.y + length * 0.32f, at.x, at.y)
            }
            close()
        }
        drawPath(p, color)
    }
}

private fun DrawScope.blossom(center: Offset, r: Float, petal: Color, middle: Color, petals: Int = 5) {
    for (i in 0 until petals) {
        val a = 2 * PI * i / petals
        drawCircle(petal, r * 0.55f, Offset(center.x + (cos(a) * r * 0.6f).toFloat(), center.y + (sin(a) * r * 0.6f).toFloat()))
    }
    drawCircle(middle, r * 0.38f, center)
}

/** Daun Hati, Jeruk Mungil, Sakura Mini: batang dengan daun bergantian. */
private fun DrawScope.drawLeafy(base: Offset, stemH: Float, leaf: Color, leafDark: Color, flower: Color, center: Color, stage: Int, droop: Float, form: Int) {
    val top = Offset(base.x, base.y - stemH)
    val stemColor = if (form == 3) Color(0xFF7B5142) else leafDark
    drawLine(stemColor, base, top, strokeWidth = if (form == 3) 9f else 6f, cap = StrokeCap.Round)
    val leaves = when (stage) { 1 -> 2; 2 -> 4; 3 -> 6; 4 -> 9; else -> 11 }
    val leafLen = size.minDimension * (0.10f + 0.05f * (stage.coerceAtMost(4) / 4f))
    for (i in 0 until leaves) {
        val f = (i + 1f) / (leaves + 1f)
        val p = Offset(base.x, base.y - stemH * f)
        val right = i % 2 == 0
        val ang = (if (right) -28f else 208f) + (if (right) droop else -droop)
        leafShape(p, leafLen * (1.1f - f * 0.35f), ang, if (i % 3 == 0) leafDark else leaf, heart = form == 0)
    }
    // Pucuk.
    leafShape(top, leafLen * 0.8f, -70f + droop, leaf, form == 0)
    leafShape(top, leafLen * 0.8f, 250f - droop, leaf, form == 0)
    if (form == 3 && stage >= 3) {
        // Cabang sakura.
        val b1 = Offset(base.x, base.y - stemH * 0.6f)
        val e1 = Offset(b1.x + stemH * 0.32f, b1.y - stemH * 0.22f)
        val e2 = Offset(b1.x - stemH * 0.3f, b1.y - stemH * 0.28f)
        drawLine(stemColor, b1, e1, strokeWidth = 6f, cap = StrokeCap.Round)
        drawLine(stemColor, b1, e2, strokeWidth = 6f, cap = StrokeCap.Round)
        if (stage >= 5) listOf(e1, e2, top).forEachIndexed { i, o ->
            blossom(o, size.minDimension * 0.05f, flower, center)
            blossom(Offset(o.x + 16f * (if (i % 2 == 0) 1 else -1), o.y + 14f), size.minDimension * 0.035f, flower, center)
        }
    }
    if (stage >= 5 && form != 3) {
        val r = size.minDimension * (if (stage >= 6) 0.06f else 0.045f)
        if (form == 2) {
            // Jeruk: bunga putih lalu buah oranye saat mekar penuh.
            val spots = listOf(0.45f, 0.62f, 0.78f)
            spots.forEachIndexed { i, f ->
                val o = Offset(base.x + (if (i % 2 == 0) 1 else -1) * size.minDimension * 0.09f, base.y - stemH * f)
                if (stage >= 6) drawCircle(Color(0xFFFF9800), r, o) else blossom(o, r, flower, center)
            }
        } else {
            blossom(top, r * 1.25f, flower, center, petals = 6)
            if (stage >= 6) {
                blossom(Offset(base.x + size.minDimension * 0.1f, base.y - stemH * 0.62f), r, flower, center)
                blossom(Offset(base.x - size.minDimension * 0.1f, base.y - stemH * 0.48f), r, flower, center)
            }
        }
    }
}

private fun DrawScope.drawCactus(base: Offset, stemH: Float, body: Color, dark: Color, flower: Color, center: Color, stage: Int, wilt: Float) {
    val bw = size.minDimension * (0.09f + 0.05f * (stage / 6f))
    val h = stemH * 0.85f
    drawRoundRect(body, Offset(base.x - bw / 2, base.y - h), Size(bw, h), androidx.compose.ui.geometry.CornerRadius(bw / 2, bw / 2))
    for (i in -1..1) {
        drawLine(dark.copy(alpha = 0.5f), Offset(base.x + i * bw * 0.25f, base.y - h + bw * 0.4f), Offset(base.x + i * bw * 0.25f, base.y - 6f), strokeWidth = 2f)
    }
    if (stage >= 3) {
        val armH = h * 0.32f
        val ay = base.y - h * 0.55f
        drawRoundRect(body, Offset(base.x + bw / 2 - 2f, ay), Size(bw * 0.55f, bw * 0.38f), androidx.compose.ui.geometry.CornerRadius(8f, 8f))
        drawRoundRect(body, Offset(base.x + bw / 2 + bw * 0.25f, ay - armH + bw * 0.38f), Size(bw * 0.38f, armH), androidx.compose.ui.geometry.CornerRadius(bw * 0.19f, bw * 0.19f))
    }
    if (stage >= 4) {
        val armH = h * 0.26f
        val ay = base.y - h * 0.4f
        drawRoundRect(body, Offset(base.x - bw / 2 - bw * 0.53f, ay), Size(bw * 0.55f, bw * 0.36f), androidx.compose.ui.geometry.CornerRadius(8f, 8f))
        drawRoundRect(body, Offset(base.x - bw / 2 - bw * 0.6f, ay - armH + bw * 0.36f), Size(bw * 0.36f, armH), androidx.compose.ui.geometry.CornerRadius(bw * 0.18f, bw * 0.18f))
    }
    if (stage >= 5 && wilt < 0.9f) {
        blossom(Offset(base.x, base.y - h - 4f), size.minDimension * (if (stage >= 6) 0.06f else 0.045f), flower, center, petals = 7)
    }
}

private fun DrawScope.drawLavender(base: Offset, stemH: Float, leaf: Color, flower: Color, stage: Int, wilt: Float) {
    val stems = when (stage) { 1 -> 1; 2 -> 2; 3 -> 3; 4 -> 4; else -> 5 }
    for (i in 0 until stems) {
        val spread = (i - (stems - 1) / 2f) * 12f
        val top = Offset(base.x + spread * 2.2f, base.y - stemH * (0.85f + 0.15f * ((i + 1) % 2)))
        drawLine(leaf, base, top, strokeWidth = 4f, cap = StrokeCap.Round)
        leafShape(Offset(base.x + spread * 0.6f, base.y - stemH * 0.2f), size.minDimension * 0.09f, if (spread >= 0) -40f else 220f, leaf, false)
        if (stage >= 5) {
            val n = if (stage >= 6) 7 else 4
            for (k in 0 until n) {
                drawCircle(flower.copy(alpha = 1f - wilt * 0.4f), size.minDimension * 0.022f, Offset(top.x + (if (k % 2 == 0) 4f else -4f), top.y + k * 9f))
            }
        }
    }
}

private fun DrawScope.drawSunflower(base: Offset, stemH: Float, leaf: Color, dark: Color, petal: Color, center: Color, stage: Int, droop: Float) {
    val top = Offset(base.x, base.y - stemH)
    drawLine(dark, base, top, strokeWidth = 7f, cap = StrokeCap.Round)
    val leafLen = size.minDimension * 0.15f
    val leaves = (stage * 2).coerceAtMost(8)
    for (i in 0 until leaves) {
        val f = (i + 1f) / (leaves + 2f)
        leafShape(Offset(base.x, base.y - stemH * f), leafLen, (if (i % 2 == 0) -20f + droop else 200f - droop), if (i % 2 == 0) leaf else dark, true)
    }
    if (stage >= 5) {
        val r = size.minDimension * (if (stage >= 6) 0.13f else 0.08f)
        for (i in 0 until 14) {
            val a = 2 * PI * i / 14
            drawCircle(petal, r * 0.32f, Offset(top.x + (cos(a) * r).toFloat(), top.y + (sin(a) * r).toFloat()))
        }
        drawCircle(center, r * 0.72f, top)
        drawCircle(Color.Black.copy(alpha = 0.15f), r * 0.72f, top, style = Stroke(3f))
    } else if (stage >= 3) {
        drawCircle(dark, size.minDimension * 0.035f, top)
    }
}

/** Kartu "Tanamanku" untuk bagian Jaga diri. */
@Composable
fun PlantCard(garden: PlantMath.Garden) {
    val c = Ios.colors
    val plant = garden.plant
    var info by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale("id")) }
    IosSection(
        header = "Tanamanku",
        footer = if (info) "Tumbuh 1 poin tiap hari bersih. Tiap \"Lagi kepengen\" yang kamu tahan = menyiram (+½ poin, dihitung maks 3x sehari). " +
            "Kalau kambuh, tanaman layu dan sebagian pertumbuhannya hilang, tapi tidak pernah mati: rawat lagi, dia pulih. " +
            "Di ${PlantMath.HARVEST_POINTS} poin tanaman mekar penuh, pindah ke kebun, lalu biji baru ditanam." else null
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (garden.started) plant.speciesName else "Biji pertama",
                        fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.label
                    )
                    Text(
                        if (!garden.started) "Belum ditanam"
                        else "${plant.stageName} · hari ke-${plant.ageDays}",
                        fontSize = 14.sp, color = c.secondaryLabel
                    )
                }
                Icon(
                    Icons.Filled.Info, "Cara merawat", tint = c.accent,
                    modifier = Modifier.size(34.dp).clip(CircleShape).bounceClick { info = !info }.padding(5.dp)
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(
                            if (c.dark) listOf(Color(0xFF1C2A3A), Color(0xFF16261C)) else listOf(Color(0xFFE6F4FF), Color(0xFFEAF7E8))
                        )
                    )
            ) {
                PlantCanvas(
                    species = plant.species, growth = plant.growth, stage = plant.stage, wilt = plant.wilt,
                    modifier = Modifier.fillMaxWidth().height(230.dp), waterSignal = plant.totalWater
                )
            }
            Spacer(Modifier.height(12.dp))
            if (garden.started) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.fill)) {
                    Box(Modifier.fillMaxWidth(plant.progress).height(8.dp).clip(CircleShape).background(c.green))
                }
                Spacer(Modifier.height(6.dp))
                val left = plant.nextAt - plant.points
                Text(
                    "${formatPoints(left)} poin lagi menuju ${plant.nextName}",
                    fontSize = 13.sp, color = c.secondaryLabel
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    when {
                        plant.wilt >= 2 -> "Lagi layu, tapi masih hidup. Satu hari bersih atau satu kali menahan bikin dia segar lagi."
                        plant.wilt == 1 -> "Hampir segar lagi. Sedikit lagi."
                        plant.wateredToday > 0 -> "Sudah disiram ${plant.wateredToday}x hari ini. Dia tumbuh karena kamu bertahan."
                        plant.stage >= 5 -> "Lagi berbunga. Ini hasil hari-hari yang kamu jaga."
                        else -> "Tiap hari bersih, dia tumbuh. Saat kepengen datang dan kamu tahan, itu menyiramnya."
                    },
                    fontSize = 15.sp, color = if (plant.wilt > 0) c.orange else c.label, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.WaterDrop, null, tint = c.blue, modifier = Modifier.size(16.dp))
                    Text(" Disiram ${plant.totalWater} kali", fontSize = 13.sp, color = c.secondaryLabel)
                }
            } else {
                Text(
                    "Mulai hitungan hari bersih untuk menanam biji pertamamu.",
                    fontSize = 15.sp, color = c.secondaryLabel, textAlign = TextAlign.Center
                )
            }
            if (garden.harvested.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Kebun (${garden.harvested.size})", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.label, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    garden.harvested.asReversed().forEach { h ->
                        Column(
                            Modifier.width(96.dp).clip(RoundedCornerShape(14.dp)).background(c.fill.copy(alpha = 0.5f)).padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PlantCanvas(h.species, 1f, PlantMath.Stages.size - 1, 0, Modifier.size(84.dp), animated = false)
                            Text(h.speciesName, fontSize = 12.sp, color = c.label, maxLines = 1)
                            Text("${h.days} hari", fontSize = 11.sp, color = c.secondaryLabel)
                            Text(dateFmt.format(Date(h.at)), fontSize = 10.sp, color = c.tertiaryLabel)
                        }
                    }
                }
            }
        }
    }
}

private fun formatPoints(p: Float): String =
    if (p % 1f == 0f) p.toInt().toString() else String.format(Locale("id"), "%.1f", p)
