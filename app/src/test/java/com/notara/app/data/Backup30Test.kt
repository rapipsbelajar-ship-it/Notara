package com.notara.app.data

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

/** v3.0: semua bagian baru pulang pergi lewat backup, dan backup lama tetap terbaca. */
class Backup30Test {
    private val ink = InkDoc(listOf(InkObject(1, ObjectKind.IMAGE, ref = 7, size = 0.5f, aspect = 1.5f, native = 1.5f, caption = "Bagan %"), InkDoc.stroke(InkTool.PENCIL, 0, 3f, 393, listOf(1f to 2f, 30f to 40f), 0, 0f)))

    private fun content() = Backup.Content(
        notes = listOf(Note(id = 1, title = "A", content = "isi"), Note(id = 2, title = "B", content = "x")),
        photos = listOf(NoteAttachment(id = 7, noteId = 1, fileName = "f.enc")),
        inks = listOf(Backup28.Ink(1, ink.encode())),
        extras = Backup20.Extras(v21 = Backup21.Data(subjects = listOf(Subject(id = 4, name = "Fisika")), tasks = listOf(SchoolTask(id = 9, title = "PR")))),
        v30 = Backup30.Content(
            metas = listOf(NoteMeta(1, "fmt1", favorite = true, locked = true, subjectId = 4, searchText = "tabel", updatedAt = 5), NoteMeta(2, "", subjectId = 99, updatedAt = 5)),
            versions = listOf(NoteVersion(3, 1, "lama", "isi lama", "fmt1", NoteInk.pack(ink.encode()), 11, Notebook.SYNC), NoteVersion(4, 55, "yatim", "", "", null, 1, "AUTO")),
            templates = listOf(UserTemplate(1, "Rangkuman", "## A", "", null, 3)),
            links = listOf(NoteLink(1, 9), NoteLink(1, 10)),
            photoTexts = listOf(PhotoText(7, "teks foto", 2)),
            cards = listOf(Flashcard(1, 1, 4, "Depan?", "Belakang", 2, 100, 50, 3, 1, 10)),
            docs = listOf(PdfDoc(5, "Bab 1", "a.enc", 10, 12, 1, 4, 3, 20, 30)),
            docInk = listOf(PdfInk(5, 2, NoteInk.pack(ink.encode()), 4)),
            fonts = listOf(UserFont("abcdef0123456789abcdef01", "Hurufku", "x.font", 10, 6)),
            personal = listOf(PersonalValue("profile", "{\"nama\":\"Dera\"}", 1)),
            memories = listOf(Memory("jam.belajar", "19", Memory.USER, true, 0, 2)),
            usage = listOf(UsageStat("fokus", 20261201, 19, 3))
        )
    )

    private fun roundTrip(c: Backup.Content): Backup.Parsed {
        val out = StringWriter()
        Backup.writeJson(out, c) { _, _ -> "media".byteInputStream() }
        // Isi media diganti nama tampungannya, seperti yang dilakukan pembaca backup.
        return Backup.parse(JSONObject(out.toString()))
    }

    @Test
    fun everythingComesBack() {
        val p = roundTrip(content())
        val v = p.v30
        assertTrue(v.present)
        assertEquals(NoteMeta(1, "fmt1", true, true, 4, "tabel", 5), v.metas[0])
        assertNull("mata pelajaran yang tidak ada dilepas", v.metas[1].subjectId)
        assertEquals(1, v.versions.size)
        assertEquals("isi lama", v.versions[0].content); assertEquals(Notebook.SYNC, v.versions[0].reason)
        assertEquals(ink, InkDoc.decode(NoteInk.unpack(v.versions[0].ink!!)))
        assertEquals("Rangkuman", v.templates.single().name)
        assertEquals(listOf(NoteLink(1, 9)), v.links)
        assertEquals(PhotoText(7, "teks foto", 2), v.photoTexts.single())
        assertEquals(content().v30.cards, v.cards)
        assertEquals(content().v30.docs.single().copy(fileName = ""), v.docs.single().meta)
        assertArrayEquals(ink.encode().toByteArray(), NoteInk.unpack(v.docInk.single().data)!!.toByteArray())
        assertEquals("Hurufku", v.fonts.single().meta.name)
        assertEquals(content().v30.personal, v.personal)
        assertEquals(content().v30.memories, v.memories)
        assertEquals(content().v30.usage, v.usage)
        assertEquals("gambar di halaman tetap menunjuk fotonya", ink, InkDoc.decode(p.v28.inks.single().data))
    }

    @Test
    fun backupBefore30HasNoSuchPart() {
        val p = Backup.fromJson("""{"app":"Notara","version":9,"notes":[{"id":1,"title":"A","content":"b"}],"reminders":[]}""")
        assertFalse(p.v30.present)
        assertEquals(1, p.notes.size)
    }

    @Test
    fun oneBrokenRowDoesNotStopTheRest() {
        val root = JSONObject("""{"app":"Notara","version":9,"notes":[{"id":1,"title":"A","content":"b"}],"noteMeta":[{"rusak":1},{"noteId":1,"favorite":true}],"flashcards":[{"id":1},{"id":2,"front":"a","back":"b"}],"fonts":[{"key":"../../x","data":"d"}]}""")
        val v = Backup.parse(root).v30
        assertEquals(1, v.metas.size); assertEquals(1, v.cards.size); assertEquals(0, v.fonts.size)
    }

    @Test
    fun movedPhotosKeepTheirPlace() {
        val moved = InkDoc(ink.items, ink.look, setOf(7L, 8L)).rephotographed(mapOf(7L to 70L))
        assertEquals(setOf(70L), moved.photos)
        assertEquals(setOf(70L, 8L), moved.gone)
        assertEquals(ink.items[1], moved.items[1])
    }
}
