package com.notara.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.imePadding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Causes
import com.notara.app.data.DiaryFilter
import com.notara.app.data.DiaryShelf
import com.notara.app.data.Feelings
import com.notara.app.data.HabitMath
import com.notara.app.data.JournalMedia
import com.notara.app.data.JournalPage
import com.notara.app.data.JournalStats
import com.notara.app.data.JournalTime
import com.notara.app.data.MoodDay
import com.notara.app.data.MoodSpan
import com.notara.app.data.Moods
import com.notara.app.data.NotaraRepository
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSearchField
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val FilterSaver = listSaver<DiaryFilter, Any>(
    { listOf(it.query, it.mood, it.word, it.favorite, it.from, it.to) }, { DiaryFilter(it[0] as String, it[1] as Int, it[2] as String, it[3] as Boolean, it[4] as Int, it[5] as Int) }
)

/** v3.1: semua curhatan (riwayat dan kalender) dan perjalanan emosi, di satu halaman dengan dua bagian. */
@Composable
fun JournalShelf(vm: JournalViewModel, bottomPadding: Dp, doors: JournalDoors, onBack: () -> Unit) {
    val pages by vm.pages.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val media by vm.media.collectAsStateWithLifecycle()
    val trash by vm.trash.collectAsStateWithLifecycle()
    var todayKey by remember { mutableIntStateOf(com.notara.app.data.CalendarMath.dayKey(System.currentTimeMillis())) }
    OnNewDay { todayKey = com.notara.app.data.CalendarMath.dayKey(System.currentTimeMillis()) }
    val opened = vm.unlocked
    val all = remember(pages, opened) { JournalStats.shielded(pages.orEmpty(), opened) }
    val days = remember(all, logs) { JournalStats.days(all, logs) }
    var filter by rememberSaveable(stateSaver = FilterSaver) { mutableStateOf(DiaryFilter()) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var month by rememberSaveable { mutableIntStateOf(monthIndex(todayKey)) }
    var picked by rememberSaveable { mutableIntStateOf(todayKey) }
    var span by rememberSaveable { mutableStateOf(MoodSpan.WEEK) }
    var bin by rememberSaveable { mutableStateOf(false) }
    val found = remember(all, filter) { DiaryShelf.filter(all, filter) }
    val insight by produceState<JournalStats.Insight?>(null, all, logs, span, todayKey) { value = withContext(Dispatchers.Default) { JournalStats.insight(all, logs, todayKey, span) } }
    BackHandler { if (filter.active && vm.shelf == 0) filter = DiaryFilter() else onBack() }

    LargeTitleScreen(
        title = if (vm.shelf == 0) "Curhatan" else "Perjalanan emosi", modifier = Modifier.imePadding(), bottomPadding = bottomPadding,
        leading = { BackButton("Kembali ke Jurnal", onBack) },
        trailing = {
            if (vm.shelf == 0) BarIconButton(if (calendar) Icons.Rounded.ViewAgenda else Icons.Rounded.CalendarMonth, if (calendar) "Tampilkan sebagai linimasa" else "Tampilkan sebagai kalender") { calendar = !calendar }
        }
    ) {
        item(key = "tabs") { NtSegmented(listOf("Riwayat", "Perjalanan"), vm.shelf, { vm.shelf = it }, Modifier.padding(horizontal = Nt.space.sheet, vertical = 6.dp)) }
        if (vm.shelf == 1) { item(key = "insight") { insight?.let { JourneyPage(it, days, todayKey, JournalStats.shieldNote(all, opened, todayKey, span), span, { s -> span = s }) { d -> calendar = true; picked = d; month = monthIndex(d); vm.shelf = 0 } } }; return@LargeTitleScreen }
        if (pages == null) return@LargeTitleScreen
        if (all.isEmpty() && !calendar) {
            item(key = "empty") { EmptyState("Belum ada curhatan", "Yang kamu tulis di Jurnal akan berkumpul di sini, lengkap dengan fotonya.", action = "Tulis curhatan") { doors.onWrite(todayKey, 0, "") } }
            binLink(trash.size) { bin = true }
            return@LargeTitleScreen
        }
        if (calendar) {
            item(key = "month") {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    MonthBar(month, monthIndex(todayKey)) { month = it }
                    MoodMonth(month / 12, month % 12, days, todayKey, picked) { picked = it }
                }
            }
            val here = all.filter { it.dayKey == picked }.sortedBy { it.at }
            item(key = "picked") {
                PageHeader(Fmt.capitalized(Fmt.mediumDate(HabitMath.startOfDayKey(picked))), action = "Tulis") { doors.onWrite(picked, 0, "") }
                val text = JournalStats.today(days[picked])
                if (here.isEmpty()) Text(text ?: "Tidak ada catatan di hari ini.", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page))
            }
            entries(here, media, vm, doors, group = false)
        } else {
            item(key = "search") { NtSearchField(filter.query, { filter = filter.copy(query = it) }, Modifier.padding(top = 6.dp), placeholder = "Cari di curhatan") }
            item(key = "filter") { FilterRow(filter, remember(all) { DiaryShelf.usedWords(all) }, todayKey) { filter = it } }
            if (found.isEmpty()) item(key = "none") { EmptyState("Tidak ketemu", "Coba kata lain atau longgarkan saringannya. Curhatan terkunci tidak ikut dicari.", action = "Hapus saringan") { filter = DiaryFilter() } }
            else entries(found, media, vm, doors, group = true)
        }
        binLink(trash.size) { bin = true }
    }
    if (bin) DiaryBin(trash, vm) { bin = false }
}

private fun LazyListScope.binLink(count: Int, onOpen: () -> Unit) {
    if (count > 0) item(key = "bin") { MoreLink("Baru dihapus ($count)", Modifier.padding(start = 12.dp, top = 18.dp), onClick = onOpen) }
}

/** Curhatan berurutan, terbaru dulu, dipisah per hari di dalam bulannya. */
private fun LazyListScope.entries(list: List<JournalPage>, media: Map<Long, List<JournalMedia>>, vm: JournalViewModel, doors: JournalDoors, group: Boolean) {
    list.forEachIndexed { i, p ->
        val before = list.getOrNull(i - 1)
        val after = list.getOrNull(i + 1)
        val newMonth = group && (before == null || before.dayKey / 100 != p.dayKey / 100)
        val newDay = group && (before == null || before.dayKey != p.dayKey)
        item(key = "p${p.id}", contentType = "page") {
            Column(Modifier.animateItem()) {
                if (newMonth) Text(
                    Fmt.capitalized(Fmt.monthYear(HabitMath.startOfDayKey(p.dayKey))), style = Nt.text.own, color = Nt.colors.label,
                    modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 24.dp, bottom = 4.dp).semantics { heading() }
                )
                if (newDay) Text(
                    Fmt.capitalized(HabitMath.startOfDayKey(p.dayKey).let { if (Fmt.isToday(it) || Fmt.isYesterday(it)) Fmt.relativeDay(it) else Fmt.weekdayLong(it) + ", " + Fmt.dayMonthLong(it) }), fontSize = Nt.size.small,
                    fontWeight = FontWeight.SemiBold, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 12.dp, bottom = 2.dp)
                )
                DiaryRow(p, media[p.id].orEmpty(), vm, doors, up = !newDay && before != null, down = after != null && (!group || after.dayKey == p.dayKey))
            }
        }
    }
}

/** Saringan sebaris: favorit, suasana hati, kategori, dan waktu. */
@Composable
private fun FilterRow(f: DiaryFilter, words: List<String>, todayKey: Int, onChange: (DiaryFilter) -> Unit) {
    var menu by remember { mutableIntStateOf(0) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet, vertical = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        if (f.narrowed) WordChip("Hapus saringan", false, icon = Icons.Rounded.Close) { onChange(DiaryFilter(query = f.query)) }
        WordChip("Favorit", f.favorite) { onChange(f.copy(favorite = !f.favorite)) }
        Box {
            WordChip(Moods.label(f.mood) ?: "Suasana hati", f.mood != 0, wash = if (f.mood != 0) moodWash(Nt.colors, f.mood.toFloat()) else Nt.colors.accentWash) { menu = 1 }
            NtContextMenu(menu == 1, { menu = 0 }, listOf(MenuAction("Semua suasana hati") { onChange(f.copy(mood = 0)) }) + Moods.Labels.mapIndexed { i, l -> MenuAction(l) { onChange(f.copy(mood = i + 1)) } })
        }
        if (words.isNotEmpty() || f.word.isNotEmpty()) Box {
            WordChip(if (f.word.isEmpty()) "Kategori" else DiaryShelf.label(f.word), f.word.isNotEmpty()) { menu = 2 }
            NtContextMenu(menu == 2, { menu = 0 }, listOf(MenuAction("Semua kategori") { onChange(f.copy(word = "")) }) + words.take(14).map { w -> MenuAction(DiaryShelf.label(w)) { onChange(f.copy(word = w)) } })
        }
        Box {
            WordChip(if (f.from == 0) "Kapan saja" else rangeLabel(f, todayKey), f.from != 0) { menu = 3 }
            fun last(label: String, days: Int) = MenuAction(label) { onChange(f.copy(from = HabitMath.addDays(todayKey, -(days - 1)), to = todayKey)) }
            NtContextMenu(menu == 3, { menu = 0 }, listOf(MenuAction("Kapan saja") { onChange(f.copy(from = 0, to = 0)) }, last("7 hari terakhir", 7), last("30 hari terakhir", 30), last("Setahun terakhir", 365), MenuAction("Pilih tanggal") { menu = 4 }))
        }
    }
    if (menu == 4) RangeSheet(f, todayKey, { menu = 0 }) { a, b -> menu = 0; onChange(f.copy(from = a, to = b)) }
}

private fun rangeLabel(f: DiaryFilter, todayKey: Int): String {
    val a = HabitMath.startOfDayKey(f.from)
    if (f.from == f.to) return Fmt.dayMonth(a)
    return Fmt.dayMonth(a) + " sampai " + if (f.to == todayKey) "hari ini" else Fmt.dayMonth(HabitMath.startOfDayKey(f.to))
}

@Composable
private fun RangeSheet(f: DiaryFilter, todayKey: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    val today = HabitMath.startOfDayKey(todayKey)
    var from by rememberSaveable { mutableLongStateOf(if (f.from == 0) HabitMath.startOfDayKey(HabitMath.addDays(todayKey, -6)) else HabitMath.startOfDayKey(f.from)) }
    var to by rememberSaveable { mutableLongStateOf(if (f.to == 0) today else HabitMath.startOfDayKey(f.to)) }
    fun key(at: Long) = com.notara.app.data.CalendarMath.dayKey(at)
    NtSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader("Pilih tanggal", confirmText = "Tampilkan", onCancel = onDismiss, onConfirm = { onPick(minOf(key(from), key(to)), maxOf(key(from), key(to))) })
            NtSection {
                DateTimeRows("Dari", from, { from = it }, showTime = false, icon = null)
                SectionDivider()
                DateTimeRows("Sampai", to, { to = it }, showTime = false, icon = null)
            }
        }
    }
}

/** Curhatan yang baru dihapus: kembalikan, atau hapus untuk selamanya. */
@Composable
internal fun DiaryBin(trash: List<JournalPage>, vm: JournalViewModel, onDismiss: () -> Unit) {
    var purge by remember { mutableLongStateOf(0L) }
    var empty by remember { mutableStateOf(false) }
    NtSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetTitle("Baru dihapus", "Hilang sendiri setelah ${NotaraRepository.TRASH_DAYS} hari. Ketuk untuk mengembalikannya ke riwayat.")
            if (trash.isEmpty()) Text("Kosong.", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 18.dp))
            else NtSection {
                trash.forEachIndexed { i, p ->
                    if (i > 0) SectionDivider()
                    NtRow(
                        if (p.locked) "Curhatan terkunci" else DiaryShelf.headline(p).ifBlank { Moods.label(p.mood) ?: "Tanpa tulisan" },
                        subtitle = Fmt.capitalized(Fmt.mediumDate(HabitMath.startOfDayKey(p.dayKey))) + ", " + JournalTime.clock(p.at, p.offsetMin),
                        trailing = { BarIconButton(Icons.Rounded.DeleteForever, "Hapus permanen", tint = Nt.colors.red) { purge = p.id } }
                    ) { vm.restore(p.id) }
                }
            }
            if (trash.size > 1) MoreLink("Hapus semuanya sekarang", Modifier.padding(start = 12.dp, top = 8.dp)) { empty = true }
        }
    }
    if (purge != 0L) NtAlert("Hapus untuk selamanya?", "Curhatan ini, foto, dan rekamannya tidak bisa dikembalikan lagi.", "Hapus permanen", destructive = true, onConfirm = { vm.purge(purge) }, onDismiss = { purge = 0L })
    if (empty) NtAlert(
        "Hapus ${trash.size} curhatan untuk selamanya?", "Foto dan rekamannya ikut terhapus dan tidak bisa dikembalikan.", "Hapus permanen", destructive = true, onConfirm = { trash.forEach { vm.purge(it.id) } }, onDismiss = { empty = false }
    )
}

// ------------------------------------------------------------ perjalanan emosi

/**
 * Pola dari yang dicatat. Sebelum datanya cukup, yang tampil hanya berapa hari yang sudah diisi; tidak ada nilai, tidak
 * ada kesimpulan, dan hari kosong tidak dihitung sebagai apa pun.
 */
@Composable
private fun JourneyPage(i: JournalStats.Insight, days: Map<Int, MoodDay>, todayKey: Int, note: String?, span: MoodSpan, onSpan: (MoodSpan) -> Unit, onDay: (Int) -> Unit) {
    val c = Nt.colors
    var month by rememberSaveable { mutableIntStateOf(monthIndex(todayKey)) }
    val side = Modifier.padding(horizontal = Nt.space.page)
    Column {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet, vertical = 8.dp), Arrangement.spacedBy(7.dp)) {
            MoodSpan.entries.forEach { s -> WordChip(s.label, s == span) { onSpan(s) } }
        }
        Text(i.headline, style = Nt.text.own.copy(fontWeight = FontWeight.Normal), fontSize = Nt.size.heading, color = c.label, modifier = side.padding(top = 8.dp, bottom = 6.dp))
        if (!i.enough) Text(
            if (i.filled == 0) "Pilih satu wajah di halaman Jurnal, dan harinya akan muncul di sini." else "Grafik dan polanya tampil setelah ada ${i.span.least} hari, supaya tidak menyimpulkan terlalu cepat.",
            fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = side.padding(bottom = 4.dp)
        )
        if (i.span == MoodSpan.WEEK) { Spacer(Modifier.height(10.dp)); WeekVine(days, todayKey, Modifier.padding(horizontal = 10.dp), onDay) }
        else if (i.enough) MoodChart(i.points, i.span, side.padding(top = 14.dp))
        note?.let { Text(it, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = side.padding(top = 10.dp)) }
        i.compare?.let { Text(it, fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = side.padding(top = 14.dp)) }

        PageHeader("Kalender")
        Column(Modifier.padding(horizontal = 12.dp)) {
            MonthBar(month, monthIndex(todayKey)) { month = it }
            MoodMonth(month / 12, month % 12, days, todayKey, onDay = onDay)
        }
        if (i.enough) { PageHeader("Suasana hati", detail = i.span.label); MoodShares(i.moods, side) }
        if (i.enough && i.emotions.isNotEmpty()) { PageHeader("Emosi yang kamu pilih"); WordShares(i.emotions, { Feelings.label(it) ?: it }, side) }
        if (i.enough && i.causes.isNotEmpty()) {
            PageHeader("Yang sering kamu kaitkan")
            WordShares(i.causes, Causes::label, side)
            Text("Hanya jumlahnya. Ini bukan penyebab suasana hatimu.", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = side.padding(top = 10.dp))
        }
        if (i.pages > 0) {
            PageHeader("Menulis")
            Text(if (i.pages == 1) "1 curhatan ${i.span.words}." else "${i.pages} curhatan di ${i.writingDays} hari " + (if (i.span == MoodSpan.WEEK) "" else "dalam ") + i.span.words + ".", fontSize = Nt.size.body, color = c.label, modifier = side)
        }
        if (i.good.isNotEmpty()) {
            PageHeader("Hari yang ingin diingat")
            Text("Hari yang kamu catat baik, atau yang curhatannya kamu favoritkan.", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = side.padding(bottom = 10.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page), Arrangement.spacedBy(7.dp)) {
                i.good.take(12).forEach { d -> WordChip(Fmt.dayMonth(HabitMath.startOfDayKey(d)), true, wash = moodWash(c, (days[d]?.average ?: 5f).coerceAtLeast(4f))) { onDay(d) } }
            }
        }
    }
}
