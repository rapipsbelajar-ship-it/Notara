package com.notara.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

data class NavTab(val label: String, val active: ImageVector, val normal: ImageVector)

/** Ukuran menu bawah. [Occupied] = ruang di atas bar navigasi HP yang tertutup menu. */
object NavBarSpec {
    val Height = 62.dp
    val Side = 14.dp
    val Bottom = 10.dp
    /** Di tablet atau HP miring menunya tidak melar sampai ke tepi. */
    val MaxWidth = 588.dp
    val Occupied = Height + Bottom + 12.dp

    /** Blur latar (RenderEffect) hanya ada di Android 12 ke atas. */
    val blurSupported: Boolean get() = Build.VERSION.SDK_INT >= 31
}

/**
 * Menu bawah: kapsul lima tab dan satu daun "+" terpisah di sisi jempol kanan.
 *
 * Tab bisa diketuk, atau jari digeser di sepanjang kapsul: penandanya ikut, dan tab terpilih saat
 * dilepas. Tekan lama tab = buat isi baru di tab itu. [backdrop] = isi layar untuk latar kaca;
 * null = latar padat.
 */
@Composable
fun NotaraNavBar(
    tabs: List<NavTab>,
    selected: Int,
    badges: Map<Int, Int>,
    modifier: Modifier = Modifier,
    backdrop: GraphicsLayer? = null,
    backdropOrigin: () -> Offset = { Offset.Zero },
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    plus: (@Composable () -> Unit)? = null
) {
    val c = Nt.colors
    Row(
        modifier.navigationBarsPadding().widthIn(max = NavBarSpec.MaxWidth).fillMaxWidth().padding(start = NavBarSpec.Side, end = NavBarSpec.Side, bottom = NavBarSpec.Bottom),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        var origin by remember { mutableStateOf(Offset.Zero) }
        val blur = rememberGraphicsLayer()
        val solid = if (c.dark) c.elevated else c.cell
        val shape = if (c.aurora) GlassShape else CircleShape
        Box(
            Modifier.weight(1f).height(NavBarSpec.Height).onGloballyPositioned { origin = it.positionInRoot() }
                .shadow(if (c.dark) 0.dp else 10.dp, shape, ambientColor = c.label.copy(alpha = 0.5f), spotColor = c.label.copy(alpha = 0.5f))
                .clip(shape)
                .drawBehind {
                    if (backdrop == null) drawRect(if (c.aurora) GlassFill else androidx.compose.ui.graphics.SolidColor(solid)) else {
                        val at = backdropOrigin() - origin
                        val r = 22.dp.toPx()
                        blur.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                        blur.record { translate(at.x, at.y) { drawLayer(backdrop) } }
                        drawLayer(blur)
                        drawRect(solid.copy(alpha = if (c.aurora) 0.62f else 0.78f))
                    }
                }
                .then(if (c.aurora) Modifier.border(1.dp, GlassEdge, shape) else Modifier.border(1.dp, c.separator, shape))
        ) { Tabs(tabs, selected, badges, onSelect, onLongPress) }
        plus?.invoke()
    }
}

// Kaca gaya Cahaya: sedikit lebih terang di tepi atasnya, seperti kena cahaya dari latar.
internal val GlassShape = RoundedCornerShape(27.dp)
internal val GlassFill = Brush.verticalGradient(listOf(Color(0xF2332D54), Color(0xF51B1733)))
internal val GlassEdge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f)))

private enum class Gesture { WAIT, TAP, SLIDE, CANCEL }

@Composable
private fun Tabs(tabs: List<NavTab>, selected: Int, badges: Map<Int, Int>, onSelect: (Int) -> Unit, onLongPress: (Int) -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val count = tabs.size
    val select by rememberUpdatedState(onSelect)
    val longPress by rememberUpdatedState(onLongPress)
    val pos = remember { Animatable(selected.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    // Tab di bawah jari saat digeser; ikonnya ikut menyala sebelum dilepas.
    var hover by remember { mutableStateOf(-1) }
    LaunchedEffect(selected) { if (!dragging) pos.animateTo(selected.toFloat(), Nt.motion.settle()) }

    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 4.dp)) {
        val tabWidth = maxWidth / count
        val tabPx = with(LocalDensity.current) { tabWidth.toPx() }
        val iconsOnly = NavMath.hideLabels(tabWidth.value, LocalDensity.current.fontScale)
        if (c.aurora) Box(
            Modifier.offset { IntOffset((pos.value * tabPx).roundToInt(), 0) }.width(tabWidth).fillMaxHeight().drawBehind {
                // Cahaya di sekeliling tab aktif, lalu bulatannya sendiri.
                val high = lerp(c.accentFill, Color.White, 0.22f)
                drawCircle(Brush.radialGradient(0f to c.accentFill.copy(alpha = 0.75f), 1f to c.accentFill.copy(alpha = 0f), center = center, radius = size.height * 0.86f), size.height * 0.86f)
                val h = size.height - 8.dp.toPx()
                val w = (size.width + 4.dp.toPx()).coerceIn(h * 0.9f, h * 1.16f)
                val at = Offset(center.x - w / 2, center.y - h / 2)
                val r = CornerRadius(h * 0.46f)
                drawRoundRect(Brush.radialGradient(0f to high, 1f to c.accentFill, center = Offset(center.x, at.y + h * 0.2f), radius = h * 0.95f), at, Size(w, h), r)
                drawRoundRect(Color.White.copy(alpha = 0.22f), at, Size(w, h), r, style = Stroke(1.dp.toPx()))
            }
        ) else Box(
            Modifier.offset { IntOffset((pos.value * tabPx).roundToInt(), 0) }.width(tabWidth).fillMaxHeight()
                .padding(horizontal = 1.dp, vertical = 5.dp).clip(CircleShape).background(c.accentWash)
        )
        Row(
            Modifier.fillMaxWidth().fillMaxHeight().pointerInput(count, selected) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    val start = NavMath.tabAt(down.position.x, width, count)
                    var end = Gesture.WAIT
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (end == Gesture.WAIT) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            end = when {
                                change == null || change.isConsumed -> Gesture.CANCEL
                                !change.pressed -> { change.consume(); Gesture.TAP }
                                abs(change.position.x - down.position.x) > viewConfiguration.touchSlop -> { change.consume(); Gesture.SLIDE }
                                else -> Gesture.WAIT
                            }
                        }
                    }
                    when (end) {
                        Gesture.TAP -> { if (start != selected) haptics.tick(); select(start) }
                        Gesture.SLIDE -> {
                            dragging = true
                            haptics.tick()
                            hover = start
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                                val at = NavMath.tabAt(change.position.x, width, count)
                                if (at != hover) { hover = at; haptics.tick() }
                                scope.launch { pos.snapTo(NavMath.follow(change.position.x, width, count)) }
                            }
                            val target = hover
                            hover = -1
                            dragging = false
                            scope.launch { pos.animateTo(target.toFloat(), Nt.motion.settle()) }
                            select(target)
                        }
                        Gesture.WAIT -> {
                            haptics.longPress()
                            longPress(start)
                            while (true) { val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; change.consume(); if (!change.pressed) break }
                        }
                        Gesture.CANCEL -> Unit
                    }
                }
            }
        ) {
            tabs.forEachIndexed { i, tab ->
                val on = if (hover >= 0) i == hover else i == selected
                val tint by animateColorAsState(if (on) (if (c.aurora) c.onAccent else c.accent) else c.secondaryLabel, Nt.motion.move(), label = "tab")
                val badge = badges[i] ?: 0
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {
                        role = Role.Tab
                        this.selected = i == selected
                        contentDescription = if (badge > 0) "${tab.label}, $badge menunggu" else tab.label
                        onClick(tab.label) { select(i); true }
                        onLongClick("Buat baru di ${tab.label}") { longPress(i); true }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        Icon(if (on) tab.active else tab.normal, null, tint = tint, modifier = Modifier.size(if (iconsOnly) 26.dp else 23.dp))
                        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-1).dp).size(8.dp).clip(CircleShape).background(c.orange))
                    }
                    if (!iconsOnly) {
                        Spacer(Modifier.height(2.dp))
                        Text(tab.label, fontSize = if (tabWidth.value >= 63f * LocalDensity.current.fontScale) Nt.size.caption else Nt.size.tiny, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = tint, maxLines = 1, softWrap = false,
                            // Di HP selebar 360 dp "Keuangan" lebih lebar sedikit dari kolomnya: biarkan lewat, jangan dipotong hurufnya.
                            overflow = TextOverflow.Visible, modifier = Modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true)
                        )
                    }
                }
            }
        }
    }
}

/** Daun "+". [open] = menu aksi cepat sedang terbuka (jadi tanda silang). */
@Composable
fun PlusLeaf(open: Boolean, description: String, modifier: Modifier = Modifier, onLongClick: () -> Unit, onClick: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val turn by animateFloatAsState(if (open) 1f else 0f, Nt.motion.settle(), label = "plus")
    val bg by animateColorAsState(if (open) c.label else c.accent, Nt.motion.move(), label = "plusColor")
    if (c.aurora) {
        Box(
            modifier.size(NavBarSpec.Height).semantics { contentDescription = description }
                .bounceClick(pressedScale = 0.92f, onLongClick = onLongClick) { haptics.tap(); onClick() }
                .drawBehind { drawCircle(Brush.radialGradient(0f to c.accent.copy(alpha = 0.42f), 1f to c.accent.copy(alpha = 0f), radius = size.width * 0.82f), size.width * 0.82f) }
                .clip(Nt.shape.leaf).background(Brush.linearGradient(listOf(Color.White, lerp(Color.White, c.accent, 0.35f), lerp(Color.White, c.accent, 0.9f)))),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Add, null, tint = c.onTint, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = 45f * turn }) }
        return
    }
    Box(
        modifier.size(NavBarSpec.Height)
            .semantics { contentDescription = description }
            .bounceClick(pressedScale = 0.92f, onLongClick = onLongClick) { haptics.tap(); onClick() }
            .shadow(if (c.dark) 0.dp else 10.dp, Nt.shape.leaf, ambientColor = c.accent, spotColor = c.accent)
            .clip(Nt.shape.leaf).background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Add, null, tint = if (open) c.groupedBackground else c.onTint, modifier = Modifier.size(28.dp).graphicsLayer { rotationZ = 45f * turn })
    }
}
