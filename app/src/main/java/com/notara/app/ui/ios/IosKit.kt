package com.notara.app.ui.ios

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.ui.Ios
import com.notara.app.ui.LeafShape
import com.notara.app.ui.LocalSectionPlant
import com.notara.app.ui.PlantCanvas
import com.notara.app.ui.entrance
import com.notara.app.ui.headerHills
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Kit komponen bergaya iOS untuk Notara v1.4, dibuat sendiri di atas
 * Compose foundation (tanpa library/aset pihak ketiga). Isinya: haptic,
 * efek tekan memantul, judul besar yang menyusut, daftar berkelompok
 * (inset grouped), baris, switch, segmented control, kolom cari, baris
 * geser (swipe action), menu konteks, header lembar, dan dialog.
 *
 * Tidak ada RenderEffect/blur (pelajaran v1.1 di GPU Tecno); bar yang
 * terlihat tembus pandang memakai warna semi-transparan.
 */

// ---------------------------------------------------------------- Haptic

/** Getar halus ala iOS. Semua panggilan aman (diabaikan bila tak didukung). */
class Haptics(private val view: View) {
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)
    fun tap() = perform(HapticFeedbackConstants.KEYBOARD_TAP)
    fun press() = perform(HapticFeedbackConstants.VIRTUAL_KEY)
    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)
    fun success() = perform(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.VIRTUAL_KEY
    )
    fun error() = perform(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT
        else HapticFeedbackConstants.LONG_PRESS
    )

    private fun perform(constant: Int) {
        runCatching { view.performHapticFeedback(constant) }
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}

// ------------------------------------------------------- Efek tekan / klik

private val PressSpring = spring<Float>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)

/** Klik dengan efek mengecil-memantul (pegas) dan getar ringan saat ditekan lama. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.bounceClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f, PressSpring, label = "bounce"
    )
    val haptics = rememberHaptics()
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick?.let { action -> { haptics.longPress(); action() } },
            onClick = onClick
        )
}

/** Klik baris ala sel iOS: latar menggelap tipis saat ditekan. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.rowClick(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)?
): Modifier = if (onClick == null && onLongClick == null) this else composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val highlight by animateColorAsState(
        if (pressed) Ios.colors.fill else Color.Transparent, label = "rowHighlight"
    )
    val haptics = rememberHaptics()
    this
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick?.let { action -> { haptics.longPress(); action() } },
            onClick = { onClick?.invoke() }
        )
        .background(highlight)
}

// ---------------------------------------------------------- Lembar (sheet)

/** True di dalam lembar bawah: sel memakai warna "elevated" di mode gelap. */
val LocalInSheet = compositionLocalOf { false }

@Composable
fun cellColor(): Color {
    val c = Ios.colors
    return if (LocalInSheet.current && c.dark) c.elevated else c.cell
}

@Composable
fun InSheet(content: @Composable () -> Unit) {
    // v2.5: isi lembar juga masuk bergiliran.
    CompositionLocalProvider(LocalInSheet provides true) { com.notara.app.ui.EntranceScope(content) }
}

/** Header lembar: Batal | Judul | Simpan. */
@Composable
fun SheetHeader(
    title: String,
    confirmText: String = "Simpan",
    confirmEnabled: Boolean = true,
    cancelText: String = "Batal",
    onCancel: () -> Unit,
    onConfirm: (() -> Unit)?
) {
    val c = Ios.colors
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(horizontal = 8.dp)
    ) {
        BarTextButton(cancelText, Modifier.align(Alignment.CenterStart), onClick = onCancel)
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 90.dp)
        )
        if (onConfirm != null) {
            BarTextButton(
                confirmText,
                Modifier.align(Alignment.CenterEnd),
                bold = true,
                enabled = confirmEnabled,
                onClick = onConfirm
            )
        }
    }
}

// ------------------------------------------------------------ Bar & tombol

@Composable
fun BarTextButton(
    text: String,
    modifier: Modifier = Modifier,
    bold: Boolean = false,
    enabled: Boolean = true,
    color: Color = Ios.colors.accent,
    onClick: () -> Unit
) {
    val c = Ios.colors
    Text(
        text,
        color = if (enabled) color else c.tertiaryLabel,
        fontSize = 17.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .bounceClick(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    )
}

@Composable
fun BarIconButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    tint: Color = Ios.colors.accent,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .bounceClick(pressedScale = 0.85f, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/** v2.3: tombol kembali standar (panah + "Kembali") untuk layar yang menutupi tab. */
@Composable
fun BackButton(text: String = "Kembali", onClick: () -> Unit) {
    val c = Ios.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .bounceClick(onClick = onClick)
            .padding(end = 8.dp)
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = c.accent,
            modifier = Modifier.size(32.dp)
        )
        Text(text, color = c.accent, fontSize = 17.sp)
    }
}

/** Garis rambut (hairline) pemisah. */
@Composable
fun Hairline(modifier: Modifier = Modifier, startInset: Dp = 0.dp, color: Color = Ios.colors.separator) {
    val px = with(LocalDensity.current) { 1f / density }
    Box(
        modifier
            .padding(start = startInset)
            .fillMaxWidth()
            .height(px.dp.coerceAtLeast(0.5.dp))
            .background(color)
    )
}

/**
 * Layar dengan judul besar ala iOS. Saat digulir, judul besar ikut
 * tergulir dan bar atas memunculkan judul kecil + latar semi-transparan
 * + garis rambut, persis pola "large title".
 */
@Composable
fun LargeTitleScreen(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    listState: LazyListState = rememberLazyListState(),
    bottomPadding: Dp = 0.dp,
    background: Color = Ios.colors.groupedBackground,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
    /** v2.0: tekan lama judul besar (mis. pintasan tersembunyi). */
    onTitleLongClick: (() -> Unit)? = null,
    /** v2.3: judul besar berupa beberapa pilihan (mis. Pengingat · Kalender di tab Jadwal). */
    titleTabs: TitleTabs? = null,
    /** v2.7: tanaman bagian ini di samping judul besar ([com.notara.app.ui.SectionPlant]). */
    plant: Int? = null,
    content: LazyListScope.() -> Unit
) {
    val c = Ios.colors
    val density = LocalDensity.current
    val thresholdPx = with(density) { 36.dp.toPx() }
    val collapsed by remember(listState) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > thresholdPx
        }
    }
    val barAlpha by animateFloatAsState(if (collapsed) 1f else 0f, label = "barAlpha")
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // v2.5: isi layar masuk bergiliran (kartu & baris naik pelan) tiap layar dibuka.
    // Tanaman disembunyikan bila huruf besar atau layar sempit, supaya tidak menabrak judul.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val showPlant = plant != null && config.fontScale <= 1.15f && config.screenWidthDp >= 340
    val plantSize = if (titleTabs != null) 62.dp else 78.dp
    com.notara.app.ui.EntranceScope {
    CompositionLocalProvider(LocalSectionPlant provides (plant ?: LocalSectionPlant.current)) {
    Box(modifier.fillMaxSize().background(background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusTop + 44.dp, bottom = bottomPadding + 24.dp)
        ) {
            item(key = "__large_title") {
                Box(Modifier.fillMaxWidth().then(if (plant != null) Modifier.headerHills() else Modifier)) {
                if (showPlant) PlantCanvas(
                    species = plant ?: 0, growth = 0.92f, stage = 6, wilt = 0, animated = false,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 4.dp)
                        .size(plantSize)
                        // Memudar begitu mulai digulir, sebelum menyentuh tombol di bar atas.
                        .graphicsLayer {
                            alpha = if (listState.firstVisibleItemIndex > 0) 0f
                            else (1f - listState.firstVisibleItemScrollOffset / (thresholdPx * 0.6f)).coerceIn(0f, 1f)
                        }
                )
                Column(
                    Modifier.padding(
                        start = 16.dp, top = 2.dp, bottom = if (plant != null) 14.dp else 8.dp,
                        end = if (showPlant && titleTabs == null) plantSize + 18.dp else 16.dp
                    )
                ) {
                    if (titleTabs != null) {
                        TitleTabsRow(titleTabs, Modifier.graphicsLayer { alpha = 1f - barAlpha * 0.9f })
                    } else Text(
                        title,
                        style = MaterialTheme.typography.displaySmall,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .graphicsLayer { alpha = 1f - barAlpha * 0.9f }
                            .then(
                                if (onTitleLongClick != null) Modifier.pointerInput(Unit) {
                                    detectTapGestures(onLongPress = { onTitleLongClick() })
                                } else Modifier
                            )
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.secondaryLabel
                        )
                    }
                }
                }
            }
            content()
        }

        // Bar atas: selalu ada (tombol), latar & judul kecil muncul saat digulir.
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind { drawRect(c.bar.copy(alpha = c.bar.alpha * barAlpha)) }
                .statusBarsPadding()
        ) {
            Box(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 6.dp)) {
                Row(
                    Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically,
                    content = leading
                )
                Text(
                    titleTabs?.labels?.getOrNull(titleTabs.selected) ?: title,
                    style = MaterialTheme.typography.titleMedium,
                    color = c.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 96.dp)
                        .graphicsLayer {
                            alpha = barAlpha
                            translationY = (1f - barAlpha) * 12f
                        }
                )
                Row(
                    Modifier.align(Alignment.CenterEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    content = trailing
                )
            }
            Hairline(Modifier.graphicsLayer { alpha = barAlpha })
        }
    }
    }
    }
}

/** v2.3: pilihan di judul besar (yang aktif tebal terang, lainnya redup). */
class TitleTabs(val labels: List<String>, val selected: Int, val onSelect: (Int) -> Unit)

@Composable
private fun TitleTabsRow(tabs: TitleTabs, modifier: Modifier = Modifier) {
    val c = Ios.colors
    val haptics = rememberHaptics()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
        tabs.labels.forEachIndexed { i, label ->
            val isSel = i == tabs.selected
            val color by animateColorAsState(if (isSel) c.label else c.tertiaryLabel, label = "titleTab")
            Text(
                label,
                // v2.7: sedikit lebih kecil, supaya dua judul dan tanamannya muat sebaris.
                style = MaterialTheme.typography.headlineLarge,
                color = color,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (!isSel) {
                            haptics.tick()
                            tabs.onSelect(i)
                        }
                    }
                    .semantics { selected = isSel }
            )
        }
    }
}

// ---------------------------------------------------- Daftar berkelompok

/**
 * Judul seksi di atas kelompok. v2.3: huruf biasa (bukan kapital semua), 15sp
 * setengah tebal: lebih tenang dibaca dan sama di semua layar.
 */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 32.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = Ios.colors.secondaryLabel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

/** Judul seksi besar tebal (gaya daftar Pengingat/Catatan iOS terbaru). */
@Composable
fun BoldSectionHeader(text: String, modifier: Modifier = Modifier, color: Color = Ios.colors.label) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp)
    )
}

@Composable
fun SectionFooter(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        color = Ios.colors.secondaryLabel,
        modifier = modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp)
    )
}

/** v1.7: sudut kartu/kelompok sedikit lebih bulat (gaya referensi). */
val SectionRadius = 16.dp

/** Kelompok sel bersudut membulat dengan inset 16dp (inset grouped). */
@Composable
fun IosSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    /** v2.7: penjelasan panjang, terlipat sampai tombol (i) di judul kelompok diketuk (butuh [header]). */
    info: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (header != null) SectionHeader(
            header,
            trailing = if (info == null) null else ({ InfoToggle(header, infoOpen) { infoOpen = !infoOpen } })
        ) else Spacer(Modifier.height(20.dp))
        Column(
            Modifier
                .entrance()
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(SectionRadius))
                .background(cellColor()),
            content = content
        )
        if (footer != null) SectionFooter(footer)
        if (info != null) AnimatedVisibility(
            visible = infoOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) { SectionFooter(info) }
    }
}

@Composable
private fun InfoToggle(header: String, open: Boolean, onClick: () -> Unit) {
    val c = Ios.colors
    Icon(
        Icons.Outlined.Info,
        contentDescription = if (open) "Tutup penjelasan $header" else "Penjelasan $header",
        tint = if (open) c.accent else c.secondaryLabel,
        modifier = Modifier
            .clip(CircleShape)
            .bounceClick(pressedScale = 0.85f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .size(20.dp)
    )
}

/**
 * Untuk daftar panjang di LazyColumn: tiap item jadi sel tersendiri dengan
 * sudut membulat hanya pada item pertama/terakhir + garis pemisah inset.
 */
fun Modifier.groupedCell(index: Int, count: Int, dividerInset: Dp = 16.dp): Modifier = composed {
    val radius = SectionRadius
    val shape = RoundedCornerShape(
        topStart = if (index == 0) radius else 0.dp,
        topEnd = if (index == 0) radius else 0.dp,
        bottomStart = if (index == count - 1) radius else 0.dp,
        bottomEnd = if (index == count - 1) radius else 0.dp
    )
    val bg = cellColor()
    val sep = Ios.colors.separator
    val insetPx = with(LocalDensity.current) { dividerInset.toPx() }
    this
        .entrance(12.dp)
        .padding(horizontal = 16.dp)
        .clip(shape)
        .background(bg)
        .then(
            if (index > 0) Modifier.drawTopDivider(sep, insetPx) else Modifier
        )
}

private fun Modifier.drawTopDivider(color: Color, insetPx: Float): Modifier =
    this.drawWithContent {
        drawContent()
        drawLine(color, Offset(insetPx, 0f), Offset(size.width, 0f), strokeWidth = 1f)
    }

/** Pemisah di dalam [IosSection]. */
@Composable
fun SectionDivider(startInset: Dp = 16.dp) {
    Hairline(startInset = startInset)
}

/** v2.7: ikon baris di atas daun berwarna lembut (dulu kotak padat ala Pengaturan iPhone). */
@Composable
fun IconSquare(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 32.dp) {
    Box(
        modifier
            .size(size)
            .clip(LeafShape)
            .background(color.copy(alpha = if (Ios.colors.dark) 0.22f else 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.6f))
    }
}

/** Baris sel standar: ikon, judul, subjudul, nilai, chevron / komponen kanan. */
@Composable
fun IosRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconColor: Color = Ios.colors.accent,
    value: String? = null,
    titleColor: Color = Ios.colors.label,
    chevron: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val c = Ios.colors
    Row(
        modifier
            .fillMaxWidth()
            .rowClick(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 16.dp, vertical = 9.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconSquare(icon, iconColor)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, fontSize = 13.sp, color = c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (value != null) {
            Text(
                value,
                fontSize = 17.sp,
                color = c.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 170.dp)
            )
        }
        trailing?.let {
            Spacer(Modifier.width(8.dp))
            it()
        }
        if (chevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = c.tertiaryLabel,
                modifier = Modifier.padding(start = 4.dp).size(22.dp)
            )
        }
    }
}

/** Baris tombol teks (mis. "Hapus Catatan" merah) di tengah atau kiri. */
@Composable
fun IosActionRow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ios.colors.accent,
    centered: Boolean = false,
    onClick: () -> Unit
) {
    Text(
        text,
        color = color,
        fontSize = 17.sp,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        modifier = modifier
            .fillMaxWidth()
            .rowClick(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

// --------------------------------------------------------------- Switch

/** Switch kapsul ala iOS dengan pegas dan getar. */
@Composable
fun IosSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = Ios.colors
    val haptics = rememberHaptics()
    val track by animateColorAsState(
        if (checked) c.green else c.fill.copy(alpha = if (c.dark) 0.5f else 0.16f).compositeOverFill(c),
        label = "switchTrack"
    )
    // v2.5: kenop melebar saat ditekan (seperti saklar iOS), lalu meluncur dengan pegas.
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val thumbW by animateDpAsState(if (pressed) 33.dp else 27.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium), label = "switchW")
    val thumbX by animateDpAsState(
        if (checked) 51.dp - 2.dp - thumbW else 2.dp,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "switchThumb"
    )
    Box(
        Modifier
            .size(width = 51.dp, height = 31.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(CircleShape)
            .background(track)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null
            ) {
                haptics.tap()
                onCheckedChange(!checked)
            }
    ) {
        Box(
            Modifier
                .offset(x = thumbX, y = 2.dp)
                .size(width = thumbW, height = 27.dp)
                .shadow(3.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

private fun Color.compositeOverFill(c: com.notara.app.ui.NotaraColors): Color =
    if (c.dark) Color(0xFF354039) else Color(0xFFDDE5DE)

// ---------------------------------------------------- Segmented control

@Composable
fun IosSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Ios.colors
    val haptics = rememberHaptics()
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(c.fill)
            .padding(2.dp)
    ) {
        val segment = maxWidth / options.size.coerceAtLeast(1)
        val indicatorX by animateDpAsState(
            segment * selected,
            spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
            label = "segment"
        )
        Box(
            Modifier
                .offset(x = indicatorX)
                .width(segment)
                .fillMaxHeight()
                .shadow(2.dp, RoundedCornerShape(7.dp))
                .clip(RoundedCornerShape(7.dp))
                .background(if (c.dark) Color(0xFF4B5850) else Color.White)
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (i != selected) {
                                haptics.tick()
                                onSelect(i)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = 13.sp,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = c.label,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// --------------------------------------------------------- Kolom cari

@Composable
fun IosSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Cari"
) {
    val c = Ios.colors
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .height(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.fill)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    focusRequester.requestFocus()
                }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(placeholder, color = c.secondaryLabel, fontSize = 17.sp, maxLines = 1)
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = c.label, fontSize = 17.sp),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused }
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    Icons.Filled.Cancel,
                    contentDescription = "Hapus pencarian",
                    tint = c.tertiaryLabel,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            onQueryChange("")
                        }
                )
            }
        }
        AnimatedVisibility(
            visible = focused,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally()
        ) {
            Text(
                "Batal",
                color = c.accent,
                fontSize = 17.sp,
                modifier = Modifier
                    .padding(start = 10.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onQueryChange("")
                        focusManager.clearFocus()
                    }
            )
        }
    }
}

// ------------------------------------------------------- Baris geser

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
                                offset.animateTo(endOpen, spring(dampingRatio = 0.8f))
                            v > startOpen / 2 || (v > 0 && velocity > 1200f) ->
                                offset.animateTo(startOpen, spring(dampingRatio = 0.8f))
                            else -> offset.animateTo(0f, spring(dampingRatio = 0.8f))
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
            Icon(action.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(action.label, color = Color.White, fontSize = 12.sp, maxLines = 1)
        }
    }
}

// ------------------------------------------------------- Menu konteks

data class MenuAction(
    val label: String,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/** Menu konteks bersudut membulat (muncul dari tekan lama). */
@Composable
fun IosContextMenu(expanded: Boolean, onDismiss: () -> Unit, actions: List<MenuAction>) {
    val c = Ios.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(14.dp),
        containerColor = c.elevated,
        tonalElevation = 0.dp,
        shadowElevation = 12.dp
    ) {
        actions.forEachIndexed { i, action ->
            if (i > 0) Hairline()
            DropdownMenuItem(
                text = {
                    Text(
                        action.label,
                        fontSize = 17.sp,
                        color = if (action.destructive) c.red else c.label
                    )
                },
                trailingIcon = action.icon?.let { icon ->
                    {
                        Icon(icon, contentDescription = null, tint = if (action.destructive) c.red else c.label)
                    }
                },
                onClick = {
                    onDismiss()
                    action.onClick()
                },
                modifier = Modifier.width(250.dp)
            )
        }
    }
}

// --------------------------------------------------------------- Dialog

/** Dialog konfirmasi ala iOS (judul tebal di tengah, dua tombol). */
@Composable
fun IosAlert(
    title: String,
    message: String? = null,
    confirmText: String,
    destructive: Boolean = false,
    dismissText: String = "Batal",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Ios.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = c.elevated,
        title = {
            Text(
                title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = c.label,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = message?.let {
            {
                Text(
                    it,
                    fontSize = 14.sp,
                    color = c.label,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) {
                Text(
                    confirmText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (destructive) c.red else c.accent
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissText, fontSize = 17.sp, color = c.accent)
            }
        }
    )
}

/** Daftar tanpa isi. v2.7: tunas tanaman bagian itu, menunggu diisi (dulu ikon abu-abu). */
@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    val c = Ios.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val appear = rememberAppear()
        PlantCanvas(
            species = LocalSectionPlant.current, growth = 0.16f, stage = 3, wilt = 0, animated = false,
            modifier = Modifier
                .size(112.dp)
                .graphicsLayer {
                    val a = appear()
                    scaleX = 0.6f + 0.4f * a
                    scaleY = 0.6f + 0.4f * a
                    alpha = a.coerceIn(0f, 1f)
                }
        )
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(message, fontSize = 15.sp, color = c.secondaryLabel, textAlign = TextAlign.Center)
    }
}

/** Chip kapsul (filter) dengan animasi warna. */
@Composable
fun IosChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ios.colors
    val bg by animateColorAsState(if (selected) c.accent else cellColor(), label = "chipBg")
    val fg by animateColorAsState(if (selected) Color.White else c.label, label = "chipFg")
    val haptics = rememberHaptics()
    Text(
        label,
        color = fg,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .bounceClick { haptics.tick(); onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

/** Tombol kapsul penuh warna aksen (mis. "Buka", "Simpan"). */
@Composable
fun IosFilledButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ios.colors.accent,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) color else Ios.colors.fill)
            .bounceClick(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (enabled) Color.White else Ios.colors.tertiaryLabel,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Animasi angka kecil: pegas 0->1 sekali saat pertama tampil.
 * v1.9: dikembalikan sebagai fungsi yang dibaca di graphicsLayer, agar layar
 * tidak disusun ulang di setiap frame animasi.
 */
@Composable
fun rememberAppear(): () -> Float {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) { anim.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow)) }
    return remember(anim) { { anim.value } }
}

/** Lingkaran centang ala Pengingat/Catatan iOS dengan animasi pegas. */
@Composable
fun CheckCircle(
    checked: Boolean,
    onToggle: (() -> Unit)?,
    modifier: Modifier = Modifier,
    color: Color = Ios.colors.accent,
    size: Dp = 24.dp
) {
    val c = Ios.colors
    val haptics = rememberHaptics()
    val fill by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow),
        label = "check"
    )
    // v2.5: ledakan kecil tiap kali dicentang.
    var bursts by remember { mutableStateOf(0) }
    var wasChecked by remember { mutableStateOf(checked) }
    LaunchedEffect(checked) {
        if (checked && !wasChecked) bursts++
        wasChecked = checked
    }
    Box(modifier, contentAlignment = Alignment.Center) {
    com.notara.app.ui.BurstOverlay(bursts, color, Modifier.matchParentSize().graphicsLayer { scaleX = 1.9f; scaleY = 1.9f })
    Box(
        Modifier
            .size(size + 8.dp)
            .clip(CircleShape)
            .clickable(
                enabled = onToggle != null,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (!checked) haptics.success() else haptics.tap()
                onToggle?.invoke()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.Transparent)
                .then(
                    Modifier.border(
                        1.5.dp,
                        if (checked) color else c.tertiaryLabel,
                        CircleShape
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(size - 6.dp)
                    .graphicsLayer { scaleX = fill; scaleY = fill; alpha = fill }
                    .clip(CircleShape)
                    .background(color),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.55f)
                )
            }
        }
    }
}
}
