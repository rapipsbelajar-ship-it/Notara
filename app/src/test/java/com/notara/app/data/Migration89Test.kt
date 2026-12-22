package com.notara.app.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * v2.6: update dari 2.5 di SQLite sungguhan. Database versi 8 dibuat dari schema 2.5 yang
 * tersimpan, diisi, lalu dibuka Room versi 9: data harus utuh dan schema harus cocok
 * (Room menolak membuka bila tidak).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class Migration89Test {

    private fun schema8(): JSONObject = listOf("schemas", "app/schemas")
        .map { File("$it/com.notara.app.data.AppDatabase/8.json") }.first { it.exists() }
        .let { JSONObject(it.readText()).getJSONObject("database") }

    @Test
    fun dataFrom25SurvivesUpdate() {
        val app = RuntimeEnvironment.getApplication()
        val name = "update25.db"
        val file = app.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            val schema = schema8()
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val e = entities.getJSONObject(i)
                val table = e.getString("tableName")
                db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                e.optJSONArray("indices")?.let { ix ->
                    for (k in 0 until ix.length()) db.execSQL(ix.getJSONObject(k).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            fun reminder(id: Long, title: String, at: Long, repeat: String, alarm: Int) = db.insertOrThrow("reminders", null, ContentValues().apply {
                put("id", id); put("title", title); put("description", "ket"); put("triggerAt", at)
                put("repeat", repeat); put("enabled", 1); put("createdAt", 7L); put("alarm", alarm)
            })
            reminder(1, "Bayar kos", 1_000L, "MONTHLY", 1)
            reminder(2, "Sekali", 2_000L, "NONE", 0)
            reminder(3, "Setor tabungan", 3_000L, "MONTHLY", 0)
            db.execSQL(goalInsert(schema))
            db.version = 8
        }
        val room = Room.databaseBuilder(app, AppDatabase::class.java, name)
            .addMigrations(*Migrations.ALL).allowMainThreadQueries().build()
        try {
            val rows = runBlocking { room.reminderDao().getAll() }.associateBy { it.id }
            assertEquals(3, rows.size)
            assertEquals(Reminder(1, "Bayar kos", "ket", 1_000L, "MONTHLY", null, true, 7L, null, true, 0L), rows[1])
            assertEquals(0L, rows.getValue(2).anchorAt)
            // Tanggal asli pengingat tabungan diambil dari targetnya.
            assertEquals(500L, rows.getValue(3).anchorAt)
            assertEquals(3_000L, rows.getValue(3).triggerAt)
        } finally {
            room.close()
        }
    }

    /** Satu target tabungan minimal: semua kolom wajib diisi 0 / teks kosong. */
    private fun goalInsert(schema: JSONObject): String {
        val entities = schema.getJSONArray("entities")
        val goal = (0 until entities.length()).map { entities.getJSONObject(it) }.first { it.getString("tableName") == "savings_goals" }
        val fields = goal.getJSONArray("fields")
        val known = mapOf("id" to "1", "name" to "'Laptop'", "remindAt" to "500", "remindRepeat" to "'MONTHLY'", "reminderId" to "3")
        val cols = (0 until fields.length()).map { fields.getJSONObject(it) }.filter { it.optBoolean("notNull") || it.getString("columnName") in known }
        return "INSERT INTO savings_goals (" + cols.joinToString { "`" + it.getString("columnName") + "`" } + ") VALUES (" +
            cols.joinToString { known[it.getString("columnName")] ?: if (it.getString("affinity") == "TEXT") "''" else "0" } + ")"
    }
}
