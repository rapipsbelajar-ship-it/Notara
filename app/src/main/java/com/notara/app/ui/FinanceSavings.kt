package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notara.app.data.Money
import com.notara.app.data.RepeatType
import com.notara.app.data.SavingsDeposit
import com.notara.app.data.SavingsGoal
import com.notara.app.data.SavingsMath
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rowClick

/* Target tabungan: kemajuan, setoran, dan pengingatnya. */

/** Ikon target tabungan; indeks disimpan di [SavingsGoal.iconIndex]. */
internal val GoalIcons: List<ImageVector> = listOf(
    Icons.Rounded.Savings, Icons.Rounded.PhoneAndroid, Icons.Rounded.Laptop, Icons.Rounded.TwoWheeler,
    Icons.Rounded.DirectionsCar, Icons.Rounded.Home, Icons.Rounded.Flight, Icons.Rounded.School,
    Icons.Rounded.Favorite, Icons.Rounded.CardGiftcard
)

@Composable
internal fun goalColor(index: Int): Color {
    val c = Nt.colors
    val list = listOf(c.green, c.blue, c.indigo, c.orange, c.red, c.teal, c.purple, c.yellow, c.pink, c.gray)
    return list[Math.floorMod(index, list.size)]
}

internal fun goalIcon(index: Int): ImageVector = GoalIcons[Math.floorMod(index, GoalIcons.size)]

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
    PageHeader("Target tabungan", action = if (items.isEmpty()) null else "Semua (${items.size})", onAction = onShowAll)
    if (active.isEmpty()) {
        if (items.isEmpty()) PlanInvite("HP baru, liburan, atau dana darurat. Notara menghitung setorannya dan mengingatkan.", "Buat target", onAdd)
        else PlanInvite("Semua target sudah diarsipkan.", "Lihat semua", onShowAll)
        return
    }
    active.take(3).forEach { p -> GoalRow(p, inset = Nt.space.page, onOpen = { onOpen(p.goal) }, onDeposit = { onDeposit(p.goal) }) }
    if (active.size > 1) {
        val (saved, target) = SavingsMath.totals(active)
        Text(
            "Terkumpul ${fmtMoney(saved)} dari ${fmtMoney(target)}", fontSize = Nt.size.callout, color = c.secondaryLabel,
            modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 6.dp)
        )
    }
}

@Composable
private fun GoalRow(p: SavingsMath.Progress, inset: Dp = 16.dp, onOpen: () -> Unit, onDeposit: (() -> Unit)?) {
    val c = Nt.colors
    val color = if (p.goal.archived) c.gray else goalColor(p.goal.iconIndex)
    Row(Modifier.fillMaxWidth().rowClick(onClick = onOpen).padding(horizontal = inset, vertical = 12.dp)) {
        IconSquare(goalIcon(p.goal.iconIndex), color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    p.goal.name.ifBlank { "Target" }, style = Nt.text.own, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Text("${(p.fraction * 100).toInt()}%", style = Nt.text.number, fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = if (p.reached) c.accent else c.secondaryLabel)
            }
            StemProgress(p.fraction, steps = 4, description = "${(p.fraction * 100).toInt()} persen")
            Text("${fmtMoney(p.saved)} dari ${fmtMoney(p.goal.targetAmount)}", fontSize = Nt.size.callout, color = c.label)
            Text(goalHint(p), fontSize = Nt.size.footnote, color = if (p.overdue) c.orange else c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (onDeposit != null && !p.reached && !p.goal.archived) NtFilledButton("Setor", Modifier.padding(top = 10.dp), compact = true, quiet = true, onClick = onDeposit)
        }
    }
}

@Composable
internal fun GoalListSheet(
    items: List<SavingsMath.Progress>,
    onOpen: (SavingsGoal) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader(title = "Target tabungan", cancelText = "Tutup", confirmText = "Tambah", onCancel = onDismiss, onConfirm = onAdd)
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

    NtSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)
        ) {
            SheetHeader(
                title = if (isNew) "Target baru" else "Ubah target",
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
                    icon = Icons.Rounded.Event,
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
                    icon = Icons.Rounded.NotificationsActive,
                    trailing = { NtSwitch(remind, { remind = it }) }
                )
                if (remind) {
                    SectionDivider(59.dp)
                    MenuPickerRow(
                        title = "Ulangi",
                        value = GoalRepeatOptions.firstOrNull { it.first == repeat }?.second ?: "Setiap bulan",
                        options = GoalRepeatOptions,
                        onPick = { repeat = it },
                        icon = Icons.Rounded.Autorenew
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
                    AmountInput(suggestField, { suggestField = it }, size = Nt.size.heading)
                }
            }

            if (!isNew && initial != null) {
                NtSection(footer = "Target di arsip tidak tampil di tab Keuangan dan tidak diingatkan.") {
                    NtRow(
                        title = "Arsipkan",
                        icon = Icons.Rounded.Archive,
                        trailing = { NtSwitch(archived, { archived = it }) }
                    )
                }
                NtSection {
                    NtActionRow("Hapus target", color = c.red, centered = true) { onDelete(initial) }
                }
            }
        }
    }
}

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
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader(title = goal.name.ifBlank { "Target" }, cancelText = "Tutup", confirmText = "Edit", onCancel = onDismiss, onConfirm = onEdit)
            Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
                Text(Money.format(progress.saved), style = Nt.text.amount, fontSize = Nt.size.hero, color = c.label)
                Text("dari ${Money.format(goal.targetAmount)}, ${(progress.fraction * 100).toInt()}% terkumpul", fontSize = Nt.size.callout, color = c.secondaryLabel)
                StemProgress(progress.fraction, Modifier.padding(top = 10.dp), steps = 8)
                Text(goalHint(progress), fontSize = Nt.size.callout, color = if (progress.overdue) c.orange else c.label, modifier = Modifier.padding(top = 8.dp))
                if (goal.deadline > 0L && !progress.reached) Text(
                    "Target ${Fmt.mediumDate(goal.deadline)}" + (if (progress.periodsLeft > 0) ", ${progress.periodsLeft} kali setor lagi" else ""),
                    fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(top = 2.dp)
                )
                if (goal.hasReminder && !progress.reached && !goal.archived) Text(
                    "Diingatkan " + (GoalRepeatOptions.firstOrNull { it.first == goal.remindRepeatType }?.second ?: "Setiap bulan").lowercase() + ", jam " + Fmt.time(goal.remindAt),
                    fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(top = 2.dp)
                )
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NtFilledButton("Setor", Modifier.weight(1f), onClick = onDeposit)
                    NtFilledButton("Ambil", Modifier.weight(1f), quiet = true, enabled = progress.saved > 0, onClick = onWithdraw)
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
                                color = if (d.amount >= 0) c.green else c.label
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
