package com.notara.app.data

import com.notara.app.backup.AutoBackup
import com.notara.app.backup.AutoBackup.Frequency
import com.notara.app.backup.BackupPrompt
import com.notara.app.backup.BackupPrompt.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** v2.6: ajakan backup di Hari ini. */
class BackupPromptTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun state(
        folder: Boolean = true, password: Boolean = true, freq: Frequency = Frequency.DAILY,
        lastAt: Long = 0L, ok: Boolean = true
    ) = AutoBackup.State(if (folder) "content://x" else null, null, freq, password, lastAt, ok, null)

    @Test
    fun asksUntilFullySetUp() {
        assertEquals(Kind.SETUP, BackupPrompt.kind(state(folder = false, password = false, freq = Frequency.OFF), 0, now))
        assertEquals(Kind.SETUP, BackupPrompt.kind(state(password = false), 0, now))
        assertEquals(Kind.SETUP, BackupPrompt.kind(state(folder = false), 0, now))
        // Folder & kata sandi ada tapi jadwalnya masih mati: tetap belum otomatis.
        assertEquals(Kind.SETUP, BackupPrompt.kind(state(freq = Frequency.OFF), 0, now))
        assertNull(BackupPrompt.kind(state(), 0, now))
    }

    @Test
    fun freshManualBackupIsEnoughForAWeek() {
        assertNull(BackupPrompt.kind(state(freq = Frequency.OFF, lastAt = now - 2 * day), 0, now))
        assertEquals(Kind.SETUP, BackupPrompt.kind(state(freq = Frequency.OFF, lastAt = now - 8 * day), 0, now))
    }

    @Test
    fun failureIsShownAndLaterHidesIt() {
        val failed = state(lastAt = now - day, ok = false)
        assertEquals(Kind.FAILED, BackupPrompt.kind(failed, 0, now))
        assertNull(BackupPrompt.kind(failed, now + 1, now))
        assertEquals(Kind.FAILED, BackupPrompt.kind(failed, now, now))
    }
}
