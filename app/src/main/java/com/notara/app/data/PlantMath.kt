package com.notara.app.data

/**
 * v2.4: tanaman virtual di Jaga diri (motivasi hari bersih). Desain Notara sendiri.
 *
 * Semuanya dihitung dari catatan hari bersih yang sudah ada ([CleanEvent]), jadi tidak
 * butuh tabel baru dan ikut backup/sinkron dengan sendirinya. Murni (diuji unit test).
 *
 * Aturan:
 * - Tiap pergantian hari sejak mulai = +1 poin (tumbuh).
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

    data class Garden(val started: Boolean, val plant: Plant, val harvested: List<Harvest>)

    fun garden(events: List<CleanEvent>, now: Long): Garden {
        val sorted = events.filter { it.at <= now }.sortedBy { it.at }
        val firstStart = sorted.firstOrNull { it.kind == CleanEvent.START || it.kind == CleanEvent.RESET }
            ?: return Garden(false, Plant(0, 0, 0, 0, 0, 0), emptyList())
        val origin = firstStart.at

        var species = 0
        var halves = 0
        var wilt = 0
        var totalWater = 0
        var plantedDay = 0
        var day = 0
        val wateredPerDay = HashMap<Int, Int>()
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
                halves += HALVES_PER_DAY
                if (wilt > 0) wilt--
                harvestIfReady(at)
            }
        }

        for (e in sorted.dropWhile { it !== firstStart }.drop(1)) {
            val d = CleanMath.daysBetween(origin, e.at).coerceAtLeast(day)
            advanceTo(d, e.at)
            when (e.kind) {
                CleanEvent.URGE -> {
                    val n = wateredPerDay[day] ?: 0
                    if (n < MAX_WATER_PER_DAY) {
                        halves += HALVES_PER_WATER
                        wateredPerDay[day] = n + 1
                    }
                    totalWater++
                    if (wilt > 0) wilt--
                    harvestIfReady(e.at)
                }
                CleanEvent.RESET -> {
                    halves /= 2
                    wilt = WILT_DAYS
                }
                // START kedua (mis. ganti tanggal mulai): tidak dihukum.
                else -> Unit
            }
            lastTime = e.at
        }
        advanceTo(CleanMath.daysBetween(origin, now).coerceAtLeast(day), maxOf(lastTime, now))
        val today = day
        return Garden(
            started = true,
            plant = Plant(
                species = species,
                halves = halves,
                wilt = wilt,
                wateredToday = sorted.count { it.kind == CleanEvent.URGE && CalendarMath.dayKey(it.at) == CalendarMath.dayKey(now) },
                totalWater = totalWater,
                ageDays = (today - plantedDay).coerceAtLeast(0)
            ),
            harvested = harvested
        )
    }
}
