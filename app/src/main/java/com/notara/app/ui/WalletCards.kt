package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.notara.app.ui.kit.NtSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.Money
import com.notara.app.data.RecurringTx
import com.notara.app.data.TxType
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.IconSquare
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import kotlin.math.abs
import com.notara.app.ui.kit.PageHeader

/*
 * Dompet sebagai kartu: satu warna pigmen per dompet, tanpa gradasi atau hiasan, jadi nominalnya
 * yang terbaca. Kartu bertumpuk seperti di dompet sungguhan.
 */

/** Warna kartu tiap dompet. Dompet buatan sendiri dapat warna tetap dari namanya. */
internal fun walletColor(name: String): Color = when (name.trim().lowercase()) {
    "tunai" -> Color(0xFF4F6A4B)
    "bank" -> Color(0xFF3F5375)
    "gopay" -> Color(0xFF2C6E75)
    "ovo" -> Color(0xFF5E4B7C)
    "dana" -> Color(0xFF3A6892)
    "shopeepay" -> Color(0xFFA65A3C)
    "linkaja" -> Color(0xFF96443F)
    else -> OwnWallets[Math.floorMod(name.trim().lowercase().hashCode(), OwnWallets.size)]
}

private val OwnWallets = listOf(Color(0xFF55584E), Color(0xFF8A6B2C), Color(0xFF3D6B66), Color(0xFF8A4A63), Color(0xFF50598A), Color(0xFF6B7338))

/** Warna tulisan di atas semua warna dompet. */
private val OnWallet = Color(0xFFF7F5EC)

/** Data satu kartu dompet. */
data class WalletCard(val name: String, val balance: Long, val monthIn: Long, val monthOut: Long, val count: Int)

/** Kartu dompet dari semua transaksi, dompet dengan transaksi terbanyak/saldo terbesar dulu. */
internal fun walletCards(confirmed: List<FinanceTx>, monthStart: Long, monthEnd: Long): List<WalletCard> =
    FinanceMath.walletBalances(confirmed).map { (name, balance) ->
        val b = FinanceMath.breakdown(confirmed, monthStart, monthEnd, name)
        val n = confirmed.count {
            it.occurredAt in monthStart until monthEnd &&
                (it.wallet.trim().equals(name, true) || it.toWallet.trim().equals(name, true))
        }
        WalletCard(name, balance, b.income, b.expense, n)
    }

/** Tinggi kartu; ikut membesar bila huruf HP dibesarkan, supaya nominalnya tidak terpotong. */
@Composable
private fun cardHeight() = 148.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
private val PeekHeight = 48.dp

/**
 * Dompet sebagai tumpukan kartu. Kartu paling depan tampil penuh di bawah; kartu lain mengintip
 * di atasnya. Ketuk kartu yang mengintip = maju ke depan. Geser kartu depan ke kiri/kanan = kartu
 * berikut/sebelumnya. Ketuk kartu depan = buka aktivitas dompet itu.
 */
@Composable
internal fun WalletStack(cards: List<WalletCard>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    if (cards.isEmpty()) return
    val haptics = rememberHaptics()
    var frontName by rememberSaveable { mutableStateOf(cards.first().name) }
    val front = cards.indexOfFirst { it.name == frontName }.let { if (it < 0) 0 else it }
    // Urutan tampil: kartu lain sesuai urutan daftar, kartu depan paling akhir (paling bawah).
    val order = cards.indices.filter { it != front } + front
    val stackHeight = PeekHeight * (cards.size - 1) + cardHeight()
    Box(
        modifier
            .padding(horizontal = Nt.space.sheet)
            .fillMaxWidth()
            .height(stackHeight)
    ) {
        order.forEachIndexed { slot, index ->
            val card = cards[index]
            key(card.name) {
                // v2.5: kartu dompet membuka seperti kipas saat layar dibuka, lalu pindah urutan dengan pegas.
                val slotAnim = remember { androidx.compose.animation.core.Animatable(if (Motion.infinite) 0f else slot.toFloat()) }
                LaunchedEffect(slot) {
                    slotAnim.animateTo(slot.toFloat(), spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                }
                val isFront = index == front
                var dragX by remember { mutableStateOf(0f) }
                var dragging by remember { mutableStateOf(false) }
                val shownDrag by androidx.compose.animation.core.animateFloatAsState(
                    dragX,
                    if (dragging) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
                    label = "walletDrag"
                )
                WalletCardView(
                    card = card,
                    modifier = Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(if (isFront) shownDrag.toInt() else 0, (PeekHeight * slotAnim.value).roundToPx()) }
                        .graphicsLayer { if (isFront) rotationZ = shownDrag / 60f }
                        .then(
                            if (isFront && cards.size > 1) Modifier.pointerInput(cards.size, front) {
                                detectHorizontalDragGestures(
                                    onDragStart = { dragging = true },
                                    onDragEnd = {
                                        dragging = false
                                        val threshold = size.width * 0.22f
                                        if (abs(dragX) > threshold) {
                                            val next = if (dragX < 0) (front + 1) % cards.size else (front - 1 + cards.size) % cards.size
                                            haptics.tick()
                                            frontName = cards[next].name
                                        }
                                        dragX = 0f
                                    },
                                    onDragCancel = { dragging = false; dragX = 0f }
                                ) { change, amount ->
                                    change.consume()
                                    dragX += amount
                                }
                            } else Modifier
                        )
                        .bounceClick(pressedScale = if (isFront) 0.97f else 0.99f) {
                            if (isFront) onOpen(card.name) else {
                                haptics.tick()
                                frontName = card.name
                            }
                        }
                )
            }
        }
    }
}

@Composable
internal fun WalletCardView(card: WalletCard, modifier: Modifier = Modifier) {
    val (icon, _) = walletIcon(card.name)
    val soft = OnWallet.copy(alpha = 0.76f)
    Column(
        modifier.fillMaxWidth().height(cardHeight()).clip(Nt.shape.large).background(walletColor(card.name))
            // Tepi kertas tipis: kartu yang bertumpuk tetap terpisah walau warnanya mirip.
            .border(1.dp, Nt.colors.groupedBackground.copy(alpha = 0.55f), Nt.shape.large)
            .padding(horizontal = 18.dp, vertical = 13.dp)
    ) {
        // Baris atas (yang terlihat saat kartu mengintip).
        Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = OnWallet, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(card.name, color = OnWallet, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(fmtMoney(card.balance), style = Nt.text.number, color = OnWallet, fontSize = Nt.size.callout, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        Text(fmtMoney(card.balance), style = Nt.text.amount, color = OnWallet, fontSize = Nt.size.display, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(
            if (card.count == 0) "Belum ada transaksi bulan ini"
            else "Bulan ini masuk ${maskOr(compactAmount(card.monthIn))}, keluar ${maskOr(compactAmount(card.monthOut))}",
            color = soft, fontSize = Nt.size.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

// -------------------------------------------------------------- Aktivitas dompet

/** Lembar aktivitas satu dompet: kartu, tombol Catat/Transfer/Rutin/Analitik, dan riwayat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WalletDetailSheet(
    card: WalletCard,
    confirmed: List<FinanceTx>,
    recurring: List<RecurringTx>,
    monthStart: Long,
    hidden: Boolean,
    onRecord: () -> Unit,
    onTransfer: () -> Unit,
    onNewRecurring: () -> Unit,
    onOpenRecurring: (RecurringTx) -> Unit,
    onOpenTx: (FinanceTx) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Nt.colors
    val activity = remember(confirmed, card.name) { FinanceMath.walletActivity(confirmed, card.name) }
    val walletRecurring = remember(recurring, card.name) {
        recurring.filter { it.wallet.trim().equals(card.name, true) || it.toWallet.trim().equals(card.name, true) }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 aktivitas, 1 rutin, 2 analitik
    var period by rememberSaveable { mutableStateOf(FinanceMath.Period.MONTH) }
    var showAll by rememberSaveable { mutableStateOf(false) }

    androidx.compose.runtime.CompositionLocalProvider(LocalHideAmounts provides hidden) {
        NtSheet(
            onDismissRequest = onDismiss
        ) {
            InSheet {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                    SheetHeader(title = "Aktivitas ${card.name}", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                    WalletCardView(card, Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RoundAction("Catat", Icons.Rounded.Add, primary = true, onClick = onRecord)
                        RoundAction("Transfer", Icons.Rounded.SwapHoriz, primary = false, onClick = onTransfer)
                        RoundAction("Rutin", Icons.Rounded.Repeat, primary = false, selected = tab == 1) { tab = if (tab == 1) 0 else 1 }
                        RoundAction("Analitik", Icons.Rounded.BarChart, primary = false, selected = tab == 2) { tab = if (tab == 2) 0 else 2 }
                    }
                    Spacer(Modifier.height(16.dp))
                    when (tab) {
                        1 -> {
                            SheetGroupTitle("Transaksi rutin ${card.name}")
                            if (walletRecurring.isEmpty()) {
                                SheetNote("Belum ada transaksi rutin untuk dompet ini.")
                            } else {
                                SheetCard {
                                    walletRecurring.forEachIndexed { i, item ->
                                        if (i > 0) Hairline(startInset = 16.dp)
                                        RecurringRow(item, System.currentTimeMillis(), onOpen = { onOpenRecurring(item) }, onLog = { onOpenRecurring(item) })
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Tambah transaksi rutin",
                                color = c.accent,
                                fontSize = Nt.size.body,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 20.dp).clip(Nt.shape.small).bounceClick(onClick = onNewRecurring).padding(6.dp)
                            )
                        }
                        2 -> {
                            val range = FinanceMath.periodRange(period, monthStart)
                            val b = remember(confirmed, card.name, range) { FinanceMath.breakdown(confirmed, range.first, range.second, card.name) }
                            BalanceBreakdown(b, period, range, onPeriod = { period = it })
                            val cats = remember(confirmed, card.name, range) {
                                FinanceMath.categoryTotals(
                                    confirmed.filter { it.wallet.trim().equals(card.name, true) },
                                    TxType.EXPENSE, range.first, range.second
                                )
                            }
                            if (cats.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                PageHeader("Pengeluaran per kategori")
                                CategoryBreakdown(cats, TxType.EXPENSE)
                            }
                        }
                        else -> {
                            if (activity.isEmpty()) {
                                SheetNote("Belum ada transaksi di dompet ini. Ketuk Catat untuk mulai.")
                            } else {
                                val shown = if (showAll) activity.take(300) else activity.take(15)
                                shown.groupBy { Fmt.capitalized(Fmt.relativeDay(it.occurredAt)) }.forEach { (day, items) ->
                                    SheetGroupTitle(day)
                                    SheetCard {
                                        items.forEachIndexed { i, tx ->
                                            if (i > 0) Hairline(startInset = 60.dp)
                                            WalletTxRow(tx, card.name) { onOpenTx(tx) }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                }
                                if (!showAll && activity.size > shown.size) {
                                    Text(
                                        "Lihat semua (${activity.size})",
                                        color = c.accent,
                                        fontSize = Nt.size.body,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).clip(Nt.shape.small).bounceClick { showAll = true }.padding(6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetGroupTitle(text: String) {
    Text(
        text,
        fontSize = Nt.size.footnote,
        color = Nt.colors.secondaryLabel,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 6.dp)
    )
}

@Composable
private fun SheetNote(text: String) {
    Text(text, fontSize = Nt.size.small, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp))
}

@Composable
private fun SheetCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(Nt.shape.large)
            .background(cellColor())
    ) { content() }
}

@Composable
private fun RoundAction(label: String, icon: ImageVector, primary: Boolean, selected: Boolean = false, onClick: () -> Unit) {
    val c = Nt.colors
    Column(
        Modifier.clip(Nt.shape.medium).bounceClick(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    when {
                        primary -> c.accent
                        selected -> c.accent.copy(alpha = 0.22f)
                        else -> cellColor()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = if (primary) c.onTint else if (selected) c.accent else c.label, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = Nt.size.caption, color = if (selected) c.accent else c.label)
    }
}

@Composable
private fun WalletTxRow(tx: FinanceTx, wallet: String, onClick: () -> Unit) {
    val c = Nt.colors
    val incoming = when (tx.txType) {
        TxType.INCOME -> true
        TxType.EXPENSE -> false
        TxType.TRANSFER -> tx.toWallet.trim().equals(wallet, true)
    }
    val (icon, color) = categoryStyle(tx.category, tx.txType)
    Row(
        Modifier.fillMaxWidth().rowClick(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconSquare(icon, color, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tx.note.trim().ifBlank { tx.category.trim().ifBlank { tx.txType.label } },
                fontSize = Nt.size.body,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    if (tx.txType == TxType.TRANSFER) {
                        append(if (incoming) "Dari ${tx.wallet.ifBlank { "?" }}" else "Ke ${tx.toWallet.ifBlank { "?" }}")
                    } else append(tx.category.ifBlank { tx.txType.label })
                    append(" · ").append(Fmt.time(tx.occurredAt))
                },
                fontSize = Nt.size.footnote,
                color = c.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            maskOr((if (incoming) "+" else "-") + Money.format(tx.amount)),
            fontSize = Nt.size.body,
            fontWeight = FontWeight.Medium,
            color = if (incoming) c.green else c.label
        )
    }
}
