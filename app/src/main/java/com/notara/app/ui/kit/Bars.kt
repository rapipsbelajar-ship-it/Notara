package com.notara.app.ui.kit

import com.notara.app.ui.aurora.PageLight
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun BarTextButton(
    text: String,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    enabled: Boolean = true,
    color: Color = Nt.colors.accent,
    onClick: () -> Unit
) {
    Text(
        text,
        color = if (enabled) color else Nt.colors.tertiaryLabel,
        fontSize = Nt.size.body,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .clip(Nt.shape.small)
            .bounceClick(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp)
    )
}

/** Tombol ikon di bar. Daerah sentuhnya 44dp walau ikonnya kecil. */
@Composable
fun BarIconButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = Nt.colors.label,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Box(
        modifier.size(44.dp).clip(CircleShape).bounceClick(enabled = enabled, pressedScale = 0.88f, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = if (enabled) tint else Nt.colors.tertiaryLabel, modifier = Modifier.size(23.dp))
    }
}

/** Tombol kembali untuk layar yang menutupi tab. */
@Composable
fun BackButton(text: String = "Kembali", onClick: () -> Unit) {
    BarIconButton(Icons.AutoMirrored.Rounded.ArrowBack, text, onClick = onClick)
}

/** Garis rambut pemisah. */
@Composable
fun Hairline(modifier: Modifier = Modifier, startInset: Dp = 0.dp, color: Color = Nt.colors.separator) {
    val px = with(LocalDensity.current) { 1f / density }
    Box(modifier.padding(start = startInset).fillMaxWidth().height(px.dp.coerceAtLeast(0.5.dp)).background(color))
}

/** Beberapa halaman dalam satu judul (Pengingat dan Kalender di tab Jadwal). */
class TitleTabs(val labels: List<String>, val selected: Int, val onSelect: (Int) -> Unit)

/**
 * Kerangka halaman: judul serif sebaris dengan tombol di kanan. Saat digulir, judul kecil dan
 * latar bar muncul menggantikannya. Dengan [leading] (tombol kembali), judul turun satu baris.
 */
@Composable
fun LargeTitleScreen(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    listState: LazyListState = rememberLazyListState(),
    bottomPadding: Dp = 0.dp,
    background: Color = Nt.colors.groupedBackground,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    /** Tekan lama judul besar (pintasan tersembunyi). */
    onTitleLongClick: (() -> Unit)? = null,
    titleTabs: TitleTabs? = null,
    /** Lebar yang disisakan untuk tombol di kanan judul. */
    trailingSpace: Dp = 100.dp,
    content: LazyListScope.() -> Unit
) {
    val c = Nt.colors
    val thresholdPx = with(LocalDensity.current) { (if (leading == null) 14.dp else 44.dp).toPx() }
    val collapsed by remember(listState, thresholdPx) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > thresholdPx }
    }
    val barAlpha by animateFloatAsState(if (collapsed) 1f else 0f, Nt.motion.quick(), label = "bar")
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(modifier.fillMaxSize().background(background)) {
        if (background == c.groupedBackground) PageLight()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusTop + if (leading == null) 4.dp else BarHeight, bottom = bottomPadding + 28.dp)
        ) {
            item(key = "__large_title") {
                Column(
                    Modifier
                        .padding(start = Nt.space.page, end = if (leading == null) trailingSpace else Nt.space.page, bottom = 6.dp)
                        .heightIn(min = BarHeight)
                        .graphicsLayer { alpha = 1f - barAlpha },
                    verticalArrangement = Arrangement.Center
                ) {
                    if (titleTabs != null) TitleTabsRow(titleTabs)
                    else Text(
                        title,
                        style = MaterialTheme.typography.displaySmall,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }.then(
                            if (onTitleLongClick != null) Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { onTitleLongClick() }) } else Modifier
                        )
                    )
                    if (subtitle != null) Text(subtitle, fontSize = Nt.size.callout, color = c.secondaryLabel)
                }
            }
            content()
        }
        TopBar(
            title = titleTabs?.labels?.getOrNull(titleTabs.selected) ?: title,
            background = background, alpha = { barAlpha }, leading = leading ?: {}, trailing = trailing
        )
    }
}

val BarHeight = 50.dp

/** Bar atas yang latar, judul kecil, dan garisnya muncul sesuai [alpha]. Tombolnya selalu ada. */
@Composable
fun TopBar(
    title: String,
    background: Color = Nt.colors.groupedBackground,
    alpha: () -> Float = { 1f },
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val c = Nt.colors
    // Gaya Cahaya: bilahnya menggambar cahaya yang sama di tempat yang sama, jadi isi yang lewat hilang di baliknya tanpa pita warna.
    val lit = c.aurora && background == c.groupedBackground
    Box(Modifier.fillMaxWidth()) {
        if (lit) Box(Modifier.matchParentSize().graphicsLayer { this.alpha = alpha(); clip = true }.background(background)) { PageLight() }
        TopBarBody(title, if (lit) Color.Transparent else background, alpha, leading, trailing)
    }
}

@Composable
private fun TopBarBody(title: String, background: Color, alpha: () -> Float, leading: @Composable RowScope.() -> Unit, trailing: @Composable RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().drawBehind { if (background != Color.Transparent) drawRect(background.copy(alpha = alpha())) }.statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(BarHeight).padding(horizontal = 8.dp)) {
            Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, content = leading)
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = Nt.colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp).graphicsLayer { this.alpha = alpha() }
            )
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, content = trailing)
        }
        Hairline(Modifier.graphicsLayer { this.alpha = alpha() })
    }
}

@Composable
private fun TitleTabsRow(tabs: TitleTabs) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val style = MaterialTheme.typography.headlineLarge
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        // Dua judul harus sama besar dan tidak terpotong, jadi keduanya mengecil bersama bila layarnya sempit.
        val gap = 18.dp
        val room = with(LocalDensity.current) { constraints.maxWidth - (gap * (tabs.labels.size - 1)).toPx() }
        val needed = remember(tabs.labels, style) { tabs.labels.sumOf { measurer.measure(it, style, maxLines = 1).size.width } }
        val fit = if (needed > room) (room / needed * 0.98f).coerceAtLeast(0.6f) else 1f
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
            tabs.labels.forEachIndexed { i, label ->
                val on = i == tabs.selected
                val color by animateColorAsState(if (on) c.label else c.tertiaryLabel, Nt.motion.move(), label = "titleTab")
                Text(
                    label,
                    style = if (fit == 1f) style else style.copy(fontSize = style.fontSize * fit),
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clickable(remember { MutableInteractionSource() }, indication = null) { if (!on) { haptics.tick(); tabs.onSelect(i) } }
                        .semantics { selected = on; heading() }
                )
            }
        }
    }
}
