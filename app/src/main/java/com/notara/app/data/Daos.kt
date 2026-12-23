package com.notara.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Akses data catatan. Semua query lokal (SQLite), tanpa jaringan. */
@Dao
interface NoteDao {
    /** Semua catatan aktif: yang di-pin dulu, lalu yang terbaru diubah. */
    @Query("SELECT * FROM notes WHERE deletedAt = 0 ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<Note>>

    /**
     * Pencarian full-text sederhana: cocokkan kata kunci ke judul, isi,
     * kategori, folder, dan tag (LIKE, tidak peka huruf besar/kecil).
     */
    @Query(
        """
        SELECT * FROM notes
        WHERE deletedAt = 0 AND (title LIKE '%' || :query || '%'
           OR content LIKE '%' || :query || '%'
           OR category LIKE '%' || :query || '%'
           OR folder LIKE '%' || :query || '%'
           OR tags LIKE '%' || :query || '%')
        ORDER BY pinned DESC, updatedAt DESC
        """
    )
    fun search(query: String): Flow<List<Note>>

    /** Semua baris, TERMASUK yang di Tempat sampah (deletedAt > 0). */
    @Query("SELECT * FROM notes")
    suspend fun getAll(): List<Note>

    // v2.9: untuk backup, isi catatan dibaca satu per satu supaya tidak menumpuk di memori.
    @Query("SELECT id FROM notes WHERE (deletedAt > 0) = :trashed ORDER BY id")
    fun idsBlocking(trashed: Boolean): List<Long>

    @Query("SELECT * FROM notes WHERE id = :id")
    fun getBlocking(id: Long): Note?

    @Query("SELECT COALESCE(SUM(LENGTH(title) + LENGTH(content)), 0) FROM notes")
    suspend fun textSize(): Long

    /** v2.8: isi Tempat sampah, yang terakhir dihapus di atas. */
    @Query("SELECT * FROM notes WHERE deletedAt > 0 ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt > 0 AND deletedAt < :before")
    suspend fun trashedBefore(before: Long): List<Note>

    @Query("UPDATE notes SET folder = :folder WHERE id = :id")
    suspend fun setFolder(id: Long, folder: String)
    @Query("UPDATE notes SET deletedAt = :at WHERE id = :id")
    suspend fun setDeleted(id: Long, at: Long)

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: Long): Note?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: Note): Long

    @Update
    suspend fun update(note: Note)

    @Delete
    suspend fun delete(note: Note)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

/** Akses data pengingat. */
@Dao
interface ReminderDao {
    /** Semua pengingat, yang paling dekat waktunya di atas. */
    @Query("SELECT * FROM reminders ORDER BY enabled DESC, triggerAt ASC")
    fun observeAll(): Flow<List<Reminder>>

    @Query("SELECT * FROM reminders")
    suspend fun getAll(): List<Reminder>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getById(id: Long): Reminder?

    /** Pengingat aktif yang masih akan datang (untuk penjadwalan ulang). */
    @Query("SELECT * FROM reminders WHERE enabled = 1")
    suspend fun getEnabled(): List<Reminder>

    /** Pengingat aktif pada rentang waktu tertentu (untuk widget hari ini). */
    @Query(
        "SELECT * FROM reminders WHERE enabled = 1 AND triggerAt BETWEEN :start AND :end " +
            "ORDER BY triggerAt ASC"
    )
    fun getBetweenBlocking(start: Long, end: Long): List<Reminder>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: Reminder): Long

    @Update
    suspend fun update(reminder: Reminder)

    @Delete
    suspend fun delete(reminder: Reminder)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()
}

/** v1.4: akses data acara kalender. */
@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY startAt ASC")
    fun observeAll(): Flow<List<Event>>

    @Query("SELECT * FROM events")
    suspend fun getAll(): List<Event>

    /** Untuk widget (dipanggil dari thread latar). */
    @Query("SELECT * FROM events")
    fun getAllBlocking(): List<Event>

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun getById(id: Long): Event?

    @Query("SELECT * FROM events WHERE reminderId = :reminderId LIMIT 1")
    suspend fun getByReminderId(reminderId: Long): Event?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: Event): Long

    @Update
    suspend fun update(event: Event)

    @Delete
    suspend fun delete(event: Event)

    @Query("DELETE FROM events")
    suspend fun deleteAll()
}

/** v1.5: akses data catatan keuangan. */
@Dao
interface FinanceDao {
    /** Semua transaksi, terbaru dulu. */
    @Query("SELECT * FROM finance_tx ORDER BY occurredAt DESC, id DESC")
    fun observeAll(): Flow<List<FinanceTx>>

    @Query("SELECT * FROM finance_tx")
    suspend fun getAll(): List<FinanceTx>

    /** v1.9: transaksi yang sudah dicek (untuk widget saldo). */
    @Query("SELECT * FROM finance_tx WHERE pending = 0")
    suspend fun getConfirmed(): List<FinanceTx>

    @Query("SELECT * FROM finance_tx WHERE id = :id")
    suspend fun getById(id: Long): FinanceTx?

    /** Cek catatan ganda dari notifikasi yang sama dalam rentang waktu dekat. */
    @Query("SELECT COUNT(*) FROM finance_tx WHERE dedupKey = :key AND occurredAt >= :since")
    suspend fun countByKeySince(key: String, since: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tx: FinanceTx): Long

    @Update
    suspend fun update(tx: FinanceTx)

    @Delete
    suspend fun delete(tx: FinanceTx)

    @Query("DELETE FROM finance_tx")
    suspend fun deleteAll()
}

/** v1.6: anggaran per kategori. */
@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY category COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<Budget>>

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<Budget>

    /** REPLACE: kategori yang sama (indeks unik) menimpa anggaran lamanya. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: Budget): Long

    @Delete
    suspend fun delete(budget: Budget)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

/** v1.6: transaksi rutin. */
@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring_tx ORDER BY enabled DESC, nextDueAt ASC")
    fun observeAll(): Flow<List<RecurringTx>>

    @Query("SELECT * FROM recurring_tx")
    suspend fun getAll(): List<RecurringTx>

    @Query("SELECT * FROM recurring_tx WHERE enabled = 1")
    suspend fun getEnabled(): List<RecurringTx>

    @Query("SELECT * FROM recurring_tx WHERE id = :id")
    suspend fun getById(id: Long): RecurringTx?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: RecurringTx): Long

    @Update
    suspend fun update(item: RecurringTx)

    @Delete
    suspend fun delete(item: RecurringTx)

    @Query("DELETE FROM recurring_tx")
    suspend fun deleteAll()
}

/** v1.6: lampiran foto catatan (isi foto ada di file terenkripsi, bukan di database). */
@Dao
interface AttachmentDao {
    @Query("SELECT * FROM note_attachments ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<NoteAttachment>>

    @Query("SELECT * FROM note_attachments")
    suspend fun getAll(): List<NoteAttachment>

    @Query("SELECT * FROM note_attachments WHERE noteId = :noteId ORDER BY createdAt ASC, id ASC")
    suspend fun getForNote(noteId: Long): List<NoteAttachment>

    @Query("SELECT COUNT(*) FROM note_attachments WHERE noteId = :noteId")
    suspend fun countForNote(noteId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(item: NoteAttachment): Long

    @Delete
    suspend fun delete(item: NoteAttachment)

    @Query("DELETE FROM note_attachments")
    suspend fun deleteAll()
}

/** v1.9: target tabungan dan setorannya. */
@Dao
interface SavingsDao {
    @Query("SELECT * FROM savings_goals ORDER BY archived ASC, createdAt ASC, id ASC")
    fun observeGoals(): Flow<List<SavingsGoal>>

    @Query("SELECT * FROM savings_deposits ORDER BY occurredAt DESC, id DESC")
    fun observeDeposits(): Flow<List<SavingsDeposit>>

    @Query("SELECT * FROM savings_goals")
    suspend fun getGoals(): List<SavingsGoal>

    @Query("SELECT * FROM savings_deposits")
    suspend fun getDeposits(): List<SavingsDeposit>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getGoal(id: Long): SavingsGoal?

    @Query("SELECT * FROM savings_goals WHERE reminderId = :reminderId LIMIT 1")
    suspend fun getGoalByReminder(reminderId: Long): SavingsGoal?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM savings_deposits WHERE goalId = :goalId")
    suspend fun savedFor(goalId: Long): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: SavingsGoal): Long

    @Update
    suspend fun updateGoal(goal: SavingsGoal)

    @Delete
    suspend fun deleteGoal(goal: SavingsGoal)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeposit(deposit: SavingsDeposit): Long

    @Delete
    suspend fun deleteDeposit(deposit: SavingsDeposit)

    @Query("DELETE FROM savings_deposits WHERE goalId = :goalId")
    suspend fun deleteDepositsFor(goalId: Long)

    @Query("DELETE FROM savings_deposits")
    suspend fun deleteAllDeposits()

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAllGoals()
}

/** v1.9: utang piutang dan pembayarannya. */
@Dao
interface DebtDao {
    @Query("SELECT * FROM debts ORDER BY settledAt > 0 ASC, CASE WHEN dueAt = 0 THEN 1 ELSE 0 END ASC, dueAt ASC, createdAt DESC")
    fun observeDebts(): Flow<List<Debt>>

    @Query("SELECT * FROM debt_payments ORDER BY paidAt DESC, id DESC")
    fun observePayments(): Flow<List<DebtPayment>>

    @Query("SELECT * FROM debts")
    suspend fun getDebts(): List<Debt>

    @Query("SELECT * FROM debt_payments")
    suspend fun getPayments(): List<DebtPayment>

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getDebt(id: Long): Debt?

    @Query("SELECT * FROM debts WHERE reminderId = :reminderId LIMIT 1")
    suspend fun getDebtByReminder(reminderId: Long): Debt?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM debt_payments WHERE debtId = :debtId")
    suspend fun paidFor(debtId: Long): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDebt(debt: Debt): Long

    @Update
    suspend fun updateDebt(debt: Debt)

    @Delete
    suspend fun deleteDebt(debt: Debt)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: DebtPayment): Long

    @Delete
    suspend fun deletePayment(payment: DebtPayment)

    @Query("DELETE FROM debt_payments WHERE debtId = :debtId")
    suspend fun deletePaymentsFor(debtId: Long)

    @Query("DELETE FROM debt_payments")
    suspend fun deleteAllPayments()

    @Query("DELETE FROM debts")
    suspend fun deleteAllDebts()
}
