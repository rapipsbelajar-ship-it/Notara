package com.notara.app.screens

import com.notara.app.MainActivity
import org.robolectric.annotation.Config

/** v2.3: layar panjang (seluruh isi terlihat) untuk mengecek urutan & jarak. */
@Config(sdk = [34], qualifiers = "w393dp-h2400dp-mdpi")
class TallScreenshotTest : ScreenshotTest() {
    override val shots = listOf(
        "01-hari-ini" to MainActivity.SCREEN_TODAY,
        "02-catatan" to MainActivity.SCREEN_NOTES,
        "05-keuangan" to MainActivity.SCREEN_FINANCE,
        "07-pengaturan" to MainActivity.SCREEN_SETTINGS,
        "08-jaga-diri" to MainActivity.SCREEN_GUARD
    )
    override val prefix = "panjang-"
    override val lightToo = false

    /** v2.7: penjelasan & rincian yang dilipat tetap bisa dibuka. v2.9: semua halaman Pengaturan. */
    override fun extra(activity: MainActivity, vm: com.notara.app.ui.AppViewModel, shot: (String) -> Unit) {
        openTab(MainActivity.SCREEN_GUARD)
        org.junit.Assert.assertTrue(tap(activity, "Atur pemblokir") > 0)
        org.junit.Assert.assertTrue(tap(activity, "Penjelasan ") > 0)
        shot("panjang-09-jaga-diri-terbuka")
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_SETTINGS)
        shot("panjang-10-pengaturan-lagi")
        // v2.9: setiap halaman Pengaturan bisa dibuka dari daftarnya dan kembali lagi.
        com.notara.app.ui.SettingsPage.entries.forEachIndexed { i, page ->
            org.junit.Assert.assertTrue("halaman ${page.title}, yang tampil: ${labels(activity)}", tap(activity, page.title) >= 1)
            shot("panjang-2$i-pengaturan-${page.name.lowercase()}")
            back(activity)
            if (i == 0) shot("panjang-11-setelah-kembali")
        }
        org.junit.Assert.assertTrue(count(activity, com.notara.app.ui.SettingsPage.LOOK.title) >= 1)
    }
}
