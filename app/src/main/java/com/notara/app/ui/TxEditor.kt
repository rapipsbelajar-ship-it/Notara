package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import com.notara.app.ui.kit.NtSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.sp
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceTx
import com.notara.app.data.ReceiptParser
import com.notara.app.data.Money
import com.notara.app.data.TxType
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader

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
internal fun TxEditorSheet(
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
    val c = Nt.colors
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
    val isPending = initial?.pending == true
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Transaksi baru: langsung bisa mengetik nominalnya.
    LaunchedEffect(Unit) {
        if (initial == null && scan == null) { kotlinx.coroutines.delay(260); runCatching { focus.requestFocus() } }
    }
    fun save() {
        val base = initial ?: FinanceTx(amount = amount)
        onSave(
            base.copy(
                type = type.name, amount = amount, category = category.trim(), wallet = wallet.trim(),
                toWallet = if (type == TxType.TRANSFER) toWallet.trim() else "", note = note.trim(), occurredAt = occurredAt, pending = false
            )
        )
    }

    NtSheet(
        onDismissRequest = onDismiss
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
                        isPending -> "Periksa transaksi"
                        initial == null && scan != null -> "Dari struk"
                        initial == null -> "Transaksi baru"
                        else -> "Ubah transaksi"
                    },
                    confirmText = "Simpan", confirmEnabled = valid, onCancel = onDismiss, onConfirm = ::save
                )

                NtSegmented(
                    options = listOf("Keluar", "Masuk", "Pindah saldo"),
                    selected = TxType.entries.indexOf(type),
                    onSelect = { index ->
                        val next = TxType.entries[index]
                        if (next != type) {
                            type = next
                            if (category !in categoriesFor(next)) category = FinanceCatalog.defaultCategory(next)
                        }
                    },
                    modifier = Modifier.padding(horizontal = Nt.space.sheet).padding(top = 4.dp)
                )

                // Nominal di atas segalanya: isian yang lain sudah punya tebakan.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 22.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val style = Nt.text.amount.copy(fontSize = 38.sp, lineHeight = 46.sp, color = if (type == TxType.INCOME) c.green else c.label)
                    Text("Rp", style = style, color = if (amount > 0) style.color else c.tertiaryLabel)
                    Box(Modifier.weight(1f)) {
                        if (amountField.text.isEmpty()) Text("0", style = style, color = c.tertiaryLabel)
                        BasicTextField(
                            value = amountField, onValueChange = { amountField = formatAmountField(it.text, amountField) }, singleLine = true,
                            textStyle = style, cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus)
                        )
                    }
                }

                if (type != TxType.TRANSFER) {
                    SectionHeader("Kategori")
                    val options = (categoriesFor(type) + listOf(category)).filter { it.isNotBlank() }.distinct()
                    ChipFlow {
                        options.forEach { name -> NtChip(name, selected = name == category, onClick = { category = name }) }
                        NtChip("Lainnya…", selected = false, onClick = { prompt = "category" })
                    }
                }
                val walletOptions = (wallets + listOf(wallet, toWallet)).filter { it.isNotBlank() }.distinct()
                SectionHeader(if (type == TxType.TRANSFER) "Dari" else "Dompet")
                ChipFlow {
                    walletOptions.forEach { name -> NtChip(name, selected = name == wallet, onClick = { wallet = name }) }
                    NtChip("Lainnya…", selected = false, onClick = { prompt = "wallet" })
                }
                if (type == TxType.TRANSFER) {
                    SectionHeader("Ke")
                    ChipFlow {
                        walletOptions.forEach { name -> NtChip(name, selected = name == toWallet, onClick = { toWallet = name }) }
                        NtChip("Lainnya…", selected = false, onClick = { prompt = "toWallet" })
                    }
                    if (!valid && amount > 0L) Text(
                        "Dompet asal dan tujuannya sama.", fontSize = Nt.size.footnote, color = c.red,
                        modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 8.dp)
                    )
                }

                NtSection {
                    CellTextField(
                        note, { note = it },
                        when (type) {
                            TxType.EXPENSE -> "Keterangan, mis. nama toko"
                            TxType.INCOME -> "Keterangan, mis. dari siapa"
                            TxType.TRANSFER -> "Keterangan"
                        }
                    )
                    SectionDivider()
                    DateTimeRows("Waktu", occurredAt, { occurredAt = it })
                }

                if (initial == null && scan != null) {
                    NtSection(header = "Teks dari struk", footer = receiptSummary(scan)) {
                        Text(
                            scan.rows.take(40).joinToString("\n").ifBlank { "Tidak ada teks yang terbaca." },
                            fontSize = Nt.size.footnote,
                            color = c.secondaryLabel,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                if (initial?.isAuto == true && initial.rawText.isNotBlank()) {
                    NtSection(
                        header = "Teks notifikasi asli",
                        footer = if (isPending) "Notara menebak nominal, jenis, dan kategori dari notifikasi ini. Periksa lalu ketuk Simpan." else null
                    ) {
                        Text(
                            initial.rawText,
                            fontSize = Nt.size.small,
                            color = c.secondaryLabel,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                if (initial != null) {
                    NtSection {
                        NtActionRow(
                            if (isPending) "Buang transaksi" else "Hapus transaksi",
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
    val c = Nt.colors
    var text by rememberSaveable { mutableStateOf("") }
    com.notara.app.ui.kit.NtDialog(
        onDismiss = onDismiss, title = title, confirmText = "Tambah", confirmEnabled = text.isNotBlank(), onConfirm = { onDone(text.trim()) }
    ) {
        Box(Modifier.clip(Nt.shape.small).background(c.fill)) { CellTextField(text, { text = it.take(30) }, placeholder) }
    }
}

/** Pilihan yang mengalir ke baris berikutnya, jadi semuanya terlihat tanpa menggeser. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ChipFlow(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}
