package com.notara.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Outbox
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.SavingsMath
import com.notara.app.data.DebtMath
import com.notara.app.data.SavingsGoal
import com.notara.app.data.SavingsDeposit
import com.notara.app.data.Debt
import com.notara.app.data.DebtPayment
import com.notara.app.data.DebtDirection
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.ReceiptParser
import androidx.compose.material.icons.filled.Search
import com.notara.app.data.RecurringMath
import com.notara.app.data.RecurringTx
import com.notara.app.data.RepeatType
import androidx.compose.material.icons.filled.EventRepeat
import com.notara.app.data.Money
import com.notara.app.data.TxType
import com.notara.app.data.WalletNotificationParser
import com.notara.app.ui.ios.SectionRadius
import com.notara.app.ui.ios.BarIconButton
import com.notara.app.ui.ios.EmptyState
import com.notara.app.ui.ios.IconSquare
import com.notara.app.ui.ios.InSheet
import com.notara.app.ui.ios.IosActionRow
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.IosChip
import com.notara.app.ui.ios.IosContextMenu
import com.notara.app.ui.ios.IosRow
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.IosSegmented
import com.notara.app.ui.ios.IosSwitch
import com.notara.app.ui.ios.LargeTitleScreen
import com.notara.app.ui.ios.MenuAction
import com.notara.app.ui.ios.SectionDivider
import com.notara.app.ui.ios.SectionHeader
import com.notara.app.ui.ios.SheetHeader
import com.notara.app.ui.ios.SwipeAction
import com.notara.app.ui.ios.SwipeRow
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.cellColor
import com.notara.app.ui.ios.groupedCell
import com.notara.app.ui.ios.rememberHaptics
import com.notara.app.ui.ios.rowClick

/*
 * Tab "Keuangan" (v1.5): catatan pemasukan & pengeluaran pribadi.
 * Ringkasan bulanan, saldo per dompet, pengeluaran per kategori, dan
 * transaksi e-wallet yang dicatat otomatis dari notifikasi ("perlu dicek").
 * Semua data lokal di database terenkripsi; tidak ada koneksi ke e-wallet.
 */

/** Ikon & warna per kategori/dompet (kategori buatan sendiri memakai ikon umum). */
@Composable
internal fun categoryStyle(category: String, type: TxType): Pair<ImageVector, Color> {
    val c = Ios.colors
    if (type == TxType.TRANSFER) return Icons.Filled.SwapHoriz to c.teal
    return when (category) {
        "Makan & minum" -> Icons.Filled.Restaurant to c.orange
        "Transportasi" -> Icons.Filled.DirectionsCar to c.blue
        "Belanja" -> Icons.Filled.ShoppingBag to c.pink
        "Tagihan" -> Icons.Filled.Receipt to c.red
        "Pulsa & data" -> Icons.Filled.PhoneAndroid to c.indigo
        "Hiburan" -> Icons.Filled.SportsEsports to c.purple
        "Kesehatan" -> Icons.Filled.LocalHospital to c.red
        "Pendidikan" -> Icons.Filled.School to c.indigo
        "Rumah" -> Icons.Filled.Home to c.teal
        "Kirim uang" -> Icons.Filled.Outbox to c.orange
        "Gaji" -> Icons.Filled.Work to c.green
        "Bonus" -> Icons.Filled.CardGiftcard to c.green
        "Terima uang" -> Icons.Filled.MoveToInbox to c.green
        "Penjualan" -> Icons.Filled.Storefront to c.green
        "Cashback" -> Icons.Filled.Redeem to c.green
        "Refund" -> Icons.Filled.Replay to c.green
        "Saldo awal" -> Icons.Filled.Savings to c.green
        else -> Icons.Filled.MoreHoriz to (if (type == TxType.INCOME) c.green else c.gray)
    }
}

@Composable
internal fun walletIcon(wallet: String): Pair<ImageVector, Color> {
    val c = Ios.colors
    return when (wallet) {
        "Tunai" -> Icons.Filled.Payments to c.green
        "Bank" -> Icons.Filled.AccountBalance to c.blue
        "GoPay" -> Icons.Filled.AccountBalanceWallet to c.green
        "OVO" -> Icons.Filled.AccountBalanceWallet to c.purple
        "DANA" -> Icons.Filled.AccountBalanceWallet to c.blue
        "ShopeePay" -> Icons.Filled.AccountBalanceWallet to c.orange
        "LinkAja" -> Icons.Filled.AccountBalanceWallet to c.red
        else -> Icons.Filled.AccountBalanceWallet to c.gray
    }
}

@Composable
internal fun amountColor(type: TxType): Color = when (type) {
    TxType.INCOME -> Ios.colors.green
    TxType.EXPENSE -> Ios.colors.label
    TxType.TRANSFER -> Ios.colors.secondaryLabel
}

private fun signedLabel(tx: FinanceTx): String = when (tx.txType) {
    TxType.INCOME -> "+" + Money.format(tx.amount)
    TxType.EXPENSE -> "-" + Money.format(tx.amount)
    TxType.TRANSFER -> Money.format(tx.amount)
}

private fun txTitle(tx: FinanceTx): String =
    tx.note.trim().ifBlank { tx.category.trim().ifBlank { tx.txType.label } }

private fun txSubtitle(tx: FinanceTx): String = buildString {
    if (tx.note.isNotBlank() && tx.category.isNotBlank()) append(tx.category).append(" · ")
    if (tx.txType == TxType.TRANSFER) {
        append(tx.wallet.ifBlank { "?" }).append(" → ").append(tx.toWallet.ifBlank { "?" })
    } else {
        append(tx.wallet.ifBlank { "Tanpa dompet" })
    }
    append(" · ").append(Fmt.time(tx.occurredAt))
}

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
    // v1.8
    onSearch: () -> Unit = {},
    onScanReceipt: (ReceiptSource) -> Unit = {},
    receiptResult: ReceiptParser.Result? = null,
    onReceiptHandled: () -> Unit = {},
    onExportReport: (Long, ReportFormat) -> Unit = { _, _ -> },
    openTxRequest: FinanceTx? = null,
    onOpenTxHandled: () -> Unit = {}
) {
    val c = Ios.colors
    val haptics = rememberHaptics()
    val txsOrNull by vm.transactions.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val autoLog by vm.autoLogEnabled.collectAsStateWithLifecycle()
    val sources by vm.autoLogSources.collectAsStateWithLifecycle()
    val access by vm.accessGranted.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val recurring by vm.recurring.collectAsStateWithLifecycle()
    // v1.9: target tabungan & utang piutang.
    val goals by vm.goals.collectAsStateWithLifecycle()
    val deposits by vm.deposits.collectAsStateWithLifecycle()
    val debts by vm.debts.collectAsStateWithLifecycle()
    val debtPayments by vm.debtPayments.collectAsStateWithLifecycle()
    val txs = txsOrNull.orEmpty()
    val goalProgress = remember(goals, deposits) {
        val now = System.currentTimeMillis()
        goals.map { SavingsMath.progress(it, deposits, now) }
    }
    val debtStatus = remember(debts, debtPayments) {
        val now = System.currentTimeMillis()
        debts.map { DebtMath.status(it, debtPayments, now) }
    }
    // Lembar yang terbuka disimpan sebagai id agar bertahan saat layar dibuat ulang.
    var goalDetailId by rememberSaveable { mutableStateOf(0L) }
    var goalEditorId by rememberSaveable { mutableStateOf(-1L) } // -1 tutup, 0 baru
    var goalDepositId by rememberSaveable { mutableStateOf(0L) }
    var goalWithdrawId by rememberSaveable { mutableStateOf(0L) }
    var showGoalList by rememberSaveable { mutableStateOf(false) }
    var pendingGoalDelete by remember { mutableStateOf<SavingsGoal?>(null) }
    var debtDetailId by rememberSaveable { mutableStateOf(0L) }
    var debtEditorId by rememberSaveable { mutableStateOf(-1L) }
    var debtPayId by rememberSaveable { mutableStateOf(0L) }
    var showDebtList by rememberSaveable { mutableStateOf(false) }
    var pendingDebtDelete by remember { mutableStateOf<Debt?>(null) }

    // Izin akses notifikasi diubah di luar aplikasi: cek lagi setiap kembali.
    // v1.7: e-wallet yang terakhir dibuka dari Notara (untuk kartu "Habis buka ...?").
    var walletLaunchName by rememberSaveable { mutableStateOf("") }
    var walletLaunchAt by rememberSaveable { mutableStateOf(0L) }
    var showWalletReturn by rememberSaveable { mutableStateOf(false) }
    var createWallet by rememberSaveable { mutableStateOf<String?>(null) }

    // v2.2: sembunyikan saldo, dompet kartu, rincian saldo, dan kurs Mode online.
    val context = androidx.compose.ui.platform.LocalContext.current
    val uiVersion by com.notara.app.finance.FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val hideAmounts = remember(uiVersion) { com.notara.app.finance.FinanceUiPrefs.hideAmounts(context) }
    // v2.7: satu tombol tambah saja. + di menu bawah, atau Catat di kartu saldo bila + dimatikan.
    val centerAdd = remember(uiVersion) { com.notara.app.finance.FinanceUiPrefs.centerAdd(context) }
    val onlineMode = remember(uiVersion) { com.notara.app.finance.FinanceUiPrefs.onlineMode(context) }
    val rates = remember(uiVersion) { com.notara.app.finance.OnlineRates.snapshot(context) }
    val ratesError = remember(uiVersion) { com.notara.app.finance.FinanceUiPrefs.ratesError(context) }
    var ratesLoading by remember { mutableStateOf(false) }
    var ratesForce by remember { mutableStateOf(0) }
    LaunchedEffect(onlineMode, ratesForce) {
        if (onlineMode) {
            ratesLoading = true
            com.notara.app.finance.OnlineRates.refresh(context, force = ratesForce > 0)
            ratesLoading = false
        }
    }
    var walletDetail by rememberSaveable { mutableStateOf<String?>(null) }
    var breakdownPeriod by rememberSaveable { mutableStateOf(FinanceMath.Period.MONTH) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshAccess()
        val since = System.currentTimeMillis() - walletLaunchAt
        if (walletLaunchName.isNotEmpty() && walletLaunchAt > 0L && since in 3_000L..(30 * 60_000L)) {
            showWalletReturn = true
        }
    }

    var filter by rememberSaveable { mutableStateOf(0) } // 0 semua, 1 keluar, 2 masuk
    // v1.9: lembar yang terbuka bertahan saat layar dibuat ulang (putar layar, ganti
    // tema, atau Notara ditutup sistem selagi kamu membuka e-wallet). Yang disimpan
    // id transaksinya, lalu dicari lagi dari data.
    var editingId by rememberSaveable { mutableStateOf(0L) }
    var editingFallback by remember { mutableStateOf<FinanceTx?>(null) }
    val editing: FinanceTx? = if (editingId == 0L) null
        else txsOrNull?.firstOrNull { it.id == editingId } ?: editingFallback?.takeIf { it.id == editingId }
    fun setEditing(value: FinanceTx?) {
        editingFallback = value
        editingId = value?.id ?: 0L
    }
    var creating by rememberSaveable { mutableStateOf<TxType?>(null) }
    var pendingDelete by remember { mutableStateOf<FinanceTx?>(null) }
    var showAutoLog by rememberSaveable { mutableStateOf(false) }
    // v1.6
    var showBudgets by rememberSaveable { mutableStateOf(false) }
    var showRecurringList by rememberSaveable { mutableStateOf(false) }
    var recurringEditor by remember { mutableStateOf<RecurringTx?>(null) }
    var recurringEditorOpen by remember { mutableStateOf(false) }
    var pendingRecurringDelete by remember { mutableStateOf<RecurringTx?>(null) }

    LaunchedEffect(createRequest) {
        if (createRequest > 0) {
            creating = createType
            onCreateHandled()
        }
    }

    // v1.8: hasil scan struk dan transaksi yang dibuka dari pencarian.
    var scanned by remember { mutableStateOf<ReceiptParser.Result?>(null) }
    var showReceiptSource by rememberSaveable { mutableStateOf(false) }
    var showReport by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(receiptResult) {
        if (receiptResult != null) {
            creating = null; setEditing(null); createWallet = null
            scanned = receiptResult
            onReceiptHandled()
        }
    }
    LaunchedEffect(openTxRequest) {
        if (openTxRequest != null) {
            creating = null; scanned = null
            setEditing(openTxRequest)
            onOpenTxHandled()
        }
    }

    // v1.9: hitungan dari semua transaksi hanya diulang bila datanya berubah,
    // bukan setiap kali layar disusun ulang (mis. saat lembar dibuka/mengetik).
    val monthEnd = FinanceMath.addMonths(month, 1)
    val confirmed = remember(txs) { txs.filter { !it.pending } }
    val pending = remember(txs) { txs.filter { it.pending }.sortedByDescending { it.occurredAt } }
    val summary = remember(confirmed, month) { FinanceMath.summary(confirmed, month, monthEnd) }
    val balance = remember(confirmed) { FinanceMath.balance(confirmed) }
    val shownTx = remember(confirmed, month, filter) {
        confirmed.filter { it.occurredAt in month until monthEnd }.filter {
            when (filter) {
                1 -> it.txType == TxType.EXPENSE
                2 -> it.txType == TxType.INCOME
                else -> true
            }
        }.sortedByDescending { it.occurredAt }
    }
    val shownGroups = remember(shownTx) { shownTx.groupBy { Fmt.capitalized(Fmt.relativeDay(it.occurredAt)) } }
    val walletCardList = remember(confirmed, month) { walletCards(confirmed, month, monthEnd) }
    val breakdownRange = FinanceMath.periodRange(breakdownPeriod, month)
    val breakdown = remember(confirmed, breakdownRange) { FinanceMath.breakdown(confirmed, breakdownRange.first, breakdownRange.second) }
    val categoryType = if (filter == 2) TxType.INCOME else TxType.EXPENSE
    val categories = remember(confirmed, categoryType, month) { FinanceMath.categoryTotals(confirmed, categoryType, month, monthEnd) }
    val isCurrentMonth = month == FinanceMath.monthStart(System.currentTimeMillis())
    val budgetStatus = remember(confirmed, budgets, month) { FinanceMath.budgetStatus(confirmed, budgets, month) }
    val monthlyTotals = remember(confirmed, month) { FinanceMath.monthlyTotals(confirmed, month, 6) }
    fun openRecurring(item: RecurringTx?) {
        showRecurringList = false
        recurringEditor = item
        recurringEditorOpen = true
    }

    val knownWallets = remember(txs) {
        (FinanceCatalog.wallets + txs.flatMap { listOf(it.wallet, it.toWallet) })
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
    val knownCategoryMap = remember(txs) {
        TxType.entries.associateWith { type ->
            (FinanceCatalog.categoriesFor(type) + txs.filter { it.txType == type }.map { it.category.trim() })
                .filter { it.isNotEmpty() }.distinct()
        }
    }
    fun knownCategories(type: TxType) = knownCategoryMap[type].orEmpty()

    androidx.compose.runtime.CompositionLocalProvider(LocalHideAmounts provides hideAmounts) {
    LargeTitleScreen(
        title = "Keuangan",
        plant = SectionPlant.FINANCE,
        subtitle = if (pending.isNotEmpty()) "${pending.size} transaksi perlu dicek" else "Saldo ${if (hideAmounts) "Rp $AmountMask" else Money.format(balance)}",
        bottomPadding = bottomPadding + 56.dp,
        trailing = {
            BarIconButton(Icons.Filled.Search, "Cari di semua data", onClick = onSearch)
            BarIconButton(
                Icons.Filled.Bolt,
                "Catat otomatis",
                tint = if (autoLog && access) c.accent else c.gray
            ) { showAutoLog = true }
        }
    ) {
        if (onlineMode) {
            item(key = "rates") {
                RatesStrip(rates, ratesError, ratesLoading, onRefresh = { ratesForce++ })
            }
        }
        item(key = "month") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Bulan sebelumnya") {
                    haptics.tick(); vm.shiftMonth(-1)
                }
                Text(
                    Fmt.capitalized(Fmt.monthYear(month)),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = c.label,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .bounceClick { vm.showMonthOf(System.currentTimeMillis()) }
                        .padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                BarIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Bulan berikutnya") {
                    haptics.tick(); vm.shiftMonth(1)
                }
            }
        }

        item(key = "summary") {
            BalanceHeroCard(
                walletCount = walletCardList.size,
                balance = balance,
                summary = summary,
                isCurrentMonth = isCurrentMonth,
                hidden = hideAmounts,
                onToggleHidden = {
                    haptics.tick()
                    com.notara.app.finance.FinanceUiPrefs.setHideAmounts(context, !hideAmounts)
                },
                onRecord = if (centerAdd) null else ({ creating = TxType.EXPENSE }),
                onTransfer = { creating = TxType.TRANSFER }
            )
        }

        // v2.3: yang perlu tindakan (transaksi otomatis, kembali dari e-wallet) di atas.
        if (pending.isNotEmpty()) {
            item(key = "pending-h") {
                SectionHeader("Perlu dicek · ${pending.size}", Modifier.animateItem())
            }
            itemsIndexed(pending, key = { _, t -> "p${t.id}" }) { index, tx ->
                PendingRow(
                    tx = tx,
                    modifier = Modifier.animateItem().groupedCell(index, pending.size, dividerInset = 60.dp),
                    onConfirm = { haptics.success(); vm.confirm(tx) },
                    onEdit = { setEditing(tx) },
                    // v1.9: geser penuh tidak langsung membuang; minta konfirmasi dulu.
                    onDelete = { pendingDelete = tx }
                )
            }
            item(key = "pending-f") {
                Text(
                    "Dicatat dari notifikasi e-wallet. Ketuk untuk memeriksa, centang untuk menyimpan, geser kiri untuk membuang.",
                    fontSize = 13.sp,
                    color = c.secondaryLabel,
                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp)
                )
            }
        }

        // v1.7: baru kembali dari e-wallet dan belum ada transaksi baru tercatat otomatis.
        val returnedFrom = walletLaunchName
        val autoArrived = txs.any { it.isAuto && it.createdAt >= walletLaunchAt }
        if (showWalletReturn && returnedFrom.isNotEmpty() && !autoArrived) {
            item(key = "wallet-return") {
                WalletReturnCard(
                    wallet = returnedFrom,
                    onLog = {
                        showWalletReturn = false
                        walletLaunchName = ""
                        createWallet = returnedFrom
                        creating = TxType.EXPENSE
                    },
                    onDismiss = {
                        showWalletReturn = false
                        walletLaunchName = ""
                    }
                )
            }
        }

        if (walletCardList.isNotEmpty()) {
            item(key = "wallet-stack-h") { SectionHeader("Dompet · ketuk kartu untuk aktivitasnya") }
            item(key = "wallet-stack") {
                WalletStack(walletCardList, onOpen = { haptics.tap(); walletDetail = it })
            }
            item(key = "wallet-stack-f") {
                Text(
                    "Geser kartu depan ke samping untuk ganti dompet. Saldo dihitung dari transaksi yang kamu catat; tambahkan \"Saldo awal\" sebagai pemasukan agar sama dengan saldo aslinya.",
                    fontSize = 13.sp,
                    color = c.secondaryLabel,
                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp)
                )
            }
        }

        item(key = "breakdown-h") { SectionHeader("Rincian saldo") }
        item(key = "breakdown") {
            BalanceBreakdownCard(breakdown, breakdownPeriod, breakdownRange, onPeriod = { haptics.tick(); breakdownPeriod = it })
        }

        item(key = "tools") {
            FinanceToolsCard(
                monthLabel = Fmt.capitalized(Fmt.monthYear(month)),
                onScan = { showReceiptSource = true },
                onReport = { showReport = true }
            )
        }

        item(key = "budgets") {
            BudgetSection(budgetStatus, isCurrentMonth, onManage = { showBudgets = true })
        }

        item(key = "recurring") {
            RecurringSection(
                items = recurring,
                onOpen = { openRecurring(it) },
                onLog = { haptics.success(); vm.logRecurringNow(it) },
                onAdd = { openRecurring(null) },
                onShowAll = { showRecurringList = true }
            )
        }

        // v1.9
        item(key = "savings") {
            SavingsSection(
                items = goalProgress,
                onOpen = { goalDetailId = it.id },
                onDeposit = { haptics.tap(); goalDepositId = it.id },
                onAdd = { goalEditorId = 0L },
                onShowAll = { showGoalList = true }
            )
        }

        item(key = "debts") {
            DebtSection(
                items = debtStatus,
                onOpen = { debtDetailId = it.id },
                onPay = { haptics.tap(); debtPayId = it.id },
                onAdd = { debtEditorId = 0L },
                onShowAll = { showDebtList = true }
            )
        }

        if (monthlyTotals.any { it.income > 0 || it.expense > 0 }) {
            item(key = "chart") {
                MonthlyChartCard(monthlyTotals, month, onSelect = { haptics.tick(); vm.showMonthOf(it) })
            }
        }

        item(key = "filter") {
            IosSegmented(
                options = listOf("Semua", "Pengeluaran", "Pemasukan"),
                selected = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 22.dp)
            )
        }

        if (categories.isNotEmpty()) {
            item(key = "cat-h") {
                SectionHeader(if (categoryType == TxType.INCOME) "Pemasukan per kategori" else "Pengeluaran per kategori")
            }
            item(key = "cat-donut") { CategoryDonutCard(categories, categoryType) }
            val total = categories.sumOf { it.second }.coerceAtLeast(1L)
            itemsIndexed(categories, key = { _, p -> "c-${p.first}" }) { index, (name, sum) ->
                CategoryRow(
                    name = name,
                    type = categoryType,
                    amount = sum,
                    fraction = sum.toFloat() / total,
                    modifier = Modifier.groupedCell(index, categories.size, dividerInset = 59.dp)
                )
            }
        }

        if (txsOrNull != null && shownTx.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    if (txs.isEmpty()) "Belum ada transaksi" else "Tidak ada transaksi bulan ini",
                    if (centerAdd) "Ketuk + di menu bawah untuk mencatat pemasukan atau pengeluaran."
                    else "Ketuk Catat di kartu saldo untuk mencatat pemasukan atau pengeluaran."
                )
            }
        }

        shownGroups.forEach { (day, items) ->
            item(key = "d-$day") {
                SectionHeader(day, Modifier.animateItem()) {
                    val net = FinanceMath.dayNet(items)
                    if (net != 0L) {
                        Text(fmtMoney(net, withSign = true), fontSize = 13.sp, color = c.secondaryLabel)
                    }
                }
            }
            itemsIndexed(items, key = { _, t -> "t${t.id}" }) { index, tx ->
                TxRow(
                    tx = tx,
                    modifier = Modifier.animateItem().groupedCell(index, items.size, dividerInset = 59.dp),
                    onOpen = { setEditing(tx) },
                    onDelete = { pendingDelete = tx },
                    onMakeRecurring = {
                        openRecurring(
                            RecurringTx(
                                name = tx.note.ifBlank { tx.category },
                                type = tx.type,
                                amount = tx.amount,
                                category = tx.category,
                                wallet = tx.wallet,
                                toWallet = tx.toWallet,
                                anchorAt = 0L,
                                nextDueAt = RecurringMath.occurrence(tx.occurredAt, RepeatType.MONTHLY, 1)
                                    .let { if (it < System.currentTimeMillis()) RecurringMath.nextAfter(tx.occurredAt, RepeatType.MONTHLY, System.currentTimeMillis()) ?: it else it }
                            )
                        )
                    }
                )
            }
        }

        item(key = "new-row") {
            Row(
                Modifier
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .bounceClick { creating = TxType.EXPENSE }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.AddCircle, null, tint = c.accent, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(8.dp))
                Text("Transaksi Baru", color = c.accent, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // v2.3: pintasan e-wallet & catat otomatis pindah ke bawah (jarang dipakai).
        item(key = "wallet-apps") {
            WalletLaunchSection(
                onOpened = { name ->
                    walletLaunchName = name
                    walletLaunchAt = System.currentTimeMillis()
                    showWalletReturn = false
                },
                onLog = { name ->
                    createWallet = name
                    creating = TxType.EXPENSE
                }
            )
        }

        if (!autoLog || !access) {
            item(key = "autolog-card") {
                IosSection {
                    IosRow(
                        title = if (autoLog) "Akses notifikasi belum aktif" else "Catat otomatis dari e-wallet",
                        subtitle = if (autoLog) "Ketuk untuk mengizinkan Notara membaca notifikasi e-wallet"
                        else "GoPay, OVO, DANA, ShopeePay, LinkAja. Dicek dulu sebelum masuk hitungan.",
                        icon = Icons.Filled.NotificationsActive,
                        iconColor = if (autoLog) c.orange else c.accent,
                        chevron = true,
                        onClick = { showAutoLog = true }
                    )
                }
            }
        }

    }

    }

    walletCardList.firstOrNull { it.name == walletDetail }?.let { card ->
        WalletDetailSheet(
            card = card,
            confirmed = confirmed,
            recurring = recurring,
            monthStart = month,
            hidden = hideAmounts,
            onRecord = { walletDetail = null; createWallet = card.name; creating = TxType.EXPENSE },
            onTransfer = { walletDetail = null; createWallet = card.name; creating = TxType.TRANSFER },
            onNewRecurring = {
                walletDetail = null
                openRecurring(
                    RecurringTx(
                        name = "",
                        amount = 0L,
                        wallet = card.name,
                        anchorAt = 0L,
                        nextDueAt = RecurringMath.nextAfter(System.currentTimeMillis(), RepeatType.MONTHLY, System.currentTimeMillis())
                            ?: FinanceMath.addMonths(FinanceMath.monthStart(System.currentTimeMillis()), 1)
                    )
                )
            },
            onOpenRecurring = { walletDetail = null; openRecurring(it) },
            onOpenTx = { walletDetail = null; setEditing(it) },
            onDismiss = { walletDetail = null }
        )
    }
    if (walletDetail != null && txsOrNull != null && walletCardList.none { it.name == walletDetail }) {
        LaunchedEffect(walletDetail) { walletDetail = null }
    }

    val editorType = creating
    val scan = scanned
    if (editorType != null || editing != null || scan != null) {
        androidx.compose.runtime.key(editing?.id, scan) {
        TxEditorSheet(
            initial = editing,
            initialType = editorType ?: TxType.EXPENSE,
            initialWallet = createWallet,
            wallets = knownWallets,
            categoriesFor = { knownCategories(it) },
            prefill = scan?.let { receiptDraft(it) },
            scan = scan,
            onDismiss = { creating = null; setEditing(null); createWallet = null; scanned = null },
            onSave = { tx ->
                vm.save(tx)
                haptics.success()
                // Tampilkan bulan transaksi yang baru disimpan.
                vm.showMonthOf(tx.occurredAt)
                creating = null; setEditing(null); createWallet = null; scanned = null
            },
            onDelete = { tx ->
                creating = null; setEditing(null); createWallet = null; scanned = null
                pendingDelete = tx
            }
        )
        }
    }

    if (showReceiptSource) {
        ReceiptSourceSheet(
            onPick = { source ->
                showReceiptSource = false
                onScanReceipt(source)
            },
            onDismiss = { showReceiptSource = false }
        )
    }

    if (showReport) {
        ReportSheet(
            initialMonth = month,
            transactions = txs,
            budgets = budgets,
            onExport = { m, format ->
                showReport = false
                onExportReport(m, format)
            },
            onDismiss = { showReport = false }
        )
    }

    if (showAutoLog) {
        AutoLogSheet(
            enabled = autoLog,
            sources = sources,
            accessGranted = access,
            onToggle = { on ->
                vm.setAutoLog(on)
                if (on && !access) onOpenNotificationAccess()
            },
            onToggleSource = { id, on -> vm.setSource(id, on) },
            onOpenAccess = onOpenNotificationAccess,
            onOpenAppInfo = onOpenAppInfo,
            onDismiss = { showAutoLog = false }
        )
    }

    if (showBudgets) {
        BudgetSheet(
            budgets = budgets,
            statuses = FinanceMath.budgetStatus(confirmed, budgets, FinanceMath.monthStart(System.currentTimeMillis())),
            categories = knownCategories(TxType.EXPENSE),
            onSave = { vm.saveBudget(it); haptics.success() },
            onDelete = { vm.deleteBudget(it) },
            onDismiss = { showBudgets = false }
        )
    }

    if (showRecurringList) {
        RecurringListSheet(
            items = recurring,
            onOpen = { openRecurring(it) },
            onLog = { haptics.success(); vm.logRecurringNow(it) },
            onAdd = { openRecurring(null) },
            onDismiss = { showRecurringList = false }
        )
    }

    if (recurringEditorOpen) {
        RecurringEditorSheet(
            initial = recurringEditor,
            wallets = knownWallets,
            categoriesFor = { knownCategories(it) },
            onDismiss = { recurringEditorOpen = false; recurringEditor = null },
            onSave = { item ->
                vm.saveRecurring(item)
                haptics.success()
                recurringEditorOpen = false; recurringEditor = null
            },
            onDelete = { item ->
                recurringEditorOpen = false; recurringEditor = null
                pendingRecurringDelete = item
            },
            onLogNow = { item ->
                vm.logRecurringNow(item)
                haptics.success()
                recurringEditorOpen = false; recurringEditor = null
            },
            onSkip = { item ->
                vm.skipRecurring(item)
                recurringEditorOpen = false; recurringEditor = null
            }
        )
    }

    // ---------------------------------------------------- v1.9 tabungan & utang

    if (showGoalList) {
        GoalListSheet(
            items = goalProgress,
            onOpen = { showGoalList = false; goalDetailId = it.id },
            onAdd = { showGoalList = false; goalEditorId = 0L },
            onDismiss = { showGoalList = false }
        )
    }
    goalProgress.firstOrNull { it.goal.id == goalDetailId }?.let { p ->
        GoalDetailSheet(
            progress = p,
            deposits = deposits,
            onDeposit = { goalDepositId = p.goal.id },
            onWithdraw = { goalWithdrawId = p.goal.id },
            onEdit = { goalDetailId = 0L; goalEditorId = p.goal.id },
            onDeleteDeposit = { vm.deleteDeposit(it) },
            onDismiss = { goalDetailId = 0L }
        )
    }
    if (goalEditorId >= 0L) {
        val initial = goals.firstOrNull { it.id == goalEditorId }
        if (goalEditorId == 0L || initial != null) {
            androidx.compose.runtime.key(goalEditorId) {
                GoalEditorSheet(
                    initial = initial,
                    onDismiss = { goalEditorId = -1L },
                    onSave = { g ->
                        vm.saveGoal(g)
                        haptics.success()
                        goalEditorId = -1L
                    },
                    onDelete = { g ->
                        goalEditorId = -1L
                        pendingGoalDelete = g
                    }
                )
            }
        } else {
            LaunchedEffect(Unit) { goalEditorId = -1L }
        }
    }
    goalProgress.firstOrNull { it.goal.id == goalDepositId }?.let { p ->
        MoneyEntryDialog(
            title = "Setor ke ${p.goal.name.ifBlank { "target" }}",
            message = "Terkumpul ${Money.format(p.saved)} dari ${Money.format(p.goal.targetAmount)}",
            confirmText = "Setor",
            initialAmount = p.suggested,
            onDismiss = { goalDepositId = 0L },
            onDone = { amount, note ->
                vm.addDeposit(SavingsDeposit(goalId = p.goal.id, amount = amount, note = note), p.goal.name)
                haptics.success()
                goalDepositId = 0L
            }
        )
    }
    goalProgress.firstOrNull { it.goal.id == goalWithdrawId }?.let { p ->
        MoneyEntryDialog(
            title = "Ambil dari ${p.goal.name.ifBlank { "target" }}",
            message = "Terkumpul ${Money.format(p.saved)}",
            confirmText = "Ambil",
            maxAmount = p.saved,
            onDismiss = { goalWithdrawId = 0L },
            onDone = { amount, note ->
                vm.addDeposit(SavingsDeposit(goalId = p.goal.id, amount = -amount, note = note), p.goal.name)
                goalWithdrawId = 0L
            }
        )
    }
    pendingGoalDelete?.let { g ->
        IosAlert(
            title = "Hapus target?",
            message = "${g.name.ifBlank { "Target" }} beserta riwayat setorannya dihapus. Pilih Arsipkan di Edit bila ingin menyimpannya.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.deleteGoal(g); goalDetailId = 0L },
            onDismiss = { pendingGoalDelete = null }
        )
    }

    if (showDebtList) {
        DebtListSheet(
            items = debtStatus,
            onOpen = { showDebtList = false; debtDetailId = it.id },
            onAdd = { showDebtList = false; debtEditorId = 0L },
            onDismiss = { showDebtList = false }
        )
    }
    debtStatus.firstOrNull { it.debt.id == debtDetailId }?.let { st ->
        DebtDetailSheet(
            status = st,
            payments = debtPayments,
            onPay = { debtPayId = st.debt.id },
            onSettle = { settled -> vm.setDebtSettled(st.debt, settled); haptics.success() },
            onEdit = { debtDetailId = 0L; debtEditorId = st.debt.id },
            onDeletePayment = { vm.deleteDebtPayment(it) },
            onDismiss = { debtDetailId = 0L }
        )
    }
    if (debtEditorId >= 0L) {
        val initial = debts.firstOrNull { it.id == debtEditorId }
        if (debtEditorId == 0L || initial != null) {
            androidx.compose.runtime.key(debtEditorId) {
                DebtEditorSheet(
                    initial = initial,
                    onDismiss = { debtEditorId = -1L },
                    onSave = { d ->
                        vm.saveDebt(d)
                        haptics.success()
                        debtEditorId = -1L
                    },
                    onDelete = { d ->
                        debtEditorId = -1L
                        pendingDebtDelete = d
                    }
                )
            }
        } else {
            LaunchedEffect(Unit) { debtEditorId = -1L }
        }
    }
    debtStatus.firstOrNull { it.debt.id == debtPayId }?.let { st ->
        val owe = st.debt.directionType == DebtDirection.OWE
        MoneyEntryDialog(
            title = if (owe) "Bayar ke ${st.debt.person.ifBlank { "pemberi pinjaman" }}" else "Terima dari ${st.debt.person.ifBlank { "peminjam" }}",
            message = "Sisa ${Money.format(st.remaining)}",
            confirmText = "Simpan",
            initialAmount = st.remaining,
            maxAmount = st.remaining,
            onDismiss = { debtPayId = 0L },
            onDone = { amount, note ->
                vm.addDebtPayment(DebtPayment(debtId = st.debt.id, amount = amount, note = note))
                haptics.success()
                debtPayId = 0L
            }
        )
    }
    pendingDebtDelete?.let { d ->
        IosAlert(
            title = "Hapus catatan ini?",
            message = "${if (d.directionType == DebtDirection.OWE) "Utang ke" else "Piutang dari"} ${d.person.ifBlank { "seseorang" }} ${Money.format(d.amount)} beserta riwayat pembayarannya dihapus.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.deleteDebt(d); debtDetailId = 0L },
            onDismiss = { pendingDebtDelete = null }
        )
    }

    pendingRecurringDelete?.let { item ->
        IosAlert(
            title = "Hapus transaksi rutin?",
            message = "${item.name.ifBlank { "Transaksi rutin" }} tidak lagi dicatat atau diingatkan. Transaksi yang sudah tercatat tetap ada.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.deleteRecurring(item) },
            onDismiss = { pendingRecurringDelete = null }
        )
    }

    pendingDelete?.let { tx ->
        IosAlert(
            title = "Hapus transaksi?",
            message = "${txTitle(tx)} ${Money.format(tx.amount)} akan dihapus dari catatan.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.delete(tx) },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun CategoryRow(name: String, type: TxType, amount: Long, fraction: Float, modifier: Modifier) {
    val c = Ios.colors
    val (icon, color) = categoryStyle(name, type)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquare(icon, color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontSize = 16.sp, color = c.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(fmtMoney(amount), fontSize = 16.sp, color = c.label)
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(c.fill)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(color)
                    )
                }
                Text(
                    "${(fraction * 100).toInt()}%",
                    fontSize = 12.sp,
                    color = c.secondaryLabel,
                    modifier = Modifier.padding(start = 8.dp).width(36.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun TxRow(
    tx: FinanceTx,
    modifier: Modifier,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onMakeRecurring: () -> Unit
) {
    val c = Ios.colors
    var menu by remember { mutableStateOf(false) }
    val (icon, color) = categoryStyle(tx.category, tx.txType)
    Box(modifier) {
        SwipeRow(endActions = listOf(SwipeAction("Hapus", Icons.Filled.Delete, c.red, onDelete))) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(cellColor())
                    .rowClick(onLongClick = { menu = true }, onClick = onOpen)
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconSquare(icon, color)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(txTitle(tx), fontSize = 17.sp, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(txSubtitle(tx), fontSize = 13.sp, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(maskOr(signedLabel(tx)), fontSize = 17.sp, fontWeight = FontWeight.Medium, color = amountColor(tx.txType))
                    if (tx.isAuto) {
                        Text("otomatis", fontSize = 11.sp, color = c.tertiaryLabel)
                    } else if (tx.isRecurring) {
                        Text("rutin", fontSize = 11.sp, color = c.tertiaryLabel)
                    }
                }
            }
        }
        IosContextMenu(
            expanded = menu,
            onDismiss = { menu = false },
            actions = listOf(
                MenuAction("Edit", Icons.Filled.Edit, onClick = onOpen),
                MenuAction("Jadikan transaksi rutin", Icons.Filled.EventRepeat, onClick = onMakeRecurring),
                MenuAction("Hapus", Icons.Filled.Delete, destructive = true, onClick = onDelete)
            )
        )
    }
}

@Composable
private fun PendingRow(
    tx: FinanceTx,
    modifier: Modifier,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val c = Ios.colors
    val (icon, color) = walletIcon(if (tx.txType == TxType.TRANSFER) tx.toWallet else tx.wallet)
    Box(modifier) {
        SwipeRow(
            endActions = listOf(SwipeAction("Buang", Icons.Filled.Delete, c.red, onDelete)),
            startActions = listOf(SwipeAction("Simpan", Icons.Filled.CheckCircle, c.green, onConfirm))
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(cellColor())
                    .rowClick(onClick = onEdit)
                    .heightIn(min = 60.dp)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconSquare(icon, color)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        maskOr(signedLabel(tx)),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = amountColor(tx.txType)
                    )
                    Text(
                        "${txTitle(tx)} · ${Fmt.relativeDay(tx.occurredAt)} ${Fmt.time(tx.occurredAt)}",
                        fontSize = 13.sp,
                        color = c.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .bounceClick(pressedScale = 0.85f, onClick = onConfirm),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.CheckCircle, "Simpan", tint = c.green, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

/** Isi kolom nominal sebagai "25.000" (titik ribuan otomatis, kursor di akhir). */
internal fun formatAmountField(raw: String): TextFieldValue {
    val value = Money.parseInput(stripDecimals(raw))
    val text = if (value == null || value == 0L) "" else Money.group(value)
    return TextFieldValue(text, TextRange(text.length))
}

/**
 * v1.9: dipakai saat mengetik. Angka ke-14 tidak lagi mengosongkan kolom (isi lama
 * dipertahankan), dan "25.000,00" yang ditempel dibaca 25.000, bukan 2.500.000.
 */
internal fun formatAmountField(raw: String, old: TextFieldValue): TextFieldValue {
    val cleaned = stripDecimals(raw)
    if (Money.parseInput(cleaned) == null && cleaned.any { it.isDigit() }) return old
    return formatAmountField(cleaned)
}

/** Buang bagian sen di akhir ("Rp25.000,00" / "25.000,5"). */
internal fun stripDecimals(raw: String): String {
    val comma = raw.lastIndexOf(',')
    if (comma < 0) return raw
    val tail = raw.substring(comma + 1).trim()
    return if (tail.length in 0..2 && tail.all { it.isDigit() }) raw.substring(0, comma) else raw
}

internal const val NEW_ITEM = "\u0000baru"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TxEditorSheet(
    initial: FinanceTx?,
    initialType: TxType,
    initialWallet: String? = null,
    wallets: List<String>,
    categoriesFor: (TxType) -> List<String>,
    // v1.8: isian awal dari scan struk (transaksi baru, belum tersimpan).
    prefill: FinanceTx? = null,
    scan: ReceiptParser.Result? = null,
    onDismiss: () -> Unit,
    onSave: (FinanceTx) -> Unit,
    onDelete: (FinanceTx) -> Unit
) {
    val c = Ios.colors
    val seed = initial ?: prefill
    var type by rememberSaveable { mutableStateOf(seed?.txType ?: initialType) }
    var amountField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(formatAmountField(seed?.amount?.takeIf { it > 0 }?.toString() ?: ""))
    }
    var category by rememberSaveable { mutableStateOf(seed?.category?.ifBlank { null } ?: FinanceCatalog.defaultCategory(seed?.txType ?: initialType)) }
    var wallet by rememberSaveable { mutableStateOf(seed?.wallet?.ifBlank { null } ?: initialWallet ?: "Tunai") }
    var toWallet by rememberSaveable { mutableStateOf(seed?.toWallet?.ifBlank { null } ?: if ((seed?.wallet?.ifBlank { null } ?: initialWallet).equals("GoPay", true)) "Tunai" else "GoPay") }
    var note by rememberSaveable { mutableStateOf(seed?.note ?: "") }
    var occurredAt by rememberSaveable { mutableStateOf(seed?.occurredAt ?: System.currentTimeMillis()) }
    var prompt by remember { mutableStateOf<String?>(null) } // "category" / "wallet" / "toWallet"

    val amount = Money.parseInput(amountField.text) ?: 0L
    val valid = amount > 0L && (type != TxType.TRANSFER || wallet.trim() != toWallet.trim())
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isPending = initial?.pending == true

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
                    title = when {
                        isPending -> "Periksa Transaksi"
                        initial == null && scan != null -> "Dari Struk"
                        initial == null -> "Transaksi Baru"
                        else -> "Detail"
                    },
                    confirmText = if (initial == null) "Tambah" else "Simpan",
                    confirmEnabled = valid,
                    onCancel = onDismiss,
                    onConfirm = {
                        val base = initial ?: FinanceTx(amount = amount)
                        onSave(
                            base.copy(
                                type = type.name,
                                amount = amount,
                                category = category.trim(),
                                wallet = wallet.trim(),
                                toWallet = if (type == TxType.TRANSFER) toWallet.trim() else "",
                                note = note.trim(),
                                occurredAt = occurredAt,
                                pending = false
                            )
                        )
                    }
                )

                IosSegmented(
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

                IosSection {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rp", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = c.secondaryLabel)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (amountField.text.isEmpty()) {
                                Text("0", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = c.tertiaryLabel)
                            }
                            BasicTextField(
                                value = amountField,
                                onValueChange = { amountField = formatAmountField(it.text, amountField) },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = amountColor(type).takeIf { type != TxType.EXPENSE } ?: c.label
                                ),
                                cursorBrush = SolidColor(c.accent),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    SectionDivider()
                    CellTextField(
                        note,
                        { note = it },
                        when (type) {
                            TxType.EXPENSE -> "Keterangan (mis. nama toko)"
                            TxType.INCOME -> "Keterangan (mis. dari siapa)"
                            TxType.TRANSFER -> "Keterangan"
                        }
                    )
                }

                SectionHeader("Kategori")
                val options = (categoriesFor(type) + listOf(category)).filter { it.isNotBlank() }.distinct()
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(options, key = { it }) { name ->
                        IosChip(name, selected = name == category, onClick = { category = name })
                    }
                    item(key = NEW_ITEM) {
                        IosChip("+ Kategori", selected = false, onClick = { prompt = "category" })
                    }
                }

                IosSection {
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
                    SectionDivider(59.dp)
                    DateTimeRows("Waktu", occurredAt, { occurredAt = it })
                }
                if (type == TxType.TRANSFER && !valid && amount > 0L) {
                    Text(
                        "Dompet asal dan tujuan harus berbeda.",
                        fontSize = 13.sp,
                        color = c.red,
                        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp)
                    )
                }

                if (initial == null && scan != null) {
                    IosSection(header = "Teks dari struk", footer = receiptSummary(scan)) {
                        Text(
                            scan.rows.take(40).joinToString("\n").ifBlank { "Tidak ada teks yang terbaca." },
                            fontSize = 13.sp,
                            color = c.secondaryLabel,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                if (initial?.isAuto == true && initial.rawText.isNotBlank()) {
                    IosSection(
                        header = "Teks notifikasi asli",
                        footer = if (isPending) "Notara menebak nominal, jenis, dan kategori dari notifikasi ini. Periksa lalu ketuk Simpan." else null
                    ) {
                        Text(
                            initial.rawText,
                            fontSize = 14.sp,
                            color = c.secondaryLabel,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                if (initial != null) {
                    IosSection {
                        IosActionRow(
                            if (isPending) "Buang Transaksi" else "Hapus Transaksi",
                            color = c.red,
                            centered = true
                        ) { onDelete(initial) }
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

@Composable
internal fun TextPromptDialog(
    title: String,
    placeholder: String,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit
) {
    val c = Ios.colors
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.elevated,
        shape = RoundedCornerShape(16.dp),
        title = { Text(title, color = c.label, fontWeight = FontWeight.SemiBold) },
        text = {
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(c.fill)) {
                CellTextField(text, { text = it.take(30) }, placeholder)
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(text.trim()) }, enabled = text.isNotBlank()) {
                Text("Tambah", color = if (text.isNotBlank()) c.accent else c.tertiaryLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal", color = c.accent) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoLogSheet(
    enabled: Boolean,
    sources: Set<String>,
    accessGranted: Boolean,
    onToggle: (Boolean) -> Unit,
    onToggleSource: (String, Boolean) -> Unit,
    onOpenAccess: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Ios.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sample by rememberSaveable { mutableStateOf("") }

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
                    title = "Catat Otomatis",
                    cancelText = "Tutup",
                    onCancel = onDismiss,
                    onConfirm = null
                )
                IosSection(
                    footer = "Notara membaca notifikasi transaksi dari aplikasi e-wallet yang kamu pilih, lalu mencatatnya sebagai \"perlu dicek\". " +
                        "Notifikasi aplikasi lain diabaikan, notifikasi berisi kode OTP/PIN tidak pernah disimpan, dan Notara tidak punya izin internet: " +
                        "semua tetap di HP ini. E-wallet tidak menyediakan sambungan resmi, jadi hanya transaksi yang muncul sebagai notifikasi yang bisa tercatat."
                ) {
                    IosRow(
                        title = "Catat otomatis",
                        icon = Icons.Filled.Bolt,
                        iconColor = c.orange,
                        trailing = { IosSwitch(enabled, onToggle) }
                    )
                }

                IosSection(
                    header = "Izin Android",
                    footer = "Android 13 ke atas: kalau tombol Notara di halaman akses notifikasi abu-abu atau muncul \"Setelan terbatas\", " +
                        "buka Info aplikasi, ketuk menu ⋮ di kanan atas, pilih \"Izinkan setelan terbatas\", lalu coba lagi. " +
                        "Matikan juga penghemat baterai untuk Notara kalau transaksi sering tidak tercatat."
                ) {
                    IosRow(
                        title = "Akses notifikasi",
                        icon = Icons.Filled.NotificationsActive,
                        iconColor = if (accessGranted) c.green else c.red,
                        value = if (accessGranted) "Aktif" else "Belum aktif",
                        chevron = true,
                        onClick = onOpenAccess
                    )
                    SectionDivider(59.dp)
                    IosRow(
                        title = "Info aplikasi Notara",
                        icon = Icons.Filled.Info,
                        iconColor = c.gray,
                        chevron = true,
                        onClick = onOpenAppInfo
                    )
                }

                IosSection(header = "Aplikasi yang dibaca") {
                    WalletNotificationParser.SOURCES.forEachIndexed { index, source ->
                        if (index > 0) SectionDivider(59.dp)
                        val (icon, color) = walletIcon(source.wallet)
                        IosRow(
                            title = source.wallet,
                            subtitle = if (source.id == "gopay") "Aplikasi GoPay & Gojek"
                            else if (source.id == "shopeepay") "Lewat aplikasi Shopee" else null,
                            icon = icon,
                            iconColor = color,
                            enabled = enabled,
                            trailing = {
                                IosSwitch(source.id in sources, { onToggleSource(source.id, it) }, enabled = enabled)
                            }
                        )
                    }
                }

                SectionHeader("Coba teks notifikasi")
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(SectionRadius))
                        .background(cellColor())
                ) {
                    CellTextField(
                        sample,
                        { sample = it.take(400) },
                        "Tempel isi notifikasi, mis. \"Pembayaran Rp25.000 ke Kopi Kita berhasil\"",
                        singleLine = false,
                        minHeight = 70
                    )
                    if (sample.isNotBlank()) {
                        SectionDivider()
                        val parsed = WalletNotificationParser.parse("E-wallet", "", sample)
                        Text(
                            if (parsed == null) "Tidak dikenali sebagai transaksi (promo, OTP, gagal, atau tanpa nominal)."
                            else "${parsed.type.label} ${Money.format(parsed.amount)} · ${parsed.category}" +
                                (if (parsed.counterpart.isNotBlank()) " · ${parsed.counterpart}" else ""),
                            fontSize = 15.sp,
                            color = if (parsed == null) c.secondaryLabel else c.label,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                Text(
                    "Untuk mengecek apakah format notifikasi bisa dibaca. Teks ini tidak disimpan.",
                    fontSize = 13.sp,
                    color = c.secondaryLabel,
                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp)
                )
            }
        }
    }
}
