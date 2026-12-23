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
    /** v2.9: pengeluaran tiap hari di bulan [monthStart]; indeks 0 = tanggal 1. */
    fun dailyExpense(txs: List<FinanceTx>, monthStart: Long): LongArray {
        val end = addMonths(monthStart, 1)
        val cal = Calendar.getInstance().apply { timeInMillis = monthStart }
        val out = LongArray(cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        counted(txs).forEach {
            if (it.txType != TxType.EXPENSE || it.occurredAt < monthStart || it.occurredAt >= end) return@forEach
            cal.timeInMillis = it.occurredAt
            out[cal.get(Calendar.DAY_OF_MONTH) - 1] += it.amount
        }
        return out
    }

    fun dayNet(txs: List<FinanceTx>): Long = counted(txs).sumOf {
        when (it.txType) {
            TxType.INCOME -> it.amount
            TxType.EXPENSE -> -it.amount
            TxType.TRANSFER -> 0L
        }
    }

    // ------------------------------------------------------------ v1.6

    data class MonthTotal(val monthStart: Long, val income: Long, val expense: Long)

    /** Pemasukan & pengeluaran [count] bulan terakhir, berakhir di bulan [lastMonthStart] (urut lama -> baru). */
    fun monthlyTotals(txs: List<FinanceTx>, lastMonthStart: Long, count: Int): List<MonthTotal> =
        (count - 1 downTo 0).map { back ->
            val start = addMonths(lastMonthStart, -back)
            val s = summary(txs, start, addMonths(start, 1))
            MonthTotal(start, s.income, s.expense)
        }

    /** Tingkat anggaran: aman, hampir habis (>= 80%), habis/lewat (>= 100%). */
    enum class BudgetLevel { OK, WARNING, OVER }

    const val WARNING_FRACTION = 0.8

    data class BudgetStatus(val budget: Budget, val spent: Long) {
        val limit: Long get() = budget.monthlyLimit
        val remaining: Long get() = limit - spent
        val fraction: Float get() = if (limit <= 0L) 0f else (spent.toDouble() / limit).toFloat()
        val level: BudgetLevel
            get() = when {
                limit <= 0L -> BudgetLevel.OK
                spent >= limit -> BudgetLevel.OVER
                spent >= limit * WARNING_FRACTION -> BudgetLevel.WARNING
                else -> BudgetLevel.OK
            }
    }

    /**
     * Status setiap anggaran pada bulan [monthStart]. Kategori dicocokkan tanpa
     * peduli huruf besar/kecil. Urutan: paling mendekati/lewat batas dulu.
     */
    fun budgetStatus(txs: List<FinanceTx>, budgets: List<Budget>, monthStart: Long): List<BudgetStatus> {
        val totals = categoryTotals(txs, TxType.EXPENSE, monthStart, addMonths(monthStart, 1))
            .groupBy({ it.first.lowercase() }, { it.second })
            .mapValues { (_, sums) -> sums.sum() }
        return budgets
            .map { BudgetStatus(it, totals[it.category.trim().lowercase()] ?: 0L) }
            .sortedWith(compareByDescending<BudgetStatus> { it.fraction }.thenBy { it.budget.category.lowercase() })
    }

    // ------------------------------------------------------------ v2.2

    /**
     * Rincian saldo pada [from, to): saldo awal + masuk - keluar = saldo akhir.
     * Tanpa [wallet]: semua dompet, transfer tidak dihitung (uangnya tetap milikmu).
     * Dengan [wallet]: transfer masuk ke dompet itu dihitung masuk, transfer keluar dihitung keluar.
     */
    data class Breakdown(val opening: Long, val income: Long, val expense: Long) {
        val closing: Long get() = opening + income - expense
        val net: Long get() = income - expense
    }

    private fun sameWallet(a: String, b: String) = a.trim().ifBlank { "Lainnya" }.equals(b.trim().ifBlank { "Lainnya" }, ignoreCase = true)

    /** Perubahan saldo karena satu transaksi: (masuk, keluar). */
    private fun flow(tx: FinanceTx, wallet: String?): Pair<Long, Long> = when (tx.txType) {
        TxType.INCOME -> if (wallet == null || sameWallet(tx.wallet, wallet)) tx.amount to 0L else 0L to 0L
        TxType.EXPENSE -> if (wallet == null || sameWallet(tx.wallet, wallet)) 0L to tx.amount else 0L to 0L
        TxType.TRANSFER -> when {
            wallet == null -> 0L to 0L
            sameWallet(tx.wallet, wallet) && sameWallet(tx.toWallet, wallet) -> 0L to 0L
            sameWallet(tx.toWallet, wallet) -> tx.amount to 0L
            sameWallet(tx.wallet, wallet) -> 0L to tx.amount
            else -> 0L to 0L
        }
    }

    fun breakdown(txs: List<FinanceTx>, from: Long, to: Long, wallet: String? = null): Breakdown {
        var opening = 0L
        var income = 0L
        var expense = 0L
        counted(txs).forEach { tx ->
            val (inc, exp) = flow(tx, wallet)
            when {
                tx.occurredAt < from -> opening += inc - exp
                tx.occurredAt < to -> { income += inc; expense += exp }
            }
        }
        return Breakdown(opening, income, expense)
    }

    /** Transaksi yang menyentuh dompet [wallet] (termasuk transfer masuk/keluar), terbaru dulu. */
    fun walletActivity(txs: List<FinanceTx>, wallet: String): List<FinanceTx> =
        txs.filter { !it.pending && (sameWallet(it.wallet, wallet) || (it.txType == TxType.TRANSFER && sameWallet(it.toWallet, wallet))) }
            .sortedByDescending { it.occurredAt }

    /** Pilihan periode rincian saldo, semuanya berakhir di akhir bulan [monthStart]. */
    enum class Period(val label: String) { MONTH("Bulan ini"), QUARTER("3 bulan"), HALF("6 bulan"), YEAR("Tahun ini") }

    /** [from, to) untuk [period] yang berakhir di bulan [monthStart]. */
    fun periodRange(period: Period, monthStart: Long): Pair<Long, Long> {
        val end = addMonths(monthStart, 1)
        val start = when (period) {
            Period.MONTH -> monthStart
            Period.QUARTER -> addMonths(monthStart, -2)
            Period.HALF -> addMonths(monthStart, -5)
            Period.YEAR -> Calendar.getInstance().apply {
                timeInMillis = monthStart
                set(Calendar.MONTH, Calendar.JANUARY)
            }.timeInMillis.let { monthStart(it) }
        }
        return start to end
    }

    /** Total semua anggaran dan total terpakai (untuk ringkasan). */
    fun budgetTotals(status: List<BudgetStatus>): Pair<Long, Long> =
        status.sumOf { it.limit } to status.sumOf { it.spent.coerceAtMost(Long.MAX_VALUE / 4) }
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
