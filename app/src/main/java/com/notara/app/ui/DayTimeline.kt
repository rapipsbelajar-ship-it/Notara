package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.CalendarMath
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.withTime

private const val HOUR_MS = 60 * 60_000L
internal val HourHeight = 56.dp

@Composable
internal fun AllDayChip(item: AgendaItem, onClick: () -> Unit) {
    val color = agendaColor(item)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Nt.shape.small)
            .background(color.copy(alpha = 0.2f))
            .bounceClick(pressedScale = 0.97f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.WbSunny, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(item.title, fontSize = Nt.size.small, fontWeight = FontWeight.SemiBold, color = Nt.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Garis waktu 24 jam satu hari. Ketuk jam kosong = buat acara pada jam itu. */
@Composable
internal fun DayTimeline(
    day: Long,
    items: List<AgendaItem>,
    onCreateAt: (Long) -> Unit,
    onOpen: (AgendaItem) -> Unit
) {
    val c = Nt.colors
    val density = LocalDensity.current
    val hourPx = with(density) { HourHeight.toPx() }
    val labelWidth = 52.dp
    val dayStart = CalendarMath.startOfDay(day)

    // Tata letak lajur sederhana untuk acara yang bertumpuk.
    val placed = remember(items) {
        val sorted = items.sortedBy { it.start }
        val laneEnds = mutableListOf<Long>()
        val lanes = sorted.map { item ->
            val end = maxOf(item.end ?: item.start, item.start + 30 * 60_000L)
            val lane = laneEnds.indexOfFirst { it <= item.start }.let { if (it == -1) { laneEnds += end; laneEnds.size - 1 } else { laneEnds[it] = end; it } }
            item to lane
        }
        lanes to laneEnds.size.coerceAtLeast(1)
    }

    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            nowTick = System.currentTimeMillis()
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(HourHeight * 24)
            .padding(end = 12.dp)
    ) {
        val areaWidth = maxWidth - labelWidth
        // Latar jam + ketukan untuk membuat acara.
        Box(
            Modifier
                .fillMaxSize()
                .pointerInputTap(day) { y ->
                    val hour = (y / hourPx).toInt().coerceIn(0, 23)
                    onCreateAt(withTime(dayStart, hour, 0))
                }
        ) {
            for (h in 0 until 24) {
                Row(
                    Modifier.offset(y = HourHeight * h).fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        if (h == 0) "" else String.format("%02d.00", h),
                        fontSize = Nt.size.tiny,
                        color = c.secondaryLabel,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(labelWidth - 8.dp).offset(y = (-7).dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Hairline(Modifier.weight(1f))
                }
            }
        }

        val (lanes, laneCount) = placed
        val laneWidth = areaWidth / laneCount
        lanes.forEach { (item, lane) ->
            val startMin = ((maxOf(item.start, dayStart) - dayStart) / 60_000L).toInt()
            val endRaw = item.end ?: item.start
            val minutes = (((minOf(endRaw, dayStart + CalendarMath.DAY_MS)) - maxOf(item.start, dayStart)) / 60_000L)
                .toInt().coerceAtLeast(if (item.reminder != null) 25 else 30)
            val color = agendaColor(item)
            Column(
                Modifier
                    .offset(x = labelWidth + laneWidth * lane, y = HourHeight * (startMin / 60f))
                    .width(laneWidth - 2.dp)
                    .height(HourHeight * (minutes / 60f))
                    .padding(vertical = 1.dp)
                    .clip(Nt.shape.small)
                    .background(color.copy(alpha = 0.16f))
                    .bounceClick(pressedScale = 0.97f) { onOpen(item) }
            ) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(color))
                    Column(Modifier.padding(horizontal = 6.dp, vertical = 3.dp)) {
                        Text(item.title, fontSize = Nt.size.footnote, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (minutes >= 45) {
                            Text(timeRange(item), fontSize = Nt.size.caption, color = c.secondaryLabel, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (Fmt.isSameDay(nowTick, day)) {
            val nowMin = ((nowTick - dayStart) / 60_000L).toInt()
            Row(
                Modifier.offset(y = HourHeight * (nowMin / 60f) - 5.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    Fmt.time(nowTick),
                    fontSize = Nt.size.tiny,
                    fontWeight = FontWeight.Bold,
                    color = c.red,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(labelWidth - 6.dp)
                )
                Box(Modifier.size(10.dp).clip(CircleShape).background(c.red))
                Box(Modifier.weight(1f).height(2.dp).background(c.red))
            }
        }
    }
}

private fun Modifier.pointerInputTap(key: Any, onTapY: (Float) -> Unit): Modifier =
    pointerInput(key) {
        detectTapGestures(onTap = { o -> onTapY(o.y) })
    }

