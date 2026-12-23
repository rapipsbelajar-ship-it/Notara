package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.Budget
import com.notara.app.data.FinanceMath
import com.notara.app.data.Money
import com.notara.app.data.TxType
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.rowClick

/* Anggaran per kategori: ringkasan di Rencana dan lembar pengaturannya. */

@Composable
private fun levelColor(level: FinanceMath.BudgetLevel): Color = when (level) {
    FinanceMath.BudgetLevel.OK -> Nt.colors.accent
    FinanceMath.BudgetLevel.WARNING -> Nt.colors.orange
    FinanceMath.BudgetLevel.OVER -> Nt.colors.red
}

@Composable
internal fun BudgetSection(
    statuses: List<FinanceMath.BudgetStatus>,
    isCurrentMonth: Boolean,
    onManage: () -> Unit
) {
    val c = Nt.colors
    PageHeader(if (isCurrentMonth) "Anggaran bulan ini" else "Anggaran bulan itu", action = if (statuses.isEmpty()) null else "Atur", onAction = onManage)
    if (statuses.isEmpty()) {
        PlanInvite("Beri batas per kategori, dan Notara mengingatkan saat pengeluarannya hampir habis.", "Atur anggaran", onManage)
        return
    }
    val (limit, spent) = FinanceMath.budgetTotals(statuses)
    val total = if (limit <= 0L) 0f else (spent.toDouble() / limit).toFloat()
    val left = limit - spent
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(bottom = 6.dp)) {
        Text(
            if (left >= 0) "Sisa ${fmtMoney(left)}" else "Lewat ${fmtMoney(-left)}", style = Nt.text.amount, fontSize = Nt.size.title,
            color = if (left < 0) c.red else c.label
        )
        Text("${fmtMoney(spent)} terpakai dari ${fmtMoney(limit)}", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        StemProgress(total, color = if (total >= 1f) c.red else if (total >= FinanceMath.WARNING_FRACTION) c.orange else c.accent)
    }
    statuses.forEach { st -> BudgetRow(st, onManage) }
}

@Composable
private fun BudgetRow(st: FinanceMath.BudgetStatus, onClick: () -> Unit) {
    val c = Nt.colors
    val (icon, color) = categoryStyle(st.budget.category, TxType.EXPENSE)
    val lc = levelColor(st.level)
    Row(Modifier.fillMaxWidth().rowClick(onClick = onClick).padding(horizontal = Nt.space.page, vertical = 12.dp)) {
        IconSquare(icon, color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(st.budget.category, fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (st.remaining >= 0) "Sisa ${fmtMoney(st.remaining)}" else "Lewat ${fmtMoney(-st.remaining)}", style = Nt.text.number, fontSize = Nt.size.callout,
                    fontWeight = if (st.level == FinanceMath.BudgetLevel.OK) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (st.level == FinanceMath.BudgetLevel.OK) c.secondaryLabel else lc
                )
            }
            StemProgress(st.fraction, Modifier.padding(top = 9.dp), color = lc, description = "${fmtMoney(st.spent)} dari ${fmtMoney(st.limit)}")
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
    NtDialog(title, onDismiss, confirmText, confirmEnabled = amount > 0L, onConfirm = { onDone(amount) }) {
        Text("Batas pengeluaran per bulan", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(bottom = 12.dp))
        Box(Modifier.clip(Nt.shape.medium).background(c.fill)) { AmountInput(field, { field = it }, size = Nt.size.title) }
        if (onRemove != null) BarTextButton("Hapus anggaran ini", Modifier.padding(top = 6.dp), color = c.red, onClick = onRemove)
    }
}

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

    NtSheet(onDismissRequest = onDismiss) {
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
