package com.notara.app.data

/** Urutan daftar catatan. */
enum class NoteSort(val label: String) { EDITED("Terakhir diubah"), CREATED("Terakhir dibuat"), TITLE("Judul, A sampai Z") }

/** Saringan menurut isi. */
enum class NoteHas(val label: String) { FAVORITE("Favorit"), PINNED("Disematkan"), PHOTO("Foto"), VOICE("Rekaman"), INK("Tulisan tangan"), CHECK("Checklist"), LINKED("Mata pelajaran"), LOCKED("Terkunci") }

/**
 * Keterangan catatan belum terbaca. Selama itu isi catatan tidak boleh ditampilkan, karena belum tahu mana yang terkunci.
 * Isinya sengaja tidak kosong: StateFlow menganggap dua peta kosong sama, jadi keterangan yang memang kosong tidak akan
 * pernah menggantikan tanda ini, dan daftar catatannya tidak pernah muncul.
 */
val EXTRAS_LOADING: Map<Long, NoteExtras> = mapOf(Long.MIN_VALUE to NoteExtras())

/** Pilihan tampilan daftar catatan, disimpan sebagai teks. */
data class ShelfView(val grid: Boolean = false, val sort: NoteSort = NoteSort.EDITED) {
    fun encode() = (if (grid) "grid" else "list") + "," + sort.name

    companion object {
        fun decode(text: String?): ShelfView {
            val p = text.orEmpty().split(',')
            return ShelfView(p[0] == "grid", NoteSort.entries.firstOrNull { it.name == p.getOrNull(1) } ?: NoteSort.EDITED)
        }
    }
}

/** Yang dimiliki catatan di luar teksnya. */
class NoteExtras(val meta: NoteMeta? = null, val photos: Int = 0, val voices: Int = 0, val strokes: Int = 0, val photoText: String = "") {
    val locked: Boolean get() = meta?.locked == true
    val favorite: Boolean get() = meta?.favorite == true

    companion object { val NONE = NoteExtras() }
}

/**
 * v3.0: rak catatan. Folder bertingkat ditulis sebagai alamat di kolom folder yang sudah ada
 * ("Sekolah/Matematika"), jadi folder lama tetap berlaku dan backup lama tetap terbaca.
 */
object NoteShelf {
    const val SEP = '/'
    private const val MAX_DEPTH = 5

    /** Rapikan alamat folder: tanpa spasi berlebih, tanpa tingkat kosong. */
    fun clean(path: String): String = path.split(SEP).map { it.trim() }.filter { it.isNotEmpty() }.take(MAX_DEPTH).joinToString("$SEP")

    class Folder(val path: String, /** Catatan di dalamnya, termasuk di subfolder. */ val count: Int) {
        val name: String get() = path.substringAfterLast(SEP)
        val depth: Int get() = path.count { it == SEP }
    }

    /** Semua folder termasuk induk yang tidak berisi langsung, urut abjad per tingkat. */
    fun folders(notes: List<Note>): List<Folder> {
        val counts = HashMap<String, Int>()
        for (n in notes) {
            val path = clean(n.folder)
            if (path.isEmpty()) continue
            var at = path
            while (true) { counts[at] = (counts[at] ?: 0) + 1; if (SEP !in at) break; at = at.substringBeforeLast(SEP) }
        }
        return counts.map { Folder(it.key, it.value) }.sortedWith { a, b ->
            val x = a.path.split(SEP); val y = b.path.split(SEP)
            var i = 0
            while (i < x.size && i < y.size) { val c = x[i].compareTo(y[i], ignoreCase = true); if (c != 0) return@sortedWith c; i++ }
            x.size - y.size
        }
    }

    fun children(all: List<Folder>, parent: String?): List<Folder> =
        if (parent == null) all.filter { it.depth == 0 } else all.filter { it.path.startsWith("$parent$SEP") && it.depth == parent.count { c -> c == SEP } + 1 }

    fun within(note: Note, folder: String): Boolean = clean(note.folder).let { it == folder || it.startsWith("$folder$SEP") }

    /** Ganti nama atau pindahkan folder beserta semua subfoldernya. Hasil: catatan yang alamatnya berubah. */
    fun rename(notes: List<Note>, from: String, to: String): List<Note> {
        val target = clean(to)
        return notes.filter { within(it, from) }.map { it.copy(folder = clean(target + clean(it.folder).removePrefix(from))) }
    }

    fun has(n: Note, x: NoteExtras, what: NoteHas): Boolean = when (what) {
        NoteHas.FAVORITE -> x.favorite
        NoteHas.PINNED -> n.pinned
        NoteHas.PHOTO -> x.photos > 0
        NoteHas.VOICE -> x.voices > 0
        NoteHas.INK -> x.strokes > 0
        NoteHas.CHECK -> !x.locked && NoteText.checklistProgress(n.content).second > 0
        NoteHas.LINKED -> x.meta?.subjectId != null
        NoteHas.LOCKED -> x.locked
    }

    /**
     * Semua kata harus ada. Isi catatan terkunci tidak ikut dicari, cukup judul dan foldernya.
     * [x].photoText = teks yang sudah diambil dari foto, tabel, dan rumus.
     */
    fun matches(n: Note, x: NoteExtras, terms: List<String>): Boolean {
        if (terms.isEmpty()) return true
        val open = listOf(n.title, n.folder, n.category, n.tags)
        val text = GlobalSearch.normalize((if (x.locked) open else open + listOf(n.content, x.meta?.searchText.orEmpty(), x.photoText)).joinToString("\n"))
        return terms.all { it in text }
    }

    fun sorted(notes: List<Note>, sort: NoteSort): List<Note> = when (sort) {
        NoteSort.EDITED -> notes.sortedByDescending { it.updatedAt }
        NoteSort.CREATED -> notes.sortedByDescending { it.createdAt }
        NoteSort.TITLE -> { val c = java.text.Collator.getInstance(java.util.Locale("id")); notes.sortedWith { a, b -> c.compare(a.title.ifBlank { "\uFFFF" }, b.title.ifBlank { "\uFFFF" }) } }
    }
}
