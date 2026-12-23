package com.notara.app.data

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Saklar saran pintar. [learn] mati = tidak ada yang dihitung atau dicatat. [since] = semua dihapus pada saat ini. */
data class SmartSettings(val learn: Boolean = true, val greeting: Boolean = true, val ideas: Boolean = true, val weekly: Boolean = true, val spending: Boolean = false, val since: Long = 0) {
    fun encode() = listOf("learn" to learn, "greeting" to greeting, "ideas" to ideas, "weekly" to weekly, "spending" to spending).joinToString(",") { "${it.first}=${if (it.second) 1 else 0}" } + ",since=$since"

    companion object {
        fun decode(text: String?): SmartSettings {
            val m = text.orEmpty().split(',').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            fun on(key: String, default: Boolean) = when (m[key]) { "1" -> true; "0" -> false; else -> default }
            return SmartSettings(on("learn", true), on("greeting", true), on("ideas", true), on("weekly", true), on("spending", false), m["since"]?.toLongOrNull() ?: 0L)
        }
    }
}

/**
 * v3.0: Notara Intelligence Lite. Hitungan biasa atas data yang sudah ada di HP: rata-rata bergerak,
 * frekuensi, bobot kebaruan, dan sebaran jam. Tanpa model bahasa, tanpa internet, tanpa proses latar.
 * Isi catatan, jurnal, dan brankas tidak pernah masuk ke sini; yang dipakai hanya waktu dan jumlah.
 *
 * Semua fungsi murni dan menerima "sekarang" dari luar. Data yang belum cukup menghasilkan null,
 * bukan tebakan.
 */
object Smart {
    /** Data dua pekan lalu berbobot separuh data hari ini. */
    private const val HALF_LIFE = 14.0
    private const val MIN_SAMPLES = 7
    private const val DAY = 86_400_000L

    /** Kebiasaan waktu: [minute] sejak 00.00, [sure] 0..1, dari [samples] kejadian. */
    data class Usual(val minute: Int, val sure: Float, val samples: Int) {
        val trusted: Boolean get() = sure >= 0.5f && samples >= MIN_SAMPLES
    }

    private fun weight(at: Long, now: Long) = exp(-ln(2.0) * max(0L, now - at) / (HALF_LIFE * DAY))

    /**
     * Jam yang paling sering, dari kejadian [times]. Dicari jendela dua jam dengan bobot terbesar,
     * lalu rata-rata berbobot di dalamnya. Yakin bila sebagian besar kejadian memang jatuh di jendela itu.
     */
    fun usual(times: List<Long>, now: Long): Usual? {
        val recent = times.filter { it <= now && now - it < 90 * DAY }
        if (recent.isEmpty()) return null
        val points = recent.map { StudyMath.minuteOfDay(it) to weight(it, now) }
        val total = points.sumOf { it.second }
        if (total <= 0.0) return null
        fun near(center: Int) = points.filter { gap(it.first, center) <= 60 }
        val center = points.map { it.first }.distinct().maxBy { c -> near(c).sumOf { it.second * (1.0 - gap(it.first, c) / 240.0) } }
        val inside = near(center)
        val shift = inside.sumOf { signedGap(it.first, center) * it.second } / inside.sumOf { it.second }
        val share = inside.sumOf { it.second } / total
        return Usual(Math.floorMod(center + shift.roundToInt(), 1440), (share * min(1.0, recent.size / 10.0)).toFloat(), recent.size)
    }

    /** Seperti [usual], tetapi menuruti koreksi, saklar, dan penghapusan di halaman ingatan. */
    fun recall(memory: Memory?, times: List<Long>, now: Long, since: Long = 0): Usual? {
        if (memory?.enabled == false) return null
        memory?.value?.toIntOrNull()?.takeIf { it in 0 until 1440 }?.let { return Usual(it, 1f, max(MIN_SAMPLES, times.size)) }
        val from = max(since, memory?.since ?: 0L)
        return usual(times.filter { it >= from }, now)
    }

    /** Jarak dua waktu pada jam 24 jam, dalam menit. */
    fun gap(a: Int, b: Int): Int = abs(signedGap(a, b))
    private fun signedGap(a: Int, b: Int): Int = Math.floorMod(a - b + 720, 1440) - 720

    // ------------------------------------------------------------ kebiasaan

    /** Bagaimana satu kebiasaan berjalan. Hari sebelum kebiasaan dibuat tidak dihitung. */
    data class HabitTrend(val habit: Habit, val week: Float, val month: Float, val before: Float?, val usual: Usual?, val strong: Int?, val weak: Int?, val streak: Int, val days: Int)

    fun habitTrend(habit: Habit, checks: List<HabitCheck>, now: Long, since: Long = 0, memory: Memory? = null): HabitTrend {
        val mine = checks.filter { it.habitId == habit.id }
        val days = mine.map { it.dayKey }.toSet()
        val today = CalendarMath.dayKey(now)
        val first = minOf(CalendarMath.dayKey(habit.createdAt), days.minOrNull() ?: today)
        // Hari ini baru dihitung kalau sudah dicentang: harinya belum selesai.
        val end = if (today in days) today else HabitMath.addDays(today, -1)
        fun rate(from: Int, count: Int): Float? {
            val list = (0 until count).map { HabitMath.addDays(from, -it) }.filter { it >= first }
            return if (list.isEmpty()) null else list.count { it in days } / list.size.toFloat()
        }
        val lived = HabitMath.lastDays(end, 56).filter { it >= first }
        val byDay = lived.groupBy { StudyMath.dayOfWeek(HabitMath.startOfDayKey(it)) }.filter { it.value.size >= 3 }.mapValues { (_, l) -> l.count { it in days } / l.size.toFloat() }
        val spread = if (byDay.size == 7) byDay.values.max() - byDay.values.min() else 0f
        return HabitTrend(
            habit, rate(end, 7) ?: 0f, rate(end, 30) ?: 0f, rate(HabitMath.addDays(end, -7), 7),
            // Centang yang dibuat untuk hari lain (menyusul) tidak menunjukkan jam sebenarnya.
            recall(memory, mine.filter { CalendarMath.dayKey(it.createdAt) == it.dayKey }.map { it.createdAt }, now, since),
            if (spread >= 0.35f) byDay.maxBy { it.value }.key else null, if (spread >= 0.35f) byDay.minBy { it.value }.key else null,
            HabitMath.streak(days, today), lived.size
        )
    }

    // ------------------------------------------------------------ saran

    /** Usulan yang baru berjalan setelah pengguna menekan tombolnya. */
    sealed interface Idea {
        /** Tetap sama selama isinya sama, dipakai untuk "Nanti saja". */
        val key: String
        val text: String
        val why: String

        data class MoveHabit(val habit: Habit, val to: Int, override val why: String) : Idea {
            override val key get() = "pindah:${habit.id}"
            override val text get() = "Pindahkan pengingat ${habit.name} ke ${StudyMath.clock(to)}?"
        }
        data class AddHabitReminder(val habit: Habit, val at: Int, override val why: String) : Idea {
            override val key get() = "ingatkan:${habit.id}"
            override val text get() = "Ingatkan ${habit.name} tiap ${StudyMath.clock(at)}?"
        }
        data class StudyReminder(val at: Int, override val why: String) : Idea {
            override val key get() = "belajar"
            override val text get() = "Pasang pengingat belajar tiap ${StudyMath.clock(at)}?"
        }
        data class SleepReminder(val at: Int, override val why: String) : Idea {
            override val key get() = "tidur"
            override val text get() = "Ingatkan siap-siap tidur ${StudyMath.clock(at)}?"
        }
        data class RaisePart(val part: TodayPart, override val why: String) : Idea {
            override val key get() = "naik:${part.name}"
            override val text get() = "Taruh ${part.label} lebih atas di Hari ini?"
        }
    }

    /** Jam yang dianjurkan dibulatkan ke seperempat jam dan sedikit sebelum waktu biasanya. */
    private fun round(minute: Int) = Math.floorMod((minute + 7) / 15 * 15, 1440)

    fun ideas(
        profile: Profile, trends: List<HabitTrend>, reminders: List<Reminder>, study: Usual?, studyOn: Boolean, layout: TodayLayout, arrangedAt: Long, opens: List<UsageStat>,
        /** Kunci saran yang ditolak dan kapan. */
        refused: Map<String, Long>, now: Long
    ): List<Idea> = buildList {
        trends.filter { !it.habit.archived }.forEach { t ->
            val u = t.usual ?: return@forEach
            if (!u.trusted || profile.asleep(u.minute)) return@forEach
            val done = "Biasanya kamu mencentangnya sekitar ${StudyMath.clock(u.minute)}, dari ${u.samples} centang terakhir."
            if (t.habit.hasReminder) {
                // Dipindah hanya kalau bedanya jelas; pengingat yang sudah pas dibiarkan.
                if (gap(t.habit.remindMinutes, u.minute) >= 75) add(Idea.MoveHabit(t.habit, round(u.minute), done + " Pengingatnya ${StudyMath.clock(t.habit.remindMinutes)}."))
            } else if (t.month < 0.75f && t.days >= 10) add(Idea.AddHabitReminder(t.habit, round(u.minute), done))
        }
        if (studyOn && study != null && study.trusted && !profile.asleep(study.minute) && reminders.none { it.enabled && it.repeatType != RepeatType.NONE && gap(StudyMath.minuteOfDay(it.triggerAt), study.minute) < 60 })
            add(Idea.StudyReminder(round(study.minute), "Fokusmu paling sering mulai sekitar ${StudyMath.clock(study.minute)}, dari ${study.samples} sesi."))
        if (Improve.SLEEP in profile.improve && profile.sleep != null) {
            val at = Math.floorMod(profile.sleep - 30, 1440)
            if (reminders.none { it.enabled && it.repeatType != RepeatType.NONE && gap(StudyMath.minuteOfDay(it.triggerAt), at) < 45 }) add(Idea.SleepReminder(at, "Kamu ingin tidur cukup dan biasa tidur ${StudyMath.clock(profile.sleep)}."))
        }
        // Susunan yang diatur sendiri tidak pernah diutak-atik; sebulan setelahnya pun hanya diusulkan.
        if (now - arrangedAt > 30 * DAY) raise(layout, opens, now)?.let(::add)
    }.filter { now - (refused[it.key] ?: 0L) > 30 * DAY }

    private val partOf = mapOf("tab.finance" to TodayPart.MONEY, "tab.self" to TodayPart.HABITS, "study" to TodayPart.STUDY, "tab.calendar" to TodayPart.AGENDA)

    private fun raise(layout: TodayLayout, opens: List<UsageStat>, now: Long): Idea.RaisePart? {
        val from = HabitMath.addDays(CalendarMath.dayKey(now), -20).toLong()
        val recent = opens.filter { it.dayKey >= from && it.kind in partOf }
        val total = recent.sumOf { it.count }
        val days = recent.map { it.dayKey }.distinct().size
        if (days < 10 || total < 40) return null
        val (kind, count) = recent.groupBy { it.kind }.mapValues { (_, l) -> l.sumOf { it.count } }.maxBy { it.value }
        val part = partOf.getValue(kind)
        val shown = layout.visible.filter { it != TodayPart.CAPTURE && it != TodayPart.PLANT }
        if (count < total * 0.5f || shown.indexOf(part) < 2) return null
        return Idea.RaisePart(part, "Bagian ini yang paling sering kamu buka dalam $days hari terakhir.")
    }

    // ------------------------------------------------------------ sapaan

    class Facts(
        val tasksDue: Int, val lessons: Int, val plans: Int, val habitsDone: Int, val habits: Int, val focusMinutes: Int,
        /** Judul berikutnya, sudah lengkap dengan waktunya. */
        val next: String? = null, val late: Int = 0
    )

    private fun count(n: Int, what: String) = "$n $what"
    private fun join(parts: List<String>): String = if (parts.size < 2) parts.firstOrNull().orEmpty() else parts.dropLast(1).joinToString(", ") + " dan " + parts.last()

    /** Kalimat di bawah sapaan. [hour] 0..23. Malam melihat ke belakang, pagi melihat ke depan. */
    fun line(profile: Profile, f: Facts, hour: Int, minute: Int = 0): String {
        val late = if (f.late > 0) " ${f.late} pengingat terlewat." else ""
        val evening = hour >= 18
        if (hour < 4 || profile.sleep != null && profile.asleep(hour * 60 + minute) && hour !in 4..11) {
            return (if (f.habits > 0 && f.habitsDone == f.habits) "Semua kebiasaan hari ini beres. " else "") + "Sudah waktunya istirahat, sisanya bisa besok."
        }
        if (evening && f.habits > 0) {
            val plans = when { f.next != null -> " Masih ada ${f.next}."; f.tasksDue > 0 -> " Masih ada ${count(f.tasksDue, "tugas")}."; else -> "" }
            return when (f.habitsDone) {
                0 -> "Belum ada kebiasaan yang dicentang. Satu yang ringan saja sudah cukup."
                f.habits -> "Kamu sudah menyelesaikan semua ${f.habits} kebiasaan hari ini."
                else -> "Kamu sudah menyelesaikan ${f.habitsDone} dari ${f.habits} kebiasaan hari ini."
            } + plans + late
        }
        val parts = buildList {
            if (f.tasksDue > 0) add(count(f.tasksDue, "tugas"))
            if (f.lessons > 0) add(count(f.lessons, "pelajaran"))
            if (f.plans > 0) add(count(f.plans, "rencana"))
        }
        return when {
            f.plans == 1 && parts.size == 1 && f.next != null -> "Tinggal ${f.next}.$late"
            parts.isNotEmpty() -> "Hari ini ada ${join(parts)}." + (f.next?.let { " Yang terdekat $it." } ?: "") + late
            f.next != null -> "Yang terdekat ${f.next}.$late"
            f.late > 0 -> late.trim()
            f.habits > 0 && f.habitsDone == f.habits -> "Rencana kosong dan semua kebiasaan beres. Nikmati harimu."
            f.habits > 0 -> "Belum ada rencana. Ada ${f.habits - f.habitsDone} kebiasaan yang bisa dimulai."
            else -> "Belum ada rencana hari ini."
        }
    }

    // ------------------------------------------------------------ ringkasan pekan

    /** Satu pekan dibanding pekan sebelumnya sampai hari dan jam yang sama. */
    data class Week(
        val from: Long, val focus: Int, val focusBefore: Int, val tasks: Int, val tasksBefore: Int, val habits: Float?, val habitsBefore: Float?,
        val spent: Long?, val spentBefore: Long?, val best: HabitTrend?, val slipping: HabitTrend?, val busiest: Int?, val focusPerDay: List<Int>
    ) {
        val isEmpty: Boolean get() = focus == 0 && tasks == 0 && habits == null && (spent ?: 0L) == 0L
    }

    fun week(
        start: Long, now: Long, sessions: List<FocusSession>, tasks: List<SchoolTask>, habits: List<Habit>, checks: List<HabitCheck>,
        /** null = pengeluaran tidak ikut. */
        finance: List<FinanceTx>?
    ): Week {
        val end = min(now, CalendarMath.addDays(start, 7))
        val prev = CalendarMath.addDays(start, -7)
        val prevEnd = prev + (end - start)
        fun done(a: Long, b: Long) = tasks.count { it.done && it.doneAt in a until b }
        fun spent(a: Long, b: Long) = finance?.filter { !it.pending && it.txType == TxType.EXPENSE && it.occurredAt in a until b }?.sumOf { it.amount }
        val active = habits.filter { !it.archived }
        val today = CalendarMath.dayKey(now)
        fun rate(a: Long, b: Long): Float? {
            val days = (0..6).map { CalendarMath.addDays(a, it) }.filter { it < b }.map { CalendarMath.dayKey(it) }
            val marks = checks.mapTo(HashSet()) { it.habitId to it.dayKey }
            var all = 0
            var ok = 0
            // Hari ini belum selesai, jadi yang belum dicentang tidak dihitung bolong.
            for (h in active) for (d in days) { val on = (h.id to d) in marks; if (on || d >= CalendarMath.dayKey(h.createdAt) && d != today) { all++; if (on) ok++ } }
            return if (all < 3) null else ok / all.toFloat()
        }
        val trends = active.map { habitTrend(it, checks, end - 1) }.filter { it.days >= 7 }
        val perDay = (0..6).map { d -> CalendarMath.addDays(start, d).let { StudyMath.focusMinutes(sessions, it, CalendarMath.addDays(it, 1)) } }
        return Week(
            start, StudyMath.focusMinutes(sessions, start, end), StudyMath.focusMinutes(sessions, prev, prevEnd), done(start, end), done(prev, prevEnd),
            rate(start, end), rate(prev, prevEnd), spent(start, end), spent(prev, prevEnd),
            trends.filter { it.week >= 0.6f }.maxByOrNull { it.week }, trends.filter { it.before != null && it.before - it.week >= 0.3f }.maxByOrNull { it.before!! - it.week },
            perDay.withIndex().filter { it.value > 0 }.maxByOrNull { it.value }?.let { it.index + 1 }, perDay
        )
    }

    /** Kalimat pembuka ringkasan pekan: apa adanya, tanpa menghakimi. */
    fun headline(w: Week, past: Boolean = false): String { val at = if (past) "pekan lalu" else "pekan ini"; val before = if (past) "pekan sebelumnya" else "pekan lalu"; return when {
        w.isEmpty -> "Belum cukup catatan untuk dirangkum $at."
        w.best != null && w.best.week >= 0.99f -> "${w.best.habit.name} jalan tiap hari $at."
        w.focusBefore >= 30 && w.focus > w.focusBefore * 1.15f -> "Kamu belajar ${duration(w.focus - w.focusBefore)} lebih lama dari $before."
        w.habits != null && w.habitsBefore != null && w.habits > w.habitsBefore + 0.1f -> "Kebiasaanmu lebih rutin dari $before."
        w.tasks > 0 -> "Kamu menuntaskan ${w.tasks} tugas $at."
        w.focus > 0 -> "Kamu belajar ${duration(w.focus)} $at."
        w.best != null -> "${w.best.habit.name} paling sering kamu lakukan $at."
        else -> "${at.replaceFirstChar(Char::uppercase)} berjalan pelan, dan itu tidak apa-apa."
    } }

    fun duration(minutes: Int): String = when { minutes < 60 -> "$minutes menit"; minutes % 60 == 0 -> "${minutes / 60} jam"; else -> "${minutes / 60} jam ${minutes % 60} menit" }

    /** "naik 20%", "turun 1 jam", "sama"; null bila pekan lalu kosong. */
    fun change(now: Int, before: Int, past: Boolean = false, say: (Int) -> String): String? = when {
        before == 0 -> null
        now == before -> if (past) "sama dengan pekan sebelumnya" else "sama dengan pekan lalu"
        now > before -> "${say(now - before)} lebih banyak"
        else -> "${say(before - now)} lebih sedikit"
    }
}
