package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.notara.app.finance.FinanceUiPrefs
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.DebtDirection
import com.notara.app.data.DebtMath
import com.notara.app.data.Event
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceMath
import com.notara.app.data.HabitMath
import com.notara.app.data.Money
import com.notara.app.data.QuickParser
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import com.notara.app.data.TxType
import com.notara.app.ui.ios.BarIconButton
import com.notara.app.ui.ios.CheckCircle
import com.notara.app.ui.ios.IosChip
import com.notara.app.ui.ios.IosRow
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.IosSwitch
import com.notara.app.ui.ios.InSheet
import com.notara.app.ui.ios.LargeTitleScreen
import com.notara.app.ui.ios.SectionDivider
import com.notara.app.ui.ios.SheetHeader
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.cellColor
import com.notara.app.ui.ios.rememberHaptics
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

/** Wajah mood 1..5 (dipakai juga di bagian Diri). */
val MoodFaces = listOf("😞", "😕", "😐", "🙂", "😄")
val MoodLabels = listOf("Buruk", "Kurang", "Biasa", "Baik", "Senang")

/**
 * v2.0: beranda "Hari ini". Satu layar pembuka berisi ketik bebas, agenda &
 * pengingat hari ini, kebiasaan, mood, sisa anggaran, dan tagihan terdekat.
 */
@Composable
fun TodayScreen(
    vm: TodayViewModel,
    bottomPadding: Dp,
    onOpenSettings: () -> Unit,
    onSearch: () -> Unit,
    onOpenEvent: (Event) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenSelf: (Int) -> Unit,
    onOpenStudy: (Int) -> Unit = {}
) {
    val c = Ios.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val events by vm.events.collectAsStateWithLifecycle()
    val remindersOrNull by vm.reminders.collectAsStateWithLifecycle()
    val reminders = remindersOrNull.orEmpty()
    val habits by vm.habits.collectAsStateWithLifecycle()
    val checks by vm.habitChecks.collectAsStateWithLifecycle()
    val journal by vm.journal.collectAsStateWithLifecycle()
    val uiVersion by FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val hidden = remember(uiVersion) { FinanceUiPrefs.hideAmounts(context) }
    val finance by vm.finance.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val recurring by vm.recurring.collectAsStateWithLifecycle()
    val debts by vm.debts.collectAsStateWithLifecycle()
    val payments by vm.debtPayments.collectAsStateWithLifecycle()
    val owned by vm.ownedReminderIds.collectAsStateWithLifecycle()
    val todayKey by vm.todayKey.collectAsStateWithLifecycle()

    // Jam berjalan (untuk "terlambat" dan pergantian hari).
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        now = System.currentTimeMillis()
        vm.refreshDay()
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(60_000L - System.currentTimeMillis() % 60_000L)
                now = System.currentTimeMillis()
                vm.refreshDay()
            }
        }
    }

    var showOlder by rememberSaveable(todayKey) { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<QuickParser.Result?>(null) }
    val focusManager = LocalFocusManager.current

    val dayStart = remember(todayKey) { HabitMath.startOfDayKey(todayKey) }
    val dayEnd = remember(dayStart) { CalendarMath.addDays(dayStart, 1) }
    val agenda = remember(events, reminders, owned, dayStart) {
        CalendarViewModel.agenda(events, reminders.filter { it.id !in owned }, dayStart, dayEnd)
    }
    val overdue = remember(reminders, owned, dayStart) {
        reminders.filter { it.enabled && it.id !in owned && it.repeatType == RepeatType.NONE && it.triggerAt < dayStart }
            .sortedBy { it.triggerAt }
    }
    val activeHabits = remember(habits) { habits.filter { !it.archived } }
    val doneToday = remember(checks, todayKey) { checks.filter { it.dayKey == todayKey }.map { it.habitId }.toSet() }
    val checkDays = remember(checks) { checks.groupBy({ it.habitId }, { it.dayKey }).mapValues { it.value.toSet() } }
    val todayEntry = remember(journal, todayKey) { journal.firstOrNull { it.dayKey == todayKey } }
    val monthStart = remember(todayKey) { FinanceMath.monthStart(dayStart) }
    val monthSummary = remember(finance, monthStart) { FinanceMath.summary(finance, monthStart, FinanceMath.addMonths(monthStart, 1)) }
    val todaySpent = remember(finance, dayStart) { FinanceMath.summary(finance, dayStart, dayEnd).expense }
    val budgetTotals = remember(finance, budgets, monthStart) {
        if (budgets.isEmpty()) null else FinanceMath.budgetTotals(FinanceMath.budgetStatus(finance, budgets, monthStart))
    }
    val bills = remember(recurring, debts, payments, dayStart) { upcomingBills(recurring, debts, payments, dayStart) }

    LargeTitleScreen(
        title = "Hari ini",
        modifier = Modifier.imePadding(),
        subtitle = Fmt.capitalized(Fmt.fullDate(dayStart)),
        bottomPadding = bottomPadding,
        trailing = {
            BarIconButton(Icons.Filled.Search, "Cari semua") { onSearch() }
            BarIconButton(Icons.Filled.Settings, "Pengaturan") { onOpenSettings() }
        }
    ) {
        item(key = "quick") {
            QuickInputBar(
                value = input,
                onChange = { input = it },
                onSubmit = {
                    if (input.isNotBlank()) {
                        focusManager.clearFocus()
                        preview = vm.parse(input.trim())
                        haptics.tap()
                    }
                }
            )
        }

        item(key = "greeting") {
            DayOverview(
                events = agenda.count { it.event != null },
                pending = agenda.count { it.reminder != null } + overdue.size,
                completed = activeHabits.count { it.id in doneToday },
                total = activeHabits.size,
                onFocus = { onOpenStudy(0) },
                onHabits = { onOpenSelf(1) }
            )
        }

        // ---------------- Agenda & pengingat
        item(key = "agenda") {
            IosSection(header = "Agenda hari ini") {
                if (agenda.isEmpty() && overdue.isEmpty()) {
                    IosRow(
                        title = "Kosong, hari yang lega",
                        subtitle = "Tulis di atas, mis. \"rapat jam 3\"",
                        icon = Icons.Filled.Today,
                        iconColor = c.red,
                        onClick = onOpenCalendar
                    )
                }
                (if (showOlder) overdue else overdue.take(5)).forEachIndexed { i, r ->
                    if (i > 0) SectionDivider(52.dp)
                    ReminderLine(r, label = "Terlambat · " + Fmt.reminderTime(r.triggerAt), late = true,
                        onDone = { vm.completeReminder(r); haptics.success() }, onOpen = { onOpenReminder(r) })
                }
                if (overdue.size > 5) {
                    SectionDivider(52.dp)
                    IosRow(
                        title = if (showOlder) "Ringkas daftar" else "Lihat ${overdue.size - 5} pengingat lainnya",
                        onClick = { showOlder = !showOlder }
                    )
                }
                agenda.forEachIndexed { i, item ->
                    if (i > 0 || overdue.isNotEmpty()) SectionDivider(52.dp)
                    val r = item.reminder
                    if (r != null) {
                        ReminderLine(
                            r,
                            label = Fmt.time(item.start),
                            late = item.start < now,
                            onDone = { vm.completeReminder(r); haptics.success() },
                            onOpen = { onOpenReminder(r) }
                        )
                    } else {
                        AgendaLine(item, now) { item.event?.let(onOpenEvent) }
                    }
                }
            }
        }

        // ---------------- Belajar (v2.1)
        item(key = "study") { TodayStudyCard(vm, now, onOpenStudy) }

        // ---------------- Kebiasaan
        item(key = "habits") {
            IosSection(header = "Kebiasaan") {
                if (activeHabits.isEmpty()) {
                    IosRow(
                        title = "Mulai satu kebiasaan",
                        subtitle = "Minum air, olahraga, baca buku…",
                        icon = HabitIcons[0].first,
                        iconColor = c.teal,
                        chevron = true,
                        onClick = { onOpenSelf(1) }
                    )
                } else {
                    activeHabits.forEachIndexed { i, h ->
                        if (i > 0) SectionDivider(52.dp)
                        val done = h.id in doneToday
                        val streak = remember(checkDays[h.id], todayKey) {
                            HabitMath.streak(checkDays[h.id].orEmpty(), todayKey)
                        }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CheckCircle(done, onToggle = { vm.toggleHabit(h.id, !done) }, color = habitColor(h.iconIndex))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f).bounceClick(pressedScale = 0.98f) { onOpenSelf(1) }) {
                                Text(
                                    h.name, fontSize = 17.sp,
                                    color = if (done) c.secondaryLabel else c.label,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (streak > 0) "🔥 $streak hari beruntun" else "Belum ada hari beruntun",
                                    fontSize = 13.sp, color = c.secondaryLabel
                                )
                            }
                            Icon(habitIcon(h.iconIndex), null, tint = habitColor(h.iconIndex), modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }

        // ---------------- Mood
        item(key = "mood") {
            IosSection(header = "Mood hari ini") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    MoodFaces.forEachIndexed { i, face ->
                        val mood = i + 1
                        val selected = todayEntry?.mood == mood
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) c.accent.copy(alpha = 0.16f) else Color.Transparent)
                                .bounceClick(pressedScale = 0.85f) {
                                    vm.setMood(if (selected) 0 else mood)
                                    haptics.tick()
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(face, fontSize = if (selected) 32.sp else 28.sp)
                            Text(MoodLabels[i], fontSize = 11.sp, color = if (selected) c.accent else c.secondaryLabel)
                        }
                    }
                }
                SectionDivider()
                IosRow(
                    title = if (todayEntry?.text.isNullOrBlank()) "Tulis jurnal hari ini" else "Jurnal hari ini",
                    subtitle = todayEntry?.text?.takeIf { it.isNotBlank() }?.lineSequence()?.firstOrNull(),
                    icon = Icons.Filled.AutoAwesome,
                    iconColor = c.purple,
                    chevron = true,
                    onClick = { onOpenSelf(0) }
                )
            }
        }

        // ---------------- Keuangan
        item(key = "money") {
            IosSection(header = "Keuangan bulan ini") {
                Column(
                    Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f) { onOpenFinance() }.padding(16.dp)
                ) {
                    if (hidden) {
                        Text("Nominal disembunyikan", fontWeight = FontWeight.SemiBold, color = c.label, fontSize = 17.sp)
                        Text("Buka Keuangan untuk mengubah visibilitas", color = c.secondaryLabel, fontSize = 14.sp)
                    } else if (budgetTotals != null) {
                        val (limit, spent) = budgetTotals
                        val left = limit - spent
                        Text(if (left >= 0) "Sisa anggaran" else "Lewat anggaran", fontSize = 13.sp, color = c.secondaryLabel)
                        Text(
                            Money.format(kotlin.math.abs(left)),
                            fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            color = if (left >= 0) c.label else c.red
                        )
                        Spacer(Modifier.height(8.dp))
                        val fraction = if (limit <= 0) 0f else (spent.toFloat() / limit).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { fraction },
                            color = if (fraction >= 1f) c.red else if (fraction >= 0.8f) c.orange else c.green,
                            trackColor = c.fill,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Terpakai ${Money.format(spent)} dari ${Money.format(limit)}", fontSize = 13.sp, color = c.secondaryLabel)
                    } else {
                        Text("Saldo bulan ini", fontSize = 13.sp, color = c.secondaryLabel)
                        Text(
                            Money.format(monthSummary.net, withSign = true),
                            fontSize = 28.sp, fontWeight = FontWeight.Bold,
                            color = if (monthSummary.net >= 0) c.label else c.red
                        )
                        Text(
                            "Masuk ${Money.format(monthSummary.income)} · Keluar ${Money.format(monthSummary.expense)}",
                            fontSize = 13.sp, color = c.secondaryLabel
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    if (!hidden) Text("Hari ini keluar ${Money.format(todaySpent)}", fontSize = 13.sp, color = c.secondaryLabel)
                }
            }
        }

        // ---------------- Tagihan terdekat
        item(key = "bills") {
            IosSection(header = "Tagihan terdekat", footer = if (bills.isEmpty()) null else "Dari transaksi rutin dan utang yang jatuh tempo 14 hari ke depan.") {
                if (bills.isEmpty()) {
                    IosRow(
                        title = "Tidak ada tagihan dalam 14 hari",
                        icon = Icons.Filled.Payments,
                        iconColor = c.green,
                        onClick = onOpenFinance
                    )
                }
                bills.take(6).forEachIndexed { i, b ->
                    if (i > 0) SectionDivider(56.dp)
                    IosRow(
                        title = b.title,
                        subtitle = b.whenLabel,
                        icon = if (b.isDebt) Icons.Filled.AccountBalanceWallet else Icons.Filled.Repeat,
                        iconColor = if (b.daysLeft < 0) c.red else if (b.daysLeft <= 2) c.orange else c.blue,
                        value = if (hidden) AmountMask else Money.format(b.amount),
                        onClick = onOpenFinance
                    )
                }
            }
        }
    }

    preview?.let { draft ->
        QuickPreviewSheet(
            initial = draft,
            onDismiss = { preview = null },
            onSave = { result ->
                preview = null
                vm.saveQuick(result) { message ->
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
                input = ""
                haptics.success()
            }
        )
    }
}

@Composable
private fun QuickInputBar(value: String, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val c = Ios.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cellColor())
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
            if (value.isEmpty()) {
                Text("Coba “belajar besok jam 7”", fontSize = 16.sp, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = { onChange(it.take(500)) },
                textStyle = TextStyle(fontSize = 16.sp, color = c.label),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Tambah cepat" }
            )
        }
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (value.isBlank()) c.fill else c.accent)
                .bounceClick(enabled = value.isNotBlank(), pressedScale = 0.85f) { onSubmit() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, "Proses", tint = if (value.isBlank()) c.tertiaryLabel else Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ReminderLine(r: Reminder, label: String, late: Boolean, onDone: () -> Unit, onOpen: () -> Unit) {
    val c = Ios.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CheckCircle(false, onToggle = onDone, color = c.orange)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).bounceClick(pressedScale = 0.98f) { onOpen() }) {
            Text(r.title.ifBlank { "Pengingat" }, fontSize = 17.sp, color = c.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(label, fontSize = 13.sp, color = if (late) c.red else c.secondaryLabel)
        }
    }
}

@Composable
private fun AgendaLine(item: AgendaItem, now: Long, onClick: () -> Unit) {
    val c = Ios.colors
    val past = (item.end ?: item.start) < now && !item.allDay
    Row(
        Modifier
            .fillMaxWidth()
            .bounceClick(pressedScale = 0.98f) { onClick() }
            .heightIn(min = 50.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(4.dp).height(34.dp).clip(CircleShape).background(eventColor(item.colorIndex.coerceAtLeast(0))))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.title, fontSize = 17.sp,
                color = if (past) c.secondaryLabel else c.label,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            val time = if (item.allDay) "Sepanjang hari" else Fmt.time(item.start) + (item.end?.let { " – " + Fmt.time(it) } ?: "")
            Text(
                if (item.subtitle.isNotBlank()) "$time · ${item.subtitle}" else time,
                fontSize = 13.sp, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Tagihan/jatuh tempo yang ditampilkan di beranda. */
data class UpcomingBill(val title: String, val amount: Long, val dueAt: Long, val daysLeft: Int, val isDebt: Boolean) {
    val whenLabel: String
        get() = when {
            daysLeft < 0 -> "Lewat ${-daysLeft} hari · ${Fmt.dayMonth(dueAt)}"
            daysLeft == 0 -> "Hari ini"
            daysLeft == 1 -> "Besok"
            else -> "$daysLeft hari lagi · ${Fmt.dayMonth(dueAt)}"
        }
}

fun upcomingBills(
    recurring: List<com.notara.app.data.RecurringTx>,
    debts: List<com.notara.app.data.Debt>,
    payments: List<com.notara.app.data.DebtPayment>,
    dayStart: Long,
    horizonDays: Int = 14
): List<UpcomingBill> {
    val dayMs = CalendarMath.DAY_MS
    fun daysBetween(t: Long) = ((CalendarMath.startOfDay(t) - dayStart) / dayMs).toInt()
    val out = mutableListOf<UpcomingBill>()
    recurring.filter { it.enabled && it.txType == TxType.EXPENSE }.forEach { r ->
        val d = daysBetween(r.nextDueAt)
        if (d <= horizonDays) out += UpcomingBill(r.name.ifBlank { r.category }, r.amount, r.nextDueAt, d, false)
    }
    debts.filter { it.directionType == DebtDirection.OWE && it.dueAt > 0L }.forEach { debt ->
        val s = DebtMath.status(debt, payments, dayStart)
        if (!s.settled) {
            val d = daysBetween(debt.dueAt)
            if (d <= horizonDays) out += UpcomingBill("Utang ke ${debt.person}", s.remaining, debt.dueAt, d, true)
        }
    }
    return out.sortedBy { it.dueAt }
}

/** Lembar pratinjau hasil ketik bebas: jenis bisa diganti, isi bisa dikoreksi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPreviewSheet(
    initial: QuickParser.Result,
    onDismiss: () -> Unit,
    onSave: (QuickParser.Result) -> Unit
) {
    val c = Ios.colors
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var amountText by rememberSaveable { mutableStateOf(initial.amount?.let { Money.group(it) } ?: "") }
    var at by rememberSaveable { mutableLongStateOf(initial.at ?: (((System.currentTimeMillis() / 3_600_000L) + 1) * 3_600_000L)) }
    var allDay by rememberSaveable { mutableStateOf(initial.allDay) }
    var repeat by rememberSaveable { mutableStateOf(initial.repeat) }
    var category by rememberSaveable { mutableStateOf(initial.category) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isMoney = kind == QuickParser.Kind.EXPENSE || kind == QuickParser.Kind.INCOME
    val amount = Money.parseInput(amountText)
    val txType = if (kind == QuickParser.Kind.INCOME) TxType.INCOME else TxType.EXPENSE
    val categories = FinanceCatalog.categoriesFor(txType)
    val validCategory = if (category in categories) category else FinanceCatalog.defaultCategory(txType)
    val canSave = title.isNotBlank() && (!isMoney || (amount != null && amount > 0))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = "Cek dulu",
                    confirmText = "Simpan",
                    confirmEnabled = canSave,
                    onCancel = onDismiss,
                    onConfirm = {
                        onSave(
                            initial.copy(
                                kind = kind,
                                title = title.trim(),
                                amount = if (isMoney) amount else null,
                                at = if (kind == QuickParser.Kind.NOTE) null else at,
                                hasTime = !(kind == QuickParser.Kind.EVENT && allDay),
                                repeat = if (isMoney || kind == QuickParser.Kind.NOTE) RepeatType.NONE else repeat,
                                category = if (isMoney) validCategory else "",
                                input = if (kind == QuickParser.Kind.NOTE) title.trim() else initial.input
                            )
                        )
                    }
                )
                Text(
                    "\u201C${initial.input}\u201D",
                    fontSize = 14.sp, color = c.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        .horizontalScrollSafe(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickParser.Kind.entries.forEach { k ->
                        IosChip(k.label, selected = kind == k, onClick = { kind = k })
                    }
                }
                IosSection {
                    CellTextField(title, { title = it }, if (kind == QuickParser.Kind.NOTE) "Isi catatan" else "Judul", big = true, singleLine = kind != QuickParser.Kind.NOTE)
                    if (isMoney) {
                        SectionDivider()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Rp", fontSize = 20.sp, color = c.secondaryLabel)
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f)) {
                                if (amountText.isEmpty()) Text("0", fontSize = 20.sp, color = c.tertiaryLabel)
                                BasicTextField(
                                    value = amountText,
                                    onValueChange = { raw ->
                                        val v = Money.parseInput(raw)
                                        amountText = if (v == null) "" else Money.group(v)
                                    },
                                    textStyle = TextStyle(fontSize = 20.sp, color = c.label, fontWeight = FontWeight.SemiBold),
                                    cursorBrush = SolidColor(c.accent),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                if (kind != QuickParser.Kind.NOTE) {
                    IosSection {
                        if (kind == QuickParser.Kind.EVENT) {
                            IosRow(
                                title = "Sepanjang hari",
                                icon = Icons.Filled.Today,
                                iconColor = c.red,
                                trailing = { IosSwitch(allDay, { allDay = it }) }
                            )
                            SectionDivider(56.dp)
                        }
                        DateTimeRows(
                            label = if (isMoney) "Waktu" else if (kind == QuickParser.Kind.EVENT) "Mulai" else "Ingatkan",
                            millis = at,
                            onChange = { at = it },
                            showTime = !(kind == QuickParser.Kind.EVENT && allDay),
                            icon = Icons.Filled.CalendarMonth
                        )
                        if (!isMoney) {
                            SectionDivider(56.dp)
                            MenuPickerRow(
                                title = "Ulangi",
                                value = repeatLabel(repeat),
                                options = RepeatOptions,
                                onPick = { repeat = it },
                                icon = Icons.Filled.Repeat,
                                iconColor = c.gray
                            )
                        } else {
                            SectionDivider(56.dp)
                            MenuPickerRow(
                                title = "Kategori",
                                value = validCategory,
                                options = categories.map { it to it },
                                onPick = { category = it },
                                icon = Icons.Filled.Category,
                                iconColor = c.orange
                            )
                        }
                    }
                }
                val hint = when (kind) {
                    QuickParser.Kind.EXPENSE, QuickParser.Kind.INCOME -> "Dicatat di Keuangan dengan dompet Tunai. Bisa diubah nanti di tab Keuangan."
                    QuickParser.Kind.EVENT -> if (allDay) "Ditambahkan ke Kalender." else "Ditambahkan ke Kalender dengan peringatan 15 menit sebelumnya."
                    QuickParser.Kind.REMINDER -> "Pengingat berbunyi di waktu itu."
                    QuickParser.Kind.NOTE -> "Disimpan sebagai catatan baru."
                }
                Text(hint, fontSize = 13.sp, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp))
            }
        }
    }
}

/** Baris chip yang bisa digeser ke samping di layar sempit. */
@Composable
private fun Modifier.horizontalScrollSafe(): Modifier =
    this.then(Modifier.horizontalScroll(rememberScrollState()))

/** v2.1: kartu Belajar di Hari ini: timer fokus, jam pelajaran hari ini, tugas terdekat. */
@Composable
private fun TodayStudyCard(vm: TodayViewModel, now: Long, onOpenStudy: (Int) -> Unit) {
    val c = Ios.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val slots by vm.classSlots.collectAsStateWithLifecycle()
    val tasks by vm.schoolTasks.collectAsStateWithLifecycle()
    val version by vm.guardVersion.collectAsStateWithLifecycle()
    val focusEnd = remember(version, now) { com.notara.app.guard.GuardPrefs.focusEndAt(context) }
    val subjectById = remember(subjects) { subjects.associateBy { it.id } }
    val today = com.notara.app.data.StudyMath.dayOfWeek(now)
    val todaySlots = remember(slots, today) { com.notara.app.data.StudyMath.slotsOn(slots, today) }
    val states = remember(todaySlots, now) {
        com.notara.app.data.StudyMath.todayStates(todaySlots, com.notara.app.data.StudyMath.minuteOfDay(now)).toMap()
    }
    val dueTasks = remember(tasks, now) { com.notara.app.data.StudyMath.forToday(tasks, now) }
    IosSection(header = "Belajar") {
        IosRow(
            title = if (focusEnd > now) "Lagi fokus" else "Timer fokus",
            subtitle = if (focusEnd > now) "Selesai pukul ${Fmt.time(focusEnd)}" else "Kunci aplikasi pengganggu selama belajar",
            icon = Icons.Filled.Timer,
            iconColor = c.accent,
            chevron = true,
            onClick = { onOpenStudy(0) }
        )
        if (todaySlots.isNotEmpty()) {
            todaySlots.take(8).forEach { s ->
                SectionDivider(16.dp)
                SlotLine(s, subjectById[s.subjectId], states[s]) { onOpenStudy(1) }
            }
        }
        dueTasks.forEach { t ->
            SectionDivider(52.dp)
            TaskLine(t, t.subjectId?.let { subjectById[it] }, now, onToggle = {
                haptics.success(); vm.completeTask(t)
            }) { onOpenStudy(2) }
        }
        if (subjects.isEmpty() && tasks.isEmpty()) {
            SectionDivider(56.dp)
            IosRow(
                title = "Jadwal & tugas",
                subtitle = "Isi jadwal pelajaran dan PR-mu",
                icon = Icons.Filled.School,
                iconColor = c.indigo,
                chevron = true,
                onClick = { onOpenStudy(1) }
            )
        } else if (dueTasks.isEmpty() && todaySlots.isEmpty()) {
            SectionDivider(56.dp)
            IosRow(
                title = "Tidak ada pelajaran & tugas mendesak",
                icon = Icons.Filled.School,
                iconColor = c.indigo,
                chevron = true,
                onClick = { onOpenStudy(2) }
            )
        }
    }
}

@Composable
internal fun DayOverview(
    events: Int, pending: Int, completed: Int, total: Int,
    onFocus: () -> Unit, onHabits: () -> Unit
) {
    val colors = remember { Brush.linearGradient(listOf(Color(0xFF143956), Color(0xFF075754))) }
    val mint = Color(0xFF9BF5D6)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp)).background(colors).padding(18.dp)
    ) {
        Text(Fmt.greeting(), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(
            if (events + pending == 0) "Agenda hari ini masih kosong"
            else "$events acara · $pending pengingat",
            fontSize = 15.sp, color = Color(0xFFE2F5F6)
        )
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(mint)
                .bounceClick { onFocus() }.heightIn(min = 48.dp).padding(8.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Timer, null, tint = Color(0xFF0C393B), modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sesi fokus", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color(0xFF0C393B))
            }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).bounceClick { onHabits() }
                .heightIn(min = 48.dp).padding(4.dp), verticalArrangement = Arrangement.Center) {
                Text(if (total == 0) "Atur kebiasaan" else "Kebiasaan  $completed/$total",
                    fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
                if (total > 0) {
                    Spacer(Modifier.height(7.dp))
                    LinearProgressIndicator(progress = { completed.toFloat() / total },
                        color = mint, trackColor = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape))
                }
            }
        }
    }
}
