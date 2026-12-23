package com.notara.app.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

data class SwipeAction(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    val onClick: () -> Unit
)

/**
 * Baris yang bisa digeser kiri/kanan untuk memunculkan tombol aksi (ala Mail/
 * Pengingat). Geser penuh ke kiri menjalankan aksi kanan pertama (mis. hapus),
 * geser penuh ke kanan menjalankan aksi kiri pertama.
 */
@Composable
fun SwipeRow(
    modifier: Modifier = Modifier,
    endActions: List<SwipeAction> = emptyList(),
    startActions: List<SwipeAction> = emptyList(),
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableStateOf(1f) }
    val actionPx = with(density) { 76.dp.toPx() }
    val endOpen = -actionPx * endActions.size
    val startOpen = actionPx * startActions.size
    var armed by remember { mutableStateOf(false) }

    fun fullThreshold() = width * 0.55f

    BoxWithConstraints(modifier.clipToBounds()) {
        width = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val current = offset.value

        // Tombol aksi di belakang konten.
        if (current < 0f && endActions.isNotEmpty()) {
            Row(
                Modifier
                    .matchParentSize()
                    .padding(start = with(density) { (width + current).coerceAtLeast(0f).toDp() }),
            ) {
                endActions.forEachIndexed { i, action ->
                    val expandFirst = armed && i == 0
                    SwipeButton(
                        action,
                        Modifier
                            .fillMaxHeight()
                            .weight(if (expandFirst) 10f else 1f)
                    ) {
                        scope.launch { offset.animateTo(0f) }
                        action.onClick()
                    }
                }
            }
        }
        if (current > 0f && startActions.isNotEmpty()) {
            Row(
                Modifier
                    .matchParentSize()
                    .padding(end = with(density) { (width - current).coerceAtLeast(0f).toDp() })
            ) {
                startActions.forEachIndexed { i, action ->
                    val expandFirst = armed && i == 0
                    SwipeButton(
                        action,
                        Modifier.fillMaxHeight().weight(if (expandFirst) 10f else 1f)
                    ) {
                        scope.launch { offset.animateTo(0f) }
                        action.onClick()
                    }
                }
            }
        }

        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            val min = if (endActions.isEmpty()) 0f else -width
                            val max = if (startActions.isEmpty()) 0f else width
                            val next = (offset.value + delta).coerceIn(min, max)
                            offset.snapTo(next)
                            val nowArmed = abs(next) > fullThreshold()
                            if (nowArmed != armed) {
                                armed = nowArmed
                                haptics.tick()
                            }
                        }
                    },
                    onDragStopped = { velocity ->
                        val v = offset.value
                        when {
                            v < 0 && (armed || v < -fullThreshold()) && endActions.isNotEmpty() -> {
                                offset.animateTo(-width)
                                endActions.first().onClick()
                                offset.snapTo(0f)
                            }
                            v > 0 && (armed || v > fullThreshold()) && startActions.isNotEmpty() -> {
                                offset.animateTo(width)
                                startActions.first().onClick()
                                offset.snapTo(0f)
                            }
                            v < endOpen / 2 || (v < 0 && velocity < -1200f) ->
                                offset.animateTo(endOpen, Nt.motion.settle())
                            v > startOpen / 2 || (v > 0 && velocity > 1200f) ->
                                offset.animateTo(startOpen, Nt.motion.settle())
                            else -> offset.animateTo(0f, Nt.motion.settle())
                        }
                        armed = false
                    }
                )
        ) {
            content()
            // Saat terbuka, ketukan pada konten menutup baris (ala iOS).
            if (abs(offset.value) > 1f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            scope.launch { offset.animateTo(0f) }
                        }
                )
            }
        }
    }
}

@Composable
private fun SwipeButton(action: SwipeAction, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .background(action.color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(action.icon, contentDescription = null, tint = Nt.colors.onTint, modifier = Modifier.size(22.dp))
            Text(action.label, color = Nt.colors.onTint, fontSize = Nt.size.caption, maxLines = 1)
        }
    }
}
