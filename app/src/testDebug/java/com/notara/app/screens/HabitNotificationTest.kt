package com.notara.app.screens

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import com.notara.app.data.Habit
import com.notara.app.data.NotaraRepository
import com.notara.app.reminder.BootReceiver
import com.notara.app.reminder.ReminderReceiver
import com.notara.app.reminder.ReminderScheduler
import com.notara.app.ui.AppViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf

/** v3.0: notifikasi kebiasaan dari berbunyi sampai Selesai, termasuk tombol yang ditekan berkali-kali, tunda, dan HP yang dihidupkan ulang. */
class HabitNotificationTest : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()
    override suspend fun seedAll(db: AppDatabase) = Unit

    private val repo get() = NotaraRepository.get(app)
    private val shade get() = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
    private fun shown(id: Long): Notification? = shade.getNotification(id.toInt())

    private fun send(intent: Intent) { app.sendBroadcast(intent.setClass(app, ReminderReceiver::class.java)); settle(6) }
    private fun fire(id: Long) = send(Intent(ReminderScheduler.ACTION_FIRE).putExtra(ReminderScheduler.EXTRA_REMINDER_ID, id).putExtra(ReminderScheduler.EXTRA_SCHEDULED_AT, System.currentTimeMillis()))

    private fun waitFor(what: String, ready: () -> Boolean) {
        repeat(80) { if (ready()) return; settle(3); Thread.sleep(30) }
        throw AssertionError(what)
    }

    private fun press(n: Notification, label: String) {
        val a = n.actions.first { it.title.toString() == label }
        val saved = shadowOf(a.actionIntent)
        assertTrue("tombol $label tidak membuka aplikasi", saved.isBroadcastIntent)
        app.sendBroadcast(saved.savedIntent)
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        val db = AppDatabase.get(app)
        val ids = runBlocking { listOf("Minum air", "Baca buku", "Latihan gitar").map { repo.saveHabit(Habit(name = it, remindMinutes = 8 * 60)) } }
        fun habit(i: Int) = runBlocking { db.habitDao().getHabits().first { it.id == ids[i] } }
        val today = CalendarMath.dayKey(System.currentTimeMillis())
        fun checks() = runBlocking { db.habitDao().getChecks() }
        val water = habit(0).reminderId!!

        // Kalimatnya wajar, dan tombolnya pas.
        fire(water)
        waitFor("notifikasi muncul") { shown(water) != null }
        val n = shown(water)!!
        assertEquals("Waktunya minum air", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Sudah minum air hari ini?", n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Selesai", "10 mnt", "30 mnt"), n.actions.map { it.title.toString() })
        assertTrue("teks lengkap terbaca di huruf besar", n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().isNotBlank())

        // Selesai ditekan lima kali beruntun: satu centang, satu siraman, dan aplikasinya tidak terbuka.
        while (shadowOf(app).nextStartedActivity != null) Unit
        val before = runBlocking { repo.plantWaters.first() }.size
        repeat(5) { press(n, "Selesai") }
        waitFor("tercatat") { checks().isNotEmpty() }
        repeat(10) { settle(3); Thread.sleep(20) }
        assertNull("notifikasinya hilang", shown(water))
        assertEquals(1, checks().size); assertEquals(today, checks()[0].dayKey); assertEquals(ids[0], checks()[0].habitId)
        assertTrue("siraman tidak dobel", runBlocking { repo.plantWaters.first() }.size - before <= 1)
        assertNull("aplikasi tidak terbuka", shadowOf(app).nextStartedActivity)
        // Layar yang sedang terbuka ikut berubah.
        openTab(MainActivity.SCREEN_SELF); tap(activity, "Kebiasaan"); shot("no-01-tercentang")
        assertTrue(labels(activity).toString(), labels(activity).any { "1 dari 3" in it })

        // Sudah dikerjakan: alarm berikutnya di hari yang sama diam saja.
        fire(water); repeat(10) { settle(3); Thread.sleep(20) }
        assertNull(shown(water))

        // Tunda: hilang sekarang, alarm baru sepuluh menit lagi, dan bunyi lagi.
        val read = habit(1).reminderId!!
        fire(read); waitFor("kedua muncul") { shown(read) != null }
        val alarms = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager)
        val at = System.currentTimeMillis()
        press(shown(read)!!, "10 mnt")
        waitFor("alarm tunda terpasang") { alarms.scheduledAlarms.any { it.triggerAtTime in at + 570_000..at + 630_000 } }
        assertNull(shown(read)); assertEquals("belum dicentang", 1, checks().size)
        fire(read); waitFor("bunyi lagi") { shown(read) != null }
        // Selesai lalu dicentang dari aplikasi juga: tetap satu.
        press(shown(read)!!, "Selesai"); waitFor("dua centang") { checks().size == 2 }
        runBlocking { repo.setHabitDone(ids[1], today, true) }
        assertEquals(2, checks().size)

        // HP dihidupkan ulang: semua alarm dipasang lagi.
        alarms.scheduledAlarms.toList().forEach { a -> a.operation?.let { (app.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).cancel(it) } }
        assertEquals(0, alarms.scheduledAlarms.size)
        app.sendBroadcast(Intent(Intent.ACTION_BOOT_COMPLETED).setClass(app, BootReceiver::class.java))
        waitFor("alarm kembali") { alarms.scheduledAlarms.size >= 3 }

        // Izin notifikasi ditolak: pengingat tidak tampil, tapi juga tidak membuat apa pun gagal.
        val guitar = habit(2).reminderId!!
        shadowOf(app).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        fire(guitar); repeat(10) { settle(3); Thread.sleep(20) }
        assertTrue("alarm berikutnya tetap terpasang", alarms.scheduledAlarms.isNotEmpty())
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        // Pengingat yang kebiasaannya sudah dihapus tidak membuat aplikasi tertutup.
        fire(987_654L); assertNull(shown(987_654L))
        val flags = PendingIntent.FLAG_IMMUTABLE
        assertNotNull(PendingIntent.getBroadcast(app, 1, Intent(), flags))
    }
}
