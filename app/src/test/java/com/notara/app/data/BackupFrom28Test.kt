package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.9: dua file di resources dibuat dengan kode backup Notara 2.8 yang asli (Backup.write dan
 * BackupCrypto.encryptingStream dari cabang 2.8), bukan tiruannya. Isinya harus terbaca utuh.
 */
class BackupFrom28Test {
    private fun file(name: String) = javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }

    @Test
    fun realFilesFrom28RestoreInFull() {
        for ((name, password) in listOf("backup28.json" to null, "backup28.ntbak" to "sandi lama 28")) {
            val staged = Staged()
            val c = read(file(name), password, staged)!!
            val p = c.parsed
            assertEquals(name, password != null, c.encrypted)
            assertEquals(listOf("Resep ibu", "Emoji & \"kutip\" / garis"), p.notes.map { it.title })
            assertEquals("# Bahan\n- [x] telur **2 butir**\n- [ ] gula", p.notes[0].content)
            assertEquals("baris 1\nbaris 2 \uD83C\uDF31", p.notes[1].content)
            assertTrue(p.notes[0].pinned)
            assertEquals(listOf("Dibuang"), p.v28.trash.map { it.title })
            assertEquals(11L, p.reminders.single().noteId)
            assertEquals("Wisuda", p.events.single().title)
            assertEquals(listOf(42_000L, 1_500_000L), p.finance.map { it.amount })
            assertEquals(600_000L, p.budgets.single().monthlyLimit)
            assertEquals("Netflix", p.recurring.single().name)
            assertEquals(250_000L, p.deposits.single().amount)
            assertEquals(25_000L, p.payments.single().amount)
            assertEquals("Hari baik", p.extras.journal.single().text)
            assertEquals(1, p.extras.habitChecks.size)
            assertEquals("Kimia", p.extras.v21.subjects.single().name)
            val ink = InkDoc.decode(p.v28.inks.single().data)
            assertEquals(2, ink.items.size)
            assertEquals("coretan lama tetap memakai ukuran huruf 2.8", InkLook.V28, ink.look)
            // Foto yang dulu dilewati diam-diam oleh 2.8 memang tidak ada di filenya; sisanya utuh.
            assertEquals(1, p.attachments.size)
            assertEquals(setOf("foto-1", "suara", "stiker!"), staged.files.map { String(it) }.toSet())
        }
        assertFalse(file("backup28.ntbak").contentEquals(file("backup28.json")))
    }
}
