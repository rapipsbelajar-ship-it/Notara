package com.notara.app.data

import com.notara.app.backup.BackupArchive
import com.notara.app.backup.BackupReader
import com.notara.app.backup.BackupCounts
import com.notara.app.backup.MediaKind
import com.notara.app.backup.MissingMedia
import com.notara.app.backup.NotBackupException
import com.notara.app.backup.missingText
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.util.Random

class BackupArchiveTest {
    private val sticker = Sticker("0123456789abcdef0123456789abcdef", "image/webp", 512, 512, 3, animated = true, starred = true, usedAt = 5, createdAt = 4)
    private val content = Backup.Content(
        notes = listOf(Note(id = 1, title = "Foto \"kutip\" \\ / é 🌿", content = "isi\nbaris\t- [ ] satu\u2028", createdAt = 1, updatedAt = 2)),
        reminders = listOf(Reminder(id = 3, title = "r", triggerAt = 1, noteId = 2, createdAt = 1)),
        trash = listOf(Note(id = 2, title = "Dihapus", content = "isi", createdAt = 1, updatedAt = 2, deletedAt = 99)),
        inks = listOf(Backup28.Ink(1, "ink1|a")),
        extras = Backup20.Extras(secretNotes = listOf(SecretNote(id = 2, payload = "abcd")), vault = Backup20.VaultMeta("00ff", "beef", 1000)),
        photos = listOf(NoteAttachment(id = 10, noteId = 1, fileName = "a.enc", width = 4, height = 3, createdAt = 5), NoteAttachment(id = 11, noteId = 2, fileName = "b.enc"), NoteAttachment(id = 12, noteId = 1, fileName = "rusak.enc")),
        voices = listOf(VoiceNote(id = 10, noteId = 1, fileName = "x.enc", durationMs = 1200)),
        stickers = listOf(sticker)
    )
    private fun media(kind: MediaKind, id: String): ByteArray? =
        if (id == "12") null else "$kind-$id".toByteArray().let { b -> ByteArray(70_000) { b[it % b.size] } }

    private fun check(c: com.notara.app.backup.BackupContents, staged: Staged) {
        assertEquals(content.notes, c.parsed.notes)
        assertEquals(content.trash, c.parsed.v28.trash)
        assertEquals(2L, c.parsed.reminders.single().noteId)
        assertEquals(content.inks, c.parsed.v28.inks)
        assertEquals("abcd", c.parsed.extras.secretNotes.single().payload)
        assertEquals("00ff", c.parsed.extras.vault?.saltHex)
        // Foto dan suara dengan nomor sama tidak tertukar; yang rusak tidak ikut.
        assertEquals(listOf(10L, 11L), c.parsed.attachments.map { it.meta.id })
        assertArrayEquals(media(MediaKind.PHOTO, "10"), staged.files[c.parsed.attachments[0].data.toInt()])
        assertArrayEquals(media(MediaKind.PHOTO, "11"), staged.files[c.parsed.attachments[1].data.toInt()])
        assertArrayEquals(media(MediaKind.VOICE, "10"), staged.files[c.parsed.voices!!.single().data.toInt()])
        assertArrayEquals(media(MediaKind.STICKER, sticker.key), staged.files[c.parsed.v28.stickers.single().data.toInt()])
        assertEquals(sticker, c.parsed.v28.stickers.single().meta)
        assertEquals(4, staged.files.size)
    }

    @Test
    fun archiveRoundTripAndReportsWhatIsMissing() {
        val missing = mutableListOf<MissingMedia>()
        val file = sealed(content, "pw", missing, ::media)
        assertEquals(listOf(MissingMedia(MediaKind.PHOTO, "12", "")), missing)
        val staged = Staged()
        val c = read(file, "pw", staged)!!
        check(c, staged)
        assertEquals(missing, c.missing)
        assertTrue(c.encrypted)
        assertEquals(1, c.counts[BackupCounts.TRASH])
    }

    @Test
    fun jsonExportAndOldEncryptedFileGiveTheSameData() {
        val json = jsonOf(content, ::media)
        assertTrue(json.contains("\"version\":9"))
        for (file in listOf(json.toByteArray(), oldSealed(json, "pw"))) {
            val staged = Staged()
            check(read(file, "pw", staged)!!, staged)
        }
    }

    @Test
    fun trashCanBeLeftOut() {
        val noTrash = Backup.Content(notes = content.notes, trash = null)
        for (file in listOf(sealed(noTrash, "pw"), jsonOf(noTrash).toByteArray())) {
            val c = read(file, "pw")!!
            assertFalse(c.parsed.v28.hasTrash)
            assertFalse(c.parsed.hasAttachments)
        }
    }

    @Test
    fun wrongFilesNeverLookLikeAnEmptyBackup() {
        // 2.8 menerima JSON apa pun dan mengosongkan data.
        for (text in listOf("{}", "{\"nama\":\"x\"}", "{\"app\":\"Lain\",\"notes\":[]}", "[1]", "halo", " ", "PK\u0003\u0004", "{\"app\":\"Notara\",\"version\":99,\"notes\":[]}")) {
            assertThrows(text, NotBackupException::class.java) { read(text.toByteArray()) }
        }
        assertThrows(NotBackupException::class.java) { read(ByteArray(0)) }
    }

    @Test
    fun cutOrChangedFilesAreRejected() {
        val json = jsonOf(content, ::media).toByteArray()
        for (n in listOf(20, 200, json.size / 2, json.size - 2)) {
            assertThrows("potong $n", BackupCrypto.DamagedException::class.java) { read(json.copyOf(n)) }
        }
        val old = oldSealed(String(json), "pw")
        val new = sealed(content, "pw", media = ::media)
        for (file in listOf(old, new)) {
            for (n in listOf(30, file.size / 2, file.size - 1)) assertThrows("potong $n", Exception::class.java) { read(file.copyOf(n), "pw") }
            val bad = file.copyOf().also { it[file.size / 2] = (it[file.size / 2].toInt() xor 8).toByte() }
            assertThrows(BackupCrypto.DamagedException::class.java) { read(bad, "pw") }
            assertThrows(BackupCrypto.WrongPasswordException::class.java) { read(file, "lain") }
            assertEquals(null, read(file, null))
        }
    }

    @Test
    fun oldAndroidEscapedBase64IsAccepted() {
        // org.json Android menulis "/" sebagai "\/" dan bisa menyisipkan baris baru.
        val json = """{"app":"Notara","version":4,"notes":[{"id":1,"title":"a"}],"attachments":[{"data":"\/\/8A\nAQ\u003d\u003d","id":1,"noteId":1,"x":{"data":"bukan media"}}]}"""
        val staged = Staged()
        val c = read(json.toByteArray(), staged = staged)!!
        assertArrayEquals(byteArrayOf(-1, -1, 0, 1), staged.files.single())
        assertEquals(1, c.parsed.attachments.size)
    }

    /** Isi acak yang dibuat sambil dibaca: yang diuji memori, bukan disk. */
    private class Noise(private val size: Long, seed: Long) : InputStream() {
        private val block = ByteArray(8192).also { Random(seed).nextBytes(it) }
        private var at = 0L
        override fun read(): Int = if (at >= size) -1 else block[(at++ % block.size).toInt()].toInt() and 0xFF
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (at >= size) return -1
            val from = (at % block.size).toInt()
            val n = minOf(len.toLong(), size - at, (block.size - from).toLong()).toInt()
            System.arraycopy(block, from, b, off, n)
            at += n
            return n
        }
    }

    /** Backup jauh lebih besar dari memori aplikasi: ditulis dan dibaca bersamaan lewat pipa. */
    @Test
    fun backupBiggerThanMemoryStreams() {
        val each = (System.getProperty("notara.backup.mb") ?: "24").toLong() shl 20
        val photos = (1L..8L).map { NoteAttachment(id = it, noteId = 1, fileName = "$it") }
        val big = Backup.Content(notes = content.notes, photos = photos)
        val pipeIn = java.io.PipedInputStream(1 shl 17)
        val pipeOut: OutputStream = java.io.PipedOutputStream(pipeIn)
        val salt = BackupCrypto.newSalt()
        val key = BackupCrypto.deriveKey("pw", salt, TEST_ITERATIONS)
        var failure: Throwable? = null
        val writer = Thread {
            try {
                BackupCrypto.sealing(pipeOut, key, salt, TEST_ITERATIONS).use { s -> BackupArchive.write(s, big, { _, id -> Noise(each, id.toLong()) }) }
            } catch (e: Throwable) { failure = e }
        }.apply { start() }
        var total = 0L
        val c = BackupReader.read(pipeIn, { _, _ -> key }) { _, input ->
            val b = ByteArray(64 * 1024)
            while (true) { val n = input.read(b); if (n < 0) break; total += n }
            "x"
        }!!
        writer.join()
        assertEquals(null, failure)
        assertEquals(8 * each, total)
        assertEquals(8, c.parsed.attachments.size)
    }

    @Test
    fun missingTextReadsNaturally() {
        val m = listOf(MissingMedia(MediaKind.PHOTO, "1", ""), MissingMedia(MediaKind.PHOTO, "2", ""), MissingMedia(MediaKind.VOICE, "1", ""))
        assertEquals("2 foto dan 1 rekaman suara", missingText(m))
        assertEquals("1 stiker", missingText(listOf(MissingMedia(MediaKind.STICKER, "1", ""))))
    }
}
