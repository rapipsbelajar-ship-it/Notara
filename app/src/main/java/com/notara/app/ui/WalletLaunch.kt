package com.notara.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.notara.app.data.WalletSource
import com.notara.app.finance.WalletApps
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionFooter
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rememberHaptics

/**
 * v1.7: deretan tombol untuk membuka aplikasi e-wallet yang terpasang.
 * Ketuk = buka aplikasinya. Tekan lama = langsung catat transaksi dari
 * dompet itu. Yang belum terpasang tampil redup; ketuk untuk ke Play Store.
 */
@Composable
fun WalletLaunchSection(
    onOpened: (wallet: String) -> Unit,
    onLog: (wallet: String) -> Unit
) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var installed by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var missing by remember { mutableStateOf<WalletSource?>(null) }

    // Cek ulang setiap kembali ke Notara (mungkin baru dipasang/dihapus).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        installed = WalletApps.sources.associate { it.id to (WalletApps.launchablePackage(context, it) != null) }
    }

    Column(Modifier.fillMaxWidth()) {
        PageHeader("Buka e-wallet")
        Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page - 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            WalletApps.sources.forEach { source ->
                val ready = installed[source.id] == true
                val badge = WalletApps.badgeText(source)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(Nt.shape.medium)
                        .bounceClick(
                            pressedScale = 0.94f,
                            onLongClick = { onLog(source.wallet) },
                            onClick = {
                                if (WalletApps.open(context, source)) {
                                    haptics.tap()
                                    onOpened(source.wallet)
                                } else missing = source
                            }
                        )
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    WalletBadge(badge, if (ready) walletIcon(source.wallet).second else null, 50.dp)
                    Text(
                        source.wallet, fontSize = Nt.size.footnote, color = if (ready) c.label else c.secondaryLabel, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
        SectionFooter("Tekan lama untuk langsung mencatat transaksi dari dompet itu. Saldonya tidak bisa dibaca Notara, karena e-wallet tidak membuka akses resmi untuk pengguna pribadi.")
    }

    missing?.let { source ->
        NtAlert(
            title = "${source.wallet} belum terpasang",
            message = "Aplikasi ${source.wallet} tidak ditemukan di HP ini. Mau buka halamannya di Play Store?",
            confirmText = "Buka Play Store",
            onConfirm = {
                if (!WalletApps.openStore(context, source)) {
                    Toast.makeText(context, "Play Store tidak bisa dibuka", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { missing = null }
        )
    }
}

/** Lencana dompet: pigmen datar bila aplikasinya terpasang ([color]), abu bila belum. */
@Composable
private fun WalletBadge(text: String, color: Color?, size: Dp) {
    val c = Nt.colors
    Box(Modifier.size(size).clip(Nt.shape.medium).background(color ?: c.fill), contentAlignment = Alignment.Center) {
        Text(
            text, color = if (color != null) (if (c.aurora) c.label else c.onTint) else c.secondaryLabel, fontSize = if (text.length > 3) Nt.size.tiny else Nt.size.footnote,
            fontWeight = FontWeight.SemiBold, maxLines = 1
        )
    }
}

/**
 * v1.7: kartu kecil setelah kembali dari aplikasi e-wallet, menawarkan
 * mencatat transaksi yang baru dilakukan.
 */
@Composable
fun WalletReturnCard(wallet: String, onLog: () -> Unit, onDismiss: () -> Unit) {
    val c = Nt.colors
    Row(
        Modifier.padding(horizontal = Nt.space.sheet).padding(top = 14.dp).fillMaxWidth().clip(Nt.shape.large).background(cellColor())
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WalletBadge(wallet.take(1), walletIcon(wallet).second, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Habis buka $wallet?", fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label)
            Text("Catat transaksinya biar saldo tetap rapi.", fontSize = Nt.size.footnote, color = c.secondaryLabel)
        }
        NtFilledButton("Catat", Modifier.padding(start = 8.dp), compact = true, onClick = onLog)
        BarIconButton(Icons.Rounded.Close, "Tutup", tint = c.secondaryLabel, onClick = onDismiss)
    }
}
