package com.notara.app.ui.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.CalendarMath
import com.notara.app.ui.Fmt
import com.notara.app.ui.kit.Nt
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

// ------------------------------------------------------------ Roda pilih

/**
 * Roda pilih ala iOS: gulir lalu berhenti tepat di tengah, getar "tik"
 * setiap kali item berganti, item di tengah tebal dan yang jauh memudar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WheelPicker(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 36.dp,
    visibleCount: Int = 5
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val half = visibleCount / 2

    val centerIndex by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
                ?: state.firstVisibleItemIndex
        }
    }

    // Getar tiap ganti item; laporkan pilihan setelah berhenti.
    LaunchedEffect(state) {
        snapshotFlow { centerIndex }.distinctUntilChanged().collect {
            if (state.isScrollInProgress) haptics.tick()
        }
    }
    // v1.9: selalu pakai callback terbaru. Dulu callback pertama yang tersimpan,
    // jadi mengubah menit setelah jam membuat jam kembali ke nilai awal.
    val latestOnSelected by rememberUpdatedState(onSelected)
    val latestItems by rememberUpdatedState(items)
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (!scrolling && latestItems.isNotEmpty()) latestOnSelected(centerIndex.coerceIn(0, latestItems.lastIndex))
        }
    }
    // Ikuti perubahan dari luar.
    LaunchedEffect(selectedIndex) {
        if (!state.isScrollInProgress && centerIndex != selectedIndex && selectedIndex in items.indices) {
            state.animateScrollToItem(selectedIndex)
        }
    }

    Box(modifier.height(itemHeight * visibleCount), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .clip(Nt.shape.small)
                .background(c.fill)
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = itemHeight * half),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(items) { index, label ->
                val distance = abs(index - centerIndex)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            alpha = when (distance) { 0 -> 1f; 1 -> 0.55f; else -> 0.25f }
                            val s = if (distance == 0) 1f else 0.92f
                            scaleX = s; scaleY = s
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontSize = Nt.size.title,
                        fontWeight = if (distance == 0) FontWeight.Medium else FontWeight.Normal,
                        color = c.label
                    )
                }
            }
        }
    }
}

private val Hours = List(24) { "%02d".format(it) }
private val Minutes = List(60) { "%02d".format(it) }

/** Pemilih jam:menit dua roda (24 jam). [millis] menentukan tanggal + jam awal. */
@Composable
fun TimeWheels(millis: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    val cal = remember(millis) { Calendar.getInstance().apply { timeInMillis = millis } }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    Row(
        modifier.fillMaxWidth().padding(horizontal = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        WheelPicker(
            items = Hours,
            selectedIndex = hour,
            onSelected = { h -> if (h != hour) onChange(withTime(millis, h, minute)) },
            modifier = Modifier.weight(1f)
        )
        Text(".", fontSize = Nt.size.title, color = Nt.colors.label, modifier = Modifier.padding(horizontal = 6.dp))
        WheelPicker(
            items = Minutes,
            selectedIndex = minute,
            onSelected = { m -> if (m != minute) onChange(withTime(millis, hour, m)) },
            modifier = Modifier.weight(1f)
        )
    }
}

fun withTime(millis: Long, hour: Int, minute: Int): Long =
    Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

/** Ganti tanggal [millis] ke hari [day] tetapi jam/menitnya tetap. */
fun withDate(millis: Long, day: Long): Long {
    val src = Calendar.getInstance().apply { timeInMillis = millis }
    return Calendar.getInstance().apply {
        timeInMillis = day
        set(Calendar.HOUR_OF_DAY, src.get(Calendar.HOUR_OF_DAY))
        set(Calendar.MINUTE, src.get(Calendar.MINUTE))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

// ----------------------------------------------------- Kalender bulan

/** Huruf awal saja membuat Senin, Selasa, dan Sabtu sama; tiga huruf tidak. */
val WeekdayInitials = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

/**
 * Grid bulan ringkas (dipakai sebagai pemilih tanggal di lembar editor).
 * Tanggal terpilih berupa lingkaran aksen; hari ini berwarna aksen.
 */
@Composable
fun MonthDatePicker(
    selectedDay: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val start = remember { Calendar.getInstance().apply { timeInMillis = selectedDay } }
    var shown by remember { mutableIntStateOf(start.get(Calendar.YEAR) * 12 + start.get(Calendar.MONTH)) }
    val year = shown / 12
    val month = shown % 12
    val days = remember(shown) { CalendarMath.monthGridDays(year, month) }
    val selectedKey = CalendarMath.dayKey(selectedDay)
    val todayKey = CalendarMath.dayKey(System.currentTimeMillis())

    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
            Text(
                Fmt.capitalized(Fmt.monthYear(CalendarMath.startOfMonth(year, month))),
                fontSize = Nt.size.body,
                fontWeight = FontWeight.SemiBold,
                color = c.label,
                modifier = Modifier.weight(1f)
            )
            BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Bulan sebelumnya") { haptics.tick(); shown-- }
            BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Bulan berikutnya") { haptics.tick(); shown++ }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            WeekdayInitials.forEach {
                Text(
                    it,
                    fontSize = Nt.size.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = c.tertiaryLabel,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        days.chunked(7).forEach { week ->
            if (week.none { inMonth(it, month) } ) return@forEach
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    val key = CalendarMath.dayKey(day)
                    val inMonth = inMonth(day, month)
                    val selected = key == selectedKey
                    val bg by animateColorAsState(if (selected) c.accent else Color.Transparent, label = "dpBg")
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .bounceClick(enabled = inMonth, pressedScale = 0.85f) {
                                haptics.tick()
                                onSelect(day)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (inMonth) {
                            Text(
                                Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH).toString(),
                                fontSize = Nt.size.heading,
                                fontWeight = if (selected || key == todayKey) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    selected -> Nt.colors.onTint
                                    key == todayKey -> c.accent
                                    else -> c.label
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun inMonth(day: Long, month: Int): Boolean =
    Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.MONTH) == month

// ------------------------------------------------------------- Keypad PIN

/** Titik indikator PIN; [shake] bergoyang saat PIN salah. */
@Composable
fun PinDots(filled: Int, total: Int, shakeKey: Int, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val shake = remember { Animatable(0f) }
    LaunchedEffect(shakeKey) {
        if (shakeKey > 0) {
            for (x in listOf(-18f, 16f, -12f, 9f, -5f, 0f)) {
                shake.animateTo(x, spring(stiffness = Spring.StiffnessHigh * 2))
            }
        }
    }
    Row(
        modifier.offset { IntOffset(shake.value.roundToInt() * 2, 0) },
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        repeat(total.coerceAtLeast(1)) { i ->
            val on = i < filled
            val scale by animateFloatAsState(
                if (on) 1.15f else 1f,
                spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
                label = "dot"
            )
            Box(
                Modifier
                    .size(13.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clip(CircleShape)
                    .background(if (on) c.label else Color.Transparent)
                    .border(1.5.dp, c.label, CircleShape)
            )
        }
    }
}

private val KeyLetters = mapOf(
    2 to "ABC", 3 to "DEF", 4 to "GHI", 5 to "JKL", 6 to "MNO", 7 to "PQRS", 8 to "TUV", 9 to "WXYZ"
)

/**
 * Papan angka bulat ala layar kunci iPhone. Tombol kiri bawah opsional
 * (mis. sidik jari), kanan bawah = hapus.
 */
@Composable
fun PinKeypad(
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    enabled: Boolean = true,
    extraIcon: ImageVector? = null,
    extraDescription: String = "",
    onExtra: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                row.forEach { n ->
                    KeyButton(enabled = enabled, onClick = { haptics.tap(); onDigit('0' + n) }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(n.toString(), fontSize = Nt.size.hero, color = c.label, fontWeight = FontWeight.Normal)
                            Text(KeyLetters[n] ?: " ", fontSize = Nt.size.tiny, letterSpacing = 2.sp, color = c.label, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (extraIcon != null && onExtra != null) {
                Box(Modifier.size(78.dp).clip(CircleShape).bounceClick(enabled = enabled) { onExtra() }, contentAlignment = Alignment.Center) {
                    Icon(extraIcon, contentDescription = extraDescription, tint = c.label, modifier = Modifier.size(32.dp))
                }
            } else {
                Spacer(Modifier.size(78.dp))
            }
            KeyButton(enabled = enabled, onClick = { haptics.tap(); onDigit('0') }) {
                Text("0", fontSize = Nt.size.hero, color = c.label)
            }
            Box(Modifier.size(78.dp).clip(CircleShape).bounceClick(enabled = enabled) { haptics.tap(); onDelete() }, contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Hapus", tint = c.label, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun KeyButton(enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = Nt.colors
    Box(
        Modifier
            .size(78.dp)
            .clip(CircleShape)
            .background(c.fill)
            .bounceClick(enabled = enabled, pressedScale = 0.9f, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Lingkaran warna kecil pilihan (warna acara / aksen). */
@Composable
fun ColorDotChoice(color: Color, selected: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (selected) 1f else 0.82f, spring(dampingRatio = 0.5f), label = "colorDot")
    Box(
        Modifier
            .size(36.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .border(if (selected) 3.dp else 0.dp, if (selected) Nt.colors.label.copy(alpha = 0.35f) else Color.Transparent, CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(color)
            .bounceClick(pressedScale = 0.85f, onClick = onClick)
    )
}

/** Lebar spasi kecil yang dipakai ulang. */
@Composable
fun HSpace(width: Dp) = Spacer(Modifier.width(width))
