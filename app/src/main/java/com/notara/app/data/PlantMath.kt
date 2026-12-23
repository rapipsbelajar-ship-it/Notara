package com.notara.app.data

/**
 * v2.4: tanaman virtual di Jaga diri (motivasi hari bersih). Desain Notara sendiri.
 *
 * Semuanya dihitung dari catatan hari bersih yang sudah ada ([CleanEvent]), jadi tidak
 * butuh tabel baru dan ikut backup/sinkron dengan sendirinya. Murni (diuji unit test).
 *
 * Aturan:
 * - Tiap pergantian hari sejak mulai = +1 poin (tumbuh).
 * - v3.0: tiap kebiasaan yang dicentang juga menyiram, dengan jatah harian yang sama. Tanpa hitungan
 *   hari bersih, siraman pertama tiap hari bernilai satu poin penuh, jadi tanaman tetap tumbuh dari kebiasaan.
 * - v3.1: menulis jurnal menyiram sekali sehari, berapa pun halamannya dan apa pun suasana hatinya.
 *   Tidak menulis tidak mengurangi apa-apa.
 * - Tiap "Lagi kepengen" yang ditahan = disiram: +½ poin (maks 3 kali dihitung per hari)
 *   dan mengurangi layu.
 * - Kambuh (mulai lagi dari 0) = tanaman layu 3 hari dan kehilangan separuh poinnya,
 *   tapi TIDAK mati. Layu pulih tiap hari bersih atau tiap kali menahan.
 * - 60 poin = mekar penuh: tanaman pindah ke kebun (koleksi), biji jenis berikutnya ditanam.
 */
object PlantMath {

    /** Poin disimpan dalam setengahan supaya tidak ada pembulatan pecahan. */
    private const val HALVES_PER_DAY = 2
    private const val HALVES_PER_WATER = 1
    private const val MAX_WATER_PER_DAY = 3
    const val WILT_DAYS = 3
    const val HARVEST_POINTS = 60

    class Stage(val name: String, val minPoints: Int)

    val Stages = listOf(
        Stage("Biji", 0),
        Stage("Kecambah", 1),
        Stage("Tunas", 3),
        Stage("Tanaman muda", 7),
        Stage("Tumbuh rimbun", 14),
        Stage("Berbunga", 30),
        Stage("Mekar penuh", 45)
    )

    /** Jenis tanaman (urutan tanam). Gambar & warnanya di layar Jaga diri. */
    val SpeciesNames = listOf("Daun Hati", "Kaktus Senja", "Jeruk Mungil", "Sakura Mini", "Lavender", "Bunga Matahari")

    data class Plant(
        val species: Int,
        /** Poin x2 (setengahan). */
        val halves: Int,
        val wilt: Int,
        val wateredToday: Int,
        val totalWater: Int,
        /** Hari ke berapa tanaman ini sejak ditanam. */
        val ageDays: Int
    ) {
        val points: Float get() = halves / 2f
        val stage: Int get() = Stages.indexOfLast { halves >= it.minPoints * 2 }.coerceAtLeast(0)
        val stageName: String get() = Stages[stage].name
        val speciesName: String get() = SpeciesNames[species % SpeciesNames.size]
        /** Poin sampai tahap berikutnya (atau sampai masuk kebun di tahap terakhir). */
        val nextAt: Int get() = Stages.getOrNull(stage + 1)?.minPoints ?: HARVEST_POINTS
        val nextName: String get() = Stages.getOrNull(stage + 1)?.name ?: "masuk kebun"
        val progress: Float
            get() {
                val from = Stages[stage].minPoints * 2
                val to = nextAt * 2
                return if (to <= from) 1f else ((halves - from).toFloat() / (to - from)).coerceIn(0f, 1f)
            }
        /** Pertumbuhan total 0..1 (untuk ukuran gambar). */
        val growth: Float get() = (halves / (HARVEST_POINTS * 2f)).coerceIn(0f, 1f)
    }

    data class Harvest(val species: Int, val at: Long, val days: Int) {
        val speciesName: String get() = SpeciesNames[species % SpeciesNames.size]
    }

    /** [started] = ada tanaman yang dirawat; [clean] = hitungan hari bersih berjalan. */
    data class Garden(val started: Boolean, val plant: Plant, val harvested: List<Harvest>, val clean: Boolean = started)

    private class Step(val at: Long, val event: CleanEvent?)

    /** [waters] = waktu kebiasaan dicentang yang ikut menyiram (lihat [waters]). */
    fun garden(events: List<CleanEvent>, now: Long, waters: List<Long> = emptyList()): Garden {
        val sorted = events.filter { it.at <= now }.sortedBy { it.at }
        val firstStart = sorted.firstOrNull { it.kind == CleanEvent.START || it.kind == CleanEvent.RESET }
        val counted = if (firstStart == null) emptyList() else sorted.dropWhile { it !== firstStart }
        // Urutan kejadian yang sama waktunya tetap: hari bersih dulu, baru kebiasaan.
        val steps = (counted.map { Step(it.at, it) } + waters.filter { it <= now }.map { Step(it, null) }).sortedBy { it.at }
        val origin = steps.firstOrNull()?.at ?: return Garden(false, Plant(0, 0, 0, 0, 0, 0), emptyList())

        var clean = false
        var species = 0
        var halves = 0
        var wilt = 0
        var totalWater = 0
        var plantedDay = 0
        var day = 0
        var wateredDay = -1
        var wateredCount = 0
        val harvested = mutableListOf<Harvest>()
        var lastTime = origin

        fun harvestIfReady(at: Long) {
            while (halves >= HARVEST_POINTS * 2) {
                harvested += Harvest(species, at, (day - plantedDay).coerceAtLeast(0))
                halves -= HARVEST_POINTS * 2
                species++
                plantedDay = day
                totalWater = 0
            }
        }

        fun advanceTo(targetDay: Int, at: Long) {
            while (day < targetDay) {
                day++
                if (clean) halves += HALVES_PER_DAY
                if (wilt > 0) wilt--
                harvestIfReady(at)
            }
        }

        fun water(at: Long) {
            if (wateredDay != day) { wateredDay = day; wateredCount = 0 }
            if (wateredCount < MAX_WATER_PER_DAY) halves += if (!clean && wateredCount == 0) HALVES_PER_DAY else HALVES_PER_WATER
            wateredCount++
            totalWater++
            if (wilt > 0) wilt--
            harvestIfReady(at)
        }

        for (step in steps) {
            advanceTo(CleanMath.daysBetween(origin, step.at).coerceAtLeast(day), step.at)
            val e = step.event
            when {
                e == null -> water(step.at)
                e === firstStart -> clean = true
                e.kind == CleanEvent.URGE -> water(step.at)
                e.kind == CleanEvent.RESET -> {
                    halves /= 2
                    wilt = WILT_DAYS
                }
                // START kedua (mis. ganti tanggal mulai): tidak dihukum.
                else -> Unit
            }
            lastTime = step.at
        }
        advanceTo(CleanMath.daysBetween(origin, now).coerceAtLeast(day), maxOf(lastTime, now))
        val today = CalendarMath.dayKey(now)
        return Garden(
            started = true,
            plant = Plant(
                species = species,
                halves = halves,
                wilt = wilt,
                wateredToday = steps.count { (it.event == null || it.event.kind == CleanEvent.URGE) && CalendarMath.dayKey(it.at) == today },
                totalWater = totalWater,
                ageDays = (day - plantedDay).coerceAtLeast(0)
            ),
            harvested = harvested,
            clean = firstStart != null
        )
    }

    /**
     * Centang kebiasaan sejak [from] sebagai waktu siram. Yang dicentang belakangan untuk hari lain dihitung di
     * harinya sendiri, dan satu kebiasaan hanya sekali per hari (dijaga tabelnya).
     */
    fun waters(checks: List<HabitCheck>, from: Long): List<Long> {
        if (from <= 0L) return emptyList()
        val first = CalendarMath.dayKey(from)
        return checks.filter { it.dayKey >= first }.map { c ->
            if (CalendarMath.dayKey(c.createdAt) == c.dayKey) c.createdAt else HabitMath.startOfDayKey(c.dayKey) + 12 * 60 * 60_000L
        }.sorted()
    }

    /** Hari-hari menulis jurnal, satu siraman per hari. Yang disimpan hanya tanggalnya, bukan isi atau suasana hatinya. */
    fun journalWaters(days: String?): List<Long> = decodeDays(days).map { HabitMath.startOfDayKey(it) + 20 * 60 * 60_000L }

    fun decodeDays(text: String?): List<Int> = text.orEmpty().split(',').mapNotNull { it.toIntOrNull()?.takeIf { d -> d in 20200101..29991231 } }.distinct().sorted()
    fun withDay(text: String?, dayKey: Int): String = (decodeDays(text) + dayKey).distinct().sorted().joinToString(",")
}
