package com.notara.app.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Jam curhatan seperti waktu ditulis, walau HP sekarang di zona waktu lain. */
object JournalTime {
    fun minutes(at: Long, offsetMin: Int): Int = Math.floorMod(at / 60_000L + offsetMin, 1440L).toInt()
    fun clock(at: Long, offsetMin: Int): String = minutes(at, offsetMin).let { "%02d.%02d".format(java.util.Locale.US, it / 60, it % 60) }
}

/** Satu kali perasaan dicatat, dari curhatan atau dari pilihan suasana hati saja. */
data class MoodMoment(val dayKey: Int, val at: Long, val offsetMin: Int, val mood: Int, val emotions: List<String>, val causes: List<String>, val pageId: Long = 0, val logId: Long = 0)

/** Ringkasan satu hari. [mood] = suasana hati terakhir hari itu, [average] = rata-ratanya. */
class MoodDay(val dayKey: Int, val moments: List<MoodMoment>, val pages: Int) {
    val moods = moments.filter { it.mood in 1..5 }.map { it.mood }
    val mood: Int = moods.lastOrNull() ?: 0
    val average: Float? = moods.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val low: Int = moods.minOrNull() ?: 0
    val high: Int = moods.maxOrNull() ?: 0
}

enum class MoodSpan(val label: String, val days: Int, /** Satu titik grafik mewakili sekian hari. */ val bucket: Int, /** Hari terisi paling sedikit sebelum pola ditampilkan. */ val least: Int, val words: String) {
    WEEK("7 hari", 7, 1, 3, "minggu ini"), MONTH("30 hari", 30, 1, 7, "30 hari terakhir"), QUARTER("3 bulan", 91, 7, 15, "3 bulan terakhir"), YEAR("1 tahun", 364, 28, 30, "setahun terakhir")
}

/** Satu titik grafik. [value] null = tidak ada catatan, dan itu bukan nilai rendah. */
class MoodPoint(val from: Int, val to: Int, val value: Float?, val low: Float, val high: Float, val days: Int)

/**
 * v3.1: melihat pola dari yang dicatat pengguna sendiri. Aturannya:
 * - hari kosong tidak pernah dihitung sebagai suasana hati apa pun,
 * - pola baru ditampilkan setelah datanya cukup ([MoodSpan.least]),
 * - perbandingan hanya disebut bila bedanya jelas lebih besar dari naik turunnya sehari-hari,
 * - tidak ada kalimat sebab akibat, nilai, atau diagnosis.
 */
object JournalStats {
    /** Curhatan terkunci yang belum dibuka hanya dihitung ada: suasana hati, emosi, dan kategorinya tidak ikut ke pola mana pun. */
    fun shielded(pages: List<JournalPage>, opened: Set<Long>): List<JournalPage> =
        if (pages.none { it.locked && it.id !in opened }) pages else pages.map { if (it.locked && it.id !in opened) it.copy(mood = 0, emotions = "", causes = "") else it }

    /** Keterangan bila ada yang sengaja tidak dihitung di [span], atau null. */
    fun shieldNote(pages: List<JournalPage>, opened: Set<Long>, todayKey: Int, span: MoodSpan): String? {
        val from = HabitMath.addDays(todayKey, 1 - span.days)
        val n = pages.count { it.locked && it.id !in opened && it.deletedAt == 0L && it.dayKey in from..todayKey }
        return if (n == 0) null else "$n curhatan terkunci tidak ikut dihitung."
    }

    fun moments(pages: List<JournalPage>, logs: List<MoodLog>): List<MoodMoment> = (
        pages.filter { it.deletedAt == 0L && (it.mood in 1..5 || it.emotions.isNotEmpty() || it.causes.isNotEmpty()) }
            .map { MoodMoment(it.dayKey, it.at, it.offsetMin, it.mood, Keys.split(it.emotions), Keys.split(it.causes), pageId = it.id) } +
            logs.map { MoodMoment(it.dayKey, it.at, it.offsetMin, it.mood, Keys.split(it.emotions), emptyList(), logId = it.id) }
        ).sortedWith(compareBy({ it.dayKey }, { it.at }, { it.pageId }))

    /** Semua hari yang ada isinya, dengan kunci harinya. */
    fun days(pages: List<JournalPage>, logs: List<MoodLog>): Map<Int, MoodDay> {
        val moments = moments(pages, logs).groupBy { it.dayKey }
        val count = pages.filter { it.deletedAt == 0L }.groupingBy { it.dayKey }.eachCount()
        return (moments.keys + count.keys).associateWith { MoodDay(it, moments[it].orEmpty(), count[it] ?: 0) }
    }

    /** Hari terisi berturut-turut tidak ditampilkan sebagai rekor; hanya jumlah hari terisi. */
    fun filled(days: Map<Int, MoodDay>, keys: List<Int>): Int = keys.count { days[it]?.average != null }

    class Share(val key: String, val count: Int, val fraction: Float)

    class Insight(
        val span: MoodSpan,
        /** Hari yang perasaannya dicatat. */
        val filled: Int,
        val points: List<MoodPoint>,
        /** Berapa kali tiap suasana hati dicatat, urut 1..5. */
        val moods: List<Int>,
        val emotions: List<Share>, val causes: List<Share>,
        val pages: Int, val writingDays: Int,
        /** Hari dengan suasana hati baik atau curhatan favorit, terbaru dulu. */
        val good: List<Int>,
        val headline: String,
        /** Perbandingan dengan periode sebelumnya, atau null bila datanya belum cukup. */
        val compare: String?
    ) {
        val enough: Boolean get() = filled >= span.least
    }

    fun insight(pages: List<JournalPage>, logs: List<MoodLog>, todayKey: Int, span: MoodSpan): Insight {
        val days = days(pages, logs)
        val keys = HabitMath.lastDays(todayKey, span.days)
        val range = keys.toSet()
        val inside = days.filterKeys { it in range }
        val moments = inside.values.flatMap { it.moments }
        val filled = filled(days, keys)
        val points = keys.chunked(span.bucket).map { part ->
            val got = part.mapNotNull { days[it] }.filter { it.average != null }
            MoodPoint(part.first(), part.last(), got.takeIf { it.isNotEmpty() }?.map { it.average!!.toDouble() }?.average()?.toFloat(), got.minOfOrNull { it.low }?.toFloat() ?: 0f, got.maxOfOrNull { it.high }?.toFloat() ?: 0f, got.size)
        }
        val moods = (1..5).map { m -> moments.count { it.mood == m } }
        val live = pages.filter { it.deletedAt == 0L && it.dayKey in range }
        val good = (inside.values.filter { (it.average ?: 0f) >= 3.75f }.map { it.dayKey } + live.filter { it.favorite }.map { it.dayKey }).distinct().sortedDescending()
        val before = HabitMath.lastDays(HabitMath.addDays(todayKey, -span.days), span.days)
        return Insight(
            span, filled, points, moods, shares(moments.flatMap { it.emotions }), shares(moments.flatMap { it.causes }), live.size, live.map { it.dayKey }.distinct().size, good,
            headline(filled, span, moods), compare(keys.mapNotNull { days[it]?.average }, before.mapNotNull { days[it]?.average }, span)
        )
    }

    private fun shares(keys: List<String>): List<Share> {
        val total = keys.size.coerceAtLeast(1)
        return keys.groupingBy { it }.eachCount().map { Share(it.key, it.value, it.value / total.toFloat()) }.sortedWith(compareByDescending<Share> { it.count }.thenBy { it.key })
    }

    /** Kalimat pembuka: apa yang tercatat, bukan apa artinya. */
    fun headline(filled: Int, span: MoodSpan, moods: List<Int>): String {
        val counted = "$filled dari ${span.days} hari " + if (span == MoodSpan.WEEK) span.words else "terakhir"
        if (filled == 0) return "Belum ada perasaan yang dicatat ${span.words}. Tidak apa-apa, mulai kapan saja."
        if (filled < span.least) return "Kamu sudah mencatat perasaanmu $counted."
        val top = moods.max()
        val most = moods.indices.filter { moods[it] == top }
        val often = when {
            most.size == 1 && top * 2 >= moods.sum() -> " Yang paling sering kamu pilih: ${Moods.Labels[most[0]]}."
            most.size == 1 -> " ${Moods.Labels[most[0]]} sedikit lebih sering muncul daripada yang lain."
            else -> " Suasana hatimu beragam."
        }
        return "Kamu mencatat perasaanmu $counted.$often"
    }

    /** Beda dua periode hanya disebut bila keduanya cukup terisi dan bedanya melewati ayunan hariannya. */
    fun compare(now: List<Float>, before: List<Float>, span: MoodSpan): String? {
        val least = max(span.least, 4)
        if (now.size < least || before.size < least) return null
        val previous = when (span) { MoodSpan.WEEK -> "minggu sebelumnya"; MoodSpan.MONTH -> "30 hari sebelumnya"; MoodSpan.QUARTER -> "3 bulan sebelumnya"; MoodSpan.YEAR -> "tahun sebelumnya" }
        fun mean(v: List<Float>) = v.average()
        fun variance(v: List<Float>) = mean(v).let { m -> v.sumOf { (it - m) * (it - m) } / (v.size - 1).coerceAtLeast(1) }
        val gap = mean(now) - mean(before)
        val noise = sqrt(variance(now) / now.size + variance(before) / before.size)
        return when {
            abs(gap) < max(0.5, 1.5 * noise) -> "Kurang lebih sama dengan $previous."
            gap > 0 -> "Hari-hari yang kamu catat cenderung lebih ringan daripada $previous."
            else -> "Hari-hari yang kamu catat cenderung lebih berat daripada $previous. Itu bukan kemunduran, hanya yang sedang kamu lewati."
        }
    }

    /** Berapa dari tujuh hari terakhir yang dicatat sedih atau kurang baik. */
    fun heavyDays(days: Map<Int, MoodDay>, todayKey: Int): Int = HabitMath.lastDays(todayKey, 7).count { k -> days[k]?.average?.let { it < 2.5f } == true }

    /** Ringkasan hari ini dalam satu baris, atau null bila belum ada apa-apa. */
    fun today(day: MoodDay?): String? {
        if (day == null) return null
        val parts = ArrayList<String>()
        if (day.pages > 0) parts += if (day.pages == 1) "1 curhatan" else "${day.pages} curhatan"
        val changes = day.moods.size
        if (changes == 1) Moods.label(day.mood)?.let { parts.add(0, it) }
        if (changes > 1) parts += "suasana hati dicatat $changes kali"
        val felt = day.moments.flatMap { it.emotions }.distinct().mapNotNull { Feelings.label(it) }
        if (felt.isNotEmpty()) parts += felt.take(3).joinToString(", ").lowercase()
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")?.replaceFirstChar { it.uppercase() }
    }

    /** Baris mood paling dekat dengan rata-rata [value], untuk warna titik grafik. */
    fun nearest(value: Float): Int = value.roundToInt().coerceIn(1, 5)
}

/** Saringan riwayat curhatan. */
data class DiaryFilter(val query: String = "", val mood: Int = 0, val word: String = "", val favorite: Boolean = false, val from: Int = 0, val to: Int = 0) {
    val active: Boolean get() = query.isNotBlank() || narrowed
    val narrowed: Boolean get() = mood != 0 || word.isNotEmpty() || favorite || from != 0 || to != 0
}

object DiaryShelf {
    /**
     * [open] false = curhatan terkunci hanya bisa ketemu lewat tanggal, bukan lewat isi, suasana hati, atau kategorinya.
     */
    fun filter(pages: List<JournalPage>, f: DiaryFilter, open: Boolean = false): List<JournalPage> {
        val words = f.query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return pages.filter { p ->
            val hidden = p.locked && !open
            if (f.from != 0 && p.dayKey < f.from || f.to != 0 && p.dayKey > f.to) return@filter false
            if (f.favorite && !p.favorite) return@filter false
            if (hidden && (f.mood != 0 || f.word.isNotEmpty() || words.isNotEmpty())) return@filter false
            if (f.mood != 0 && p.mood != f.mood) return@filter false
            if (f.word.isNotEmpty() && f.word !in Keys.split(p.emotions) && f.word !in Keys.split(p.causes)) return@filter false
            words.isEmpty() || haystack(p).let { h -> words.all { it in h } }
        }
    }

    private fun haystack(p: JournalPage): String = buildString {
        append(p.title).append('\n').append(RichText.plain(p.text)).append('\n').append(p.selfNote).append('\n')
        Keys.split(p.emotions).forEach { append(Feelings.label(it) ?: it).append(' ') }
        Keys.split(p.causes).forEach { append(Causes.label(it)).append(' ') }
        Moods.label(p.mood)?.let { append(it) }
    }.lowercase()

    /** Judul untuk daftar: judulnya sendiri, atau awal tulisannya. */
    fun headline(p: JournalPage): String = p.title.trim().ifEmpty { preview(p, 60) }

    fun preview(p: JournalPage, max: Int = 180): String {
        val text = RichText.plain(p.text).lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { p.selfNote.trim() }
        return if (text.length <= max) text else text.take(max).trimEnd() + "..."
    }

    /** Kategori yang benar-benar dipakai, untuk pilihan saringan. */
    fun usedWords(pages: List<JournalPage>): List<String> =
        pages.filter { !it.locked }.flatMap { Keys.split(it.causes) + Keys.split(it.emotions) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    fun label(key: String): String = Feelings.label(key) ?: Causes.label(key)
}
