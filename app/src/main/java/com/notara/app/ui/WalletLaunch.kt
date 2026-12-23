package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.notara.app.data.WalletSource
import com.notara.app.finance.WalletApps
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.SectionFooter
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SectionRadius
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
        SectionHeader("Buka e-wallet")
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(Nt.shape.large)
                .background(cellColor())
                .padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            WalletApps.sources.forEach { source ->
                val ready = installed[source.id] == true
                val color = walletIcon(source.wallet).second
                Column(
                    Modifier
                        .weight(1f)
                        .clip(Nt.shape.medium)
                        .bounceClick(
                            pressedScale = 0.9f,
                            onLongClick = { onLog(source.wallet) },
                            onClick = {
                                if (WalletApps.open(context, source)) {
                                    haptics.tap()
                                    onOpened(source.wallet)
                                } else {
                                    missing = source
                                }
                            }
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(color, color.copy(alpha = 0.72f))
                                )
                            )
                            .then(if (ready) Modifier else Modifier.background(c.cell.copy(alpha = 0.55f))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            WalletApps.badgeText(source),
                            color = Color.White,
                            fontSize = if (WalletApps.badgeText(source).length > 3) 11.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        source.wallet,
                        fontSize = Nt.size.caption,
                        color = if (ready) c.label else c.tertiaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        SectionFooter("Ketuk untuk membuka aplikasinya, tekan lama untuk langsung mencatat transaksi dari dompet itu. Saldo e-wallet tidak bisa dibaca Notara karena tidak ada akses resmi untuk pengguna pribadi.")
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

/**
 * v1.7: kartu kecil setelah kembali dari aplikasi e-wallet, menawarkan
 * mencatat transaksi yang baru dilakukan.
 */
@Composable
fun WalletReturnCard(wallet: String, onLog: () -> Unit, onDismiss: () -> Unit) {
    val c = Nt.colors
    val color = walletIcon(wallet).second
    Row(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .fillMaxWidth()
            .clip(Nt.shape.large)
            .background(cellColor())
            .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(color),
            contentAlignment = Alignment.Center
        ) {
            Text(wallet.take(1), color = Color.White, fontWeight = FontWeight.Bold, fontSize = Nt.size.callout)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Habis buka $wallet?", fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label)
            Text("Catat transaksinya biar saldo tetap rapi.", fontSize = Nt.size.footnote, color = c.secondaryLabel)
        }
        Text(
            "Catat",
            color = Color.White,
            fontSize = Nt.size.callout,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .background(c.accent)
                .bounceClick(onClick = onLog)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
        Box(
            Modifier
                .padding(start = 4.dp)
                .size(32.dp)
                .clip(CircleShape)
                .bounceClick(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Tutup", tint = c.tertiaryLabel, modifier = Modifier.size(18.dp))
        }
    }
}
