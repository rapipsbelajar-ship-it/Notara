package com.notara.app.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.notara.app.data.InkDoc
import com.notara.app.data.InkItem
import com.notara.app.data.InkObject
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteBase
import com.notara.app.data.NoteSheet
import com.notara.app.data.ObjectKind
import com.notara.app.data.RichText

/** Satu permintaan simpan dari halaman catatan. [build] merangkai isinya, boleh di luar thread layar. */
class EditorSave(
    val session: Long,
    val noteId: Long,
    /** Dibaca tepat sebelum menulis, supaya simpan yang beruntun tidak mengira simpanan sebelumnya datang dari laptop. */
    val base: () -> NoteBase?,
    /** Coretan bila berubah; null = tidak perlu ditulis ulang. */
    val ink: InkDoc?,
    val blank: Boolean,
    val fresh: Boolean,
    /** Huruf, warna, dan kertas; dirangkai di luar thread layar seperti [build]. */
    val format: () -> String?,
    val build: (id: Long) -> Note
)

sealed interface EditorResult {
    /** [sent] = yang dikirim editor, [note] = yang akhirnya tersimpan setelah disatukan. */
    class Saved(val sent: Note, val note: Note, val inkFull: Boolean, val split: Boolean) : EditorResult
    data object Cleared : EditorResult
    data object Failed : EditorResult
}

/** Keterangan simpan otomatis di atas halaman catatan. */
enum class SaveStatus { IDLE, SAVED, FAILED, INK_FULL }

/**
 * v2.9: satu catatan yang sedang dibuka: isi, keterangan, dan apa saja yang belum tersimpan.
 * Tampilannya di [NoteScreen]; objek ini bertahan saat layar diputar dan hanya menganggap
 * sesuatu tersimpan setelah database benar-benar menerimanya.
 */
@Stable
class NoteSession private constructor(
    val key: Long,
    /** Catatan yang lahir di sesi ini: bila dikosongkan lagi, tidak perlu masuk Tempat sampah. */
    private val fresh: Boolean,
    noteId: Long,
    title: TextFieldValue,
    val editor: NoteEditorState,
    note: Note,
    private var base: NoteBase?,
    private var savedRich: RichText?,
    private var savedInk: InkDoc?,
    private var savedSheet: NoteSheet?
) {
    constructor(key: Long, note: Note, ink: InkDoc, format: String = "") : this(
        key, note.id == 0L, note.id, TextFieldValue(note.title), NoteEditorState(note.content, ink, format = format), note,
        if (note.id == 0L) null else NoteBase.of(note), null, ink, null
    ) { savedRich = editor.rich; savedSheet = editor.sheet }

    var noteId by mutableLongStateOf(noteId)
        private set
    var title by mutableStateOf(title)
    var category by mutableStateOf(note.category)
    var folder by mutableStateOf(note.folder)
    var tags by mutableStateOf(note.tags)
    var pinned by mutableStateOf(note.pinned)
    var createdAt by mutableLongStateOf(note.createdAt)
        private set
    var updatedAt by mutableLongStateOf(note.updatedAt)
        private set

    var status by mutableStateOf(SaveStatus.IDLE)
    /** Isi ini pernah bentrok dengan laptop; versi laptop sudah disimpan sebagai catatan sendiri. */
    var split by mutableStateOf(false)

    private val openedAt = System.currentTimeMillis()
    /** Foto yang pernah tampil di halaman selama dibuka; yang dikeluarkan dibuang saat ditutup. */
    var seen: Set<Long> = emptySet()
        private set

    /**
     * Beri tempat untuk [photos] yang belum ada di halaman. Foto yang sudah ada sebelum catatan dibuka (dari
     * Notara 2.9 atau laptop) ditata tanpa dihitung sebagai suntingan. Foto baru masuk di baris [para], atau
     * menggantikan gambar nomor [replacing]. Hasilnya benda yang baru.
     */
    fun welcome(photos: List<NoteAttachment>, para: Int?, replacing: Int): List<InkObject> {
        val ink = editor.ink
        val known = ink.photos + ink.gone + seen
        seen = seen + photos.map { it.id }
        val missing = photos.filter { it.id !in known }
        if (missing.isEmpty()) return emptyList()
        val (old, new) = missing.partition { it.createdAt < openedAt - 2_000 }
        if (old.isNotEmpty()) {
            // Sedikit foto: tetap di atas tulisan seperti dulu. Banyak: di akhir, supaya tulisannya tidak terdorong jauh.
            val few = old.size + ink.photos.size <= 4
            var doc = ink
            old.sortedBy { it.id }.forEach { a -> doc = doc + photoObject(a, doc.nextId, if (few) InkItem.HEADER else editor.rich.lines.size - 1, 0.5f) }
            settle(doc)
        }
        val swap = editor.ink.obj(replacing)
        return new.sortedBy { it.id }.mapIndexed { i, a ->
            if (i == 0 && swap != null) photoObject(a, swap.id, swap.para, swap.size).let { p ->
                swap.copy(ref = a.id, native = p.native, crop = com.notara.app.data.Crop.FULL, free = false, aspect = p.native).also { editor.putObject(it) }
            }
            else editor.insertObject(photoObject(a, 0, (para ?: editor.insertPara).coerceIn(InkItem.HEADER, editor.rich.lines.size - 1), if (a.height > a.width) 0.7f else 1f))
        }
    }

    private fun photoObject(a: NoteAttachment, id: Int, para: Int, size: Float): InkObject {
        val shape = if (a.width > 0 && a.height > 0) (a.width.toFloat() / a.height).coerceIn(0.05f, 20f) else 1f
        return InkObject(id, ObjectKind.IMAGE, size = size, aspect = shape, native = shape, ref = a.id, para = para)
    }

    /** Sudah dihapus dari halaman ini: jangan disimpan lagi. */
    var discarded = false

    val blank: Boolean by derivedStateOf { this.title.text.isBlank() && editor.isEmpty }
    val progress: Pair<Int, Int> by derivedStateOf { editor.progress }

    private fun cleanTags() = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(",")

    private val contentDirty: Boolean get() = editor.rich !== savedRich && editor.rich != savedRich
    private val sheetDirty: Boolean get() = editor.sheet != savedSheet
    private val inkDirty: Boolean get() = editor.ink !== savedInk && editor.ink != savedInk

    /** Ada yang belum tersimpan. */
    val dirty: Boolean
        get() {
            if (discarded) return false
            val b = base ?: return noteId != 0L || !blank
            return contentDirty || inkDirty || sheetDirty || title.text.trim() != b.title || category.trim() != b.category ||
                folder.trim() != b.folder || cleanTags() != b.tags || pinned != b.pinned
        }

    /** Tangkap keadaan sekarang untuk disimpan. */
    fun request(): EditorSave {
        val rich = editor.rich
        val sheet = editor.sheet
        val restyled = contentDirty || sheetDirty
        val editor = editor
        val head = Note(
            title = title.text.trim(), content = "", category = category.trim(), folder = folder.trim(), tags = cleanTags(),
            pinned = pinned, createdAt = createdAt
        )
        return EditorSave(key, noteId, { base }, editor.ink.takeIf { inkDirty }, blank, fresh, { if (restyled) editor.formatOf(rich, sheet) else null }) { id ->
            head.copy(id = id, content = editor.markdownOf(rich), updatedAt = System.currentTimeMillis())
        }
    }

    fun note(): Note = request().build(noteId)

    /**
     * Simpan lewat [write] bila ada perubahan. Catatan baru yang masih kosong tidak ikut disimpan;
     * saat [leaving], catatan baru yang batal diisi (mis. pilih foto lalu urung) dibersihkan.
     */
    fun save(leaving: Boolean = false, write: (EditorSave, (EditorResult) -> Unit) -> Unit, onStored: (Long) -> Unit) {
        if (discarded || (blank && noteId == 0L)) return
        if (!dirty && !(leaving && blank && fresh)) return
        val rich = editor.rich
        val ink = editor.ink
        val sheet = editor.sheet
        write(request()) { finished(it, rich, ink, sheet, onStored) }
    }

    /** Pastikan catatan punya id, walau masih kosong (sebelum menambah foto atau rekaman). */
    fun ensure(write: (EditorSave, (EditorResult) -> Unit) -> Unit, onStored: (Long) -> Unit) {
        if (noteId != 0L && !dirty) { onStored(noteId); return }
        val rich = editor.rich
        val ink = editor.ink
        val sheet = editor.sheet
        val r = request()
        write(EditorSave(r.session, r.noteId, r.base, r.ink, false, r.fresh, r.format, r.build)) { finished(it, rich, ink, sheet, onStored) }
    }

    private fun finished(result: EditorResult, rich: RichText, ink: InkDoc, sheet: NoteSheet, onStored: (Long) -> Unit) {
        when (result) {
            is EditorResult.Failed -> status = SaveStatus.FAILED
            is EditorResult.Cleared -> {
                noteId = 0L
                base = null
                savedRich = null
                savedInk = InkDoc.EMPTY
                savedSheet = NoteSheet.NONE
                status = SaveStatus.IDLE
                onStored(0L)
            }
            is EditorResult.Saved -> {
                val now = result.note
                val sent = result.sent
                noteId = now.id
                updatedAt = now.updatedAt
                createdAt = now.createdAt
                savedRich = rich
                savedSheet = sheet
                if (!result.inkFull) savedInk = ink
                if (now.content == sent.content) base = NoteBase.of(now)
                else {
                    // Isinya diambil dari laptop. Bila di sini belum diketik lagi, tampilkan; bila sudah,
                    // sidik lama dipertahankan supaya simpan berikutnya mengenali bentroknya.
                    base = NoteBase.of(now).copy(digest = NoteBase.digestOf(sent.content))
                    reload = editor.rich === rich
                }
                adopt(sent, now)
                if (result.split) split = true
                status = if (result.inkFull) SaveStatus.INK_FULL else SaveStatus.SAVED
                onStored(now.id)
            }
        }
    }

    /** Isi terbaru di database perlu dimuat ulang ke halaman (tidak ada ketikan yang terancam). */
    var reload by mutableStateOf(false)
        private set

    /** Foto lama diberi tempat di halaman: belum dianggap suntingan sampai catatannya memang diubah. */
    fun settle(ink: InkDoc) {
        val clean = !inkDirty
        editor.settleInk(ink)
        if (clean) savedInk = ink
    }

    /** Coretan yang ada di database, setelah halaman ini dibuka lagi dari titipan. */
    fun knownInk(ink: InkDoc) { if (savedInk == null) savedInk = ink }

    /** Keterangan yang tidak disentuh di sini mengikuti hasil penyatuan. */
    private fun adopt(old: Note, now: Note) {
        if (title.text.trim() == old.title && now.title != old.title) title = TextFieldValue(now.title, TextRange(now.title.length))
        if (category.trim() == old.category) category = now.category
        if (folder.trim() == old.folder) folder = now.folder
        if (cleanTags() == old.tags && now.tags != old.tags) tags = now.tags
        if (pinned == old.pinned) pinned = now.pinned
    }

    /** Baris catatan di database berubah. Benar bila isinya perlu dimuat lewat [load]. */
    fun shouldLoad(stored: Note): Boolean {
        if (discarded || stored.id == 0L || stored.id != noteId) return false
        val b = base ?: return false
        if (reload && stored.content != editor.markdown()) return true
        if (b.same(stored) || dirty) return false
        return true
    }

    /** Tampilkan isi yang datang dari luar editor. */
    fun load(stored: Note, ink: InkDoc, format: String) {
        reload = false
        if (editor.markdown() != stored.content || editor.ink != ink || editor.formatOf(editor.rich, editor.sheet) != format) editor.load(stored.content, ink, format)
        savedRich = editor.rich
        savedSheet = editor.sheet
        savedInk = editor.ink
        base = NoteBase.of(stored)
        if (title.text != stored.title) title = TextFieldValue(stored.title, TextRange(stored.title.length))
        category = stored.category
        folder = stored.folder
        tags = stored.tags
        pinned = stored.pinned
        updatedAt = stored.updatedAt
    }

    /** Titipan untuk dibuka lagi setelah aplikasi ditutup sistem; null bila terlalu besar (isinya sudah di database). */
    private fun bundle(): ArrayList<Any?>? {
        val md = editor.markdown()
        val ink = editor.ink.encode()
        val format = editor.formatOf(editor.rich, editor.sheet)
        if (md.length + ink.length + title.text.length + format.length > MAX_BUNDLE) return null
        val b = base
        return arrayListOf(
            key, fresh, noteId, title.text, md, ink, category, folder, tags, pinned, createdAt, updatedAt,
            b?.title, b?.category, b?.folder, b?.tags, b?.pinned, b?.digest, format, savedSheet == editor.sheet
        )
    }

    companion object {
        /** Batas aman isi state layar Android (seluruh aplikasi berbagi sekitar 1 MB). */
        const val MAX_BUNDLE = 60_000

        fun saver(live: () -> NoteSession?): Saver<NoteSession, Any> = Saver(
            save = { it.bundle() },
            restore = { v -> live() ?: restore(v as List<*>) }
        )

        private fun restore(v: List<*>): NoteSession {
            val title = v[3] as String
            val note = Note(
                id = v[2] as Long, title = title, content = v[4] as String, category = v[6] as String, folder = v[7] as String,
                tags = v[8] as String, pinned = v[9] as Boolean, createdAt = v[10] as Long, updatedAt = v[11] as Long
            )
            val base = (v[17] as String?)?.let {
                NoteBase(v[12] as String, v[13] as String, v[14] as String, v[15] as String, v[16] as Boolean, it)
            }
            val editor = NoteEditorState(note.content, InkDoc.decode(v[5] as String), format = v[18] as String)
            // Bila isinya sama dengan yang terakhir tersimpan, tidak ada yang perlu ditulis lagi.
            val clean = base?.hasContent(note.content) == true
            return NoteSession(
                v[0] as Long, v[1] as Boolean, note.id, TextFieldValue(title, TextRange(title.length)), editor, note, base,
                if (clean) editor.rich else null, null, if (v[19] == true) editor.sheet else null
            )
        }
    }
}
