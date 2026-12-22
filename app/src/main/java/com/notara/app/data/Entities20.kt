package com.notara.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * v2.0: tabel baru di schema Room versi 6 (lihat Migrations.MIGRATION_5_6).
 * PERINGATAN: urutan & tipe kolom di sini harus sama dengan SQL migrasinya.
 * Hari disimpan sebagai kunci yyyymmdd ([CalendarMath.dayKey]) supaya tidak
 * bergeser bila zona waktu HP berubah.
 */

/**
 * Satu entri jurnal harian (paling banyak satu per hari).
 * - [mood] 0 = belum diisi, 1 (buruk) sampai 5 (senang sekali).
 */
@Entity(
    tableName = "journal_entries",
    indices = [Index(value = ["dayKey"], unique = true)]
)
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayKey: Int,
    val mood: Int = 0,
    val text: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Satu kebiasaan (mis. "Minum air 8 gelas").
 * - [remindMinutes] jam pengingat harian dalam menit sejak 00.00; -1 = tanpa pengingat.
 * - [reminderId] baris [Reminder] harian yang dipakai pengingatnya (dikelola otomatis).
 */
@Entity(
    tableName = "habits",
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
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val iconIndex: Int = 0,
    val remindMinutes: Int = NO_REMINDER,
    val reminderId: Long? = null,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val hasReminder: Boolean get() = remindMinutes >= 0

    companion object {
        const val NO_REMINDER = -1
    }
}

/** Tanda bahwa [habitId] sudah dikerjakan pada hari [dayKey]. */
@Entity(
    tableName = "habit_checks",
    foreignKeys = [
        ForeignKey(
            entity = Habit::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["habitId", "dayKey"], unique = true)]
)
data class HabitCheck(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val dayKey: Int,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Catatan rahasia. [payload] = judul + isi yang dienkripsi lagi dengan kunci dari
 * PIN rahasia (lihat [SecretCrypto]); tanpa PIN itu isinya tidak bisa dibaca,
 * termasuk di file backup.
 */
@Entity(tableName = "secret_notes")
data class SecretNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val payload: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** v2.8: 0 = aktif; selain itu waktu dipindah ke sampah brankas. Kolom baru di schema versi 10. */
    @androidx.room.ColumnInfo(defaultValue = "0")
    val deletedAt: Long = 0
)

/** Rekaman suara di sebuah catatan. File-nya terenkripsi di files/voice/. */
@Entity(
    tableName = "voice_notes",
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
data class VoiceNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val fileName: String,
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
)
