package com.notara.app.data

import java.security.MessageDigest

/**
 * v2.9: isi catatan di database yang terakhir diketahui editor. Isinya cukup diingat sebagai
 * sidik supaya catatan panjang tidak disimpan dua kali di memori.
 */
data class NoteBase(
    val title: String, val category: String, val folder: String, val tags: String, val pinned: Boolean, val digest: String
) {
    fun hasContent(content: String): Boolean = digest == digestOf(content)

    fun same(note: Note): Boolean = title == note.title && category == note.category && folder == note.folder &&
        tags == note.tags && pinned == note.pinned && hasContent(note.content)

    companion object {
        fun of(note: Note) = NoteBase(note.title, note.category, note.folder, note.tags, note.pinned, digestOf(note.content))

        fun digestOf(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}

/**
 * v2.9: menyatukan tulisan di editor dengan catatan di database yang mungkin sudah diubah dari
 * laptop. Bagian yang tidak disentuh editor memakai isi terbaru di database. Bila isinya diubah di
 * dua tempat, yang di HP tetap dipakai dan versi satunya disimpan sebagai catatan tersendiri,
 * jadi tidak ada tulisan yang hilang diam-diam.
 */
object NoteMerge {
    class Result(
        val note: Note,
        /** Versi lain yang perlu disimpan terpisah (id 0), atau null. */
        val copy: Note?,
        /** Isi diambil dari database karena editor tidak mengubahnya. */
        val storedContent: Boolean
    )

    fun merge(base: NoteBase?, mine: Note, stored: Note?): Result {
        if (stored == null || base == null) return Result(if (stored == null) mine else mine.copy(deletedAt = stored.deletedAt), null, false)
        val changedHere = !base.hasContent(mine.content)
        val changedThere = !base.hasContent(stored.content)
        val conflict = changedHere && changedThere && mine.content != stored.content
        val takeStored = !changedHere && changedThere
        val note = mine.copy(
            title = if (mine.title == base.title) stored.title else mine.title,
            category = if (mine.category == base.category) stored.category else mine.category,
            folder = if (mine.folder == base.folder) stored.folder else mine.folder,
            tags = if (mine.tags == base.tags) stored.tags else mine.tags,
            pinned = if (mine.pinned == base.pinned) stored.pinned else mine.pinned,
            content = if (takeStored) stored.content else mine.content,
            createdAt = stored.createdAt,
            deletedAt = stored.deletedAt
        )
        val copy = if (!conflict || stored.content.isBlank()) null else stored.copy(
            id = 0, title = stored.title.ifBlank { "Catatan" } + " (versi laptop)", pinned = false, deletedAt = 0
        )
        return Result(note, copy, takeStored)
    }
}

/** v2.9: kapan simpan otomatis jalan: sesaat setelah berhenti, dan paling lama [max] selama terus menulis. */
class SaveClock(private val idle: Long = 1_200, private val max: Long = 5_000) {
    private var since = 0L

    /** Ada perubahan pada [now]; hasilnya berapa lama lagi harus menunggu sebelum menyimpan. */
    fun touched(now: Long): Long {
        if (since == 0L) since = now
        return minOf(idle, since + max - now).coerceAtLeast(0)
    }

    fun saved() { since = 0L }
}
