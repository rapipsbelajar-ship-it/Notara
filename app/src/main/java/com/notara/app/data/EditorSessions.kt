package com.notara.app.data

import android.content.Context

/**
 * v2.9: catatan baru mana yang dibuat oleh sesi editor mana. Disimpan di HP supaya halaman yang
 * dibuka lagi setelah aplikasi ditutup sistem melanjutkan catatan yang sama, bukan membuat kembarannya.
 */
class EditorSessions(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("notara_editor", Context.MODE_PRIVATE)

    fun get(session: Long): Long = prefs.getLong(session.toString(), 0L)

    fun put(session: Long, noteId: Long) {
        val editor = prefs.edit()
        // Hanya sesi terakhir yang masih bisa dibuka lagi.
        if (prefs.all.size > 8) editor.clear()
        editor.putLong(session.toString(), noteId).apply()
    }

    fun remove(session: Long) = prefs.edit().remove(session.toString()).apply()
}
