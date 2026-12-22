package com.notara.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.8: bagian backup baru (format 9): "trash" (isi Tempat sampah), "inks" (coretan & letak
 * stiker), dan "stickers" (gambar stiker, base64, ditulis bertahap di [Backup.write]).
 * Tempat sampah ditulis terpisah dari "notes" supaya Notara lama tidak memunculkannya lagi
 * sebagai catatan aktif. Backup lama tanpa bagian ini tidak menghapus data sejenis di HP.
 */
object Backup28 {
    data class Ink(val noteId: Long, val data: String)
    data class BackupSticker(val meta: Sticker, val dataBase64: String)

    data class Data(
        val trash: List<Note> = emptyList(),
        val inks: List<Ink> = emptyList(),
        val stickers: List<BackupSticker> = emptyList(),
        val hasTrash: Boolean = false,
        val hasInks: Boolean = false
    )

    fun put(root: JSONObject, data: Data) {
        root.put("trash", JSONArray().apply { data.trash.forEach { put(Backup.noteJson(it).put("deletedAt", it.deletedAt)) } })
        root.put("inks", JSONArray().apply { data.inks.forEach { put(JSONObject().put("noteId", it.noteId).put("data", it.data)) } })
    }

    fun stickerMeta(s: Sticker): JSONObject = JSONObject()
        .put("key", s.key)
        .put("mimeType", s.mimeType)
        .put("width", s.width)
        .put("height", s.height)
        .put("sizeBytes", s.sizeBytes)
        .put("animated", s.animated)
        .put("starred", s.starred)
        .put("usedAt", s.usedAt)
        .put("createdAt", s.createdAt)

    /** Catatan di Tempat sampah; id yang sudah dipakai catatan aktif diabaikan. */
    fun parseTrash(root: JSONObject, activeIds: Set<Long>, now: Long): List<Note> {
        val arr = root.optJSONArray("trash") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { Backup.noteFrom(it, now).copy(deletedAt = it.optLong("deletedAt", now).let { t -> if (t > 0L) t else now }) }
            .filter { it.id !in activeIds }
    }

    fun parse(root: JSONObject, trash: List<Note>, noteIds: Set<Long>, now: Long): Data {
        val inkArray = root.optJSONArray("inks")
        val inks = mutableListOf<Ink>()
        if (inkArray != null) for (i in 0 until inkArray.length()) {
            val o = inkArray.getJSONObject(i)
            val id = o.optLong("noteId")
            if (id in noteIds && o.optString("data").isNotEmpty()) inks += Ink(id, o.optString("data"))
        }
        val stickers = mutableListOf<BackupSticker>()
        root.optJSONArray("stickers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val key = o.optString("key")
                val data = o.optString("data")
                // Kunci dipakai sebagai nama file: hanya huruf heksadesimal.
                if (data.isEmpty() || !key.matches(Regex("[0-9a-f]{8,64}"))) continue
                stickers += BackupSticker(
                    Sticker(
                        key = key,
                        mimeType = o.optString("mimeType", "image/webp"),
                        width = o.optInt("width"),
                        height = o.optInt("height"),
                        sizeBytes = o.optLong("sizeBytes"),
                        animated = o.optBoolean("animated"),
                        starred = o.optBoolean("starred"),
                        usedAt = o.optLong("usedAt", now),
                        createdAt = o.optLong("createdAt", now)
                    ),
                    data
                )
            }
        }
        return Data(trash, inks, stickers, hasTrash = root.optJSONArray("trash") != null, hasInks = inkArray != null)
    }
}
