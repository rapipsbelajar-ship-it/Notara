package com.notara.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * v2.1: tabel baru di schema Room versi 7 (lihat Migrations.MIGRATION_6_7).
 * PERINGATAN: urutan & tipe kolom di sini harus sama dengan SQL migrasinya.
 */

/** Mata pelajaran (dipakai jadwal, tugas, dan timer fokus). */
@Entity(tableName = "subjects")
data class Subject(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorIndex: Int = 0,
    val teacher: String = "",
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Satu jam pelajaran di jadwal mingguan.
 * - [dayOfWeek] 1 = Senin ... 7 = Minggu.
 * - [startMinute]/[endMinute] menit sejak 00.00.
 */
@Entity(
    tableName = "class_slots",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subjectId"), Index("dayOfWeek")]
)
data class ClassSlot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val dayOfWeek: Int,
    val startMinute: Int,
    val endMinute: Int,
    val room: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Tugas sekolah/kuliah.
 * - [dueAt] tenggat (epoch millis); 0 = tanpa tenggat.
 * - [remindBefore] pengingat N menit sebelum tenggat; -1 = tanpa pengingat.
 * - [reminderId] baris [Reminder] untuk pengingatnya (dikelola otomatis).
 */
@Entity(
    tableName = "school_tasks",
    foreignKeys = [
        ForeignKey(
            entity = Subject::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = Reminder::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("subjectId"), Index("reminderId"), Index("dueAt")]
)
data class SchoolTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long? = null,
    val title: String,
    val notes: String = "",
    val dueAt: Long = 0,
    val remindBefore: Int = NO_REMINDER,
    val reminderId: Long? = null,
    val done: Boolean = false,
    val doneAt: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val hasDue: Boolean get() = dueAt > 0
    val hasReminder: Boolean get() = hasDue && remindBefore >= 0

    companion object {
        const val NO_REMINDER = -1
    }
}

/**
 * Satu sesi timer fokus.
 * - [endedBy] "TIME" (selesai sendiri), "CALM"/"PIN" (dibuka lebih cepat; "PUSHUP" sampai 3.1), "STOP" (dihentikan), "" (berjalan).
 */
@Entity(tableName = "focus_sessions", indices = [Index("startedAt")])
data class FocusSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long? = null,
    val startedAt: Long,
    val plannedMinutes: Int,
    val endedAt: Long = 0,
    val actualMinutes: Int = 0,
    val completed: Boolean = false,
    val endedBy: String = ""
)

/**
 * Catatan "hari bersih".
 * - [kind] "START" (mulai/hitung dari 0), "RESET" (mulai lagi dari 0), "URGE" (lagi kepengen, ditahan).
 * - [note] cara yang dipilih saat kepengen (mis. "meditasi", "napas", "jalan"; "pushup" sampai 3.1).
 */
@Entity(tableName = "clean_events", indices = [Index("at")])
data class CleanEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    val kind: String,
    val note: String = ""
) {
    companion object {
        const val START = "START"
        const val RESET = "RESET"
        const val URGE = "URGE"
    }
}

/** Teks bebas milik fitur Diri (mis. "alasanku berhenti"), tersimpan di database terenkripsi. */
@Entity(tableName = "self_texts")
data class SelfText(
    @PrimaryKey val key: String,
    val text: String,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val CLEAN_REASONS = "clean_reasons"
    }
}
