package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.PlantMath
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.rememberHaptics
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/**
 * v2.4: tanaman di Jaga diri. v2.5: gambar baru (lihat PlantArt.kt), pemandangan yang
 * mengikuti jam, angin, gembor saat disiram, kilau saat naik tahap, dan bisa diketuk.
 */
@Composable
fun PlantCanvas(
    species: Int,
    growth: Float,
    stage: Int,
    wilt: Int,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    waterSignal: Int = 0,
    /** v2.5: gambar langit, bukit, dan rumput di belakang pot. */
    scene: Boolean = false,
    /** v2.5: jam 0..23 untuk warna langit; -1 = jam sekarang. */
    hour: Int = -1,
    /** v2.5: ketuk tanaman = bergoyang. */
    tappable: Boolean = false
) {
    val look = PlantLooks[species % PlantLooks.size]
    val loops = animated && loopsOn()
    // v2.6: gerakannya berhenti saat tanaman tergulir keluar layar (kartunya bagian dari satu
    // isi panjang, jadi dulu terus digambar walau tidak terlihat) atau Notara tidak di depan.
    var visible by remember { mutableStateOf(true) }
    val clock = rememberFrameClock(loops && visible)
    val wiltLevel by animateFloatAsState((wilt / PlantMath.WILT_DAYS.toFloat()).coerceIn(0f, 1f), tween(900), label = "wilt")
    val shownGrowth by animateFloatAsState(growth, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessVeryLow), label = "growth")
    val shownHour = remember(hour) { if (hour in 0..23) hour else Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val moving = animated && Motion.infinite

    // Kelopak membuka pelan saat pertama tampil / saat baru mencapai tahap berbunga.
    val bloom = remember { Animatable(if (moving && stage >= 5) 0.35f else 1f) }
    LaunchedEffect(stage >= 5) {
        if (moving && stage >= 5 && bloom.value < 1f) bloom.animateTo(1f, tween(1600, easing = FastOutSlowInEasing))
        else bloom.snapTo(1f)
    }

    // Disiram: tiap kali hitungan siram bertambah.
    val water = remember { Animatable(1f) }
    var lastSignal by remember { mutableIntStateOf(waterSignal) }
    LaunchedEffect(waterSignal) {
        if (moving && waterSignal > lastSignal) {
            water.snapTo(0f)
            water.animateTo(1f, tween(2300, easing = LinearEasing))
        }
        lastSignal = waterSignal
    }

    // Naik tahap: kilau + membesar sebentar.
    val celebrate = remember { Animatable(1f) }
    var lastStage by remember { mutableIntStateOf(stage) }
    LaunchedEffect(stage) {
        if (moving && stage > lastStage) {
            celebrate.snapTo(0f)
            celebrate.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        }
        lastStage = stage
    }

    // Diketuk: bergoyang seperti per.
    val wobble = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val tapMod = if (tappable) Modifier.pointerInput(Unit) {
        detectTapGestures {
            haptics.tick()
            scope.launch {
                wobble.snapTo(0f)
                wobble.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = Spring.StiffnessLow), initialVelocity = 90f)
            }
        }
    } else Modifier

    val name = PlantMath.SpeciesNames[species % PlantMath.SpeciesNames.size]
    val watch = if (loops) Modifier.onGloballyPositioned {
        val b = it.boundsInWindow()
        visible = b.width > 0f && b.height > 0f
    } else Modifier

    // Nilai yang berubah tiap gerakan hanya dibaca bila [moves], jadi lapisan diam tidak ikut digambar ulang.
    fun frame(moves: Boolean): PlantFrame {
        val t = if (moves && loops) clock.longValue else 0L
        val p = loopPhase(t, 12_000)
        return PlantFrame(
            look = look,
            growth = shownGrowth,
            stage = stage,
            wilt = wiltLevel,
            wind = if (moves && loops) (sin(p * 3 * 2 * PI) * 0.65 + sin(p * 7 * 2 * PI) * 0.25).toFloat() else 0f,
            phase = p,
            slow = if (loops) loopPhase(t, 90_000) else 0.05f,
            bloom = if (moves) bloom.value else 1f,
            wobble = if (moves) wobble.value else 0f,
            water = if (moves) water.value else 1f,
            celebrate = if (moves) celebrate.value else 1f,
            loops = loops,
            scene = scene,
            hour = shownHour
        )
    }

    Box(modifier.then(watch).then(tapMod).semantics { contentDescription = "Tanaman $name" }) {
        PlantLayer.entries.forEach { layer ->
            if (scene || layer != PlantLayer.SCENE_STILL) {
                val moves = layer == PlantLayer.SCENE_MOVING || layer == PlantLayer.PLANT
                // graphicsLayer sendiri: menggambar ulang satu lapis tidak menyentuh lapis lain.
                Canvas(Modifier.matchParentSize().graphicsLayer()) { drawPlantLayer(frame(moves), layer) }
            }
        }
    }
}

/** Kartu "Tanamanku" untuk bagian Jaga diri. */
@Composable
fun PlantCard(garden: PlantMath.Garden, hour: Int = -1) {
    val c = Ios.colors
    val plant = garden.plant
    var info by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("d MMM yyyy", Locale("id")) }
    IosSection(header = "Tanamanku") {
        // Pemandangan penuh selebar kartu, nama tanaman di atasnya.
        Box(Modifier.fillMaxWidth().height(260.dp)) {
            PlantCanvas(
                species = plant.species, growth = if (garden.started) plant.growth else 0f,
                stage = if (garden.started) plant.stage else 0, wilt = plant.wilt,
                modifier = Modifier.fillMaxWidth().height(260.dp), waterSignal = plant.totalWater,
                scene = true, hour = hour, tappable = true
            )
            Box(
                Modifier.fillMaxWidth().height(86.dp).background(
                    Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.32f), Color.Transparent))
                )
            )
            val shadow = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 2f), 6f))
            Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 60.dp)) {
                AnimatedContent(
                    targetState = if (garden.started) plant.speciesName else "Biji pertama",
                    transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) },
                    label = "plantName"
                ) { title ->
                    Text(title, style = shadow, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (!garden.started) "Belum ditanam" else "${plant.stageName} · hari ke-${plant.ageDays}",
                    style = shadow,
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            Icon(
                Icons.Filled.Info, "Cara merawat", tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
                    .bounceClick { info = !info }
                    .padding(7.dp)
            )
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(visible = info, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Text(
                    "Tumbuh 1 poin tiap hari bersih. Tiap \"Lagi kepengen\" yang kamu tahan = menyiram (+½ poin, dihitung maks 3x sehari). " +
                        "Kalau kambuh, tanaman layu dan sebagian pertumbuhannya hilang, tapi tidak pernah mati: rawat lagi, dia pulih. " +
                        "Di ${PlantMath.HARVEST_POINTS} poin tanaman mekar penuh, pindah ke kebun, lalu biji baru ditanam. Ketuk tanamannya, dia bergoyang.",
                    fontSize = 13.sp, lineHeight = 18.sp, color = c.secondaryLabel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.fill.copy(alpha = 0.5f))
                        .padding(12.dp)
                )
            }
            if (garden.started) {
                StageTrack(plant.stage)
                Spacer(Modifier.height(14.dp))
                AnimatedBar(plant.progress, c.green, c.fill)
                Spacer(Modifier.height(6.dp))
                Text(
                    "${formatPoints(plant.nextAt - plant.points)} poin lagi menuju ${plant.nextName}",
                    fontSize = 13.sp, color = c.secondaryLabel
                )
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlantStat(Icons.Filled.CalendarMonth, c.blue, animatedInt(plant.ageDays).toString(), "hari", Modifier.weight(1f))
                    PlantStat(Icons.Filled.WaterDrop, c.teal, animatedInt(plant.totalWater).toString(), "disiram", Modifier.weight(1f))
                    PlantStat(Icons.Filled.Spa, c.green, formatPoints(plant.points), "poin", Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    when {
                        plant.wilt >= 2 -> "Lagi layu, tapi masih hidup. Satu hari bersih atau satu kali menahan bikin dia segar lagi."
                        plant.wilt == 1 -> "Hampir segar lagi. Sedikit lagi."
                        plant.wateredToday > 0 -> "Sudah disiram ${plant.wateredToday}x hari ini. Dia tumbuh karena kamu bertahan."
                        plant.stage >= 5 -> "Lagi berbunga. Ini hasil hari-hari yang kamu jaga."
                        else -> "Tiap hari bersih, dia tumbuh. Saat kepengen datang dan kamu tahan, itu menyiramnya."
                    },
                    fontSize = 15.sp, lineHeight = 21.sp, color = if (plant.wilt > 0) c.orange else c.label, textAlign = TextAlign.Center
                )
            } else {
                Text(
                    "Mulai hitungan hari bersih untuk menanam biji pertamamu.",
                    fontSize = 15.sp, color = c.secondaryLabel, textAlign = TextAlign.Center
                )
            }
            if (garden.harvested.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    "Kebun (${garden.harvested.size})",
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.label, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    garden.harvested.asReversed().forEach { h ->
                        Column(
                            Modifier
                                .entrance()
                                .width(104.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.verticalGradient(
                                        if (c.dark) listOf(Color(0xFF233247), Color(0xFF1B2B22)) else listOf(Color(0xFFE3F1FF), Color(0xFFE6F5E2))
                                    )
                                )
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PlantCanvas(h.species, 1f, PlantMath.Stages.size - 1, 0, Modifier.size(88.dp), animated = false)
                            Text(h.speciesName, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.label, maxLines = 1)
                            Text("${h.days} hari", fontSize = 11.sp, color = c.secondaryLabel)
                            Text(dateFmt.format(Date(h.at)), fontSize = 10.sp, color = c.tertiaryLabel)
                        }
                    }
                }
            }
        }
    }
}

/** Tujuh titik tahap tumbuh: yang sudah dilewati terisi, tahap sekarang berdenyut. */
@Composable
private fun StageTrack(stage: Int) {
    val c = Ios.colors
    val pulse by rememberPulse(1600)
    val n = PlantMath.Stages.size
    val green = c.green
    val fill = c.fill
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(18.dp)) {
            val r = size.height * 0.28f
            val step = (size.width - r * 2) / (n - 1)
            val y = size.height / 2
            drawLine(fill, Offset(r, y), Offset(size.width - r, y), strokeWidth = r * 0.55f)
            drawLine(green, Offset(r, y), Offset(r + step * stage, y), strokeWidth = r * 0.55f)
            for (i in 0 until n) {
                val x = r + step * i
                val done = i <= stage
                if (i == stage) drawCircle(green.copy(alpha = 0.25f * (1f - pulse)), r * (1.4f + 0.9f * pulse), Offset(x, y))
                drawCircle(if (done) green else fill, if (i == stage) r * 1.15f else r * 0.8f, Offset(x, y))
                if (done && i != stage) drawCircle(Color.White.copy(alpha = 0.85f), r * 0.28f, Offset(x, y))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("Biji", fontSize = 11.sp, color = c.tertiaryLabel, modifier = Modifier.weight(1f))
            Text("Mekar penuh", fontSize = 11.sp, color = c.tertiaryLabel)
        }
    }
}

@Composable
private fun PlantStat(icon: ImageVector, tint: Color, value: String, label: String, modifier: Modifier = Modifier) {
    val c = Ios.colors
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (c.dark) c.fill.copy(alpha = 0.22f) else c.groupedBackground)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.label)
        Text(label, fontSize = 11.sp, color = c.secondaryLabel)
    }
}

private fun formatPoints(p: Float): String =
    if (p % 1f == 0f) p.toInt().toString() else String.format(Locale("id"), "%.1f", p)
