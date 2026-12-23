package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.ColorDotChoice
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.WeekdayInitials
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.groupedCell
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.withTime
import kotlinx.coroutines.launch
import java.util.Calendar

private const val PAGE_BASE = 1200
private const val PAGE_COUNT = 2401
private const val HOUR_MS = 60 * 60_000L
private val HourHeight = 56.dp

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
            // Item 0 = judul besar, 1 = segmen, 2 = strip minggu, 3 = sepanjang hari, 4 = garis waktu.
            listState.scrollToItem(4, (hour * hourPx).toInt())
        }
    }

    val dayAgenda = remember(events, reminders, selectedDay) {
        CalendarViewModel.agenda(events, reminders, selectedDay, CalendarMath.addDays(selectedDay, 1))
    }

    LargeTitleScreen(
        title = "Kalender",
        plant = SectionPlant.SCHEDULE,
        titleTabs = titleTabs,
        subtitle = Fmt.capitalized(Fmt.fullDate(selectedDay)),
        listState = listState,
        bottomPadding = bottomPadding + 32.dp,
        leading = {
            BarTextButton("Hari ini") {
                haptics.tap()
                vm.select(System.currentTimeMillis())
            }
        },
        trailing = {
            BarIconButton(Icons.Filled.Search, "Cari di semua data", onClick = onSearch)
            BarIconButton(Icons.Filled.Add, "Acara baru") { draft = newEventFor(selectedDay) }
        }
    ) {
        item(key = "mode") {
            NtSegmented(
                options = listOf("Bulan", "Minggu", "Daftar"),
                selected = mode,
                onSelect = { vm.mode.value = it },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        when (mode) {
            0 -> {
                item(key = "month-head") {
                    val shown = baseMonth + monthPager.currentPage - PAGE_BASE
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedContent(
                            targetState = shown,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "monthTitle",
                            modifier = Modifier.weight(1f)
                        ) { m ->
                            Text(
                                Fmt.capitalized(Fmt.monthYear(CalendarMath.startOfMonth(m / 12, m % 12))),
                                fontSize = Nt.size.title,
                                fontWeight = FontWeight.Bold,
                                color = c.red
                            )
                        }
                        BarIconButton(Icons.Filled.ChevronLeft, "Bulan sebelumnya", tint = c.red) {
                            scope.launch { monthPager.animateScrollToPage(monthPager.currentPage - 1) }
                        }
                        BarIconButton(Icons.Filled.ChevronRight, "Bulan berikutnya", tint = c.red) {
                            scope.launch { monthPager.animateScrollToPage(monthPager.currentPage + 1) }
                        }
                    }
                }
                item(key = "month-grid") {
                    Column(Modifier.padding(horizontal = 8.dp)) {
                        WeekdayHeader()
                        HorizontalPager(state = monthPager, beyondViewportPageCount = 1) { page ->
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
                        HorizontalPager(state = weekPager, beyondViewportPageCount = 1) { page ->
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
                            Fmt.capitalized(Fmt.fullDate(selectedDay)),
                            fontSize = Nt.size.callout,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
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
                            "Kosong 60 hari ke depan",
                            "Ketuk + untuk menjadwalkan acara. Pengingat juga tampil di sini."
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
            confirmText = "Hapus Acara",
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

private fun listDayTitle(day: Long): String {
    val prefix = when {
        Fmt.isToday(day) -> "Hari ini · "
        Fmt.isTomorrow(day) -> "Besok · "
        else -> ""
    }
    return prefix + Fmt.capitalized(Fmt.fullDate(day))
}

private fun timeRange(item: AgendaItem): String = when {
    item.allDay -> "Sepanjang hari"
    item.reminder != null -> Fmt.time(item.start)
    item.end != null && item.end > item.start -> "${Fmt.time(item.start)} – ${Fmt.time(item.end)}"
    else -> Fmt.time(item.start)
}

@Composable
private fun agendaColor(item: AgendaItem): Color =
    if (item.colorIndex < 0) Nt.colors.gray else eventColor(item.colorIndex)

// ------------------------------------------------------------ Bulan

@Composable
private fun WeekdayHeader() {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        WeekdayInitials.forEachIndexed { i, label ->
            Text(
                label,
                fontSize = Nt.size.caption,
                fontWeight = FontWeight.SemiBold,
                color = if (i >= 5) c.secondaryLabel else c.label,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MonthGrid(
    year: Int,
    month: Int,
    events: List<Event>,
    reminders: List<Reminder>,
    selectedDay: Long,
    onSelect: (Long) -> Unit,
    onDoubleTap: (Long) -> Unit
) {
    val days = remember(year, month) { CalendarMath.monthGridDays(year, month) }
    val dots = remember(events, reminders, days) {
        CalendarViewModel.agenda(events, reminders, days.first(), CalendarMath.addDays(days.last(), 1))
            .groupBy { CalendarMath.dayKey(it.start) }
            .mapValues { (_, list) -> list.map { it.colorIndex }.distinct().take(3) }
    }
    val selectedKey = CalendarMath.dayKey(selectedDay)
    val todayKey = CalendarMath.dayKey(System.currentTimeMillis())
    Column {
        days.chunked(7).forEach { week ->
            Hairline(Modifier.padding(horizontal = 4.dp))
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    val cal = Calendar.getInstance().apply { timeInMillis = day }
                    val key = CalendarMath.dayKey(day)
                    DayCell(
                        number = cal.get(Calendar.DAY_OF_MONTH),
                        inMonth = cal.get(Calendar.MONTH) == month,
                        selected = key == selectedKey,
                        today = key == todayKey,
                        dots = dots[key].orEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = { onSelect(day) },
                        onDoubleClick = { onDoubleTap(day) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    number: Int,
    inMonth: Boolean,
    selected: Boolean,
    today: Boolean,
    dots: List<Int>,
    modifier: Modifier,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit
) {
    val c = Nt.colors
    val scale by animateFloatAsState(if (selected) 1f else 0.6f, label = "daySel")
    Column(
        modifier
            .height(52.dp)
            .pointerTaps(onClick, onDoubleClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                Box(
                    Modifier
                        .size(34.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .clip(CircleShape)
                        .background(if (today) c.red else c.label)
                )
            }
            Text(
                number.toString(),
                fontSize = Nt.size.heading,
                fontWeight = if (today || selected) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    selected -> if (today) Nt.colors.onTint else c.groupedBackground
                    today -> c.red
                    !inMonth -> c.tertiaryLabel
                    else -> c.label
                }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 3.dp)) {
            dots.forEach { idx ->
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (idx < 0) c.gray else eventColor(idx))
                )
            }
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

// ------------------------------------------------------------ Agenda

private fun androidx.compose.foundation.lazy.LazyListScope.agendaSection(
    key: String,
    title: String,
    items: List<AgendaItem>,
    onOpen: (AgendaItem) -> Unit,
    onDuplicate: (Event) -> Unit,
    onDelete: (Event) -> Unit,
    onAdd: (() -> Unit)?
) {
    item(key = "$key-h") { SectionHeader(title, Modifier.animateItem()) }
    if (items.isEmpty()) {
        item(key = "$key-empty") {
            Column(Modifier.animateItem().groupedCell(0, 1)) {
                Text(
                    "Tidak ada acara",
                    fontSize = Nt.size.body,
                    color = Nt.colors.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
                if (onAdd != null) {
                    SectionDivider()
                    NtActionRow("Tambah Acara") { onAdd() }
                }
            }
        }
        return
    }
    itemsIndexed(items, key = { i, it -> "$key-${it.event?.id ?: ("r" + it.reminder?.id)}-${it.start}-$i" }) { index, item ->
        AgendaRow(
            item = item,
            modifier = Modifier.animateItem().groupedCell(index, items.size, dividerInset = 32.dp),
            onOpen = { onOpen(item) },
            onDuplicate = item.event?.let { e -> { onDuplicate(e) } },
            onDelete = item.event?.let { e -> { onDelete(e) } }
        )
    }
}

@Composable
private fun AgendaRow(
    item: AgendaItem,
    modifier: Modifier,
    onOpen: () -> Unit,
    onDuplicate: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val color = agendaColor(item)
    val content: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .background(cellColor())
                .rowClick(onLongClick = if (onDelete != null) ({ menu = true }) else null, onClick = onOpen)
                .heightIn(min = 56.dp)
                .padding(start = 14.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(4.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(
                    timeRange(item),
                    item.subtitle.takeIf { it.isNotBlank() && item.event != null }
                ).joinToString(" · ")
                Text(sub, fontSize = Nt.size.small, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val alert = item.event?.alertMinutes ?: 0
            if (item.reminder != null || alert >= 0) {
                Icon(Icons.Filled.Notifications, null, tint = c.tertiaryLabel, modifier = Modifier.size(16.dp))
            }
            if (item.event?.repeatType?.let { it != RepeatType.NONE } == true) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Filled.Repeat, null, tint = c.tertiaryLabel, modifier = Modifier.size(16.dp))
            }
        }
    }
    Box(modifier) {
        if (onDelete != null) {
            SwipeRow(
                endActions = listOf(SwipeAction("Hapus", Icons.Filled.Delete, c.red, onDelete))
            ) { content() }
            NtContextMenu(
                expanded = menu,
                onDismiss = { menu = false },
                actions = listOfNotNull(
                    MenuAction("Edit", Icons.Filled.Edit, onClick = onOpen),
                    onDuplicate?.let { MenuAction("Duplikat", Icons.Filled.ContentCopy, onClick = it) },
                    MenuAction("Hapus", Icons.Filled.Delete, destructive = true, onClick = onDelete)
                )
            )
        } else {
            content()
        }
    }
}

// ------------------------------------------------------------ Minggu

@Composable
private fun WeekStrip(
    weekStart: Long,
    events: List<Event>,
    reminders: List<Reminder>,
    selectedDay: Long,
    onSelect: (Long) -> Unit
) {
    val c = Nt.colors
    val days = remember(weekStart) { CalendarMath.weekDays(weekStart) }
    val busy = remember(events, reminders, weekStart) {
        CalendarViewModel.agenda(events, reminders, days.first(), CalendarMath.addDays(days.last(), 1))
            .map { CalendarMath.dayKey(it.start) }
            .toSet()
    }
    Row(Modifier.fillMaxWidth()) {
        days.forEachIndexed { i, day ->
            val selected = Fmt.isSameDay(day, selectedDay)
            val today = Fmt.isToday(day)
            Column(
                Modifier
                    .weight(1f)
                    .clip(Nt.shape.small)
                    .bounceClick(pressedScale = 0.9f) { onSelect(day) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(WeekdayInitials[i], fontSize = Nt.size.caption, color = c.secondaryLabel)
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (selected) (if (today) c.red else c.label) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        Calendar.getInstance().apply { timeInMillis = day }.get(Calendar.DAY_OF_MONTH).toString(),
                        fontSize = Nt.size.heading,
                        fontWeight = if (selected || today) FontWeight.SemiBold else FontWeight.Normal,
                        color = when {
                            selected -> if (today) Nt.colors.onTint else c.groupedBackground
                            today -> c.red
                            else -> c.label
                        }
                    )
                }
                Box(
                    Modifier
                        .padding(top = 3.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(if (CalendarMath.dayKey(day) in busy) c.secondaryLabel else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun AllDayChip(item: AgendaItem, onClick: () -> Unit) {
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
        Icon(Icons.Filled.WbSunny, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(item.title, fontSize = Nt.size.small, fontWeight = FontWeight.SemiBold, color = Nt.colors.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Garis waktu 24 jam satu hari. Ketuk jam kosong = buat acara pada jam itu. */
@Composable
private fun DayTimeline(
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
                    .background(color.copy(alpha = 0.22f))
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

// ------------------------------------------------------------ Editor acara

private val TimedAlertOptions = listOf(Event.NO_ALERT, 0, 5, 15, 30, 60, 120, 1440)

/** Acara sepanjang hari mulai 00.00, jadi peringatan dihitung ke jam 09.00. */
private val AllDayAlertOptions = listOf(
    Event.NO_ALERT to "Tidak ada",
    900 to "Sehari sebelumnya (09.00)",
    2340 to "2 hari sebelumnya (09.00)",
    9540 to "Seminggu sebelumnya (09.00)"
)

private fun alertText(minutes: Int, allDay: Boolean): String =
    if (allDay) AllDayAlertOptions.firstOrNull { it.first == minutes }?.second ?: Fmt.alertLabel(minutes)
    else Fmt.alertLabel(minutes)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventEditorSheet(
    initial: Event,
    onDismiss: () -> Unit,
    onSave: (Event) -> Unit,
    onDelete: (Event) -> Unit
) {
    val c = Nt.colors
    val isNew = initial.id == 0L
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var location by rememberSaveable { mutableStateOf(initial.location) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var allDay by rememberSaveable { mutableStateOf(initial.allDay) }
    var startAt by rememberSaveable { mutableStateOf(initial.startAt) }
    var hasEnd by rememberSaveable { mutableStateOf(initial.endAt != null) }
    var endAt by rememberSaveable {
        mutableStateOf(initial.endAt ?: (initial.startAt + if (initial.allDay) CalendarMath.DAY_MS else HOUR_MS))
    }
    var repeat by rememberSaveable { mutableStateOf(initial.repeatType) }
    var alert by rememberSaveable { mutableStateOf(initial.alertMinutes) }
    var color by rememberSaveable { mutableStateOf(initial.colorIndex) }

    val endValid = !hasEnd || endAt > startAt || (!allDay && endAt == startAt)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun changeStart(newStart: Long) {
        val duration = endAt - startAt
        startAt = if (allDay) CalendarMath.startOfDay(newStart) else newStart
        if (hasEnd) endAt = startAt + duration.coerceAtLeast(if (allDay) CalendarMath.DAY_MS else 0L)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = if (isNew) "Acara Baru" else "Edit Acara",
                    confirmText = if (isNew) "Tambah" else "Simpan",
                    confirmEnabled = endValid,
                    onCancel = onDismiss,
                    onConfirm = {
                        onSave(
                            initial.copy(
                                title = title.trim().ifBlank { "Acara baru" },
                                location = location.trim(),
                                notes = notes.trim(),
                                allDay = allDay,
                                startAt = startAt,
                                endAt = if (hasEnd) endAt else null,
                                repeat = repeat.name,
                                alertMinutes = alert,
                                colorIndex = color
                            )
                        )
                    }
                )
                NtSection {
                    CellTextField(title, { title = it }, "Judul", big = true)
                    SectionDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp)) {
                        Icon(Icons.Filled.LocationOn, null, tint = c.secondaryLabel, modifier = Modifier.size(18.dp))
                        CellTextField(location, { location = it }, "Lokasi", modifier = Modifier.weight(1f))
                    }
                }
                NtSection(footer = if (!endValid) "Waktu selesai harus setelah waktu mulai." else null) {
                    NtRow(
                        title = "Sepanjang hari",
                        icon = Icons.Filled.WbSunny,
                        iconColor = c.orange,
                        trailing = {
                            NtSwitch(allDay, { on ->
                                allDay = on
                                if (on) {
                                    startAt = CalendarMath.startOfDay(startAt)
                                    endAt = maxOf(CalendarMath.startOfDay(endAt), startAt) + CalendarMath.DAY_MS
                                    if (alert >= 0) alert = 900
                                } else {
                                    startAt = withTime(startAt, 9, 0)
                                    endAt = startAt + HOUR_MS
                                    if (alert >= 0) alert = 15
                                }
                            })
                        }
                    )
                    SectionDivider(56.dp)
                    DateTimeRows("Mulai", startAt, { changeStart(it) }, showTime = !allDay)
                    SectionDivider(56.dp)
                    NtRow(
                        title = "Waktu selesai",
                        icon = Icons.Filled.Schedule,
                        iconColor = c.indigo,
                        trailing = { NtSwitch(hasEnd, { hasEnd = it }) }
                    )
                    if (hasEnd) {
                        SectionDivider(56.dp)
                        if (allDay) {
                            DateTimeRows(
                                "Sampai",
                                endAt - CalendarMath.DAY_MS,
                                { d -> endAt = CalendarMath.startOfDay(d) + CalendarMath.DAY_MS },
                                showTime = false,
                                icon = Icons.Filled.EventAvailable,
                                iconColor = c.indigo
                            )
                        } else {
                            DateTimeRows("Selesai", endAt, { endAt = it }, icon = Icons.Filled.EventAvailable, iconColor = c.indigo)
                        }
                    }
                }
                NtSection(
                    footer = buildString {
                        if (alert >= 0) append("Peringatan muncul sebagai notifikasi dan bisa ditunda, sama seperti pengingat.")
                        if (!isNew && repeat != RepeatType.NONE) {
                            if (isNotEmpty()) append(" ")
                            append("Perubahan berlaku untuk semua kemunculan.")
                        }
                    }.ifBlank { null }
                ) {
                    MenuPickerRow(
                        title = "Ulangi",
                        value = repeatLabel(repeat),
                        options = RepeatOptions,
                        onPick = { repeat = it },
                        icon = Icons.Filled.Repeat,
                        iconColor = c.gray
                    )
                    SectionDivider(56.dp)
                    MenuPickerRow(
                        title = "Peringatan",
                        value = alertText(alert, allDay),
                        options = if (allDay) AllDayAlertOptions else TimedAlertOptions.map { it to Fmt.alertLabel(it) },
                        onPick = { alert = it },
                        icon = Icons.Filled.Notifications,
                        iconColor = c.red
                    )
                }
                NtSection {
                    NtRow(title = "Warna", icon = Icons.Filled.Palette, iconColor = eventColor(color), value = EventColorNames[color.mod(EventColorNames.size)])
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        EventColorNames.indices.forEach { i ->
                            ColorDotChoice(eventColor(i), selected = i == color) { color = i }
                        }
                    }
                }
                NtSection {
                    CellTextField(notes, { notes = it }, "Catatan", singleLine = false, minHeight = 90)
                }
                if (!isNew) {
                    NtSection {
                        NtActionRow("Hapus Acara", color = c.red, centered = true) { onDelete(initial) }
                    }
                }
            }
        }
    }
}
