package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** v3.0: hitungan lokal. Yang paling penting: diam saat datanya belum cukup. */
class SmartTest {
    private fun at(day: Int, h: Int, m: Int = 0, month: Int = 12): Long = Calendar.getInstance().apply { clear(); set(2026, month - 1, day, h, m) }.timeInMillis
    private fun check(habit: Long, day: Int, h: Int, m: Int = 0) = at(day, h, m).let { HabitCheck(habitId = habit, dayKey = CalendarMath.dayKey(it), createdAt = it) }
    private val now = at(20, 21)
    private val water = Habit(id = 1, name = "Minum air", createdAt = at(1, 8))

    @Test
    fun usualTimeNeedsEnoughAndRegularData() {
        assertNull(Smart.usual(emptyList(), now))
        assertFalse("tiga kali belum pola", Smart.usual((1..3).map { at(it, 19) }, now)!!.trusted)
        val steady = Smart.usual((5..19).map { at(it, 19, it % 4 * 10) }, now)!!
        assertTrue(steady.trusted); assertTrue("${steady.minute}", Smart.gap(steady.minute, 19 * 60 + 15) <= 6)
        val scattered = Smart.usual((5..19).map { at(it, (it * 7) % 24) }, now)!!
        assertFalse("jam acak tidak jadi saran", scattered.trusted)
    }

    @Test
    fun usualTimeCrossesMidnightAndFollowsRecentDays() {
        val late = Smart.usual((5..19).map { if (it % 2 == 0) at(it, 23, 50) else at(it, 0, 10) }, now)!!
        assertTrue("${late.minute}", Smart.gap(late.minute, 0) <= 3)
        // Dulu pagi, dua pekan terakhir malam: yang baru yang menang.
        val moved = Smart.usual((1..12).map { at(it, 6, month = 10) } + (8..19).map { at(it, 20) }, now)!!
        assertEquals(20 * 60, moved.minute)
    }

    @Test
    fun habitTrendIgnoresDaysBeforeTheHabitExisted() {
        val t = Smart.habitTrend(water.copy(createdAt = at(18, 8)), listOf(check(1, 18, 9), check(1, 19, 9)), now)
        assertEquals("hari ini belum selesai, jadi belum dihitung bolong", 1f, t.week)
        assertEquals(2, t.days); assertNull(t.before); assertNull(t.usual?.takeIf { it.trusted }); assertNull(t.strong)
        assertEquals(2, t.streak)
    }

    @Test
    fun backdatedChecksDoNotTeachTheClock() {
        val checks = (1..15).map { d -> HabitCheck(habitId = 1, dayKey = CalendarMath.dayKey(at(d, 12)), createdAt = at(d + 1, 6)) }
        assertNull(Smart.habitTrend(water, checks, now).usual)
    }

    private fun ideas(habit: Habit, checks: List<HabitCheck>, profile: Profile = Profile(), refused: Map<String, Long> = emptyMap(), opens: List<UsageStat> = emptyList(), arranged: Long = 0, reminders: List<Reminder> = emptyList(), study: Smart.Usual? = null) =
        Smart.ideas(profile, listOf(Smart.habitTrend(habit, checks, now)), reminders, study, true, TodayLayout.Default, arranged, opens, refused, now)

    @Test
    fun movesReminderOnlyWhenClearlyLater() {
        val evening = (5..19).map { check(1, it, 19, 20) }
        val far = ideas(water.copy(remindMinutes = 8 * 60), evening).single() as Smart.Idea.MoveHabit
        assertEquals(19 * 60 + 15, far.to)
        assertTrue(far.why.contains("15 centang"))
        assertEquals(emptyList<Smart.Idea>(), ideas(water.copy(remindMinutes = 19 * 60), evening))
        assertEquals("ditolak: diam sebulan", emptyList<Smart.Idea>(), ideas(water.copy(remindMinutes = 8 * 60), evening, refused = mapOf("pindah:1" to at(1, 8))))
        assertEquals("jam tidur tidak pernah diusulkan", emptyList<Smart.Idea>(), ideas(water.copy(remindMinutes = 8 * 60), evening, Profile(sleep = 19 * 60, wake = 5 * 60)))
        assertEquals(emptyList<Smart.Idea>(), ideas(water.copy(remindMinutes = 8 * 60), evening.takeLast(3)))
    }

    @Test
    fun offersReminderToTheForgottenOnly() {
        val some = (1..19 step 2).map { check(1, it, 16) }
        assertTrue(ideas(water, some).single() is Smart.Idea.AddHabitReminder)
        assertEquals("yang sudah rutin tidak perlu diingatkan", 0, ideas(water, (1..19).map { check(1, it, 16) }).size)
    }

    @Test
    fun studyAndSleep() {
        val u = Smart.Usual(19 * 60 + 10, 0.8f, 12)
        assertEquals(19 * 60 + 15, (ideas(water, emptyList(), study = u).single() as Smart.Idea.StudyReminder).at)
        assertEquals(0, ideas(water, emptyList(), study = u, reminders = listOf(Reminder(title = "Belajar", triggerAt = at(20, 19), repeat = "DAILY"))).size)
        val sleep = ideas(water, emptyList(), Profile(sleep = 22 * 60, improve = setOf(Improve.SLEEP))).single() as Smart.Idea.SleepReminder
        assertEquals(21 * 60 + 30, sleep.at)
    }

    @Test
    fun layoutIsNeverChangedAndRarelySuggested() {
        val opens = (1..19).map { UsageStat("tab.finance", CalendarMath.dayKey(at(it, 8)).toLong(), 8, 4) }
        assertEquals(TodayPart.MONEY, (ideas(water, emptyList(), opens = opens).single() as Smart.Idea.RaisePart).part)
        assertEquals("baru diatur sendiri", 0, ideas(water, emptyList(), opens = opens, arranged = at(10, 8)).size)
        assertEquals("data kurang", 0, ideas(water, emptyList(), opens = opens.take(4)).size)
    }

    @Test
    fun greetingLines() {
        val p = Profile(name = "Dera")
        assertEquals("Hari ini ada 3 tugas dan 1 pelajaran.", Smart.line(p, Smart.Facts(3, 1, 0, 0, 5, 0), 7))
        assertEquals("Kamu sudah menyelesaikan 4 dari 5 kebiasaan hari ini.", Smart.line(p, Smart.Facts(0, 0, 0, 4, 5, 0), 19))
        assertEquals("Hari ini ada 1 tugas, 2 pelajaran dan 1 rencana. Yang terdekat Rapat, pukul 14.00. 2 pengingat terlewat.", Smart.line(p, Smart.Facts(1, 2, 1, 0, 0, 0, "Rapat, pukul 14.00", 2), 9))
        assertEquals("Tinggal Bayar listrik, pukul 19.00.", Smart.line(p, Smart.Facts(0, 0, 1, 0, 0, 0, "Bayar listrik, pukul 19.00"), 9))
        assertEquals("Belum ada rencana hari ini.", Smart.line(p, Smart.Facts(0, 0, 0, 0, 0, 0), 9))
        assertTrue("istirahat" in Smart.line(p.copy(sleep = 22 * 60, wake = 5 * 60), Smart.Facts(2, 0, 0, 1, 3, 0), 23))
        for (h in 0..23) for (d in 0..3) assertFalse("—" in Smart.line(p, Smart.Facts(0, 0, 0, d, 3, 0), h))
    }

    @Test
    fun weekComparesTheSameSpan() {
        // Senin 14 Desember 2026 sampai Rabu siang, dibanding Senin sampai Rabu siang pekan sebelumnya.
        val start = at(14, 0)
        val wed = at(16, 12)
        assertEquals(start, StudyMath.weekStart(wed))
        fun focus(day: Int, minutes: Int) = FocusSession(startedAt = at(day, 9), plannedMinutes = minutes, endedAt = at(day, 10), actualMinutes = minutes, completed = true)
        val sessions = listOf(focus(7, 30), focus(9, 30), focus(11, 300), focus(14, 60), focus(15, 40))
        val tasks = listOf(SchoolTask(id = 1, title = "a", done = true, doneAt = at(15, 9)), SchoolTask(id = 2, title = "b"), SchoolTask(id = 3, title = "c", done = true, doneAt = at(8, 9)))
        val money = listOf(FinanceTx(amount = 20_000, occurredAt = at(15, 9)), FinanceTx(amount = 5_000, occurredAt = at(8, 9)), FinanceTx(amount = 99_000, occurredAt = at(12, 9)), FinanceTx(amount = 1_000, occurredAt = at(15, 9), pending = true))
        val w = Smart.week(start, wed, sessions, tasks, listOf(water), (1..16).map { check(1, it, 8) }, money)
        assertEquals(100, w.focus); assertEquals(60, w.focusBefore)
        assertEquals(1, w.tasks); assertEquals(1, w.tasksBefore)
        assertEquals(20_000L, w.spent); assertEquals(5_000L, w.spentBefore)
        assertEquals(1f, w.habits!!); assertEquals(1, w.busiest); assertEquals(listOf(60, 40, 0, 0, 0, 0, 0), w.focusPerDay)
        assertEquals("Minum air jalan tiap hari pekan ini.", Smart.headline(w))
        assertNull(Smart.week(start, wed, sessions, tasks, emptyList(), emptyList(), null).spent)
        assertTrue(Smart.week(start, wed, emptyList(), emptyList(), emptyList(), emptyList(), null).isEmpty)
    }

    @Test
    fun memoryPageIsObeyed() {
        val times = (5..19).map { at(it, 19) }
        val auto = Smart.recall(null, times, now)!!
        assertEquals(19 * 60, auto.minute)
        assertNull("dimatikan", Smart.recall(Memory("x", enabled = false), times, now))
        val fixed = Smart.recall(Memory("x", value = "420", source = Memory.USER), times.take(1), now)!!
        assertEquals(420, fixed.minute); assertTrue(fixed.trusted)
        assertFalse("dihapus: mulai dari awal", Smart.recall(Memory("x", since = at(18, 0)), times, now)!!.trusted)
        assertNull(Smart.recall(null, times, now, since = now))
        val s = SmartSettings(learn = false, spending = true, since = 5)
        assertEquals(s, SmartSettings.decode(s.encode())); assertEquals(SmartSettings(), SmartSettings.decode(null))
    }

    @Test
    fun profileRoundTrip() {
        val p = Profile("Dera\nPutri \\ =", Activity.COLLEGE, setOf(Purpose.STUDY, Purpose.MONEY), setOf(Improve.SLEEP), "Lulus tepat waktu\nIPK 3,8", 300, 1320, Peak.NIGHT, Nudge.FEW)
        assertEquals(p, Profile.decode(p.encode()))
        assertEquals(Profile(), Profile.decode(null)); assertTrue(Profile.decode("nudge=NONE").isEmpty)
        val newer = Profile.decode("name=A\nactivity=ASTRONOT\nzodiak=Leo")
        assertNull(newer.activity); assertTrue("isian versi baru tidak hilang", "zodiak=Leo" in newer.encode())
        assertEquals(Avatar.Plant(3), Avatar.decode(Avatar.encode(Avatar.Plant(3)))); assertEquals(Avatar.Photo("QQ=="), Avatar.decode("photo:QQ==")); assertEquals(Avatar.Plant(0), Avatar.decode("aneh"))
    }

    @Test
    fun starterRemindersStayInsideTheDay() {
        val profiles = listOf(Profile(), Profile(wake = 300, sleep = 1320), Profile(wake = 600, sleep = 120), Profile(wake = 1200, sleep = 700), Profile(wake = 400, sleep = 400), Profile(wake = 360, sleep = 420, peak = Peak.NIGHT))
        for (p in profiles) for (h in StarterHabit.entries) {
            val m = h.minuteFor(p)
            assertTrue(m in 0 until 1440)
            assertFalse("$h pukul ${StudyMath.clock(m)} saat tidur ${p.sleep} ${p.wake}", p.asleep(m))
        }
    }

    @Test
    fun setupFollowsTheAnswers() {
        val student = Profile(activity = Activity.STUDENT, purposes = setOf(Purpose.STUDY), nudge = Nudge.FEW)
        val parts = SetupPlan.suggestedParts(student)
        assertTrue(TodayPart.STUDY in parts); assertFalse(TodayPart.MONEY in parts)
        val plan = SetupPlan.of(student, setOf(StarterHabit.READ, StarterHabit.WATER), parts)
        assertEquals(listOf(TodayPart.CAPTURE, TodayPart.STUDY), plan.layout.visible.take(2)); assertTrue(TodayPart.MONEY in plan.layout.hidden); assertTrue(plan.study)
        assertEquals(StarterHabit.WATER, plan.habits[0].first); assertNotNull(plan.habits[0].second); assertNull("secukupnya: satu saja", plan.habits[1].second)
        assertEquals(7, plan.layout.order.toSet().size)
    }
}
