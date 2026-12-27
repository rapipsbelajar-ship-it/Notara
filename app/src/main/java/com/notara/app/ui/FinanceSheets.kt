package com.notara.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.notara.app.data.Debt
import com.notara.app.data.DebtDirection
import com.notara.app.data.DebtPayment
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.Money
import com.notara.app.data.ReceiptParser
import com.notara.app.data.RecurringMath
import com.notara.app.data.RecurringTx
import com.notara.app.data.RepeatType
import com.notara.app.data.SavingsDeposit
import com.notara.app.data.SavingsGoal
import com.notara.app.data.TxType
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.rememberHaptics

/**
 * Lembar mana yang sedang terbuka di tab Keuangan. Yang disimpan id-nya (bukan isinya), supaya
 * bertahan saat layar diputar atau Notara ditutup sistem selagi kamu membuka e-wallet.
 */
@Stable
class FinanceSheets internal constructor(
    goalDetail: MutableState<Long>, goalEditor: MutableState<Long>, goalDeposit: MutableState<Long>, goalWithdraw: MutableState<Long>, goalList: MutableState<Boolean>,
    debtDetail: MutableState<Long>, debtEditor: MutableState<Long>, debtPay: MutableState<Long>, debtList: MutableState<Boolean>,
    editingId: MutableState<Long>, creating: MutableState<TxType?>, createWallet: MutableState<String?>, walletDetail: MutableState<String?>,
    autoLog: MutableState<Boolean>, budgetList: MutableState<Boolean>, recurringList: MutableState<Boolean>, receipt: MutableState<Boolean>, report: MutableState<Boolean>
) {
    var goalDetailId by goalDetail
    /** -1 = tertutup, 0 = baru. */
    var goalEditorId by goalEditor
    var goalDepositId by goalDeposit
    var goalWithdrawId by goalWithdraw
    var showGoalList by goalList
    var pendingGoalDelete by mutableStateOf<SavingsGoal?>(null)
    var debtDetailId by debtDetail
    var debtEditorId by debtEditor
    var debtPayId by debtPay
    var showDebtList by debtList
    var pendingDebtDelete by mutableStateOf<Debt?>(null)

    private var editingId by editingId
    private var editingFallback by mutableStateOf<FinanceTx?>(null)
    var creating by creating
    var createWallet by createWallet
    var scanned by mutableStateOf<ReceiptParser.Result?>(null)
    var pendingDelete by mutableStateOf<FinanceTx?>(null)
    var walletDetail by walletDetail

    var showAutoLog by autoLog
    var showBudgets by budgetList
    var showRecurringList by recurringList
    var showReceiptSource by receipt
    var showReport by report
    var recurringEditor by mutableStateOf<RecurringTx?>(null)
    var recurringEditorOpen by mutableStateOf(false)
    var pendingRecurringDelete by mutableStateOf<RecurringTx?>(null)

    fun edit(tx: FinanceTx?) {
        editingFallback = tx
        editingId = tx?.id ?: 0L
    }

    fun editing(all: List<FinanceTx>): FinanceTx? =
        if (editingId == 0L) null else all.firstOrNull { it.id == editingId } ?: editingFallback?.takeIf { it.id == editingId }

    fun openRecurring(item: RecurringTx?) {
        showRecurringList = false
        recurringEditor = item
        recurringEditorOpen = true
    }
}

@Composable
fun rememberFinanceSheets(): FinanceSheets {
    val goalDetail = rememberSaveable { mutableStateOf(0L) }
    val goalEditor = rememberSaveable { mutableStateOf(-1L) }
    val goalDeposit = rememberSaveable { mutableStateOf(0L) }
    val goalWithdraw = rememberSaveable { mutableStateOf(0L) }
    val goalList = rememberSaveable { mutableStateOf(false) }
    val debtDetail = rememberSaveable { mutableStateOf(0L) }
    val debtEditor = rememberSaveable { mutableStateOf(-1L) }
    val debtPay = rememberSaveable { mutableStateOf(0L) }
    val debtList = rememberSaveable { mutableStateOf(false) }
    val editing = rememberSaveable { mutableStateOf(0L) }
    val creating = rememberSaveable { mutableStateOf<TxType?>(null) }
    val createWallet = rememberSaveable { mutableStateOf<String?>(null) }
    val walletDetail = rememberSaveable { mutableStateOf<String?>(null) }
    val autoLog = rememberSaveable { mutableStateOf(false) }
    val budgets = rememberSaveable { mutableStateOf(false) }
    val recurring = rememberSaveable { mutableStateOf(false) }
    val receipt = rememberSaveable { mutableStateOf(false) }
    val report = rememberSaveable { mutableStateOf(false) }
    return remember {
        FinanceSheets(
            goalDetail, goalEditor, goalDeposit, goalWithdraw, goalList, debtDetail, debtEditor, debtPay, debtList,
            editing, creating, createWallet, walletDetail, autoLog, budgets, recurring, receipt, report
        )
    }
}

/** Semua lembar dan dialog tab Keuangan, terpisah dari halamannya. */
@Composable
internal fun FinanceSheetHost(
    s: FinanceSheets, d: FinanceData, vm: FinanceViewModel, hideAmounts: Boolean, autoLog: Boolean, sources: Set<String>, access: Boolean,
    onScanReceipt: (ReceiptSource) -> Unit, onExportReport: (Long, ReportFormat) -> Unit, onOpenNotificationAccess: () -> Unit, onOpenAppInfo: () -> Unit
) {
    val haptics = rememberHaptics()
    d.walletCardList.firstOrNull { it.name == s.walletDetail }?.let { card ->
        WalletDetailSheet(
            card = card,
            confirmed = d.confirmed,
            recurring = d.recurring,
            monthStart = d.month,
            hidden = hideAmounts,
            onRecord = { s.walletDetail = null; s.createWallet = card.name; s.creating = TxType.EXPENSE },
            onTransfer = { s.walletDetail = null; s.createWallet = card.name; s.creating = TxType.TRANSFER },
            onNewRecurring = {
                s.walletDetail = null
                s.openRecurring(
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
            onOpenRecurring = { s.walletDetail = null; s.openRecurring(it) },
            onOpenTx = { s.walletDetail = null; s.edit(it) },
            onDismiss = { s.walletDetail = null }
        )
    }
    if (s.walletDetail != null && d.loaded && d.walletCardList.none { it.name == s.walletDetail }) {
        LaunchedEffect(s.walletDetail) { s.walletDetail = null }
    }

    val editing = s.editing(d.txs)
    val editorType = s.creating
    val scan = s.scanned
    if (editorType != null || editing != null || scan != null) {
        androidx.compose.runtime.key(editing?.id, scan) {
        TxEditorSheet(
            initial = editing,
            initialType = editorType ?: TxType.EXPENSE,
            initialWallet = s.createWallet,
            wallets = d.knownWallets,
            categoriesFor = { d.categories(it) },
            prefill = scan?.let { receiptDraft(it) },
            scan = scan,
            onDismiss = { s.creating = null; s.edit(null); s.createWallet = null; s.scanned = null },
            onSave = { tx ->
                vm.save(tx)
                haptics.success()
                // Tampilkan bulan transaksi yang baru disimpan.
                vm.showMonthOf(tx.occurredAt)
                s.creating = null; s.edit(null); s.createWallet = null; s.scanned = null
            },
            onDelete = { tx ->
                s.creating = null; s.edit(null); s.createWallet = null; s.scanned = null
                s.pendingDelete = tx
            }
        )
        }
    }

    if (s.showReceiptSource) {
        ReceiptSourceSheet(
            onPick = { source ->
                s.showReceiptSource = false
                onScanReceipt(source)
            },
            onDismiss = { s.showReceiptSource = false }
        )
    }

    if (s.showReport) {
        ReportSheet(
            initialMonth = d.month,
            transactions = d.txs,
            budgets = d.budgets,
            onExport = { m, format ->
                s.showReport = false
                onExportReport(m, format)
            },
            onDismiss = { s.showReport = false }
        )
    }

    if (s.showAutoLog) {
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
            onDismiss = { s.showAutoLog = false }
        )
    }

    if (s.showBudgets) {
        BudgetSheet(
            budgets = d.budgets,
            statuses = FinanceMath.budgetStatus(d.confirmed, d.budgets, FinanceMath.monthStart(System.currentTimeMillis())),
            categories = d.categories(TxType.EXPENSE),
            onSave = { vm.saveBudget(it); haptics.success() },
            onDelete = { vm.deleteBudget(it) },
            onDismiss = { s.showBudgets = false }
        )
    }

    if (s.showRecurringList) {
        RecurringListSheet(
            items = d.recurring,
            onOpen = { s.openRecurring(it) },
            onLog = { haptics.success(); vm.logRecurringNow(it) },
            onAdd = { s.openRecurring(null) },
            onDismiss = { s.showRecurringList = false }
        )
    }

    if (s.recurringEditorOpen) {
        RecurringEditorSheet(
            initial = s.recurringEditor,
            wallets = d.knownWallets,
            categoriesFor = { d.categories(it) },
            onDismiss = { s.recurringEditorOpen = false; s.recurringEditor = null },
            onSave = { item ->
                vm.saveRecurring(item)
                haptics.success()
                s.recurringEditorOpen = false; s.recurringEditor = null
            },
            onDelete = { item ->
                s.recurringEditorOpen = false; s.recurringEditor = null
                s.pendingRecurringDelete = item
            },
            onLogNow = { item ->
                vm.logRecurringNow(item)
                haptics.success()
                s.recurringEditorOpen = false; s.recurringEditor = null
            },
            onSkip = { item ->
                vm.skipRecurring(item)
                s.recurringEditorOpen = false; s.recurringEditor = null
            }
        )
    }

    // ---------------------------------------------------- v1.9 tabungan & utang

    if (s.showGoalList) {
        GoalListSheet(
            items = d.goalProgress,
            onOpen = { s.showGoalList = false; s.goalDetailId = it.id },
            onAdd = { s.showGoalList = false; s.goalEditorId = 0L },
            onDismiss = { s.showGoalList = false }
        )
    }
    d.goalProgress.firstOrNull { it.goal.id == s.goalDetailId }?.let { p ->
        GoalDetailSheet(
            progress = p,
            deposits = d.deposits,
            onDeposit = { s.goalDepositId = p.goal.id },
            onWithdraw = { s.goalWithdrawId = p.goal.id },
            onEdit = { s.goalDetailId = 0L; s.goalEditorId = p.goal.id },
            onDeleteDeposit = { vm.deleteDeposit(it) },
            onDismiss = { s.goalDetailId = 0L }
        )
    }
    if (s.goalEditorId >= 0L) {
        val initial = d.goals.firstOrNull { it.id == s.goalEditorId }
        if (s.goalEditorId == 0L || initial != null) {
            androidx.compose.runtime.key(s.goalEditorId) {
                GoalEditorSheet(
                    initial = initial,
                    onDismiss = { s.goalEditorId = -1L },
                    onSave = { g ->
                        vm.saveGoal(g)
                        haptics.success()
                        s.goalEditorId = -1L
                    },
                    onDelete = { g ->
                        s.goalEditorId = -1L
                        s.pendingGoalDelete = g
                    }
                )
            }
        } else {
            LaunchedEffect(Unit) { s.goalEditorId = -1L }
        }
    }
    d.goalProgress.firstOrNull { it.goal.id == s.goalDepositId }?.let { p ->
        MoneyEntryDialog(
            title = "Setor ke ${p.goal.name.ifBlank { "target" }}",
            message = "Terkumpul ${Money.format(p.saved)} dari ${Money.format(p.goal.targetAmount)}",
            confirmText = "Setor",
            initialAmount = p.suggested,
            onDismiss = { s.goalDepositId = 0L },
            onDone = { amount, note ->
                vm.addDeposit(SavingsDeposit(goalId = p.goal.id, amount = amount, note = note), p.goal.name)
                haptics.success()
                s.goalDepositId = 0L
            }
        )
    }
    d.goalProgress.firstOrNull { it.goal.id == s.goalWithdrawId }?.let { p ->
        MoneyEntryDialog(
            title = "Ambil dari ${p.goal.name.ifBlank { "target" }}",
            message = "Terkumpul ${Money.format(p.saved)}",
            confirmText = "Ambil",
            maxAmount = p.saved,
            onDismiss = { s.goalWithdrawId = 0L },
            onDone = { amount, note ->
                vm.addDeposit(SavingsDeposit(goalId = p.goal.id, amount = -amount, note = note), p.goal.name)
                s.goalWithdrawId = 0L
            }
        )
    }
    s.pendingGoalDelete?.let { g ->
        NtAlert(
            title = "Hapus target?",
            message = "${g.name.ifBlank { "Target" }} beserta riwayat setorannya dihapus. Pilih Arsipkan di Edit bila ingin menyimpannya.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.deleteGoal(g); s.goalDetailId = 0L },
            onDismiss = { s.pendingGoalDelete = null }
        )
    }

    if (s.showDebtList) {
        DebtListSheet(
            items = d.debtStatus,
            onOpen = { s.showDebtList = false; s.debtDetailId = it.id },
            onAdd = { s.showDebtList = false; s.debtEditorId = 0L },
            onDismiss = { s.showDebtList = false }
        )
    }
    d.debtStatus.firstOrNull { it.debt.id == s.debtDetailId }?.let { st ->
        DebtDetailSheet(
            status = st,
            payments = d.debtPayments,
            onPay = { s.debtPayId = st.debt.id },
            onSettle = { settled -> vm.setDebtSettled(st.debt, settled); haptics.success() },
            onEdit = { s.debtDetailId = 0L; s.debtEditorId = st.debt.id },
            onDeletePayment = { vm.deleteDebtPayment(it) },
            onDismiss = { s.debtDetailId = 0L }
        )
    }
    if (s.debtEditorId >= 0L) {
        val initial = d.debts.firstOrNull { it.id == s.debtEditorId }
        if (s.debtEditorId == 0L || initial != null) {
            androidx.compose.runtime.key(s.debtEditorId) {
                DebtEditorSheet(
                    initial = initial,
                    onDismiss = { s.debtEditorId = -1L },
                    onSave = { d ->
                        vm.saveDebt(d)
                        haptics.success()
                        s.debtEditorId = -1L
                    },
                    onDelete = { d ->
                        s.debtEditorId = -1L
                        s.pendingDebtDelete = d
                    }
                )
            }
        } else {
            LaunchedEffect(Unit) { s.debtEditorId = -1L }
        }
    }
    d.debtStatus.firstOrNull { it.debt.id == s.debtPayId }?.let { st ->
        val owe = st.debt.directionType == DebtDirection.OWE
        MoneyEntryDialog(
            title = if (owe) "Bayar ke ${st.debt.person.ifBlank { "pemberi pinjaman" }}" else "Terima dari ${st.debt.person.ifBlank { "peminjam" }}",
            message = "Sisa ${Money.format(st.remaining)}",
            confirmText = "Simpan",
            initialAmount = st.remaining,
            maxAmount = st.remaining,
            onDismiss = { s.debtPayId = 0L },
            onDone = { amount, note ->
                vm.addDebtPayment(DebtPayment(debtId = st.debt.id, amount = amount, note = note))
                haptics.success()
                s.debtPayId = 0L
            }
        )
    }
    s.pendingDebtDelete?.let { d ->
        NtAlert(
            title = "Hapus catatan ini?",
            message = "${if (d.directionType == DebtDirection.OWE) "Utang ke" else "Piutang dari"} ${d.person.ifBlank { "seseorang" }} ${Money.format(d.amount)} beserta riwayat pembayarannya dihapus.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.deleteDebt(d); s.debtDetailId = 0L },
            onDismiss = { s.pendingDebtDelete = null }
        )
    }

    s.pendingRecurringDelete?.let { item ->
        NtAlert(
            title = "Hapus transaksi rutin?",
            message = "${item.name.ifBlank { "Transaksi rutin" }} tidak lagi dicatat atau diingatkan. Transaksi yang sudah tercatat tetap ada.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.deleteRecurring(item) },
            onDismiss = { s.pendingRecurringDelete = null }
        )
    }

    s.pendingDelete?.let { tx ->
        NtAlert(
            title = "Hapus transaksi?",
            message = "${txTitle(tx)} ${Money.format(tx.amount)} akan dihapus dari catatan.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.delete(tx) },
            onDismiss = { s.pendingDelete = null }
        )
    }
}
