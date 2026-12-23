package com.notara.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.CalendarMath
import com.notara.app.data.HabitMath
import com.notara.app.data.JournalStats
import com.notara.app.data.MoodDay
import com.notara.app.data.MoodPoint
import com.notara.app.data.MoodSpan
import com.notara.app.data.Moods
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.WeekdayInitials
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.leaf
import com.notara.app.ui.kit.rememberHaptics
import java.util.Calendar
import kotlin.math.roundToInt

/*
 * v3.1: grafik suasana hati. Semuanya menggambarkan yang dicatat saja: hari kosong tetap kosong, garisnya terputus-putus
 * melewati hari yang tidak diisi, dan tidak ada warna merah atau panah turun.
 */

/** Tujuh hari sebagai sulur: wajah tiap hari duduk setinggi suasana hatinya. Hari kosong hanya titik di tanah. */
@Composable
internal fun WeekVine(days: Map<Int, MoodDay>, todayKey: Int, modifier: Modifier = Modifier, onDay: (Int) -> Unit) {
    val c = Nt.colors
    val keys = remember(todayKey) { HabitMath.lastDays(todayKey, 7) }
    val values = keys.map { days[it]?.average }
    val grow = remember { Animatable(0f) }
    val still = !loopsOn()
    LaunchedEffect(values) { if (still) grow.snapTo(1f) else if (grow.value < 1f) grow.animateTo(1f, tween(900, easing = Nt.motion.ease)) }
    // Pekan yang masih kosong cukup satu garis dengan tujuh kuncup; satu hari belum perlu ruang untuk naik turun.
    val count = values.count { it != null }
    Column(modifier.fillMaxWidth()) {
    Box(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(when (count) { 0 -> 34.dp; 1 -> 64.dp; else -> 132.dp }).clearAndSetSemantics { }) {
            val step = size.width / 7
            val r = 15.dp.toPx()
            fun x(i: Int) = step * (i + 0.5f)
            fun y(v: Float) = if (count == 1) size.height - r * 1.9f else level(v, r * 1.5f, size.height - r * 1.7f)
            val ground = size.height - 5.dp.toPx()
            drawLine(c.separator, Offset(step * 0.2f, ground), Offset(size.width - step * 0.2f, ground), 1.dp.toPx(), StrokeCap.Round)
            clipRect(right = size.width * grow.value + 1f) {
                vine(values.mapIndexed { i, v -> v?.let { Offset(x(i), y(it)) } }, c)
                values.forEachIndexed { i, v ->
                    if (v == null) drawCircle(c.tertiaryLabel.copy(alpha = 0.5f), 2.6.dp.toPx(), Offset(x(i), ground), style = Stroke(1.3.dp.toPx()))
                    else {
                        val at = Offset(x(i), y(v))
                        drawCircle(c.groupedBackground, r * 1.06f, at.copy(y = at.y + r * 0.1f))
                        moodFace(c, (days[keys[i]]?.mood ?: v.roundToInt()).toFloat(), at, r)
                    }
                }
            }
        }
        Row(Modifier.matchParentSize()) {
            keys.forEachIndexed { i, k ->
                val day = days[k]
                val label = Fmt.weekdayLong(HabitMath.startOfDayKey(k)) + ", " + (Moods.label(day?.mood ?: 0) ?: "belum diisi")
                Box(Modifier.weight(1f).fillMaxHeight().bounceClick(pressedScale = 0.96f) { onDay(k) }.semantics { contentDescription = label })
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        keys.forEach { k ->
            Text(
                Fmt.weekdayShort(HabitMath.startOfDayKey(k)).take(3), fontSize = Nt.size.caption, textAlign = TextAlign.Center, color = if (k == todayKey) c.accent else c.secondaryLabel,
                fontWeight = if (k == todayKey) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f).clearAndSetSemantics { }
            )
        }
    }
    }
}

private fun level(v: Float, top: Float, bottom: Float) = bottom - (v - 1f) / 4f * (bottom - top)

/** Sulur yang melewati [at]; bagian yang melompati hari kosong dibuat putus-putus. Daun kecil tumbuh di tengah ruasnya. */
private fun DrawScope.vine(at: List<Offset?>, c: NotaraColors) {
    var last = -1
    at.forEachIndexed { i, p ->
        if (p == null) return@forEachIndexed
        if (last >= 0) {
            val a = at[last]!!
            val mid = (a.x + p.x) / 2
            val gap = i - last > 1
            val path = Path().apply { moveTo(a.x, a.y); cubicTo(mid, a.y, mid, p.y, p.x, p.y) }
            drawPath(
                path, c.stem.copy(alpha = if (gap) 0.55f else 1f),
                style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, pathEffect = if (gap) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())) else null)
            )
            if (!gap) {
                val m = Offset(mid, (a.y + p.y) / 2)
                val up = i % 2 == 0
                leaf(m, 10.dp.toPx(), if (up) -58f else 42f, if (up) c.leafYoung else c.leaf, mirror = !up)
            }
        }
        last = i
    }
}

/** Naik turunnya suasana hati dalam satu periode. Pita tipisnya rentang terendah sampai tertinggi yang dicatat. */
@Composable
internal fun MoodChart(points: List<MoodPoint>, span: MoodSpan, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val grow = remember(span) { Animatable(0f) }
    val still = !loopsOn()
    LaunchedEffect(span) { if (still) grow.snapTo(1f) else grow.animateTo(1f, tween(800, easing = Nt.motion.ease)) }
    val filled = points.count { it.value != null }
    val description = "Grafik suasana hati ${span.label}, $filled titik terisi dari ${points.size}"
    Column(modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth().height(196.dp).clearAndSetSemantics { contentDescription = description }) {
        Canvas(Modifier.width(26.dp).fillMaxHeight()) {
            val r = 9.dp.toPx()
            for (m in 1..5) moodFace(c, m.toFloat(), Offset(r * 1.2f, level(m.toFloat(), r * 1.6f, size.height - r * 1.4f)), r)
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().padding(start = 6.dp)) {
            val r = 9.dp.toPx()
            val top = r * 1.6f
            val bottom = size.height - r * 1.4f
            for (m in 1..5) drawLine(c.separator, Offset(0f, level(m.toFloat(), top, bottom)), Offset(size.width, level(m.toFloat(), top, bottom)), 1f)
            val step = size.width / points.size
            fun x(i: Int) = step * (i + 0.5f)
            clipRect(right = size.width * grow.value + 1f) {
                // Pita rentang, hanya untuk titik yang bersebelahan.
                points.forEachIndexed { i, p ->
                    if (p.value == null || p.high - p.low < 0.5f) return@forEachIndexed
                    val w = (step * 0.42f).coerceIn(3.dp.toPx(), 12.dp.toPx())
                    val y = level(p.high, top, bottom)
                    drawRoundRect(moodWash(c, p.value).copy(alpha = 0.7f), Offset(x(i) - w / 2, y), androidx.compose.ui.geometry.Size(w, level(p.low, top, bottom) - y), androidx.compose.ui.geometry.CornerRadius(w / 2))
                }
                val line = points.mapIndexed { i, p -> p.value?.let { Offset(x(i), level(it, top, bottom)) } }
                var last = -1
                line.forEachIndexed { i, p ->
                    if (p == null) return@forEachIndexed
                    if (last >= 0) {
                        val a = line[last]!!
                        val mid = (a.x + p.x) / 2
                        val gap = i - last > 1
                        drawPath(
                            Path().apply { moveTo(a.x, a.y); cubicTo(mid, a.y, mid, p.y, p.x, p.y) },
                            Brush.linearGradient(listOf(moodInk(c, points[last].value!!), moodInk(c, points[i].value!!)), a, p), alpha = if (gap) 0.45f else 1f,
                            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = if (gap) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())) else null)
                        )
                    }
                    last = i
                }
                val dot = if (points.size > 20) 2.6.dp.toPx() else 4.4.dp.toPx()
                line.forEachIndexed { i, p -> if (p != null) { drawCircle(c.groupedBackground, dot + 1.6.dp.toPx(), p); drawCircle(moodInk(c, points[i].value!!), dot, p) } }
            }
        }
    }
    ChartDates(points, span)
    }
}

@Composable
private fun ChartDates(points: List<MoodPoint>, span: MoodSpan) {
    val c = Nt.colors
    fun label(key: Int): String = HabitMath.startOfDayKey(key).let { if (span == MoodSpan.WEEK) Fmt.weekdayShort(it).take(3) else if (span == MoodSpan.YEAR) Fmt.monthShort(it) else Fmt.dayMonth(it) }
    val shown = when (span) { MoodSpan.WEEK -> points.indices.toList(); else -> listOf(0, points.size / 2, points.size - 1) }
    Row(Modifier.fillMaxWidth().padding(start = 32.dp, top = 4.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
        shown.forEach { i -> Text(label(points[i].from), fontSize = Nt.size.tiny, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = if (span == MoodSpan.WEEK) Modifier.weight(1f) else Modifier) }
    }
}

/** Kalender sebulan. Tanggal yang dicatat berwarna suasana hatinya, yang kosong dibiarkan polos. */
@Composable
internal fun MoodMonth(year: Int, month: Int, days: Map<Int, MoodDay>, todayKey: Int, selected: Int = 0, modifier: Modifier = Modifier, onDay: (Int) -> Unit) {
    val c = Nt.colors
    val grid = remember(year, month) { CalendarMath.monthGridDays(year, month) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            WeekdayInitials.forEach { Text(it, fontSize = Nt.size.caption, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        grid.chunked(7).forEach { week ->
            val inside = week.map { d -> Calendar.getInstance().apply { timeInMillis = d }.let { it.get(Calendar.MONTH) == month } }
            if (inside.none { it }) return@forEach
            Row(Modifier.fillMaxWidth()) {
                week.forEachIndexed { i, d ->
                    val key = CalendarMath.dayKey(d)
                    if (!inside[i]) Spacer(Modifier.weight(1f).height(44.dp)) else DayDot(key, days[key], key == todayKey, key == selected, key > todayKey, Modifier.weight(1f)) { onDay(key) }
                }
            }
        }
    }
}

@Composable
private fun DayDot(key: Int, day: MoodDay?, today: Boolean, selected: Boolean, future: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Nt.colors
    val mood = day?.mood ?: 0
    val wrote = (day?.pages ?: 0) > 0
    val label = Fmt.dayMonthLong(HabitMath.startOfDayKey(key)) + ", " + (Moods.label(mood) ?: "belum diisi") + if (wrote) ", ${day!!.pages} curhatan" else ""
    Box(modifier.height(44.dp).bounceClick(enabled = !future, pressedScale = 0.9f, onClick = onClick).clearAndSetSemantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(if (mood in 1..5) moodWash(c, mood.toFloat()) else Color.Transparent)
                .then(if (selected) Modifier.border(2.dp, c.accent, CircleShape) else if (today) Modifier.border(1.4.dp, c.tertiaryLabel, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "${key % 100}", style = Nt.text.number, fontSize = Nt.size.small, fontWeight = if (today || selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (future) c.tertiaryLabel.copy(alpha = 0.6f) else if (mood in 1..5) c.label else c.secondaryLabel
            )
        }
        // Titik kecil = ada tulisannya.
        if (wrote) Box(Modifier.align(Alignment.BottomCenter).size(4.dp).clip(CircleShape).background(if (mood in 1..5) moodInk(c, mood.toFloat()) else c.accent))
    }
}

/** Nama bulan dengan panah. Tidak bisa melewati bulan ini. */
@Composable
internal fun MonthBar(index: Int, lastIndex: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Bulan sebelumnya") { haptics.tick(); onChange(index - 1) }
        Text(
            Fmt.capitalized(Fmt.monthYear(CalendarMath.startOfMonth(index / 12, index % 12))), fontSize = Nt.size.callout, fontWeight = FontWeight.Medium, color = Nt.colors.label, textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Bulan berikutnya", enabled = index < lastIndex) { haptics.tick(); onChange(index + 1) }
    }
}

/** 2026*12 + bulan (0..11), untuk kunci hari. */
internal fun monthIndex(dayKey: Int) = dayKey / 10_000 * 12 + dayKey / 100 % 100 - 1

/** Seberapa sering tiap suasana hati dicatat. */
@Composable
internal fun MoodShares(moods: List<Int>, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val top = moods.max().coerceAtLeast(1)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        moods.indices.reversed().forEach { i ->
            val n = moods[i]
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                MoodFace(i + 1, size = 26.dp, filled = n > 0)
                Text(Moods.Labels[i], fontSize = Nt.size.small, color = if (n > 0) c.label else c.secondaryLabel, maxLines = 1, modifier = Modifier.padding(start = 10.dp).widthIn(min = 84.dp))
                ShareBar(n / top.toFloat(), moodWash(c, i + 1f), Modifier.weight(1f))
                Text("$n kali", fontSize = Nt.size.footnote, color = c.secondaryLabel, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 54.dp))
            }
        }
    }
}

/** Kata yang paling sering dipilih, dengan jumlahnya. */
@Composable
internal fun WordShares(items: List<JournalStats.Share>, label: (String) -> String, modifier: Modifier = Modifier, max: Int = 6) {
    val c = Nt.colors
    val top = items.firstOrNull()?.count ?: 1
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        items.take(max).forEach { s ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                Text(label(s.key), fontSize = Nt.size.small, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(120.dp))
                ShareBar(s.count / top.toFloat(), c.leafYoung.copy(alpha = 0.55f), Modifier.weight(1f))
                Text("${s.count} kali", fontSize = Nt.size.footnote, color = c.secondaryLabel, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.widthIn(min = 54.dp))
            }
        }
    }
}

@Composable
private fun ShareBar(fraction: Float, color: Color, modifier: Modifier) {
    val c = Nt.colors
    Canvas(modifier.heightIn(min = 14.dp).height(14.dp)) {
        val y = size.height / 2
        val w = 8.dp.toPx()
        if (fraction < 1f) drawLine(c.fill, Offset(w / 2 + (size.width - w) * fraction, y), Offset(size.width - w / 2, y), 2.dp.toPx(), StrokeCap.Round)
        if (fraction > 0f) drawLine(color, Offset(w / 2, y), Offset(w / 2 + (size.width - w) * fraction, y), w, StrokeCap.Round)
    }
}
