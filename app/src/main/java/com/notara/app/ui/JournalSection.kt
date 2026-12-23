package com.notara.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.HabitMath
import com.notara.app.data.JournalEntry
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rowClick
import kotlinx.coroutines.delay

private const val PAST_SHOWN = 10

/** Jurnal satu hari: mood, tulisan, mood sepekan, lalu hari-hari sebelumnya. Tersimpan otomatis. */
@Composable
internal fun JournalSection(vm: SelfViewModel, todayKey: Int, createRequest: Int, onCreateHandled: () -> Unit) {
    val c = Nt.colors
    val entriesOrNull by vm.journal.collectAsStateWithLifecycle()
    val entries = entriesOrNull.orEmpty()
    var dayKey by rememberSaveable { mutableIntStateOf(todayKey) }
    if (dayKey > todayKey) dayKey = todayKey
    val entry = entries.firstOrNull { it.dayKey == dayKey }
    val focus = remember { FocusRequester() }
    LaunchedEffect(createRequest, entriesOrNull != null) {
        if (createRequest == 0 || entriesOrNull == null) return@LaunchedEffect
        dayKey = todayKey
        delay(120) // editor hari ini perlu tersusun dulu sebelum menerima fokus
        runCatching { focus.requestFocus() }
        onCreateHandled()
    }

    // Editor per hari: isi ikut berganti saat hari diganti.
    key(dayKey, entriesOrNull == null) {
        var mood by rememberSaveable { mutableIntStateOf(entry?.mood ?: 0) }
        var text by rememberSaveable { mutableStateOf(entry?.text ?: "") }
        var dirty by remember { mutableStateOf(false) }
        val latest by rememberUpdatedState(Triple(dayKey, mood, text))
        val save = { if (dirty) { vm.saveJournal(latest.first, latest.second, latest.third); dirty = false } }
        LaunchedEffect(text, mood) { if (dirty) { delay(1_000); save() } }
        DisposableEffect(Unit) { onDispose { save() } }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { save() }

        Column {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Hari sebelumnya") { save(); dayKey = HabitMath.addDays(dayKey, -1) }
                Text(
                    if (dayKey == todayKey) "Hari ini" else Fmt.capitalized(Fmt.mediumDate(HabitMath.startOfDayKey(dayKey))),
                    fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).bounceClick(enabled = dayKey != todayKey) { save(); dayKey = todayKey }.padding(vertical = 10.dp)
                )
                BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Hari berikutnya", enabled = dayKey < todayKey) { save(); dayKey = HabitMath.addDays(dayKey, 1) }
            }
            MoodPicker(mood, Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { mood = it; dirty = true }
            Box(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 16.dp).heightIn(min = 168.dp)) {
                val style = Nt.text.own.copy(fontWeight = FontWeight.Normal, lineHeight = 1.5.em, color = c.label)
                if (text.isEmpty()) Text(if (dayKey == todayKey) "Apa yang terjadi hari ini?" else "Hari ini kosong. Masih bisa diisi.", style = style, color = c.tertiaryLabel)
                BasicTextField(
                    value = text, onValueChange = { text = it.take(20_000); dirty = true }, textStyle = style, cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 168.dp).focusRequester(focus).semantics { contentDescription = "Isi jurnal" }
                )
            }
        }
    }

    val week = remember(entries, todayKey) { HabitMath.moodWeek(entries, todayKey) }
    val average = HabitMath.averageMood(week.map { it.second })
    val streak = remember(entries, todayKey) { HabitMath.journalStreak(entries, todayKey) }
    Hairline(Modifier.padding(horizontal = Nt.space.page))
    PageHeader("Sepekan ini", detail = if (streak > 1) "$streak hari berturut-turut" else null)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        week.forEach { (day, mood) ->
            Column(
                Modifier.weight(1f).bounceClick { dayKey = day }.padding(vertical = 4.dp).semantics { contentDescription = Fmt.weekdayLong(HabitMath.startOfDayKey(day)) + ", " + (MoodLabels.getOrNull(mood - 1) ?: "belum diisi") },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (mood in 1..5) MoodFace(mood, size = 32.dp) else Box(Modifier.size(32.dp).border(1.4.dp, c.separator, CircleShape))
                Spacer(Modifier.height(6.dp))
                Text(
                    Fmt.weekdayShort(HabitMath.startOfDayKey(day)).take(3), fontSize = Nt.size.caption, color = if (day == todayKey) c.accent else c.secondaryLabel,
                    fontWeight = if (day == todayKey) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.clearAndSetSemantics { }
                )
            }
        }
    }
    Text(
        if (average == null) "Pilih wajah tiap hari, polanya akan terlihat di sini." else "Rata-ratanya ${MoodLabels[(Math.round(average).toInt() - 1).coerceIn(0, 4)].lowercase()}.",
        fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 10.dp)
    )

    var all by rememberSaveable { mutableStateOf(false) }
    val past = remember(entries, todayKey) { entries.filter { it.dayKey != todayKey } }
    if (past.isNotEmpty()) {
        PageHeader("Sebelumnya")
        past.take(if (all) 200 else PAST_SHOWN).forEachIndexed { i, e ->
            if (i > 0) Hairline(Modifier.padding(horizontal = Nt.space.page))
            JournalRow(e) { dayKey = e.dayKey }
        }
        if (!all && past.size > PAST_SHOWN) MoreLink("${past.size - PAST_SHOWN} hari lagi", Modifier.padding(start = 12.dp)) { all = true }
    }
}

@Composable
private fun JournalRow(e: JournalEntry, onClick: () -> Unit) {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().rowClick(onClick = onClick).padding(horizontal = Nt.space.page, vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(Fmt.capitalized(Fmt.mediumDate(HabitMath.startOfDayKey(e.dayKey))), fontSize = Nt.size.footnote, color = c.secondaryLabel)
            if (e.text.isNotBlank()) Text(
                e.text.trim().replace('\n', ' '), style = Nt.text.own.copy(fontWeight = FontWeight.Normal, lineHeight = 1.4.em), fontSize = Nt.size.body, color = c.label,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
            )
        }
        if (e.mood in 1..5) MoodFace(e.mood, Modifier.padding(start = 14.dp, top = 2.dp), size = 28.dp)
    }
}
