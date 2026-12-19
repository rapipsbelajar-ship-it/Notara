package com.notara.app.data

import java.util.Calendar

/**
 * v1.5: hitungan catatan keuangan (logika murni, diuji unit test).
 * Transaksi [FinanceTx.pending] (dicatat otomatis, belum dicek) TIDAK ikut
 * dihitung sampai pengguna menyimpannya.
 */
object FinanceMath {

    data class Summary(val income: Long, val expense: Long) {
        val net: Long get() = income - expense
    }

    /** 00.00 tanggal 1 pada bulan [millis]. */
    fun monthStart(millis: Long): Long = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun addMonths(monthStart: Long, months: Int): Long = Calendar.getInstance().apply {
        timeInMillis = monthStart
        add(Calendar.MONTH, months)
    }.timeInMillis.let { monthStart(it) }

    private fun counted(txs: List<FinanceTx>) = txs.asSequence().filter { !it.pending && it.amount > 0 }

    /** Pemasukan & pengeluaran pada [from, to). Transfer tidak dihitung. */
    fun summary(txs: List<FinanceTx>, from: Long, to: Long): Summary {
        var income = 0L
        var expense = 0L
        counted(txs).filter { it.occurredAt in from until to }.forEach {
            when (it.txType) {
                TxType.INCOME -> income += it.amount
                TxType.EXPENSE -> expense += it.amount
                TxType.TRANSFER -> Unit
            }
        }
        return Summary(income, expense)
    }

    /** Saldo total semua waktu: pemasukan - pengeluaran. */
    fun balance(txs: List<FinanceTx>): Long = summary(txs, Long.MIN_VALUE, Long.MAX_VALUE).net

    /**
     * Saldo per dompet: pemasukan menambah dompetnya, pengeluaran mengurangi,
     * transfer memindahkan dari [FinanceTx.wallet] ke [FinanceTx.toWallet].
     * Urutan: dompet bawaan dulu, lalu dompet buatan pengguna (A-Z).
     */
    fun walletBalances(txs: List<FinanceTx>): List<Pair<String, Long>> {
        val map = linkedMapOf<String, Long>()
        fun add(wallet: String, delta: Long) {
            val name = wallet.trim().ifBlank { "Lainnya" }
            map[name] = (map[name] ?: 0L) + delta
        }
        counted(txs).forEach {
            when (it.txType) {
                TxType.INCOME -> add(it.wallet, it.amount)
                TxType.EXPENSE -> add(it.wallet, -it.amount)
                TxType.TRANSFER -> {
                    add(it.wallet, -it.amount)
                    add(it.toWallet, it.amount)
                }
            }
        }
        val order = FinanceCatalog.wallets
        return map.entries
            .sortedWith(compareBy<Map.Entry<String, Long>>({ order.indexOf(it.key).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it.key.lowercase() }))
            .map { it.key to it.value }
    }

    /** Total per kategori untuk satu jenis pada [from, to), terbesar dulu. */
    fun categoryTotals(txs: List<FinanceTx>, type: TxType, from: Long, to: Long): List<Pair<String, Long>> =
        counted(txs)
            .filter { it.txType == type && it.occurredAt in from until to }
            .groupBy { it.category.trim().ifBlank { "Lainnya" } }
            .map { (k, v) -> k to v.sumOf { it.amount } }
            .sortedByDescending { it.second }

    /** Selisih bersih satu hari (untuk judul kelompok harian). */
    fun dayNet(txs: List<FinanceTx>): Long = counted(txs).sumOf {
        when (it.txType) {
            TxType.INCOME -> it.amount
            TxType.EXPENSE -> -it.amount
            TxType.TRANSFER -> 0L
        }
    }
}

/** Format rupiah ala Indonesia: Rp25.000, -Rp1.500.000. */
object Money {
    fun format(amount: Long, withSign: Boolean = false): String {
        val sign = when {
            amount < 0 -> "-"
            withSign && amount > 0 -> "+"
            else -> ""
        }
        return "${sign}Rp${group(if (amount == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(amount))}"
    }

    /** 1500000 -> "1.500.000". */
    fun group(value: Long): String {
        val digits = value.toString()
        val sb = StringBuilder()
        digits.forEachIndexed { i, ch ->
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append('.')
            sb.append(ch)
        }
        return sb.toString()
    }

    /** Ambil angka dari teks ketikan ("25.000" -> 25000). Null bila kosong/terlalu besar. */
    fun parseInput(text: String): Long? {
        val digits = text.filter { it.isDigit() }.trimStart('0')
        if (digits.isEmpty()) return if (text.any { it.isDigit() }) 0L else null
        if (digits.length > 13) return null
        return digits.toLong()
    }
}
