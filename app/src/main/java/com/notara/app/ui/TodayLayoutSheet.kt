package com.notara.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.TodayLayout
import com.notara.app.data.TodayPart
import com.notara.app.features.Extras
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.rememberHaptics

@Composable
fun TodayLayoutSheet(vm: TodayViewModel, onDismiss: () -> Unit) {
    val layout by vm.layout.collectAsStateWithLifecycle()
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            SheetTitle("Atur Hari ini", "Geser pegangannya untuk mengurutkan. Yang dimatikan hanya tersembunyi, datanya tetap ada.")
            TodayLayoutEditor(layout, vm::setLayout)
        }
    }
}

private val RowHeight = 62.dp

/** Daftar bagian yang bisa digeser. Dipakai di lembar ini dan di Pengaturan. */
@Composable
fun TodayLayoutEditor(layout: TodayLayout, onChange: (TodayLayout) -> Unit) {
    val haptics = rememberHaptics()
    val studyOn = Extras.study(LocalContext.current)
    val latest by rememberUpdatedState(layout)
    val rowPx = with(LocalDensity.current) { RowHeight.toPx() }
    var dragged by remember { mutableStateOf<TodayPart?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    NtSection {
        layout.movable.forEach { part ->
            key(part) {
                val active = part == dragged
                val lift by animateFloatAsState(if (active) 1f else 0f, Nt.motion.quick(), label = "lift")
                Row(
                    Modifier.fillMaxWidth().zIndex(if (active) 1f else 0f).graphicsLayer { translationY = if (active) offset else 0f; scaleX = 1f + 0.015f * lift; scaleY = scaleX }
                        .clip(if (active) Nt.shape.medium else androidx.compose.ui.graphics.RectangleShape)
                        .background(if (active) Nt.colors.fill else Color.Transparent)
                        .height(RowHeight).padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(width = 52.dp, height = RowHeight)
                            .pointerInput(part) {
                                detectDragGestures(
                                    onDragStart = { dragged = part; offset = 0f; haptics.longPress() },
                                    onDragEnd = { dragged = null; offset = 0f }, onDragCancel = { dragged = null; offset = 0f }
                                ) { change, by ->
                                    change.consume()
                                    offset += by.y
                                    val at = latest.movable.indexOf(part)
                                    val step = if (offset > rowPx * 0.55f) 1 else if (offset < -rowPx * 0.55f) -1 else 0
                                    if (step != 0 && at + step in latest.movable.indices) {
                                        onChange(latest.move(at, at + step))
                                        offset -= step * rowPx
                                        haptics.tick()
                                    }
                                }
                            }
                            .semantics {
                                contentDescription = "Urutan ${part.label}"
                                customActions = listOf(
                                    CustomAccessibilityAction("Naikkan") { latest.movable.indexOf(part).let { onChange(latest.move(it, it - 1)) }; true },
                                    CustomAccessibilityAction("Turunkan") { latest.movable.indexOf(part).let { onChange(latest.move(it, it + 1)) }; true }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.DragHandle, null, tint = Nt.colors.tertiaryLabel, modifier = Modifier.size(22.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(part.label, fontSize = Nt.size.body, color = Nt.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (part == TodayPart.STUDY && !studyOn) "Nyalakan dulu di Fitur tambahan" else part.hint,
                            fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    NtSwitch(part !in layout.hidden, { onChange(latest.show(part, it)) })
                }
            }
        }
    }
    NtSection {
        val plant = TodayPart.PLANT
        NtRow(plant.label, subtitle = plant.hint, trailing = { NtSwitch(plant !in layout.hidden, { onChange(layout.show(plant, it)) }) })
    }
}
