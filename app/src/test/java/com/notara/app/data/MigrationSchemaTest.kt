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
 * v1.5: memastikan SQL migrasi 2 -> 3 sama dengan tabel yang diharapkan Room
 * (schema 3.json yang dibuat KSP saat build). Kalau beda, Room menolak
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
                else -> null
            }
        } as SupportSQLiteDatabase
        migration.migrate(db)
        return sql
    }

    @Test
    fun migration2to3MatchesRoomSchema() {
        val file = schemaFile(3)
        // Di GitHub Actions (CI=true) schema wajib ada; di mesin lain dilewati bila belum di-build.
        if (System.getenv("CI") == "true") assertTrue("schema 3.json tidak ditemukan", file != null)
        assumeTrue(file != null)

        val database = JSONObject(file!!.readText()).getJSONObject("database")
        assertEquals(3, database.getInt("version"))
        val entities = database.getJSONArray("entities")
        val finance = (0 until entities.length()).map { entities.getJSONObject(it) }
            .first { it.getString("tableName") == "finance_tx" }

        val expected = buildList {
            add(finance.getString("createSql"))
            val indices = finance.optJSONArray("indices")
            if (indices != null) for (i in 0 until indices.length()) add(indices.getJSONObject(i).getString("createSql"))
        }.map { norm(it.replace("\${TABLE_NAME}", "finance_tx")) }

        val actual = capture(Migrations.MIGRATION_2_3).map(::norm)
        assertEquals(expected.size, actual.size)
        assertEquals(expected.toSet(), actual.toSet())
    }

    @Test
    fun migrationsChainToCurrentVersion() {
        val versions = Migrations.ALL.map { it.startVersion to it.endVersion }
        assertEquals(listOf(1 to 2, 2 to 3), versions)
    }
}
