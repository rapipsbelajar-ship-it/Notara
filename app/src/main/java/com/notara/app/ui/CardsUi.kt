package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.CardDraft
import com.notara.app.data.CardMath
import com.notara.app.data.Flashcard
import com.notara.app.data.Subject
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

/** Kartu hafalan per mata pelajaran, dan yang sudah waktunya diulang. */
@Composable
internal fun CardsSection(vm: LearnViewModel, newCard: Int) {
    val c = Nt.colors
    val all by vm.cards.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Flashcard?>(null) }
    var deck by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(newCard) { if (newCard > 0) editing = Flashcard(front = "", back = "") }
    val cards = all ?: return
    val now = System.currentTimeMillis()
    if (cards.isEmpty()) {
        EmptyState(
            "Belum ada kartu", "Tulis pertanyaan dan jawabannya, lalu Notara menanyakannya lagi saat kamu hampir lupa. Kartu juga bisa dibuat dari catatan dan PDF.",
            action = "Buat kartu", onAction = { editing = Flashcard(front = "", back = "") }
        )
    } else {
        val due = remember(cards, now / 60_000) { CardMath.due(cards, now) }
        Column(Modifier.padding(horizontal = Nt.space.page).padding(top = 14.dp).fillMaxWidth().clip(Nt.shape.large).background(c.accentWash).padding(20.dp)) {
            Text(if (due.isEmpty()) "Semua kartu sudah diulang" else "${due.size} kartu menunggu diulang", style = Nt.text.own, color = c.label)
            Text(
                if (due.isNotEmpty()) "Sekitar ${(due.size * 12 / 60).coerceAtLeast(1)} menit" else nextDue(cards, now), fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 4.dp)
            )
            NtFilledButton(if (due.isEmpty()) "Latihan bebas" else "Mulai", Modifier.padding(top = 14.dp).fillMaxWidth(), quiet = due.isEmpty()) { vm.startReview(cards) }
        }
        PageHeader("Kumpulan", detail = "${cards.size} kartu")
        val decks = remember(cards, subjects) { cards.groupBy { it.subjectId }.toList().sortedBy { (id, _) -> subjects.firstOrNull { it.id == id }?.name?.lowercase() ?: "\uFFFF" } }
        decks.forEachIndexed { i, (id, list) ->
            val subject = subjects.firstOrNull { it.id == id }
            val waiting = list.count { it.dueAt <= now }
            val known = list.count { it.box >= CardMath.KNOWN }
            Column(Modifier.fillMaxWidth().rowClick { deck = id ?: 0L }.then(if (i > 0) Modifier.topDivider(Nt.space.page) else Modifier).padding(horizontal = Nt.space.page, vertical = 13.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(subjectColor(subject)))
                    Text(subject?.name ?: "Tanpa pelajaran", fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                    Text(if (waiting > 0) "$waiting menunggu" else "${list.size} kartu", fontSize = Nt.size.footnote, color = if (waiting > 0) c.accent else c.secondaryLabel)
                }
                StemProgress(known.toFloat() / list.size, Modifier.fillMaxWidth().padding(start = 19.dp, top = 8.dp), color = subjectColor(subject), description = "$known dari ${list.size} kartu sudah hafal")
                Text("$known dari ${list.size} sudah hafal", fontSize = Nt.size.caption, color = c.secondaryLabel, modifier = Modifier.padding(start = 19.dp, top = 4.dp))
            }
        }
    }
    deck?.let { id ->
        val list = cards.filter { (it.subjectId ?: 0L) == id }
        if (list.isEmpty()) deck = null
        else DeckSheet(subjects.firstOrNull { it.id == id }?.name ?: "Tanpa pelajaran", list, { deck = null }, onReview = { deck = null; vm.startReview(list) }) { editing = it }
    }
    editing?.let { card -> CardEditorSheet(card, subjects, { editing = null }, onSave = { editing = null; vm.saveCard(it) }, onDelete = { editing = null; vm.deleteCard(it) }) }
}

private fun nextDue(cards: List<Flashcard>, now: Long): String {
    val next = cards.minOf { it.dueAt }
    val days = ((CalendarMath.startOfDay(next) - CalendarMath.startOfDay(now)) / 86_400_000.0).let { Math.round(it) }
    return "Berikutnya " + if (days <= 0L) "pukul ${Fmt.time(next)}" else if (days == 1L) "besok" else "$days hari lagi"
}

/** Titik-titik kotak Leitner: makin penuh makin hafal. */
@Composable
private fun BoxDots(card: Flashcard) {
    val c = Nt.colors
    Row(Modifier.semantics { contentDescription = "Tingkat hafal ${card.box} dari 5" }, Arrangement.spacedBy(3.dp)) {
        repeat(CardMath.DAYS.size - 1) { i -> Box(Modifier.size(5.dp).clip(CircleShape).background(if (i < card.box) c.accent else c.fill)) }
    }
}

@Composable
private fun DeckSheet(title: String, cards: List<Flashcard>, onDismiss: () -> Unit, onReview: () -> Unit, onEdit: (Flashcard) -> Unit) {
    val c = Nt.colors
    val waiting = cards.count { it.dueAt <= System.currentTimeMillis() }
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle(title, "${cards.size} kartu")
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 460.dp)) {
            items(cards, key = { it.id }) { card ->
                Row(Modifier.fillMaxWidth().rowClick { onEdit(card) }.topDivider(Nt.space.page).padding(horizontal = Nt.space.page, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(card.front, fontSize = Nt.size.body, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(card.back.replace('\n', ' '), fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BoxDots(card)
                }
            }
        }
        NtFilledButton(if (waiting > 0) "Ulangi $waiting kartu" else "Latihan bebas", Modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet, vertical = 14.dp), onClick = onReview)
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
internal fun CardEditorSheet(card: Flashcard, subjects: List<Subject>, onDismiss: () -> Unit, onSave: (Flashcard) -> Unit, onDelete: ((Flashcard) -> Unit)? = null) {
    var front by rememberSaveable { mutableStateOf(card.front) }
    var back by rememberSaveable { mutableStateOf(card.back) }
    var subject by rememberSaveable { mutableStateOf(card.subjectId) }
    var removing by remember { mutableStateOf(false) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 30.dp)) {
            SheetHeader(
                title = if (card.id == 0L) "Kartu baru" else "Kartu", confirmText = "Simpan", confirmEnabled = front.isNotBlank() && back.isNotBlank(), onCancel = onDismiss,
                onConfirm = { onSave(card.copy(front = front.trim(), back = back.trim(), subjectId = subject)) }
            )
            NtSection(header = "Depan") { CellTextField(front, { front = it.take(600) }, "Pertanyaan atau istilah", singleLine = false, minHeight = 80) }
            NtSection(header = "Belakang") { CellTextField(back, { back = it.take(2_000) }, "Jawabannya", singleLine = false, minHeight = 110) }
            if (subjects.isNotEmpty()) NtSection {
                MenuPickerRow(
                    title = "Pelajaran", value = subjects.firstOrNull { it.id == subject }?.name ?: "Tidak ada",
                    options = listOf<Pair<Long?, String>>(null to "Tidak ada") + subjects.map { it.id to it.name }, onPick = { subject = it }
                )
            }
            if (card.id != 0L && onDelete != null) NtSection { NtActionRow("Hapus kartu", color = Nt.colors.red, centered = true) { removing = true } }
        }
    }
    if (removing) NtAlert("Hapus kartu ini?", "Riwayat ulangannya ikut terhapus.", confirmText = "Hapus", destructive = true, onConfirm = { onDelete?.invoke(card) }, onDismiss = { removing = false })
}

/** Calon kartu dari catatan atau PDF: pilih, perbaiki, atau tambah sendiri sebelum disimpan. */
@Composable
internal fun CardDraftSheet(vm: LearnViewModel, found: List<CardDraft>, noteId: Long?, subjectId: Long?, empty: String, start: String = "", onDismiss: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val drafts = remember(found) { mutableStateListOf<CardDraft>().apply { addAll(found) } }
    val off = remember(found) { mutableStateListOf<CardDraft>() }
    var subject by rememberSaveable { mutableStateOf(subjectId) }
    // -1 = tidak ada yang disunting; sama dengan banyaknya calon = kartu baru.
    var editing by remember { mutableStateOf(if (start.isNotEmpty()) found.size else -1) }
    val chosen = drafts.filter { it !in off }
    NtSheet(onDismissRequest = onDismiss) {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { SheetTitle("Kartu hafalan", if (found.isEmpty()) empty else "Ditemukan dari isinya. Ketuk untuk memperbaiki, lepas centang yang tidak perlu.") }
            BarTextButton("Tulis") { editing = drafts.size }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 420.dp)) {
            items(drafts.size) { i ->
                val d = drafts[i]
                val on = d !in off
                Row(Modifier.fillMaxWidth().topDivider(Nt.space.page).padding(start = Nt.space.page - 12.dp, end = Nt.space.page), verticalAlignment = Alignment.CenterVertically) {
                    CheckCircle(on, onToggle = { haptics.tick(); if (on) off += d else off -= d }, color = c.accent)
                    Column(Modifier.weight(1f).rowClick { editing = i }.padding(start = 4.dp, top = 10.dp, bottom = 10.dp)) {
                        Text(d.front, fontSize = Nt.size.body, color = if (on) c.label else c.secondaryLabel, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(d.back, fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (d.from.isNotEmpty()) Text(d.from, fontSize = Nt.size.caption, color = c.accent, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
        if (drafts.isNotEmpty()) {
            if (subjects.isNotEmpty()) NtSection {
                MenuPickerRow(
                    title = "Pelajaran", value = subjects.firstOrNull { it.id == subject }?.name ?: "Tidak ada",
                    options = listOf<Pair<Long?, String>>(null to "Tidak ada") + subjects.map { it.id to it.name }, onPick = { subject = it }
                )
            }
            NtFilledButton("Simpan ${chosen.size} kartu", Modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet, vertical = 14.dp), enabled = chosen.isNotEmpty()) {
                vm.saveCards(chosen.map { Flashcard(noteId = noteId?.takeIf { id -> id != 0L }, subjectId = subject, front = it.front, back = it.back) })
                haptics.success()
                onDismiss()
            }
        }
        Spacer(Modifier.height(18.dp))
    }
    if (editing >= 0) {
        val old = drafts.getOrNull(editing)
        CardEditorSheet(Flashcard(front = old?.front ?: start, back = old?.back ?: "", subjectId = subject), emptyList(), { editing = -1 }, onSave = { made ->
            val next = CardDraft(made.front, made.back, old?.from.orEmpty())
            if (old == null) drafts += next else { off -= old; drafts[editing] = next }
            editing = -1
        })
    }
}

/** Mengulang kartu satu per satu: ingat dulu, balik, lalu jujur pada diri sendiri. */
@Composable
internal fun ReviewPage(vm: LearnViewModel) {
    val review = vm.review ?: return
    val c = Nt.colors
    val haptics = rememberHaptics()
    BackHandler { vm.closeReview() }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().navigationBarsPadding()) {
        val card = review.card
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BarIconButton(Icons.Rounded.Close, "Tutup ulangan") { vm.closeReview() }
            StemProgress(1f - review.queue.size.toFloat() / review.total.coerceAtLeast(1), Modifier.weight(1f).padding(horizontal = 10.dp), description = "${review.queue.size} kartu lagi")
            Text(if (card == null) "" else "${review.queue.size} lagi", style = Nt.text.number, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.widthIn(min = 52.dp).padding(end = 12.dp), textAlign = TextAlign.End)
        }
        if (card == null) { ReviewDone(review) { vm.closeReview() }; return@Column }
        // Kunci menyertakan ulangannya, jadi kartu yang sama di akhir mulai lagi dari depan.
        val turn = card.id to card.reviews
        var shown by rememberSaveable(turn) { mutableStateOf(false) }
        AnimatedContent(
            card to turn, Modifier.weight(1f).fillMaxWidth(), contentKey = { it.second },
            transitionSpec = { (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(200)) { -it / 3 } + fadeOut(tween(140))) }, label = "card"
        ) { (now, id) -> FlipCard(now, shown && id == turn) { if (!shown) { haptics.tick(); shown = true } } }
        if (!shown) NtFilledButton("Lihat jawaban", Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 18.dp).heightIn(min = 58.dp)) { haptics.tick(); shown = true }
        else Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 18.dp), Arrangement.spacedBy(12.dp)) {
            AnswerButton("Lupa", "ditanya lagi nanti", c.fill, c.label, Modifier.weight(1f)) { haptics.tap(); vm.answer(false) }
            AnswerButton("Ingat", if (review.practice) "latihan bebas" else CardMath.nextLabel(card), c.accentFill, c.onAccent, Modifier.weight(1f)) { haptics.success(); vm.answer(true) }
        }
    }
}

@Composable
private fun AnswerButton(label: String, detail: String, back: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(Nt.shape.medium).background(back).bounceClick(onClick = onClick).heightIn(min = 58.dp).padding(vertical = 9.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(label, fontSize = Nt.size.body, color = ink)
        Text(detail, fontSize = Nt.size.caption, color = ink.copy(alpha = 0.78f))
    }
}

@Composable
private fun FlipCard(card: Flashcard, shown: Boolean, onFlip: () -> Unit) {
    val c = Nt.colors
    val turn = remember { Animatable(0f) }
    LaunchedEffect(shown) { turn.animateTo(if (shown) 180f else 0f, tween(420, easing = Nt.motion.ease)) }
    Box(Modifier.fillMaxSize().padding(horizontal = Nt.space.page, vertical = 10.dp), Alignment.Center) {
        val back = turn.value > 90f
        Column(
            Modifier.fillMaxSize().graphicsLayer { rotationY = turn.value; cameraDistance = 14f * density }.clip(Nt.shape.large).background(if (c.dark) c.cell else c.elevated)
                .bounceClick(pressedScale = 0.99f, onClick = onFlip).graphicsLayer { if (turn.value > 90f) rotationY = 180f }.verticalScroll(rememberScrollState()).padding(26.dp),
            Arrangement.Center, Alignment.CenterHorizontally
        ) {
            if (back) Text(card.front, fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 18.dp))
            val text = if (back) card.back else card.front
            Text(
                text, style = Nt.text.own, fontSize = if (text.length < 60) 27.sp else if (text.length < 200) 21.sp else 17.sp, lineHeight = if (text.length < 60) 36.sp else if (text.length < 200) 30.sp else 26.sp,
                color = c.label, textAlign = if ('\n' in text) TextAlign.Start else TextAlign.Center
            )
        }
    }
}

@Composable
private fun ReviewDone(review: LearnViewModel.Review, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = Nt.space.page), Arrangement.Center, Alignment.CenterHorizontally) {
        EmptyState(
            if (review.forgotten.isEmpty()) "Semuanya ingat" else "${review.remembered} dari ${review.total} langsung ingat",
            if (review.practice) "Ini latihan bebas, jadi jadwal ulangnya tetap." else if (review.forgotten.isEmpty()) "Kartu-kartu ini akan muncul lagi makin jarang." else "${review.forgotten.size} kartu yang tadi lupa ditanyakan lagi besok."
        )
        NtFilledButton("Selesai", Modifier.fillMaxWidth(), onClick = onClose)
        Spacer(Modifier.height(40.dp))
    }
}
