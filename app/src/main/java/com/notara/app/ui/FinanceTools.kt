package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.Budget
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceReport
import com.notara.app.data.FinanceTx
import com.notara.app.data.Money
import com.notara.app.data.ReceiptParser
import com.notara.app.data.TxType
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.rememberHaptics

/*
 * v1.8: scan struk dan laporan keuangan bulanan di tab Keuangan.
 */

/** Sumber foto struk. */
enum class ReceiptSource { CAMERA, GALLERY, SYSTEM_PICKER }

/** Format file laporan. */
enum class ReportFormat(val extension: String, val mimeType: String, val label: String) {
    PDF("pdf", "application/pdf", "PDF"),
    EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel")
}

/** Transaksi pengeluaran yang diisi dari hasil scan, untuk diperiksa di lembar transaksi. */
fun receiptDraft(result: ReceiptParser.Result, now: Long = System.currentTimeMillis()): FinanceTx =
    FinanceTx(
        type = TxType.EXPENSE.name,
        amount = result.total ?: 0L,
        category = result.category,
        wallet = "Tunai",
        note = result.merchant.orEmpty(),
        occurredAt = result.dateMillis ?: now
    )

/** Keterangan singkat hasil scan di atas teks struk. */
fun receiptSummary(result: ReceiptParser.Result): String = buildList {
    when {
        result.total == null -> add("Total tidak terbaca, isi nominalnya sendiri.")
        !result.totalFromLabel -> add("Tidak ada baris TOTAL, jadi Notara memakai angka terbesar. Periksa nominalnya.")
        else -> add("Nominal diambil dari baris TOTAL.")
    }
    if (result.merchant == null) add("Nama toko tidak terbaca.")
    if (result.dateMillis == null) add("Tanggal tidak terbaca, dipakai waktu sekarang.")
    add("Foto struk tidak disimpan.")
}.joinToString(" ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptSourceSheet(
    onPick: (ReceiptSource) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                SheetHeader(title = "Scan Struk", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                NtSection(
                    footer = "Teks struk dibaca di HP ini tanpa internet. Nominal, nama toko, dan tanggal terisi otomatis, " +
                        "lalu kamu periksa sebelum disimpan. Fotonya tidak disimpan."
                ) {
                    NtRow(
                        title = "Ambil foto struk",
                        subtitle = "Letakkan struk di tempat terang dan foto tegak lurus",
                        icon = Icons.Filled.CameraAlt,
                        iconColor = c.accent,
                        chevron = true,
                        onClick = { onPick(ReceiptSource.CAMERA) }
                    )
                    SectionDivider(59.dp)
                    NtRow(
                        title = "Pilih dari Galeri HP",
                        icon = Icons.Filled.PhotoLibrary,
                        iconColor = c.green,
                        chevron = true,
                        onClick = { onPick(ReceiptSource.GALLERY) }
                    )
                    SectionDivider(59.dp)
                    NtRow(
                        title = "Pemilih foto sistem",
                        icon = Icons.Filled.Collections,
                        iconColor = c.gray,
                        chevron = true,
                        onClick = { onPick(ReceiptSource.SYSTEM_PICKER) }
                    )
                }
            }
        }
    }
}

/** Lapisan "Membaca struk…" selama teks dikenali. Menelan sentuhan. */
@Composable
fun ReceiptReadingOverlay() {
    val c = Nt.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.28f))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .clip(Nt.shape.large)
                .background(c.elevated)
                .padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(color = c.accent, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(14.dp))
            Text("Membaca struk…", color = c.label, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportSheet(
    initialMonth: Long,
    transactions: List<FinanceTx>,
    budgets: List<Budget>,
    onExport: (monthStart: Long, format: ReportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var month by rememberSaveable { mutableLongStateOf(FinanceMath.monthStart(initialMonth)) }
    val report = remember(month, transactions, budgets) { FinanceReport.build(transactions, budgets, month) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                    .padding(bottom = 32.dp)
            ) {
                SheetHeader(title = "Laporan Bulanan", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BarIconButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Bulan sebelumnya") {
                        haptics.tick(); month = FinanceMath.addMonths(month, -1)
                    }
                    Text(
                        FinanceReport.monthLabel(month),
                        fontSize = Nt.size.body,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    BarIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Bulan berikutnya") {
                        haptics.tick(); month = FinanceMath.addMonths(month, 1)
                    }
                }

                NtSection {
                    ReportLine("Pemasukan", Money.format(report.income), c.green)
                    SectionDivider()
                    ReportLine("Pengeluaran", Money.format(report.expense), c.label)
                    SectionDivider()
                    ReportLine("Selisih", Money.format(report.net, withSign = true), if (report.net < 0) c.red else c.label)
                    SectionDivider()
                    ReportLine("Transaksi", "${report.transactions.size}", c.secondaryLabel)
                }
                if (report.pendingCount > 0) {
                    Text(
                        "${report.pendingCount} transaksi otomatis bulan ini belum dicek dan tidak ikut dihitung.",
                        fontSize = Nt.size.footnote,
                        color = c.orange,
                        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp)
                    )
                }

                NtSection(
                    header = "Simpan sebagai",
                    footer = "Kamu memilih folder tujuan di penyimpanan HP. Isinya: ringkasan, per kategori, anggaran, dan daftar transaksi."
                ) {
                    NtRow(
                        title = "PDF",
                        subtitle = "Siap dibaca atau dicetak",
                        icon = Icons.Filled.PictureAsPdf,
                        iconColor = c.red,
                        chevron = true,
                        onClick = { onExport(month, ReportFormat.PDF) }
                    )
                    SectionDivider(59.dp)
                    NtRow(
                        title = "Excel (.xlsx)",
                        subtitle = "Dua lembar: Ringkasan dan Transaksi",
                        icon = Icons.Filled.GridOn,
                        iconColor = c.green,
                        chevron = true,
                        onClick = { onExport(month, ReportFormat.EXCEL) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, color: Color) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = Nt.size.body, color = c.label)
        Spacer(Modifier.width(12.dp))
        Text(value, fontSize = Nt.size.body, color = color, fontWeight = FontWeight.Medium)
    }
}

/** Kartu alat di tab Keuangan: scan struk dan laporan. */
@Composable
fun FinanceToolsCard(monthLabel: String, onScan: () -> Unit, onReport: () -> Unit) {
    val c = Nt.colors
    NtSection {
        NtRow(
            title = "Scan struk",
            subtitle = "Foto struk, nominal dan toko terisi otomatis",
            icon = Icons.Filled.CameraAlt,
            iconColor = c.accent,
            chevron = true,
            onClick = onScan
        )
        SectionDivider(59.dp)
        NtRow(
            title = "Laporan bulanan",
            subtitle = "Simpan $monthLabel ke PDF atau Excel",
            icon = Icons.Filled.PictureAsPdf,
            iconColor = c.red,
            chevron = true,
            onClick = onReport
        )
    }
}
