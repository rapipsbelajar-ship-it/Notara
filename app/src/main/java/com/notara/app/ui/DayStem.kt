package com.notara.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.Event
import com.notara.app.data.Reminder
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.leaf
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick

/** Satu hal di hari ini. */
data class DayItem(val state: State, val at: Long, val end: Long?, val allDay: Boolean, val title: String, val detail: String, val reminder: Reminder?, val event: Event?) {
    enum class State { LATE, DONE, NEXT, LATER }
}

/**
 * Susun hari dari pagi ke malam. Terlewat dari hari lain di atas, lalu yang sudah lewat, lalu yang
 * berikutnya (tepat satu), lalu sisanya. Pengingat hari ini yang jamnya lewat tetap "terlewat"
 * sampai dicentang; acara yang lewat dianggap selesai.
 */
fun dayItems(overdue: List<Reminder>, agenda: List<AgendaItem>, finished: List<Reminder>, now: Long): List<DayItem> {
    fun of(r: Reminder, state: DayItem.State) = DayItem(state, r.triggerAt, null, false, r.title.ifBlank { "Pengingat" }, "", r, null)
    val late = overdue.map { of(it, DayItem.State.LATE) } +
        agenda.filter { it.reminder != null && it.start < now }.map { DayItem(DayItem.State.LATE, it.start, null, false, it.title, "", it.reminder, null) }
    val done = finished.map { of(it, DayItem.State.DONE) } +
        agenda.filter { it.reminder == null && !it.allDay && (it.end ?: it.start) < now }.map { DayItem(DayItem.State.DONE, it.start, it.end, false, it.title, it.subtitle, null, it.event) }
    val open = agenda.filter { if (it.reminder != null) it.start >= now else it.allDay || (it.end ?: it.start) >= now }
        .sortedWith(compareBy({ it.allDay }, { it.start }))
    val coming = open.mapIndexed { i, a ->
        DayItem(if (i == 0) DayItem.State.NEXT else DayItem.State.LATER, a.start, a.end, a.allDay, a.title, if (a.reminder != null) "" else a.subtitle, a.reminder, a.event)
    }
    return late.sortedBy { it.at } + done.sortedBy { it.at } + coming
}

/** "sekarang", "25 menit lagi", "2 jam lagi". Null bila lebih dari 6 jam. */
fun untilText(at: Long, now: Long): String? {
    val min = ((at - now) / 60_000L).toInt()
    return when {
        min <= 0 -> "sekarang"
        min < 60 -> "$min menit lagi"
        min < 6 * 60 -> (min / 60).let { h -> if (min % 60 >= 30) "$h jam lebih lagi" else "$h jam lagi" }
        else -> null
    }
}

private const val DONE_SHOWN = 1
private const val LATER_SHOWN = 4

/**
 * Hari ini sebagai batang yang tumbuh ke bawah: yang selesai jadi daun, yang berikutnya jadi tunas
 * yang ditonjolkan, yang nanti masih kuncup.
 */
@Composable
fun DayStem(items: List<DayItem>, now: Long, onDone: (Reminder) -> Unit, onOpenReminder: (Reminder) -> Unit, onOpenEvent: (Event) -> Unit) {
    var allDone by rememberSaveable { mutableStateOf(false) }
    var allLater by rememberSaveable { mutableStateOf(false) }
    val done = items.filter { it.state == DayItem.State.DONE }
    val later = items.filter { it.state == DayItem.State.LATER }
    val foldDone = !allDone && done.size > DONE_SHOWN + 1
    val foldLater = !allLater && later.size > LATER_SHOWN + 1
    val rows = items.filter { it.state == DayItem.State.LATE } + (if (foldDone) emptyList() else done) +
        items.filter { it.state == DayItem.State.NEXT } + (if (foldLater) later.take(LATER_SHOWN) else later)
    Column(Modifier.fillMaxWidth()) {
        if (foldDone) FoldRow("${done.size} sudah lewat", leaves = done.size.coerceAtMost(3), first = true, last = rows.isEmpty()) { allDone = true }
        rows.forEachIndexed { i, item ->
            androidx.compose.runtime.key(item.state, item.reminder?.id, item.event?.id, item.at) {
                StemRow(
                    item, now, first = i == 0 && !foldDone, last = i == rows.lastIndex && !foldLater,
                    onDone = item.reminder?.takeIf { it.enabled }?.let { r -> { onDone(r) } },
                    onOpen = { item.reminder?.let(onOpenReminder) ?: item.event?.let(onOpenEvent) }
                )
            }
        }
        if (foldLater) FoldRow("${later.size - LATER_SHOWN} lagi nanti", leaves = 0, first = false, last = true) { allLater = true }
        else if (allLater || allDone) MoreLink("Ringkas lagi", Modifier.padding(start = 60.dp)) { allLater = false; allDone = false }
    }
}

private val StemX = 32.dp

@Composable
private fun StemRow(item: DayItem, now: Long, first: Boolean, last: Boolean, onDone: (() -> Unit)?, onOpen: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val next = item.state == DayItem.State.NEXT
    val done = item.state == DayItem.State.DONE
    val late = item.state == DayItem.State.LATE
    var ticked by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().rowClick(onClick = onOpen).stem(item.state, first, last)
            .heightIn(min = if (next) 72.dp else 52.dp).padding(start = 60.dp, end = 12.dp, top = if (next) 10.dp else 7.dp, bottom = if (next) 10.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            val time = when {
                item.allDay -> "Sepanjang hari"
                late && !Fmt.isSameDay(item.at, now) -> Fmt.reminderTime(item.at)
                item.end != null -> "${Fmt.time(item.at)} sampai ${Fmt.time(item.end)}"
                else -> Fmt.time(item.at)
            }
            val soon = if (next && !item.allDay) untilText(item.at, now) else null
            Text(
                item.title, style = if (next) Nt.text.own else androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                color = if (done) c.secondaryLabel else c.label, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Row {
                Text(
                    listOf(time, item.detail).filter { it.isNotBlank() }.joinToString(" · "), style = Nt.text.number, fontSize = Nt.size.footnote,
                    color = if (late) c.red else c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (soon != null) Text(soon, fontSize = Nt.size.footnote, fontWeight = FontWeight.SemiBold, color = c.accent, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (onDone != null) CheckCircle(ticked, onToggle = { if (!ticked) { ticked = true; haptics.success(); onDone() } }, color = if (late) c.red else c.accent, label = "Selesai: ${item.title}")
        else Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun FoldRow(text: String, leaves: Int, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().rowClick(onClick = onClick).stem(if (leaves > 0) DayItem.State.DONE else DayItem.State.LATER, first, last, leaves)
            .heightIn(min = 46.dp).padding(start = 60.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) { Text(text, fontSize = Nt.size.callout, color = c.secondaryLabel) }
}

/** Ruas batang di tepi kiri baris, dan tandanya: daun, tunas, atau kuncup. */
@Composable
private fun Modifier.stem(state: DayItem.State, first: Boolean, last: Boolean, leaves: Int = 1): Modifier {
    val c = Nt.colors
    val grown = c.stem
    val ahead = c.separator
    val paper = if (c.aurora) Color.Transparent else c.groupedBackground
    return drawBehind {
        val x = StemX.toPx()
        val y = size.height / 2
        val w = 2.dp.toPx()
        val passed = state == DayItem.State.DONE || state == DayItem.State.LATE
        // Di atas cahaya tidak ada warna kertas untuk menutup batangnya, jadi batangnya berhenti di tepi tanda.
        val gap = if (!c.aurora) 0f else when (state) { DayItem.State.NEXT -> 9.dp; DayItem.State.LATE -> 7.dp; DayItem.State.LATER -> 6.dp; DayItem.State.DONE -> 0.dp }.toPx()
        if (!first) drawLine(if (passed || state == DayItem.State.NEXT) grown else ahead, Offset(x, 0f), Offset(x, y - gap), w)
        if (!last) drawLine(if (passed) grown else ahead, Offset(x, y + gap), Offset(x, size.height), w)
        when (state) {
            DayItem.State.DONE -> for (i in 0 until leaves) {
                val at = Offset(x, y + (i - (leaves - 1) / 2f) * 8.dp.toPx())
                val left = i % 2 == 1
                leaf(at, 15.dp.toPx(), if (left) -145f else -35f, if (left) c.leafYoung else c.leaf, mirror = left)
            }
            DayItem.State.NEXT -> {
                drawCircle(paper, 8.dp.toPx(), Offset(x, y))
                if (c.aurora) drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to c.accentFill.copy(alpha = 0.85f), 1f to c.accentFill.copy(alpha = 0f), center = Offset(x, y), radius = 17.dp.toPx()), 17.dp.toPx(), Offset(x, y))
                drawCircle(c.accent, 6.dp.toPx(), Offset(x, y), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(c.accent, 2.4.dp.toPx(), Offset(x, y))
            }
            DayItem.State.LATE -> { drawCircle(paper, 6.5.dp.toPx(), Offset(x, y)); drawCircle(c.red, 4.5.dp.toPx(), Offset(x, y), style = Stroke(2.dp.toPx())) }
            DayItem.State.LATER -> { drawCircle(paper, 5.5.dp.toPx(), Offset(x, y)); drawCircle(if (c.dark) c.tertiaryLabel else Color(0xFFB9BBA9), 3.4.dp.toPx(), Offset(x, y)) }
        }
    }
}
