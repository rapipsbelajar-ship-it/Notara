package com.notara.app.ui.aurora

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.notara.app.ui.loopsOn
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** Detik berjalan untuk semua cahaya di layar. Satu jam bersama, jadi pindah halaman tidak membuat latarnya melompat. */
val LocalLight = staticCompositionLocalOf<FloatState> { mutableFloatStateOf(LightRest) }

/** Detik awal: susunan cahaya yang sudah bagus walau tidak pernah bergerak. */
const val LightRest = 14f

/** Kapan layar terakhir disentuh; diisi MainActivity.onUserInteraction. */
object Touches {
    private val last = MutableStateFlow(0L)
    fun now() { last.value = SystemClock.uptimeMillis() }
    internal fun idle() = SystemClock.uptimeMillis() - last.value
    internal suspend fun next() { val seen = last.value; last.first { it != seen } }
}

/** Berapa cahaya yang sedang terlihat. */
internal object LightUse { val readers = MutableStateFlow(0) }

/** Setelah selama ini tidak disentuh, cahayanya melambat lalu diam. Bergerak lagi begitu disentuh. */
private const val AWAKE_MS = 20_000L
private const val GAP_MS = 25L

/**
 * Jam cahaya, sekitar 30 gambar per detik. Diam bila [on] false, animasi HP dimatikan, hemat baterai menyala,
 * layar tidak di depan, atau sudah lama tidak disentuh.
 */
@Composable
fun rememberLight(on: Boolean): FloatState {
    val seconds = remember { mutableFloatStateOf(LightRest) }
    val run = on && loopsOn()
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    LaunchedEffect(run, owner) {
        if (!run) return@LaunchedEffect
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (power?.isPowerSaveMode == true) return@repeatOnLifecycle
            Touches.now()
            var speed = 0f
            var last = withFrameMillis { it }
            while (true) {
                val goal = if (Touches.idle() < AWAKE_MS) 1f else 0f
                // Semua cahaya sedang tertutup (misalnya selama menulis catatan): jamnya ikut berhenti.
                if (LightUse.readers.value <= 0) {
                    LightUse.readers.first { it > 0 }
                    last = withFrameMillis { it }
                }
                if (goal == 0f && speed < 0.02f) {
                    Touches.next()
                    last = withFrameMillis { it }
                }
                delay(GAP_MS)
                withFrameMillis { now ->
                    val dt = (now - last).coerceIn(0L, 100L) / 1000f
                    last = now
                    speed += (goal - speed) * (dt * 1.6f).coerceAtMost(1f)
                    seconds.floatValue += dt * speed
                }
            }
        }
    }
    return seconds
}
