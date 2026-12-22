package com.notara.app.screens

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.notara.app.MainActivity
import com.notara.app.data.ThemeMode
import com.notara.app.backup.BackupPrompt
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.BackupPromptCard
import com.notara.app.ui.Ios
import com.notara.app.ui.NotaraTheme

/** v2.6: Hari ini digulir sampai bawah, dan kartu ajakan backup saat gagal. */
class BackupSetupScreenshotTest : ScreenshotTest() {
    override val shots = listOf("01-hari-ini" to MainActivity.SCREEN_TODAY)
    override val prefix = "v26-"
    override val lightToo = false

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        // Geser ke atas berkali-kali: isi terakhir harus lepas dari menu bawah.
        val view = activity.window.decorView
        repeat(6) {
            val t = android.os.SystemClock.uptimeMillis()
            fun touch(action: Int, y: Float, dt: Long) {
                val e = android.view.MotionEvent.obtain(t, t + dt, action, view.width / 2f, y, 0)
                view.dispatchTouchEvent(e)
                e.recycle()
            }
            touch(android.view.MotionEvent.ACTION_DOWN, view.height * 0.7f, 0)
            for (k in 1..10) touch(android.view.MotionEvent.ACTION_MOVE, view.height * (0.7f - 0.05f * k), k * 16L)
            touch(android.view.MotionEvent.ACTION_UP, view.height * 0.2f, 176)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(600))
        }
        shot("v26-hari-ini-bawah")
        activity.setContent {
            NotaraTheme(themeMode = ThemeMode.DARK, accentIndex = 0) {
                Column(Modifier.fillMaxSize().background(Ios.colors.groupedBackground)) {
                    BackupPromptCard(BackupPrompt.Kind.SETUP, null, {}, {})
                    BackupPromptCard(BackupPrompt.Kind.FAILED, "Folder backup tidak ditemukan. Pilih folder lagi.", {}, {})
                    com.notara.app.ui.ios.InSheet { com.notara.app.ui.BackupSetupContent(vm, {}, {}) }
                }
            }
        }
        shot("v26-ajakan-backup")
    }
}
