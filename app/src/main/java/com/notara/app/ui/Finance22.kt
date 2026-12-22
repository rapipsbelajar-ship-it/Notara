package com.notara.app.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.Money
import com.notara.app.data.RateSnapshot
import com.notara.app.data.RatesParser
import com.notara.app.data.RecurringTx
import com.notara.app.data.TxType
import com.notara.app.ui.ios.Hairline
import com.notara.app.ui.ios.IconSquare
import com.notara.app.ui.ios.InSheet
import com.notara.app.ui.ios.IosSegmented
import com.notara.app.ui.ios.SheetHeader
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.cellColor
import com.notara.app.ui.ios.rememberHaptics
import com.notara.app.ui.ios.rowClick
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.abs

/*
 * v2.2: tampilan Keuangan baru: sembunyikan saldo, dompet bergaya tumpukan kartu,
 * lembar aktivitas per dompet (Catat, Transfer, Rutin, Analitik), rincian saldo awal
 * sampai akhir, dan baris kurs dari Mode online.
 */

/** True = nominal di tab Keuangan ditutup titik-titik. */
val LocalHideAmounts = compositionLocalOf { false }

internal const val AmountMask = "••••••"

/** Rupiah yang ikut tombol sembunyikan saldo. */
@Composable
internal fun fmtMoney(amount: Long, withSign: Boolean = false): String =
    if (LocalHideAmounts.current) "Rp $AmountMask" else Money.format(amount, withSign)

/** Teks nominal apa pun (mis. "+Rp25.000") yang ikut tombol sembunyikan saldo. */
@Composable
internal fun maskOr(text: String): String = if (LocalHideAmounts.current) AmountMask else text

// ------------------------------------------------------------------ Kartu dompet

/** Warna kartu per dompet (gradasi). Dompet buatan sendiri dapat warna dari namanya. */
internal fun walletGradient(name: String): List<Color> = when (name.trim().lowercase()) {
    "tunai" -> listOf(Color(0xFF2FA36B), Color(0xFF0F5A3A))
    "bank" -> listOf(Color(0xFF2E63C7), Color(0xFF102C66))
    "gopay" -> listOf(Color(0xFF00AED6), Color(0xFF00667F))
    "ovo" -> listOf(Color(0xFF6A3FB5), Color(0xFF2E1660))
    "dana" -> listOf(Color(0xFF1C8FF0), Color(0xFF0B4F9C))
    "shopeepay" -> listOf(Color(0xFFF2643A), Color(0xFFB0301A))
    "linkaja" -> listOf(Color(0xFFE8363A), Color(0xFF8E1013))
    else -> {
        val palette = listOf(
            listOf(Color(0xFF3B3F4A), Color(0xFF16181D)),
            listOf(Color(0xFFC9A227), Color(0xFF6E5410)),
            listOf(Color(0xFF14808A), Color(0xFF0A3F45)),
            listOf(Color(0xFFB0407A), Color(0xFF5A1638)),
            listOf(Color(0xFF5B6CFF), Color(0xFF26308A)),
            listOf(Color(0xFF7A8B2E), Color(0xFF3A4512))
        )
        palette[Math.floorMod(name.trim().lowercase().hashCode(), palette.size)]
    }
}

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

private val CardHeight = 196.dp
private val PeekHeight = 46.dp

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
    val stackHeight = PeekHeight * (cards.size - 1) + CardHeight
    Box(
        modifier
            .padding(horizontal = 16.dp)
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
private fun WalletCardView(card: WalletCard, modifier: Modifier = Modifier) {
    val colors = walletGradient(card.name)
    val (icon, _) = walletIcon(card.name)
    Box(
        modifier
            .fillMaxWidth()
            .height(CardHeight)
            .shadow(10.dp, RoundedCornerShape(20.dp), clip = false, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(colors))
            .drawBehind {
                // Pola lingkaran tipis agar kartu tidak polos.
                drawCircle(Color.White.copy(alpha = 0.07f), radius = size.height * 0.9f, center = Offset(size.width * 1.02f, size.height * 0.1f))
                drawCircle(Color.White.copy(alpha = 0.05f), radius = size.height * 0.6f, center = Offset(size.width * 0.12f, size.height * 1.15f))
            }
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        // Baris atas (yang terlihat saat kartu mengintip).
        Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                card.name,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(fmtMoney(card.balance), color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        // Chip ala kartu ATM.
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .padding(top = 6.dp)
                .size(width = 42.dp, height = 30.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Brush.linearGradient(listOf(Color(0xFFE9D38A), Color(0xFFB89637))))
        )
        Icon(
            Icons.Filled.Contactless,
            null,
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.align(Alignment.CenterEnd).padding(top = 6.dp).size(26.dp)
        )
        Column(Modifier.align(Alignment.BottomStart)) {
            Text("Saldo", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
            Text(
                fmtMoney(card.balance),
                color = if (card.balance < 0) Color(0xFFFFC2C2) else Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            if (card.count == 0) "Belum ada transaksi bulan ini" else "${card.count} transaksi bulan ini",
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 4.dp)
        )
    }
}

// ------------------------------------------------------------- Kartu saldo utama

/** Kartu saldo atas: total saldo + ikon mata, selisih bulan, tombol Catat dan Transfer. */
@Composable
internal fun BalanceHeroCard(
    walletCount: Int,
    balance: Long,
    summary: FinanceMath.Summary,
    isCurrentMonth: Boolean,
    hidden: Boolean,
    onToggleHidden: () -> Unit,
    /** v2.7: null bila + di menu bawah menyala (tombol tambah cukup satu). */
    onRecord: (() -> Unit)?,
    onTransfer: () -> Unit
) {
    val c = Ios.colors
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cellColor())
            .padding(18.dp)
    ) {
        Text(
            if (walletCount > 0) "$walletCount dompet · total saldo" else "Total saldo",
            fontSize = 14.sp,
            color = c.secondaryLabel
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (hidden) AmountMask + AmountMask.take(2) else Money.format(animatedLong(balance)),
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = if (balance < 0 && !hidden) c.red else c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(10.dp))
            Icon(
                if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription = if (hidden) "Tampilkan saldo" else "Sembunyikan saldo",
                tint = c.secondaryLabel,
                modifier = Modifier
                    .clip(CircleShape)
                    .bounceClick(onClick = onToggleHidden)
                    .padding(6.dp)
                    .size(24.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (summary.net >= 0) Icons.Filled.NorthEast else Icons.Filled.SouthWest,
                null,
                tint = if (summary.net >= 0) c.green else c.red,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                fmtMoney(animatedLong(summary.net), withSign = true) + if (isCurrentMonth) " bulan ini" else " bulan itu",
                fontSize = 14.sp,
                color = if (summary.net >= 0) c.green else c.red
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Masuk", fmtMoney(animatedLong(summary.income)), c.green, Modifier.weight(1f))
            MiniStat("Keluar", fmtMoney(animatedLong(summary.expense)), c.red, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (onRecord != null) PillAction("Catat", Icons.Filled.Add, primary = true, modifier = Modifier.weight(1f), onClick = onRecord)
            PillAction("Transfer", Icons.Filled.SwapHoriz, primary = false, modifier = Modifier.weight(1f), onClick = onTransfer)
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: Color, modifier: Modifier) {
    val c = Ios.colors
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.fill)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 12.sp, color = c.secondaryLabel)
        }
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PillAction(text: String, icon: ImageVector, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Ios.colors
    Row(
        modifier
            .clip(CircleShape)
            .background(if (primary) c.accent else c.fill)
            .bounceClick(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (primary) Color.White else c.label, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = if (primary) Color.White else c.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ------------------------------------------------------------- Rincian saldo

private val RangeFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("d MMM", Fmt.locale)
}
private val RangeFmtYear = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("d MMM yyyy", Fmt.locale)
}

internal fun rangeLabel(from: Long, to: Long): String {
    val last = to - 1
    return RangeFmt.get()!!.format(Date(from)) + " – " + RangeFmtYear.get()!!.format(Date(last))
}

/** "Saldo awal + Uang masuk − Uang keluar = Saldo akhir" untuk periode pilihan. */
@Composable
internal fun BalanceBreakdownCard(
    breakdown: FinanceMath.Breakdown,
    period: FinanceMath.Period,
    range: Pair<Long, Long>,
    onPeriod: ((FinanceMath.Period) -> Unit)?,
    modifier: Modifier = Modifier,
    title: String? = null
) {
    val c = Ios.colors
    Column(
        modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(SectionRadiusDp))
            .background(cellColor())
            .padding(16.dp)
    ) {
        if (title != null) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.label)
            Spacer(Modifier.height(6.dp))
        }
        if (onPeriod != null) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinanceMath.Period.entries.forEach { p ->
                    val selected = p == period
                    Text(
                        p.label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) Color.White else c.label,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) c.accent else c.fill)
                            .bounceClick { onPeriod(p) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Text(
            (if (onPeriod != null) period.label + ", " else "") + rangeLabel(range.first, range.second),
            fontSize = 14.sp,
            color = c.secondaryLabel
        )
        Spacer(Modifier.height(8.dp))
        BreakdownLine("", "Saldo awal", null, fmtMoney(breakdown.opening), c.label)
        BreakdownLine("+", "Uang masuk", Icons.Filled.SouthWest, fmtMoney(breakdown.income), c.green)
        BreakdownLine("−", "Uang keluar", Icons.Filled.NorthEast, fmtMoney(breakdown.expense), c.orange)
        Hairline(Modifier.padding(vertical = 6.dp))
        BreakdownLine("=", "Saldo akhir", null, fmtMoney(breakdown.closing), if (breakdown.closing < 0 && !LocalHideAmounts.current) c.red else c.label, bold = true)
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                breakdown.income == 0L && breakdown.expense == 0L -> "Belum ada uang masuk atau keluar di periode ini."
                breakdown.net > 0 -> "Uang masuk lebih besar daripada uang keluar."
                breakdown.net < 0 -> "Uang keluar lebih besar daripada uang masuk."
                else -> "Uang masuk sama dengan uang keluar."
            },
            fontSize = 13.sp,
            color = c.secondaryLabel
        )
    }
}

private val SectionRadiusDp = 16.dp

@Composable
private fun BreakdownLine(sign: String, label: String, icon: ImageVector?, value: String, color: Color, bold: Boolean = false) {
    val c = Ios.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(sign, fontSize = 16.sp, color = c.secondaryLabel, modifier = Modifier.width(18.dp))
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontSize = 15.sp, color = c.label, modifier = Modifier.weight(1f))
        Text(value, fontSize = if (bold) 18.sp else 16.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

// ------------------------------------------------------------------- Kurs (online)

/** Baris kurs di atas Keuangan saat Mode online menyala. */
@Composable
internal fun RatesStrip(snapshot: RateSnapshot?, error: String?, loading: Boolean, onRefresh: () -> Unit) {
    val c = Ios.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        if (snapshot != null) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val codes = RatesParser.currencies + listOf(RatesParser.GOLD_GRAM, RatesParser.SILVER_GRAM)
                codes.forEach { code ->
                    val v = snapshot.idrPer[code] ?: return@forEach
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(cellColor())
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(RatesParser.label(code), fontSize = 12.sp, color = c.secondaryLabel)
                        Spacer(Modifier.width(6.dp))
                        Text(RatesParser.formatIdr(v), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.label)
                    }
                }
            }
        }
        val stale = snapshot != null && System.currentTimeMillis() - snapshot.fetchedAt > 12 * 60 * 60_000L
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (error != null || stale) {
                Icon(Icons.Filled.WifiOff, null, tint = c.orange, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                when {
                    loading && snapshot == null -> "Mengambil kurs…"
                    snapshot == null -> error ?: "Kurs belum diambil."
                    error != null -> "Offline. Kurs terakhir diambil ${whenLabel(snapshot.fetchedAt)}"
                    else -> "Kurs diambil ${whenLabel(snapshot.fetchedAt)}" +
                        (if (snapshot.idrPer.containsKey(RatesParser.GOLD_GRAM)) " · emas & perak harga dunia" else "")
                },
                fontSize = 12.sp,
                color = c.secondaryLabel,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Icon(
                Icons.Filled.Refresh,
                contentDescription = "Ambil kurs lagi",
                tint = if (loading) c.tertiaryLabel else c.accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .bounceClick(enabled = !loading, onClick = onRefresh)
                    .padding(6.dp)
                    .size(18.dp)
            )
        }
    }
}

private fun whenLabel(millis: Long): String {
    val day = Fmt.relativeDay(millis)
    return (if (day == "Hari ini" || day == "Kemarin" || day == "Besok") day.lowercase() else day) + " " + Fmt.time(millis)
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
    val c = Ios.colors
    val activity = remember(confirmed, card.name) { FinanceMath.walletActivity(confirmed, card.name) }
    val walletRecurring = remember(recurring, card.name) {
        recurring.filter { it.wallet.trim().equals(card.name, true) || it.toWallet.trim().equals(card.name, true) }
    }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 aktivitas, 1 rutin, 2 analitik
    var period by rememberSaveable { mutableStateOf(FinanceMath.Period.MONTH) }
    var showAll by rememberSaveable { mutableStateOf(false) }

    androidx.compose.runtime.CompositionLocalProvider(LocalHideAmounts provides hidden) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (c.dark) c.cell else c.groupedBackground
        ) {
            InSheet {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                    SheetHeader(title = "Aktivitas ${card.name}", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                    WalletCardView(card, Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RoundAction("Catat", Icons.Filled.Add, primary = true, onClick = onRecord)
                        RoundAction("Transfer", Icons.Filled.SwapHoriz, primary = false, onClick = onTransfer)
                        RoundAction("Rutin", Icons.Filled.Repeat, primary = false, selected = tab == 1) { tab = if (tab == 1) 0 else 1 }
                        RoundAction("Analitik", Icons.Filled.BarChart, primary = false, selected = tab == 2) { tab = if (tab == 2) 0 else 2 }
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
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 20.dp).clip(RoundedCornerShape(8.dp)).bounceClick(onClick = onNewRecurring).padding(6.dp)
                            )
                        }
                        2 -> {
                            val range = FinanceMath.periodRange(period, monthStart)
                            val b = remember(confirmed, card.name, range) { FinanceMath.breakdown(confirmed, range.first, range.second, card.name) }
                            BalanceBreakdownCard(b, period, range, onPeriod = { period = it })
                            val cats = remember(confirmed, card.name, range) {
                                FinanceMath.categoryTotals(
                                    confirmed.filter { it.wallet.trim().equals(card.name, true) },
                                    TxType.EXPENSE, range.first, range.second
                                )
                            }
                            if (cats.isNotEmpty()) {
                                Spacer(Modifier.height(14.dp))
                                SheetGroupTitle("Pengeluaran per kategori")
                                CategoryDonutCard(cats, TxType.EXPENSE)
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
                                        fontSize = 16.sp,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).clip(RoundedCornerShape(8.dp)).bounceClick { showAll = true }.padding(6.dp)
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
        fontSize = 13.sp,
        color = Ios.colors.secondaryLabel,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp, bottom = 6.dp)
    )
}

@Composable
private fun SheetNote(text: String) {
    Text(text, fontSize = 14.sp, color = Ios.colors.secondaryLabel, modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp))
}

@Composable
private fun SheetCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(SectionRadiusDp))
            .background(cellColor())
    ) { content() }
}

@Composable
private fun RoundAction(label: String, icon: ImageVector, primary: Boolean, selected: Boolean = false, onClick: () -> Unit) {
    val c = Ios.colors
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).bounceClick(onClick = onClick).padding(4.dp),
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
            Icon(icon, null, tint = if (primary) Color.White else if (selected) c.accent else c.label, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 12.sp, color = if (selected) c.accent else c.label)
    }
}

@Composable
private fun WalletTxRow(tx: FinanceTx, wallet: String, onClick: () -> Unit) {
    val c = Ios.colors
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
                fontSize = 16.sp,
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
                fontSize = 13.sp,
                color = c.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            maskOr((if (incoming) "+" else "-") + Money.format(tx.amount)),
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = if (incoming) c.green else c.label
        )
    }
}
