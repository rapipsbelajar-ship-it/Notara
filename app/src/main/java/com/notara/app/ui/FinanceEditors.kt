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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Receipt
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceTx
import com.notara.app.data.ReceiptParser
import com.notara.app.data.Money
import com.notara.app.data.TxType
import com.notara.app.data.WalletNotificationParser
import com.notara.app.ui.ios.SectionRadius
import com.notara.app.ui.ios.InSheet
import com.notara.app.ui.ios.IosActionRow
import com.notara.app.ui.ios.IosChip
import com.notara.app.ui.ios.IosRow
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.IosSegmented
import com.notara.app.ui.ios.IosSwitch
import com.notara.app.ui.ios.SectionDivider
import com.notara.app.ui.ios.SectionHeader
import com.notara.app.ui.ios.SheetHeader
import com.notara.app.ui.ios.cellColor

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
internal fun AutoLogSheet(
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
