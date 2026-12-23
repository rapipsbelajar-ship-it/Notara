package com.notara.app.screens

import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import com.notara.app.data.FocusSession
import com.notara.app.data.HabitCheck
import com.notara.app.data.HabitMath
import com.notara.app.data.Improve
import com.notara.app.data.NotaraRepository
import com.notara.app.data.PersonalKeys
import com.notara.app.data.Preferences
import com.notara.app.data.Profile
import com.notara.app.data.Purpose
import com.notara.app.data.SchoolTask
import com.notara.app.data.Setup
import com.notara.app.data.StudyMath
import com.notara.app.data.ThemeMode
import com.notara.app.data.TodayPart
import com.notara.app.features.Extras
import com.notara.app.ui.AppViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/** v3.0: perkenalan dari layar sambutan sampai jalan, lalu profil, saran, dan halaman ingatan. */
class PersonalTest : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()
    override val setupState = Setup.NEW
    override suspend fun seedAll(db: AppDatabase) = Unit

    private val db get() = AppDatabase.get(app)
    private val repo get() = NotaraRepository.get(app)
    private fun profile() = Profile.decode(runBlocking { repo.book.value(PersonalKeys.PROFILE) })

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        // 1. Sambutan, lalu tiap langkah.
        assertTrue("sambutan: ${labels(activity)}", labels(activity).any { it == "Selamat datang di Notara" })
        shot("pr-01-sambutan")
        vm.setThemeMode(ThemeMode.LIGHT)
        shot("pr-02-sambutan-terang")
        assertEquals(1, tap(activity, "Kenalan sebentar"))
        type(0, "Dera Putri")
        tap(activity, "Gambar profil Lavender")
        shot("pr-03-nama")
        tap(activity, "Lanjut")
        tap(activity, "Mahasiswa"); tap(activity, "Belajar"); tap(activity, "Bangun kebiasaan")
        type(0, "Lulus tepat waktu dan rutin olahraga")
        shot("pr-04-tentang")
        // Mundur dan maju lagi: jawabannya tidak hilang.
        tap(activity, "Kembali"); tap(activity, "Lanjut"); tap(activity, "Lanjut")
        tap(activity, "Minum air"); tap(activity, "Baca buku"); tap(activity, "Tidur cukup")
        shot("pr-05-kebiasaan")
        tap(activity, "Lanjut")
        tap(activity, "Bangun"); shot("pr-06-ritme"); tap(activity, "Bangun")
        tap(activity, "Tidur")
        tap(activity, "Tidur")
        tap(activity, "Malam, 19 sampai 24")
        tap(activity, "Lanjut")
        shot("pr-07-pengingat")
        tap(activity, "Gelap")
        assertEquals(ThemeMode.DARK, vm.themeMode.value)
        tap(activity, "Lanjut")
        shot("pr-08-bagian")
        tap(activity, "Lanjut")
        shot("pr-09-ringkasan")
        assertEquals("belum ada yang dibuat sebelum disetujui", 0, runBlocking { db.habitDao().getHabits() }.size)
        assertEquals(1, tap(activity, "Mulai pakai Notara"))
        settle(40)
        shot("pr-10-hari-ini"); shot("pr-10-hari-ini")

        val p = profile()
        assertEquals("Dera Putri", p.name); assertEquals(setOf(Purpose.STUDY, Purpose.HABITS), p.purposes); assertEquals(setOf(Improve.SLEEP), p.improve)
        assertEquals(Profile.WAKE, p.wake); assertEquals("Lulus tepat waktu dan rutin olahraga", p.goal)
        assertEquals("plant:4", runBlocking { repo.book.value(PersonalKeys.AVATAR) })
        assertEquals(Setup.DONE, Preferences(app).setup)
        assertTrue("belajar menyala", Extras.study(app))
        assertEquals(TodayPart.STUDY, Preferences(app).todayLayout.visible[1])
        val habits = runBlocking { db.habitDao().getHabits() }
        assertEquals(setOf("Minum air", "Baca buku"), habits.map { it.name }.toSet())
        assertTrue("pengingatnya terpasang di jam bangun", habits.all { it.hasReminder && !p.asleep(it.remindMinutes) && it.reminderId != null })
        assertTrue("disapa dengan nama: ${labels(activity)}", labels(activity).any { it.startsWith("Selamat ") && it.endsWith(", Dera") })

        // 2. Dua pekan kemudian: polanya terlihat, dan pengingat hanya pindah setelah disetujui.
        val water = habits.first { it.name == "Minum air" }
        val today = CalendarMath.startOfDay(System.currentTimeMillis())
        runBlocking {
            db.habitDao().updateHabit(water.copy(createdAt = CalendarMath.addDays(today, -20)))
            for (d in 1..16) {
                val at = CalendarMath.addDays(today, -d) + (19 * 60 + d % 3 * 8) * 60_000L
                db.habitDao().insertCheck(HabitCheck(habitId = water.id, dayKey = CalendarMath.dayKey(at), createdAt = at))
                db.focusDao().insert(FocusSession(startedAt = at + 30 * 60_000L, plannedMinutes = 25 + d, endedAt = at + 60 * 60_000L, actualMinutes = 25 + d, completed = true))
            }
            db.studyDao().insertTask(SchoolTask(title = "Laporan praktikum", dueAt = today + 20 * 3_600_000L))
            db.studyDao().insertTask(SchoolTask(title = "Resume jurnal", done = true, doneAt = today - 3_600_000L))
        }
        settle(40)
        tap(activity, "Nanti")
        settle(20)
        shot("pr-11-saran")
        val before = runBlocking { db.habitDao().getHabit(water.id) }!!.remindMinutes
        assertEquals("belum berubah sebelum disetujui", water.remindMinutes, before)
        assertEquals("kartu saran: ${labels(activity)}", 1, tap(activity, "Ya, atur"))
        settle(30)
        val moved = runBlocking { db.habitDao().getHabit(water.id) }!!
        assertTrue("pindah ke sekitar 19.00: ${StudyMath.clock(moved.remindMinutes)}", moved.remindMinutes in 19 * 60..19 * 60 + 15)
        assertEquals(moved.remindMinutes, StudyMath.minuteOfDay(runBlocking { db.reminderDao().getById(moved.reminderId!!) }!!.triggerAt))

        // 3. Profil, ringkasan pekan, dan ingatan.
        assertEquals(1, tap(activity, "Profil"))
        shot("pr-20-profil"); scrollUp(activity, 1); shot("pr-21-profil-bawah")
        tap(activity, "Edit profil"); shot("pr-22-edit-profil"); tapTop(activity, "Batal")
        tap(activity, "Ringkasan pekan"); shot("pr-23-pekan"); tap(activity, "Pekan lalu"); shot("pr-24-pekan-lalu"); back(activity)
        tap(activity, "Yang diingat Notara"); shot("pr-25-ingatan")
        assertEquals(1, tap(activity, "Minum air")); shot("pr-26-koreksi")
        tapTop(activity, "Lupakan dan mulai dari awal")
        settle(20)
        assertNotNull(runBlocking { db.personalDao().memories() }.firstOrNull { it.key == "jam.kebiasaan:${water.id}" && it.since > 0 })
        tap(activity, "Hapus semua ingatan"); tapTop(activity, "Hapus")
        settle(20)
        assertEquals(0, runBlocking { db.personalDao().memories() }.size); assertEquals(0, runBlocking { db.personalDao().usage() }.size)
        assertEquals("riwayat kebiasaan tidak ikut terhapus", 16, runBlocking { repo.habitChecks.first() }.size)
        // Dimatikan: tidak ada pemakaian yang dicatat lagi.
        tap(activity, "Belajar dari caraku memakai Notara"); settle(10)
        runBlocking { repo.book.countUse("tab.notes") }
        assertEquals("tidak ada yang dicatat saat dimatikan", 0, runBlocking { db.personalDao().usage() }.size)
        println("PRIBADI ${runBlocking { repo.book.value(PersonalKeys.SMART) }}")
        shot("pr-27-ingatan-mati")
        back(activity); back(activity)
        vm.setThemeMode(ThemeMode.LIGHT)
        tap(activity, "Profil"); shot("pr-28-profil-terang"); back(activity)
        assertFalse(HabitMath.lastDays(CalendarMath.dayKey(today), 1).isEmpty())

        // 4. Diulang dari Profil: yang sudah ada tidak dibuat dua kali dan urutannya tidak berubah.
        val layout = Preferences(app).todayLayout
        tap(activity, "Profil"); scrollUp(activity, 3); assertEquals(1, tap(activity, "Ulangi perkenalan"))
        repeat(6) { tap(activity, "Lanjut") }
        shot("pr-30-ulangi-ringkasan")
        tap(activity, "Simpan"); settle(30)
        assertEquals(layout, Preferences(app).todayLayout)
        assertEquals(2, runBlocking { db.habitDao().getHabits() }.size)
        assertEquals("Dera Putri", profile().name)
    }
}
