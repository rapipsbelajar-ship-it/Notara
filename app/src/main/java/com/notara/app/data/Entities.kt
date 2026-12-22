package com.notara.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Jenis pengulangan pengingat/acara. Disimpan sebagai nama enum di database. */
enum class RepeatType(val label: String) {
    NONE("Sekali"),
    DAILY("Harian"),
    WEEKLY("Mingguan"),
    MONTHLY("Bulanan"),
    YEARLY("Tahunan");

    companion object {
        fun fromName(name: String): RepeatType =
            entries.firstOrNull { it.name == name } ?: NONE
    }
}

/**
 * Satu catatan.
 * - [category] kategori bebas (mis. "Pribadi", "Kerja").
 * - [folder] nama folder bebas; kosong = tanpa folder.
 * - [tags] daftar tag dipisah koma, mis. "belanja,urgent".
 * - [pinned] catatan yang di-pin tampil paling atas.
 * Isi [content] mendukung markdown sederhana + checklist "- [ ] tugas".
 *
 * PERINGATAN: kolom tabel ini bagian dari schema Room versi 1. Menambah/
 * mengubah kolom WAJIB disertai migrasi baru di Migrations.kt.
 */
@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String = "",
    val folder: String = "",
    val tags: String = "",
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** v2.8: 0 = aktif; selain itu waktu dipindah ke Tempat sampah. Kolom baru di schema versi 10. */
    @androidx.room.ColumnInfo(defaultValue = "0")
    val deletedAt: Long = 0
) {
    /** Tag sebagai daftar bersih. */
    val tagList: List<String>
        get() = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

/**
 * Satu pengingat.
 * - [triggerAt] waktu bunyi berikutnya (epoch millis).
 * - [repeat] nama [RepeatType].
 * - [anchorAt] titik awal pengulangan, lihat [ReminderRepeat].
 * - [noteId] catatan terkait (opsional); kaitan dilepas bila catatan dihapus.
 * - [enabled] false = pengingat dimatikan / sudah selesai (tidak dijadwalkan).
 */
@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = Note::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("noteId")]
)
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val triggerAt: Long,
    val repeat: String = RepeatType.NONE.name,
    val noteId: Long? = null,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    /** v2.1: suara notifikasi sendiri (URI nada HP / file). Null = suara pengingat bawaan. */
    val soundUri: String? = null,
    /**
     * v2.4: mode alarm. True = berbunyi seperti jam alarm (layar penuh, nada dering
     * berulang sampai dimatikan atau ditunda). Kolom baru di schema Room versi 8.
     */
    @androidx.room.ColumnInfo(defaultValue = "0")
    val alarm: Boolean = false,
    /**
     * v2.6: waktu yang dipilih pengguna sebagai awal pengulangan, supaya tanggal 29-31 tidak
     * bergeser permanen di bulan pendek. 0 = pengingat sekali, atau baris dari versi lama
     * (diisi saat bunyi/disimpan berikutnya). Kolom baru di schema Room versi 9.
     */
    @androidx.room.ColumnInfo(defaultValue = "0")
    val anchorAt: Long = 0
) {
    val repeatType: RepeatType get() = RepeatType.fromName(repeat)
}

/**
 * v1.4: satu acara kalender (tabel baru di schema Room versi 2).
 * - [startAt] mulai (epoch millis). Untuk acara sepanjang hari = 00.00 hari itu.
 * - [endAt] selesai (opsional). Null = acara tanpa waktu selesai.
 * - [repeat] nama [RepeatType]; pengulangan dihitung dari [startAt].
 * - [alertMinutes] peringatan N menit sebelum mulai; -1 = tanpa peringatan.
 *   Peringatan memakai sistem pengingat yang sama (notifikasi + snooze),
 *   lewat baris [Reminder] terkait di [reminderId].
 * - [colorIndex] indeks warna kalender (lihat EventColors di UI).
 */
@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = Reminder::class,
            parentColumns = ["id"],
            childColumns = ["reminderId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("reminderId"), Index("startAt")]
)
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val location: String = "",
    val startAt: Long,
    val endAt: Long? = null,
    val allDay: Boolean = false,
    val repeat: String = RepeatType.NONE.name,
    val alertMinutes: Int = NO_ALERT,
    val colorIndex: Int = 0,
    val reminderId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val repeatType: RepeatType get() = RepeatType.fromName(repeat)

    /** Durasi acara (0 bila tanpa waktu selesai). */
    val durationMillis: Long get() = ((endAt ?: startAt) - startAt).coerceAtLeast(0L)

    companion object {
        const val NO_ALERT = -1
    }
}
