package com.notara.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.leaf

class QuickAction(val label: String, val icon: ImageVector, val run: () -> Unit)

/**
 * Menu aksi cepat: batang tumbuh ke atas dari daun "+", tiap aksi satu ruas. Yang paling sering
 * dipakai ditaruh paling bawah, paling dekat jempol ([actions] berurutan dari bawah).
 */
@Composable
fun QuickActionMenu(open: Boolean, actions: List<QuickAction>, onDismiss: () -> Unit) {
    val c = Nt.colors
    if (open) androidx.activity.compose.BackHandler(onBack = onDismiss)
    AnimatedVisibility(open, enter = fadeIn(Nt.motion.quick()), exit = fadeOut(Nt.motion.quick())) {
        Box(
            Modifier.fillMaxSize().background(c.groupedBackground.copy(alpha = if (c.aurora) 0.965f else 0.93f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
                .semantics { onClick("Tutup menu") { onDismiss(); true } }
        ) {
            val grow = remember { Animatable(if (Motion.infinite) 0f else 1f) }
            LaunchedEffect(Unit) { grow.animateTo(1f, androidx.compose.animation.core.tween(320, easing = Nt.motion.ease)) }
            BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = NavBarSpec.Bottom + NavBarSpec.Height)) {
                // Lurus dengan daun "+", yang di layar lebar ikut ke tengah bersama menunya.
                val side = NavBarSpec.Side + ((maxWidth - NavBarSpec.MaxWidth) / 2).coerceAtLeast(0.dp)
                // Layar pendek (HP kecil atau dimiringkan): dibagi rata jadi dua batang bersebelahan.
                val fit = ((maxHeight - StemFoot) / RowHeight).toInt().coerceAtLeast(1)
                val stems = ((actions.size + fit - 1) / fit).coerceIn(1, 2)
                Row(Modifier.align(Alignment.BottomEnd).padding(end = side), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.Bottom) {
                    actions.chunked((actions.size + stems - 1) / stems).asReversed().forEach { part -> QuickStem(part, { grow.value }) { onDismiss(); it.run() } }
                }
            }
        }
    }
}

/** Satu batang; [actions] berurutan dari bawah. */
@Composable
private fun QuickStem(actions: List<QuickAction>, grow: () -> Float, onPick: (QuickAction) -> Unit) {
    val c = Nt.colors
    Box(Modifier.verticalScroll(rememberScrollState(), reverseScrolling = true)) {
        val stem = c.stem
        val a = c.leaf
        val b = c.leafYoung
        Canvas(Modifier.matchParentSize().clearAndSetSemantics { }) {
            val x = size.width - NavBarSpec.Height.toPx() / 2
            val row = RowHeight.toPx()
            val top = size.height - (size.height - row * 0.5f) * grow()
            drawLine(stem, Offset(x, size.height), Offset(x, top), 2.4.dp.toPx(), StrokeCap.Round)
            for (i in 0 until actions.size) {
                // Daun di antara dua ruas, bergantian sisi.
                val y = size.height - 14.dp.toPx() - row * i
                val grown = ((y - top) / row).coerceIn(0f, 1f)
                leaf(Offset(x, y + 4.dp.toPx()), 19.dp.toPx() * grown, if (i % 2 == 0) -38f else -142f, if (i % 2 == 0) a else b, mirror = i % 2 != 0)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            actions.asReversed().forEachIndexed { k, action ->
                val order = actions.size - 1 - k
                Row(
                    Modifier.height(RowHeight).graphicsLayer {
                        val v = ((grow() * (actions.size + 1.6f) - order) / 1.6f).coerceIn(0f, 1f)
                        alpha = v
                        translationY = (1f - v) * 18.dp.toPx()
                    }.bounceClick(onClick = { onPick(action) }).semantics { contentDescription = action.label },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(action.label, fontSize = Nt.size.heading, fontWeight = FontWeight.Medium, color = c.label, modifier = Modifier.clearAndSetSemantics { })
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.width(NavBarSpec.Height), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(if (c.dark) c.elevated else c.cell).border(1.dp, c.separator, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(action.icon, null, tint = c.accent, modifier = Modifier.size(23.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(StemFoot))
        }
    }
}

private val StemFoot = 18.dp
private val RowHeight = 62.dp

/** v2.7: tombol + bawah dimatikan, jadi tiap halaman menaruh tombol tambahnya di kanan atas. */
@Composable
fun rememberPlusHidden(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version by com.notara.app.finance.FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    return androidx.compose.runtime.remember(version) {
        com.notara.app.finance.FinanceUiPrefs.plusMode(context) == com.notara.app.finance.PlusMode.HIDDEN
    }
}
