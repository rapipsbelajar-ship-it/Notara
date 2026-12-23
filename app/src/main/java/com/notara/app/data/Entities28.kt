package com.notara.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * v2.8: coretan & letak stiker satu catatan (schema Room versi 10). Dipisah dari tabel
 * notes supaya daftar catatan tetap ringan. [data] = [InkDoc.encode] dipadatkan gzip.
 */
@Entity(
    tableName = "note_ink",
    foreignKeys = [
        ForeignKey(entity = Note::class, parentColumns = ["id"], childColumns = ["noteId"], onDelete = ForeignKey.CASCADE)
    ]
)
class NoteInk(
    @PrimaryKey val noteId: Long,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val data: ByteArray,
    val strokes: Int,
    /** Kunci stiker yang dipakai, dipisah koma. */
    val stickerKeys: String,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun doc(): InkDoc = InkDoc.decode(unpack(data))

    companion object {
        /** Satu baris database Android paling besar 2 MB; sisakan ruang aman. */
        const val MAX_BYTES = 1_500_000

        fun of(noteId: Long, doc: InkDoc): NoteInk =
            NoteInk(noteId, pack(doc.encode()), doc.strokes, doc.stickers.map { it.key }.distinct().joinToString(","))

        fun pack(text: String): ByteArray =
            ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) } }.toByteArray()

        fun unpack(data: ByteArray): String? =
            runCatching { GZIPInputStream(ByteArrayInputStream(data)).use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
    }
}

/** Ringkasan coretan untuk daftar catatan (tanpa isi goresannya). */
data class NoteInkInfo(val noteId: Long, val strokes: Int, val stickerKeys: String) {
    val stickers: Int get() = stickerKeys.split(',').count { it.isNotEmpty() }
}

/**
 * v2.8: stiker milik Notara (dari WhatsApp, papan ketik, atau menu Bagikan). Gambarnya
 * terenkripsi di files/stickers/[key].enc; [key] = sidik isi file, jadi stiker yang sama
 * tidak tersimpan dua kali dan tetap cocok setelah backup dipulihkan.
 */
@Entity(tableName = "stickers")
data class Sticker(
    @PrimaryKey val key: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val animated: Boolean,
    val starred: Boolean = false,
    val usedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface InkDao {
    @Query("SELECT noteId, strokes, stickerKeys FROM note_ink")
    fun observeInfo(): Flow<List<NoteInkInfo>>

    @Query("SELECT * FROM note_ink WHERE noteId = :noteId")
    suspend fun get(noteId: Long): NoteInk?

    @Query("SELECT noteId FROM note_ink")
    fun noteIdsBlocking(): List<Long>

    @Query("SELECT * FROM note_ink WHERE noteId = :noteId")
    fun getBlocking(noteId: Long): NoteInk?

    @Query("SELECT COALESCE(SUM(LENGTH(data)), 0) FROM note_ink")
    suspend fun dataSize(): Long

    @Query("SELECT stickerKeys FROM note_ink")
    suspend fun usedKeys(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(ink: NoteInk)

    @Query("DELETE FROM note_ink WHERE noteId = :noteId")
    suspend fun delete(noteId: Long)
}

@Dao
interface StickerDao {
    @Query("SELECT * FROM stickers ORDER BY usedAt DESC")
    fun observeAll(): Flow<List<Sticker>>

    @Query("SELECT * FROM stickers")
    suspend fun getAll(): List<Sticker>

    @Query("SELECT * FROM stickers WHERE `key` = :key")
    suspend fun get(key: String): Sticker?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(sticker: Sticker)

    @Query("UPDATE stickers SET starred = :starred WHERE `key` = :key")
    suspend fun setStarred(key: String, starred: Boolean)

    @Query("UPDATE stickers SET usedAt = :at WHERE `key` = :key")
    suspend fun touch(key: String, at: Long)

    @Query("DELETE FROM stickers WHERE `key` = :key")
    suspend fun delete(key: String)
}
