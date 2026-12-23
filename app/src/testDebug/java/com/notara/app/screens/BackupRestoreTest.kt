package com.notara.app.screens

import androidx.room.Room
import com.notara.app.backup.BackupEngine
import com.notara.app.backup.BackupKey
import com.notara.app.backup.BackupTarget
import com.notara.app.backup.RestoreEngine
import com.notara.app.data.AppDatabase
import com.notara.app.data.BackupCrypto
import com.notara.app.data.FinanceTx
import com.notara.app.data.InkDoc
import com.notara.app.data.InkSticker
import com.notara.app.data.FutureLetter
import com.notara.app.data.JournalMedia
import com.notara.app.data.JournalPage
import com.notara.app.data.MoodLog
import com.notara.app.data.NotaraRepository
import com.notara.app.data.PersonalKeys
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteInk
import com.notara.app.data.Reminder
import com.notara.app.data.Sticker
import com.notara.app.data.VoiceNote
import com.notara.app.media.AttachmentStore
import com.notara.app.media.MediaFiles
import com.notara.app.media.StickerStore
import com.notara.app.media.VoiceStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v2.9: mesin backup dan pemulihan yang asli dengan database Room dan file media sungguhan (di
 * Robolectric): lengkap, sebagian, dan yang paling penting, gagal di tengah tanpa merusak data lama.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupRestoreTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private lateinit var db: AppDatabase
    private val stickerBytes = "RIFFxxxxWEBPstiker".toByteArray()
    private val sticker = StickerStore.keyOf("RIFFxxxxWEBPstiker".toByteArray())

    private fun fresh() {
        // Keystore Android tidak ada di sini; kunci media dipasang langsung. Kunci aslinya hanya bisa diuji di HP.
        com.notara.app.data.LocalKeys::class.java.getDeclaredField("attachmentKeyCache").apply { isAccessible = true }.set(com.notara.app.data.LocalKeys, ByteArray(32) { 7 })
        if (::db.isInitialized) db.close()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        AppDatabase.useForTests(db)
    }

    private fun fill() = runBlocking {
        val a = db.noteDao().insert(Note(title = "Berfoto", content = "**isi** satu"))
        val b = db.noteDao().insert(Note(title = "Bersuara", content = "dua"))
        db.noteDao().insert(Note(title = "Di sampah", content = "tiga", deletedAt = System.currentTimeMillis()))
        listOf("foto-1", "foto-2").forEachIndexed { i, body ->
            val name = "$body.enc"
            MediaFiles.write(app, AttachmentStore.file(app, name)) { it.write(ByteArray(200_000) { k -> (k * (i + 3)).toByte() }) }
            db.attachmentDao().insert(NoteAttachment(noteId = a, fileName = name, mimeType = "image/jpeg", width = 10, height = 10, sizeBytes = 200_000, createdAt = i.toLong()))
        }
        MediaFiles.write(app, VoiceStore.file(app, "suara.enc")) { it.write("rekaman".toByteArray()) }
        db.voiceDao().insert(VoiceNote(noteId = b, fileName = "suara.enc", durationMs = 900, sizeBytes = 7))
        MediaFiles.write(app, StickerStore.file(app, sticker)) { it.write(stickerBytes) }
        db.stickerDao().put(Sticker(sticker, "image/webp", 10, 10, stickerBytes.size.toLong(), animated = false, starred = true))
        db.inkDao().put(NoteInk.of(a, InkDoc(listOf(InkSticker(sticker, 10f, 10f, 80f, 0f, 0, 393)))))
        db.reminderDao().insert(Reminder(title = "Ingat", triggerAt = System.currentTimeMillis() + 90_000_000L, noteId = a))
        db.financeDao().insert(FinanceTx(amount = 12_000, category = "Belanja", wallet = "Tunai"))
        Unit
    }

    private fun target(file: File) = BackupTarget(file.name, { file.outputStream() }, { file.inputStream() })
    private fun key(password: String) = BackupCrypto.newSalt().let { BackupKey(BackupCrypto.deriveKey(password, it, 2_000), it, 2_000) }
    private fun prepare(file: File, password: String?) = runBlocking {
        RestoreEngine.prepare(app, { file.inputStream() }) { salt, n -> password?.let { BackupCrypto.deriveKey(it, salt, n) } }
    }
    private fun state() = runBlocking {
        listOf(
            db.noteDao().getAll().map { it.copy(updatedAt = 0) }, db.attachmentDao().getAll().map { Triple(it.noteId, it.sizeBytes, it.createdAt) },
            db.voiceDao().getAll().map { it.noteId to it.sizeBytes }, db.stickerDao().getAll().map { it.key }, db.financeDao().getAll().map { it.amount },
            db.reminderDao().getAll().map { it.title }
        )
    }
    private fun leftovers() = File(app.filesDir, "restore").exists()

    @Test
    fun fullBackupComesBackOnAnEmptyPhone() {
        for ((name, password) in listOf("a.ntbak" to "rahasia", "a.json" to null)) {
            fresh(); fill()
            val before = state()
            val file = File(app.cacheDir, name)
            val report = runBlocking { BackupEngine.create(app, target(file), password?.let(::key), includeTrash = true) }
            assertTrue(report.complete)
            assertTrue("isi file dibaca ulang setelah ditulis", report.verified)
            assertEquals("Backup lengkap tersimpan", report.headline())

            // HP lain: kosong, tanpa file media.
            fresh()
            listOf(AttachmentStore.file(app, "x").parentFile!!, VoiceStore.file(app, "x").parentFile!!, StickerStore.file(app, "x").parentFile!!).forEach { d -> d.listFiles()?.forEach { it.delete() } }
            runBlocking { RestoreEngine.apply(app, prepare(file, password)!!) }
            assertEquals(before, state())
            val photos = runBlocking { db.attachmentDao().getAll() }.sortedBy { it.createdAt }
            photos.forEachIndexed { i, p -> assertArrayEquals(ByteArray(200_000) { k -> (k * (i + 3)).toByte() }, MediaFiles.open(app, AttachmentStore.file(app, p.fileName))!!.readBytes()) }
            assertArrayEquals(stickerBytes, MediaFiles.open(app, StickerStore.file(app, sticker))!!.readBytes())
            assertFalse(leftovers())
        }
    }

    @Test
    fun missingPhotoIsReportedNotHidden() {
        fresh(); fill()
        AttachmentStore.file(app, "foto-2.enc").writeBytes(ByteArray(50))
        val file = File(app.cacheDir, "sebagian.ntbak")
        val report = runBlocking { BackupEngine.create(app, target(file), key("p"), includeTrash = false) }
        assertFalse(report.complete)
        assertEquals("Backup tersimpan sebagian: 1 foto tidak ikut", report.headline())
        assertEquals(listOf("Berfoto"), report.missing.map { it.owner })
        val prepared = prepare(file, "p")!!
        assertEquals(1, prepared.contents.missing.size)
        assertFalse("tanpa Tempat sampah", prepared.contents.parsed.v28.hasTrash)
        prepared.discard()
        assertFalse(leftovers())
    }

    @Test
    fun failuresNeverTouchTheOldData() {
        fresh(); fill()
        val file = File(app.cacheDir, "utuh.ntbak")
        runBlocking { BackupEngine.create(app, target(file), key("p"), includeTrash = true) }
        runBlocking { db.noteDao().insert(Note(title = "Baru setelah backup", content = "jangan hilang")) }
        val before = state()
        fun mediaNames() = listOf(AttachmentStore.file(app, "x").parentFile!!, VoiceStore.file(app, "x").parentFile!!).flatMap { it.list().orEmpty().toList() }.toSet()
        val files = mediaNames()

        // Sandi salah, file terpotong, dan file yang rusak satu bit: ditolak sebelum menyentuh apa pun.
        val bytes = file.readBytes()
        val cut = File(app.cacheDir, "potong.ntbak").apply { writeBytes(bytes.copyOf(bytes.size - 1_000)) }
        val bad = File(app.cacheDir, "rusak.ntbak").apply { writeBytes(bytes.copyOf().also { it[bytes.size / 2] = (it[bytes.size / 2] + 1).toByte() }) }
        for ((f, pw) in listOf(file to "salah", cut to "p", bad to "p")) {
            try { prepare(f, pw); fail("seharusnya ditolak: ${f.name}") } catch (e: Exception) { println("Ditolak ${f.name}: ${e.javaClass.simpleName}") }
            assertEquals(before, state()); assertEquals(files, mediaNames()); assertFalse(leftovers())
        }
        assertNull("tanpa sandi belum ada yang dibaca", prepare(file, null))

        // Database menolak di tengah transaksi (mis. penyimpanan penuh): semua kembali seperti semula.
        val prepared = prepare(file, "p")!!
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER penuh BEFORE INSERT ON finance_tx BEGIN SELECT RAISE(ABORT, 'penuh'); END")
        try { runBlocking { RestoreEngine.apply(app, prepared) }; fail("seharusnya gagal") } catch (e: Exception) { println("Gagal di tengah: ${e.javaClass.simpleName}") }
        assertEquals(before, state())
        assertEquals("media yang sudah dipindah ikut dibatalkan", files, mediaNames())
        assertFalse(leftovers())
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER penuh")

        // Setelah masalahnya hilang, file yang sama bisa dipulihkan.
        runBlocking { RestoreEngine.apply(app, prepare(file, "p")!!) }
        assertEquals(3, runBlocking { db.noteDao().getAll() }.size)
        assertNotNull(MediaFiles.open(app, AttachmentStore.file(app, runBlocking { db.attachmentDao().getAll() }.first().fileName)))
    }

    @Test
    fun fullStorageWhileWritingFailsLoudly() {
        fresh(); fill()
        val stuck = BackupTarget("penuh.ntbak", {
            object : java.io.OutputStream() {
                var n = 0
                override fun write(b: Int) { if (++n > 100_000) throw IOException("No space left on device") }
                override fun write(b: ByteArray, off: Int, len: Int) { n += len; if (n > 100_000) throw IOException("No space left on device") }
            }
        }, { null })
        try { runBlocking { BackupEngine.create(app, stuck, key("p"), true) }; fail("harus melapor gagal") } catch (e: IOException) { assertTrue(e.message!!.contains("No space")) }
    }

    // ------------------------------------------------------------ v3.1: jurnal

    private fun journal() = runBlocking {
        val d = db.diaryDao()
        listOf(d.pages(), d.logs(), d.letters().map { it.copy(reminderId = null) }, d.media().map { listOf(it.pageId, it.voice, it.durationMs) }, NotaraRepository.get(app).book.value(PersonalKeys.JOURNAL_CAUSES))
    }

    private fun fillJournal() = runBlocking {
        val d = db.diaryDao()
        val a = d.addPage(JournalPage(dayKey = 20261220, at = 1_000, offsetMin = 420, title = "Pagi", text = "**isi** curhatan", format = "x", mood = 2, emotions = "lelah", causes = "tugas,u:Klub", selfNote = "pelan", template = "syukur", favorite = true, locked = true, recall = false, createdAt = 11, updatedAt = 12))
        d.addPage(JournalPage(dayKey = 20261220, at = 2_000, offsetMin = 540, text = "Kedua di hari yang sama", mood = 5, createdAt = 21, updatedAt = 22))
        d.addPage(JournalPage(dayKey = 20261201, at = 3_000, offsetMin = 420, text = "Dibuang", deletedAt = System.currentTimeMillis(), createdAt = 31, updatedAt = 32))
        d.addLog(MoodLog(dayKey = 20261219, at = 500, offsetMin = 420, mood = 1, emotions = "kecewa"))
        MediaFiles.write(app, AttachmentStore.file(app, "curhat.enc")) { it.write(ByteArray(90_000) { k -> (k * 7).toByte() }) }
        MediaFiles.write(app, VoiceStore.file(app, "bisik.enc")) { it.write("bisikan".toByteArray()) }
        d.addMedia(JournalMedia(pageId = a, voice = false, fileName = "curhat.enc", width = 9, height = 8, sizeBytes = 90_000, createdAt = 1))
        d.addMedia(JournalMedia(pageId = a, voice = true, fileName = "bisik.enc", durationMs = 700, sizeBytes = 7, createdAt = 2))
        NotaraRepository.get(app).book.put(PersonalKeys.JOURNAL_CAUSES, "u:Klub")
        NotaraRepository.get(app).diary.saveLetter(FutureLetter(title = "Nanti", text = "halo", openDay = 20300101, createdAt = 0, updatedAt = 0))
        Unit
    }

    @Test
    fun journalTravelsWithItsPhotosAndLetters() {
        for ((name, password) in listOf("j.ntbak" to "rahasia", "j.json" to null)) {
            fresh(); fill(); fillJournal()
            val before = journal()
            val file = File(app.cacheDir, name)
            val report = runBlocking { BackupEngine.create(app, target(file), password?.let(::key), includeTrash = true) }
            assertTrue(report.complete); assertTrue(report.journalIncluded)
            if (password != null) assertFalse("isi jurnal terbaca di file terkunci", String(file.readBytes(), Charsets.ISO_8859_1).contains("curhatan"))
            fresh()
            listOf(AttachmentStore.file(app, "x").parentFile!!, VoiceStore.file(app, "x").parentFile!!).forEach { d -> d.listFiles()?.forEach { it.delete() } }
            runBlocking { RestoreEngine.apply(app, prepare(file, password)!!) }
            assertEquals(before, journal())
            val media = runBlocking { db.diaryDao().media() }
            assertArrayEquals(ByteArray(90_000) { k -> (k * 7).toByte() }, MediaFiles.open(app, AttachmentStore.file(app, media.first { !it.voice }.fileName))!!.readBytes())
            assertArrayEquals("bisikan".toByteArray(), MediaFiles.open(app, VoiceStore.file(app, media.first { it.voice }.fileName))!!.readBytes())
            // Pengingat suratnya terpasang tepat satu, dan tidak menyebut judul atau isinya.
            val letter = runBlocking { db.diaryDao().letters() }.single()
            val ring = runBlocking { db.reminderDao().getAll() }.filter { it.title != "Ingat" }
            assertEquals(listOf(letter.reminderId), ring.map { it.id })
            assertFalse("Nanti" in ring.single().title + ring.single().description || "halo" in ring.single().title + ring.single().description)
            assertFalse(leftovers())
        }
    }

    /** Pemulihan tidak boleh membuat pengingat kebiasaan berbunyi dua kali. */
    @Test
    fun restoredHabitReminderRingsOnce() {
        fresh()
        val repo = NotaraRepository.get(app)
        runBlocking { repo.saveHabit(com.notara.app.data.Habit(name = "Minum air", remindMinutes = 480)) }
        val before = runBlocking { db.reminderDao().getAll() }.size
        assertEquals(1, before)
        val file = File(app.cacheDir, "biasa.ntbak")
        runBlocking { BackupEngine.create(app, target(file), key("p"), includeTrash = true) }
        repeat(2) { runBlocking { RestoreEngine.apply(app, prepare(file, "p")!!) }; assertEquals("pengingat dobel", 1, runBlocking { db.reminderDao().getAll() }.size) }
    }

    @Test
    fun journalStaysOnThePhoneWhenExcluded() {
        fresh(); fill(); fillJournal()
        val file = File(app.cacheDir, "tanpa.json")
        val report = runBlocking { BackupEngine.create(app, target(file), null, includeTrash = true, includeJournal = false) }
        assertFalse(report.journalIncluded); assertTrue(report.complete)
        val text = file.readText()
        listOf("journalPages", "moodLogs", "futureLetters", "curhatan", "u:Klub", "journalPhotos").forEach { assertFalse("$it ikut di file tanpa jurnal", it in text) }
        // Dipulihkan di HP yang sama: jurnalnya tidak disentuh, termasuk foto dan suratnya.
        val before = journal()
        runBlocking { RestoreEngine.apply(app, prepare(file, null)!!) }
        assertEquals(before, journal())
        assertNotNull(MediaFiles.open(app, AttachmentStore.file(app, "curhat.enc")))
        assertNotNull("surat tetap punya pengingat", runBlocking { db.diaryDao().letters() }.single().reminderId)
    }

    /** Backup 3.0 berisi jurnal satu tulisan per hari. */
    @Test
    fun oldJournalBecomesPages() {
        fresh()
        val file = File(app.cacheDir, "lama30.json").apply {
            writeText("""{"app":"Notara","version":11,"notes":[],"reminders":[],"journal":[{"id":1,"dayKey":20261210,"mood":4,"text":"Hari baik","createdAt":5,"updatedAt":6},{"id":2,"dayKey":20261211,"mood":2,"text":""}]}""")
        }
        runBlocking { RestoreEngine.apply(app, prepare(file, null)!!) }
        assertEquals(listOf(20261210 to "Hari baik"), runBlocking { db.diaryDao().pages() }.map { it.dayKey to it.text })
        assertEquals(listOf(20261211 to 2), runBlocking { db.diaryDao().logs() }.map { it.dayKey to it.mood })
    }
}
