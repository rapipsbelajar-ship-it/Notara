package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.withTime
import java.util.Calendar
import kotlinx.coroutines.launch

private const val PAGE_BASE = 1200
private const val PAGE_COUNT = 2401
private const val HOUR_MS = 60 * 60_000L

/**
 * Tab "Kalender" (baru di v1.4), terinspirasi aplikasi Kalender iOS:
 * - Bulan: grid geser kiri/kanan dengan titik warna per hari + agenda hari terpilih.
 * - Minggu: strip minggu geser + garis waktu harian (ketuk jam kosong untuk
 *   membuat acara, garis merah = sekarang).
 * - Daftar: agenda 60 hari ke depan.
 * Pengingat biasa ikut tampil (abu-abu); acara dengan peringatan memakai
 * sistem notifikasi pengingat yang sama.
 */
@Composable
fun CalendarScreen(
    vm: CalendarViewModel,
    bottomPadding: Dp,
    createRequest: Int,
    onCreateHandled: () -> Unit,
    onOpenReminders: () -> Unit,
    // v1.8: pencarian global
    onSearch: () -> Unit = {},
    openRequest: Event? = null,
    onOpenHandled: () -> Unit = {},
    // v2.3: tab Jadwal (Pengingat · Kalender) memakai judul berupa pilihan.
    titleTabs: com.notara.app.ui.kit.TitleTabs? = null
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val events by vm.events.collectAsStateWithLifecycle()
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val selectedDay by vm.selectedDay.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val hourPx = with(LocalDensity.current) { HourHeight.toPx() }
    val scope = rememberCoroutineScope()

    var draft by remember { mutableStateOf<Event?>(null) }
    var pendingDelete by remember { mutableStateOf<Event?>(null) }

    // v1.9: agenda 60 hari (mode Daftar) dihitung sekali per perubahan data,
    // bukan di setiap frame saat judul besar mengecil.
    val listFrom = CalendarMath.startOfDay(System.currentTimeMillis())
    val listAgenda = remember(events, reminders, listFrom, mode) {
        if (mode != 2) sortedMapOf<Long, List<AgendaItem>>() else
            CalendarViewModel.agenda(events, reminders, listFrom, CalendarMath.addDays(listFrom, 60))
                .groupBy { CalendarMath.startOfDay(maxOf(it.start, listFrom)) }
                .toSortedMap()
    }

    LaunchedEffect(createRequest) {
        if (createRequest > 0) {
            draft = newEventFor(selectedDay)
            onCreateHandled()
        }
    }
    LaunchedEffect(openRequest) {
        if (openRequest != null) {
            draft = openRequest
            onOpenHandled()
        }
    }

    // Halaman pager dihitung relatif ke bulan/minggu saat layar dibuka.
    val baseMonth = remember { monthIndex(System.currentTimeMillis()) }
    val baseWeek = remember { CalendarMath.weekDays(System.currentTimeMillis()).first() }
    val monthPager = rememberPagerState(initialPage = PAGE_BASE + monthIndex(selectedDay) - baseMonth) { PAGE_COUNT }
    val weekPager = rememberPagerState(initialPage = PAGE_BASE + weeksBetween(baseWeek, selectedDay)) { PAGE_COUNT }

    // Pilihan hari berubah (mis. tombol "Hari ini") -> pager ikut.
    // Pager yang sedang tampil dianimasikan; yang tersembunyi cukup dipindah
    // tanpa animasi (pager yang tidak sedang di-layout tidak bisa beranimasi).
    LaunchedEffect(selectedDay, mode) {
        val m = PAGE_BASE + monthIndex(selectedDay) - baseMonth
        val w = PAGE_BASE + weeksBetween(baseWeek, selectedDay)
        if (mode == 0) {
            if (weekPager.currentPage != w) weekPager.requestScrollToPage(w)
            if (monthPager.currentPage != m) monthPager.animateScrollToPage(m)
        } else {
            if (monthPager.currentPage != m) monthPager.requestScrollToPage(m)
            if (mode == 1 && weekPager.currentPage != w) weekPager.animateScrollToPage(w)
            else if (weekPager.currentPage != w) weekPager.requestScrollToPage(w)
        }
    }
    // Pager digeser -> pilih hari di bulan/minggu itu.
    LaunchedEffect(monthPager.settledPage) {
        val m = baseMonth + monthPager.settledPage - PAGE_BASE
        if (mode == 0 && monthIndex(selectedDay) != m) {
            haptics.tick()
            val today = System.currentTimeMillis()
            vm.select(if (monthIndex(today) == m) today else CalendarMath.startOfMonth(m / 12, m % 12))
        }
    }
    LaunchedEffect(weekPager.settledPage) {
        val weekStart = CalendarMath.addDays(baseWeek, (weekPager.settledPage - PAGE_BASE) * 7)
        if (mode == 1 && CalendarMath.weekDays(selectedDay).first() != weekStart) {
            haptics.tick()
            val dayOfWeek = CalendarMath.weekDays(selectedDay).indexOfFirst { Fmt.isSameDay(it, selectedDay) }.coerceAtLeast(0)
            vm.select(CalendarMath.addDays(weekStart, dayOfWeek))
        }
    }
    // Mode minggu: gulir ke jam yang relevan.
    LaunchedEffect(mode) {
        if (mode == 1) {
            val hour = if (Fmt.isToday(selectedDay)) (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) - 1).coerceAtLeast(0) else 7
            // Item 0 = judul besar, 1 = segmen, 2 = nama bulan, 3 = strip minggu, 4 = sepanjang hari, 5 = garis waktu.
            listState.scrollToItem(5, (hour * hourPx).toInt())
        }
    }

    val dayAgenda = remember(events, reminders, selectedDay) {
        CalendarViewModel.agenda(events, reminders, selectedDay, CalendarMath.addDays(selectedDay, 1))
    }

    LargeTitleScreen(
        title = "Kalender",
        titleTabs = titleTabs,
        listState = listState,
        bottomPadding = bottomPadding + 24.dp,
        trailingSpace = if (rememberPlusHidden()) 104.dp else 60.dp,
        trailing = {
            BarIconButton(Icons.Rounded.Search, "Cari di semua data", onClick = onSearch)
            if (rememberPlusHidden()) BarIconButton(Icons.Rounded.Add, "Acara baru") { draft = newEventFor(selectedDay) }
        }
    ) {
        item(key = "mode") {
            NtSegmented(
                options = listOf("Bulan", "Minggu", "Daftar"),
                selected = mode,
                onSelect = { vm.mode.value = it },
                modifier = Modifier.padding(horizontal = Nt.space.sheet).padding(top = 8.dp)
            )
        }
        if (mode != 2) item(key = "month-head") {
            val shown = if (mode == 0) baseMonth + monthPager.currentPage - PAGE_BASE else monthIndex(selectedDay)
            CalendarHead(
                month = CalendarMath.startOfMonth(shown / 12, shown % 12), away = !Fmt.isToday(selectedDay), onToday = { haptics.tap(); vm.select(System.currentTimeMillis()) },
                onShift = { by ->
                    val pager = if (mode == 0) monthPager else weekPager
                    scope.launch { pager.animateScrollToPage(pager.currentPage + by) }
                }
            )
        }

        when (mode) {
            0 -> {
                item(key = "month-grid") {
                    Column(Modifier.padding(horizontal = 8.dp)) {
                        WeekdayHeader()
                        HorizontalPager(state = monthPager) { page ->
                            val m = baseMonth + page - PAGE_BASE
                            MonthGrid(
                                year = m / 12,
                                month = m % 12,
                                events = events,
                                reminders = reminders,
                                selectedDay = selectedDay,
                                onSelect = { day -> haptics.tick(); vm.select(day) },
                                onDoubleTap = { day -> vm.select(day); draft = newEventFor(day) }
                            )
                        }
                    }
                }
                agendaSection(
                    key = "day",
                    title = Fmt.capitalized(Fmt.fullDate(selectedDay)),
                    items = dayAgenda,
                    onOpen = { item -> item.event?.let { draft = it } ?: onOpenReminders() },
                    onDuplicate = { e -> draft = e.copy(id = 0, reminderId = null, createdAt = System.currentTimeMillis()) },
                    onDelete = { pendingDelete = it },
                    onAdd = { draft = newEventFor(selectedDay) }
                )
            }

            1 -> {
                item(key = "week-strip") {
                    Column(Modifier.padding(horizontal = 8.dp)) {
                        HorizontalPager(state = weekPager) { page ->
                            val weekStart = CalendarMath.addDays(baseWeek, (page - PAGE_BASE) * 7)
                            WeekStrip(
                                weekStart = weekStart,
                                events = events,
                                reminders = reminders,
                                selectedDay = selectedDay,
                                onSelect = { day -> haptics.tick(); vm.select(day) }
                            )
                        }
                        Text(
                            Fmt.capitalized(Fmt.fullDate(selectedDay)), style = Nt.text.own, color = c.label,
                            modifier = Modifier.padding(horizontal = 12.dp).padding(top = 14.dp, bottom = 10.dp)
                        )
                    }
                }
                item(key = "all-day") {
                    val allDay = dayAgenda.filter { it.allDay }
                    if (allDay.isNotEmpty()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            allDay.forEach { item ->
                                AllDayChip(item) { item.event?.let { draft = it } ?: onOpenReminders() }
                            }
                        }
                    } else {
                        Spacer(Modifier.height(1.dp))
                    }
                }
                item(key = "timeline") {
                    DayTimeline(
                        day = selectedDay,
                        items = dayAgenda.filterNot { it.allDay },
                        onCreateAt = { start ->
                            haptics.press()
                            draft = Event(title = "", startAt = start, endAt = start + HOUR_MS, alertMinutes = 15)
                        },
                        onOpen = { item -> item.event?.let { draft = it } ?: onOpenReminders() }
                    )
                }
            }

            else -> {
                val from = listFrom
                val upcoming = listAgenda
                if (upcoming.isEmpty()) {
                    item(key = "list-empty") {
                        EmptyState(
                            "Dua bulan ke depan lowong", "Acara dan pengingat akan berurutan di sini.",
                            action = "Buat acara", onAction = { draft = newEventFor(selectedDay) }
                        )
                    }
                }
                upcoming.forEach { (day, items) ->
                    agendaSection(
                        key = "l$day",
                        title = listDayTitle(day),
                        items = items,
                        onOpen = { item -> item.event?.let { draft = it } ?: onOpenReminders() },
                        onDuplicate = { e -> draft = e.copy(id = 0, reminderId = null, createdAt = System.currentTimeMillis()) },
                        onDelete = { pendingDelete = it },
                        onAdd = null
                    )
                }
            }
        }
    }

    draft?.let { e ->
        androidx.compose.runtime.key(e.id, e.startAt.takeIf { e.id == 0L }) {
        EventEditorSheet(
            initial = e,
            onDismiss = { draft = null },
            onSave = { saved ->
                vm.save(saved)
                haptics.success()
                vm.select(saved.startAt)
                draft = null
            },
            onDelete = { toDelete ->
                draft = null
                pendingDelete = toDelete
            }
        )
        }
    }

    pendingDelete?.let { e ->
        NtAlert(
            title = "Hapus acara?",
            message = if (e.repeatType != RepeatType.NONE)
                "\"${e.title.ifBlank { "Acara" }}\" berulang. Semua kemunculannya dan peringatannya akan dihapus."
            else "\"${e.title.ifBlank { "Acara" }}\" dan peringatannya akan dihapus.",
            confirmText = "Hapus acara",
            destructive = true,
            onConfirm = { vm.delete(e) },
            onDismiss = { pendingDelete = null }
        )
    }
}

// ------------------------------------------------------------ Util

private fun monthIndex(millis: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
}

private fun weeksBetween(weekStart: Long, day: Long): Int {
    val target = CalendarMath.weekDays(day).first()
    val days = Math.round((target - weekStart).toDouble() / CalendarMath.DAY_MS).toInt()
    return Math.floorDiv(days, 7)
}

/** Acara baru: hari ini = jam bulat berikutnya, hari lain = 09.00. */
private fun newEventFor(day: Long): Event {
    val now = System.currentTimeMillis()
    val start = if (Fmt.isSameDay(day, now)) {
        val next = (now / HOUR_MS + 1) * HOUR_MS
        next
    } else withTime(day, 9, 0)
    return Event(title = "", startAt = start, endAt = start + HOUR_MS, alertMinutes = 15)
}

/** Nama bulan, tombol kembali ke hari ini (hanya saat sedang di tanggal lain), dan panah. */
@Composable
private fun CalendarHead(month: Long, away: Boolean, onToday: () -> Unit, onShift: (Int) -> Unit) {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().padding(start = Nt.space.page, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(month, Modifier.weight(1f), transitionSpec = { fadeIn(Nt.motion.quick()) togetherWith fadeOut(Nt.motion.quick()) }, label = "monthTitle") { m ->
            Text(Fmt.capitalized(Fmt.monthYear(m)), style = Nt.text.own, fontSize = Nt.size.title, color = c.label, maxLines = 1)
        }
        if (away) BarTextButton("Hari ini", onClick = onToday)
        BarIconButton(Icons.Rounded.ChevronLeft, "Sebelumnya", tint = c.secondaryLabel) { onShift(-1) }
        BarIconButton(Icons.Rounded.ChevronRight, "Berikutnya", tint = c.secondaryLabel) { onShift(1) }
    }
}
