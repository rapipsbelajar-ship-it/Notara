package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.0: folder bertingkat, saringan, dan pencarian yang tidak membuka isi catatan terkunci. */
class NoteShelfTest {
    private fun note(id: Long, folder: String, title: String = "n$id", content: String = "") = Note(id = id, title = title, content = content, folder = folder, updatedAt = id, createdAt = 100 - id)
    private val notes = listOf(note(1, "Sekolah"), note(2, "Sekolah/Matematika"), note(3, " Sekolah / Matematika /Aljabar"), note(4, "Rumah"), note(5, ""), note(6, "Sekolah2"))

    @Test
    fun foldersFormATree() {
        val all = NoteShelf.folders(notes)
        assertEquals(listOf("Rumah", "Sekolah", "Sekolah/Matematika", "Sekolah/Matematika/Aljabar", "Sekolah2"), all.map { it.path })
        assertEquals(listOf(1, 3, 2, 1, 1), all.map { it.count })
        assertEquals(listOf("Rumah", "Sekolah", "Sekolah2"), NoteShelf.children(all, null).map { it.path })
        assertEquals(listOf("Matematika"), NoteShelf.children(all, "Sekolah").map { it.name })
        assertTrue(NoteShelf.within(notes[2], "Sekolah")); assertFalse("nama mirip bukan isinya", NoteShelf.within(notes[5], "Sekolah"))
        assertEquals("a/b/c/d/e", NoteShelf.clean("/a/ /b/c/d/e/f/"))
    }

    @Test
    fun renamingMovesTheSubfolders() {
        assertEquals(listOf(1L to "Kuliah", 2L to "Kuliah/Matematika", 3L to "Kuliah/Matematika/Aljabar"), NoteShelf.rename(notes, "Sekolah", "Kuliah").map { it.id to it.folder })
        assertEquals(listOf(2L to "Arsip/Mat", 3L to "Arsip/Mat/Aljabar"), NoteShelf.rename(notes, "Sekolah/Matematika", "Arsip/Mat").map { it.id to it.folder })
        assertEquals("folder dibubarkan: isinya naik", listOf(4L to ""), NoteShelf.rename(notes, "Rumah", "").map { it.id to it.folder })
    }

    @Test
    fun searchSeesPhotosAndTablesButNotLockedText() {
        val n = note(1, "Sekolah", "Rahasia dapur", "resep nasi goreng")
        val x = NoteExtras(NoteMeta(1, "", searchText = "tabel kalori"), photoText = "Struk Indomaret")
        fun found(q: String, e: NoteExtras) = NoteShelf.matches(n, e, GlobalSearch.terms(q))
        assertTrue(found("GORENG kalori", x)); assertTrue(found("indomaret", x)); assertFalse(found("goreng pisang", x))
        val locked = NoteExtras(NoteMeta(1, "", locked = true, searchText = "tabel kalori"), photoText = "Struk Indomaret")
        assertTrue(found("dapur", locked)); assertTrue(found("sekolah", locked))
        assertFalse(found("goreng", locked)); assertFalse(found("indomaret", locked)); assertFalse(found("kalori", locked))
    }

    /** Kalau sama dengan peta kosong, catatan pengguna tanpa keterangan apa pun tidak pernah tampil. */
    @Test
    fun loadingIsNotTheSameAsNothing() {
        assertFalse(EXTRAS_LOADING == emptyMap<Long, NoteExtras>())
        val flow = kotlinx.coroutines.flow.MutableStateFlow(EXTRAS_LOADING)
        flow.value = emptyMap()
        assertFalse(flow.value === EXTRAS_LOADING)
    }

    @Test
    fun filtersAndOrder() {
        val n = note(1, "", content = "- [ ] a\n- [x] b")
        assertTrue(NoteShelf.has(n, NoteExtras.NONE, NoteHas.CHECK)); assertFalse(NoteShelf.has(n, NoteExtras.NONE, NoteHas.PHOTO))
        assertFalse("isi terkunci tidak bocor lewat saringan", NoteShelf.has(n, NoteExtras(NoteMeta(1, "", locked = true)), NoteHas.CHECK))
        val list = listOf(note(1, "", "beta"), note(2, "", "Alfa"), note(3, "", ""))
        assertEquals(listOf(3L, 2L, 1L), NoteShelf.sorted(list, NoteSort.EDITED).map { it.id })
        assertEquals(listOf(1L, 2L, 3L), NoteShelf.sorted(list, NoteSort.CREATED).map { it.id })
        assertEquals(listOf(2L, 1L, 3L), NoteShelf.sorted(list, NoteSort.TITLE).map { it.id })
        assertEquals(ShelfView(true, NoteSort.TITLE), ShelfView.decode(ShelfView(true, NoteSort.TITLE).encode())); assertEquals(ShelfView(), ShelfView.decode(null))
    }
}
