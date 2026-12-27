package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.DiaryShelf
import com.notara.app.data.FutureLetter
import com.notara.app.data.HabitMath
import com.notara.app.data.JournalMedia
import com.notara.app.data.JournalPage
import com.notara.app.data.JournalRecall
import com.notara.app.data.JournalSettings
import com.notara.app.data.JournalStats
import com.notara.app.data.JournalTime
import com.notara.app.data.JournalVoice
import com.notara.app.data.Keys
import com.notara.app.data.Letters
import com.notara.app.data.MoodDay
import com.notara.app.data.MoodSpan
import com.notara.app.data.Moods
import com.notara.app.data.Recall
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.scene.MoodScene
import java.util.Calendar

/** Pintu dari halaman Jurnal ke halaman lain. */
class JournalDoors(
    /** Curhatan baru di hari itu, dengan suasana hati dan emosi yang sudah dipilih. */
    val onWrite: (dayKey: Int, mood: Int, emotions: String) -> Unit = { _, _, _ -> },
    val onOpen: (Long) -> Unit = {},
    /** 0 riwayat, 1 perjalanan emosi. */
    val onShelf: (Int) -> Unit = {},
    val onLetters: () -> Unit = {},
    val onPrivacy: () -> Unit = {},
    /** Minta PIN untuk seluruh jurnal. */
    val onUnlock: () -> Unit = {},
    /** Pastikan PIN Notara terpasang, lalu lanjutkan. */
    val onNeedLock: (() -> Unit) -> Unit = { it() }
)

/**
 * v3.1: halaman depan Jurnal. Dari atas: hari, pemandangan yang mengikuti suasana hati, sapaan, pilihan suasana hati,
 * tanggapan, isi hari itu, lalu yang lebih jauh ke belakang. Hari lain hanya menampilkan hari itu saja.
 */
@Composable
internal fun JournalSection(vm: JournalViewModel, todayKey: Int, closed: Boolean, doors: JournalDoors) {
    val c = Nt.colors
    val pages by vm.pages.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val media by vm.media.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val name by vm.name.collectAsStateWithLifecycle()
    val talks by vm.talks.collectAsStateWithLifecycle()
    var picked by rememberSaveable { mutableIntStateOf(0) }
    val dayKey = if (picked == 0 || picked > todayKey) todayKey else picked
    val today = dayKey == todayKey
    var hour by remember(todayKey, pages, logs) { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    OnNewDay { hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val setup = settings
    if (setup == null || pages == null) { Spacer(Modifier.height(640.dp)); return }
    if (closed) { ClosedJournal(hour, setup, { doors.onWrite(todayKey, 0, "") }, doors.onUnlock); return }

    val opened = vm.unlocked
    val all = remember(pages, opened) { JournalStats.shielded(pages.orEmpty(), opened) }
    val days = remember(all, logs) { JournalStats.days(all, logs) }
    val day = days[dayKey]
    val latest = remember(day) { day?.moments?.lastOrNull { it.mood in 1..5 } }
    val mood = latest?.mood ?: 0
    val written = remember(all, dayKey) { all.filter { it.dayKey == dayKey }.sortedBy { it.at } }

    Column {
        val sceneHour = if (!setup.sceneHours) 12 else if (today) hour else latest?.let { JournalTime.minutes(it.at, it.offsetMin) / 60 } ?: 12
        Hero(mood, sceneHour, dayKey, today, { picked = if (it >= todayKey) 0 else it }) {
            if (today) JournalVoice.hello(name, hour, dayKey, written.isNotEmpty())
            else Fmt.capitalized(Fmt.fullDate(HabitMath.startOfDayKey(dayKey))) to (JournalStats.today(day) ?: "Belum ada catatan. Masih bisa diisi kalau kamu mau.")
        }
        MoodPicker(mood, Modifier.padding(horizontal = 10.dp), size = 50.dp) { vm.logMood(dayKey, it, if (it == mood && latest?.logId != 0L) latest?.emotions?.let(Keys::join).orEmpty() else "") }

        // Emosi melengkapi pilihan yang baru dibuat di sini; yang berasal dari curhatan diubah di halamannya.
        val fromLog = latest != null && latest.logId != 0L
        AnimatedVisibility(mood != 0 && fromLog, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            FeelingRow(mood, latest?.emotions?.let(Keys::join).orEmpty(), Modifier.padding(top = 10.dp)) { vm.logMood(dayKey, mood, it) }
        }
        val heavy = remember(days, todayKey) { JournalStats.heavyDays(days, todayKey) }
        val reply = if (!today || mood == 0 || !talks) null else JournalVoice.reply(mood, latest?.emotions.orEmpty(), name, hour, dayKey, (day?.moods?.size ?: 1) - 1, heavy)
        AnimatedContent(reply, transitionSpec = { fadeIn(Nt.motion.move()) togetherWith fadeOut(Nt.motion.quick()) }, label = "tanggapan") { r ->
            if (r != null) Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 18.dp)) {
                Text(r.open, style = Nt.text.own, fontSize = Nt.size.title, color = c.label)
                if (r.ask.isNotEmpty()) Text(r.ask, style = Nt.text.own.copy(fontWeight = FontWeight.Normal), fontSize = Nt.size.heading, color = c.secondaryLabel, modifier = Modifier.padding(top = 3.dp))
            } else Spacer(Modifier.fillMaxWidth())
        }
        NtFilledButton(
            if (written.isEmpty()) "Tulis curhatan" else "Tulis lagi", Modifier.padding(horizontal = Nt.space.page).padding(top = 18.dp), compact = true, quiet = written.isNotEmpty(), icon = Icons.Rounded.Edit
        ) { doors.onWrite(dayKey, mood, if (fromLog) latest?.emotions?.let(Keys::join).orEmpty() else "") }

        DayPart(day, written, media, today, vm, doors)
        if (!today) { MoreLink("Kembali ke hari ini", Modifier.padding(start = 12.dp, top = 12.dp)) { picked = 0 }; return@Column }

        RecentPart(all, media, todayKey, vm, doors)
        WeekPart(all, logs, days, todayKey, opened, doors) { picked = it }
        CalendarPart(days, todayKey) { picked = it }
        MemoryPart(all, media, todayKey, setup, vm, doors)
        MoreLink("Privasi dan pilihan jurnal", Modifier.padding(start = 12.dp, top = 22.dp), onClick = doors.onPrivacy)
    }
}

/** Tinta di atas langit: gelap di langit terang, gading di langit malam. */
private val InkOnLight = Color(0xFF20261F)
private val InkOnDark = Color(0xFFF6F2E6)

/** Pemandangan dari tepi ke tepi, dengan hari dan sapaan di langitnya. */
@Composable
private fun Hero(mood: Int, hour: Int, dayKey: Int, today: Boolean, onDay: (Int) -> Unit, words: @Composable () -> Pair<String, String>) {
    val c = Nt.colors
    var sky by remember { mutableIntStateOf(0) }
    val light = if (sky == 0) !c.dark else Color(sky).luminance() > 0.34f
    val ink by animateColorAsState(if (light) InkOnLight else InkOnDark, androidx.compose.animation.core.tween(900), label = "tinta")
    Box(Modifier.fillMaxWidth()) {
        MoodScene(mood, hour, Modifier.matchParentSize().semantics { contentDescription = "Pemandangan suasana hati, " + (Moods.label(mood) ?: "belum dipilih").lowercase() }) { sky = it }
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Hari sebelumnya") { onDay(HabitMath.addDays(dayKey, -1)) }
                Text(
                    if (today) "Hari ini" else Fmt.relativeDay(HabitMath.startOfDayKey(dayKey)), fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.weight(1f).bounceClick(enabled = !today) { onDay(Int.MAX_VALUE) }.padding(vertical = 10.dp)
                )
                BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Hari berikutnya", enabled = !today) { onDay(HabitMath.addDays(dayKey, 1)) }
            }
            val (title, line) = words()
            Column(Modifier.padding(horizontal = Nt.space.page).padding(top = 12.dp)) {
                Text(title, style = Nt.text.page, fontSize = Nt.size.display, color = ink, modifier = (if (c.aurora) Modifier.fillMaxWidth(0.76f) else Modifier).semantics { heading() })
                Text(line, style = Nt.text.own.copy(fontWeight = FontWeight.Normal), fontSize = Nt.size.heading, color = ink.copy(alpha = 0.86f), modifier = Modifier.fillMaxWidth(0.76f).padding(top = 4.dp)) // Berhenti sebelum matahari.
            }
            // Di layar pendek pemandangannya mengalah, supaya pilihan suasana hati langsung terlihat.
            val tall = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
            Spacer(Modifier.height(if (tall < 480) 84.dp else if (tall < 640) 132.dp else 188.dp))
        }
    }
}

/** Jurnal terkunci: suasananya tetap ramah, isinya tidak terlihat sedikit pun. Menulis tetap bisa tanpa membuka. */
@Composable
private fun ClosedJournal(hour: Int, setup: JournalSettings, onWrite: () -> Unit, onUnlock: () -> Unit) {
    val c = Nt.colors
    Box(Modifier.fillMaxWidth().height(300.dp)) { MoodScene(0, if (setup.sceneHours) hour else 12, Modifier.matchParentSize()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Lock, null, tint = c.accent, modifier = Modifier.size(24.dp))
        Text("Jurnalmu terkunci", style = Nt.text.own, fontSize = Nt.size.title, color = c.label, modifier = Modifier.padding(top = 10.dp))
        Text("Buka dengan PIN atau sidik jari untuk melihat isinya.", fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp))
        NtFilledButton("Buka jurnal", compact = true, onClick = onUnlock)
        MoreLink("Tulis curhatan tanpa membuka", Modifier.padding(top = 6.dp), onClick = onWrite)
    }
}

/** Perubahan suasana hati dan curhatan di satu hari. */
@Composable
private fun DayPart(day: MoodDay?, written: List<JournalPage>, media: Map<Long, List<JournalMedia>>, today: Boolean, vm: JournalViewModel, doors: JournalDoors) {
    val c = Nt.colors
    val moods = day?.moments?.filter { it.mood in 1..5 }.orEmpty()
    if (moods.size > 1) {
        Row(Modifier.fillMaxWidth().padding(top = 22.dp).horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page), verticalAlignment = Alignment.CenterVertically) {
            moods.forEachIndexed { i, m ->
                if (i > 0) Box(Modifier.width(22.dp).height(1.4.dp).background(c.stem.copy(alpha = 0.5f)))
                var menu by remember(m.logId, m.pageId) { mutableStateOf(false) }
                val time = JournalTime.clock(m.at, m.offsetMin)
                Column(
                    Modifier.bounceClick { if (m.pageId != 0L) doors.onOpen(m.pageId) else menu = true }.semantics(mergeDescendants = true) { contentDescription = "$time, ${Moods.label(m.mood)}" }.padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    MoodFace(m.mood, size = 30.dp)
                    Text(time, style = Nt.text.number, fontSize = Nt.size.tiny, color = c.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
                    NtContextMenu(menu, { menu = false }, listOf(MenuAction("Hapus catatan suasana hati ini", Icons.Rounded.Delete, destructive = true) { vm.deleteLog(m.logId) }))
                }
            }
        }
    }
    if (written.isEmpty()) return
    PageHeader(if (today) "Curhatan hari ini" else "Curhatan", detail = if (written.size > 1) "${written.size}" else null)
    written.forEachIndexed { i, p -> DiaryRow(p, media[p.id].orEmpty(), vm, doors, up = i > 0, down = i < written.size - 1) }
}

private const val RECENT = 3

@Composable
private fun RecentPart(all: List<JournalPage>, media: Map<Long, List<JournalMedia>>, todayKey: Int, vm: JournalViewModel, doors: JournalDoors) {
    val past = remember(all, todayKey) { all.filter { it.dayKey < todayKey } }
    if (past.isEmpty()) return
    PageHeader("Sebelumnya", action = if (all.size > RECENT) "Semua curhatan" else "Riwayat") { doors.onShelf(0) }
    val shown = past.take(RECENT)
    shown.forEachIndexed { i, p -> DiaryRow(p, media[p.id].orEmpty(), vm, doors, up = i > 0, down = i < shown.size - 1, date = true) }
}

@Composable
private fun WeekPart(all: List<JournalPage>, logs: List<com.notara.app.data.MoodLog>, days: Map<Int, MoodDay>, todayKey: Int, opened: Set<Long>, doors: JournalDoors, onDay: (Int) -> Unit) {
    val insight = remember(all, logs, todayKey) { JournalStats.insight(all, logs, todayKey, MoodSpan.WEEK) }
    PageHeader("Sepekan ini", action = "Perjalanan emosi") { doors.onShelf(1) }
    WeekVine(days, todayKey, Modifier.padding(horizontal = 10.dp), onDay)
    val note = JournalStats.shieldNote(all, opened, todayKey, MoodSpan.WEEK)
    Text(listOfNotNull(insight.headline, note).joinToString(" "), fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 12.dp))
}

/** Kalender sebulan, terlipat sampai dibuka. */
@Composable
private fun CalendarPart(days: Map<Int, MoodDay>, todayKey: Int, onDay: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val now = monthIndex(todayKey)
    var shown by rememberSaveable { mutableIntStateOf(now) }
    PageHeader("Kalender suasana hati", action = if (open) "Tutup" else "Buka") { open = !open; shown = now }
    AnimatedVisibility(open, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            MonthBar(shown, now) { shown = it }
            MoodMonth(shown / 12, shown % 12, days, todayKey, onDay = onDay)
        }
    }
    if (!open) Text("Sebulan dalam warna. Ketuk satu tanggal untuk membacanya lagi.", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page))
}

/** Kenangan yang ditawarkan, lalu surat untuk diri sendiri. */
@Composable
private fun MemoryPart(all: List<JournalPage>, media: Map<Long, List<JournalMedia>>, todayKey: Int, setup: JournalSettings, vm: JournalViewModel, doors: JournalDoors) {
    val c = Nt.colors
    val found = remember(all, todayKey, setup) { JournalRecall.pick(all, todayKey, setup) }
    val letters by vm.letters.collectAsStateWithLifecycle()
    PageHeader(if (found.isEmpty()) "Surat untuk nanti" else "Kenangan")
    if (found.isNotEmpty()) {
        found.take(2).forEach { r -> RecallRow(r, media[r.page.id].orEmpty(), { vm.change(r.page.id) { it.copy(recall = false) } }) { doors.onOpen(r.page.id) } }
        Hairline(Modifier.padding(horizontal = Nt.space.page, vertical = 8.dp))
    }
    LetterLine(letters, todayKey, doors.onLetters)
}

@Composable
private fun RecallRow(r: Recall, media: List<JournalMedia>, onHide: () -> Unit, onOpen: () -> Unit) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val photo = media.firstOrNull { !it.voice }
    Row(Modifier.fillMaxWidth().rowClick(onLongClick = { menu = true }, onClick = onOpen).padding(horizontal = Nt.space.page, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.kind.label + ", " + Fmt.date(HabitMath.startOfDayKey(r.page.dayKey)), fontSize = Nt.size.footnote, color = c.secondaryLabel)
            // Hari yang tidak ringan atau tidak diberi suasana hati: isinya menunggu diketuk.
            if (r.shy) Text("Ada yang kamu tulis hari itu. Ketuk kalau ingin membacanya.", style = Nt.text.own.copy(fontWeight = FontWeight.Normal), fontSize = Nt.size.body, color = c.label, modifier = Modifier.padding(top = 3.dp))
            else {
                if (r.page.title.isNotBlank()) Text(r.page.title, style = Nt.text.own, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                Text(DiaryShelf.preview(r.page), style = Nt.text.own.copy(fontWeight = FontWeight.Normal, lineHeight = 1.4.em), fontSize = Nt.size.body, color = c.label, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (photo != null && !r.shy) AttachmentImage(photo.asPhoto(), 240, Modifier.padding(start = 14.dp).size(68.dp).clip(Nt.shape.small))
        NtContextMenu(menu, { menu = false }, listOf(MenuAction("Jangan munculkan lagi", Icons.Rounded.Delete, onClick = onHide)))
    }
}

@Composable
private fun LetterLine(letters: List<FutureLetter>, todayKey: Int, onClick: () -> Unit) {
    val c = Nt.colors
    val ready = letters.count { Letters.ready(it, todayKey) }
    val next = letters.filter { Letters.sealed(it, todayKey) }.minByOrNull { it.openDay }
    Row(Modifier.fillMaxWidth().rowClick(onClick = onClick).padding(horizontal = Nt.space.page, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.MailOutline, null, tint = if (ready > 0) c.accent else c.secondaryLabel, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(if (ready > 0) "Ada surat untukmu" else "Surat untuk diri sendiri", style = Nt.text.own, color = c.label)
            Text(
                when {
                    ready > 1 -> "$ready surat sudah boleh dibuka"
                    ready == 1 -> "Sudah boleh dibuka"
                    next != null -> "Yang terdekat dibuka " + Letters.until(next, todayKey)
                    else -> "Tulis sekarang, baca lagi suatu hari nanti"
                },
                fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 1.dp)
            )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(20.dp))
    }
}

/**
 * Satu curhatan di riwayat. Wajahnya duduk di sulur yang menyambung ke curhatan sebelum ([up]) dan sesudahnya ([down]).
 * Yang terkunci hanya menampilkan jamnya: judul, isi, foto, emosi, dan suasana hatinya disembunyikan.
 */
@Composable
internal fun DiaryRow(page: JournalPage, media: List<JournalMedia>, vm: JournalViewModel, doors: JournalDoors, up: Boolean, down: Boolean, date: Boolean = false) {
    val c = Nt.colors
    var menu by remember(page.id) { mutableStateOf(false) }
    val hidden = page.locked && page.id !in vm.unlocked
    val photos = remember(media) { media.filter { !it.voice } }
    val voices = remember(media) { media.filter { it.voice } }
    val stem = c.stem.copy(alpha = 0.55f)
    val time = JournalTime.clock(page.at, page.offsetMin)
    Row(
        Modifier.fillMaxWidth().rowClick(onLongClick = { menu = true }) { doors.onOpen(page.id) }
            .drawBehind {
                val x = 38.dp.toPx()
                val y = 28.dp.toPx()
                if (up) drawLine(stem, Offset(x, 0f), Offset(x, y - 17.dp.toPx()), 1.6.dp.toPx())
                if (down) drawLine(stem, Offset(x, y + 17.dp.toPx()), Offset(x, size.height), 1.6.dp.toPx())
            }
            .padding(start = Nt.space.page, end = Nt.space.page, top = 11.dp, bottom = 13.dp)
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
            if (hidden) Icon(Icons.Rounded.Lock, null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
            else if (page.mood in 1..5) MoodFace(page.mood, size = 32.dp)
            else Icon(Icons.Rounded.Edit, null, tint = c.stem, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val feelings = if (hidden) "" else feelingText(page.emotions, 2)
                Text(
                    (if (date) Fmt.capitalized(Fmt.mediumDate(HabitMath.startOfDayKey(page.dayKey))) + ", " else "") + time + if (feelings.isEmpty()) "" else "  ·  $feelings",
                    fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (page.favorite && !hidden) Icon(Icons.Rounded.Favorite, "Favorit", tint = c.pink, modifier = Modifier.padding(start = 6.dp).size(13.dp))
            }
            if (hidden) Text("Curhatan terkunci", style = Nt.text.own.copy(fontWeight = FontWeight.Normal), color = c.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
            else {
                if (page.title.isNotBlank()) Text(page.title, style = Nt.text.own, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                val text = remember(page.text, page.selfNote) { DiaryShelf.preview(page) }
                if (text.isNotEmpty()) Text(
                    text, style = Nt.text.own.copy(fontWeight = FontWeight.Normal, lineHeight = 1.42.em), fontSize = Nt.size.body, color = if (page.title.isBlank()) c.label else c.secondaryLabel,
                    maxLines = if (page.title.isBlank()) 3 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
                )
                val causes = remember(page.causes) { Keys.split(page.causes).take(3).joinToString(", ") { com.notara.app.data.Causes.label(it) } }
                if (causes.isNotEmpty() || voices.isNotEmpty()) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (voices.isNotEmpty()) {
                        Icon(Icons.Rounded.Mic, "Ada rekaman suara", tint = c.secondaryLabel, modifier = Modifier.size(15.dp))
                        Text(durationLabel(voices.sumOf { it.durationMs }), style = Nt.text.number, fontSize = Nt.size.caption, color = c.secondaryLabel, modifier = Modifier.padding(start = 3.dp, end = 10.dp))
                    }
                    if (causes.isNotEmpty()) Text(causes, fontSize = Nt.size.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (photos.isNotEmpty() && !hidden) Box(Modifier.padding(start = 14.dp).size(68.dp).clip(Nt.shape.small)) {
            AttachmentImage(photos.first().asPhoto(), 240, Modifier.matchParentSize())
            if (photos.size > 1) Text(
                "+${photos.size - 1}", fontSize = Nt.size.tiny, fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(Nt.shape.small).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Box { NtContextMenu(menu, { menu = false }, rowActions(page, hidden, vm, doors)) }
    }
}

private fun rowActions(page: JournalPage, hidden: Boolean, vm: JournalViewModel, doors: JournalDoors): List<MenuAction> = buildList {
    add(MenuAction(if (hidden) "Buka dengan PIN" else "Buka", if (hidden) Icons.Rounded.LockOpen else Icons.Rounded.Edit) { doors.onOpen(page.id) })
    if (!hidden) {
        add(MenuAction(if (page.favorite) "Hapus dari favorit" else "Jadikan favorit", if (page.favorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder) { vm.change(page.id) { it.copy(favorite = !it.favorite) } })
        if (page.locked) add(MenuAction("Lepas kunci", Icons.Rounded.LockOpen) { vm.change(page.id) { it.copy(locked = false) } })
        else add(MenuAction("Kunci", Icons.Rounded.Lock) { doors.onNeedLock { vm.change(page.id) { it.copy(locked = true) } } })
        add(MenuAction("Hapus", Icons.Rounded.Delete, destructive = true) { vm.trash(page.id) })
    }
}
