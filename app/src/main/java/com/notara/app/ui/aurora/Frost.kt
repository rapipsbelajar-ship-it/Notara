package com.notara.app.ui.aurora

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.notara.app.data.FrostMath
import com.notara.app.ui.Motion
import com.notara.app.ui.reduceMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Es di atas semua kartu: satu gambar untuk semuanya, dilukis ulang hanya selama membeku atau mencair. */
@Stable
class Frost internal constructor(start: Float) {
    internal val level = Animatable(start)
    private var map by mutableStateOf<FrostMath?>(null)
    private var pixels = IntArray(0)
    private var bitmap: Bitmap? = null
    private var painted = -1f

    /** 0 = cair, 1 = beku penuh. */
    val value: Float get() = level.value

    internal suspend fun prepare() {
        if (map == null) map = withContext(Dispatchers.Default) { FrostMath(WIDTH, HEIGHT) }
    }

    fun draw(on: DrawScope) = with(on) {
        val p = level.value
        if (p <= 0f) return@with
        val m = map
        // Petanya belum siap: tutup rata dulu, supaya tidak ada keadaan yang terlihat setengah terbuka.
        if (m == null) { drawRect(Ice.copy(alpha = 0.5f * p)); return@with }
        val b = bitmap ?: Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).also { bitmap = it; pixels = IntArray(WIDTH * HEIGHT) }
        if (painted != p) {
            m.paint(pixels, p, ICE_RGB)
            b.setPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT)
            painted = p
        }
        drawImage(
            b.asImageBitmap(), IntOffset.Zero, IntSize(WIDTH, HEIGHT), IntOffset.Zero, IntSize(size.width.toInt() + 1, size.height.toInt() + 1), filterQuality = FilterQuality.Low
        )
    }

    companion object {
        private const val WIDTH = 240
        private const val HEIGHT = 134
        private const val ICE_RGB = 0xF1ECFF
        internal val Ice = Color(0xFFF1ECFF)
        /** Tinta di atas es. */
        internal val Ink = Color(0xFF261B4A)
    }
}

@Composable
fun rememberFrost(frozen: Boolean): Frost {
    val frost = remember { Frost(if (frozen) 1f else 0f) }
    val still = !Motion.infinite || reduceMotion()
    LaunchedEffect(frozen) {
        frost.prepare()
        val goal = if (frozen) 1f else 0f
        if (still) frost.level.snapTo(goal)
        else if (frost.level.value != goal) frost.level.animateTo(goal, tween(if (frozen) 950 else 620, easing = LinearOutSlowInEasing))
    }
    return frost
}
