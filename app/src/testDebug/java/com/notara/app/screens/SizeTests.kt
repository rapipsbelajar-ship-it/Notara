package com.notara.app.screens

import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import com.notara.app.data.CleanEvent
import com.notara.app.data.FinanceTx
import com.notara.app.data.Habit
import com.notara.app.data.HabitCheck
import com.notara.app.data.Note
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Reminder
import com.notara.app.ui.AppViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** v2.9: huruf HP dibesarkan 1,5 kali: tidak ada yang terpotong atau bertabrakan. */
class BigTextTest : ScreenshotTest() {
    override val prefix = "besar-"
    override val lightToo = false

    @Before
    override fun setUp() {
        RuntimeEnvironment.setFontScale(1.5f)
        super.setUp()
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        openTab(MainActivity.SCREEN_FINANCE)
        tap(activity, "Transaksi baru"); shot("besar-10-transaksi"); closeSheet(activity)
        openTab(MainActivity.SCREEN_REMINDERS)
        tap(activity, "Pengingat baru"); shot("besar-11-pengingat"); closeSheet(activity)
        vm.openNoteRequest.value = runBlocking { AppDatabase.get(app).noteDao().getAll().first { it.title == "Persiapan ujian" }.id }
        settle(40); shot("besar-12-catatan")
    }
}

/** v2.9: HP kecil (320 x 568 dp). */
@Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi")
class SmallScreenTest : ScreenshotTest() {
    override val prefix = "kecil-"
    override val lightToo = false

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        openTab(MainActivity.SCREEN_FINANCE)
        tap(activity, "Transaksi baru"); shot("kecil-10-transaksi"); closeSheet(activity)
        vm.openNoteRequest.value = runBlocking { AppDatabase.get(app).noteDao().getAll().first { it.title == "Persiapan ujian" }.id }
        settle(40); shot("kecil-11-catatan")
        tap(activity, "Coret dengan spidol"); shot("kecil-12-coret")
    }
}

/** v2.9: layar lebar (tablet atau HP lipat terbuka). */
@Config(sdk = [34], qualifiers = "w800dp-h1100dp-mdpi")
class TabletTest : ScreenshotTest() {
    override val prefix = "lebar-"
    override val lightToo = false
    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        vm.openNoteRequest.value = runBlocking { AppDatabase.get(app).noteDao().getAll().first { it.title == "Persiapan ujian" }.id }
        settle(40); shot("lebar-10-catatan")
    }
}

/** v2.9: HP dimiringkan. Tinggi hanya 393 dp, jadi alat dan lembar tidak boleh menghabiskan layar. */
@Config(sdk = [34], qualifiers = "w852dp-h393dp-land-xhdpi")
class LandscapeTest : ScreenshotTest() {
    override val prefix = "miring-"
    override val lightToo = false
    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        openTab(MainActivity.SCREEN_NOTES)
        assertEquals(1, hold(activity, "Catatan baru")); shot("miring-09-menu-cepat"); back(activity)
        openTab(MainActivity.SCREEN_FINANCE)
        tap(activity, "Transaksi baru"); shot("miring-10-transaksi"); closeSheet(activity)
        vm.openNoteRequest.value = runBlocking { AppDatabase.get(app).noteDao().getAll().first { it.title == "Persiapan ujian" }.id }
        settle(40); shot("miring-11-catatan")
        tap(activity, "Coret dengan spidol"); shot("miring-12-coret")
    }
}

/** v2.9: baru dipasang, belum ada data sama sekali. */
class EmptyTest : ScreenshotTest() {
    override val prefix = "kosong-"
    override suspend fun seedAll(db: AppDatabase) = Unit
}

/** v2.9: dipakai bertahun-tahun: 1.500 catatan, 6.000 transaksi, 900 pengingat. Semua halaman tetap terbuka cepat. */
class ManyDataTest : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()

    override suspend fun seedAll(db: AppDatabase) {
        seed(db)
        val now = System.currentTimeMillis()
        val day = 24 * 60 * 60_000L
        db.runInTransaction {
            runBlocking {
                repeat(1_500) { i ->
                    db.noteDao().insert(
                        Note(
                            title = "Catatan ke-$i", content = "# Judul\n" + "Isi **catatan** nomor $i yang agak panjang supaya nyata. ".repeat(12) + "\n- [ ] satu\n- [x] dua",
                            folder = "Folder ${i % 12}", tags = "tag${i % 30}", updatedAt = now - i * day / 2
                        )
                    )
                }
                repeat(6_000) { i ->
                    db.financeDao().insert(FinanceTx(amount = 10_000L + i % 90 * 1_000, category = listOf("Belanja", "Transportasi", "Tagihan", "Makan & minum")[i % 4], wallet = listOf("Tunai", "GoPay", "Bank")[i % 3], note = "Transaksi $i", occurredAt = now - i * day / 5))
                }
                repeat(900) { i -> db.reminderDao().insert(Reminder(title = "Pengingat $i", triggerAt = now + (i - 450) * day / 6, enabled = i > 440)) }
                val h = db.habitDao().insertHabit(Habit(name = "Kebiasaan lama", iconIndex = 1))
                repeat(700) { i -> db.habitDao().insertCheck(HabitCheck(habitId = h, dayKey = CalendarMath.dayKey(now - i * day))) }
                db.cleanDao().insertEvent(CleanEvent(at = now - 900 * day, kind = CleanEvent.START))
            }
        }
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        val names = listOf(
            "Hari ini" to MainActivity.SCREEN_TODAY, "Catatan" to MainActivity.SCREEN_NOTES, "Pengingat" to MainActivity.SCREEN_REMINDERS,
            "Kalender" to MainActivity.SCREEN_CALENDAR, "Keuangan" to MainActivity.SCREEN_FINANCE, "Diri" to MainActivity.SCREEN_SELF
        )
        names.forEachIndexed { i, (name, tab) ->
            openTab(tab)
            // Waktu kerja thread layar untuk menampilkan ulang halaman yang datanya sudah siap.
            val t = System.nanoTime()
            openTab(MainActivity.SCREEN_SETTINGS); openTab(tab)
            println("UKUR buka $name dengan banyak data: ${(System.nanoTime() - t) / 1_000_000} ms (2x tunggu tes 1.200 ms)")
            shot("banyak-0${i + 1}-${name.lowercase().replace(' ', '-')}")
        }
        openTab(MainActivity.SCREEN_NOTES)
        scrollUp(activity, 8); shot("banyak-07-catatan-digulir")
        assertEquals(1_505, runBlocking { NotaraRepository.get(app).notes.first() }.size)
        assertTrue(runBlocking { NotaraRepository.get(app).trash.first() }.size == 2)
    }
}
