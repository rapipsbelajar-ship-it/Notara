package com.notara.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** v2.0: jurnal harian & mood. */
@Dao
interface JournalDao {
    @Query("SELECT * FROM journal_entries ORDER BY dayKey DESC")
    fun observeAll(): Flow<List<JournalEntry>>

    @Query("SELECT * FROM journal_entries")
    suspend fun getAll(): List<JournalEntry>

    @Query("SELECT * FROM journal_entries WHERE dayKey = :dayKey LIMIT 1")
    suspend fun getByDay(dayKey: Int): JournalEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: JournalEntry): Long

    @Update
    suspend fun update(entry: JournalEntry)

    @Delete
    suspend fun delete(entry: JournalEntry)

    @Query("DELETE FROM journal_entries")
    suspend fun deleteAll()
}

/** v2.0: kebiasaan harian. */
@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY archived ASC, sortOrder ASC, createdAt ASC")
    fun observeHabits(): Flow<List<Habit>>

    @Query("SELECT * FROM habit_checks ORDER BY dayKey DESC")
    fun observeChecks(): Flow<List<HabitCheck>>

    @Query("SELECT * FROM habits")
    suspend fun getHabits(): List<Habit>

    @Query("SELECT * FROM habit_checks")
    suspend fun getChecks(): List<HabitCheck>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getHabit(id: Long): Habit?

    @Query("SELECT * FROM habits WHERE reminderId = :reminderId LIMIT 1")
    suspend fun getHabitByReminder(reminderId: Long): Habit?

    @Query("SELECT COUNT(*) FROM habit_checks WHERE habitId = :habitId AND dayKey = :dayKey")
    suspend fun isChecked(habitId: Long, dayKey: Int): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: Habit): Long

    @Update
    suspend fun updateHabit(habit: Habit)

    @Delete
    suspend fun deleteHabit(habit: Habit)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCheck(check: HabitCheck): Long

    @Query("DELETE FROM habit_checks WHERE habitId = :habitId AND dayKey = :dayKey")
    suspend fun deleteCheck(habitId: Long, dayKey: Int)

    @Query("DELETE FROM habit_checks")
    suspend fun deleteAllChecks()

    @Query("DELETE FROM habits")
    suspend fun deleteAllHabits()
}

/** v2.0: catatan rahasia (isinya terenkripsi PIN rahasia). */
@Dao
interface SecretDao {
    @Query("SELECT * FROM secret_notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SecretNote>>

    /** v2.8: buang isi sampah brankas yang lebih lama dari [before]. */
    @Query("DELETE FROM secret_notes WHERE deletedAt > 0 AND deletedAt < :before")
    suspend fun purgeTrash(before: Long)

    /** Semua baris, TERMASUK sampah brankas (ganti PIN & backup harus membawanya juga). */
    @Query("SELECT * FROM secret_notes")
    suspend fun getAll(): List<SecretNote>

    @Query("SELECT COUNT(*) FROM secret_notes")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: SecretNote): Long

    @Update
    suspend fun update(note: SecretNote)

    @Delete
    suspend fun delete(note: SecretNote)

    @Query("DELETE FROM secret_notes")
    suspend fun deleteAll()
}

/** v2.0: rekaman suara catatan. */
@Dao
interface VoiceDao {
    @Query("SELECT * FROM voice_notes ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<VoiceNote>>

    @Query("SELECT * FROM voice_notes")
    suspend fun getAll(): List<VoiceNote>

    @Query("SELECT * FROM voice_notes WHERE noteId = :noteId")
    suspend fun getForNote(noteId: Long): List<VoiceNote>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(voice: VoiceNote): Long

    @Delete
    suspend fun delete(voice: VoiceNote)

    @Query("DELETE FROM voice_notes")
    suspend fun deleteAll()
}
