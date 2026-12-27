package com.notara.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.CalendarMath
import com.notara.app.data.FinanceMath
import com.notara.app.data.Money
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick

/** Pemilih bulan: ketuk namanya untuk kembali ke bulan ini. */
@Composable
internal fun MonthSwitcher(month: Long, onShift: (Int) -> Unit, onToday: () -> Unit) {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            Fmt.capitalized(Fmt.monthYear(month)), fontSize = Nt.size.body, fontWeight = FontWeight.Medium, color = c.label,
            modifier = Modifier.clip(Nt.shape.small).bounceClick(onClick = onToday).padding(horizontal = 8.dp, vertical = 8.dp)
        )
        Spacer(Modifier.weight(1f))
        BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Bulan sebelumnya", tint = c.secondaryLabel) { onShift(-1) }
        BarIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Bulan berikutnya", tint = c.secondaryLabel) { onShift(1) }
    }
}

/** Ringkasan bulan di atas kertas: saldo sekarang, uang masuk dan keluar, lalu pengeluaran per hari. */
@Composable
internal fun MonthSummary(
    balance: Long, walletCount: Int, summary: FinanceMath.Summary, daily: LongArray, month: Long, hidden: Boolean, onToggleHidden: () -> Unit
) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (walletCount > 1) "Saldo di $walletCount dompet" else "Saldo", fontSize = Nt.size.callout, color = c.secondaryLabel)
            Icon(
                if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (hidden) "Tampilkan saldo" else "Sembunyikan saldo", tint = c.secondaryLabel,
                modifier = Modifier.clip(Nt.shape.small).bounceClick(onClick = onToggleHidden).padding(10.dp).size(18.dp)
            )
        }
        Text(
            if (hidden) "Rp $AmountMask" else Money.format(animatedLong(balance)).trueMinus(), style = Nt.text.amount, fontSize = 38.sp, lineHeight = 44.sp,
            color = if (balance < 0 && !hidden) c.red else c.label, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(14.dp))
        MonthFlows(summary, daily, month)
    }
}

/** Uang masuk dan keluar bulan [month], lalu pengeluaran per hari. */
@Composable
internal fun MonthFlows(summary: FinanceMath.Summary, daily: LongArray, month: Long, modifier: Modifier = Modifier) {
    val c = Nt.colors
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Flow("Masuk", summary.income, Icons.Rounded.SouthWest, c.green, Modifier.weight(1f))
            Flow("Keluar", summary.expense, Icons.Rounded.NorthEast, c.red, Modifier.weight(1f))
        }
        if (daily.any { it > 0 }) {
            Spacer(Modifier.height(20.dp))
            DayBars(daily, month)
        }
    }
}

@Composable
private fun Flow(label: String, amount: Long, icon: ImageVector, color: Color, modifier: Modifier) {
    val c = Nt.colors
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, fontSize = Nt.size.footnote, color = c.secondaryLabel)
        }
        if (c.aurora) com.notara.app.ui.kit.FitText(fmtMoney(animatedLong(amount)), style = Nt.text.amount.copy(fontSize = Nt.size.heading), color = c.label, minScale = 0.6f)
        else Text(fmtMoney(animatedLong(amount)), style = Nt.text.amount, fontSize = Nt.size.heading, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Pengeluaran tiap hari dalam sebulan sebagai batang tipis. Sentuh atau geser untuk membaca satu
 * hari; tanpa disentuh, yang tampil rata-ratanya.
 */
@Composable
private fun DayBars(daily: LongArray, month: Long) {
    val c = Nt.colors
    val now = System.currentTimeMillis()
    val today = if (FinanceMath.monthStart(now) == month) java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_MONTH) - 1 else -1
    var picked by remember(month) { mutableIntStateOf(-1) }
    val passed = if (today >= 0) today + 1 else daily.size
    val average = daily.sum() / passed.coerceAtLeast(1)
    val caption = if (picked in daily.indices) Fmt.capitalized(Fmt.dayMonth(dayOf(month, picked))) + ": " + maskOr(Money.format(daily[picked]))
        else "Rata-rata " + maskOr(Money.format(average)) + " sehari"
    Column(Modifier.fillMaxWidth()) {
        Text(caption, style = Nt.text.number, fontSize = Nt.size.footnote, color = if (picked >= 0) c.label else c.secondaryLabel, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier.fillMaxWidth().height(56.dp)
                .semantics { contentDescription = "Pengeluaran per hari. $caption" }
                .pointerInput(daily.size, month) {
                    detectTapGestures { p ->
                        val i = (p.x / size.width * daily.size).toInt().coerceIn(daily.indices)
                        picked = if (picked == i) -1 else i
                    }
                }
        ) {
            val slot = size.width / daily.size
            val w = (slot * 0.56f).coerceAtMost(8.dp.toPx())
            val top = daily.max().coerceAtLeast(1L)
            val floor = 2.dp.toPx()
            // Garis rata-rata: hari yang lewat garis ini lebih boros dari biasanya.
            if (average > 0) {
                val y = size.height * (1 - average.toFloat() / top)
                drawLine(c.tertiaryLabel, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())), alpha = 0.6f)
            }
            daily.forEachIndexed { i, v ->
                val h = if (v > 0) (size.height * v / top).coerceAtLeast(4.dp.toPx()) else floor
                val color = when {
                    i == picked || (picked < 0 && i == today) -> c.accent
                    v > 0 -> c.accent.copy(alpha = if (picked >= 0) 0.3f else 0.42f)
                    else -> c.separator
                }
                drawRoundRect(color, Offset(slot * i + (slot - w) / 2, size.height - h), Size(w, h), CornerRadius(w / 2.5f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf("1" to TextAlign.Start, (daily.size / 2).toString() to TextAlign.Center, daily.size.toString() to TextAlign.End).forEach { (t, a) ->
                Text(t, style = Nt.text.number, fontSize = Nt.size.tiny, color = c.secondaryLabel, textAlign = a, modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun dayOf(month: Long, index: Int): Long = CalendarMath.addDays(month, index)
