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
        scrollUp(activity, 6)
        shot("v26-hari-ini-bawah")
        // v2.7: isi yang tergulir tidak boleh tembus di belakang judul atas & menu bawah.
        listOf(
            "catatan" to MainActivity.SCREEN_NOTES, "pengingat" to MainActivity.SCREEN_REMINDERS,
            "keuangan" to MainActivity.SCREEN_FINANCE
        ).forEach { (name, tab) ->
            openTab(tab)
            scrollUp(activity, 1, 0.22f)
            shot("v27-gulir-$name")
        }
        // Tombol + bawah dimatikan: Catat harus muncul di kartu saldo.
        com.notara.app.finance.FinanceUiPrefs.setCenterAdd(app, false)
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_FINANCE)
        shot("v27-keuangan-tanpa-plus")
        org.junit.Assert.assertEquals("tombol Catat", 1, tap(activity, "Catat").coerceAtMost(1))
        com.notara.app.finance.FinanceUiPrefs.setCenterAdd(app, true)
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
