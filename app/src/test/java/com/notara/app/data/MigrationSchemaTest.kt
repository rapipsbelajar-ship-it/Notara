package com.notara.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

/**
 * v1.5/1.6: memastikan SQL migrasi 2 -> 3 dan 3 -> 4 sama dengan tabel yang
 * diharapkan Room (schema terbaru yang dibuat KSP saat build). Kalau beda, Room menolak
 * membuka database setelah update dan aplikasi gagal memuat data.
 */
class MigrationSchemaTest {

    private fun schemaFile(version: Int): File? = listOf(
        "schemas/com.notara.app.data.AppDatabase/$version.json",
        "app/schemas/com.notara.app.data.AppDatabase/$version.json"
    ).map { File(it) }.firstOrNull { it.exists() }

    private fun norm(sql: String) = sql.replace(Regex("\\s+"), " ")
        .replace(" )", ")").replace("( ", "(").trim()

    /** Jalankan migrasi pada database palsu dan kumpulkan semua SQL-nya. */
    private fun capture(migration: Migration): List<String> {
        val sql = mutableListOf<String>()
        val db = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL") sql += args[0] as String
            when (method.returnType) {
                java.lang.Boolean.TYPE -> false
                java.lang.Integer.TYPE -> 0
                java.lang.Long.TYPE -> 0L
                // v3.1: migrasi 11 -> 12 juga membaca; di sini tabelnya kosong.
                android.database.Cursor::class.java -> emptyCursor()
                else -> null
            }
        } as SupportSQLiteDatabase
        migration.migrate(db)
        return sql
    }

    private fun emptyCursor() = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(android.database.Cursor::class.java)) { _, method, _ ->
        when (method.returnType) { java.lang.Boolean.TYPE -> false; java.lang.Integer.TYPE -> 0; java.lang.Long.TYPE -> 0L; else -> null }
    }

    /** Schema versi database saat ini (dibuat KSP saat build). */
    private fun currentSchema(): JSONObject? {
        val file = schemaFile(CURRENT_VERSION)
        // Di GitHub Actions (CI=true) schema wajib ada; di mesin lain dilewati bila belum di-build.
        if (System.getenv("CI") == "true") assertTrue("schema $CURRENT_VERSION.json tidak ditemukan", file != null)
        assumeTrue(file != null)
        val database = JSONObject(file!!.readText()).getJSONObject("database")
        assertEquals(CURRENT_VERSION, database.getInt("version"))
        return database
    }

    private fun expectedSql(database: JSONObject, tables: List<String>): Set<String> {
        val entities = database.getJSONArray("entities")
        val all = (0 until entities.length()).map { entities.getJSONObject(it) }
        return tables.flatMap { table ->
            val entity = all.first { it.getString("tableName") == table }
            buildList {
                add(entity.getString("createSql"))
                val indices = entity.optJSONArray("indices")
                if (indices != null) for (i in 0 until indices.length()) add(indices.getJSONObject(i).getString("createSql"))
            }.map { norm(it.replace("\${TABLE_NAME}", table)) }
        }.toSet()
    }

    @Test
    fun migration2to3MatchesRoomSchema() {
        // Tabel finance_tx tidak berubah sejak versi 3, jadi dicek terhadap schema terbaru.
        val database = currentSchema() ?: return
        val actual = capture(Migrations.MIGRATION_2_3).map(::norm)
        val expected = expectedSql(database, listOf("finance_tx"))
        assertEquals(expected.size, actual.size)
        assertEquals(expected, actual.toSet())
    }

    @Test
    fun migration3to4MatchesRoomSchema() {
        val database = currentSchema() ?: return
        val actual = capture(Migrations.MIGRATION_3_4).map(::norm)
        val expected = expectedSql(database, listOf("budgets", "recurring_tx", "note_attachments"))
        assertEquals(expected.size, actual.size)
        assertEquals(expected, actual.toSet())
    }

    @Test
    fun migration4to5MatchesRoomSchema() {
        val database = currentSchema() ?: return
        val actual = capture(Migrations.MIGRATION_4_5).map(::norm)
        val expected = expectedSql(database, listOf("savings_goals", "savings_deposits", "debts", "debt_payments"))
        assertEquals(expected.size, actual.size)
        assertEquals(expected, actual.toSet())
    }

    @Test
    fun migration5to6MatchesRoomSchema() {
        val database = currentSchema() ?: return
        val actual = capture(Migrations.MIGRATION_5_6).map(::norm)
        // Kolom deletedAt di secret_notes baru ada sejak versi 10 (lihat migrasi 9 -> 10).
        val expected = expectedSql(
            database,
            listOf("journal_entries", "habits", "habit_checks", "secret_notes", "voice_notes")
        ).map { it.replace(", `deletedAt` INTEGER NOT NULL DEFAULT 0", "") }.toSet()
        assertEquals(expected.size, actual.size)
        assertEquals(expected, actual.toSet())
    }

    @Test
    fun migration6to7MatchesRoomSchema() {
        val database = currentSchema() ?: return
        val all = capture(Migrations.MIGRATION_6_7).map(::norm)
        val alter = all.filter { it.startsWith("ALTER TABLE") }
        assertEquals(listOf("ALTER TABLE `reminders` ADD COLUMN `soundUri` TEXT"), alter)
        val actual = all - alter.toSet()
        val expected = expectedSql(
            database,
            listOf("subjects", "class_slots", "school_tasks", "focus_sessions", "clean_events", "self_texts")
        )
        assertEquals(expected.size, actual.size)
        assertEquals(expected, actual.toSet())
        // Kolom baru di tabel pengingat: TEXT, boleh kosong, tanpa nilai bawaan.
        val entities = database.getJSONArray("entities")
        val reminders = (0 until entities.length()).map { entities.getJSONObject(it) }
            .first { it.getString("tableName") == "reminders" }
        val fields = reminders.getJSONArray("fields")
        val sound = (0 until fields.length()).map { fields.getJSONObject(it) }.first { it.getString("columnName") == "soundUri" }
        assertEquals("TEXT", sound.getString("affinity"))
        assertEquals(false, sound.getBoolean("notNull"))
        assertTrue(!sound.has("defaultValue"))
    }

    @Test
    fun migration7to8MatchesRoomSchema() {
        val database = currentSchema() ?: return
        val all = capture(Migrations.MIGRATION_7_8).map(::norm)
        assertEquals(listOf("ALTER TABLE `reminders` ADD COLUMN `alarm` INTEGER NOT NULL DEFAULT 0"), all)
        val entities = database.getJSONArray("entities")
        val reminders = (0 until entities.length()).map { entities.getJSONObject(it) }
            .first { it.getString("tableName") == "reminders" }
        val fields = reminders.getJSONArray("fields")
        val alarm = (0 until fields.length()).map { fields.getJSONObject(it) }.first { it.getString("columnName") == "alarm" }
        assertEquals("INTEGER", alarm.getString("affinity"))
        assertEquals(true, alarm.getBoolean("notNull"))
        assertEquals("0", alarm.getString("defaultValue"))
    }

    @Test
    fun migration8to9MatchesRoomSchema() {
        val database = currentSchema() ?: return
        val all = capture(Migrations.MIGRATION_8_9).map(::norm)
        assertEquals("ALTER TABLE `reminders` ADD COLUMN `anchorAt` INTEGER NOT NULL DEFAULT 0", all.first())
        // Selain kolom baru, hanya mengisi titik awal pengingat setoran tabungan.
        assertEquals(2, all.size)
        assertTrue(all[1].startsWith("UPDATE `reminders` SET `anchorAt`"))
        val entities = database.getJSONArray("entities")
        val reminders = (0 until entities.length()).map { entities.getJSONObject(it) }
            .first { it.getString("tableName") == "reminders" }
        val fields = reminders.getJSONArray("fields")
        val anchor = (0 until fields.length()).map { fields.getJSONObject(it) }.first { it.getString("columnName") == "anchorAt" }
        assertEquals("INTEGER", anchor.getString("affinity"))
        assertEquals(true, anchor.getBoolean("notNull"))
        assertEquals("0", anchor.getString("defaultValue"))
    }

    @Test
    fun migration9to10MatchesRoomSchema() {
        val database = currentSchema() ?: return
        val all = capture(Migrations.MIGRATION_9_10).map(::norm)
        val alter = all.filter { it.startsWith("ALTER TABLE") }
        assertEquals(
            listOf("notes", "secret_notes").map { "ALTER TABLE `$it` ADD COLUMN `deletedAt` INTEGER NOT NULL DEFAULT 0" },
            alter
        )
        val actual = all - alter.toSet()
        val expected = expectedSql(database, listOf("note_ink", "stickers"))
        assertEquals(expected, actual.toSet())
        assertEquals(expected.size, actual.size)
    }

    @Test
    fun migrationsChainToCurrentVersion() {
        val versions = Migrations.ALL.map { it.startVersion to it.endVersion }
        assertEquals(listOf(1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 9, 9 to 10, 10 to 11, 11 to 12, 12 to 13), versions)
    }

    /** v3.0: hanya tabel baru, dan semuanya sama persis dengan yang diharapkan Room. */
    @Test
    fun migration10to11MatchesRoomSchema() {
        val all = capture(Migrations.MIGRATION_10_11).map(::norm)
        assertTrue(all.none { it.startsWith("ALTER") || it.startsWith("DROP") || it.startsWith("DELETE") || it.startsWith("UPDATE") })
        val database = currentSchema() ?: return
        val expected = expectedSql(
            database,
            listOf(
                "note_meta", "note_versions", "note_templates", "note_links", "photo_texts", "flashcards", "pdf_docs", "pdf_ink", "personal",
                "memories", "usage_stats", "fonts"
            )
        )
        assertEquals(expected.size, all.size)
        assertEquals(expected, all.toSet())
    }

    /** v3.1: tabel jurnal baru sama dengan yang diharapkan Room, dan satu-satunya yang dikosongkan adalah tabel lamanya. */
    @Test
    fun migration11to12MatchesRoomSchema() {
        val all = capture(Migrations.MIGRATION_11_12).map(::norm)
        assertTrue(all.none { it.startsWith("ALTER") || it.startsWith("DROP") || it.startsWith("UPDATE") })
        assertEquals(listOf("DELETE FROM `journal_entries`"), all.filter { it.startsWith("DELETE") })
        val made = all.filter { it.startsWith("CREATE") }
        val database = currentSchema() ?: return
        val expected = expectedSql(database, listOf("journal_pages", "mood_logs", "journal_media", "future_letters"))
        assertEquals(expected.size, made.size)
        assertEquals(expected, made.toSet())
    }

    /** v3.2: nilai dan ujian. Hanya membuat tabel baru, dan sama persis dengan yang diharapkan Room. */
    @Test
    fun migration12to13MatchesRoomSchema() {
        val all = capture(Migrations.MIGRATION_12_13).map(::norm)
        assertTrue(all.all { it.startsWith("CREATE ") })
        val database = currentSchema() ?: return
        val expected = expectedSql(database, listOf("exams", "exam_topics", "grades", "grade_plans"))
        assertEquals(expected.size, all.size)
        assertEquals(expected, all.toSet())
    }

    private companion object {
        const val CURRENT_VERSION = 13
    }
}
