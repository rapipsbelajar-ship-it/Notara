package com.notara.app.ui

import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * v2.4: animasi tanpa akhir (goyang tanaman, denyut alarm). Dimatikan oleh tes gambar layar
 * (Robolectric menunggu tampilan diam, dan animasi tanpa akhir membuatnya menunggu selamanya).
 * v2.5: juga mematikan animasi masuk, agar gambar layar tes selalu menampilkan keadaan akhir.
 */
object Motion {
    @Volatile
    var infinite: Boolean = true
}

/**
 * v2.5: true bila pengguna mematikan animasi di HP (Opsi pengembang › Skala durasi animasi = 0,
 * atau Aksesibilitas › Hapus animasi). Animasi berulang & animasi masuk ikut mati.
 * Animasi biasa Compose sudah otomatis langsung selesai saat skala 0.
 */
@Composable
fun reduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/** Boleh memutar animasi berulang (goyang, kilau, denyut). */
@Composable
fun loopsOn(): Boolean = Motion.infinite && !reduceMotion()

// ----------------------------------------------------------- Animasi masuk

/**
 * v2.5: "panggung" animasi masuk satu layar. Tiap kartu/baris yang muncul di awal
 * mengambil nomor urut, lalu masuk bergiliran (geser naik + memudar). Yang baru muncul
 * belakangan (misalnya saat digulir) langsung tampil tanpa animasi.
 */
class EntranceStage(val enabled: Boolean) {
    private val startedAt = SystemClock.uptimeMillis()
    private var counter = 0

    /** Nomor urut, atau -1 bila sudah lewat masa animasi masuk. */
    fun next(): Int {
        if (!enabled || SystemClock.uptimeMillis() - startedAt > WINDOW_MS) return -1
        return counter++
    }

    companion object {
        const val WINDOW_MS = 650L
        const val STEP_MS = 38L
        const val MAX_STEPS = 10
    }
}

val LocalEntrance = compositionLocalOf<EntranceStage?> { null }

/** Memulai panggung animasi masuk baru untuk isi [content] (mis. satu layar/tab). */
@Composable
fun EntranceScope(content: @Composable () -> Unit) {
    val enabled = Motion.infinite && !reduceMotion()
    val stage = remember { EntranceStage(enabled) }
    CompositionLocalProvider(LocalEntrance provides stage, content = content)
}

/**
 * Animasi masuk: geser naik [lift] + memudar + sedikit membesar, bergiliran sesuai urutan.
 * Tanpa panggung ([EntranceScope]) tidak beranimasi.
 */
fun Modifier.entrance(lift: Dp = 18.dp): Modifier = composed {
    val stage = LocalEntrance.current
    val order = remember { stage?.next() ?: -1 }
    if (order < 0) return@composed this
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(order.coerceAtMost(EntranceStage.MAX_STEPS) * EntranceStage.STEP_MS)
        anim.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
    }
    val liftPx = with(LocalDensity.current) { lift.toPx() }
    this.graphicsLayer {
        val v = anim.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * liftPx
        val s = 0.97f + 0.03f * v
        scaleX = s
        scaleY = s
    }
}

// --------------------------------------------------------------- Angka

/**
 * v2.5: angka yang berhitung naik/turun ke nilai baru (saldo, jumlah, hari bersih).
 * Selalu berakhir tepat di [target].
 */
@Composable
fun animatedLong(target: Long, durationMs: Int = 700): Long {
    val reduce = !Motion.infinite || reduceMotion()
    var from by remember { mutableStateOf(if (reduce) target else 0L) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(target) {
        if (reduce) { from = target; to = target; progress.snapTo(1f); return@LaunchedEffect }
        val shown = from + ((to - from) * progress.value.toDouble()).toLong()
        from = shown
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = FastOutSlowInEasing))
    }
    val p = progress.value
    return if (p >= 1f) to else from + ((to - from) * p.toDouble()).toLong()
}

@Composable
fun animatedInt(target: Int, durationMs: Int = 600): Int = animatedLong(target.toLong(), durationMs).toInt()

// ----------------------------------------------------------- Bar & denyut

/** v2.5: bar kemajuan kapsul yang mengisi dengan pegas (dipakai tanaman, anggaran, target). */
@Composable
fun AnimatedBar(
    fraction: Float,
    color: Color,
    track: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp
) {
    val f by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessVeryLow),
        label = "bar"
    )
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) {
        if (f > 0.001f) Box(
            Modifier.fillMaxWidth(f).fillMaxHeight().clip(CircleShape).background(color)
        )
    }
}

/**
 * v2.6: jam untuk animasi berulang, paling banyak ~30 gambar per detik (dulu mengikuti layar,
 * 60-120 per detik). Berhenti saat [active] false atau layar tidak di depan, lalu lanjut dari
 * titik terakhir. Nilainya milidetik berjalan; baca saat menggambar agar tidak menyusun ulang.
 */
@Composable
internal fun rememberFrameClock(active: Boolean = true): LongState {
    val elapsed = remember { mutableLongStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(active, owner) {
        if (!active) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = withFrameMillis { it }
            while (true) {
                delay(FRAME_GAP_MS)
                withFrameMillis { now ->
                    elapsed.longValue += (now - last).coerceIn(0L, 100L)
                    last = now
                }
            }
        }
    }
    return elapsed
}

/** Jeda tidur antar gambar; gambar berikutnya di vsync sesudahnya (33 ms di layar 60 & 120 Hz). */
private const val FRAME_GAP_MS = 25L

/** Fase 0..1 berulang tiap [periodMs] dari jam [clock]. */
internal fun loopPhase(clock: Long, periodMs: Int): Float = (clock % periodMs) / periodMs.toFloat()

/** Denyut 0..1..0: naik selama [periodMs], lalu turun selama [periodMs]. */
internal fun pulsePhase(clock: Long, periodMs: Int): Float {
    val t = (clock % (periodMs * 2L)) / periodMs.toFloat()
    return FastOutSlowInEasing.transform(if (t <= 1f) t else 2f - t)
}

/** v2.5: denyut pelan 0..1 berulang (ikon hidup). 0 bila animasi berulang mati. */
@Composable
fun rememberPulse(periodMs: Int = 2400): State<Float> {
    val clock = rememberFrameClock(loopsOn())
    return remember(clock, periodMs) {
        object : State<Float> { override val value: Float get() = pulsePhase(clock.longValue, periodMs) }
    }
}

/** v2.5: fase 0..1 linear berulang (putaran, aliran). 0 bila animasi berulang mati. */
@Composable
fun rememberLoop(periodMs: Int): State<Float> {
    val clock = rememberFrameClock(loopsOn())
    return remember(clock, periodMs) {
        object : State<Float> { override val value: Float get() = loopPhase(clock.longValue, periodMs) }
    }
}

/**
 * v2.5: ledakan kecil (cincin + titik) saat sesuatu dicentang/selesai. Pasang di atas
 * komponen; tiap kali [trigger] naik, ledakan diputar sekali.
 */
@Composable
fun BurstOverlay(trigger: Int, color: Color, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(1f) }
    var last by remember { mutableIntStateOf(trigger) }
    val reduce = reduceMotion() || !Motion.infinite
    LaunchedEffect(trigger) {
        if (trigger > last && !reduce) {
            launch {
                anim.snapTo(0f)
                anim.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
            }
        }
        last = trigger
    }
    val v = anim.value
    if (v < 1f) Canvas(modifier) {
        val r = size.minDimension / 2f
        val a = (1f - v)
        drawCircle(color.copy(alpha = 0.45f * a), radius = r * (0.6f + 0.9f * v), style = Stroke(width = 2.5f * density * a + 0.5f))
        for (i in 0 until 8) {
            val ang = 2 * PI * i / 8 + PI / 8
            val d = r * (0.7f + 0.9f * v)
            drawCircle(
                color.copy(alpha = a),
                radius = 2.2f * density * a + 0.4f,
                center = center + androidx.compose.ui.geometry.Offset((cos(ang) * d).toFloat(), (sin(ang) * d).toFloat())
            )
        }
    }
}
