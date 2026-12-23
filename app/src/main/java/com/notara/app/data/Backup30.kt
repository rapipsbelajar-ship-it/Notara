package com.notara.app.data

import org.json.JSONObject

/**
 * v3.0: bagian backup baru (arsip versi 11): keterangan dan riwayat catatan, template, kaitan tugas, teks
 * foto, kartu hafalan, PDF beserta coretannya, huruf pribadi, profil, dan memori personalisasi. Backup lama
 * tanpa bagian ini tidak menghapus data sejenis di HP.
 */
object Backup30 {
    /** Yang ditulis. Versi catatan dibaca malas karena tiap versi memuat isi utuh. */
    class Content(
        val metas: List<NoteMeta> = emptyList(),
        val versions: Iterable<NoteVersion> = emptyList(),
        val templates: List<UserTemplate> = emptyList(),
        val links: List<NoteLink> = emptyList(),
        val photoTexts: List<PhotoText> = emptyList(),
        val cards: List<Flashcard> = emptyList(),
        val docs: List<PdfDoc> = emptyList(),
        val docInk: List<PdfInk> = emptyList(),
        val fonts: List<UserFont> = emptyList(),
        val personal: List<PersonalValue> = emptyList(),
        val memories: List<Memory> = emptyList(),
        val usage: List<UsageStat> = emptyList()
    )

    /** Media beserta nama tampungannya saat dipulihkan. */
    class Staged<T>(val meta: T, val data: String)

    class Data(
        /** False = backup dibuat sebelum 3.0. */
        val present: Boolean = false,
        val metas: List<NoteMeta> = emptyList(),
        val versions: List<NoteVersion> = emptyList(),
        val templates: List<UserTemplate> = emptyList(),
        val links: List<NoteLink> = emptyList(),
        val photoTexts: List<PhotoText> = emptyList(),
        val cards: List<Flashcard> = emptyList(),
        val docs: List<Staged<PdfDoc>> = emptyList(),
        val docInk: List<PdfInk> = emptyList(),
        val fonts: List<Staged<UserFont>> = emptyList(),
        val personal: List<PersonalValue> = emptyList(),
        val memories: List<Memory> = emptyList(),
        val usage: List<UsageStat> = emptyList()
    )

    private fun JSONObject.ink(name: String, bytes: ByteArray?) = apply { bytes?.let { b -> NoteInk.unpack(b)?.let { put(name, it) } } }
    private fun JSONObject.ref(name: String, id: Long?) = put(name, id ?: JSONObject.NULL)

    fun write(s: Backup.Sections, c: Content) {
        s.array("noteMeta", c.metas) {
            JSONObject().put("noteId", it.noteId).put("format", it.format).put("favorite", it.favorite).put("locked", it.locked).ref("subjectId", it.subjectId)
                .put("searchText", it.searchText).put("updatedAt", it.updatedAt)
        }
        s.array("noteVersions", c.versions) {
            JSONObject().put("id", it.id).put("noteId", it.noteId).put("title", it.title).put("content", it.content).put("format", it.format).ink("ink", it.ink)
                .put("createdAt", it.createdAt).put("reason", it.reason)
        }
        s.array("noteTemplates", c.templates) {
            JSONObject().put("id", it.id).put("name", it.name).put("content", it.content).put("format", it.format).ink("ink", it.ink).put("createdAt", it.createdAt)
        }
        s.array("noteLinks", c.links) { JSONObject().put("noteId", it.noteId).put("taskId", it.taskId) }
        s.array("photoTexts", c.photoTexts) { JSONObject().put("attachmentId", it.attachmentId).put("text", it.text).put("createdAt", it.createdAt) }
        s.array("flashcards", c.cards) {
            JSONObject().put("id", it.id).ref("noteId", it.noteId).ref("subjectId", it.subjectId).put("front", it.front).put("back", it.back).put("box", it.box)
                .put("dueAt", it.dueAt).put("lastAt", it.lastAt).put("reviews", it.reviews).put("lapses", it.lapses).put("createdAt", it.createdAt)
        }
        s.array("pdfInk", c.docInk) { JSONObject().put("docId", it.docId).put("page", it.page).ink("ink", it.data).put("updatedAt", it.updatedAt) }
        s.array("personal", c.personal) { JSONObject().put("key", it.key).put("value", it.value).put("updatedAt", it.updatedAt) }
        s.array("memories", c.memories) {
            JSONObject().put("key", it.key).put("value", it.value).put("source", it.source).put("enabled", it.enabled).put("since", it.since).put("updatedAt", it.updatedAt)
        }
        s.array("usageStats", c.usage) { JSONObject().put("kind", it.kind).put("dayKey", it.dayKey).put("hour", it.hour).put("count", it.count) }
    }

    fun docMeta(d: PdfDoc): JSONObject = JSONObject().put("id", d.id).put("title", d.title).put("sizeBytes", d.sizeBytes).put("pages", d.pages).ref("noteId", d.noteId)
        .ref("subjectId", d.subjectId).put("lastPage", d.lastPage).put("createdAt", d.createdAt).put("openedAt", d.openedAt)

    fun fontMeta(f: UserFont): JSONObject = JSONObject().put("key", f.key).put("name", f.name).put("sizeBytes", f.sizeBytes).put("createdAt", f.createdAt)

    private fun JSONObject.idOrNull(name: String, known: Set<Long>): Long? = if (isNull(name)) null else optLong(name).takeIf { it in known }
    private fun JSONObject.inkBytes(): ByteArray? = optString("ink").takeIf { it.isNotEmpty() }?.let { NoteInk.pack(it) }

    private inline fun <T : Any> rows(root: JSONObject, name: String, map: (JSONObject) -> T?): List<T> {
        val arr = root.optJSONArray(name) ?: return emptyList()
        // Satu baris rusak tidak menggagalkan seluruh pemulihan.
        return (0 until arr.length()).mapNotNull { i -> runCatching { map(arr.getJSONObject(i)) }.getOrNull() }
    }

    fun parse(root: JSONObject, noteIds: Set<Long>, photoIds: Set<Long>, subjectIds: Set<Long>, taskIds: Set<Long>, now: Long): Data {
        if (root.optJSONArray("noteMeta") == null) return Data()
        val docs = rows(root, "pdfDocs") { o ->
            Staged(
                PdfDoc(
                    o.getLong("id"), o.optString("title", "Dokumen"), "", o.optLong("sizeBytes"), o.optInt("pages", 1), o.idOrNull("noteId", noteIds), o.idOrNull("subjectId", subjectIds),
                    o.optInt("lastPage"), o.optLong("createdAt", now), o.optLong("openedAt", now)
                ), o.getString("data")
            )
        }
        val docIds = docs.map { it.meta.id }.toSet()
        return Data(
            present = true,
            metas = rows(root, "noteMeta") { o ->
                NoteMeta(o.getLong("noteId"), o.optString("format"), o.optBoolean("favorite"), o.optBoolean("locked"), o.idOrNull("subjectId", subjectIds), o.optString("searchText"), o.optLong("updatedAt", now))
                    .takeIf { it.noteId in noteIds }
            },
            versions = rows(root, "noteVersions") { o ->
                NoteVersion(o.getLong("id"), o.getLong("noteId"), o.optString("title"), o.optString("content"), o.optString("format"), o.inkBytes(), o.optLong("createdAt", now), o.optString("reason", Notebook.AUTO))
                    .takeIf { it.noteId in noteIds }
            },
            templates = rows(root, "noteTemplates") { o -> UserTemplate(o.getLong("id"), o.optString("name", "Template"), o.optString("content"), o.optString("format"), o.inkBytes(), o.optLong("createdAt", now)) },
            links = rows(root, "noteLinks") { o -> NoteLink(o.getLong("noteId"), o.getLong("taskId")).takeIf { it.noteId in noteIds && it.taskId in taskIds } },
            photoTexts = rows(root, "photoTexts") { o -> PhotoText(o.getLong("attachmentId"), o.optString("text"), o.optLong("createdAt", now)).takeIf { it.attachmentId in photoIds } },
            cards = rows(root, "flashcards") { o ->
                Flashcard(
                    o.getLong("id"), o.idOrNull("noteId", noteIds), o.idOrNull("subjectId", subjectIds), o.getString("front"), o.optString("back"), o.optInt("box").coerceIn(0, 5), o.optLong("dueAt", now),
                    o.optLong("lastAt"), o.optInt("reviews"), o.optInt("lapses"), o.optLong("createdAt", now)
                )
            },
            docs = docs,
            docInk = rows(root, "pdfInk") { o -> o.inkBytes()?.let { PdfInk(o.getLong("docId"), o.getInt("page"), it, o.optLong("updatedAt", now)) }?.takeIf { it.docId in docIds } },
            // Kunci huruf dipakai sebagai nama file: hanya huruf heksadesimal.
            fonts = rows(root, "fonts") { o ->
                Staged(UserFont(o.getString("key"), o.optString("name", "Huruf pribadi"), "", o.optLong("sizeBytes"), o.optLong("createdAt", now)), o.getString("data")).takeIf { it.meta.key.matches(Regex("[0-9a-f]{8,64}")) }
            },
            personal = rows(root, "personal") { o -> PersonalValue(o.getString("key"), o.getString("value"), o.optLong("updatedAt", now)) },
            memories = rows(root, "memories") { o -> Memory(o.getString("key"), o.optString("value"), o.optString("source", Memory.AUTO), o.optBoolean("enabled", true), o.optLong("since"), o.optLong("updatedAt", now)) },
            usage = rows(root, "usageStats") { o -> UsageStat(o.getString("kind"), o.getLong("dayKey"), o.getInt("hour"), o.getInt("count")) }
        )
    }
}
