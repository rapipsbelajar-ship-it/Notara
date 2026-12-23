package com.notara.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import com.notara.app.data.Money

/** True = nominal di tab Keuangan ditutup titik-titik. */
val LocalHideAmounts = compositionLocalOf { false }

internal const val AmountMask = "••••••"

/** Rupiah yang ikut tombol sembunyikan saldo. */
@Composable
internal fun fmtMoney(amount: Long, withSign: Boolean = false): String =
    if (LocalHideAmounts.current) "Rp $AmountMask" else Money.format(amount, withSign).trueMinus()

/** Tanda kurang yang sebenarnya, selebar tanda tambah. */
internal fun String.trueMinus() = replace('-', '−')

/** Teks nominal apa pun (mis. "+Rp25.000") yang ikut tombol sembunyikan saldo. */
@Composable
internal fun maskOr(text: String): String = if (LocalHideAmounts.current) AmountMask else text

/** 1.250.000 -> "Rp1,25 jt"; 850.000 -> "Rp850 rb". */
internal fun compactAmount(amount: Long): String {
    val abs = kotlin.math.abs(amount)
    val sign = if (amount < 0) "−" else ""
    fun one(v: Double): String {
        val s = String.format(java.util.Locale("id", "ID"), "%.2f", v).trimEnd('0').trimEnd(',')
        return s
    }
    return when {
        abs >= 1_000_000_000L -> "${sign}Rp${one(abs / 1_000_000_000.0)} M"
        abs >= 1_000_000L -> "${sign}Rp${one(abs / 1_000_000.0)} jt"
        abs >= 10_000L -> "${sign}Rp${abs / 1_000} rb"
        else -> Money.format(amount)
    }
}
