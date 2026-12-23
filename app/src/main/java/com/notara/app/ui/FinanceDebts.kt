package com.notara.app.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NotificationsActive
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
import com.notara.app.data.Debt
import com.notara.app.data.DebtDirection
import com.notara.app.data.DebtMath
import com.notara.app.data.DebtPayment
import com.notara.app.data.Money
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.rowClick

/* Utang piutang: sisa, cicilan, dan pengingat jatuh tempo. */

private fun debtWhen(st: DebtMath.Status): String {
    val d = st.debt
    return when {
        st.settled -> "Lunas" + (if (d.settledAt > 0) " " + Fmt.dayMonth(d.settledAt) else "")
        st.daysLeft == null -> "Tanpa jatuh tempo"
        st.daysLeft < 0 -> "Lewat ${-st.daysLeft} hari"
        st.daysLeft == 0 -> "Jatuh tempo hari ini"
        st.daysLeft == 1 -> "Jatuh tempo besok"
        st.daysLeft <= 13 -> "Jatuh tempo ${st.daysLeft} hari lagi"
        else -> "Jatuh tempo " + Fmt.dayMonth(d.dueAt)
    }
}

@Composable
internal fun DebtSection(
    items: List<DebtMath.Status>,
    onOpen: (Debt) -> Unit,
    onPay: (Debt) -> Unit,
    onAdd: () -> Unit,
    onShowAll: () -> Unit
) {
    val c = Nt.colors
    val open = items.filter { !it.settled }
    PageHeader("Utang piutang", action = if (items.isEmpty()) null else "Semua (${items.size})", onAction = onShowAll)
    if (open.isEmpty()) {
        if (items.isEmpty()) PlanInvite("Siapa pinjam berapa, cicilannya, dan kapan jatuh temponya.", "Catat utang piutang", onAdd)
        else PlanInvite("Semua sudah lunas.", "Lihat semua", onShowAll)
        return
    }
    val totals = DebtMath.totals(items)
    Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        DebtTotal("Utang saya", totals.owe, Modifier.weight(1f))
        DebtTotal("Piutang", totals.lend, Modifier.weight(1f))
    }
    open.take(4).forEach { st -> DebtRow(st, inset = Nt.space.page, onOpen = { onOpen(st.debt) }, onPay = { onPay(st.debt) }) }
}

@Composable
private fun DebtTotal(label: String, amount: Long, modifier: Modifier) {
    val c = Nt.colors
    Column(modifier) {
        Text(label, fontSize = Nt.size.footnote, color = c.secondaryLabel)
        Text(fmtMoney(amount), style = Nt.text.amount, fontSize = Nt.size.heading, color = if (amount > 0) c.label else c.secondaryLabel, maxLines = 1)
    }
}

@Composable
private fun DebtRow(st: DebtMath.Status, inset: Dp = 16.dp, onOpen: () -> Unit, onPay: (() -> Unit)?) {
    val c = Nt.colors
    val owe = st.debt.directionType == DebtDirection.OWE
    Row(
        Modifier
            .fillMaxWidth()
            .rowClick(onClick = onOpen)
            .heightIn(min = 58.dp)
            .padding(horizontal = inset, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquare(
            if (owe) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
            when {
                st.settled -> c.gray
                owe -> c.red
                else -> c.green
            }
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                st.debt.person.ifBlank { "Tanpa nama" },
                fontSize = Nt.size.body,
                color = if (st.settled) c.secondaryLabel else c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                (if (owe) "Utang saya · " else "Piutang · ") + debtWhen(st),
                fontSize = Nt.size.footnote,
                color = if (st.overdue) c.red else c.secondaryLabel,
                fontWeight = if (st.overdue) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                fmtMoney(if (st.settled) st.debt.amount else st.remaining),
                fontSize = Nt.size.body,
                fontWeight = FontWeight.Medium,
                color = if (st.settled) c.secondaryLabel else c.label
            )
            if (onPay != null && !st.settled) {
                NtFilledButton(if (owe) "Bayar" else "Terima", Modifier.padding(top = 6.dp), compact = true, onClick = onPay)
            }
        }
    }
}

@Composable
internal fun DebtListSheet(
    items: List<DebtMath.Status>,
    onOpen: (Debt) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    var tab by rememberSaveable { mutableStateOf(0) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader(title = "Utang piutang", cancelText = "Tutup", confirmText = "Tambah", onCancel = onDismiss, onConfirm = onAdd)
            NtSegmented(
                options = listOf("Belum lunas", "Lunas"),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = Nt.space.sheet)
            )
            val shown = items.filter { if (tab == 0) !it.settled else it.settled }
            NtSection {
                if (shown.isEmpty()) {
                    NtRow(if (tab == 0) "Tidak ada yang belum lunas" else "Belum ada yang lunas")
                }
                shown.forEachIndexed { i, st ->
                    if (i > 0) SectionDivider(59.dp)
                    DebtRow(st, onOpen = { onOpen(st.debt) }, onPay = null)
                }
            }
        }
    }
}

private val DebtRemindOptions = listOf(
    Debt.NO_REMINDER to "Tanpa pengingat",
    0 to "Hari H, 09.00",
    1 to "1 hari sebelumnya",
    3 to "3 hari sebelumnya",
    7 to "1 minggu sebelumnya"
)

/** Jatuh tempo bawaan: sebulan lagi. */
private fun defaultDue(): Long = java.util.Calendar.getInstance().apply {
    add(java.util.Calendar.MONTH, 1)
    set(java.util.Calendar.HOUR_OF_DAY, 12)
    set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0)
    set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

@Composable
internal fun DebtEditorSheet(
    initial: Debt?,
    onDismiss: () -> Unit,
    onSave: (Debt) -> Unit,
    onDelete: (Debt) -> Unit
) {
    val c = Nt.colors
    val isNew = initial == null || initial.id == 0L
    var direction by rememberSaveable { mutableStateOf(initial?.directionType ?: DebtDirection.OWE) }
    var person by rememberSaveable { mutableStateOf(initial?.person ?: "") }
    var amountField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(formatAmountField(initial?.amount?.toString() ?: ""))
    }
    var note by rememberSaveable { mutableStateOf(initial?.note ?: "") }
    var startedAt by rememberSaveable { mutableStateOf(initial?.startedAt ?: System.currentTimeMillis()) }
    var hasDue by rememberSaveable { mutableStateOf(if (initial == null) true else initial.dueAt > 0L) }
    var dueAt by rememberSaveable { mutableStateOf(initial?.dueAt?.takeIf { it > 0L } ?: defaultDue()) }
    var remind by rememberSaveable { mutableStateOf(initial?.remindDaysBefore ?: 1) }

    val amount = Money.parseInput(amountField.text) ?: 0L
    val valid = amount > 0L && person.isNotBlank()

    NtSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)
        ) {
            SheetHeader(
                title = if (isNew) "Utang piutang baru" else "Ubah",
                confirmText = if (isNew) "Tambah" else "Simpan",
                confirmEnabled = valid,
                onCancel = onDismiss,
                onConfirm = {
                    val base = initial ?: Debt(person = "", amount = amount)
                    onSave(
                        base.copy(
                            direction = direction.name,
                            person = person.trim(),
                            amount = amount,
                            note = note.trim(),
                            startedAt = startedAt,
                            dueAt = if (hasDue) dueAt else 0L,
                            remindDaysBefore = if (hasDue) remind else Debt.NO_REMINDER
                        )
                    )
                }
            )

            NtSegmented(
                options = listOf("Saya berutang", "Orang berutang ke saya"),
                selected = DebtDirection.entries.indexOf(direction),
                onSelect = { direction = DebtDirection.entries[it] },
                modifier = Modifier.padding(horizontal = Nt.space.sheet).padding(top = 4.dp)
            )

            NtSection {
                CellTextField(
                    person,
                    { person = it.take(60) },
                    if (direction == DebtDirection.OWE) "Berutang ke siapa?" else "Siapa yang berutang?"
                )
                SectionDivider()
                AmountInput(amountField, { amountField = it })
                SectionDivider()
                CellTextField(note, { note = it.take(120) }, "Catatan (mis. untuk beli bensin)")
            }

            NtSection(header = "Waktu") {
                DateTimeRows("Tanggal pinjam", startedAt, { startedAt = it }, showTime = false)
                SectionDivider(59.dp)
                NtRow(
                    title = "Ada jatuh tempo",
                    icon = Icons.Rounded.Event,
                    trailing = { NtSwitch(hasDue, { hasDue = it }) }
                )
                if (hasDue) {
                    SectionDivider(59.dp)
                    DateTimeRows("Jatuh tempo", dueAt, { dueAt = it }, showTime = false)
                    SectionDivider(59.dp)
                    MenuPickerRow(
                        title = "Ingatkan",
                        value = DebtRemindOptions.firstOrNull { it.first == remind }?.second ?: "$remind hari sebelumnya",
                        options = DebtRemindOptions,
                        onPick = { remind = it },
                        icon = Icons.Rounded.NotificationsActive
                    )
                }
            }

            if (!isNew && initial != null) {
                NtSection(footer = "Riwayat pembayarannya ikut terhapus.") {
                    NtActionRow("Hapus", color = c.red, centered = true) { onDelete(initial) }
                }
            }
        }
    }
}

@Composable
internal fun DebtDetailSheet(
    status: DebtMath.Status,
    payments: List<DebtPayment>,
    onPay: () -> Unit,
    onSettle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDeletePayment: (DebtPayment) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    val d = status.debt
    val owe = d.directionType == DebtDirection.OWE
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader(title = d.person.ifBlank { "Utang piutang" }, cancelText = "Tutup", confirmText = "Edit", onCancel = onDismiss, onConfirm = onEdit)
            Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
                Text(if (owe) "Sisa utang saya" else "Sisa piutang", fontSize = Nt.size.callout, color = c.secondaryLabel)
                Text(Money.format(status.remaining), style = Nt.text.amount, fontSize = Nt.size.hero, color = if (status.settled) c.accent else c.label)
                StemProgress(status.fraction, Modifier.padding(top = 12.dp, bottom = 12.dp))
                Text("${Money.format(status.paid)} sudah ${if (owe) "dibayar" else "diterima"} dari ${Money.format(d.amount)}", fontSize = Nt.size.callout, color = c.label)
                Text(
                    debtWhen(status) + ", dipinjam " + Fmt.mediumDate(d.startedAt), fontSize = Nt.size.footnote,
                    color = if (status.overdue) c.red else c.secondaryLabel, modifier = Modifier.padding(top = 2.dp)
                )
                if (d.note.isNotBlank()) Text(d.note, fontSize = Nt.size.callout, color = c.label, modifier = Modifier.padding(top = 8.dp))
                if (!status.settled) NtFilledButton(if (owe) "Catat pembayaran" else "Catat uang diterima", Modifier.fillMaxWidth().padding(top = 18.dp), onClick = onPay)
            }

            NtSection {
                NtActionRow(if (status.settled) "Tandai belum lunas" else "Tandai lunas") { onSettle(!status.settled) }
            }

            val history = payments.filter { it.debtId == d.id }.sortedByDescending { it.paidAt }
            NtSection(
                header = "Riwayat pembayaran",
                footer = if (history.isEmpty()) null else "Tekan lama baris untuk menghapusnya."
            ) {
                if (history.isEmpty()) {
                    NtRow("Belum ada pembayaran", subtitle = "Cicilan dicatat di sini dan mengurangi sisanya.")
                }
                history.take(60).forEachIndexed { i, p ->
                    if (i > 0) SectionDivider()
                    var confirm by remember(p.id) { mutableStateOf(false) }
                    NtRow(
                        title = Money.format(p.amount),
                        subtitle = listOf(Fmt.mediumDate(p.paidAt), p.note).filter { it.isNotBlank() }.joinToString(" · "),
                        onLongClick = { confirm = true }
                    )
                    if (confirm) {
                        NtAlert(
                            title = "Hapus pembayaran?",
                            message = "${Money.format(p.amount)} pada ${Fmt.mediumDate(p.paidAt)} dihapus dan sisanya bertambah lagi.",
                            confirmText = "Hapus",
                            destructive = true,
                            onConfirm = { onDeletePayment(p) },
                            onDismiss = { confirm = false }
                        )
                    }
                }
            }
        }
    }
}
