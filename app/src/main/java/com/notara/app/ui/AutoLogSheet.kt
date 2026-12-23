package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import com.notara.app.ui.kit.NtSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.notara.app.data.Money
import com.notara.app.data.WalletNotificationParser
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.cellColor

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
    val c = Nt.colors
    var sample by rememberSaveable { mutableStateOf("") }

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
                    title = "Catat Otomatis",
                    cancelText = "Tutup",
                    onCancel = onDismiss,
                    onConfirm = null
                )
                NtSection(
                    footer = "Notara membaca notifikasi transaksi dari aplikasi e-wallet yang kamu pilih, lalu mencatatnya sebagai \"perlu dicek\". " +
                        "Notifikasi aplikasi lain diabaikan, notifikasi berisi kode OTP/PIN tidak pernah disimpan, dan Notara tidak punya izin internet: " +
                        "semua tetap di HP ini. E-wallet tidak menyediakan sambungan resmi, jadi hanya transaksi yang muncul sebagai notifikasi yang bisa tercatat."
                ) {
                    NtRow(
                        title = "Catat otomatis",
                        icon = Icons.Rounded.Bolt,
                        trailing = { NtSwitch(enabled, onToggle) }
                    )
                }

                NtSection(
                    header = "Izin Android",
                    footer = "Android 13 ke atas: kalau tombol Notara di halaman akses notifikasi abu-abu atau muncul \"Setelan terbatas\", " +
                        "buka Info aplikasi, ketuk menu ⋮ di kanan atas, pilih \"Izinkan setelan terbatas\", lalu coba lagi. " +
                        "Matikan juga penghemat baterai untuk Notara kalau transaksi sering tidak tercatat."
                ) {
                    NtRow(
                        title = "Akses notifikasi",
                        icon = Icons.Rounded.NotificationsActive,
                        iconColor = if (accessGranted) c.green else c.red,
                        value = if (accessGranted) "Aktif" else "Belum aktif",
                        chevron = true,
                        onClick = onOpenAccess
                    )
                    SectionDivider(59.dp)
                    NtRow(
                        title = "Info aplikasi Notara",
                        icon = Icons.Rounded.Info,
                        chevron = true,
                        onClick = onOpenAppInfo
                    )
                }

                NtSection(header = "Aplikasi yang dibaca") {
                    WalletNotificationParser.SOURCES.forEachIndexed { index, source ->
                        if (index > 0) SectionDivider(59.dp)
                        val (icon, color) = walletIcon(source.wallet)
                        NtRow(
                            title = source.wallet,
                            subtitle = if (source.id == "gopay") "Aplikasi GoPay & Gojek"
                            else if (source.id == "shopeepay") "Lewat aplikasi Shopee" else null,
                            icon = icon,
                            iconColor = color,
                            enabled = enabled,
                            trailing = {
                                NtSwitch(source.id in sources, { onToggleSource(source.id, it) }, enabled = enabled)
                            }
                        )
                    }
                }

                SectionHeader("Coba teks notifikasi")
                Column(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .clip(Nt.shape.large)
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
                            fontSize = Nt.size.callout,
                            color = if (parsed == null) c.secondaryLabel else c.label,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                Text(
                    "Untuk mengecek apakah format notifikasi bisa dibaca. Teks ini tidak disimpan.",
                    fontSize = Nt.size.footnote,
                    color = c.secondaryLabel,
                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp)
                )
            }
        }
    }
}
