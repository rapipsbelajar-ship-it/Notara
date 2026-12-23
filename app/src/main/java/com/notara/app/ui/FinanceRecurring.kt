package com.notara.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.Money
import com.notara.app.data.RecurringMath
import com.notara.app.data.RecurringTx
import com.notara.app.data.RepeatType
import com.notara.app.data.TxType
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.rowClick

/* Transaksi rutin: tagihan, langganan, gaji. */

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
    PageHeader("Transaksi rutin", action = if (items.isEmpty()) null else "Semua (${items.size})", onAction = onShowAll)
    if (active.isEmpty()) {
        if (items.isEmpty()) PlanInvite("Kos, pulsa, internet, langganan, atau gaji. Diingatkan sebelum jatuh tempo.", "Tambah transaksi rutin", onAdd)
        else PlanInvite("Semua transaksi rutin sedang dijeda.", "Lihat semua", onShowAll)
        return
    }
    val monthly = active.filter { it.txType == TxType.EXPENSE }.sumOf { RecurringMath.monthlyEquivalent(it) }
    if (monthly > 0) Text(
        "Sekitar ${fmtMoney(monthly)} per bulan", fontSize = Nt.size.callout, color = c.secondaryLabel,
        modifier = Modifier.padding(horizontal = Nt.space.page).padding(bottom = 4.dp)
    )
    active.take(4).forEach { item -> RecurringRow(item, now, inset = Nt.space.page, onOpen = { onOpen(item) }, onLog = { onLog(item) }) }
}

@Composable
internal fun RecurringRow(item: RecurringTx, now: Long, inset: Dp = 16.dp, onOpen: () -> Unit, onLog: () -> Unit) {
    val c = Nt.colors
    val (icon, color) = categoryStyle(item.category, item.txType)
    val due = recurringIsDue(item, now)
    Row(
        Modifier
            .fillMaxWidth()
            .rowClick(onClick = onOpen)
            .heightIn(min = 58.dp)
            .padding(horizontal = inset, vertical = 10.dp),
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
                (if (item.txType == TxType.INCOME) "+" else if (item.txType == TxType.EXPENSE) "−" else "") + fmtMoney(item.amount),
                fontSize = Nt.size.body,
                fontWeight = FontWeight.Medium,
                color = amountColor(item.txType)
            )
            if (due) {
                NtFilledButton("Catat", Modifier.padding(top = 6.dp), compact = true, onClick = onLog)
            }
        }
    }
}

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
    NtSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp)
        ) {
            SheetHeader(
                title = "Transaksi rutin",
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

    NtSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(bottom = 32.dp)
        ) {
            SheetHeader(
                title = if (isNew) "Transaksi rutin baru" else "Transaksi rutin",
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
                AmountInput(amountField, { amountField = it })
            }

            SectionHeader("Kategori")
            val options = (categoriesFor(type) + listOf(category)).filter { it.isNotBlank() }.distinct()
            ChipFlow {
                options.forEach { opt -> NtChip(opt, selected = opt == category, onClick = { category = opt }) }
                NtChip("Kategori baru", selected = false, onClick = { prompt = "category" })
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
                    icon = Icons.Rounded.Autorenew
                )
                SectionDivider(59.dp)
                DateTimeRows("Jatuh tempo", due, { due = it })
                SectionDivider(59.dp)
                MenuPickerRow(
                    title = "Ingatkan",
                    value = RemindOptions.firstOrNull { it.first == remind }?.second ?: "${remind} hari sebelumnya",
                    options = RemindOptions,
                    onPick = { remind = it },
                    icon = Icons.Rounded.NotificationsActive
                )
            }

            NtSection(
                footer = if (autoLog) "Saat jatuh tempo, transaksi langsung masuk catatan keuangan (cocok untuk langganan yang ditagih otomatis)."
                else "Saat jatuh tempo kamu diingatkan, lalu ketuk Catat setelah benar-benar dibayar."
            ) {
                NtRow(
                    title = "Catat otomatis",
                    icon = Icons.Rounded.Bolt,
                    trailing = { NtSwitch(autoLog, { autoLog = it }) }
                )
                if (!isNew) {
                    SectionDivider(59.dp)
                    NtRow(
                        title = "Aktif",
                        icon = Icons.Rounded.PowerSettingsNew,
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
                    NtActionRow("Hapus transaksi rutin", color = c.red, centered = true) { onDelete(initial) }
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
