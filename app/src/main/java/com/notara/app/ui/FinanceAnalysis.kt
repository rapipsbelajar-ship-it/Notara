package com.notara.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.FinanceMath
import com.notara.app.data.RateSnapshot
import com.notara.app.data.RatesParser
import com.notara.app.data.TxType
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rowClick
import java.text.SimpleDateFormat
import java.util.Date

/** Masuk dan keluar beberapa bulan terakhir. Ketuk satu bulan untuk membukanya. */
@Composable
internal fun MonthlyBars(totals: List<FinanceMath.MonthTotal>, selectedMonth: Long, onSelect: (Long) -> Unit) {
    if (totals.isEmpty()) return
    val c = Nt.colors
    val selected = totals.firstOrNull { it.monthStart == selectedMonth } ?: totals.last()
    val top = totals.maxOf { maxOf(it.income, it.expense) }.coerceAtLeast(1L)
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page)) {
        // Keterangan warnanya sekaligus angka bulan yang dipilih.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Legend(c.green, "Masuk", maskOr(compactAmount(selected.income)))
            Legend(c.red, "Keluar", maskOr(compactAmount(selected.expense)))
        }
        Spacer(Modifier.height(14.dp))
        Canvas(
            Modifier.fillMaxWidth().height(132.dp)
                .semantics { contentDescription = "Uang masuk dan keluar ${totals.size} bulan terakhir" }
                .pointerInput(totals) {
                    detectTapGestures { onSelect(totals[(it.x / size.width * totals.size).toInt().coerceIn(totals.indices)].monthStart) }
                }
        ) {
            val slot = size.width / totals.size
            val w = (slot * 0.24f).coerceAtMost(16.dp.toPx())
            val gap = 3.dp.toPx()
            // Garis bantu di puncak dan tengah, supaya tinggi batang bisa dibandingkan.
            val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
            listOf(4.dp.toPx(), (size.height + 4.dp.toPx()) / 2).forEach { y -> drawLine(c.separator, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = dash) }
            drawLine(c.separator, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            // Bulan yang dipilih diberi alas tipis.
            totals.indexOfFirst { it.monthStart == selected.monthStart }.takeIf { it >= 0 }?.let { i ->
                drawRoundRect(c.accentWash, Offset(slot * i + 2.dp.toPx(), 0f), Size(slot - 4.dp.toPx(), size.height), CornerRadius(8.dp.toPx()))
            }
            totals.forEachIndexed { i, t ->
                val alpha = if (t.monthStart == selected.monthStart) 1f else 0.46f
                val x = slot * i + slot / 2
                fun bar(v: Long, left: Float, color: Color) {
                    if (v <= 0) return
                    val h = ((size.height - 4.dp.toPx()) * v / top).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(color.copy(alpha = alpha), Offset(left, size.height - h), Size(w, h), CornerRadius(3.dp.toPx()))
                }
                bar(t.income, x - w - gap / 2, c.green)
                bar(t.expense, x + gap / 2, c.red)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            totals.forEach { t ->
                val on = t.monthStart == selected.monthStart
                Text(
                    Fmt.capitalized(Fmt.monthShort(t.monthStart)), fontSize = Nt.size.caption, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (on) c.label else c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
            }
        }
        val spent = totals.map { it.expense }.filter { it > 0 }
        if (spent.isNotEmpty()) Text(
            "Rata-rata keluar ${fmtMoney(spent.sum() / spent.size)} sebulan.", fontSize = Nt.size.footnote, color = c.secondaryLabel,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
private fun Legend(color: Color, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel)
        Spacer(Modifier.width(5.dp))
        Text(value, style = Nt.text.number, fontSize = Nt.size.footnote, fontWeight = FontWeight.SemiBold, color = Nt.colors.label, maxLines = 1)
    }
}

/** Satu batang utuh yang dibagi per kategori, lalu rinciannya. [onOpen] null = tidak bisa diketuk. */
@Composable
internal fun CategoryBreakdown(items: List<Pair<String, Long>>, type: TxType, onOpen: ((String) -> Unit)? = null) {
    if (items.isEmpty()) return
    val c = Nt.colors
    val styles = items.map { categoryStyle(it.first, type) }
    val total = items.sumOf { it.second }.coerceAtLeast(1L)
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 4.dp, bottom = 10.dp).height(12.dp).clip(CircleShape)) {
            val gap = 2.dp.toPx()
            var x = 0f
            items.forEachIndexed { i, (_, v) ->
                val w = size.width * v / total
                drawRect(styles[i].second, Offset(x, 0f), Size((w - gap).coerceAtLeast(1f), size.height))
                x += w
            }
        }
        items.forEachIndexed { i, (name, sum) ->
            if (i > 0) Hairline(startInset = Nt.space.page + 40.dp)
            Row(
                Modifier.fillMaxWidth().rowClick(onClick = onOpen?.let { { it(name) } }).padding(horizontal = Nt.space.page, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(styles[i].first, null, tint = styles[i].second, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(18.dp))
                Text(name, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("${Math.round(100.0 * sum / total)}%", style = Nt.text.number, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 10.dp))
                Text(fmtMoney(sum), style = Nt.text.number, fontSize = Nt.size.body, fontWeight = FontWeight.Medium, color = c.label)
            }
        }
    }
}

private val RangeFmt = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("d MMM", Fmt.locale)
}
private val RangeFmtYear = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("d MMM yyyy", Fmt.locale)
}

internal fun rangeLabel(from: Long, to: Long): String =
    RangeFmt.get()!!.format(Date(from)) + " sampai " + RangeFmtYear.get()!!.format(Date(to - 1))

/** Saldo awal, tambah uang masuk, kurang uang keluar, sama dengan saldo akhir. */
@Composable
internal fun BalanceBreakdown(b: FinanceMath.Breakdown, period: FinanceMath.Period, range: Pair<Long, Long>, onPeriod: (FinanceMath.Period) -> Unit) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.sheet),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) { FinanceMath.Period.entries.forEach { p -> NtChip(p.label, p == period, { onPeriod(p) }) } }
        Column(Modifier.padding(horizontal = Nt.space.page).padding(top = 12.dp)) {
            Text(Fmt.capitalized(rangeLabel(range.first, range.second)), fontSize = Nt.size.footnote, color = c.secondaryLabel)
            Spacer(Modifier.height(6.dp))
            Line("Saldo awal", fmtMoney(b.opening), c.label)
            Line("Uang masuk", (if (b.income > 0) "+" else "") + fmtMoney(b.income), c.green)
            Line("Uang keluar", (if (b.expense > 0) "−" else "") + fmtMoney(b.expense), c.red)
            Hairline(Modifier.padding(vertical = 6.dp))
            Line("Saldo akhir", fmtMoney(b.closing), if (b.closing < 0 && !LocalHideAmounts.current) c.red else c.label, bold = true)
        }
    }
}

@Composable
private fun Line(label: String, value: String, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = Nt.size.body, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, color = Nt.colors.label, modifier = Modifier.weight(1f))
        Text(value, style = Nt.text.number, fontSize = if (bold) Nt.size.heading else Nt.size.body, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium, color = color, maxLines = 1)
    }
}

/** Kurs dan harga emas, hanya saat Mode online menyala. */
@Composable
internal fun RatesBlock(snapshot: RateSnapshot?, error: String?, loading: Boolean, onRefresh: () -> Unit) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth()) {
        if (snapshot != null) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page), horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            (RatesParser.currencies + listOf(RatesParser.GOLD_GRAM, RatesParser.SILVER_GRAM)).forEach { code ->
                val v = snapshot.idrPer[code] ?: return@forEach
                Column {
                    Text(RatesParser.label(code), fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    Text(RatesParser.formatIdr(v), style = Nt.text.number, fontSize = Nt.size.body, fontWeight = FontWeight.Medium, color = c.label)
                }
            }
        }
        val stale = snapshot != null && System.currentTimeMillis() - snapshot.fetchedAt > 12 * 60 * 60_000L
        Row(Modifier.fillMaxWidth().padding(start = Nt.space.page, end = 10.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (error != null || stale) {
                Icon(Icons.Rounded.WifiOff, null, tint = c.orange, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                when {
                    loading && snapshot == null -> "Mengambil kurs…"
                    snapshot == null -> error ?: "Kurs belum diambil."
                    error != null -> "Sedang offline. Kurs terakhir diambil ${whenLabel(snapshot.fetchedAt)}."
                    else -> "Diambil ${whenLabel(snapshot.fetchedAt)}." + (if (snapshot.idrPer.containsKey(RatesParser.GOLD_GRAM)) " Emas dan perak harga dunia." else "")
                },
                fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Rounded.Refresh, contentDescription = "Ambil kurs lagi", tint = if (loading) c.tertiaryLabel else c.accent,
                modifier = Modifier.clip(CircleShape).bounceClick(enabled = !loading, onClick = onRefresh).padding(10.dp).size(20.dp)
            )
        }
    }
}

private fun whenLabel(millis: Long): String {
    val day = Fmt.relativeDay(millis)
    return (if (day == "Hari ini" || day == "Kemarin" || day == "Besok") day.lowercase() else day) + " " + Fmt.time(millis)
}
