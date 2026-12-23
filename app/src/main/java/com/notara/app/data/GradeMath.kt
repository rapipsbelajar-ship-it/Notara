package com.notara.app.data

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

/** Jenis penilaian, dengan nama yang dipakai di sekolah. */
enum class GradeKind(val key: String, val label: String) {
    TASK("TASK", "Tugas"), QUIZ("QUIZ", "Ulangan harian"), PRACTICE("PRACTICE", "Praktik"), MID("MID", "UTS / PTS"), FINAL("FINAL", "UAS / PAS");

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } ?: TASK }
}

/** v3.2: hitungan nilai per mapel (diuji unit test). Semua nilai dibaca dalam skala 100. */
object GradeMath {

    /** Semester sekolah: ganjil Juli sampai Desember, genap Januari sampai Juni. */
    data class Semester(val year: Int, val odd: Boolean) : Comparable<Semester> {
        /** [year] = tahun ajaran dimulai. */
        val label: String get() = (if (odd) "Ganjil" else "Genap") + " $year/${year + 1}"
        override fun compareTo(other: Semester): Int = compareValuesBy(this, other, { it.year }, { !it.odd })
    }

    fun semester(at: Long, zone: TimeZone = TimeZone.getDefault()): Semester {
        val c = Calendar.getInstance(zone).apply { timeInMillis = at }
        val odd = c.get(Calendar.MONTH) >= Calendar.JULY
        return Semester(if (odd) c.get(Calendar.YEAR) else c.get(Calendar.YEAR) - 1, odd)
    }

    fun percent(g: Grade): Double = if (g.maxScore > 0) g.score / g.maxScore * 100 else 0.0

    /** Masuk akal untuk disimpan: 0 sampai nilai penuhnya, boleh lewat sedikit untuk nilai tambahan. */
    fun valid(score: Double?, max: Double?): Boolean = score != null && max != null && max > 0 && max <= 10_000 && score >= 0 && score <= max * 1.5

    /** "82,5" atau "82.5" yang diketik. */
    fun parse(text: String): Double? = text.trim().replace(',', '.').takeIf { it.matches(Regex("\\d{1,5}(\\.\\d{1,3})?")) }?.toDoubleOrNull()

    /** "82,5" atau "82". */
    fun text(v: Double): String {
        val tenth = (v * 10).roundToLong()
        return if (tenth % 10 == 0L) "${tenth / 10}" else "${if (tenth < 0) "-" else ""}${abs(tenth) / 10},${abs(tenth) % 10}"
    }

    // ------------------------------------------------------------ bobot

    /** "TASK:40,FINAL:60". Nol tidak ditulis. */
    fun encode(map: Map<GradeKind, Int>): String = GradeKind.entries.mapNotNull { k -> map[k]?.takeIf { it > 0 }?.let { "${k.key}:$it" } }.joinToString(",")

    fun decode(text: String): Map<GradeKind, Int> = text.split(',').mapNotNull { part ->
        val (k, v) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        val kind = GradeKind.entries.firstOrNull { it.key == k } ?: return@mapNotNull null
        v.toIntOrNull()?.takeIf { it in 1..1000 }?.let { kind to it }
    }.toMap()

    /** Rata-rata sekarang, atau null bila belum ada nilai yang dihitung. */
    fun average(grades: List<Grade>, weights: Map<GradeKind, Int>): Double? {
        if (weights.isEmpty()) return grades.takeIf { it.isNotEmpty() }?.map(::percent)?.average()
        val kinds = grades.groupBy { GradeKind.of(it.kind) }.filterKeys { (weights[it] ?: 0) > 0 }
        if (kinds.isEmpty()) return null
        return kinds.entries.sumOf { (k, list) -> weights.getValue(k) * list.map(::percent).average() } / kinds.keys.sumOf { weights.getValue(it) }
    }

    /** Jenis yang punya nilai tapi tidak diberi bobot, jadi tidak ikut dihitung. */
    fun ignored(grades: List<Grade>, weights: Map<GradeKind, Int>): List<GradeKind> =
        if (weights.isEmpty()) emptyList() else grades.map { GradeKind.of(it.kind) }.distinct().filter { (weights[it] ?: 0) == 0 }.sorted()

    /** Penilaian yang belum terjadi bila pengguna belum mengisinya: jenis berbobot yang masih kosong, atau satu lagi. */
    fun guessUpcoming(grades: List<Grade>, weights: Map<GradeKind, Int>): Map<GradeKind, Int> {
        if (weights.isEmpty()) return mapOf(GradeKind.TASK to 1)
        val have = grades.map { GradeKind.of(it.kind) }.toSet()
        return weights.keys.filter { it !in have }.associateWith { 1 }.ifEmpty { mapOf(weights.maxBy { it.value }.key to 1) }
    }

    // ------------------------------------------------------------ target

    /** Nilai akhir = [fixed] + [slope] x (nilai rata-rata di semua penilaian yang masih akan datang). */
    data class Outlook(val fixed: Double, val slope: Double, val upcoming: Int) {
        fun at(score: Double): Double = fixed + slope * score
    }

    fun outlook(grades: List<Grade>, weights: Map<GradeKind, Int>, upcoming: Map<GradeKind, Int>): Outlook {
        if (weights.isEmpty()) {
            val n = grades.size
            val m = upcoming.values.sum()
            if (n + m == 0) return Outlook(0.0, 0.0, 0)
            return Outlook(grades.sumOf(::percent) / (n + m), m.toDouble() / (n + m), m)
        }
        var fixed = 0.0
        var slope = 0.0
        var total = 0
        var count = 0
        for ((kind, w) in weights) {
            val have = grades.filter { GradeKind.of(it.kind) == kind }
            val m = upcoming[kind] ?: 0
            val all = have.size + m
            if (w <= 0 || all == 0) continue
            fixed += w * have.sumOf(::percent) / all
            slope += w * m.toDouble() / all
            total += w
            count += m
        }
        return if (total == 0) Outlook(0.0, 0.0, 0) else Outlook(fixed / total, slope / total, count)
    }

    sealed interface Need {
        /** Butuh rata-rata segini di penilaian yang tersisa. Dibulatkan ke atas, jadi angkanya pasti cukup. */
        data class Score(val value: Double, val upcoming: Int) : Need
        /** Berapa pun nilai sisanya, target sudah tercapai. */
        data object Safe : Need
        /** Dapat 100 terus pun belum sampai; paling tinggi [best]. */
        data class OutOfReach(val best: Double) : Need
        /** Tidak ada penilaian lagi. */
        data class Final(val average: Double, val reached: Boolean) : Need
    }

    fun need(o: Outlook, target: Double): Need {
        if (o.slope < 1e-9) return Need.Final(o.fixed, o.fixed >= target - 1e-9)
        val x = (target - o.fixed) / o.slope
        return when {
            x <= 1e-9 -> Need.Safe
            x > 100 + 1e-9 -> Need.OutOfReach(o.at(100.0))
            else -> Need.Score((ceil(x * 10 - 1e-6) / 10).coerceAtMost(100.0), o.upcoming)
        }
    }
}
