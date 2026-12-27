package com.notara.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.notara.app.data.PlantMath
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.rememberHaptics
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Tanaman dari catatan hari bersih (gambarnya di PlantArt.kt).
 *
 * Yang bergerak hanya lapisan tanaman, paling banyak 30 gambar per detik, dan berhenti total saat
 * tergulir keluar layar, saat Notara di latar, atau bila animasi HP dimatikan. [animated] false =
 * gambar diam sekali saja (Hari ini dan kebun).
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
    /** Kertas berwarna, matahari atau bulan, dan garis tanah di belakangnya. */
    scene: Boolean = false,
    /** 0..23 untuk warna kertasnya; -1 = jam sekarang. */
    hour: Int = -1,
    /** Diketuk = bergoyang. */
    tappable: Boolean = false
) {
    val dark = Nt.colors.dark
    val glow = Nt.colors.glow
    val loops = animated && loopsOn()
    var visible by remember { mutableStateOf(true) }
    val clock = rememberFrameClock(loops && visible)
    val moving = animated && Motion.infinite
    val wiltLevel by animateFloatAsState((wilt / PlantMath.WILT_DAYS.toFloat()).coerceIn(0f, 1f), tween(900), label = "wilt")
    val shownGrowth by animateFloatAsState(growth, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessVeryLow), label = "growth")
    val shownHour = remember(hour) { if (hour in 0..23) hour else Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }

    // Kelopak membuka pelan saat baru berbunga.
    val bloom = remember { Animatable(if (moving && stage >= 5) 0.35f else 1f) }
    LaunchedEffect(stage >= 5) { if (moving && stage >= 5 && bloom.value < 1f) bloom.animateTo(1f, tween(1600, easing = Nt.motion.ease)) else bloom.snapTo(1f) }
    val water = remember { Animatable(1f) }
    var lastWater by remember { mutableIntStateOf(waterSignal) }
    LaunchedEffect(waterSignal) {
        if (moving && waterSignal > lastWater) { water.snapTo(0f); water.animateTo(1f, tween(1900, easing = LinearEasing)) }
        lastWater = waterSignal
    }
    val celebrate = remember { Animatable(1f) }
    var lastStage by remember { mutableIntStateOf(stage) }
    LaunchedEffect(stage) {
        if (moving && stage > lastStage) { celebrate.snapTo(0f); celebrate.animateTo(1f, tween(1300, easing = Nt.motion.ease)) }
        lastStage = stage
    }
    val wobble = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val touch = if (!tappable) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures {
            haptics.tick()
            scope.launch { wobble.snapTo(0f); wobble.animateTo(0f, spring(dampingRatio = 0.18f, stiffness = Spring.StiffnessLow), initialVelocity = 90f) }
        }
    }
    val watch = if (!loops) Modifier else Modifier.onGloballyPositioned { val b = it.boundsInWindow(); visible = b.width > 0f && b.height > 0f }

    // Nilai yang berubah tiap gerakan hanya dibaca untuk lapisan yang bergerak.
    fun frame(moves: Boolean): PlantFrame {
        val p = if (moves && loops) loopPhase(clock.longValue, 12_000) else 0f
        return PlantFrame(
            species = species, growth = shownGrowth, stage = stage, wilt = wiltLevel,
            wind = if (moves && loops) (sin(p * 3 * 2 * PI) * 0.65 + sin(p * 7 * 2 * PI) * 0.25).toFloat() else 0f, phase = p,
            bloom = if (moves) bloom.value else 1f, wobble = if (moves) wobble.value else 0f, water = if (moves) water.value else 1f,
            celebrate = if (moves) celebrate.value else 1f, loops = loops, scene = scene, hour = shownHour, dark = dark
        )
    }
    val name = PlantMath.SpeciesNames[species % PlantMath.SpeciesNames.size]
    val stageName = PlantMath.Stages[stage.coerceIn(PlantMath.Stages.indices)].name
    Box(modifier.then(watch).then(touch).semantics { contentDescription = "Tanaman $name, $stageName" + if (wilt > 0) ", sedang layu" else "" }) {
        if (scene) Canvas(Modifier.matchParentSize().graphicsLayer()) {
            drawPlantLayer(frame(false), PlantLayer.BACK)
            // v3.3: di gaya Cahaya langit di belakang tanamannya ikut berwarna; tanamannya sendiri tidak.
            if (glow != null) drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to glow.high.copy(alpha = 0.46f), 0.55f to glow.low.copy(alpha = 0.26f), 1f to glow.high.copy(alpha = 0.20f)))
        }
        Canvas(Modifier.matchParentSize().graphicsLayer()) { drawPlantLayer(frame(true), PlantLayer.PLANT) }
    }
}

/** Tanaman yang sedang dirawat, kemajuannya, dan kebun berisi yang sudah mekar penuh. */
@Composable
fun PlantCard(garden: PlantMath.Garden, hour: Int = -1) {
    val c = Nt.colors
    val plant = garden.plant
    var info by remember { mutableStateOf(false) }
    val date = remember { java.text.SimpleDateFormat("d MMM yyyy", Locale("id")) }

    PlantCanvas(
        species = plant.species, growth = if (garden.started) plant.growth else 0f, stage = if (garden.started) plant.stage else 0, wilt = plant.wilt,
        modifier = Modifier.padding(horizontal = Nt.space.sheet).fillMaxWidth().height(300.dp).clip(Nt.shape.large),
        waterSignal = plant.totalWater, scene = true, hour = hour, tappable = true
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (garden.started) plant.speciesName else "Biji pertama", style = Nt.text.own, fontSize = Nt.size.title, color = c.label)
                Text(if (garden.started) "${plant.stageName}, hari ke-${plant.ageDays}" else "Tumbuh begitu kamu mencentang kebiasaan, menulis jurnal, atau memulai hari bersih", fontSize = Nt.size.callout, color = c.secondaryLabel)
            }
            BarIconButton(Icons.Outlined.Info, if (info) "Tutup penjelasan" else "Cara merawat", tint = c.secondaryLabel) { info = !info }
        }
        AnimatedVisibility(info, enter = expandVertically(Nt.motion.move()) + fadeIn(), exit = shrinkVertically(Nt.motion.move()) + fadeOut()) {
            Text(
                "Tumbuh satu poin tiap hari bersih. Tiap kebiasaan yang kamu centang, tiap kali kamu menahan, dan menulis jurnal juga menyiramnya: setengah poin, paling banyak tiga kali sehari. " +
                    "Tanpa hitungan hari bersih, siraman pertama tiap hari bernilai satu poin. Suasana hatimu tidak pernah dihitung: hari yang berat dan hari yang ringan sama saja, dan hari tanpa jurnal tidak mengurangi apa pun.\n\n" +
                    "Kalau kambuh, dia layu dan separuh pertumbuhannya hilang, tapi tidak pernah mati. Di ${PlantMath.HARVEST_POINTS} poin dia mekar penuh, pindah ke kebun, dan biji baru ditanam.",
                fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (garden.started) {
            val stages = PlantMath.Stages.size
            Spacer(Modifier.height(10.dp))
            StemProgress((plant.stage + plant.progress) / stages, steps = stages - 1, description = "Tahap ${plant.stage + 1} dari $stages")
            Spacer(Modifier.height(4.dp))
            Text(
                "${formatPoints(plant.nextAt - plant.points)} poin lagi " + if (plant.stage + 1 < stages) "menuju ${plant.nextName.lowercase()}" else plant.nextName,
                fontSize = Nt.size.callout, color = c.label
            )
            Text(
                when {
                    plant.wilt >= 2 -> "Sedang layu, tapi masih hidup. Satu hari bersih, satu kebiasaan, atau satu kali menahan sudah menyegarkannya."
                    plant.wilt == 1 -> "Hampir segar lagi."
                    plant.wateredToday > 0 -> "Sudah disiram ${plant.wateredToday} kali hari ini."
                    else -> "Disiram ${plant.totalWater} kali sejauh ini."
                },
                fontSize = Nt.size.callout, color = if (plant.wilt > 0) c.orange else c.secondaryLabel
            )
        }
    }
    if (garden.harvested.isNotEmpty()) {
        PageHeader("Kebun", detail = "${garden.harvested.size} mekar penuh")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            garden.harvested.asReversed().forEach { h ->
                // Lembar herbarium: tanaman, garis, lalu labelnya.
                Column(Modifier.width(124.dp).clip(Nt.shape.medium).background(c.cell).border(1.dp, c.separator, Nt.shape.medium).padding(10.dp)) {
                    PlantCanvas(h.species, 1f, PlantMath.Stages.size - 1, 0, Modifier.fillMaxWidth().height(116.dp), animated = false)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.separator))
                    Text(h.speciesName, style = Nt.text.own, fontSize = Nt.size.callout, color = c.label, maxLines = 1, modifier = Modifier.padding(top = 7.dp))
                    Text("${h.days} hari", fontSize = Nt.size.caption, color = c.secondaryLabel)
                    Text(date.format(h.at), fontSize = Nt.size.caption, color = c.secondaryLabel, textAlign = TextAlign.Start)
                }
            }
        }
    }
}

private fun formatPoints(p: Float): String = if (p % 1f == 0f) p.toInt().toString() else String.format(Locale("id"), "%.1f", p)
