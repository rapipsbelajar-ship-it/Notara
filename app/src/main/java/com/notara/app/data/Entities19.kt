package com.notara.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * v1.9: tabel baru di schema Room versi 5 (lihat Migrations.MIGRATION_4_5).
 * PERINGATAN: urutan & tipe kolom di sini harus sama dengan SQL migrasinya.
 */

/**
 * Target tabungan (mis. "HP baru Rp4.000.000").
 * - [deadline] target tanggal tercapai; 0 = tanpa batas waktu.
 * - [iconIndex] ikon/warna target (lihat GoalIcons di UI).
 * - [remindAt] waktu pengingat setoran pertama; 0 = tanpa pengingat.
 * - [remindRepeat] pengulangan pengingat setoran (nama [RepeatType]).
 * - [remindAmount] saran nominal setoran yang disebut di pengingat; 0 = dihitung otomatis.
 * - [reminderId] baris [Reminder] yang dipakai untuk pengingat setoran (dikelola otomatis).
 * - [archived] target disimpan di arsip (mis. sudah dibeli).
 */
@Entity(
    tableName = "savings_goals",
    foreignKeys = [
        ForeignKey(
            entity = Reminder::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("reminderId")]
)
data class SavingsGoal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Long,
    val deadline: Long = 0,
    val iconIndex: Int = 0,
    val remindRepeat: String = RepeatType.MONTHLY.name,
    val remindAt: Long = 0,
    val remindAmount: Long = 0,
    val reminderId: Long? = null,
    val archived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val remindRepeatType: RepeatType get() = RepeatType.fromName(remindRepeat)
    val hasReminder: Boolean get() = remindAt > 0L
}

/** Satu setoran (positif) atau pengambilan (negatif) untuk sebuah target tabungan. */
@Entity(
    tableName = "savings_deposits",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoal::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("goalId")]
)
data class SavingsDeposit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val amount: Long,
    val note: String = "",
    val occurredAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

/** Arah utang piutang. */
enum class DebtDirection(val label: String) {
    /** Saya berutang ke orang lain. */
    OWE("Utang saya"),
    /** Orang lain berutang ke saya (piutang). */
    LEND("Piutang");

    companion object {
        fun fromName(name: String): DebtDirection = entries.firstOrNull { it.name == name } ?: OWE
    }
}

/**
 * Catatan utang (saya berutang) atau piutang (orang berutang ke saya).
 * - [amount] pokok utang (rupiah, positif). Sisa = pokok - jumlah pembayaran.
 * - [dueAt] jatuh tempo; 0 = tanpa jatuh tempo.
 * - [remindDaysBefore] pengingat N hari sebelum jatuh tempo (jam 09.00); -1 = tanpa pengingat.
 * - [reminderId] baris [Reminder] untuk pengingat jatuh tempo (dikelola otomatis).
 * - [settledAt] waktu lunas; 0 = belum lunas.
 */
@Entity(
    tableName = "debts",
    foreignKeys = [
        ForeignKey(
            entity = Reminder::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("reminderId")]
)
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: String = DebtDirection.OWE.name,
    val person: String,
    val amount: Long,
    val note: String = "",
    val startedAt: Long = System.currentTimeMillis(),
    val dueAt: Long = 0,
    val remindDaysBefore: Int = 0,
    val reminderId: Long? = null,
    val settledAt: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val directionType: DebtDirection get() = DebtDirection.fromName(direction)
    val isSettled: Boolean get() = settledAt > 0L

    companion object {
        const val NO_REMINDER = -1
    }
}

/** Satu pembayaran / cicilan untuk sebuah [Debt]. */
@Entity(
    tableName = "debt_payments",
    foreignKeys = [
        ForeignKey(
            entity = Debt::class,
            parentColumns = ["id"],
            childColumns = ["debtId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("debtId")]
)
data class DebtPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val debtId: Long,
    val amount: Long,
    val note: String = "",
    val paidAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)
