package com.notara.app.data

/** Kegiatan utama; menentukan template dan bagian mana yang ditaruh di depan. */
enum class Activity(val label: String) { STUDENT("Pelajar"), COLLEGE("Mahasiswa"), WORKER("Pekerja"), OTHER("Lainnya");
    val studies: Boolean get() = this == STUDENT || this == COLLEGE
}

/** Untuk apa Notara dipakai. */
enum class Purpose(val label: String) { NOTES("Mencatat"), STUDY("Belajar"), PLAN("Ingat jadwal"), HABITS("Bangun kebiasaan"), MONEY("Atur uang"), JOURNAL("Menulis jurnal") }

/** Yang ingin jadi lebih baik; menentukan saran mana yang didahulukan. */
enum class Improve(val label: String) { FOCUS("Lebih fokus"), TIME("Mengatur waktu"), CONSISTENT("Lebih konsisten"), SLEEP("Tidur cukup"), HEALTH("Badan lebih sehat"), SAVING("Lebih hemat") }

/** Kapan biasanya paling bertenaga. [from] dan [to] dalam jam. */
enum class Peak(val label: String, val hint: String, val from: Int, val to: Int) {
    MORNING("Pagi", "5 sampai 11", 5, 11), DAY("Siang", "11 sampai 15", 11, 15), AFTERNOON("Sore", "15 sampai 19", 15, 19), NIGHT("Malam", "19 sampai 24", 19, 24)
}

/** Seberapa sering Notara boleh mengingatkan hal yang kamu pilih sendiri. */
enum class Nudge(val label: String, val hint: String) {
    NORMAL("Tiap hari", "Kebiasaan yang kamu pilih diingatkan sekali sehari"),
    FEW("Secukupnya", "Hanya satu kebiasaan yang diingatkan"),
    NONE("Tidak usah", "Kebiasaan dibuat tanpa pengingat")
}

/** Kebiasaan yang ditawarkan di awal. [hour] = jam yang masuk akal; null = dekat waktu tidur atau bangun. */
enum class StarterHabit(val label: String, val icon: Int, private val minute: Int?) {
    WATER("Minum air", 0, 10 * 60), READ("Baca buku", 3, null), SPORT("Olahraga", 1, 16 * 60 + 30), STUDY("Belajar 30 menit", 11, null),
    WORSHIP("Ibadah", 4, null), JOURNAL("Menulis jurnal", 10, null), TIDY("Rapikan kamar", 8, null), SAVE("Menabung", 7, 19 * 60);

    /** Jam pengingat yang diusulkan, selalu di antara bangun dan tidur. */
    fun minuteFor(p: Profile): Int {
        val wake = p.wake ?: Profile.WAKE
        val awake = Math.floorMod((p.sleep ?: Profile.SLEEP) - wake, DAY).let { if (it == 0) DAY else it }
        val since = when (this) {
            STUDY -> Math.floorMod((p.peak?.let { it.from * 60 + 60 } ?: 19 * 60) - wake, DAY)
            READ -> awake - 60
            JOURNAL -> awake - 45
            WORSHIP -> 15
            TIDY -> 30
            else -> Math.floorMod(minute!! - wake, DAY)
        }
        return Math.floorMod(wake + since.coerceIn(0, (awake - 15).coerceAtLeast(0)), DAY) / 5 * 5
    }

    private companion object { const val DAY = 24 * 60 }
}

/**
 * v3.0: profil pengguna. Semua isian boleh kosong. Disimpan di tabel `personal` (database terenkripsi)
 * sebagai baris "kunci=isi", supaya isian baru di versi berikutnya tidak merusak yang lama.
 */
data class Profile(
    val name: String = "",
    val activity: Activity? = null,
    val purposes: Set<Purpose> = emptySet(),
    val improve: Set<Improve> = emptySet(),
    /** Tujuan pribadi dengan kata-kata sendiri. */
    val goal: String = "",
    /** Menit sejak 00.00. */
    val wake: Int? = null,
    val sleep: Int? = null,
    val peak: Peak? = null,
    val nudge: Nudge = Nudge.NORMAL,
    /** Baris versi lebih baru yang tidak dikenal, dipertahankan. */
    val rest: List<String> = emptyList()
) {
    val firstName: String get() = name.trim().substringBefore(' ')
    val isEmpty: Boolean get() = copy(nudge = Nudge.NORMAL, rest = emptyList()) == Profile()

    fun encode(): String = buildList {
        fun put(key: String, value: String) { if (value.isNotEmpty()) add("$key=" + value.replace("\\", "\\\\").replace("\n", "\\n")) }
        put("name", name.trim()); put("activity", activity?.name.orEmpty())
        put("purposes", purposes.sorted().joinToString(",") { it.name }); put("improve", improve.sorted().joinToString(",") { it.name })
        put("goal", goal.trim()); put("wake", wake?.toString().orEmpty()); put("sleep", sleep?.toString().orEmpty())
        put("peak", peak?.name.orEmpty()); if (nudge != Nudge.NORMAL) put("nudge", nudge.name)
        addAll(rest)
    }.joinToString("\n")

    /** Dalam rentang ini tidak ada saran pengingat. Tanpa isian, dianggap tidur 22.30 sampai 05.30. */
    fun asleep(minute: Int): Boolean {
        val from = sleep ?: SLEEP
        val to = wake ?: WAKE
        return if (from == to) false else if (from < to) minute in from until to else minute >= from || minute < to
    }

    companion object {
        const val WAKE = 5 * 60 + 30
        const val SLEEP = 22 * 60 + 30
        const val NAME_MAX = 40
        const val GOAL_MAX = 200

        private inline fun <reified T : Enum<T>> named(text: String): T? = enumValues<T>().firstOrNull { it.name == text }
        private inline fun <reified T : Enum<T>> set(text: String): Set<T> = text.split(',').mapNotNull { named<T>(it) }.toSet()

        fun decode(text: String?): Profile {
            var p = Profile()
            val rest = mutableListOf<String>()
            text?.lineSequence()?.forEach { line ->
                val key = line.substringBefore('=', "")
                val value = unescape(line.substringAfter('=', ""))
                when (key) {
                    "" -> Unit
                    "name" -> p = p.copy(name = value.take(NAME_MAX))
                    "activity" -> p = p.copy(activity = named<Activity>(value))
                    "purposes" -> p = p.copy(purposes = set(value))
                    "improve" -> p = p.copy(improve = set(value))
                    "goal" -> p = p.copy(goal = value.take(GOAL_MAX))
                    "wake" -> p = p.copy(wake = value.toIntOrNull()?.takeIf { it in 0 until 1440 })
                    "sleep" -> p = p.copy(sleep = value.toIntOrNull()?.takeIf { it in 0 until 1440 })
                    "peak" -> p = p.copy(peak = named<Peak>(value))
                    "nudge" -> p = p.copy(nudge = named<Nudge>(value) ?: Nudge.NORMAL)
                    else -> rest += line
                }
            }
            return p.copy(rest = rest)
        }

        private fun unescape(s: String): String {
            if ('\\' !in s) return s
            val out = StringBuilder()
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) { out.append(if (s[i + 1] == 'n') '\n' else s[i + 1]); i += 2 } else out.append(s[i++])
            }
            return out.toString()
        }
    }
}

/** Gambar profil: tanaman bawaan ("plant:2") atau foto kecil ("photo:" + JPEG base64). */
sealed interface Avatar {
    data class Plant(val index: Int) : Avatar
    data class Photo(val base64: String) : Avatar

    companion object {
        fun decode(text: String?): Avatar = when {
            text == null -> Plant(0)
            text.startsWith("photo:") && text.length > 6 -> Photo(text.substring(6))
            else -> Plant(text.removePrefix("plant:").toIntOrNull()?.coerceIn(0, 7) ?: 0)
        }
        fun encode(a: Avatar): String = when (a) { is Plant -> "plant:${a.index}"; is Photo -> "photo:${a.base64}" }
    }
}

/** Apa yang disiapkan dari jawaban di awal. Diperlihatkan dulu di ringkasan, baru dijalankan. */
class SetupPlan(val layout: TodayLayout, val study: Boolean, val habits: List<Pair<StarterHabit, Int?>>) {
    companion object {
        fun of(p: Profile, habits: Set<StarterHabit>, parts: Set<TodayPart>): SetupPlan {
            // Yang dijawab penting naik ke atas; urutan sisanya tetap bawaan.
            fun rank(part: TodayPart): Int = when (part) {
                TodayPart.CAPTURE -> 0
                TodayPart.STUDY -> if (p.activity?.studies == true || Purpose.STUDY in p.purposes) 1 else 4
                TodayPart.AGENDA -> if (Purpose.PLAN in p.purposes) 1 else 2
                TodayPart.HABITS -> if (Purpose.HABITS in p.purposes) 2 else 3
                TodayPart.MOOD -> if (Purpose.JOURNAL in p.purposes) 3 else 5
                TodayPart.MONEY -> if (Purpose.MONEY in p.purposes) 3 else 6
                TodayPart.PLANT -> 9
            }
            val order = TodayPart.entries.sortedBy(::rank)
            val hidden = TodayPart.entries.filter { it != TodayPart.CAPTURE && it != TodayPart.AGENDA && it !in parts }.toSet()
            val timed = habits.sorted().mapIndexed { i, h ->
                h to when (p.nudge) { Nudge.NORMAL -> h.minuteFor(p); Nudge.FEW -> if (i == 0) h.minuteFor(p) else null; Nudge.NONE -> null }
            }
            return SetupPlan(TodayLayout(order, hidden), TodayPart.STUDY in parts, timed)
        }

        /** Bagian yang sudah tercentang sebelum pengguna memilih sendiri. */
        fun suggestedParts(p: Profile): Set<TodayPart> = buildSet {
            add(TodayPart.HABITS); add(TodayPart.PLANT)
            if (p.activity?.studies == true || Purpose.STUDY in p.purposes || Improve.FOCUS in p.improve) add(TodayPart.STUDY)
            if (Purpose.MONEY in p.purposes || Improve.SAVING in p.improve || p.purposes.isEmpty()) add(TodayPart.MONEY)
            if (Purpose.JOURNAL in p.purposes || p.purposes.isEmpty()) add(TodayPart.MOOD)
        }
    }
}
