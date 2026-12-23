package com.notara.app.screens

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.notara.app.data.AppDatabase
import com.notara.app.data.InkDoc
import com.notara.app.data.InkSticker
import com.notara.app.data.Migrations
import com.notara.app.data.NoteInk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** v2.8: database 2.7 (versi 9) sungguhan dinaikkan ke versi 10 lewat Room; datanya harus utuh. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationRealTest {
    @Test
    fun version9KeepsAllNotes() {
        val app = RuntimeEnvironment.getApplication()
        val file = app.getDatabasePath("lama.db").apply { parentFile!!.mkdirs(); delete() }
        val schema = JSONObject(File("schemas/com.notara.app.data.AppDatabase/9.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val idx = e.optJSONArray("indices") ?: continue
                for (k in 0 until idx.length()) db.execSQL(idx.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO notes VALUES (7, 'Lama', '**tebal**\n- [ ] beli', 'Pribadi', 'Rumah', 'a,b', 1, 10, 20)")
            db.execSQL("INSERT INTO reminders (id, title, description, triggerAt, repeat, noteId, enabled, createdAt) VALUES (3, 'Ingat', '', 5, 'NONE', 7, 1, 1)")
            db.execSQL("INSERT INTO note_attachments VALUES (4, 7, 'foto.enc', 'image/jpeg', 10, 20, 30, 40)")
            db.execSQL("INSERT INTO secret_notes VALUES (9, 'rahasia', 1, 2)")
            db.version = 9
        }
        val room = Room.databaseBuilder(app, AppDatabase::class.java, "lama.db").addMigrations(*Migrations.ALL).allowMainThreadQueries().build()
        runBlocking {
            val n = room.noteDao().observeAll().first().single()
            assertEquals("Lama", n.title)
            assertEquals("**tebal**\n- [ ] beli", n.content)
            assertEquals(listOf("a", "b"), n.tagList)
            assertEquals(true, n.pinned)
            assertEquals(0L, n.deletedAt)
            assertEquals(7L, room.reminderDao().getAll().single().noteId)
            assertEquals("foto.enc", room.attachmentDao().getForNote(7).single().fileName)
            assertEquals("rahasia", room.secretDao().getAll().single().payload)
            assertNull(room.inkDao().get(7))
            // Tabel baru langsung bisa dipakai, dan ikut terhapus bersama catatannya.
            val doc = InkDoc(listOf(InkSticker("abcd", 1f, 2f, 90f, 0f, 0, 393)))
            room.inkDao().put(NoteInk.of(7, doc))
            assertEquals(doc, room.inkDao().get(7)!!.doc())
            assertEquals(1, room.noteDao().search("tebal").first().size)
            room.noteDao().setDeleted(7, 99)
            assertEquals(0, room.noteDao().search("tebal").first().size)
            assertEquals(0, room.noteDao().observeAll().first().size)
            assertEquals(1, room.noteDao().observeTrash().first().size)
            room.noteDao().delete(room.noteDao().getById(7)!!)
            assertNull(room.inkDao().get(7))
        }
        room.close()
    }

    /** v3.1: jurnal 3.0 (satu tulisan per hari) pindah ke curhatan tanpa ada yang hilang, dan database lain tidak berubah. */
    @Test
    fun version11MovesEveryJournalDay() {
        val app = RuntimeEnvironment.getApplication()
        val file = app.getDatabasePath("jurnal30.db").apply { parentFile!!.mkdirs(); delete() }
        val schema = JSONObject(File("schemas/com.notara.app.data.AppDatabase/11.json").readText()).getJSONObject("database")
        val texts = mapOf(
            20250131 to "Hari ini *biasa* saja\n# bukan judul\n- [ ] bukan daftar\n\n  spasi depan", 20250201 to "\uD83C\uDF31 emoji & \"kutip\" 100% 'aman'; DROP TABLE notes",
            20260228 to "x".repeat(40_000), 20261222 to "Kemarin."
        )
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                val idx = e.optJSONArray("indices") ?: continue
                for (k in 0 until idx.length()) db.execSQL(idx.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            var id = 1
            texts.forEach { (day, text) -> db.execSQL("INSERT INTO journal_entries VALUES (?, ?, ?, ?, ?, ?)", arrayOf<Any>(id, day, id % 5 + 1, text, 1_000L * id, 2_000L * id)); id++ }
            // Hanya suasana hati, dan baris kosong yang memang tidak berisi apa pun.
            db.execSQL("INSERT INTO journal_entries VALUES (50, 20261220, 2, '', 5, 6)")
            db.execSQL("INSERT INTO journal_entries VALUES (51, 20261221, 0, '   ', 5, 6)")
            db.execSQL("INSERT INTO personal VALUES ('profile', 'name=Dera', 9)")
            db.version = 11
        }
        val room = Room.databaseBuilder(app, AppDatabase::class.java, "jurnal30.db").addMigrations(*Migrations.ALL).allowMainThreadQueries().build()
        runBlocking {
            val pages = room.diaryDao().pages()
            assertEquals(texts.keys, pages.map { it.dayKey }.toSet())
            pages.forEachIndexed { i, p ->
                assertEquals("tulisan ${p.dayKey} berubah", texts[p.dayKey], com.notara.app.data.RichText.parse(p.text).text)
                assertEquals((i + 1) % 5 + 1, p.mood); assertEquals(1_000L * (i + 1), p.createdAt); assertEquals(false, p.locked); assertEquals(0L, p.deletedAt)
            }
            assertEquals(listOf(20261220 to 2), room.diaryDao().logs().map { it.dayKey to it.mood })
            room.openHelper.readableDatabase.query("SELECT COUNT(*) FROM journal_entries").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            room.openHelper.readableDatabase.query("SELECT value FROM personal WHERE `key` = 'profile'").use { it.moveToFirst(); assertEquals("name=Dera", it.getString(0)) }
            // Curhatan baru di hari yang sama tidak menimpa yang lama.
            room.diaryDao().addPage(com.notara.app.data.JournalPage(dayKey = 20261222, at = 9, offsetMin = 420, text = "Kedua", createdAt = 77, updatedAt = 77))
            assertEquals(2, room.diaryDao().pagesOn(20261222).size)
        }
        room.close()
    }
}
