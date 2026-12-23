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
 * v3.1: jurnal banyak halaman (schema Room versi 12, lihat Migrations.MIGRATION_11_12). Semuanya tabel baru;
 * isi tabel journal_entries (satu baris per hari, 2.0 sampai 3.0) dipindah ke sini oleh JournalMove.
 * PERINGATAN: urutan & tipe kolom di sini harus sama dengan SQL migrasinya.
 */

/** Satu curhatan. Sehari boleh berkali-kali. */
@Entity(tableName = "journal_pages", indices = [Index("dayKey"), Index("deletedAt")])
data class JournalPage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Hari menurut penulisnya (yyyymmdd). Tidak berubah walau HP pindah zona waktu. */
    val dayKey: Int,
    val at: Long,
    /** Selisih zona waktu saat ditulis (menit), supaya jamnya tetap seperti waktu itu. */
    val offsetMin: Int,
    val title: String = "",
    /** Markdown, sama seperti isi catatan. */
    val text: String = "",
    /** Huruf dan kertas ([NoteFormat.encode]). */
    val format: String = "",
    /** 1..5, 0 = tidak dipilih. */
    val mood: Int = 0,
    /** Kunci dari [Feelings], dipisah koma. */
    val emotions: String = "",
    /** Kunci dari [Causes], dipisah koma. */
    val causes: String = "",
    /** Pesan singkat untuk diri sendiri di akhir tulisan. */
    val selfNote: String = "",
    /** Kunci [Guide] yang dipakai, kosong = curhat bebas. */
    val template: String = "",
    val favorite: Boolean = false,
    /** Isinya baru tampil setelah PIN atau biometrik. */
    val locked: Boolean = false,
    /** Boleh muncul lagi sebagai kenangan. */
    val recall: Boolean = true,
    /** 0 = aktif. */
    val deletedAt: Long = 0,
    val createdAt: Long,
    val updatedAt: Long
) {
    val hasWords: Boolean get() = title.isNotBlank() || text.isNotBlank() || selfNote.isNotBlank()
}

/** Suasana hati yang dicatat tanpa menulis. Tiap perubahan dalam sehari jadi barisnya sendiri. */
@Entity(tableName = "mood_logs", indices = [Index("dayKey")])
data class MoodLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayKey: Int,
    val at: Long,
    val offsetMin: Int,
    val mood: Int,
    val emotions: String = ""
)

/** Foto atau rekaman suara di satu curhatan. File-nya terenkripsi, di tempat yang sama dengan milik catatan. */
@Entity(
    tableName = "journal_media",
    foreignKeys = [ForeignKey(entity = JournalPage::class, parentColumns = ["id"], childColumns = ["pageId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("pageId")]
)
data class JournalMedia(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageId: Long,
    /** true = rekaman suara, false = foto. */
    val voice: Boolean,
    val fileName: String,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/** Surat untuk diri sendiri. Tertutup sampai [openDay]. */
@Entity(tableName = "future_letters")
data class FutureLetter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val text: String,
    /** Hari surat boleh dibuka (yyyymmdd), menurut zona waktu HP saat hari itu tiba. */
    val openDay: Int,
    /** 0 = belum dibuka. */
    val openedAt: Long = 0,
    val reminderId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface DiaryDao {
    @Query("SELECT * FROM journal_pages WHERE deletedAt = 0 ORDER BY dayKey DESC, at DESC, id DESC")
    fun observePages(): Flow<List<JournalPage>>

    @Query("SELECT * FROM journal_pages WHERE deletedAt > 0 ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<JournalPage>>

    @Query("SELECT * FROM journal_pages ORDER BY id")
    suspend fun pages(): List<JournalPage>

    @Query("SELECT * FROM journal_pages WHERE id = :id")
    suspend fun page(id: Long): JournalPage?

    /** Curhatan yang lahir tepat di [createdAt]: mengenali halaman yang sama setelah aplikasi ditutup sistem. */
    @Query("SELECT id FROM journal_pages WHERE createdAt = :createdAt LIMIT 1")
    suspend fun bornAt(createdAt: Long): Long?

    @Query("SELECT * FROM journal_pages WHERE dayKey = :dayKey AND deletedAt = 0 ORDER BY at, id")
    suspend fun pagesOn(dayKey: Int): List<JournalPage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addPage(page: JournalPage): Long

    @Update
    suspend fun updatePage(page: JournalPage)

    @Query("UPDATE journal_pages SET deletedAt = :at WHERE id = :id")
    suspend fun setPageDeleted(id: Long, at: Long)

    @Query("DELETE FROM journal_pages WHERE id = :id")
    suspend fun deletePage(id: Long)

    @Query("SELECT id FROM journal_pages WHERE deletedAt > 0 AND deletedAt < :before")
    suspend fun trashedBefore(before: Long): List<Long>

    @Query("DELETE FROM journal_pages")
    suspend fun deletePages()

    @Query("SELECT * FROM mood_logs ORDER BY at DESC, id DESC")
    fun observeLogs(): Flow<List<MoodLog>>

    @Query("SELECT * FROM mood_logs ORDER BY id")
    suspend fun logs(): List<MoodLog>

    @Query("SELECT * FROM mood_logs WHERE dayKey = :dayKey ORDER BY at, id")
    suspend fun logsOn(dayKey: Int): List<MoodLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addLog(log: MoodLog): Long

    @Query("DELETE FROM mood_logs WHERE id = :id")
    suspend fun deleteLog(id: Long)

    @Query("DELETE FROM mood_logs")
    suspend fun deleteLogs()

    @Query("SELECT * FROM journal_media ORDER BY createdAt, id")
    fun observeMedia(): Flow<List<JournalMedia>>

    @Query("SELECT * FROM journal_media ORDER BY id")
    suspend fun media(): List<JournalMedia>

    @Query("SELECT * FROM journal_media WHERE pageId = :pageId ORDER BY createdAt, id")
    suspend fun mediaOf(pageId: Long): List<JournalMedia>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMedia(media: JournalMedia): Long

    @Query("DELETE FROM journal_media WHERE id = :id")
    suspend fun deleteMedia(id: Long)

    @Query("DELETE FROM journal_media")
    suspend fun deleteAllMedia()

    @Query("SELECT * FROM future_letters ORDER BY openDay, id")
    fun observeLetters(): Flow<List<FutureLetter>>

    @Query("SELECT * FROM future_letters ORDER BY id")
    suspend fun letters(): List<FutureLetter>

    @Query("SELECT * FROM future_letters WHERE id = :id")
    suspend fun letter(id: Long): FutureLetter?

    @Query("SELECT * FROM future_letters WHERE reminderId = :reminderId LIMIT 1")
    suspend fun letterByReminder(reminderId: Long): FutureLetter?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addLetter(letter: FutureLetter): Long

    @Query("DELETE FROM future_letters WHERE id = :id")
    suspend fun deleteLetter(id: Long)

    @Query("DELETE FROM future_letters")
    suspend fun deleteLetters()
}
