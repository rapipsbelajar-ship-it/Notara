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

    /** v2.7: penjelasan & rincian yang dilipat tetap bisa dibuka. */
    override fun extra(activity: MainActivity, vm: com.notara.app.ui.AppViewModel, shot: (String) -> Unit) {
        openTab(MainActivity.SCREEN_GUARD)
        org.junit.Assert.assertTrue(tap(activity, "Atur pemblokir") > 0)
        org.junit.Assert.assertTrue(tap(activity, "Penjelasan ") > 0)
        shot("panjang-09-jaga-diri-terbuka")
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_SETTINGS)
        // Sentuhan sungguhan di tombol (i) "Keamanan & privasi".
        val t = android.os.SystemClock.uptimeMillis()
        listOf(android.view.MotionEvent.ACTION_DOWN to 0L, android.view.MotionEvent.ACTION_UP to 60L).forEach { (a, dt) ->
            activity.window.decorView.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t + dt, a, 349f, 162f, 0))
        }
        shot("panjang-11-pengaturan-sentuh")
        val opened = tap(activity, "Penjelasan ")
        shot("panjang-10-pengaturan-terbuka")
        org.junit.Assert.assertTrue("penjelasan Pengaturan: $opened dari $lastSeen", opened >= 5)
    }
}
