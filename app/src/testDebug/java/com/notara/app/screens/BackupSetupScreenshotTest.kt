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
import com.notara.app.ui.kit.Nt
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
        // v2.7: + bawah dimatikan, jadi + pindah ke kanan atas Keuangan. Selalu tepat satu tombol.
        openTab(MainActivity.SCREEN_FINANCE)
        val shown = count(activity, "Transaksi baru")
        com.notara.app.finance.FinanceUiPrefs.setPlusMode(app, com.notara.app.finance.PlusMode.HIDDEN)
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_FINANCE)
        shot("v27-keuangan-tanpa-plus")
        val hidden = count(activity, "Transaksi baru")
        com.notara.app.finance.FinanceUiPrefs.setPlusMode(app, com.notara.app.finance.PlusMode.CONTEXT)
        org.junit.Assert.assertEquals("tombol tambah saat + bawah menyala/mati", 1 to 1, shown to hidden)
        // v2.7: isi yang tergulir tidak boleh tembus di belakang judul atas & menu bawah.
        listOf(
            "catatan" to MainActivity.SCREEN_NOTES, "pengingat" to MainActivity.SCREEN_REMINDERS,
            "keuangan" to MainActivity.SCREEN_FINANCE
        ).forEach { (name, tab) ->
            openTab(tab)
            scrollUp(activity, 1, 0.22f)
            shot("v27-gulir-$name")
        }
        val backup = androidx.lifecycle.ViewModelProvider(activity)[com.notara.app.ui.BackupViewModel::class.java]
        activity.setContent {
            NotaraTheme(themeMode = ThemeMode.DARK) {
                Column(Modifier.fillMaxSize().background(Nt.colors.groupedBackground)) {
                    BackupPromptCard(BackupPrompt.Kind.SETUP, null, {}, {})
                    BackupPromptCard(BackupPrompt.Kind.FAILED, "Folder backup tidak ditemukan. Pilih folder lagi.", {}, {})
                    BackupPromptCard(BackupPrompt.Kind.PARTIAL, "2 foto", {}, {})
                    com.notara.app.ui.kit.InSheet { com.notara.app.ui.BackupSetupContent(backup, {}, {}) }
                }
            }
        }
        shot("v26-ajakan-backup")
    }
}
