package com.notara.app.screens

import android.content.Intent
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.notara.app.finance.FinanceUiPrefs
import com.notara.app.finance.PlusMode
import com.notara.app.MainActivity
import com.notara.app.data.Look
import com.notara.app.data.Preferences
import com.notara.app.data.Setup
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.Motion
import com.notara.app.ui.aurora.Opening
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/** v3.3: kartu dompet bertumpuk: diangkat, dibalik, dibekukan. Angka yang disembunyikan tidak boleh ada di mana pun. */
class DeckTest : ScreenshotTest() {
    override val look = Look.AURORA
    override val still = true
    override val shots = emptyList<Pair<String, Int>>()

    @Before
    override fun setUp() { super.setUp(); motionOn(app) }

    private fun scrollDown(activity: MainActivity) = repeat(2) { drag(activity, (380f to 500f) to (380f to 1500f)) }

    private fun step(ms: Long) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)) }
    /** Beberapa gambar di tengah gerak. */
    private fun film(name: String, times: Int, every: Long) = repeat(times) { step(every); photo("$name-${(it + 1).toString().padStart(2, '0')}") }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        openTab(MainActivity.SCREEN_FINANCE); shot("cahaya-01-keuangan")
        // Satu aksi utama transaksi: + bawah (atau + atas bila disembunyikan).
        // Akses dompet tetap tersedia lewat Riwayat, bukan tombol Catat kedua.
        assertEquals("tombol tambah utama", 1, count(activity, "Transaksi baru"))
        assertEquals("tidak ada tombol Catat ganda di kartu", 0, count(activity, "Catat transaksi "))
        val money = listOf("2.300.000", "158.000", "2.133.000", "2.500.000", "85.000", "175.000", "25.000", "150.000")
        fun open() = money.filter { m -> labels(activity).any { m in it } }
        assertTrue("saldo terlihat: ${labels(activity)}", open().isNotEmpty())

        // Balik kartu depan: rincian bulan ini di baliknya.
        val front = labels(activity).first { it.startsWith("Balik kartu ") }
        assertEquals(1, tap(activity, front)); shot("cahaya-02-dibalik")
        assertTrue(labels(activity).toString(), labels(activity).any { it == "Riwayat" || "Riwayat" in it })
        assertEquals(1, tap(activity, front.replace("Balik kartu", "Balik lagi kartu")))

        // Kartu belakang maju ke depan.
        val behind = labels(activity).first { it.startsWith("Bawa ") }
        val name = behind.removePrefix("Bawa ").removeSuffix(" ke depan")
        Motion.infinite = true
        assertEquals(1, tapQuick(activity, behind)); film("cahaya-03-maju", 8, 70)
        settle(20)
        assertTrue("$name di depan", labels(activity).contains("Balik kartu $name"))
        assertEquals(1, tapQuick(activity, "Balik kartu $name")); film("cahaya-04-balik", 7, 80)
        settle(20)

        // Sembunyi: membeku, dan angkanya hilang dari layar, dari balik kartu, dan dari pembaca layar.
        assertEquals(1, tapQuick(activity, "Sembunyikan saldo")); film("cahaya-05-beku", 9, 110)
        settle(30)
        assertEquals("angka masih ada: ${labels(activity)}", emptyList<String>(), open()); shot("cahaya-06-tersembunyi")
        tap(activity, "Balik lagi kartu $name"); shot("cahaya-07-tersembunyi-depan"); assertEquals(emptyList<String>(), open())
        openTab(MainActivity.SCREEN_TODAY); openTab(MainActivity.SCREEN_FINANCE); assertEquals("setelah dibuka lagi", emptyList<String>(), open())
        assertEquals(1, tapQuick(activity, "Tampilkan saldo")); film("cahaya-09-cair", 9, 110)
        settle(30); assertTrue(open().isNotEmpty())
        tapQuick(activity, "Sembunyikan saldo"); settle(20)
        scrollUp(activity, 1); shot("cahaya-08-tersembunyi-bawah"); assertEquals(emptyList<String>(), open())
        Motion.infinite = false

        // Digeser ke samping: kartu paling belakang yang maju, dan yang tadi di depan mundur satu.
        openTab(MainActivity.SCREEN_TODAY); openTab(MainActivity.SCREEN_FINANCE)
        scrollDown(activity)
        val was = labels(activity).first { it.startsWith("Balik kartu ") }
        val last = labels(activity).filter { it.startsWith("Bawa ") }
        val box = bounds(activity, was)
        drag(activity, (box.center.x to box.center.y) to (box.center.x - box.width * 0.5f to box.center.y))
        settle(20)
        val nowFront = labels(activity).first { it.startsWith("Balik kartu ") }
        assertTrue("$was digeser, sekarang $nowFront dari $last", nowFront != was && last.any { nowFront.removePrefix("Balik kartu ") in it })
        shot("cahaya-09b-digeser")

        // Aksi tambah tunggal tetap memakai dompet yang berada di depan.
        val wallet = nowFront.removePrefix("Balik kartu ")
        fun assertRecord(label: String) {
            assertEquals("satu aksi tambah", 1, count(activity, label))
            assertEquals("tidak ada Catat kedua", 0, count(activity, "Catat transaksi "))
            assertEquals(1, tap(activity, label))
            assertTrue("dompet aktif harus dipilih: $wallet", nodes(activity, wallet).any {
                it.config.getOrNull(SemanticsProperties.Selected) == true
            })
            closeSheet(activity)
        }
        assertRecord("Transaksi baru")
        FinanceUiPrefs.setPlusMode(app, PlusMode.HIDDEN); settle(20)
        assertRecord("Transaksi baru")
        FinanceUiPrefs.setPlusMode(app, PlusMode.TRANSACTION); settle(20)
        assertRecord("Catat transaksi")
        FinanceUiPrefs.setPlusMode(app, PlusMode.CONTEXT); settle(20)

        // Halaman gaya, dan ganti ke Daun lalu kembali tanpa keluar dari Notara.
        openTab(MainActivity.SCREEN_SETTINGS); tap(activity, "Tampilan"); shot("cahaya-10-tampilan")
        vm.setLook(Look.BOTANI); shot("cahaya-11-daun")
        openTab(MainActivity.SCREEN_FINANCE); shot("cahaya-12-daun-keuangan")
        assertEquals("Daun tetap satu tambah", 1, count(activity, "Transaksi baru"))
        assertEquals("Daun tanpa duplikat Catat", 0, count(activity, "Catat transaksi "))
        vm.setLook(Look.AURORA); for (g in 1..4) { vm.setGlow(g); shot("cahaya-13-warna-$g") }
    }
}

/** Robolectric biasanya menghabiskan semua bingkai sekaligus; di tes ini bingkainya mengikuti jam, jadi geraknya bisa difoto di tengah jalan. */
private fun motionOn(app: android.content.Context) {
    org.robolectric.shadows.ShadowChoreographer.setPaused(true)
    org.robolectric.shadows.ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
}

/** 3.4: pembuka sistem saja; tidak ada tirai Compose yang menahan sentuhan. */
open class OpeningTest : ScreenshotTest() {
    override val look = Look.AURORA
    override val still = true
    protected open val name = "buka"

    @Before
    override fun setUp() { super.setUp(); motionOn(app) }

    protected fun fromIcon() = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    @Test
    override fun screens() {
        Preferences(app).setup = Setup.DONE
        controller = Robolectric.buildActivity(MainActivity::class.java, fromIcon()).setup()
        assertFalse("tirai dekoratif tidak boleh menahan halaman", Opening.wanted)
        for (i in 1..20) {
            Thread.sleep(25)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(60))
            assertFalse("tirai tidak boleh muncul setelah frame pertama", Opening.wanted)
            onStep()
        }
        settle(30); photo("$name-akhir")
        after()
    }

    protected open fun onStep() = Unit
    protected open fun after() {
        assertTrue(labels(controller.get()).toString(), labels(controller.get()).any { it == "Rencana" })
        val activity = controller.get()
        assertEquals(1, tapQuick(activity, "Catatan"))
        settle(15)
        assertTrue("tab Catatan dapat dibuka: ${labels(activity)}", labels(activity).any { "Ide tugas akhir" in it })
    }
}

/** Konten privat tidak boleh disusun sebelum PIN benar, termasuk saat aplikasi langsung dibuka. */
class OpeningLockTest : OpeningTest() {
    override val name = "buka-kunci"

    @Before
    override fun setUp() { super.setUp(); Preferences(app).setPin("2580") }

    private val secrets = listOf("Rencana", "Bayar listrik", "Rapat OSIS", "Ide tugas akhir", "Rp")
    override fun onStep() { val seen = labels(controller.get()); secrets.forEach { s -> assertFalse("$s terlihat sebelum PIN: $seen", seen.any { s in it }) } }
    override fun after() { onStep(); assertTrue(labels(controller.get()).toString(), labels(controller.get()).contains("1")) }
}
