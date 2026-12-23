package com.notara.app.ui.kit

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role

/** Getar halus. Semua panggilan aman (diabaikan bila HP tidak mendukung). */
class Haptics(private val view: View) {
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)
    fun tap() = perform(HapticFeedbackConstants.KEYBOARD_TAP)
    fun press() = perform(HapticFeedbackConstants.VIRTUAL_KEY)
    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)
    fun success() = perform(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
    fun error() = perform(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)

    private fun perform(constant: Int) { runCatching { view.performHapticFeedback(constant) } }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

/** Klik untuk tombol: mengecil sedikit saat ditekan. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bounceClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    role: Role? = Role.Button,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, Nt.motion.quick(), label = "press")
    val haptics = rememberHaptics()
    graphicsLayer { scaleX = scale; scaleY = scale }.combinedClickable(
        interactionSource = interaction, indication = null, enabled = enabled, role = role,
        onLongClick = onLongClick?.let { action -> { haptics.longPress(); action() } },
        onClick = onClick
    )
}

/** Klik untuk baris: latar menggelap tipis saat ditekan. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.rowClick(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)?
): Modifier = if (onClick == null && onLongClick == null) this else composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlight by animateColorAsState(if (pressed) Nt.colors.fill else Color.Transparent, Nt.motion.quick(), label = "row")
    val haptics = rememberHaptics()
    combinedClickable(
        interactionSource = interaction, indication = null, enabled = enabled,
        onLongClick = onLongClick?.let { action -> { haptics.longPress(); action() } },
        onClick = { onClick?.invoke() }
    ).background(highlight)
}
