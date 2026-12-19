package com.notara.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** v2.1: mata pelajaran, jadwal, tugas. */
@Dao
interface StudyDao {
    @Query("SELECT * FROM subjects ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeSubjects(): Flow<List<Subject>>

    @Query("SELECT * FROM class_slots ORDER BY dayOfWeek ASC, startMinute ASC")
    fun observeSlots(): Flow<List<ClassSlot>>

    @Query("SELECT * FROM school_tasks ORDER BY done ASC, CASE WHEN dueAt = 0 THEN 1 ELSE 0 END, dueAt ASC, createdAt DESC")
    fun observeTasks(): Flow<List<SchoolTask>>

    @Query("SELECT * FROM subjects")
    suspend fun getSubjects(): List<Subject>

    @Query("SELECT * FROM class_slots")
    suspend fun getSlots(): List<ClassSlot>

    @Query("SELECT * FROM school_tasks")
    suspend fun getTasks(): List<SchoolTask>

    @Query("SELECT * FROM school_tasks WHERE id = :id")
    suspend fun getTask(id: Long): SchoolTask?

    @Query("SELECT * FROM school_tasks WHERE reminderId = :reminderId LIMIT 1")
    suspend fun getTaskByReminder(reminderId: Long): SchoolTask?

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM subjects")
    suspend fun maxSubjectOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubject(subject: Subject): Long

    @Update
    suspend fun updateSubject(subject: Subject)

    @Delete
    suspend fun deleteSubject(subject: Subject)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSlot(slot: ClassSlot): Long

    @Update
    suspend fun updateSlot(slot: ClassSlot)

    @Delete
    suspend fun deleteSlot(slot: ClassSlot)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: SchoolTask): Long

    @Update
    suspend fun updateTask(task: SchoolTask)

    @Delete
    suspend fun deleteTask(task: SchoolTask)

    @Query("DELETE FROM school_tasks")
    suspend fun deleteAllTasks()

    @Query("DELETE FROM class_slots")
    suspend fun deleteAllSlots()

    @Query("DELETE FROM subjects")
    suspend fun deleteAllSubjects()
}

/** v2.1: riwayat timer fokus. */
@Dao
interface FocusDao {
    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<FocusSession>>

    @Query("SELECT * FROM focus_sessions")
    suspend fun getAll(): List<FocusSession>

    @Query("SELECT * FROM focus_sessions WHERE id = :id")
    suspend fun get(id: Long): FocusSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: FocusSession): Long

    @Update
    suspend fun update(session: FocusSession)

    @Delete
    suspend fun delete(session: FocusSession)

    @Query("DELETE FROM focus_sessions")
    suspend fun deleteAll()
}

/** v2.1: hari bersih & teks Diri. */
@Dao
interface CleanDao {
    @Query("SELECT * FROM clean_events ORDER BY at ASC")
    fun observeEvents(): Flow<List<CleanEvent>>

    @Query("SELECT * FROM clean_events")
    suspend fun getEvents(): List<CleanEvent>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: CleanEvent): Long

    @Delete
    suspend fun deleteEvent(event: CleanEvent)

    @Query("DELETE FROM clean_events")
    suspend fun deleteAllEvents()

    @Query("SELECT * FROM self_texts WHERE `key` = :key LIMIT 1")
    fun observeText(key: String): Flow<SelfText?>

    @Query("SELECT * FROM self_texts")
    suspend fun getTexts(): List<SelfText>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertText(text: SelfText)

    @Query("DELETE FROM self_texts")
    suspend fun deleteAllTexts()
}
