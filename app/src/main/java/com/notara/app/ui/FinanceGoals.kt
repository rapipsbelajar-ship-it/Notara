package com.notara.app.ui

import com.notara.app.ui.kit.Nt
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.Debt
import com.notara.app.data.DebtDirection
import com.notara.app.data.DebtMath
import com.notara.app.data.DebtPayment
import com.notara.app.data.Money
import com.notara.app.data.RepeatType
import com.notara.app.data.SavingsDeposit
import com.notara.app.data.SavingsGoal
import com.notara.app.data.SavingsMath
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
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
 * v1.9 tab Keuangan: target tabungan (progres + pengingat setoran) dan
 * utang piutang (sisa, cicilan, pengingat jatuh tempo).
 */

// ---------------------------------------------------------------- Umum

/** Ikon target tabungan; indeks disimpan di [SavingsGoal.iconIndex]. */
internal val GoalIcons: List<ImageVector> = listOf(
    Icons.Filled.Savings, Icons.Filled.PhoneAndroid, Icons.Filled.Laptop, Icons.Filled.TwoWheeler,
    Icons.Filled.DirectionsCar, Icons.Filled.Home, Icons.Filled.Flight, Icons.Filled.School,
    Icons.Filled.Favorite, Icons.Filled.CardGiftcard
)

@Composable
internal fun goalColor(index: Int): Color {
    val c = Nt.colors
    val list = listOf(c.green, c.blue, c.indigo, c.orange, c.red, c.teal, c.purple, c.yellow, c.pink, c.gray)
    return list[Math.floorMod(index, list.size)]
}

internal fun goalIcon(index: Int): ImageVector = GoalIcons[Math.floorMod(index, GoalIcons.size)]

/** Pil kecil berwarna untuk aksi cepat di baris (Setor, Bayar). */
@Composable
private fun PillButton(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text,
        color = Nt.colors.onTint,
        fontSize = Nt.size.footnote,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .padding(top = 3.dp)
            .clip(CircleShape)
            .background(color)
            .bounceClick(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 3.dp)
    )
}

/** Kolom nominal besar "Rp 25.000" yang dipakai di lembar tabungan & utang. */
@Composable
private fun AmountInput(field: TextFieldValue, onChange: (TextFieldValue) -> Unit, size: Int = 24) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Rp", fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = c.secondaryLabel)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (field.text.isEmpty()) Text("0", fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = c.tertiaryLabel)
            BasicTextField(
                value = field,
                onValueChange = { onChange(formatAmountField(it.text, field)) },
                singleLine = true,
                textStyle = TextStyle(fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = c.label),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Dialog isi nominal + catatan singkat (setoran tabungan, pembayaran utang).
 * [maxAmount] bila diisi: nominal lebih besar ditolak (mis. ambil melebihi saldo).
 */
@Composable
internal fun MoneyEntryDialog(
    title: String,
    message: String?,
    confirmText: String,
    initialAmount: Long? = null,
    maxAmount: Long? = null,
    notePlaceholder: String = "Catatan (opsional)",
    onDismiss: () -> Unit,
    onDone: (amount: Long, note: String) -> Unit
) {
    val c = Nt.colors
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(formatAmountField(initialAmount?.takeIf { it > 0 }?.toString() ?: ""))
    }
    var note by rememberSaveable { mutableStateOf("") }
    val amount = Money.parseInput(field.text) ?: 0L
    val tooMuch = maxAmount != null && amount > maxAmount
    val ok = amount > 0L && !tooMuch
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.elevated,
        shape = Nt.shape.large,
        title = { Text(title, color = c.label, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                if (message != null) {
                    Text(message, fontSize = Nt.size.small, color = c.secondaryLabel)
                    Spacer(Modifier.height(10.dp))
                }
                Box(Modifier.clip(Nt.shape.small).background(c.fill)) {
                    AmountInput(field, { field = it }, size = 20)
                }
                if (tooMuch) {
                    Text(
                        "Lebih dari ${Money.format(maxAmount ?: 0L)}",
                        fontSize = Nt.size.footnote,
                        color = c.red,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.clip(Nt.shape.small).background(c.fill)) {
                    CellTextField(note, { note = it.take(80) }, notePlaceholder)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { if (ok) onDone(amount, note.trim()) }, enabled = ok) {
                Text(confirmText, color = if (ok) c.accent else c.tertiaryLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal", color = c.accent) } }
    )
}

// ------------------------------------------------------- Target tabungan

private fun perLabel(per: RepeatType): String = when (per) {
    RepeatType.DAILY -> "hari"
    RepeatType.WEEKLY -> "minggu"
    else -> "bulan"
}

/** Keterangan singkat di bawah bilah progres. */
private fun goalHint(p: SavingsMath.Progress): String = when {
    p.goal.archived -> "Diarsipkan"
    p.reached -> "Target tercapai"
    p.overdue -> "Lewat target " + Fmt.dayMonth(p.goal.deadline) + " · kurang " + Money.format(p.remaining)
    p.suggested != null && p.goal.deadline > 0L ->
        "Setor ${Money.format(p.suggested)}/${perLabel(p.suggestedPer)} agar tercapai ${Fmt.dayMonth(p.goal.deadline)}"
    p.suggested != null -> "Saran setor ${Money.format(p.suggested)}/${perLabel(p.suggestedPer)}"
    else -> "Kurang " + Money.format(p.remaining)
}

@Composable
internal fun SavingsSection(
    items: List<SavingsMath.Progress>,
    onOpen: (SavingsGoal) -> Unit,
    onDeposit: (SavingsGoal) -> Unit,
    onAdd: () -> Unit,
    onShowAll: () -> Unit
) {
    val c = Nt.colors
    val active = items.filter { !it.goal.archived }
    HeaderWithAction("Target tabungan", if (items.isEmpty()) null else "Semua (${items.size})", onShowAll)
    Card {
        if (active.isEmpty()) {
            NtRow(
                title = if (items.isEmpty()) "Buat target tabungan" else "Semua target diarsipkan",
                subtitle = if (items.isEmpty()) "Mis. HP baru atau liburan. Lihat progresnya dan dapat pengingat setor." else null,
                icon = Icons.Filled.Savings,
                iconColor = c.green,
                chevron = true,
                onClick = if (items.isEmpty()) onAdd else onShowAll
            )
        } else {
            active.take(3).forEachIndexed { index, p ->
                if (index > 0) SectionDivider(59.dp)
                GoalRow(p, onOpen = { onOpen(p.goal) }, onDeposit = { onDeposit(p.goal) })
            }
            val (saved, target) = SavingsMath.totals(active)
            if (active.size > 1) {
                SectionDivider()
                Text(
                    "Terkumpul ${fmtMoney(saved)} dari ${fmtMoney(target)}",
                    fontSize = Nt.size.footnote,
                    color = c.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun GoalRow(p: SavingsMath.Progress, onOpen: () -> Unit, onDeposit: (() -> Unit)?) {
    val c = Nt.colors
    val color = goalColor(p.goal.iconIndex)
    Row(
        Modifier
            .fillMaxWidth()
            .rowClick(onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquare(goalIcon(p.goal.iconIndex), if (p.goal.archived) c.gray else color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    p.goal.name.ifBlank { "Target" },
                    fontSize = Nt.size.body,
                    color = c.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${(p.fraction * 100).toInt()}%",
                    fontSize = Nt.size.small,
                    fontWeight = FontWeight.SemiBold,
                    color = if (p.reached) c.green else c.secondaryLabel
                )
            }
            Spacer(Modifier.height(5.dp))
            ProgressBar(p.fraction, if (p.reached) c.green else color)
            Spacer(Modifier.height(3.dp))
            Text(
                "${fmtMoney(p.saved)} dari ${fmtMoney(p.goal.targetAmount)}",
                fontSize = Nt.size.caption,
                color = c.secondaryLabel
            )
            Text(
                goalHint(p),
                fontSize = Nt.size.caption,
                color = if (p.overdue) c.orange else c.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onDeposit != null && !p.reached && !p.goal.archived) {
            Spacer(Modifier.width(8.dp))
            PillButton("Setor", c.green, onDeposit)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalListSheet(
    items: List<SavingsMath.Progress>,
    onOpen: (SavingsGoal) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = "Target Tabungan", cancelText = "Tutup", confirmText = "Tambah", onCancel = onDismiss, onConfirm = onAdd)
                if (items.isEmpty()) {
                    NtSection { NtRow("Belum ada target", subtitle = "Ketuk Tambah untuk membuat target tabungan.") }
                }
                val active = items.filter { !it.goal.archived }
                val archived = items.filter { it.goal.archived }
                if (active.isNotEmpty()) {
                    NtSection(header = "Aktif") {
                        active.forEachIndexed { i, p ->
                            if (i > 0) SectionDivider(59.dp)
                            GoalRow(p, onOpen = { onOpen(p.goal) }, onDeposit = null)
                        }
                    }
                }
                if (archived.isNotEmpty()) {
                    NtSection(header = "Arsip") {
                        archived.forEachIndexed { i, p ->
                            if (i > 0) SectionDivider(59.dp)
                            GoalRow(p, onOpen = { onOpen(p.goal) }, onDeposit = null)
                        }
                    }
                }
            }
        }
    }
}

private val GoalRepeatOptions = listOf(
    RepeatType.MONTHLY to "Setiap bulan",
    RepeatType.WEEKLY to "Setiap minggu",
    RepeatType.DAILY to "Setiap hari"
)

/** Waktu bawaan pengingat setoran: besok jam 19.00. */
private fun defaultRemindAt(): Long = java.util.Calendar.getInstance().apply {
    add(java.util.Calendar.DAY_OF_YEAR, 1)
    set(java.util.Calendar.HOUR_OF_DAY, 19)
    set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0)
    set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

/** Tenggat bawaan: 6 bulan lagi. */
private fun defaultDeadline(): Long = java.util.Calendar.getInstance().apply {
    add(java.util.Calendar.MONTH, 6)
    set(java.util.Calendar.HOUR_OF_DAY, 12)
    set(java.util.Calendar.MINUTE, 0)
    set(java.util.Calendar.SECOND, 0)
    set(java.util.Calendar.MILLISECOND, 0)
}.timeInMillis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalEditorSheet(
    initial: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit,
    onDelete: (SavingsGoal) -> Unit
) {
    val c = Nt.colors
    val isNew = initial == null || initial.id == 0L
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var targetField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(formatAmountField(initial?.targetAmount?.toString() ?: ""))
    }
    var iconIndex by rememberSaveable { mutableStateOf(initial?.iconIndex ?: 0) }
    var hasDeadline by rememberSaveable { mutableStateOf((initial?.deadline ?: 0L) > 0L) }
    var deadline by rememberSaveable { mutableStateOf(initial?.deadline?.takeIf { it > 0L } ?: defaultDeadline()) }
    var remind by rememberSaveable { mutableStateOf(if (initial == null) true else initial.hasReminder) }
    var remindAt by rememberSaveable { mutableStateOf(initial?.remindAt?.takeIf { it > 0L } ?: defaultRemindAt()) }
    var repeat by rememberSaveable {
        mutableStateOf(initial?.remindRepeatType?.takeIf { it != RepeatType.NONE && it != RepeatType.YEARLY } ?: RepeatType.MONTHLY)
    }
    var suggestField by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(formatAmountField(initial?.remindAmount?.takeIf { it > 0 }?.toString() ?: ""))
    }
    var archived by rememberSaveable { mutableStateOf(initial?.archived ?: false) }

    val target = Money.parseInput(targetField.text) ?: 0L
    val valid = target > 0L && name.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = if (isNew) "Target Baru" else "Edit Target",
                    confirmText = if (isNew) "Tambah" else "Simpan",
                    confirmEnabled = valid,
                    onCancel = onDismiss,
                    onConfirm = {
                        val base = initial ?: SavingsGoal(name = "", targetAmount = target)
                        onSave(
                            base.copy(
                                name = name.trim(),
                                targetAmount = target,
                                iconIndex = iconIndex,
                                deadline = if (hasDeadline) deadline else 0L,
                                remindAt = if (remind) remindAt else 0L,
                                remindRepeat = repeat.name,
                                remindAmount = Money.parseInput(suggestField.text) ?: 0L,
                                archived = archived
                            )
                        )
                    }
                )

                NtSection {
                    CellTextField(name, { name = it.take(60) }, "Nama target (mis. HP baru, Liburan)")
                    SectionDivider()
                    AmountInput(targetField, { targetField = it })
                }

                SectionHeader("Ikon")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(GoalIcons) { i, icon ->
                        val selected = i == iconIndex
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (selected) goalColor(i) else cellColor())
                                .bounceClick { iconIndex = i },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, null, tint = if (selected) Nt.colors.onTint else goalColor(i), modifier = Modifier.size(24.dp))
                        }
                    }
                }

                NtSection(
                    header = "Tenggat",
                    footer = if (hasDeadline) "Notara menghitung berapa yang perlu disetor tiap periode agar tercapai tepat waktu." else null
                ) {
                    NtRow(
                        title = "Punya tanggal target",
                        icon = Icons.Filled.Event,
                        iconColor = c.red,
                        trailing = { NtSwitch(hasDeadline, { hasDeadline = it }) }
                    )
                    if (hasDeadline) {
                        SectionDivider(59.dp)
                        DateTimeRows("Tercapai pada", deadline, { deadline = it }, showTime = false)
                    }
                }

                NtSection(
                    header = "Pengingat setor",
                    footer = if (remind) "Pengingat muncul di tab Pengingat dan berhenti sendiri saat target tercapai. " +
                        "Kosongkan saran setor agar dihitung otomatis." else null
                ) {
                    NtRow(
                        title = "Ingatkan untuk setor",
                        icon = Icons.Filled.NotificationsActive,
                        iconColor = c.orange,
                        trailing = { NtSwitch(remind, { remind = it }) }
                    )
                    if (remind) {
                        SectionDivider(59.dp)
                        MenuPickerRow(
                            title = "Ulangi",
                            value = GoalRepeatOptions.firstOrNull { it.first == repeat }?.second ?: "Setiap bulan",
                            options = GoalRepeatOptions,
                            onPick = { repeat = it },
                            icon = Icons.Filled.Autorenew,
                            iconColor = c.gray
                        )
                        SectionDivider(59.dp)
                        DateTimeRows("Mulai", remindAt, { remindAt = it })
                        SectionDivider()
                        Text(
                            "Saran setor tiap kali (opsional)",
                            fontSize = Nt.size.footnote,
                            color = c.secondaryLabel,
                            modifier = Modifier.padding(start = 16.dp, top = 10.dp)
                        )
                        AmountInput(suggestField, { suggestField = it }, size = 18)
                    }
                }

                if (!isNew && initial != null) {
                    NtSection(footer = "Target di arsip tidak tampil di tab Keuangan dan tidak diingatkan.") {
                        NtRow(
                            title = "Arsipkan",
                            icon = Icons.Filled.Archive,
                            iconColor = c.gray,
                            trailing = { NtSwitch(archived, { archived = it }) }
                        )
                    }
                    NtSection {
                        NtActionRow("Hapus Target", color = c.red, centered = true) { onDelete(initial) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalDetailSheet(
    progress: SavingsMath.Progress,
    deposits: List<SavingsDeposit>,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit,
    onDeleteDeposit: (SavingsDeposit) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    val goal = progress.goal
    val color = goalColor(goal.iconIndex)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = goal.name.ifBlank { "Target" }, cancelText = "Tutup", confirmText = "Edit", onCancel = onDismiss, onConfirm = onEdit)
                Card {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconSquare(goalIcon(goal.iconIndex), color, size = 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(Money.format(progress.saved), fontSize = Nt.size.title, fontWeight = FontWeight.Bold, color = c.label)
                                Text("dari ${Money.format(goal.targetAmount)}", fontSize = Nt.size.small, color = c.secondaryLabel)
                            }
                            Text(
                                "${(progress.fraction * 100).toInt()}%",
                                fontSize = Nt.size.heading,
                                fontWeight = FontWeight.SemiBold,
                                color = if (progress.reached) c.green else color
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        ProgressBar(progress.fraction, if (progress.reached) c.green else color)
                        Spacer(Modifier.height(8.dp))
                        Text(goalHint(progress), fontSize = Nt.size.footnote, color = if (progress.overdue) c.orange else c.secondaryLabel)
                        if (goal.deadline > 0L && !progress.reached) {
                            Text(
                                "Target tanggal: ${Fmt.mediumDate(goal.deadline)}" +
                                    (if (progress.periodsLeft > 0) " · ${progress.periodsLeft}× setor lagi" else ""),
                                fontSize = Nt.size.footnote,
                                color = c.secondaryLabel
                            )
                        }
                        if (goal.hasReminder && !progress.reached && !goal.archived) {
                            Text(
                                "Pengingat: " + (GoalRepeatOptions.firstOrNull { it.first == goal.remindRepeatType }?.second ?: "Setiap bulan").lowercase() +
                                    ", jam " + Fmt.time(goal.remindAt),
                                fontSize = Nt.size.footnote,
                                color = c.secondaryLabel
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Setor",
                                color = Nt.colors.onTint,
                                fontSize = Nt.size.body,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(Nt.shape.medium)
                                    .background(c.green)
                                    .bounceClick(onClick = onDeposit)
                                    .padding(vertical = 11.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Text(
                                "Ambil",
                                color = if (progress.saved > 0) c.label else c.tertiaryLabel,
                                fontSize = Nt.size.body,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(Nt.shape.medium)
                                    .background(c.fill)
                                    .bounceClick { if (progress.saved > 0) onWithdraw() }
                                    .padding(vertical = 11.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                val history = deposits.filter { it.goalId == goal.id }.sortedByDescending { it.occurredAt }
                NtSection(
                    header = "Riwayat",
                    footer = if (history.isEmpty()) null else "Tekan lama baris untuk menghapusnya."
                ) {
                    if (history.isEmpty()) {
                        NtRow("Belum ada setoran", subtitle = "Ketuk Setor setiap kali kamu menyisihkan uang.")
                    }
                    history.take(60).forEachIndexed { i, d ->
                        if (i > 0) SectionDivider()
                        var confirm by remember(d.id) { mutableStateOf(false) }
                        NtRow(
                            title = if (d.amount >= 0) "Setor" else "Ambil",
                            subtitle = listOf(Fmt.mediumDate(d.occurredAt), d.note).filter { it.isNotBlank() }.joinToString(" · "),
                            trailing = {
                                Text(
                                    Money.format(d.amount, withSign = true),
                                    fontSize = Nt.size.body,
                                    fontWeight = FontWeight.Medium,
                                    color = if (d.amount >= 0) c.green else c.red
                                )
                            },
                            onLongClick = { confirm = true }
                        )
                        if (confirm) {
                            NtAlert(
                                title = "Hapus catatan ini?",
                                message = "${if (d.amount >= 0) "Setoran" else "Pengambilan"} ${Money.format(kotlin.math.abs(d.amount))} pada ${Fmt.mediumDate(d.occurredAt)} dihapus dari riwayat.",
                                confirmText = "Hapus",
                                destructive = true,
                                onConfirm = { onDeleteDeposit(d) },
                                onDismiss = { confirm = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------- Utang piutang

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
    HeaderWithAction("Utang piutang", if (items.isEmpty()) null else "Semua (${items.size})", onShowAll)
    Card {
        if (open.isEmpty()) {
            NtRow(
                title = if (items.isEmpty()) "Catat utang atau piutang" else "Semua sudah lunas",
                subtitle = if (items.isEmpty()) "Siapa pinjam berapa, cicilannya, dan pengingat jatuh tempo." else null,
                icon = Icons.Filled.Handshake,
                iconColor = c.purple,
                chevron = true,
                onClick = if (items.isEmpty()) onAdd else onShowAll
            )
        } else {
            val totals = DebtMath.totals(items)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Utang saya", fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    Text(fmtMoney(totals.owe), fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = if (totals.owe > 0) c.red else c.label)
                }
                Column(Modifier.weight(1f)) {
                    Text("Piutang", fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    Text(fmtMoney(totals.lend), fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = if (totals.lend > 0) c.green else c.label)
                }
            }
            open.take(4).forEach { st ->
                SectionDivider(59.dp)
                DebtRow(st, onOpen = { onOpen(st.debt) }, onPay = { onPay(st.debt) })
            }
        }
    }
}

@Composable
private fun DebtRow(st: DebtMath.Status, onOpen: () -> Unit, onPay: (() -> Unit)?) {
    val c = Nt.colors
    val owe = st.debt.directionType == DebtDirection.OWE
    Row(
        Modifier
            .fillMaxWidth()
            .rowClick(onClick = onOpen)
            .heightIn(min = 58.dp)
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquare(
            if (owe) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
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
                PillButton(if (owe) "Bayar" else "Terima", c.accent, onPay)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtListSheet(
    items: List<DebtMath.Status>,
    onOpen: (Debt) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    var tab by rememberSaveable { mutableStateOf(0) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = "Utang Piutang", cancelText = "Tutup", confirmText = "Tambah", onCancel = onDismiss, onConfirm = onAdd)
                NtSegmented(
                    options = listOf("Belum lunas", "Lunas"),
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.padding(horizontal = 16.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = if (isNew) "Utang Piutang Baru" else "Edit",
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
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = 4.dp)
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
                        icon = Icons.Filled.Event,
                        iconColor = c.orange,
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
                            icon = Icons.Filled.NotificationsActive,
                            iconColor = c.red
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
}

@OptIn(ExperimentalMaterial3Api::class)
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = d.person.ifBlank { "Utang piutang" }, cancelText = "Tutup", confirmText = "Edit", onCancel = onDismiss, onConfirm = onEdit)
                Card {
                    Column(Modifier.padding(16.dp)) {
                        Text(if (owe) "Sisa utang saya" else "Sisa piutang", fontSize = Nt.size.small, color = c.secondaryLabel)
                        Text(
                            Money.format(status.remaining),
                            fontSize = Nt.size.display,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                status.settled -> c.green
                                owe -> c.red
                                else -> c.label
                            }
                        )
                        Text(
                            "Dari ${Money.format(d.amount)} · sudah ${if (owe) "dibayar" else "diterima"} ${Money.format(status.paid)}",
                            fontSize = Nt.size.footnote,
                            color = c.secondaryLabel
                        )
                        Spacer(Modifier.height(10.dp))
                        ProgressBar(status.fraction, if (status.settled) c.green else c.accent)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            debtWhen(status) + " · dipinjam " + Fmt.mediumDate(d.startedAt),
                            fontSize = Nt.size.footnote,
                            color = if (status.overdue) c.red else c.secondaryLabel
                        )
                        if (d.note.isNotBlank()) {
                            Text(d.note, fontSize = Nt.size.small, color = c.label, modifier = Modifier.padding(top = 6.dp))
                        }
                        if (!status.settled) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                if (owe) "Catat pembayaran" else "Catat uang diterima",
                                color = Nt.colors.onTint,
                                fontSize = Nt.size.body,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(Nt.shape.medium)
                                    .background(c.accent)
                                    .bounceClick(onClick = onPay)
                                    .padding(vertical = 11.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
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
}
