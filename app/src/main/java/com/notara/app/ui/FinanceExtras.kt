package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.Budget
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceMath
import com.notara.app.data.Money
import com.notara.app.data.RecurringMath
import com.notara.app.data.RecurringTx
import com.notara.app.data.RepeatType
import com.notara.app.data.TxType
import com.notara.app.ui.kit.SectionRadius
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rowClick

/*
 * v1.6 tab Keuangan: anggaran per kategori, grafik bulanan, diagram kategori,
 * dan transaksi rutin (tagihan/langganan).
 */

@Composable
private fun levelColor(level: FinanceMath.BudgetLevel): Color = when (level) {
    FinanceMath.BudgetLevel.OK -> Nt.colors.green
    FinanceMath.BudgetLevel.WARNING -> Nt.colors.orange
    FinanceMath.BudgetLevel.OVER -> Nt.colors.red
}

/** Kartu kecil dengan latar sel, sudut membulat, inset 16dp. */
@Composable
internal fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(Nt.shape.large)
            .background(cellColor())
    ) { content() }
}

@Composable
internal fun HeaderWithAction(title: String, action: String?, onAction: () -> Unit) {
    val c = Nt.colors
    SectionHeader(title) {
        if (action != null) {
            Text(
                action,
                fontSize = Nt.size.callout,
                color = c.accent,
                modifier = Modifier
                    .clip(Nt.shape.small)
                    .bounceClick(onClick = onAction)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val c = Nt.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(c.fill)
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.03f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

// ------------------------------------------------------------- Anggaran

@Composable
internal fun BudgetSection(
    statuses: List<FinanceMath.BudgetStatus>,
    isCurrentMonth: Boolean,
    onManage: () -> Unit
) {
    val c = Nt.colors
    HeaderWithAction(
        if (isCurrentMonth) "Anggaran bulan ini" else "Anggaran bulan itu",
        if (statuses.isEmpty()) null else "Atur",
        onManage
    )
    Card {
        if (statuses.isEmpty()) {
            NtRow(
                title = "Atur anggaran per kategori",
                subtitle = "Dapat peringatan saat pengeluaran kategori hampir habis",
                icon = Icons.Filled.PieChart,
                iconColor = c.indigo,
                chevron = true,
                onClick = onManage
            )
        } else {
            val (limit, spent) = FinanceMath.budgetTotals(statuses)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Total", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.weight(1f))
                    Text(
                        "${fmtMoney(spent)} dari ${fmtMoney(limit)}",
                        fontSize = Nt.size.callout,
                        color = if (spent > limit) c.red else c.label
                    )
                }
                Spacer(Modifier.height(6.dp))
                val totalFraction = if (limit <= 0L) 0f else (spent.toDouble() / limit).toFloat()
                ProgressBar(
                    totalFraction,
                    when {
                        totalFraction >= 1f -> c.red
                        totalFraction >= FinanceMath.WARNING_FRACTION -> c.orange
                        else -> c.accent
                    }
                )
            }
            statuses.forEach { st ->
                SectionDivider(59.dp)
                BudgetRow(st, onManage)
            }
        }
    }
}

@Composable
private fun BudgetRow(st: FinanceMath.BudgetStatus, onClick: () -> Unit) {
    val c = Nt.colors
    val (icon, color) = categoryStyle(st.budget.category, TxType.EXPENSE)
    val lc = levelColor(st.level)
    Row(
        Modifier
            .fillMaxWidth()
            .rowClick(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquare(icon, color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    st.budget.category,
                    fontSize = Nt.size.body,
                    color = c.label,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (st.remaining >= 0) "Sisa ${fmtMoney(st.remaining)}" else "Lewat ${fmtMoney(-st.remaining)}",
                    fontSize = Nt.size.small,
                    fontWeight = if (st.level == FinanceMath.BudgetLevel.OK) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (st.level == FinanceMath.BudgetLevel.OK) c.secondaryLabel else lc
                )
            }
            Spacer(Modifier.height(5.dp))
            ProgressBar(st.fraction, lc)
            Spacer(Modifier.height(3.dp))
            Text(
                "${fmtMoney(st.spent)} dari ${fmtMoney(st.limit)} · ${(st.fraction * 100).toInt()}%",
                fontSize = Nt.size.caption,
                color = c.secondaryLabel
            )
        }
    }
}

@Composable
private fun AmountDialog(
    title: String,
    initial: Long?,
    confirmText: String = "Simpan",
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
    onDone: (Long) -> Unit
) {
    val c = Nt.colors
    var field by remember { mutableStateOf(formatAmountField(initial?.toString() ?: "")) }
    val amount = Money.parseInput(field.text) ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.elevated,
        shape = Nt.shape.large,
        title = { Text(title, color = c.label, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text("Batas pengeluaran per bulan", fontSize = Nt.size.small, color = c.secondaryLabel)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .clip(Nt.shape.small)
                        .background(c.fill)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Rp", fontSize = Nt.size.heading, fontWeight = FontWeight.SemiBold, color = c.secondaryLabel)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (field.text.isEmpty()) Text("0", fontSize = Nt.size.heading, color = c.tertiaryLabel)
                        BasicTextField(
                            value = field,
                            onValueChange = { field = formatAmountField(it.text, field) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = Nt.size.heading, fontWeight = FontWeight.SemiBold, color = c.label),
                            cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (onRemove != null) {
                    Text(
                        "Hapus anggaran ini",
                        color = c.red,
                        fontSize = Nt.size.callout,
                        modifier = Modifier
                            .padding(top = 14.dp)
                            .clip(Nt.shape.small)
                            .bounceClick { onRemove() }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(amount) }, enabled = amount > 0L) {
                Text(confirmText, color = if (amount > 0L) c.accent else c.tertiaryLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = c.accent) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetSheet(
    budgets: List<Budget>,
    statuses: List<FinanceMath.BudgetStatus>,
    categories: List<String>,
    onSave: (Budget) -> Unit,
    onDelete: (Budget) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    var editing by remember { mutableStateOf<String?>(null) }
    var newCategory by remember { mutableStateOf(false) }
    val byCategory = budgets.associateBy { it.category.lowercase() }
    val spent = statuses.associate { it.budget.category.lowercase() to it.spent }
    val all = (budgets.map { it.category } + categories).distinctBy { it.lowercase() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp)
            ) {
                SheetHeader(title = "Anggaran", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                NtSection(
                    footer = "Ketuk kategori untuk mengatur batas per bulan. Notara memberi notifikasi saat pengeluaran kategori itu mencapai 80% dan 100%."
                ) {
                    all.forEachIndexed { index, name ->
                        if (index > 0) SectionDivider(59.dp)
                        val (icon, color) = categoryStyle(name, TxType.EXPENSE)
                        val b = byCategory[name.lowercase()]
                        NtRow(
                            title = name,
                            subtitle = b?.let { "Terpakai ${Money.format(spent[name.lowercase()] ?: 0L)} bulan ini" },
                            icon = icon,
                            iconColor = color,
                            value = b?.let { Money.format(it.monthlyLimit) } ?: "Tanpa batas",
                            chevron = true,
                            onClick = { editing = name }
                        )
                    }
                }
                NtSection {
                    NtActionRow("Kategori lain…") { newCategory = true }
                }
            }
        }
    }

    editing?.let { name ->
        val existing = byCategory[name.lowercase()]
        AmountDialog(
            title = name,
            initial = existing?.monthlyLimit,
            onRemove = existing?.let { b -> { onDelete(b); editing = null } },
            onDismiss = { editing = null },
            onDone = { amount ->
                onSave((existing ?: Budget(category = name, monthlyLimit = amount)).copy(category = name, monthlyLimit = amount))
                editing = null
            }
        )
    }
    if (newCategory) {
        TextPromptDialog(
            title = "Kategori pengeluaran",
            placeholder = "Nama kategori",
            onDismiss = { newCategory = false },
            onDone = { text ->
                newCategory = false
                editing = text
            }
        )
    }
}

// --------------------------------------------------------------- Grafik

@Composable
internal fun MonthlyChartCard(
    totals: List<FinanceMath.MonthTotal>,
    selectedMonth: Long,
    onSelect: (Long) -> Unit
) {
    if (totals.isEmpty()) return
    val c = Nt.colors
    val incomeColor = c.green
    val expenseColor = c.red
    val grid = c.separator
    val maxValue = totals.maxOf { maxOf(it.income, it.expense) }.coerceAtLeast(1L)
    val selected = totals.firstOrNull { it.monthStart == selectedMonth } ?: totals.last()

    SectionHeader("Grafik ${totals.size} bulan")
    Card {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LegendDot(expenseColor, "Pengeluaran")
                Spacer(Modifier.width(14.dp))
                LegendDot(incomeColor, "Pemasukan")
            }
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .pointerInput(totals) {
                        detectTapGestures { offset ->
                            val slot = size.width.toFloat() / totals.size
                            val index = (offset.x / slot).toInt().coerceIn(0, totals.size - 1)
                            onSelect(totals[index].monthStart)
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxWidth().height(130.dp)) {
                    val n = totals.size
                    val slot = size.width / n
                    val barW = (slot * 0.26f).coerceAtMost(18.dp.toPx())
                    val gap = 3.dp.toPx()
                    val radius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    val minH = 2.dp.toPx()
                    listOf(0.5f, 1f).forEach { f ->
                        val y = size.height * (1f - f)
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.5f)
                    totals.forEachIndexed { i, t ->
                        val alpha = if (t.monthStart == selected.monthStart) 1f else 0.4f
                        val cx = slot * i + slot / 2f
                        val hE = if (t.expense > 0) (size.height * t.expense / maxValue).coerceAtLeast(minH) else 0f
                        val hI = if (t.income > 0) (size.height * t.income / maxValue).coerceAtLeast(minH) else 0f
                        if (hE > 0f) drawRoundRect(
                            expenseColor.copy(alpha = alpha),
                            topLeft = Offset(cx - barW - gap / 2f, size.height - hE),
                            size = Size(barW, hE),
                            cornerRadius = radius
                        )
                        if (hI > 0f) drawRoundRect(
                            incomeColor.copy(alpha = alpha),
                            topLeft = Offset(cx + gap / 2f, size.height - hI),
                            size = Size(barW, hI),
                            cornerRadius = radius
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                totals.forEach { t ->
                    val isSel = t.monthStart == selected.monthStart
                    Text(
                        Fmt.capitalized(Fmt.monthShort(t.monthStart)),
                        fontSize = Nt.size.caption,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSel) c.label else c.secondaryLabel,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            val avgExpense = totals.map { it.expense }.filter { it > 0 }.let { if (it.isEmpty()) 0L else it.sum() / it.size }
            Text(
                "${Fmt.capitalized(Fmt.monthName(selected.monthStart))}: keluar ${fmtMoney(selected.expense)}, masuk ${fmtMoney(selected.income)}." +
                    (if (avgExpense > 0) " Rata-rata pengeluaran ${fmtMoney(avgExpense)}/bulan." else ""),
                fontSize = Nt.size.footnote,
                color = c.secondaryLabel
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, fontSize = Nt.size.caption, color = Nt.colors.secondaryLabel)
    }
}

/** Diagram donat kategori + 4 kategori terbesar. */
@Composable
internal fun CategoryDonutCard(items: List<Pair<String, Long>>, type: TxType) {
    if (items.isEmpty()) return
    val c = Nt.colors
    val colors = items.map { categoryStyle(it.first, type).second }
    val total = items.sumOf { it.second }.coerceAtLeast(1L)
    val track = c.fill
    Card(Modifier.padding(bottom = 8.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(116.dp)) {
                    val stroke = 18.dp.toPx()
                    val inset = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    var start = -90f
                    items.forEachIndexed { i, (_, v) ->
                        val sweep = 360f * v / total
                        val gapDeg = if (items.size > 1) 1.5f else 0f
                        drawArc(
                            colors[i], start + gapDeg / 2f, (sweep - gapDeg).coerceAtLeast(0.5f), false,
                            Offset(inset, inset), arcSize, style = Stroke(stroke)
                        )
                        start += sweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Total", fontSize = Nt.size.tiny, color = c.secondaryLabel)
                    Text(
                        maskOr(compactAmount(total)),
                        fontSize = Nt.size.small,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.take(4).forEachIndexed { i, (name, v) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(colors[i]))
                        Spacer(Modifier.width(6.dp))
                        Text(name, fontSize = Nt.size.footnote, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("${(100.0 * v / total).toInt()}%", fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    }
                }
                if (items.size > 4) {
                    Text("+${items.size - 4} kategori lain", fontSize = Nt.size.caption, color = c.tertiaryLabel)
                }
            }
        }
    }
}

/** 1.250.000 -> "Rp1,25 jt"; 850.000 -> "Rp850 rb". */
internal fun compactAmount(amount: Long): String {
    val abs = kotlin.math.abs(amount)
    val sign = if (amount < 0) "-" else ""
    fun one(v: Double): String {
        val s = String.format(java.util.Locale("id", "ID"), "%.2f", v).trimEnd('0').trimEnd(',')
        return s
    }
    return when {
        abs >= 1_000_000_000L -> "${sign}Rp${one(abs / 1_000_000_000.0)} M"
        abs >= 1_000_000L -> "${sign}Rp${one(abs / 1_000_000.0)} jt"
        abs >= 10_000L -> "${sign}Rp${abs / 1_000} rb"
        else -> Money.format(amount)
    }
}

// ------------------------------------------------------- Transaksi rutin

private fun repeatShort(type: RepeatType): String = when (type) {
    RepeatType.DAILY -> "Harian"
    RepeatType.WEEKLY -> "Mingguan"
    RepeatType.MONTHLY -> "Bulanan"
    RepeatType.YEARLY -> "Tahunan"
    RepeatType.NONE -> "Sekali"
}

internal fun recurringIsDue(item: RecurringTx, now: Long): Boolean =
    item.enabled && !item.autoLog && item.nextDueAt <= now

@Composable
internal fun RecurringSection(
    items: List<RecurringTx>,
    onOpen: (RecurringTx) -> Unit,
    onLog: (RecurringTx) -> Unit,
    onAdd: () -> Unit,
    onShowAll: () -> Unit
) {
    val c = Nt.colors
    val now = System.currentTimeMillis()
    val active = items.filter { it.enabled }.sortedBy { it.nextDueAt }
    HeaderWithAction(
        "Transaksi rutin",
        if (items.isEmpty()) null else "Semua (${items.size})",
        onShowAll
    )
    Card {
        if (active.isEmpty()) {
            NtRow(
                title = if (items.isEmpty()) "Tambah tagihan atau langganan" else "Semua transaksi rutin dijeda",
                subtitle = if (items.isEmpty()) "Kos, pulsa, internet, langganan, gaji. Diingatkan sebelum jatuh tempo." else null,
                icon = Icons.Filled.EventRepeat,
                iconColor = c.teal,
                chevron = true,
                onClick = if (items.isEmpty()) onAdd else onShowAll
            )
        } else {
            active.take(4).forEachIndexed { index, item ->
                if (index > 0) SectionDivider(59.dp)
                RecurringRow(item, now, onOpen = { onOpen(item) }, onLog = { onLog(item) })
            }
            val monthly = active.filter { it.txType == TxType.EXPENSE }.sumOf { RecurringMath.monthlyEquivalent(it) }
            if (monthly > 0) {
                SectionDivider()
                Text(
                    "Tagihan rutin ±${fmtMoney(monthly)} per bulan",
                    fontSize = Nt.size.footnote,
                    color = c.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
internal fun RecurringRow(item: RecurringTx, now: Long, onOpen: () -> Unit, onLog: () -> Unit) {
    val c = Nt.colors
    val (icon, color) = categoryStyle(item.category, item.txType)
    val due = recurringIsDue(item, now)
    Row(
        Modifier
            .fillMaxWidth()
            .rowClick(onClick = onOpen)
            .heightIn(min = 58.dp)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquare(icon, if (item.enabled) color else c.gray)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.name.ifBlank { item.category.ifBlank { "Transaksi rutin" } },
                fontSize = Nt.size.body,
                color = if (item.enabled) c.label else c.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val whenText = when {
                !item.enabled -> "Dijeda"
                due -> "Jatuh tempo " + Fmt.relativeDay(item.nextDueAt)
                else -> repeatShort(item.repeatType) + " · " + Fmt.capitalized(Fmt.relativeDay(item.nextDueAt)) +
                    (if (item.autoLog) " · otomatis" else "")
            }
            Text(
                whenText,
                fontSize = Nt.size.footnote,
                color = if (due) c.orange else c.secondaryLabel,
                fontWeight = if (due) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (item.txType == TxType.INCOME) "+" else if (item.txType == TxType.EXPENSE) "-" else "") + fmtMoney(item.amount),
                fontSize = Nt.size.body,
                fontWeight = FontWeight.Medium,
                color = amountColor(item.txType)
            )
            if (due) {
                Text(
                    "Catat",
                    color = Nt.colors.onTint,
                    fontSize = Nt.size.footnote,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(top = 3.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .bounceClick(onClick = onLog)
                        .padding(horizontal = 12.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecurringListSheet(
    items: List<RecurringTx>,
    onOpen: (RecurringTx) -> Unit,
    onLog: (RecurringTx) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    val now = System.currentTimeMillis()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = "Transaksi Rutin",
                    cancelText = "Tutup",
                    confirmText = "Tambah",
                    onCancel = onDismiss,
                    onConfirm = onAdd
                )
                if (items.isEmpty()) {
                    NtSection {
                        NtRow("Belum ada transaksi rutin", subtitle = "Ketuk Tambah untuk membuat tagihan atau langganan.")
                    }
                } else {
                    NtSection(
                        footer = "Yang \"otomatis\" langsung dicatat saat jatuh tempo. Yang lain diingatkan, lalu ketuk Catat setelah dibayar."
                    ) {
                        items.forEachIndexed { index, item ->
                            if (index > 0) SectionDivider(59.dp)
                            RecurringRow(item, now, onOpen = { onOpen(item) }, onLog = { onLog(item) })
                        }
                    }
                }
            }
        }
    }
}

private val RemindOptions = listOf(
    RecurringTx.NO_REMINDER to "Tanpa pengingat",
    0 to "Hari H, 09.00",
    1 to "1 hari sebelumnya",
    2 to "2 hari sebelumnya",
    3 to "3 hari sebelumnya",
    7 to "1 minggu sebelumnya"
)

private val RecurringRepeatOptions = listOf(
    RepeatType.MONTHLY to "Setiap bulan",
    RepeatType.WEEKLY to "Setiap minggu",
    RepeatType.YEARLY to "Setiap tahun",
    RepeatType.DAILY to "Setiap hari"
)

/**
 * Lembar tambah/edit transaksi rutin. [prefill] dipakai untuk "Jadikan rutin"
 * dari transaksi yang sudah ada (belum tersimpan, id 0).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecurringEditorSheet(
    initial: RecurringTx?,
    wallets: List<String>,
    categoriesFor: (TxType) -> List<String>,
    onDismiss: () -> Unit,
    onSave: (RecurringTx) -> Unit,
    onDelete: (RecurringTx) -> Unit,
    onLogNow: (RecurringTx) -> Unit,
    onSkip: (RecurringTx) -> Unit
) {
    val c = Nt.colors
    val isNew = initial == null || initial.id == 0L
    val defaultDue = remember {
        java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 9)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var type by rememberSaveable { mutableStateOf(initial?.txType ?: TxType.EXPENSE) }
    var amountField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(formatAmountField(initial?.amount?.toString() ?: ""))
    }
    var category by rememberSaveable { mutableStateOf(initial?.category?.ifBlank { null } ?: "Tagihan") }
    var wallet by rememberSaveable { mutableStateOf(initial?.wallet?.ifBlank { null } ?: "Bank") }
    var toWallet by rememberSaveable { mutableStateOf(initial?.toWallet?.ifBlank { null } ?: "GoPay") }
    var repeat by rememberSaveable { mutableStateOf(initial?.repeatType?.takeIf { it != RepeatType.NONE } ?: RepeatType.MONTHLY) }
    var due by rememberSaveable { mutableStateOf(initial?.nextDueAt ?: defaultDue) }
    var remind by rememberSaveable { mutableStateOf(initial?.remindDaysBefore ?: 1) }
    var autoLog by rememberSaveable { mutableStateOf(initial?.autoLog ?: false) }
    var enabled by rememberSaveable { mutableStateOf(initial?.enabled ?: true) }
    var prompt by remember { mutableStateOf<String?>(null) }

    val amount = Money.parseInput(amountField.text) ?: 0L
    val valid = amount > 0L && (type != TxType.TRANSFER || wallet.trim() != toWallet.trim())
    val now = System.currentTimeMillis()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
                    title = if (isNew) "Transaksi Rutin Baru" else "Transaksi Rutin",
                    confirmText = if (isNew) "Tambah" else "Simpan",
                    confirmEnabled = valid,
                    onCancel = onDismiss,
                    onConfirm = {
                        val base = initial ?: RecurringTx(name = "", amount = amount, anchorAt = due, nextDueAt = due)
                        val scheduleChanged = base.nextDueAt != due || base.repeatType != repeat || isNew
                        onSave(
                            base.copy(
                                name = name.trim(),
                                type = type.name,
                                amount = amount,
                                category = category.trim(),
                                wallet = wallet.trim(),
                                toWallet = if (type == TxType.TRANSFER) toWallet.trim() else "",
                                repeat = repeat.name,
                                anchorAt = if (scheduleChanged) due else base.anchorAt,
                                nextDueAt = due,
                                remindDaysBefore = remind,
                                autoLog = autoLog,
                                enabled = enabled
                            )
                        )
                    }
                )

                NtSegmented(
                    options = listOf("Pengeluaran", "Pemasukan", "Transfer"),
                    selected = TxType.entries.indexOf(type),
                    onSelect = { index ->
                        val next = TxType.entries[index]
                        if (next != type) {
                            type = next
                            if (category !in categoriesFor(next)) category = FinanceCatalog.defaultCategory(next)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 4.dp)
                )

                NtSection {
                    CellTextField(name, { name = it.take(60) }, "Nama (mis. Kos, Netflix, Gaji)")
                    SectionDivider()
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rp", fontSize = Nt.size.title, fontWeight = FontWeight.SemiBold, color = c.secondaryLabel)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (amountField.text.isEmpty()) Text("0", fontSize = Nt.size.title, fontWeight = FontWeight.SemiBold, color = c.tertiaryLabel)
                            BasicTextField(
                                value = amountField,
                                onValueChange = { amountField = formatAmountField(it.text, amountField) },
                                singleLine = true,
                                textStyle = TextStyle(fontSize = Nt.size.title, fontWeight = FontWeight.SemiBold, color = c.label),
                                cursorBrush = SolidColor(c.accent),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                SectionHeader("Kategori")
                val options = (categoriesFor(type) + listOf(category)).filter { it.isNotBlank() }.distinct()
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(options, key = { it }) { opt ->
                        NtChip(opt, selected = opt == category, onClick = { category = opt })
                    }
                    item(key = NEW_ITEM) {
                        NtChip("+ Kategori", selected = false, onClick = { prompt = "category" })
                    }
                }

                NtSection {
                    val walletOptions = (wallets + listOf(wallet, toWallet)).filter { it.isNotBlank() }.distinct()
                        .map { it to it } + (NEW_ITEM to "Dompet baru…")
                    MenuPickerRow(
                        title = if (type == TxType.TRANSFER) "Dari dompet" else "Dompet",
                        value = wallet,
                        options = walletOptions,
                        onPick = { if (it == NEW_ITEM) prompt = "wallet" else wallet = it },
                        icon = walletIcon(wallet).first,
                        iconColor = walletIcon(wallet).second
                    )
                    if (type == TxType.TRANSFER) {
                        SectionDivider(59.dp)
                        MenuPickerRow(
                            title = "Ke dompet",
                            value = toWallet,
                            options = walletOptions,
                            onPick = { if (it == NEW_ITEM) prompt = "toWallet" else toWallet = it },
                            icon = walletIcon(toWallet).first,
                            iconColor = walletIcon(toWallet).second
                        )
                    }
                }

                NtSection(header = "Jadwal") {
                    MenuPickerRow(
                        title = "Ulangi",
                        value = RecurringRepeatOptions.first { it.first == repeat }.second,
                        options = RecurringRepeatOptions,
                        onPick = { repeat = it },
                        icon = Icons.Filled.Autorenew,
                        iconColor = c.gray
                    )
                    SectionDivider(59.dp)
                    DateTimeRows("Jatuh tempo", due, { due = it })
                    SectionDivider(59.dp)
                    MenuPickerRow(
                        title = "Ingatkan",
                        value = RemindOptions.firstOrNull { it.first == remind }?.second ?: "${remind} hari sebelumnya",
                        options = RemindOptions,
                        onPick = { remind = it },
                        icon = Icons.Filled.NotificationsActive,
                        iconColor = c.red
                    )
                }

                NtSection(
                    footer = if (autoLog) "Saat jatuh tempo, transaksi langsung masuk catatan keuangan (cocok untuk langganan yang ditagih otomatis)."
                    else "Saat jatuh tempo kamu diingatkan, lalu ketuk Catat setelah benar-benar dibayar."
                ) {
                    NtRow(
                        title = "Catat otomatis",
                        icon = Icons.Filled.Bolt,
                        iconColor = c.orange,
                        trailing = { NtSwitch(autoLog, { autoLog = it }) }
                    )
                    if (!isNew) {
                        SectionDivider(59.dp)
                        NtRow(
                            title = "Aktif",
                            icon = Icons.Filled.PowerSettingsNew,
                            iconColor = c.green,
                            trailing = { NtSwitch(enabled, { enabled = it }) }
                        )
                    }
                }

                if (!isNew && initial != null && initial.enabled) {
                    // v1.9: "Catat" dan "Lewati" memakai data yang tersimpan, jadi
                    // dinonaktifkan selama ada perubahan yang belum disimpan.
                    val dirty = amount != initial.amount || type != initial.txType ||
                        due != initial.nextDueAt || repeat != initial.repeatType ||
                        name.trim() != initial.name.trim() ||
                        category.trim() != (initial.category.ifBlank { "Tagihan" }).trim() ||
                        wallet.trim() != (initial.wallet.ifBlank { "Bank" }).trim()
                    NtSection(
                        footer = if (dirty) "Simpan perubahan dulu sebelum mencatat atau melewati jatuh tempo."
                        else "Jatuh tempo berikutnya: ${Fmt.mediumDate(initial.nextDueAt)}." +
                            (if (initial.lastLoggedAt > 0) " Terakhir dicatat ${Fmt.relativeDay(initial.lastLoggedAt)}." else "")
                    ) {
                        NtActionRow(
                            if (recurringIsDue(initial, now)) "Catat sekarang" else "Catat sekarang (lebih awal)",
                            color = if (dirty) c.tertiaryLabel else c.accent
                        ) {
                            if (!dirty) onLogNow(initial)
                        }
                        SectionDivider()
                        NtActionRow("Lewati jatuh tempo ini", color = if (dirty) c.tertiaryLabel else c.accent) {
                            if (!dirty) onSkip(initial)
                        }
                    }
                }

                if (!isNew && initial != null) {
                    NtSection {
                        NtActionRow("Hapus Transaksi Rutin", color = c.red, centered = true) { onDelete(initial) }
                    }
                }
            }
        }
    }

    prompt?.let { target ->
        TextPromptDialog(
            title = if (target == "category") "Kategori baru" else "Dompet baru",
            placeholder = if (target == "category") "Nama kategori" else "Mis. BCA, Jago, SeaBank",
            onDismiss = { prompt = null },
            onDone = { text ->
                when (target) {
                    "category" -> category = text
                    "wallet" -> wallet = text
                    else -> toWallet = text
                }
                prompt = null
            }
        )
    }
}
