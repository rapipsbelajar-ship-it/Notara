package com.notara.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** v1.5: jenis transaksi keuangan. Disimpan sebagai nama enum di database. */
enum class TxType(val label: String) {
    EXPENSE("Pengeluaran"),
    INCOME("Pemasukan"),
    /** Pindah dana antar-dompet (mis. top up GoPay dari bank). Tidak dihitung pemasukan/pengeluaran. */
    TRANSFER("Transfer");

    companion object {
        fun fromName(name: String): TxType = entries.firstOrNull { it.name == name } ?: EXPENSE
    }
}

/**
 * v1.5: satu transaksi di catatan keuangan (tabel baru di schema Room versi 3).
 * - [amount] nominal rupiah bulat, selalu positif. Arah uang ditentukan [type].
 * - [wallet] dompet asal/tempat transaksi (mis. "Tunai", "GoPay").
 * - [toWallet] dompet tujuan, hanya untuk [TxType.TRANSFER].
 * - [note] keterangan bebas (mis. nama toko/penerima).
 * - [occurredAt] waktu transaksi (epoch millis).
 * - [source] [SOURCE_MANUAL] atau [SOURCE_AUTO] (dari notifikasi e-wallet).
 * - [pending] true = dicatat otomatis dan belum dicek pengguna; belum masuk
 *   hitungan saldo/ringkasan sampai disimpan.
 * - [rawText] teks notifikasi asli untuk transaksi otomatis (maks 500 huruf).
 * - [dedupKey] sidik notifikasi agar notifikasi yang diperbarui tidak tercatat dua kali.
 *
 * PERINGATAN: kolom tabel ini bagian dari schema Room versi 3. Menambah/
 * mengubah kolom WAJIB disertai migrasi baru di Migrations.kt.
 */
@Entity(
    tableName = "finance_tx",
    indices = [Index("occurredAt"), Index("dedupKey")]
)
data class FinanceTx(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String = TxType.EXPENSE.name,
    val amount: Long,
    val category: String = "",
    val wallet: String = "",
    val toWallet: String = "",
    val note: String = "",
    val occurredAt: Long = System.currentTimeMillis(),
    val source: String = SOURCE_MANUAL,
    val pending: Boolean = false,
    val rawText: String = "",
    val dedupKey: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val txType: TxType get() = TxType.fromName(type)
    val isAuto: Boolean get() = source == SOURCE_AUTO
    val isRecurring: Boolean get() = source == SOURCE_RECURRING

    companion object {
        const val SOURCE_MANUAL = "MANUAL"
        const val SOURCE_AUTO = "AUTO"
        /** v1.6: dicatat dari transaksi rutin. */
        const val SOURCE_RECURRING = "RECURRING"
    }
}

/** Daftar bawaan kategori & dompet. Pengguna tetap bisa mengetik nama sendiri. */
object FinanceCatalog {
    val expenseCategories = listOf(
        "Makan & minum", "Transportasi", "Belanja", "Tagihan", "Pulsa & data",
        "Hiburan", "Kesehatan", "Pendidikan", "Rumah", "Kirim uang", "Lainnya"
    )
    val incomeCategories = listOf(
        "Gaji", "Bonus", "Terima uang", "Penjualan", "Cashback", "Refund", "Saldo awal", "Lainnya"
    )
    val transferCategories = listOf("Top up", "Pindah dana", "Tarik tunai")

    val wallets = listOf("Tunai", "Bank", "GoPay", "OVO", "DANA", "ShopeePay", "LinkAja")

    fun categoriesFor(type: TxType): List<String> = when (type) {
        TxType.EXPENSE -> expenseCategories
        TxType.INCOME -> incomeCategories
        TxType.TRANSFER -> transferCategories
    }

    fun defaultCategory(type: TxType): String = when (type) {
        TxType.EXPENSE -> "Lainnya"
        TxType.INCOME -> "Lainnya"
        TxType.TRANSFER -> "Top up"
    }
}
