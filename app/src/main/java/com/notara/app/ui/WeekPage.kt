package com.notara.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.Money
import com.notara.app.data.Smart
import com.notara.app.data.StudyMath
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtSegmented
import kotlin.math.roundToInt

private val DayLetters = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
private val DayNames = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

/** Ringkasan pekan: angka apa adanya, dibandingkan dengan pekan sebelumnya sampai hari yang sama. */
@Composable
internal fun WeekPage(vm: PersonalViewModel, bottomPadding: Dp, onBack: () -> Unit) {
    val c = Nt.colors
    val view by vm.view.collectAsStateWithLifecycle()
    var which by rememberSaveable { mutableIntStateOf(0) }
    LargeTitleScreen(title = "Ringkasan pekan", bottomPadding = bottomPadding, leading = { BackButton(onClick = onBack) }) {
        item(key = "which") { NtSegmented(listOf("Pekan ini", "Pekan lalu"), which, { which = it }, Modifier.padding(horizontal = Nt.space.page, vertical = 6.dp)) }
        val w = (if (which == 0) view?.week else view?.lastWeek) ?: return@LargeTitleScreen
        item(key = "head$which") {
            Text(
                "${Fmt.dayMonthLong(w.from)} sampai ${Fmt.dayMonthLong(CalendarMath.addDays(w.from, 6))}", fontSize = Nt.size.callout, color = c.secondaryLabel,
                modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 14.dp)
            )
            if (w.isEmpty) EmptyState("Belum cukup catatan", "Pakai timer fokus, tuntaskan tugas, atau centang kebiasaan. Ringkasannya terisi sendiri.")
            else Text(Smart.headline(w, which == 1), style = MaterialTheme.typography.displaySmall, color = c.label, modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 4.dp, bottom = 10.dp))
        }
        if (w.isEmpty) return@LargeTitleScreen
        if (w.focus > 0) item(key = "focus$which") { FocusWeek(w) }
        item(key = "rows$which") {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                if (w.focus > 0 || w.focusBefore > 0) Line("Belajar", Smart.duration(w.focus), Smart.change(w.focus, w.focusBefore, which == 1) { Smart.duration(it) })
                if (w.tasks > 0 || w.tasksBefore > 0) Line("Tugas selesai", "${w.tasks}", Smart.change(w.tasks, w.tasksBefore, which == 1) { "$it" })
                w.habits?.let { h -> Line("Kebiasaan terlaksana", "${(h * 100).roundToInt()}%", w.habitsBefore?.let { b -> Smart.change((h * 100).roundToInt(), (b * 100).roundToInt(), which == 1) { "$it poin" } }) }
                w.spent?.let { s -> Line("Pengeluaran", Money.format(s), w.spentBefore?.takeIf { it > 0 }?.let { b -> if (s == b) "sama dengan pekan sebelumnya" else "${Money.format(kotlin.math.abs(s - b))} ${if (s > b) "lebih banyak" else "lebih sedikit"}" }) }
                w.best?.let { Line("Paling rutin", it.habit.name, if (it.streak > 1) "${it.streak} hari beruntun" else null) }
                w.slipping?.let { Line("Sempat terlewat", it.habit.name, "wajar, bisa dimulai lagi dari yang ringan") }
            }
            Text(if (which == 0) "Dihitung di HP ini. Pembandingnya pekan lalu sampai hari dan jam yang sama." else "Dihitung di HP ini.", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 16.dp))
        }
    }
}

@Composable
private fun Line(label: String, value: String, note: String?) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
        Row(Modifier.fillMaxWidth().padding(top = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f))
            Text(value, style = Nt.text.number, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.padding(start = 12.dp).widthIn(max = 190.dp))
        }
        if (note != null) Text(note, fontSize = Nt.size.footnote, color = c.secondaryLabel)
        Spacer(Modifier.height(13.dp))
        Hairline()
    }
}

/** Menit belajar per hari. Hari paling panjang diberi angkanya. */
@Composable
private fun FocusWeek(w: Smart.Week) {
    val c = Nt.colors
    val max = w.focusPerDay.max().coerceAtLeast(1)
    val today = StudyMath.dayOfWeek(System.currentTimeMillis()) - 1
    val current = w.from == StudyMath.weekStart(System.currentTimeMillis())
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 6.dp).semantics {
            contentDescription = "Belajar per hari: " + w.focusPerDay.mapIndexed { i, m -> "${DayNames[i]} $m menit" }.joinToString(", ")
        }
    ) {
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val slot = size.width / 7
            val bar = (slot * 0.46f).coerceAtMost(28.dp.toPx())
            drawLine(c.separator, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            w.focusPerDay.forEachIndexed { i, m ->
                if (m <= 0) return@forEachIndexed
                val h = (size.height - 4.dp.toPx()) * m / max
                val r = CornerRadius(bar / 2.6f)
                drawRoundRect(if (i + 1 == w.busiest) c.accent else c.leafYoung, Offset(slot * i + (slot - bar) / 2, size.height - h), Size(bar, h), r)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            DayLetters.forEachIndexed { i, d ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d, fontSize = Nt.size.caption, color = if (current && i == today) c.accent else c.secondaryLabel, fontWeight = if (current && i == today) FontWeight.SemiBold else FontWeight.Normal)
                    Text(if (w.focusPerDay[i] > 0) "${w.focusPerDay[i]}" else " ", style = Nt.text.number, fontSize = Nt.size.caption, color = c.secondaryLabel)
                }
            }
        }
    }
}
