package com.notara.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.WeekdayInitials
import java.util.Calendar

/** Nama hari di atas kolom, mulai Senin. */
@Composable
internal fun WeekdayHeader() {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp)) {
        WeekdayInitials.forEachIndexed { i, label ->
            Text(
                label, fontSize = Nt.size.caption, color = if (i >= 5) c.tertiaryLabel else c.secondaryLabel, textAlign = TextAlign.Center, maxLines = 1,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun MonthGrid(
    year: Int, month: Int, events: List<Event>, reminders: List<Reminder>, selectedDay: Long, onSelect: (Long) -> Unit, onDoubleTap: (Long) -> Unit
) {
    val days = remember(year, month) { CalendarMath.monthGridDays(year, month) }
    val marks = remember(events, reminders, days) { dayMarks(events, reminders, days) }
    val selectedKey = CalendarMath.dayKey(selectedDay)
    val todayKey = CalendarMath.dayKey(System.currentTimeMillis())
    Column {
        days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    val cal = Calendar.getInstance().apply { timeInMillis = day }
                    val key = CalendarMath.dayKey(day)
                    DayCell(
                        number = cal.get(Calendar.DAY_OF_MONTH), inMonth = cal.get(Calendar.MONTH) == month, selected = key == selectedKey, today = key == todayKey,
                        marks = marks[key].orEmpty(), description = Fmt.fullDate(day), modifier = Modifier.weight(1f),
                        onClick = { onSelect(day) }, onDoubleClick = { onDoubleTap(day) }
                    )
                }
            }
        }
    }
}

/**
 * Warna tiap kegiatan di satu hari, satu titik satu kegiatan. Pengingat harian tidak ditandai: kalau setiap
 * hari bertanda, tandanya tidak memberi tahu apa-apa.
 */
private fun dayMarks(events: List<Event>, reminders: List<Reminder>, days: List<Long>): Map<Int, List<Int>> =
    CalendarViewModel.agenda(events, reminders.filter { it.repeatType != RepeatType.DAILY }, days.first(), CalendarMath.addDays(days.last(), 1))
        .groupBy { CalendarMath.dayKey(it.start) }
        .mapValues { (_, list) -> list.map { it.colorIndex } }

/**
 * Satu tanggal. Hari terpilih terisi penuh, hari ini bergaris tepi, dan hari yang ada kegiatannya
 * bertanda kecil di bawah angka, jadi ketiganya tidak pernah tertukar.
 */
@Composable
private fun DayCell(
    number: Int, inMonth: Boolean, selected: Boolean, today: Boolean, marks: List<Int>, description: String, modifier: Modifier,
    onClick: () -> Unit, onDoubleClick: () -> Unit
) {
    val c = Nt.colors
    val fill by animateFloatAsState(if (selected) 1f else 0f, Nt.motion.quick(), label = "daySel")
    // Sampai tiga titik; lebih dari itu, titik terakhir memanjang jadi garis kecil.
    val more = marks.size > 3
    val colors = marks.take(3).map { if (it < 0) c.secondaryLabel else eventColor(it) }
    val color = when { selected -> c.onAccent; today -> c.accent; !inMonth -> c.tertiaryLabel; else -> c.label }
    Column(
        modifier.height(50.dp).pointerTaps(onClick, onDoubleClick)
            .semantics {
                contentDescription = description + (if (today) ", hari ini" else "") + if (marks.isNotEmpty()) ", ${marks.size} kegiatan" else ""
                this.selected = selected
            }
            .drawBehind {
                val center = Offset(size.width / 2, 20.dp.toPx())
                val r = 17.dp.toPx()
                if (today && !selected) drawCircle(c.accent, r - 0.75.dp.toPx(), center, style = Stroke(1.5.dp.toPx()))
                if (fill > 0f) drawCircle(c.accentFill, r * (0.8f + 0.2f * fill), center, alpha = fill)
                val gap = 7.dp.toPx()
                colors.forEachIndexed { i, mark ->
                    val x = center.x + (i - (colors.size - 1) / 2f) * gap - if (more) 2.dp.toPx() else 0f
                    val alpha = if (inMonth) 1f else 0.5f
                    if (more && i == 2) drawRoundRect(mark, Offset(x - 2.6.dp.toPx(), 40.4.dp.toPx()), Size(9.dp.toPx(), 5.2.dp.toPx()), CornerRadius(2.6.dp.toPx()), alpha = alpha)
                    else drawCircle(mark, 2.6.dp.toPx(), Offset(x, 43.dp.toPx()), alpha = alpha)
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
            Text(
                number.toString(), style = Nt.text.number, fontSize = Nt.size.body, color = color,
                fontWeight = if (today || selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

/** Ketuk sekali = pilih, ketuk dua kali = buat acara di hari itu. */
private fun Modifier.pointerTaps(onTap: () -> Unit, onDoubleTap: () -> Unit): Modifier =
    composed {
        // v1.9: callback terbaru dibaca lewat state, jadi detektor ketukan tidak
        // dipasang ulang di semua sel setiap kali pilihan hari berubah.
        val tap by rememberUpdatedState(onTap)
        val doubleTap by rememberUpdatedState(onDoubleTap)
        pointerInput(Unit) {
            detectTapGestures(onTap = { tap() }, onDoubleTap = { doubleTap() })
        }
    }

/** Satu minggu dalam sebaris, dengan aturan tanda yang sama seperti tampilan bulan. */
@Composable
internal fun WeekStrip(weekStart: Long, events: List<Event>, reminders: List<Reminder>, selectedDay: Long, onSelect: (Long) -> Unit) {
    val days = remember(weekStart) { CalendarMath.weekDays(weekStart) }
    val marks = remember(events, reminders, weekStart) { dayMarks(events, reminders, days) }
    Column {
        WeekdayHeader()
        Row(Modifier.fillMaxWidth()) {
            days.forEach { day ->
                DayCell(
                    number = Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH), inMonth = true, selected = Fmt.isSameDay(day, selectedDay),
                    today = Fmt.isToday(day), marks = marks[CalendarMath.dayKey(day)].orEmpty(), description = Fmt.fullDate(day), modifier = Modifier.weight(1f),
                    onClick = { onSelect(day) }, onDoubleClick = { onSelect(day) }
                )
            }
        }
    }
}
