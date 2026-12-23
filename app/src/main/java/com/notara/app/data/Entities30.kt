package com.notara.app.data

import androidx.room.ColumnInfo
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
 * v3.0: tabel baru di schema Room versi 11 (lihat Migrations.MIGRATION_10_11). Semuanya tabel
 * tersendiri: tidak ada kolom yang ditambahkan ke tabel lama, jadi data 2.9 tidak disentuh sama sekali.
 * PERINGATAN: urutan & tipe kolom di sini harus sama dengan SQL migrasinya.
 */

/** Keterangan tambahan satu catatan. Tanpa baris = semuanya bawaan. */
@Entity(
    tableName = "note_meta",
    foreignKeys = [
        ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("subjectId")]
)
data class NoteMeta(
    @PrimaryKey val noteId: Long,
    /** Huruf, warna, tata letak, dan kertas yang tidak muat di markdown ([NoteFormat.encode]). */
    val format: String = "",
    val favorite: Boolean = false,
    /** Isinya baru tampil setelah kunci Notara dibuka. */
    val locked: Boolean = false,
    val subjectId: Long? = null,
    /** Teks tabel, rumus, dan keterangan gambar, supaya ikut ketemu saat dicari. */
    val searchText: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

/** Isi catatan pada satu saat, untuk dikembalikan bila perlu. */
@Entity(
    tableName = "note_versions",
    foreignKeys = [ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("noteId")]
)
class NoteVersion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    val title: String,
    val content: String,
    val format: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val ink: ByteArray?,
    val createdAt: Long,
    /** "AUTO" (sela waktu menulis), "RESTORE" (isi sebelum versi lama dikembalikan), "SYNC" (sebelum diganti laptop). */
    val reason: String
) {
    fun copy(id: Long = this.id, noteId: Long = this.noteId) = NoteVersion(id, noteId, title, content, format, ink, createdAt, reason)
}

/** Daftar versi tanpa coretannya. */
data class NoteVersionInfo(val id: Long, val noteId: Long, val title: String, val content: String, val createdAt: Long, val reason: String)

/** Template buatan sendiri. */
@Entity(tableName = "note_templates")
class UserTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val content: String,
    val format: String,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val ink: ByteArray?,
    val createdAt: Long = System.currentTimeMillis()
)

/** Catatan yang dihubungkan ke satu tugas sekolah. */
@Entity(
    tableName = "note_links",
    primaryKeys = ["noteId", "taskId"],
    foreignKeys = [
        ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SchoolTask::class, parentColumns = ["id"], childColumns = ["taskId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("taskId")]
)
data class NoteLink(val noteId: Long, val taskId: Long)

/** Teks yang dibaca dari satu foto, atas permintaan pengguna. */
@Entity(
    tableName = "photo_texts",
    foreignKeys = [ForeignKey(entity = NoteAttachment::class, parentColumns = ["id"], childColumns = ["attachmentId"], onDelete = ForeignKey.CASCADE)]
)
data class PhotoText(@PrimaryKey val attachmentId: Long, val text: String, val createdAt: Long = System.currentTimeMillis())

/** Kartu hafalan. [box] 0..5 = kotak Leitner, makin besar makin jarang ditanyakan. */
@Entity(
    tableName = "flashcards",
    foreignKeys = [
        ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("noteId"), Index("subjectId"), Index("dueAt")]
)
data class Flashcard(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long? = null,
    val subjectId: Long? = null,
    val front: String,
    val back: String,
    val box: Int = 0,
    val dueAt: Long = System.currentTimeMillis(),
    val lastAt: Long = 0,
    val reviews: Int = 0,
    val lapses: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/** Dokumen PDF yang disimpan di Notara (terenkripsi di files/documents). */
@Entity(
    tableName = "pdf_docs",
    foreignKeys = [
        ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = Subject::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("noteId"), Index("subjectId")]
)
data class PdfDoc(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val sizeBytes: Long,
    val pages: Int,
    /** Catatan pasangannya di layar belah. */
    val noteId: Long? = null,
    val subjectId: Long? = null,
    val lastPage: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val openedAt: Long = System.currentTimeMillis()
)

/** Coretan di satu halaman PDF; satuannya seperseribu lebar halaman ([InkDoc.encode], gzip). */
@Entity(
    tableName = "pdf_ink",
    primaryKeys = ["docId", "page"],
    foreignKeys = [ForeignKey(entity = PdfDoc::class, parentColumns = ["id"], childColumns = ["docId"], onDelete = ForeignKey.CASCADE)]
)
class PdfInk(
    val docId: Long,
    val page: Int,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val data: ByteArray,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun doc(): InkDoc = InkDoc.decode(NoteInk.unpack(data))
}

/** Profil dan pilihan pribadi: satu baris per hal ([PersonalKeys]). */
@Entity(tableName = "personal")
data class PersonalValue(@PrimaryKey val key: String, val value: String, val updatedAt: Long = System.currentTimeMillis())

/** Satu hal yang diingat Notara tentang kebiasaan memakai aplikasi. */
@Entity(tableName = "memories")
data class Memory(
    @PrimaryKey val key: String,
    /** Nilai yang dikoreksi pengguna; kosong = dihitung dari data. */
    val value: String = "",
    /** "AUTO" atau "USER". */
    val source: String = AUTO,
    val enabled: Boolean = true,
    /** Hanya data sejak saat ini yang dipakai (dihapus = mulai belajar dari awal). */
    val since: Long = 0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val AUTO = "AUTO"
        const val USER = "USER"
    }
}

/** Berapa kali satu hal dilakukan pada satu jam di satu hari. Hanya hitungan, tanpa isi. */
@Entity(tableName = "usage_stats", primaryKeys = ["kind", "dayKey", "hour"])
data class UsageStat(val kind: String, val dayKey: Long, val hour: Int, val count: Int)

/** Huruf TTF/OTF milik pengguna; berkasnya di files/fonts. */
@Entity(tableName = "fonts")
data class UserFont(
    /** Sidik isi berkas. */
    @PrimaryKey val key: String,
    val name: String,
    val fileName: String,
    val sizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface NoteMetaDao {
    @Query("SELECT * FROM note_meta")
    fun observeAll(): Flow<List<NoteMeta>>
    @Query("SELECT * FROM note_meta")
    suspend fun getAll(): List<NoteMeta>
    @Query("SELECT * FROM note_meta WHERE noteId = :noteId")
    suspend fun get(noteId: Long): NoteMeta?
    @Query("SELECT noteId FROM note_meta WHERE locked = 1")
    fun lockedBlocking(): List<Long>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(meta: NoteMeta)

    @Query("SELECT id, noteId, title, content, createdAt, reason FROM note_versions WHERE noteId = :noteId ORDER BY createdAt DESC, id DESC")
    fun observeVersions(noteId: Long): Flow<List<NoteVersionInfo>>
    @Query("SELECT id, noteId, title, content, createdAt, reason FROM note_versions WHERE noteId = :noteId ORDER BY createdAt DESC, id DESC")
    suspend fun versions(noteId: Long): List<NoteVersionInfo>
    @Query("SELECT * FROM note_versions WHERE id = :id")
    suspend fun version(id: Long): NoteVersion?
    @Query("SELECT * FROM note_versions WHERE id = :id")
    fun versionBlocking(id: Long): NoteVersion?
    @Query("SELECT id FROM note_versions ORDER BY id")
    fun versionIdsBlocking(): List<Long>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addVersion(version: NoteVersion): Long
    @Query("DELETE FROM note_versions WHERE id = :id")
    suspend fun deleteVersion(id: Long)

    @Query("SELECT * FROM note_templates ORDER BY name COLLATE NOCASE")
    fun observeTemplates(): Flow<List<UserTemplate>>
    @Query("SELECT * FROM note_templates")
    suspend fun templates(): List<UserTemplate>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTemplate(template: UserTemplate): Long
    @Query("DELETE FROM note_templates WHERE id = :id")
    suspend fun deleteTemplate(id: Long)
    @Query("DELETE FROM note_templates")
    suspend fun deleteTemplates()

    @Query("SELECT * FROM note_links")
    fun observeLinks(): Flow<List<NoteLink>>
    @Query("SELECT * FROM note_links")
    suspend fun links(): List<NoteLink>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addLink(link: NoteLink)
    @Query("DELETE FROM note_links WHERE noteId = :noteId AND taskId = :taskId")
    suspend fun deleteLink(noteId: Long, taskId: Long)

    @Query("SELECT * FROM photo_texts")
    fun observePhotoTexts(): Flow<List<PhotoText>>
    @Query("SELECT * FROM photo_texts")
    suspend fun photoTexts(): List<PhotoText>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPhotoText(text: PhotoText)
}

@Dao
interface LearnDao {
    @Query("SELECT * FROM flashcards ORDER BY createdAt, id")
    fun observeCards(): Flow<List<Flashcard>>
    @Query("SELECT * FROM flashcards")
    suspend fun cards(): List<Flashcard>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addCard(card: Flashcard): Long
    @Update
    suspend fun updateCard(card: Flashcard)
    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun deleteCard(id: Long)
    @Query("DELETE FROM flashcards")
    suspend fun deleteCards()

    @Query("SELECT * FROM pdf_docs ORDER BY openedAt DESC")
    fun observeDocs(): Flow<List<PdfDoc>>
    @Query("SELECT * FROM pdf_docs")
    suspend fun docs(): List<PdfDoc>
    @Query("SELECT * FROM pdf_docs WHERE id = :id")
    suspend fun doc(id: Long): PdfDoc?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun addDoc(doc: PdfDoc): Long
    @Update
    suspend fun updateDoc(doc: PdfDoc)
    @Query("DELETE FROM pdf_docs WHERE id = :id")
    suspend fun deleteDoc(id: Long)
    @Query("DELETE FROM pdf_docs")
    suspend fun deleteDocs()

    @Query("SELECT * FROM pdf_ink WHERE docId = :docId")
    suspend fun ink(docId: Long): List<PdfInk>
    @Query("SELECT * FROM pdf_ink")
    suspend fun allInk(): List<PdfInk>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putInk(ink: PdfInk)
    @Query("DELETE FROM pdf_ink WHERE docId = :docId AND page = :page")
    suspend fun deleteInk(docId: Long, page: Int)
}

@Dao
interface PersonalDao {
    @Query("SELECT * FROM personal")
    fun observeAll(): Flow<List<PersonalValue>>
    @Query("SELECT * FROM personal")
    suspend fun getAll(): List<PersonalValue>
    @Query("SELECT value FROM personal WHERE `key` = :key")
    suspend fun get(key: String): String?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(value: PersonalValue)
    @Query("DELETE FROM personal WHERE `key` = :key")
    suspend fun delete(key: String)
    @Query("DELETE FROM personal")
    suspend fun deleteAll()

    @Query("SELECT * FROM memories")
    fun observeMemories(): Flow<List<Memory>>
    @Query("SELECT * FROM memories")
    suspend fun memories(): List<Memory>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMemory(memory: Memory)
    @Query("DELETE FROM memories")
    suspend fun deleteMemories()

    @Query("SELECT * FROM usage_stats")
    fun observeUsage(): Flow<List<UsageStat>>
    @Query("SELECT * FROM usage_stats")
    suspend fun usage(): List<UsageStat>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putUsage(stat: UsageStat)
    @Query("SELECT count FROM usage_stats WHERE kind = :kind AND dayKey = :dayKey AND hour = :hour")
    suspend fun usageCount(kind: String, dayKey: Long, hour: Int): Int?
    @Query("DELETE FROM usage_stats WHERE dayKey < :before")
    suspend fun pruneUsage(before: Long)
    @Query("DELETE FROM usage_stats")
    suspend fun deleteUsage()
}

@Dao
interface FontDao {
    @Query("SELECT * FROM fonts ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<UserFont>>
    @Query("SELECT * FROM fonts")
    suspend fun getAll(): List<UserFont>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(font: UserFont)
    @Query("DELETE FROM fonts WHERE `key` = :key")
    suspend fun delete(key: String)
    @Query("DELETE FROM fonts")
    suspend fun deleteAll()
}
