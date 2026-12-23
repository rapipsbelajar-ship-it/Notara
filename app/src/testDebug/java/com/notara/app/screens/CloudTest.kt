package com.notara.app.screens

import com.notara.app.MainActivity
import com.notara.app.backup.AutoBackup
import com.notara.app.cloud.CloudBackup
import com.notara.app.cloud.FakeDrive
import com.notara.app.cloud.GoogleAccess
import com.notara.app.data.AppDatabase
import com.notara.app.data.ThemeMode
import com.notara.app.ui.AppViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** v3.0: backup Drive dari layarnya, melawan Drive tiruan di jaringan lokal. Masuk ke Google sungguhan hanya bisa dicoba di HP. */
class CloudTest : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()
    private val drive = FakeDrive()

    override suspend fun seedAll(db: AppDatabase) {
        FakeKeyStore.install()
        seed(db)
        GoogleAccess.testClientId = "1234-tes.apps.googleusercontent.com"
        CloudBackup.base = drive.base
        CloudBackup.grant = { _, _ -> GoogleAccess.Grant.Token("baik") }
        assertTrue(AutoBackup.setPassword(app, "sandi-uji-123"))
    }

    @After fun done() { drive.close(); GoogleAccess.testClientId = null }

    private fun waitFor(what: String, activity: MainActivity, ready: () -> Boolean) {
        repeat(120) { if (ready()) return; settle(4); Thread.sleep(50) }
        throw AssertionError("$what: ${labels(activity)}")
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        vm.setThemeMode(ThemeMode.LIGHT)
        vm.openTabRequest.value = MainActivity.SCREEN_SETTINGS
        settle(30)
        scrollUp(activity, 1); assertEquals(1, tap(activity, "Backup")); settle(10)
        shot("cl-01-belum-masuk"); shot("cl-01-belum-masuk")
        assertEquals("tombol Google ditawarkan: ${labels(activity)}", 1, count(activity, "Lanjutkan dengan Google"))

        // Sudah masuk, izin Drive diminta terpisah.
        CloudBackup.signedIn(app, GoogleAccess.Person("contoh@example.com", "Contoh"))
        val cloud = androidx.lifecycle.ViewModelProvider(activity)[com.notara.app.ui.CloudViewModel::class.java]
        cloud.refresh(); settle(20)
        shot("cl-02-masuk")
        assertFalse(CloudBackup.state(app).drive)
        assertEquals(1, tap(activity, "Izinkan backup ke Drive"))
        waitFor("izin", activity) { count(activity, "Backup ke Drive sekarang") > 0 }
        shot("cl-03-siap")

        cloud.setWifiOnly(false); settle(10)
        tap(activity, "Backup ke Drive sekarang")
        waitFor("unggah", activity) { CloudBackup.state(app).lastAt > 0 }
        assertTrue(CloudBackup.state(app).lastMessage.orEmpty(), CloudBackup.state(app).lastOk)
        assertEquals(1, drive.files.size)
        settle(20)
        shot("cl-04-selesai")
        assertEquals("backup Drive dihitung sebagai backup", 0, count(activity, "Belum ada backup"))

        // Gagal: versi lama tetap ada dan pesannya jelas.
        drive.trouble = { m, _, _ -> if (m == "GET") 0 else 403 }
        tap(activity, "Backup ke Drive sekarang")
        waitFor("gagal", activity) { !CloudBackup.state(app).lastOk }
        settle(10); shot("cl-05-gagal"); assertEquals(1, drive.files.size)
        assertEquals("yang lama masih ada, jadi tetap punya backup", 0, count(activity, "Belum ada backup"))
        tapTop(activity, "Mengerti"); drive.trouble = { _, _, _ -> 0 }

        // Pulihkan dari Drive: isi diperiksa dulu, data baru berganti setelah disetujui.
        val db = AppDatabase.get(app)
        val before = runBlocking { db.noteDao().getAll() }
        runBlocking { before.take(3).forEach { db.noteDao().delete(it) } }
        tap(activity, "Versi di Drive")
        waitFor("daftar", activity) { cloud.versions.value != null }
        settle(10); shot("cl-06-versi")
        val name = labels(activity).first { it.contains("catatan") && it.contains(",") || it.startsWith("Hari ini,") }
        tapTop(activity, name); shot("cl-07-pilih"); tapTop(activity, "Pulihkan")
        waitFor("unduh", activity) { cloud.job.value is com.notara.app.ui.CloudJob.Idle && count(activity, "Versi di Drive") <= 1 }
        repeat(20) { settle(10); Thread.sleep(50) }
        shot("cl-08-pratinjau")
        println("GAGAL label pratinjau: ${labels(activity)}")
    }
}
