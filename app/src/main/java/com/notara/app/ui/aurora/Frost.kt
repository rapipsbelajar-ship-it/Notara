package com.notara.app.ui.aurora

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/** Lapisan privasi yang ringan dan tetap. Tidak membuat bitmap atau menjalankan animasi per bingkai. */
@Immutable
class Frost internal constructor(private val frozen: Boolean) {
    val value: Float get() = if (frozen) 1f else 0f

    fun draw(on: DrawScope) = with(on) {
        if (frozen) drawRect(Ice.copy(alpha = 0.88f))
    }

    companion object {
        internal val Ice = Color(0xFFF1ECFF)
        internal val Ink = Color(0xFF261B4A)
    }
}

@Composable
fun rememberFrost(frozen: Boolean): Frost = remember(frozen) { Frost(frozen) }
