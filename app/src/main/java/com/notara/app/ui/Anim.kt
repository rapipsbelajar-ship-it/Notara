package com.notara.app.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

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
    return remember(context) { animationsOff(context) }
}

fun animationsOff(context: android.content.Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/** Boleh memutar animasi berulang (goyang, kilau, denyut). */
@Composable
fun loopsOn(): Boolean = Motion.infinite && !reduceMotion()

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

/** v2.5: fase 0..1 linear berulang (putaran, aliran). 0 bila animasi berulang mati. */
@Composable
fun rememberLoop(periodMs: Int): State<Float> {
    val clock = rememberFrameClock(loopsOn())
    return remember(clock, periodMs) {
        object : State<Float> { override val value: Float get() = loopPhase(clock.longValue, periodMs) }
    }
}

