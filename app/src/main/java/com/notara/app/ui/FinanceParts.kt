package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.Money
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtFilledButton

/** Ajakan singkat untuk bagian yang belum dipakai: satu kalimat dan satu tombol tenang. */
@Composable
internal fun PlanInvite(text: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
        Text(text, fontSize = Nt.size.callout, lineHeight = 22.sp, color = Nt.colors.secondaryLabel)
        NtFilledButton(action, Modifier.padding(top = 12.dp), compact = true, quiet = true, onClick = onClick)
    }
}

/** Kolom nominal besar "Rp 25.000" untuk lembar anggaran, tabungan, utang, dan transaksi rutin. */
@Composable
internal fun AmountInput(field: TextFieldValue, onChange: (TextFieldValue) -> Unit, size: TextUnit = Nt.size.display) {
    val c = Nt.colors
    val style = Nt.text.amount.copy(fontSize = size, color = c.label)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Rp", style = style, color = c.secondaryLabel)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (field.text.isEmpty()) Text("0", style = style, color = c.tertiaryLabel)
            BasicTextField(
                value = field, onValueChange = { onChange(formatAmountField(it.text, field)) }, singleLine = true, textStyle = style,
                cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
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
    NtDialog(title, onDismiss, confirmText, confirmEnabled = amount > 0L && !tooMuch, onConfirm = { onDone(amount, note.trim()) }) {
        if (message != null) Text(message, fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(bottom = 12.dp))
        Box(Modifier.clip(Nt.shape.medium).background(c.fill)) { AmountInput(field, { field = it }, size = Nt.size.title) }
        if (tooMuch) Text("Lebih dari ${Money.format(maxAmount ?: 0L)}", fontSize = Nt.size.footnote, color = c.red, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        Box(Modifier.clip(Nt.shape.medium).background(c.fill)) { CellTextField(note, { note = it.take(80) }, notePlaceholder) }
    }
}
