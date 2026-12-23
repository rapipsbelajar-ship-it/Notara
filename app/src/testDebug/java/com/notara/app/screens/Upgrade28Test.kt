package com.notara.app.screens

import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import com.notara.app.data.InkDoc
import com.notara.app.data.InkSticker
import com.notara.app.data.InkTool
import com.notara.app.data.Migrations
import com.notara.app.data.PinHasher
import com.notara.app.data.Preferences
import com.notara.app.data.ThemeMode
import com.notara.app.finance.FinanceUiPrefs
import com.notara.app.finance.PlusMode
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric

/**
 * v2.9: data dan pengaturan yang ditinggalkan Notara 2.8 dibuka oleh aplikasi 2.9 yang utuh. Databasenya
 * dibuat dengan SQL dari skema 2.8 (bukan lewat Room), diisi di semua tabel, lalu dibandingkan baris per
 * baris setelah semua halaman dibuka. Tanpa SQLCipher, karena pustakanya hanya jalan di HP.
 */
class Upgrade28Test : ScreenshotTest() {
    private val file get() = app.getDatabasePath("pakai28.db")

    private fun rows(): Map<String, List<String>> = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        fun all(sql: String) = db.rawQuery(sql, null).use { c ->
            generateSequence { if (c.moveToNext()) c else null }.map { r ->
                (0 until r.columnCount).joinToString("|") { i -> if (r.getType(i) == Cursor.FIELD_TYPE_BLOB) r.getBlob(i).contentHashCode().toString() else r.getString(i) ?: "null" }
            }.toList()
        }
        all("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' AND name NOT IN ('android_metadata', 'room_master_table')")
            .associateWith { all("SELECT * FROM `$it` ORDER BY 1") }
    }

    override fun setUp() {
        file.parentFile!!.mkdirs(); file.delete()
        val schema = JSONObject(File("schemas/com.notara.app.data.AppDatabase/10.json").readText()).getJSONObject("database")
        val now = System.currentTimeMillis()
        val day = CalendarMath.startOfDay(now)
        val d = 24 * 60 * 60_000L
        val h = 60 * 60_000L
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
            fun put(table: String, vararg v: Any?) = db.execSQL("INSERT INTO $table VALUES (${v.joinToString { "?" }})", v)
            put("notes", 1, "Resep ibu", "# Bahan\n- [x] telur **2 butir**\n- [ ] gula ~~200~~ 150 gr\n> aduk pelan", "Umum", "Rumah", "masak,ibu", 1, now - 9 * d, now - 2 * d, 0)
            put("notes", 2, "Dibuang", "isi lama", "Umum", "", "", 0, now - 9 * d, now - 3 * d, now - 2 * d)
            put("reminders", 1, "Bayar kos", "transfer", day + 40 * d, "MONTHLY", null, 1, now, null, 0, day + 40 * d)
            put("reminders", 2, "Alarm subuh", "", day + 40 * d + 4 * h, "DAILY", 1, 1, now, "content://media/internal/audio/media/7", 1, day + 4 * h)
            put("events", 1, "Wisuda", "bawa kamera", "Aula", day + 9 * h, day + 12 * h, 0, "NONE", 30, 3, null, now, now)
            put("finance_tx", 1, "EXPENSE", 42_000, "Belanja", "GoPay", "", "Indomaret", day + h, "AUTO", 1, "teks notif", "kunci-1", now, now)
            put("finance_tx", 2, "INCOME", 1_500_000, "Gaji", "Bank", "", "", day - d, "MANUAL", 0, "", "", now, now)
            put("budgets", 1, "Belanja", 600_000, now, now)
            put("recurring_tx", 1, "Netflix", "EXPENSE", 54_000, "Hiburan", "Bank", "", "MONTHLY", day + 20 * d, day + 20 * d, 1, 0, 0, 0, 1, 0, now, now)
            put("note_attachments", 1, 1, "foto-lama.enc", "image/jpeg", 800, 600, 12_345, now)
            put("savings_goals", 1, "HP baru", 3_000_000, 0, 1, "MONTHLY", 0, 0, null, 0, now, now)
            put("savings_deposits", 1, 1, 250_000, "awal", now - d, now)
            put("debts", 1, "OWE", "Raka", 100_000, "bensin", now - d, day + 30 * d, 1, null, 0, now, now)
            put("debt_payments", 1, 1, 25_000, "", now, now)
            put("journal_entries", 1, CalendarMath.dayKey(now - d), 4, "Hari baik", now, now)
            put("habits", 1, "Minum air", 0, -1, null, 0, 0, now, now)
            put("habit_checks", 1, 1, CalendarMath.dayKey(now - d), now)
            put("secret_notes", 1, "payload-terenkripsi", now, now, 0)
            put("voice_notes", 1, 1, "rekaman.enc", 4_200, 9_000, now)
            put("subjects", 1, "Kimia", 2, "Bu Ani", 0, now, now)
            put("class_slots", 1, 1, 3, 420, 510, "Lab", now)
            put("school_tasks", 1, 1, "Laporan", "", day + 50 * d, 60, null, 0, 0, now, now)
            put("focus_sessions", 1, 1, now - 5 * h, 25, now - 4 * h, 25, 1, "")
            put("clean_events", 1, now - 12 * d, "START", "")
            put("self_texts", "reason", "biar fokus", now)
            val ink = InkDoc(
                listOf(
                    InkDoc.stroke(InkTool.HIGHLIGHT, 3, 20f, 393, (0..30).map { 60f + it * 5f to 10f }, 1, 0f),
                    InkSticker("00112233445566778899aabbccddeeff", 200f, 60f, 100f, 5f, 2, 393)
                ),
                com.notara.app.data.InkLook.V28
            )
            put("note_ink", 1, com.notara.app.data.NoteInk.of(1, ink).data, 1, "00112233445566778899aabbccddeeff", now)
            put("stickers", "00112233445566778899aabbccddeeff", "image/webp", 256, 256, 1_000, 0, 1, now, now)
            db.version = 10
        }
        // Pengaturan 2.8: tema terang, aksen ke-3, tombol + tengah dimatikan, saldo disembunyikan, PIN aktif.
        val salt = ByteArray(16) { it.toByte() }
        fun b64(b: ByteArray) = android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP)
        app.getSharedPreferences("notara_prefs", Context.MODE_PRIVATE).edit()
            .putString("theme_mode", "LIGHT").putInt("accent_index", 2).putBoolean("glass_blur", true)
            .putString("pin_salt", b64(salt)).putString("pin_hash", b64(PinHasher.pbkdf2("2580", salt, 1_000))).putString("pin_algo", "pbkdf2-sha256")
            .putInt("pin_iterations", 1_000).putInt("pin_length", 4).commit()
        app.getSharedPreferences("notara_finance_ui", Context.MODE_PRIVATE).edit().putBoolean("center_add", false).putBoolean("hide_amounts", true).commit()
        com.notara.app.media.StickerStore.prime("00112233445566778899aabbccddeeff", demoSticker())
        com.notara.app.ui.Motion.infinite = false
    }

    override fun screens() {
        val before = rows()
        assertTrue("semua tabel terisi: ${before.filterValues { it.isEmpty() }.keys}", before.values.all { it.isNotEmpty() })
        val room = Room.databaseBuilder(app, AppDatabase::class.java, file.name).addMigrations(*Migrations.ALL).allowMainThreadQueries().build()
        AppDatabase.useForTests(room)

        // Pengaturan lama terbaca apa adanya.
        val prefs = Preferences(app)
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
        assertEquals(2, prefs.accentIndex)
        assertTrue(prefs.hasPin)
        assertEquals(4, prefs.pinLength)
        assertTrue("PIN 2.8 diterima", prefs.checkPin("2580"))
        assertFalse(prefs.checkPin("1111"))
        assertTrue(FinanceUiPrefs.hideAmounts(app))
        assertEquals("tombol + yang dulu dimatikan tetap mati", PlusMode.HIDDEN, FinanceUiPrefs.plusMode(app))

        // Latar kaca butuh gambar lewat GPU, yang tidak ada di sini.
        prefs.glassBlur = false
        controller = Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java)).setup()
        settle(60)
        photo("naik-01-terkunci")
        assertTrue("layar kunci tampil: ${labels(controller.get())}", labels(controller.get()).any { it == "Notara terkunci" })
        "2580".forEach { tapQuick(controller.get(), it.toString()); settle(2) }
        settle(60)
        // v3.0: pengguna lama tidak dipaksa lewat perkenalan, hanya ditawari satu kartu yang bisa ditutup.
        assertEquals(com.notara.app.data.Setup.OFFER, prefs.setup)
        tap(controller.get(), "Nanti")
        assertTrue("tawaran perkenalan: ${labels(controller.get())}", labels(controller.get()).any { it.startsWith("Mau Notara lebih pas") })
        photo("naik-01b-ditawari")
        assertEquals(1, tap(controller.get(), "Tidak usah"))
        assertEquals(com.notara.app.data.Setup.DONE, prefs.setup)
        listOf(
            "02-hari-ini" to MainActivity.SCREEN_TODAY, "03-catatan" to MainActivity.SCREEN_NOTES, "04-pengingat" to MainActivity.SCREEN_REMINDERS,
            "05-kalender" to MainActivity.SCREEN_CALENDAR, "06-keuangan" to MainActivity.SCREEN_FINANCE, "07-diri" to MainActivity.SCREEN_SELF,
            "08-pengaturan" to MainActivity.SCREEN_SETTINGS
        ).forEach { (name, tab) ->
            controller.newIntent(Intent(app, MainActivity::class.java).putExtra(com.notara.app.finance.FinanceNotifications.EXTRA_OPEN_TAB, tab))
            settle(40)
            photo("naik-$name")
        }
        controller.newIntent(Intent(app, MainActivity::class.java).putExtra(com.notara.app.finance.FinanceNotifications.EXTRA_OPEN_TAB, MainActivity.SCREEN_NOTES))
        settle(40)
        assertEquals("catatan lama ada di daftar: ${labels(controller.get())}", 1, tap(controller.get(), "Resep ibu").coerceAtMost(1))
        settle(60)
        photo("naik-09-isi-catatan")
        back(controller.get())
        controller.pause().stop().destroy()
        settle(20)
        room.close()
        val after = rows()
        (before - "journal_entries").forEach { (table, old) -> assertEquals("tabel $table berubah setelah dibuka 3.1", old, after[table]) }
        // v3.1: jurnal lama pindah utuh ke curhatan, dan tabel lamanya kosong supaya tidak ada salinan yang tertinggal.
        assertTrue("jurnal lama masih tertinggal", after["journal_entries"]!!.isEmpty())
        val page = after["journal_pages"]!!.single()
        assertTrue("jurnal lama pindah: $page", "Hari baik" in page && before["journal_entries"]!!.single().split("|")[1] in page)
        // Tabel 3.0 ada dan kosong; hanya awal siraman tanaman dan hitungan pemakaian yang boleh terisi.
        val added = after.keys - before.keys
        assertTrue("tabel lama hilang: ${before.keys - after.keys}", after.keys.containsAll(before.keys))
        assertEquals(setOf("note_meta", "note_versions", "note_templates", "note_links", "photo_texts", "flashcards", "pdf_docs", "pdf_ink", "personal", "memories", "usage_stats", "fonts", "journal_pages", "mood_logs", "journal_media", "future_letters", "exams", "exam_topics", "grades", "grade_plans"), added)
        (added - setOf("personal", "usage_stats", "journal_pages")).forEach { assertTrue("$it terisi sendiri: ${after[it]}", after[it]!!.isEmpty()) }
    }
}
