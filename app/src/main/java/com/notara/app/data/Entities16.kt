package com.notara.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * v1.6: tabel baru di schema Room versi 4 (lihat Migrations.MIGRATION_3_4).
 * PERINGATAN: urutan & tipe kolom di sini harus sama dengan SQL migrasinya.
 */

/**
 * Anggaran bulanan untuk satu kategori pengeluaran.
 * [monthlyLimit] batas rupiah per bulan kalender.
 */
@Entity(
    tableName = "budgets",
    indices = [Index(value = ["category"], unique = true)]
)
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val monthlyLimit: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Transaksi rutin (tagihan, langganan, gaji).
 * - [anchorAt] jatuh tempo pertama; kemunculan berikutnya dihitung dari sini
 *   (agar tagihan tanggal 31 tidak bergeser jadi tanggal 28 selamanya).
 * - [nextDueAt] jatuh tempo berikutnya yang belum dicatat.
 * - [remindDaysBefore] pengingat N hari sebelumnya (jam 09.00); -1 = tanpa pengingat.
 * - [remindedForDue] jatuh tempo yang pengingatnya sudah dikirim.
 * - [dueNotifiedFor] jatuh tempo yang notifikasi "hari ini" sudah dikirim.
 * - [autoLog] true = dicatat otomatis saat jatuh tempo; false = hanya diingatkan
 *   dan dicatat saat pengguna mengetuk "Catat".
 */
@Entity(
    tableName = "recurring_tx",
    indices = [Index("nextDueAt")]
)
data class RecurringTx(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String = TxType.EXPENSE.name,
    val amount: Long,
    val category: String = "",
    val wallet: String = "",
    val toWallet: String = "",
    val repeat: String = RepeatType.MONTHLY.name,
    val anchorAt: Long,
    val nextDueAt: Long,
    val remindDaysBefore: Int = 1,
    val remindedForDue: Long = 0,
    val dueNotifiedFor: Long = 0,
    val autoLog: Boolean = false,
    val enabled: Boolean = true,
    val lastLoggedAt: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val txType: TxType get() = TxType.fromName(type)
    val repeatType: RepeatType get() = RepeatType.fromName(repeat)

    /** Isi transaksi yang dicatat untuk satu jatuh tempo. */
    fun toTransaction(occurredAt: Long): FinanceTx = FinanceTx(
        type = txType.name,
        amount = amount,
        category = category,
        wallet = wallet,
        toWallet = if (txType == TxType.TRANSFER) toWallet else "",
        note = name,
        occurredAt = occurredAt,
        source = FinanceTx.SOURCE_RECURRING
    )

    companion object {
        const val NO_REMINDER = -1
    }
}

/**
 * Foto yang dilampirkan ke catatan. Isi fotonya tidak disimpan di database:
 * [fileName] menunjuk file terenkripsi di penyimpanan internal aplikasi
 * (lihat AttachmentStore). Baris ikut terhapus bila catatannya dihapus.
 */
@Entity(
    tableName = "note_attachments",
    foreignKeys = [
        ForeignKey(
            entity = Note::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("noteId")]
)
data class NoteAttachment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val fileName: String,
    val mimeType: String = "image/jpeg",
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
)
