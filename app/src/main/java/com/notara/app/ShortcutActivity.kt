package com.notara.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * v3.2: perantara tanpa tampilan untuk pilihan yang muncul saat ikon Notara ditahan. Android mengosongkan tugas yang
 * dibuka pintasan, jadi activity ini punya tugasnya sendiri, lalu meneruskan ke Notara yang mungkin sedang terbuka.
 * Kunci aplikasi tetap berlaku: tindakannya baru dijalankan setelah kunci dibuka.
 */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        when (intent?.action) {
            JOURNAL -> open.putExtra(MainActivity.EXTRA_QUICK_ADD, MainActivity.QUICK_JOURNAL)
            NOTE -> open.putExtra(MainActivity.EXTRA_OPEN_NOTE, -1L)
            EXPENSE -> open.putExtra(MainActivity.EXTRA_QUICK_ADD, "EXPENSE")
        }
        runCatching { startActivity(open) }.onFailure { CrashReporter.logError(this, "Pintasan ikon gagal dibuka", it) }
        finish()
    }

    companion object {
        const val JOURNAL = "com.notara.app.shortcut.JOURNAL"
        const val NOTE = "com.notara.app.shortcut.NOTE"
        const val EXPENSE = "com.notara.app.shortcut.EXPENSE"
    }
}
