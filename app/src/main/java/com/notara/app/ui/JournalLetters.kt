package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.FutureLetter
import com.notara.app.data.HabitMath
import com.notara.app.data.LetterTime
import com.notara.app.data.Letters
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MonthDatePicker
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.leaf
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick

/** v3.1: surat untuk diri sendiri. Yang tersegel tidak bisa dibaca sebelum harinya, termasuk dari sini. */
@Composable
fun JournalLetters(vm: JournalViewModel, bottomPadding: Dp, onBack: () -> Unit) {
    val letters by vm.letters.collectAsStateWithLifecycle()
    val name by vm.name.collectAsStateWithLifecycle()
    var todayKey by remember { mutableIntStateOf(CalendarMath.dayKey(System.currentTimeMillis())) }
    OnNewDay { todayKey = CalendarMath.dayKey(System.currentTimeMillis()) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var reading by rememberSaveable { mutableLongStateOf(0L) }
    var sealed by remember { mutableStateOf<FutureLetter?>(null) }
    val open = letters.firstOrNull { it.id == reading }
    BackHandler { if (reading != 0L) reading = 0L else onBack() }

    if (writing) { LetterWriter(vm, name, todayKey) { writing = false }; return }
    if (open != null) { LetterReader(open, vm) { reading = 0L }; return }

    val ready = letters.filter { Letters.ready(it, todayKey) }
    val waiting = letters.filter { Letters.sealed(it, todayKey) }
    val done = letters.filter { it.openedAt > 0L }.sortedByDescending { it.openedAt }
    LargeTitleScreen(
        "Surat untuk nanti", bottomPadding = bottomPadding, leading = { BackButton("Kembali ke Jurnal", onBack) }, trailing = { if (letters.isNotEmpty()) BarIconButton(Icons.Rounded.Add, "Tulis surat") { writing = true } }
    ) {
        if (letters.isEmpty()) item { EmptyState("Belum ada surat", "Tulis sesuatu untuk dirimu nanti. Suratnya tersegel sampai hari yang kamu pilih, lalu Notara mengingatkanmu tanpa menyebut isinya.", action = "Tulis surat") { writing = true } }
        if (ready.isNotEmpty()) item(key = "ready") { PageHeader("Sudah boleh dibuka"); ready.forEach { l -> LetterRow(l, "Ditulis " + Fmt.date(l.createdAt), Envelope.READY) { vm.openLetter(l.id); reading = l.id } } }
        if (waiting.isNotEmpty()) item(key = "sealed") {
            PageHeader("Tersegel")
            waiting.forEach { l -> LetterRow(l, "Dibuka ${Fmt.date(HabitMath.startOfDayKey(l.openDay))}, ${Letters.until(l, todayKey)}", Envelope.SEALED) { sealed = l } }
        }
        if (done.isNotEmpty()) item(key = "opened") { PageHeader("Sudah dibaca"); done.forEach { l -> LetterRow(l, "Ditulis ${Fmt.date(l.createdAt)}", Envelope.OPEN) { reading = l.id } } }
    }
    sealed?.let { l ->
        NtAlert(
            "Masih tersegel", "Surat ini baru bisa dibuka ${Fmt.date(HabitMath.startOfDayKey(l.openDay))}. Kalau sudah tidak diinginkan, suratnya bisa dihapus tanpa dibaca.", "Hapus surat", destructive = true, dismissText = "Biarkan",
            onConfirm = { vm.deleteLetter(l.id) }, onDismiss = { sealed = null }
        )
    }
}

private enum class Envelope { SEALED, READY, OPEN }

@Composable
private fun LetterRow(l: FutureLetter, detail: String, look: Envelope, onClick: () -> Unit) {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().rowClick(onClick = onClick).padding(horizontal = Nt.space.page, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        EnvelopeArt(look, Modifier.size(width = 46.dp, height = 36.dp))
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(l.title.ifBlank { "Surat tanpa judul" }, style = Nt.text.own, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

/** Amplop bersegel daun. */
@Composable
private fun EnvelopeArt(look: Envelope, modifier: Modifier) {
    val c = Nt.colors
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val line = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val edge = if (look == Envelope.READY) c.accent else c.stem
        val top = if (look == Envelope.OPEN) h * 0.30f else 0f
        drawRoundRect(if (look == Envelope.READY) c.accentWash else c.fill, Offset(0f, top), androidx.compose.ui.geometry.Size(w, h - top), CornerRadius(4.dp.toPx()))
        drawRoundRect(edge, Offset(0f, top), androidx.compose.ui.geometry.Size(w, h - top), CornerRadius(4.dp.toPx()), style = line)
        val flap = Path().apply { moveTo(1.dp.toPx(), top + 2.dp.toPx()); lineTo(w / 2, if (look == Envelope.OPEN) 1.dp.toPx() else h * 0.56f); lineTo(w - 1.dp.toPx(), top + 2.dp.toPx()) }
        drawPath(flap, edge, style = line)
        if (look != Envelope.OPEN) {
            val at = Offset(w / 2, h * 0.60f)
            leaf(at, 13.dp.toPx(), -52f, c.leaf)
            leaf(at, 12.dp.toPx(), -128f, c.leafYoung, mirror = true)
        }
    }
}

/** Membaca surat yang harinya sudah tiba. */
@Composable
private fun LetterReader(l: FutureLetter, vm: JournalViewModel, onBack: () -> Unit) {
    val c = Nt.colors
    var ask by remember { mutableStateOf(false) }
    var shown by rememberSaveable { mutableStateOf(!loopsAllowed()) }
    LaunchedEffect(Unit) { shown = true }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton("Kembali ke surat", onBack)
            Box(Modifier.weight(1f))
            BarIconButton(Icons.Rounded.Delete, "Hapus surat", tint = c.secondaryLabel) { ask = true }
        }
        AnimatedContent(shown, transitionSpec = { (fadeIn(tween(700)) + scaleIn(tween(700, easing = Nt.motion.ease), 0.96f)) togetherWith fadeOut(tween(100)) }, label = "surat") { on ->
            if (on) Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 28.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                    Text("Ditulis " + Fmt.date(l.createdAt), fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    if (l.title.isNotBlank()) Text(l.title, style = Nt.text.page, fontSize = Nt.size.display, color = c.label, modifier = Modifier.padding(top = 8.dp))
                    SelectionContainer { Text(l.text, style = Nt.text.own.copy(fontWeight = FontWeight.Normal, lineHeight = 1.6.em), fontSize = Nt.size.heading, color = c.label, modifier = Modifier.padding(top = 18.dp)) }
                    Text("Dari dirimu yang dulu", style = Nt.text.own.copy(fontWeight = FontWeight.Normal), fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 30.dp, bottom = 40.dp))
                }
            } else Box(Modifier.fillMaxSize())
        }
    }
    if (ask) NtAlert("Hapus surat ini?", "Suratnya tidak bisa dikembalikan.", "Hapus", destructive = true, onConfirm = { vm.deleteLetter(l.id); onBack() }, onDismiss = { ask = false })
}

private fun loopsAllowed() = Motion.infinite

/** Menulis surat dan memilih kapan boleh dibuka. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterWriter(vm: JournalViewModel, name: String, todayKey: Int, onDone: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    var title by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var time by rememberSaveable { mutableStateOf<LetterTime?>(LetterTime.QUARTER) }
    var custom by rememberSaveable { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var leave by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val day = time?.from(todayKey) ?: custom
    fun back() { focus.clearFocus(); if (text.isBlank() && title.isBlank()) onDone() else leave = true }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { BackButton("Batal menulis surat") { back() } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Nt.space.page)) {
            Text(if (name.isBlank()) "Untuk diriku nanti" else "Untuk $name, nanti", style = Nt.text.page, fontSize = Nt.size.display, color = c.label, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
            val heading = Nt.text.own.copy(fontSize = Nt.size.title, color = c.label)
            Box {
                if (title.isEmpty()) Text("Judul, kalau mau", style = heading.copy(fontWeight = FontWeight.Normal), color = c.tertiaryLabel)
                BasicTextField(
                    title, { title = it.replace("\n", " ").take(120) }, textStyle = heading, cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Judul surat" }
                )
            }
            val body = Nt.text.own.copy(fontWeight = FontWeight.Normal, lineHeight = 1.55.em, fontSize = Nt.size.heading, color = c.label)
            Box(Modifier.padding(top = 12.dp)) {
                if (text.isEmpty()) Text("Halo, diriku. Waktu kamu membaca ini...", style = body, color = c.tertiaryLabel)
                BasicTextField(
                    text, { text = it.take(50_000) }, textStyle = body, cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp).semantics { contentDescription = "Isi surat" }
                )
            }
        }
        Hairline()
        Column(Modifier.fillMaxWidth().background(c.bar).navigationBarsPadding().padding(horizontal = Nt.space.page).padding(top = 12.dp, bottom = 12.dp)) {
            Text("Boleh dibuka" + if (day > 0) " ${Fmt.date(HabitMath.startOfDayKey(day))}" else "", fontSize = Nt.size.small, color = c.secondaryLabel)
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) {
                LetterTime.entries.forEach { t -> WordChip(t.label, time == t) { time = t } }
                WordChip("Tanggal lain", time == null && custom != 0) { focus.clearFocus(); picking = true }
            }
            NtFilledButton("Segel surat", Modifier.fillMaxWidth(), enabled = text.isNotBlank() && day > todayKey && !saving) {
                saving = true
                haptics.success()
                val now = System.currentTimeMillis()
                vm.saveLetter(FutureLetter(title = title.trim(), text = text.trimEnd(), openDay = day, createdAt = now, updatedAt = now)) { ok -> if (ok) { vm.say("Suratnya tersegel sampai ${Fmt.date(HabitMath.startOfDayKey(day))}"); onDone() } else saving = false }
            }
        }
    }
    if (picking) {
        var at by remember { mutableLongStateOf(HabitMath.startOfDayKey(if (custom > todayKey) custom else HabitMath.addDays(todayKey, 30))) }
        NtSheet({ picking = false }) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                val key = CalendarMath.dayKey(at)
                SheetHeader("Kapan dibuka", confirmText = "Pilih", confirmEnabled = key > todayKey, onCancel = { picking = false }, onConfirm = { custom = key; time = null; picking = false })
                MonthDatePicker(at, { at = it })
                if (key <= todayKey) Text("Pilih hari setelah hari ini.", fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    if (leave) NtAlert("Buang surat ini?", "Suratnya belum disegel, jadi tulisannya tidak disimpan.", "Buang", destructive = true, dismissText = "Lanjut menulis", onConfirm = onDone, onDismiss = { leave = false })
}
