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
    /** Semua catatan: yang di-pin dulu, lalu yang terbaru diubah. */
    @Query("SELECT * FROM notes ORDER BY pinned DESC, updatedAt DESC")
    fun observeAll(): Flow<List<Note>>

    /**
     * Pencarian full-text sederhana: cocokkan kata kunci ke judul, isi,
     * kategori, folder, dan tag (LIKE, tidak peka huruf besar/kecil).
     */
    @Query(
        """
        SELECT * FROM notes
        WHERE title LIKE '%' || :query || '%'
           OR content LIKE '%' || :query || '%'
           OR category LIKE '%' || :query || '%'
           OR folder LIKE '%' || :query || '%'
           OR tags LIKE '%' || :query || '%'
        ORDER BY pinned DESC, updatedAt DESC
        """
    )
    fun search(query: String): Flow<List<Note>>

    @Query("SELECT * FROM notes")
    suspend fun getAll(): List<Note>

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
