package com.notara.app.backup

/**
 * v2.6: kapan Hari ini mengajak menyiapkan backup (murni, diuji unit test).
 * Backup otomatis butuh folder dan kata sandi dari pengguna, jadi tanpa ajakan ini
 * banyak yang tidak sadar datanya belum pernah dicadangkan.
 */
object BackupPrompt {
    enum class Kind { SETUP, FAILED, PARTIAL }

    private const val DAY = 24L * 60 * 60 * 1000
    const val SNOOZE_LATER = 3 * DAY
    /** Pengguna sengaja mematikan backup lewat Pengaturan. */
    const val SNOOZE_TURNED_OFF = 30 * DAY
    /** Tanpa jadwal pun tidak diajak selama backup manual terakhir masih baru. */
    const val MANUAL_FRESH = 7 * DAY

    fun kind(state: AutoBackup.State, snoozedUntil: Long, now: Long): Kind? {
        if (now < snoozedUntil) return null
        val configured = state.treeUri != null && state.hasPassword
        return when {
            configured && state.lastAt > 0L && !state.lastOk -> Kind.FAILED
            configured && state.lastMissing != null && !state.missingSeen -> Kind.PARTIAL
            configured && state.frequency != AutoBackup.Frequency.OFF -> null
            configured && state.lastAt > 0L && now - state.lastAt < MANUAL_FRESH -> null
            else -> Kind.SETUP
        }
    }
}
