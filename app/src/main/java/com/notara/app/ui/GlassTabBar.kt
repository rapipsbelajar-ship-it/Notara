package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

/** Satu tab di menu bawah kaca. */
data class GlassTab(val label: String, val selected: ImageVector, val normal: ImageVector)

/**
 * v1.7: ukuran menu bawah kaca yang melayang. [Occupied] = ruang di atas
 * inset navigasi yang tertutup bar (dipakai sebagai padding bawah daftar).
 */
object GlassBar {
    val Height = 64.dp
    val SideMargin = 14.dp
    val BottomMargin = 10.dp
    val Occupied = Height + BottomMargin + 10.dp

    /** Blur latar (RenderEffect) hanya ada di Android 12 ke atas. */
    val blurSupported: Boolean get() = Build.VERSION.SDK_INT >= 31
}

private val LiquidSpring = spring<Float>(dampingRatio = 0.62f, stiffness = 380f)
private val FollowSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 1400f)

/**
 * Menu bawah berbentuk kapsul kaca yang melayang (v1.7).
 *
 * - Ketuk tab: gelembung meluncur ke tab itu dengan pegas.
 * - Tahan & geser: gelembung membesar jadi lensa kaca yang mengikuti jari,
 *   melar sesuai kecepatan geser, getar halus tiap melewati tab, lalu
 *   menempel ke tab terdekat saat jari diangkat.
 * - Tekan lama (tanpa geser): aksi buat item baru seperti versi lama.
 *
 * [backdrop] = isi layar yang direkam ke GraphicsLayer. Bila tidak null
 * (Android 12+ dan efek kaca menyala), latar bar dan lensa memakai blur
 * asli dari isi di belakangnya. Bila null, bar memakai warna padat
 * biasa (aman untuk HP lama / GPU lemah).
 */
@Composable
fun GlassTabBar(
    tabs: List<GlassTab>,
    selected: Int,
    badges: Map<Int, Int>,
    backdrop: GraphicsLayer?,
    backdropOrigin: () -> Offset,
    modifier: Modifier = Modifier,
    longPressEnabled: (Int) -> Boolean = { true },
    // v2.2: tombol + bulat di tengah bar (null = tidak ada).
    centerAction: (() -> Unit)? = null,
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val count = tabs.size
    val center = if (centerAction != null && count >= 2) count / 2 else -1
    val slots = count + if (center >= 0) 1 else 0
    val currentCenterAction by rememberUpdatedState(centerAction)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val currentLongPressEnabled by rememberUpdatedState(longPressEnabled)

    val pos = remember { Animatable(selected.toFloat()) }
    val lift = remember { Animatable(0f) }      // 0 = diam, 1 = lensa saat digeser
    val stretch = remember { Animatable(0f) }   // melar karena kecepatan
    var dragging by remember { mutableStateOf(false) }
    var pressIndex by remember { mutableIntStateOf(-1) }
    var barOrigin by remember { mutableStateOf(Offset.Zero) }

    val blurLayer = rememberGraphicsLayer()
    val rowLayer = rememberGraphicsLayer()

    LaunchedEffect(selected) {
        if (!dragging) pos.animateTo(selected.toFloat(), LiquidSpring)
    }

    val dark = c.dark
    val glassTint = if (dark) Color(0xB3161D19) else Color(0xB3F5F9F5)
    val solidTint = if (dark) Color(0xFF18201B) else Color(0xFFF7FAF7)
    val restPill = if (dark) Color(0x24FFFFFF) else Color(0x14000000)
    val rimTop = if (dark) Color(0x47FFFFFF) else Color(0xB3FFFFFF)
    val rimBottom = if (dark) Color(0x12FFFFFF) else Color(0x1F000000)

    Box(
        modifier
            .navigationBarsPadding()
            .padding(start = GlassBar.SideMargin, end = GlassBar.SideMargin, bottom = GlassBar.BottomMargin)
            .fillMaxWidth()
            .height(GlassBar.Height)
            .onGloballyPositioned { barOrigin = it.positionInRoot() }
    ) {
        // 1) Badan kaca: blur isi di belakang (atau warna tembus) + kilau + tepi.
        Box(
            Modifier
                .matchParentSize()
                .shadow(14.dp, CircleShape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
                .drawBehind {
                    val radius = CornerRadius(size.height / 2f)
                    val body = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, radius)) }
                    clipPath(body) {
                        if (backdrop != null) {
                            val origin = backdropOrigin()
                            val blurPx = 26.dp.toPx()
                            blurLayer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                            blurLayer.record {
                                translate(origin.x - barOrigin.x, origin.y - barOrigin.y) {
                                    drawLayer(backdrop)
                                }
                            }
                            drawLayer(blurLayer)
                            drawRect(glassTint)
                        } else {
                            drawRect(solidTint)
                        }
                        // Kilau lembut di separuh atas.
                        drawRect(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = if (dark) 0.07f else 0.35f), Color.Transparent),
                                endY = size.height * 0.65f
                            )
                        )
                    }
                    drawRoundRect(
                        Brush.verticalGradient(listOf(rimTop, rimBottom)),
                        cornerRadius = radius,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
        )

        // 2) Ikon & label. Pil "terpilih" digambar di belakang saat diam.
        Row(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val alpha = (1f - lift.value).coerceIn(0f, 1f)
                    if (alpha > 0.01f && count > 0) {
                        val tabW = size.width / slots
                        val w = tabW - 4.dp.toPx()
                        val h = size.height - 10.dp.toPx()
                        val cx = ((GlassMath.visualOf(pos.value, center) + 0.5f) * tabW).coerceIn(w / 2f + 2.dp.toPx(), size.width - w / 2f - 2.dp.toPx())
                        drawRoundRect(
                            restPill.copy(alpha = restPill.alpha * alpha),
                            topLeft = Offset(cx - w / 2f, (size.height - h) / 2f),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(h / 2f)
                        )
                    }
                }
                .drawWithContent {
                    // v2.3: lapisan hanya bisa dipakai di kanvas hardware (gambar layar
                    // di tes memakai kanvas software).
                    if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                        rowLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(rowLayer)
                    } else drawContent()
                }
                .pointerInput(count, selected, center) {
                    val slop = viewConfiguration.touchSlop
                    val longTimeout = viewConfiguration.longPressTimeoutMillis
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        val tabW = width / slots
                        // -1 = tombol tengah.
                        val startIndex = GlassMath.tabAtSlot(GlassMath.indexAt(down.position.x, width, slots), center)
                        fun tabPosAt(x: Float) = GlassMath.tabPosOf(GlassMath.followPosition(x, width, slots), center)
                        fun hoverAt(x: Float): Int {
                            val t = GlassMath.tabAtSlot(GlassMath.indexAt(x, width, slots), center)
                            return if (t >= 0) t else kotlin.math.round(tabPosAt(x)).toInt().coerceIn(0, count - 1)
                        }
                        pressIndex = startIndex
                        // 0 = ketuk, 1 = geser, 2 = batal
                        var outcome = 0
                        var lastX = down.position.x
                        var lastTime = down.uptimeMillis
                        val decided = withTimeoutOrNull(longTimeout) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || change.isConsumed) {
                                    outcome = 2; break
                                }
                                if (!change.pressed) {
                                    change.consume(); outcome = 0; break
                                }
                                if (abs(change.position.x - down.position.x) > slop) {
                                    lastX = change.position.x; lastTime = change.uptimeMillis
                                    change.consume(); outcome = 1; break
                                }
                            }
                            true
                        }
                        if (decided == null) {
                            // Ditahan tanpa geser.
                            if (startIndex < 0 || currentLongPressEnabled(startIndex)) {
                                pressIndex = -1
                                haptics.longPress()
                                if (startIndex < 0) currentCenterAction?.invoke() else currentOnLongPress(startIndex)
                                // Habiskan sisa gestur sampai jari diangkat.
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    change.consume()
                                    if (!change.pressed) break
                                }
                                return@awaitEachGesture
                            }
                            outcome = 1 // tab tanpa aksi tekan lama: tahan = mulai geser
                        }
                        when (outcome) {
                            2 -> pressIndex = -1
                            0 -> if (startIndex < 0) {
                                pressIndex = -1
                                haptics.tap()
                                currentCenterAction?.invoke()
                            } else {
                                pressIndex = -1
                                if (startIndex != selected) {
                                    haptics.tick()
                                    val distance = abs(startIndex - pos.value)
                                    scope.launch {
                                        stretch.animateTo((0.12f * distance).coerceAtMost(0.32f), tween(90))
                                        stretch.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 320f))
                                    }
                                    scope.launch {
                                        lift.animateTo(0.55f, tween(110))
                                        lift.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 260f))
                                    }
                                }
                                currentOnSelect(startIndex)
                            }
                            else -> {
                                // Mode geser: gelembung jadi lensa yang mengikuti jari.
                                pressIndex = -1
                                dragging = true
                                haptics.tick()
                                scope.launch { lift.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
                                scope.launch { pos.animateTo(tabPosAt(lastX), FollowSpring) }
                                var hoverIndex = hoverAt(lastX)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        change.consume(); break
                                    }
                                    change.consume()
                                    val x = change.position.x
                                    val dt = (change.uptimeMillis - lastTime).coerceAtLeast(1L)
                                    val velocity = (x - lastX) * 1000f / dt
                                    lastX = x; lastTime = change.uptimeMillis
                                    val target = tabPosAt(x)
                                    val melt = GlassMath.stretchFor(velocity, tabW)
                                    scope.launch { pos.animateTo(target, FollowSpring) }
                                    scope.launch { stretch.animateTo(melt, spring(dampingRatio = 0.6f, stiffness = 300f)) }
                                    val idx = hoverAt(x)
                                    if (idx != hoverIndex) {
                                        hoverIndex = idx
                                        haptics.tick()
                                    }
                                }
                                dragging = false
                                haptics.tap()
                                scope.launch { stretch.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 300f)) }
                                scope.launch { pos.animateTo(hoverIndex.toFloat(), LiquidSpring) }
                                scope.launch { lift.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 280f)) }
                                currentOnSelect(hoverIndex)
                            }
                        }
                    }
                },
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, item ->
                if (index == center) CenterAddButton(Modifier.weight(1f)) { currentCenterAction?.invoke() }
                val isSelected = index == selected
                val tint by animateColorAsState(
                    if (isSelected) c.label else c.secondaryLabel,
                    tween(220),
                    label = "glassTint"
                )
                val scale by animateFloatAsState(
                    if (pressIndex == index) 0.86f else 1f,
                    spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                    label = "glassPress"
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            this.selected = isSelected
                            onClick(label = item.label) { currentOnSelect(index); true }
                        }
                        .graphicsLayer { scaleX = scale; scaleY = scale },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        Icon(
                            if (isSelected) item.selected else item.normal,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp)
                        )
                        if ((badges[index] ?: 0) > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .drawBehind { drawCircle(c.red) }
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        color = tint,
                        // v2.3: 4 tab + tombol tengah = label lebih lega (11sp).
                        fontSize = when {
                            slots > 6 -> 9.5.sp
                            slots > 5 -> 10.sp
                            else -> 11.sp
                        },
                        letterSpacing = if (slots > 6) (-0.2).sp else 0.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }

        // 3) Lensa kaca saat digeser (digambar di atas ikon, boleh keluar dari bar).
        Spacer(
            Modifier
                .matchParentSize()
                .drawBehind {
                    drawLens(
                        count = slots,
                        pos = GlassMath.visualOf(pos.value, center),
                        lift = lift.value,
                        stretch = stretch.value,
                        blurred = if (backdrop != null) blurLayer else null,
                        rowLayer = rowLayer,
                        fill = if (dark) Color(0xFF1C2520) else Color(0xFFF2F6F2),
                        tint = if (dark) Color(0x1FFFFFFF) else Color(0x33FFFFFF)
                    )
                }
        )
    }
}

/** v2.2: tombol + bulat di tengah menu bawah (catat transaksi dari tab mana pun). */
@Composable
private fun CenterAddButton(modifier: Modifier, action: () -> Unit) {
    val c = Nt.colors
    Box(
        modifier
            .fillMaxHeight()
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "Catat transaksi") { action(); true }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(46.dp)
                // v2.7: berbentuk daun, sama dengan ikon barisnya.
                .shadow(6.dp, LeafShape, clip = false, ambientColor = c.accent, spotColor = c.accent)
                .clip(LeafShape)
                .drawBehind { drawRect(c.accent) },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
    }
}

private val Rainbow = listOf(
    Color(0xFFFF4D6D), Color(0xFFFFC145), Color(0xFF5BE37D),
    Color(0xFF39D0FF), Color(0xFF6B6BFF), Color(0xFFE15BFF), Color(0xFFFF4D6D)
)

private fun DrawScope.drawLens(
    count: Int,
    pos: Float,
    lift: Float,
    stretch: Float,
    blurred: GraphicsLayer?,
    rowLayer: GraphicsLayer,
    fill: Color,
    tint: Color
) {
    if (lift < 0.01f || count <= 0) return
    val tabW = size.width / count
    val restW = tabW - 4.dp.toPx()
    val restH = size.height - 10.dp.toPx()
    val w = GlassMath.lerp(restW, tabW * 1.42f, lift) * (1f + stretch)
    val h = GlassMath.lerp(restH, size.height * 1.24f, lift) * (1f - 0.16f * stretch)
    val cx = (pos + 0.5f) * tabW
    val cy = size.height / 2f
    val rect = RoundRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f, CornerRadius(h / 2f))
    val lens = Path().apply { addRoundRect(rect) }
    val pivot = Offset(cx, cy)

    // Bayangan halus di bawah lensa.
    drawRoundRect(
        Color.Black.copy(alpha = 0.18f * lift),
        topLeft = Offset(rect.left, rect.top + 3.dp.toPx()),
        size = Size(w, h),
        cornerRadius = CornerRadius(h / 2f)
    )

    clipPath(lens) {
        // Isi lensa: latar bar yang diperbesar (efek kaca cembung).
        drawRect(fill.copy(alpha = lift))
        if (blurred != null) {
            val zoom = max(1.14f, h / size.height + 0.04f)
            scale(zoom, zoom, pivot) {
                drawLayer(blurred)
            }
        }
        // Ikon & label di bawah lensa ikut membesar.
        scale(1.2f, 1.2f, pivot) {
            drawLayer(rowLayer)
        }
        drawRect(tint.copy(alpha = tint.alpha * lift))
        // Kilau atas.
        drawRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.22f * lift), Color.Transparent),
                startY = rect.top,
                endY = rect.top + h * 0.55f
            )
        )
    }

    // Tepi kaca: garis terang + pelangi tipis (dispersi cahaya).
    drawRoundRect(
        Brush.sweepGradient(Rainbow, center = pivot),
        topLeft = Offset(rect.left + 1.dp.toPx(), rect.top + 1.dp.toPx()),
        size = Size(w - 2.dp.toPx(), h - 2.dp.toPx()),
        cornerRadius = CornerRadius(h / 2f),
        alpha = 0.45f * lift,
        style = Stroke(width = 2.5.dp.toPx())
    )
    drawRoundRect(
        Color.White.copy(alpha = 0.55f * lift),
        topLeft = Offset(rect.left, rect.top),
        size = Size(w, h),
        cornerRadius = CornerRadius(h / 2f),
        style = Stroke(width = 1.dp.toPx())
    )
}
