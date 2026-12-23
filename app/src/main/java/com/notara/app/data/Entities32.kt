package com.notara.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/*
 * v3.2: nilai per mapel dan rencana ujian (schema Room versi 13, lihat Migrations.MIGRATION_12_13). Hanya tabel baru.
 * PERINGATAN: urutan & tipe kolom di sini harus sama dengan SQL migrasinya.
 */

/** Satu nilai. Disimpan apa adanya (mis. 45 dari 50); persennya dihitung [GradeMath]. */
@Entity(
    tableName = "grades",
    foreignKeys = [
        ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Exam::class, parentColumns = ["id"], childColumns = ["examId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("subjectId"), Index("examId")]
)
data class Grade(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val title: String = "",
    /** [GradeKind.key]. */
    val kind: String = GradeKind.TASK.key,
    val score: Double,
    val maxScore: Double = 100.0,
    val at: Long,
    /** Ujian yang menghasilkan nilai ini. */
    val examId: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

/** Target dan cara menghitung satu mapel. */
@Entity(
    tableName = "grade_plans",
    foreignKeys = [ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.CASCADE)]
)
data class GradePlan(
    @PrimaryKey val subjectId: Long,
    val target: Double = DEFAULT_TARGET,
    /** Bobot per jenis ([GradeMath.encode]); kosong = semua nilai dihitung sama. */
    val weights: String = "",
    /** Berapa penilaian yang masih akan datang per jenis; kosong = perkiraan Notara. */
    val upcoming: String = "",
    val updatedAt: Long = 0
) {
    companion object {
        const val DEFAULT_TARGET = 80.0
        /** Isi [upcoming] bila pengguna bilang tidak ada penilaian lagi. */
        const val NONE_LEFT = "-"
    }
}

/** Satu ujian. Materinya adalah tugas biasa ([ExamTopic]), jadi ikut Tugas, Hari ini, dan pengingatnya. */
@Entity(
    tableName = "exams",
    foreignKeys = [
        ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Event::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("subjectId"), Index("eventId")]
)
data class Exam(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long? = null,
    val title: String,
    val at: Long,
    /** Hari yang dipakai belajar: bit 0 = Senin ... bit 6 = Minggu. */
    val days: Int = ALL_DAYS,
    /** Ingatkan materi tiap hari belajarnya. */
    val remind: Boolean = true,
    /** Acara ujian ini di Jadwal. */
    val eventId: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    companion object { const val ALL_DAYS = 127 }
}

/** Tugas [taskId] adalah materi ujian [examId]. */
@Entity(
    tableName = "exam_topics",
    foreignKeys = [
        ForeignKey(entity = SchoolTask::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Exam::class, parentColumns = ["id"], childColumns = ["examId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("examId")]
)
data class ExamTopic(
    @PrimaryKey val taskId: Long,
    val examId: Long,
    val position: Int,
    /** Hari mengulang semua materi, dibuat Notara. */
    val review: Boolean = false
)

@Dao
interface SchoolDao {
    @Query("SELECT * FROM grades ORDER BY at DESC, id DESC")
    fun observeGrades(): Flow<List<Grade>>

    @Query("SELECT * FROM grades ORDER BY id")
    suspend fun grades(): List<Grade>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addGrade(grade: Grade): Long

    @Query("DELETE FROM grades WHERE id = :id")
    suspend fun deleteGrade(id: Long)

    @Query("DELETE FROM grades")
    suspend fun deleteGrades()

    @Query("SELECT * FROM grade_plans")
    fun observePlans(): Flow<List<GradePlan>>

    @Query("SELECT * FROM grade_plans ORDER BY subjectId")
    suspend fun plans(): List<GradePlan>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlan(plan: GradePlan)

    @Query("DELETE FROM grade_plans")
    suspend fun deletePlans()

    @Query("SELECT * FROM exams ORDER BY at, id")
    fun observeExams(): Flow<List<Exam>>

    @Query("SELECT * FROM exams ORDER BY id")
    suspend fun exams(): List<Exam>

    @Query("SELECT * FROM exams WHERE id = :id")
    suspend fun exam(id: Long): Exam?

    @Query("SELECT * FROM exams WHERE eventId = :eventId LIMIT 1")
    suspend fun examByEvent(eventId: Long): Exam?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addExam(exam: Exam): Long

    @Update
    suspend fun updateExam(exam: Exam)

    @Query("DELETE FROM exams WHERE id = :id")
    suspend fun deleteExam(id: Long)

    @Query("DELETE FROM exams")
    suspend fun deleteExams()

    @Query("SELECT * FROM exam_topics ORDER BY examId, position, taskId")
    fun observeTopics(): Flow<List<ExamTopic>>

    @Query("SELECT * FROM exam_topics ORDER BY examId, position, taskId")
    suspend fun topics(): List<ExamTopic>

    @Query("SELECT * FROM exam_topics WHERE examId = :examId ORDER BY position, taskId")
    suspend fun topicsOf(examId: Long): List<ExamTopic>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTopic(topic: ExamTopic)

    @Query("DELETE FROM exam_topics")
    suspend fun deleteTopics()
}
