package com.notara.app.data

import java.util.Calendar

/** v2.1: hitungan murni untuk jadwal pelajaran, tugas, dan timer fokus (diuji unit test). */
object StudyMath {

    val DayNames = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")
    val DayShort = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

    /** 1 = Senin ... 7 = Minggu. */
    fun dayOfWeek(millis: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return isoDay(c.get(Calendar.DAY_OF_WEEK))
    }

    /** Calendar.SUNDAY(1)..SATURDAY(7) -> 1 = Senin ... 7 = Minggu. */
    fun isoDay(calendarDay: Int): Int = if (calendarDay == Calendar.SUNDAY) 7 else calendarDay - 1

    fun minuteOfDay(millis: Long): Int {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
    }

    /** "07.30" dari menit sejak 00.00. */
    fun clock(minute: Int): String {
        val m = minute.coerceIn(0, 24 * 60 - 1)
        return "%02d.%02d".format(m / 60, m % 60)
    }

    fun slotsOn(slots: List<ClassSlot>, day: Int): List<ClassSlot> =
        slots.filter { it.dayOfWeek == day }.sortedWith(compareBy({ it.startMinute }, { it.endMinute }))

    /** Status satu jam pelajaran terhadap [nowMinute] (hari yang sama). */
    enum class SlotState { DONE, NOW, NEXT, LATER }

    /** Status tiap jam pelajaran di hari ini (urut). Hanya satu yang NEXT. */
    fun todayStates(slotsToday: List<ClassSlot>, nowMinute: Int): List<Pair<ClassSlot, SlotState>> {
        var nextGiven = false
        return slotsToday.map { s ->
            val state = when {
                nowMinute >= s.endMinute -> SlotState.DONE
                nowMinute >= s.startMinute -> SlotState.NOW
                !nextGiven -> { nextGiven = true; SlotState.NEXT }
                else -> SlotState.LATER
            }
            s to state
        }
    }

    /** Jam pelajaran yang bentrok dengan [slot] di hari yang sama (selain dirinya). */
    fun clashes(slots: List<ClassSlot>, slot: ClassSlot): List<ClassSlot> =
        slots.filter {
            it.id != slot.id && it.dayOfWeek == slot.dayOfWeek &&
                it.startMinute < slot.endMinute && slot.startMinute < it.endMinute
        }

    fun validSlot(startMinute: Int, endMinute: Int): Boolean =
        startMinute in 0 until 24 * 60 && endMinute in 1..24 * 60 && endMinute > startMinute

    // ------------------------------------------------------------ Tugas

    enum class TaskGroup(val title: String) {
        OVERDUE("Lewat tenggat"),
        TODAY("Hari ini"),
        TOMORROW("Besok"),
        WEEK("7 hari ke depan"),
        LATER("Nanti"),
        NO_DUE("Tanpa tenggat"),
        DONE("Selesai")
    }

    fun groupOf(task: SchoolTask, now: Long): TaskGroup {
        if (task.done) return TaskGroup.DONE
        if (!task.hasDue) return TaskGroup.NO_DUE
        val today = CalendarMath.startOfDay(now)
        val tomorrow = CalendarMath.addDays(today, 1)
        return when {
            task.dueAt < now -> TaskGroup.OVERDUE
            task.dueAt < tomorrow -> TaskGroup.TODAY
            task.dueAt < CalendarMath.addDays(today, 2) -> TaskGroup.TOMORROW
            task.dueAt < CalendarMath.addDays(today, 8) -> TaskGroup.WEEK
            else -> TaskGroup.LATER
        }
    }

    /** Tugas dikelompokkan (grup kosong tidak ikut), urut tenggat terdekat. */
    fun grouped(tasks: List<SchoolTask>, now: Long): List<Pair<TaskGroup, List<SchoolTask>>> {
        val byGroup = tasks.groupBy { groupOf(it, now) }
        return TaskGroup.entries.mapNotNull { g ->
            val list = byGroup[g] ?: return@mapNotNull null
            val sorted = when (g) {
                TaskGroup.DONE -> list.sortedByDescending { it.doneAt }
                TaskGroup.NO_DUE -> list.sortedByDescending { it.createdAt }
                else -> list.sortedBy { it.dueAt }
            }
            g to sorted
        }
    }

    /** Tugas yang perlu tampil di Hari ini: lewat tenggat, hari ini, besok (maks [limit]). */
    fun forToday(tasks: List<SchoolTask>, now: Long, limit: Int = 5): List<SchoolTask> {
        val wanted = setOf(TaskGroup.OVERDUE, TaskGroup.TODAY, TaskGroup.TOMORROW)
        return tasks.filter { groupOf(it, now) in wanted }.sortedBy { it.dueAt }.take(limit)
    }

    /** Waktu pengingat tugas, atau null bila tidak perlu (tanpa tenggat/pengingat, selesai). */
    fun reminderTime(task: SchoolTask): Long? {
        if (task.done || !task.hasReminder) return null
        return task.dueAt - task.remindBefore * 60_000L
    }

    // ------------------------------------------------------------ Fokus

    /** Menit fokus yang tercatat di rentang [from, to). Sesi yang sedang jalan tidak dihitung. */
    fun focusMinutes(sessions: List<FocusSession>, from: Long, to: Long): Int =
        sessions.filter { it.endedAt > 0 && it.startedAt in from until to }.sumOf { it.actualMinutes }

    /** Hari beruntun (sampai hari ini/kemarin) dengan minimal satu sesi fokus selesai. */
    fun focusStreak(sessions: List<FocusSession>, todayKey: Int): Int {
        val days = sessions.filter { it.completed }.map { CalendarMath.dayKey(it.startedAt) }.toSet()
        return HabitMath.streak(days, todayKey)
    }

    /** Senin minggu ini (00.00). */
    fun weekStart(now: Long): Long {
        val day = dayOfWeek(now)
        return CalendarMath.addDays(CalendarMath.startOfDay(now), -(day - 1))
    }
}
