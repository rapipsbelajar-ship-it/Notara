package com.notara.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Budget
import com.notara.app.data.Debt
import com.notara.app.data.DebtMath
import com.notara.app.data.DebtPayment
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.Money
import com.notara.app.data.ReceiptParser
import com.notara.app.data.RecurringMath
import com.notara.app.data.RecurringTx
import com.notara.app.data.RepeatType
import com.notara.app.data.SavingsDeposit
import com.notara.app.data.SavingsGoal
import com.notara.app.data.SavingsMath
import com.notara.app.data.TxType
import com.notara.app.finance.FinanceUiPrefs
import com.notara.app.finance.OnlineRates
import com.notara.app.finance.PlusMode
import com.notara.app.ui.aurora.BalanceHero
import com.notara.app.ui.aurora.WalletStage
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionFooter
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.groupedCell
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.topDivider

/** Semua data tab Keuangan untuk satu bulan, sudah dihitung. */
@Immutable
class FinanceData(
    val loaded: Boolean,
    val txs: List<FinanceTx>,
    val month: Long,
    val budgets: List<Budget>,
    val recurring: List<RecurringTx>,
    val goals: List<SavingsGoal>,
    val deposits: List<SavingsDeposit>,
    val debts: List<Debt>,
    val debtPayments: List<DebtPayment>
) {
    val monthEnd = FinanceMath.addMonths(month, 1)
    val confirmed = txs.filter { !it.pending }
    val pending = txs.filter { it.pending }.sortedByDescending { it.occurredAt }
    val summary = FinanceMath.summary(confirmed, month, monthEnd)
    val balance = FinanceMath.balance(confirmed)
    val daily = FinanceMath.dailyExpense(confirmed, month)
    val walletCardList = walletCards(confirmed, month, monthEnd)
    val monthTxs = confirmed.filter { it.occurredAt in month until monthEnd }.sortedByDescending { it.occurredAt }
    val budgetStatus = FinanceMath.budgetStatus(confirmed, budgets, month)
    val monthlyTotals = FinanceMath.monthlyTotals(confirmed, month, 6)
    val goalProgress = System.currentTimeMillis().let { now -> goals.map { SavingsMath.progress(it, deposits, now) } }
    val debtStatus = System.currentTimeMillis().let { now -> debts.map { DebtMath.status(it, debtPayments, now) } }

    val knownWallets = (FinanceCatalog.wallets + txs.flatMap { listOf(it.wallet, it.toWallet) }).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    private val categoryMap = TxType.entries.associateWith { type ->
        (FinanceCatalog.categoriesFor(type) + txs.filter { it.txType == type }.map { it.category.trim() }).filter { it.isNotEmpty() }.distinct()
    }
    fun categories(type: TxType): List<String> = categoryMap[type].orEmpty()
}

@Composable
private fun rememberFinanceData(vm: FinanceViewModel): FinanceData {
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val recurring by vm.recurring.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val deposits by vm.deposits.collectAsStateWithLifecycle()
    val debts by vm.debts.collectAsStateWithLifecycle()
    val payments by vm.debtPayments.collectAsStateWithLifecycle()
    // Dihitung ulang hanya bila datanya berubah, bukan setiap kali layar disusun ulang.
    return remember(txs, month, budgets, recurring, goals, deposits, debts, payments) {
        FinanceData(txs != null, txs.orEmpty(), month, budgets, recurring, goals, deposits, debts, payments)
    }
}

/**
 * Tab Keuangan. v2.9: dibagi tiga supaya halaman utamanya hanya saldo dan catatan:
 * Catatan (saldo, dompet, transaksi), Rencana (anggaran, rutin, tabungan, utang), dan Analisis.
 * Semua data lokal di database terenkripsi; tidak ada koneksi ke e-wallet.
 */
@Composable
fun FinanceScreen(
    vm: FinanceViewModel,
    bottomPadding: Dp,
    createRequest: Int,
    onCreateHandled: () -> Unit,
    // v1.9: jenis transaksi baru dari widget catat cepat.
    createType: TxType = TxType.EXPENSE,
    onOpenNotificationAccess: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onSearch: () -> Unit = {},
    onScanReceipt: (ReceiptSource) -> Unit = {},
    receiptResult: ReceiptParser.Result? = null,
    onReceiptHandled: () -> Unit = {},
    onExportReport: (Long, ReportFormat) -> Unit = { _, _ -> },
    openTxRequest: FinanceTx? = null,
    onOpenTxHandled: () -> Unit = {},
    createFromFinance: Boolean = false
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val autoLog by vm.autoLogEnabled.collectAsStateWithLifecycle()
    val sources by vm.autoLogSources.collectAsStateWithLifecycle()
    val access by vm.accessGranted.collectAsStateWithLifecycle()
    val uiVersion by FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    var hideAmounts by remember(uiVersion) { mutableStateOf(FinanceUiPrefs.hideAmounts(context)) }
    // Perbarui state presentasi langsung; jangan menunggu listener preferensi atau menghitung ulang keuangan.
    fun toggleAmounts() {
        hideAmounts = !hideAmounts
        FinanceUiPrefs.setHideAmounts(context, hideAmounts)
    }
    // v2.7: satu tombol tambah saja. + di menu bawah, atau + di kanan atas bila yang bawah dimatikan.
    val plusHidden = remember(uiVersion) { FinanceUiPrefs.plusMode(context) == PlusMode.HIDDEN }
    val d = rememberFinanceData(vm)
    val sheets = rememberFinanceSheets()
    val returned = rememberWalletReturn(vm)

    LaunchedEffect(receiptResult) {
        if (receiptResult != null) {
            sheets.creating = null; sheets.edit(null); sheets.createWallet = null
            sheets.scanned = receiptResult
            onReceiptHandled()
        }
    }
    LaunchedEffect(openTxRequest) {
        if (openTxRequest != null) {
            sheets.creating = null; sheets.scanned = null
            sheets.edit(openTxRequest)
            onOpenTxHandled()
        }
    }

    var view by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf<TxType?>(null) }
    var showAll by rememberSaveable(d.month) { mutableStateOf(false) }
    var period by rememberSaveable { mutableStateOf(FinanceMath.Period.MONTH) }
    val isCurrentMonth = d.month == FinanceMath.monthStart(System.currentTimeMillis())
    val rates = rememberRates(uiVersion)
    val look = Nt.colors
    // Simpan urutan di tingkat layar, bukan item LazyColumn: + tetap memilih dompet
    // depan meskipun kartu sudah digulir keluar atau pengguna kembali ke halaman ini.
    var savedWalletOrder by rememberSaveable { mutableStateOf("") }
    val walletOrder = remember(d.walletCardList, savedWalletOrder) {
        val names = d.walletCardList.sortedByDescending { it.balance }.map { it.name }
        val kept = savedWalletOrder.split('\n').filter { it in names }
        names.asReversed().filter { it !in kept } + kept
    }
    val activeWallet = walletOrder.lastOrNull().takeIf { look.aurora && view == 0 }
    fun record(type: TxType, contextual: Boolean) {
        sheets.createWallet = if (contextual) activeWallet else null
        sheets.creating = type
    }
    LaunchedEffect(createRequest) {
        if (createRequest > 0) {
            record(createType, createFromFinance)
            onCreateHandled()
        }
    }

    CompositionLocalProvider(LocalHideAmounts provides hideAmounts) {
        LargeTitleScreen(
            title = "Keuangan",
            bottomPadding = bottomPadding + 24.dp,
            trailing = {
                BarIconButton(Icons.Rounded.Search, "Cari di semua data", onClick = onSearch)
                if (plusHidden) BarIconButton(Icons.Rounded.Add, "Transaksi baru") { record(TxType.EXPENSE, contextual = true) }
            }
        ) {
            item(key = "views") {
                NtSegmented(listOf("Transaksi", "Rencana", "Analisis"), view, { view = it }, Modifier.padding(horizontal = Nt.space.sheet).padding(top = 6.dp))
            }
            val aurora = look.aurora
            // Gaya Cahaya: saldo dan kartunya di atas, lalu bulannya bersama angka-angka yang memang milik bulan itu.
            if (view == 2 || view == 0 && !aurora) item(key = "month") {
                MonthSwitcher(d.month, onShift = { haptics.tick(); vm.shiftMonth(it) }, onToday = { vm.showMonthOf(System.currentTimeMillis()) })
            }
            when (view) {
                0 -> {
                    if (aurora) {
                        item(key = "hero") {
                            BalanceHero(d.balance, d.walletCardList.size, d.summary.income - d.summary.expense, d.month, hideAmounts) {
                                haptics.tick()
                                toggleAmounts()
                            }
                        }
                        item(key = "stage") {
                            WalletStage(
                                d.walletCardList, d.confirmed, hideAmounts, walletOrder,
                                onFront = { name -> savedWalletOrder = (walletOrder - name + name).joinToString("\n") },
                                onTransfer = { sheets.createWallet = it; sheets.creating = TxType.TRANSFER },
                                onScan = { sheets.showReceiptSource = true }, onHistory = { sheets.walletDetail = it }
                            )
                        }
                    } else item(key = "summary") {
                        MonthSummary(d.balance, d.walletCardList.size, d.summary, d.daily, d.month, hideAmounts) {
                            haptics.tick()
                            toggleAmounts()
                        }
                    }
                    if (!aurora) item(key = "actions") {
                        // Di layar sempit atau huruf besar ikonnya mengalah supaya kedua tulisan tetap utuh dan sama besar.
                        val roomy = LocalConfiguration.current.let { it.screenWidthDp / it.fontScale >= 340f }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            NtFilledButton("Pindah saldo", Modifier.weight(1f), compact = true, quiet = true, icon = Icons.Rounded.SwapHoriz.takeIf { roomy }) { sheets.creating = TxType.TRANSFER }
                            NtFilledButton("Scan struk", Modifier.weight(1f), compact = true, quiet = true, icon = Icons.Rounded.CameraAlt.takeIf { roomy }) { sheets.showReceiptSource = true }
                        }
                    }
                    pendingItems(d.pending, sheets) { haptics.success(); vm.confirm(it) }
                    val from = returned.name
                    // Baru kembali dari e-wallet dan belum ada yang tercatat otomatis.
                    if (returned.show && from.isNotEmpty() && d.txs.none { it.isAuto && it.createdAt >= returned.at }) item(key = "wallet-return") {
                        WalletReturnCard(
                            wallet = from,
                            onLog = { returned.clear(); sheets.createWallet = from; sheets.creating = TxType.EXPENSE },
                            onDismiss = returned::clear
                        )
                    }
                    if (aurora) {
                        item(key = "month") {
                            Column(Modifier.padding(top = 20.dp)) {
                                MonthSwitcher(d.month, onShift = { haptics.tick(); vm.shiftMonth(it) }, onToday = { vm.showMonthOf(System.currentTimeMillis()) })
                                MonthFlows(d.summary, d.daily, d.month, Modifier.padding(horizontal = Nt.space.page).padding(top = 4.dp))
                            }
                        }
                    }
                    if (d.walletCardList.isNotEmpty()) {
                        if (!aurora) item(key = "wallets-h") { PageHeader("Dompet") }
                        if (!aurora) item(key = "wallets") { WalletStack(d.walletCardList, onOpen = { haptics.tap(); sheets.walletDetail = it }) }
                        if (d.confirmed.none { it.category == "Saldo awal" }) item(key = "wallets-f") {
                            SectionFooter("Saldonya beda dari yang asli? Catat selisihnya sebagai pemasukan \"Saldo awal\".")
                        }
                    }
                    transactionItems(d, filter, showAll, sheets, onFilter = { filter = it }, onShowAll = { showAll = true })
                    item(key = "wallet-apps") {
                        WalletLaunchSection(onOpened = returned::opened, onLog = { name -> sheets.createWallet = name; sheets.creating = TxType.EXPENSE })
                    }
                    item(key = "autolog") {
                        NtSection {
                            NtRow(
                                title = "Catat otomatis dari notifikasi",
                                subtitle = when {
                                    !autoLog -> "Transaksi e-wallet terisi sendiri, kamu tinggal mengecek"
                                    !access -> "Notara belum diizinkan membaca notifikasi"
                                    else -> null
                                },
                                value = if (autoLog && access) "Menyala" else null,
                                icon = Icons.Rounded.NotificationsActive, iconColor = if (autoLog && !access) Nt.colors.orange else Nt.colors.secondaryLabel,
                                chevron = true, onClick = { sheets.showAutoLog = true }
                            )
                        }
                    }
                }
                1 -> {
                    item(key = "budgets") { BudgetSection(d.budgetStatus, isCurrentMonth, onManage = { sheets.showBudgets = true }) }
                    item(key = "recurring") {
                        RecurringSection(
                            items = d.recurring, onOpen = { sheets.openRecurring(it) }, onLog = { haptics.success(); vm.logRecurringNow(it) },
                            onAdd = { sheets.openRecurring(null) }, onShowAll = { sheets.showRecurringList = true }
                        )
                    }
                    item(key = "savings") {
                        SavingsSection(
                            items = d.goalProgress, onOpen = { sheets.goalDetailId = it.id }, onDeposit = { haptics.tap(); sheets.goalDepositId = it.id },
                            onAdd = { sheets.goalEditorId = 0L }, onShowAll = { sheets.showGoalList = true }
                        )
                    }
                    item(key = "debts") {
                        DebtSection(
                            items = d.debtStatus, onOpen = { sheets.debtDetailId = it.id }, onPay = { haptics.tap(); sheets.debtPayId = it.id },
                            onAdd = { sheets.debtEditorId = 0L }, onShowAll = { sheets.showDebtList = true }
                        )
                    }
                }
                else -> analysisItems(d, period, rates, onMonth = { haptics.tick(); vm.showMonthOf(it) }, onPeriod = { haptics.tick(); period = it }, onReport = { sheets.showReport = true })
            }
        }
    }
    FinanceSheetHost(sheets, d, vm, hideAmounts, autoLog, sources, access, onScanReceipt, onExportReport, onOpenNotificationAccess, onOpenAppInfo)
}

/** Transaksi dari notifikasi yang menunggu dicek. */
private fun LazyListScope.pendingItems(pending: List<FinanceTx>, sheets: FinanceSheets, onConfirm: (FinanceTx) -> Unit) {
    if (pending.isEmpty()) return
    item(key = "pending-h") { PageHeader("Perlu dicek", detail = pending.size.toString()) }
    itemsIndexed(pending, key = { _, t -> "p${t.id}" }) { index, tx ->
        PendingRow(
            tx = tx, modifier = Modifier.animateItem().groupedCell(index, pending.size, dividerInset = 58.dp),
            onConfirm = { onConfirm(tx) }, onEdit = { sheets.edit(tx) },
            // v1.9: geser penuh tidak langsung membuang; minta konfirmasi dulu.
            onDelete = { sheets.pendingDelete = tx }
        )
    }
    item(key = "pending-f") { SectionFooter("Ketuk untuk memeriksa, centang untuk menyimpan.") }
}

private const val FEW_TX = 12

/** Transaksi bulan ini per hari. Yang tampil dulu hanya [FEW_TX] terbaru. */
private fun LazyListScope.transactionItems(
    d: FinanceData, filter: TxType?, showAll: Boolean, sheets: FinanceSheets, onFilter: (TxType?) -> Unit, onShowAll: () -> Unit
) {
    if (!d.loaded) return
    item(key = "tx-h") { PageHeader("Transaksi", detail = if (d.monthTxs.isEmpty()) null else d.monthTxs.size.toString()) }
    if (d.monthTxs.isEmpty()) {
        item(key = "empty") {
            EmptyState(
                if (d.txs.isEmpty()) "Belum ada transaksi" else "Tidak ada transaksi bulan ini",
                "Ketuk + untuk mencatat transaksi. Cukup nominalnya, sisanya bisa diisi nanti."
            )
        }
        return
    }
    item(key = "tx-filter") {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(null to "Semua", TxType.EXPENSE to "Keluar", TxType.INCOME to "Masuk", TxType.TRANSFER to "Pindah saldo").forEach { (t, label) ->
                NtChip(label, filter == t, { onFilter(t) })
            }
        }
    }
    val shown = d.monthTxs.filter { filter == null || it.txType == filter }
    if (shown.isEmpty()) item(key = "tx-none") {
        Text("Tidak ada yang cocok bulan ini.", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 18.dp))
    }
    val part = if (showAll) shown else shown.take(FEW_TX)
    part.groupBy { Fmt.capitalized(Fmt.relativeDay(it.occurredAt)) }.forEach { (day, items) ->
        item(key = "d-$day") {
            SectionHeader(day) {
                val net = FinanceMath.dayNet(items)
                if (net != 0L) Text(fmtMoney(net, withSign = true), style = Nt.text.number, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel)
            }
        }
        itemsIndexed(items, key = { _, t -> "t${t.id}" }) { index, tx ->
            TxRow(
                tx = tx,
                modifier = Modifier.animateItem().then(if (index > 0) Modifier.topDivider(Nt.space.page + 44.dp) else Modifier),
                onOpen = { sheets.edit(tx) }, onDelete = { sheets.pendingDelete = tx }, onMakeRecurring = { sheets.openRecurring(recurringFrom(tx)) }
            )
        }
    }
    if (part.size < shown.size) item(key = "tx-more") {
        MoreLink("Tampilkan semua ${shown.size} transaksi", Modifier.padding(start = 12.dp, top = 6.dp), onClick = onShowAll)
    }
}

private fun recurringFrom(tx: FinanceTx): RecurringTx {
    val now = System.currentTimeMillis()
    val next = RecurringMath.occurrence(tx.occurredAt, RepeatType.MONTHLY, 1)
    return RecurringTx(
        name = tx.note.ifBlank { tx.category }, type = tx.type, amount = tx.amount, category = tx.category, wallet = tx.wallet, toWallet = tx.toWallet, anchorAt = 0L,
        nextDueAt = if (next < now) RecurringMath.nextAfter(tx.occurredAt, RepeatType.MONTHLY, now) ?: next else next
    )
}

private fun LazyListScope.analysisItems(
    d: FinanceData, period: FinanceMath.Period, rates: RatesState, onMonth: (Long) -> Unit, onPeriod: (FinanceMath.Period) -> Unit, onReport: () -> Unit
) {
    val spent = FinanceMath.categoryTotals(d.confirmed, TxType.EXPENSE, d.month, d.monthEnd)
    val earned = FinanceMath.categoryTotals(d.confirmed, TxType.INCOME, d.month, d.monthEnd)
    val any = d.monthlyTotals.any { it.income > 0 || it.expense > 0 }
    if (!any && d.loaded) item(key = "an-empty") { EmptyState("Belum ada yang bisa dihitung", "Grafik dan rincian muncul setelah ada transaksi.") }
    if (spent.isNotEmpty()) {
        item(key = "an-spent-h") { PageHeader("Uang keluar", detail = null) }
        item(key = "an-spent") { CategoryBreakdown(spent, TxType.EXPENSE) }
    }
    if (any) {
        item(key = "an-months-h") { PageHeader("Enam bulan terakhir") }
        item(key = "an-months") { MonthlyBars(d.monthlyTotals, d.month, onMonth) }
    }
    if (earned.isNotEmpty()) {
        item(key = "an-earned-h") { PageHeader("Uang masuk") }
        item(key = "an-earned") { CategoryBreakdown(earned, TxType.INCOME) }
    }
    item(key = "an-balance-h") { PageHeader("Saldo awal dan akhir") }
    item(key = "an-balance") {
        val range = FinanceMath.periodRange(period, d.month)
        val b = remember(d.confirmed, range) { FinanceMath.breakdown(d.confirmed, range.first, range.second) }
        BalanceBreakdown(b, period, range, onPeriod)
    }
    if (rates.on) {
        item(key = "an-rates-h") { PageHeader("Kurs") }
        item(key = "an-rates") { RatesBlock(rates.snapshot, rates.error, rates.loading, rates.refresh) }
    }
    item(key = "an-report") {
        NtSection {
            NtRow(
                title = "Laporan bulanan", subtitle = "Simpan ${Fmt.monthYear(d.month)} sebagai PDF atau Excel",
                icon = Icons.Rounded.PictureAsPdf, chevron = true, onClick = onReport
            )
        }
    }
}

/** E-wallet yang terakhir dibuka dari Notara, untuk menawarkan mencatat setelah kembali. */
internal class WalletReturn(
    name: androidx.compose.runtime.MutableState<String>, at: androidx.compose.runtime.MutableLongState, show: androidx.compose.runtime.MutableState<Boolean>
) {
    var name by name
    var at by at
    var show by show

    fun opened(wallet: String) { name = wallet; at = System.currentTimeMillis(); show = false }
    fun clear() { show = false; name = "" }
}

@Composable
private fun rememberWalletReturn(vm: FinanceViewModel): WalletReturn {
    val name = rememberSaveable { mutableStateOf("") }
    val at = rememberSaveable { mutableLongStateOf(0L) }
    val show = rememberSaveable { mutableStateOf(false) }
    val r = remember { WalletReturn(name, at, show) }
    // Izin akses notifikasi juga diubah di luar aplikasi: cek lagi setiap kembali.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshAccess()
        if (r.name.isNotEmpty() && r.at > 0L && System.currentTimeMillis() - r.at in 3_000L..(30 * 60_000L)) r.show = true
    }
    return r
}

private class RatesState(
    val on: Boolean, val snapshot: com.notara.app.data.RateSnapshot?, val error: String?, val loading: Boolean, val refresh: () -> Unit
)

@Composable
private fun rememberRates(uiVersion: Any): RatesState {
    val context = LocalContext.current
    val on = remember(uiVersion) { FinanceUiPrefs.onlineMode(context) }
    val snapshot = remember(uiVersion) { if (on) OnlineRates.snapshot(context) else null }
    val error = remember(uiVersion) { FinanceUiPrefs.ratesError(context) }
    var loading by remember { mutableStateOf(false) }
    var force by remember { mutableIntStateOf(0) }
    LaunchedEffect(on, force) {
        if (on) {
            loading = true
            OnlineRates.refresh(context, force = force > 0)
            loading = false
        }
    }
    return RatesState(on, snapshot, error, loading) { force++ }
}
