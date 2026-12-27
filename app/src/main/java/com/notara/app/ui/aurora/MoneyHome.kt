package com.notara.app.ui.aurora

import com.notara.app.ui.kit.softRadial
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.FinanceTx
import com.notara.app.ui.Fmt
import com.notara.app.ui.WalletCard
import com.notara.app.ui.fmtMoney
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.txTitle

/** Saldo besar di atas cahaya: angkanya bergulir, dan mata menutupnya. [net] = masuk dikurangi keluar di bulan [month]. */
@Composable
internal fun BalanceHero(balance: Long, wallets: Int, net: Long, month: Long, hidden: Boolean, onToggleHidden: () -> Unit) {
    val c = Nt.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (wallets > 1) "Saldo di $wallets dompet" else "Saldo", fontSize = Nt.size.callout, color = c.secondaryLabel)
            Icon(
                if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = if (hidden) "Tampilkan saldo" else "Sembunyikan saldo", tint = c.secondaryLabel,
                modifier = Modifier.clip(CircleShape).bounceClick(pressedScale = 0.86f) {
                    Pill.say(context, if (hidden) "Nominal terlihat lagi" else "Nominal dibekukan", if (hidden) Icons.Rounded.Visibility else Icons.Rounded.AcUnit)
                    onToggleHidden()
                }.padding(12.dp).size(19.dp)
            )
        }
        VeiledAmount(balance, hidden, Nt.light.amount, 46.sp, if (balance < 0) c.red else c.label, if (balance < 0) c.red else c.secondaryLabel, veilColor = c.label)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // Saat disembunyikan, untung atau ruginya juga tidak terlihat.
            val tint = if (hidden) c.secondaryLabel else if (net < 0) c.red else c.green
            if (!hidden) Icon(if (net < 0) Icons.Rounded.SouthEast else Icons.Rounded.NorthEast, null, tint = tint, modifier = Modifier.size(15.dp))
            Text(fmtMoney(net, withSign = true), style = Nt.text.number, fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, modifier = Modifier.padding(start = if (hidden) 0.dp else 5.dp))
            Text(
                if (Fmt.monthYear(month) == Fmt.monthYear(System.currentTimeMillis())) " bulan ini" else " di ${Fmt.monthYear(month)}", fontSize = Nt.size.callout, color = c.secondaryLabel,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Tumpukan kartu dan empat tombol bulat di bawahnya. Tombolnya berlaku untuk kartu yang sedang di depan. */
@Composable
internal fun WalletStage(
    cards: List<WalletCard>, confirmed: List<FinanceTx>, hidden: Boolean,
    onRecord: (String?) -> Unit, onTransfer: (String?) -> Unit, onScan: () -> Unit, onHistory: (String) -> Unit
) {
    val haptics = rememberHaptics()
    val frost = rememberFrost(hidden)
    var saved by rememberSaveable { mutableStateOf("") }
    // Dompet dengan saldo terbesar di depan sampai urutannya diubah; dompet baru masuk dari belakang.
    val order = remember(cards, saved) {
        val names = cards.sortedByDescending { it.balance }.map { it.name }
        val kept = saved.split('\n').filter { it in names }
        names.asReversed().filter { it !in kept } + kept
    }
    val front = order.lastOrNull()
    val last = remember(confirmed) {
        val seen = HashMap<String, String>()
        confirmed.sortedByDescending { it.occurredAt }.forEach { t -> listOf(t.wallet, t.toWallet).map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach { seen.putIfAbsent(it, txTitle(t)) } }
        seen
    }
    Column(Modifier.fillMaxWidth()) {
        if (cards.isNotEmpty()) WalletDeck(
            cards, order, onFront = { name -> saved = (order - name + name).joinToString("\n") }, frost = frost, lastOf = { last[it.trim().lowercase()] },
            onOpen = { haptics.tap(); onHistory(it) }, modifier = Modifier.padding(horizontal = Nt.space.sheet).padding(top = 20.dp)
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 22.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Round("Catat", Icons.Rounded.Add, "Catat transaksi" + (front?.let { " di $it" } ?: ""), Modifier.weight(1f), main = true) { onRecord(front) }
            Round("Pindah", Icons.Rounded.SwapHoriz, "Pindah saldo" + (front?.let { " dari $it" } ?: ""), Modifier.weight(1f)) { onTransfer(front) }
            Round("Scan struk", Icons.Rounded.CameraAlt, "Scan struk", Modifier.weight(1f), onClick = onScan)
            if (front != null) Round("Riwayat", Icons.Rounded.History, "Riwayat $front", Modifier.weight(1f)) { onHistory(front) }
        }
    }
}

/** Tombol bulat dengan label di bawahnya. [main] = yang bercahaya. */
@Composable
internal fun Round(label: String, icon: ImageVector, description: String, modifier: Modifier = Modifier, main: Boolean = false, onClick: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    Column(
        modifier.bounceClick(pressedScale = 0.92f) { haptics.tap(); onClick() }.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(58.dp)
                .drawBehind { if (main) drawCircle(softRadial(0f to c.accentFill.copy(alpha = 0.62f), 0.5f to c.accentFill.copy(alpha = 0.62f), 1f to c.accentFill.copy(alpha = 0f), radius = size.width * 0.86f), size.width * 0.86f) }
                .clip(CircleShape).background(if (main) Brush.verticalGradient(listOf(lerp(c.accentFill, Color.White, 0.24f), c.accentFill)) else GlassCircle).border(1.dp, com.notara.app.ui.GlassEdge, CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = if (main) c.onAccent else c.label, modifier = Modifier.size(23.dp)) }
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = Nt.size.footnote, fontWeight = FontWeight.Medium, color = c.label, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(84.dp))
    }
}

private val GlassCircle = Brush.verticalGradient(listOf(Color(0xE62E2949), Color(0xF01A1730)))
