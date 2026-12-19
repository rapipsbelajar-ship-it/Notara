package com.notara.app.data

import java.util.Calendar
import java.util.Locale

/**
 * v2.0: "Ketik bebas". Mengubah satu kalimat santai berbahasa Indonesia jadi
 * transaksi, acara, pengingat, atau catatan. Murni (tanpa Android, tanpa
 * internet), dicek unit test. Hasilnya selalu ditampilkan dulu untuk dicek.
 *
 * Contoh: "kopi 25rb tadi pagi" -> pengeluaran Rp25.000 hari ini pagi;
 * "rapat besok jam 3" -> acara besok 15.00; "ingetin bayar kos tgl 5" ->
 * pengingat tanggal 5 pukul 09.00; "gaji 5jt" -> pemasukan Rp5.000.000.
 */
object QuickParser {

    enum class Kind(val label: String) {
        EXPENSE("Pengeluaran"), INCOME("Pemasukan"), EVENT("Acara"), REMINDER("Pengingat"), NOTE("Catatan")
    }

    data class Result(
        val kind: Kind,
        val title: String,
        val amount: Long?,
        /** Waktu transaksi/acara/pengingat (null untuk catatan). */
        val at: Long?,
        /** False = tidak ada jam di teks (acara jadi sepanjang hari). */
        val hasTime: Boolean,
        val hasDate: Boolean,
        val repeat: RepeatType,
        val category: String,
        val input: String
    ) {
        val allDay: Boolean get() = kind == Kind.EVENT && !hasTime
    }

    private val locale = Locale("id", "ID")

    private val reminderTrigger = Regex(
        "^\\s*(tolong\\s+)?(ingetin|ingatkan|ingatin|ingetkan|ingat|inget|remind(?:\\s+me)?|reminder|pengingat|jangan\\s+lupa)" +
            "(\\s+(aku|saya|gue|gw|gua|ku))?(\\s+(untuk|buat|utk|bwt))?\\b"
    )

    private val incomeWords = setOf(
        "gaji", "gajian", "thr", "bonus", "dapat", "dapet", "terima", "diterima", "nerima", "masuk", "pemasukan",
        "jual", "dijual", "jualan", "laku", "cashback", "refund", "dikasih", "dibayar", "transferan", "untung",
        "komisi", "honor", "upah", "fee"
    )

    private val eventWords = setOf(
        "rapat", "meeting", "meet", "ketemu", "ketemuan", "janjian", "janji", "acara", "kelas", "kuliah", "ujian",
        "nonton", "arisan", "nikahan", "kondangan", "resepsi", "interview", "wawancara", "ultah", "ulang",
        "dokter", "kontrol", "seminar", "webinar", "presentasi", "bimbingan", "sidang", "konser", "lomba",
        "event", "reuni", "pengajian", "ibadah", "misa", "latihan", "jadwal", "booking", "check-in", "checkin",
        "berangkat", "flight", "penerbangan", "kereta"
    )

    private val expenseCategories: List<Pair<String, List<String>>> = listOf(
        "Pulsa & data" to listOf("pulsa", "kuota", "paket data", "token"),
        "Tagihan" to listOf("listrik", "pln", "pdam", "wifi", "internet", "indihome", "kos", "kost", "kosan", "sewa", "cicilan", "bpjs", "asuransi", "tagihan", "iuran", "spaylater", "paylater"),
        "Transportasi" to listOf("bensin", "pertalite", "pertamax", "solar", "parkir", "tol", "ojek", "ojol", "gojek", "goride", "gocar", "grab", "grabcar", "maxim", "kereta", "krl", "mrt", "lrt", "busway", "transjakarta", "taksi", "angkot", "bus", "travel", "tiket pesawat", "servis motor", "service motor"),
        "Makan & minum" to listOf("kopi", "makan", "minum", "sarapan", "nasi", "bakso", "mie", "mi ayam", "ayam", "jajan", "snack", "cemilan", "gofood", "grabfood", "shopeefood", "resto", "warteg", "es", "teh", "boba", "roti", "lunch", "dinner", "martabak", "sate", "soto", "seblak", "gorengan", "pizza", "burger", "kfc", "mcd", "starbucks", "cafe", "kafe", "aqua", "air mineral"),
        "Belanja" to listOf("belanja", "indomaret", "alfamart", "alfamidi", "supermarket", "minimarket", "baju", "celana", "sepatu", "tas", "shopee", "tokopedia", "lazada", "tiktok shop", "sabun", "sampo", "skincare", "kosmetik", "sayur", "pasar"),
        "Hiburan" to listOf("nonton", "bioskop", "netflix", "spotify", "youtube premium", "game", "top up game", "karaoke", "liburan", "wisata", "konser", "disney"),
        "Kesehatan" to listOf("obat", "dokter", "apotek", "klinik", "rumah sakit", "vitamin", "periksa", "gigi"),
        "Pendidikan" to listOf("buku", "kursus", "spp", "sekolah", "kuliah", "les", "ukt", "fotokopi", "print"),
        "Rumah" to listOf("galon", "gas", "elpiji", "lpg", "perabot", "laundry", "renovasi", "tukang"),
        "Kirim uang" to listOf("kirim uang", "kasih", "sedekah", "infaq", "zakat", "donasi", "traktir")
    )

    private val incomeCategories: List<Pair<String, List<String>>> = listOf(
        "Gaji" to listOf("gaji", "gajian", "upah", "honor"),
        "Bonus" to listOf("bonus", "thr", "komisi", "insentif"),
        "Penjualan" to listOf("jual", "dijual", "jualan", "laku", "penjualan", "untung"),
        "Cashback" to listOf("cashback"),
        "Refund" to listOf("refund", "pengembalian"),
        "Terima uang" to listOf("dikasih", "terima", "diterima", "transferan", "dapat", "dapet", "kiriman")
    )

    private val weekdays = mapOf(
        "senin" to Calendar.MONDAY, "selasa" to Calendar.TUESDAY, "rabu" to Calendar.WEDNESDAY,
        "kamis" to Calendar.THURSDAY, "jumat" to Calendar.FRIDAY, "jum'at" to Calendar.FRIDAY,
        "sabtu" to Calendar.SATURDAY, "minggu" to Calendar.SUNDAY, "ahad" to Calendar.SUNDAY
    )

    private val months = listOf(
        listOf("januari", "jan"), listOf("februari", "feb", "pebruari"), listOf("maret", "mar"),
        listOf("april", "apr"), listOf("mei"), listOf("juni", "jun"), listOf("juli", "jul"),
        listOf("agustus", "agu", "agt", "ags", "aug"), listOf("september", "sep", "sept"),
        listOf("oktober", "okt", "oct"), listOf("november", "nov", "nop"), listOf("desember", "des", "dec")
    )
    private val monthPattern = months.flatten().sortedByDescending { it.length }.joinToString("|")

    /** Teks yang sedang diurai: huruf kecil + penanda bagian yang sudah dipakai. */
    private class Work(original: String) {
        val text: String = original
        val lower: String = original.lowercase(Locale.ROOT).let { if (it.length == original.length) it else original }
        val used = BooleanArray(text.length)

        fun consume(range: IntRange) {
            for (i in range) if (i in used.indices) used[i] = true
        }

        /** Cari [regex] di bagian yang belum dipakai. */
        fun find(regex: Regex, start: Int = 0): MatchResult? {
            var from = start
            while (from <= lower.length) {
                val m = regex.find(lower, from) ?: return null
                if (m.range.none { used.getOrElse(it) { false } }) return m
                from = m.range.first + 1
            }
            return null
        }

        fun remaining(): String = buildString {
            text.forEachIndexed { i, ch -> append(if (used[i]) ' ' else ch) }
        }

        fun hasWord(words: Set<String>): Boolean {
            val tokens = Regex("[\\p{L}'-]+").findAll(remaining().lowercase(Locale.ROOT)).map { it.value }.toList()
            return tokens.any { it in words }
        }
    }

    fun parse(input: String, now: Long = System.currentTimeMillis()): Result {
        val w = Work(input.replace('\n', ' '))
        var kind: Kind? = null

        // 1) Kata pemicu pengingat di awal ("ingetin", "jangan lupa", ...).
        reminderTrigger.find(w.lower)?.let { m ->
            kind = Kind.REMINDER
            w.consume(m.range)
        }

        // 2) Pengulangan.
        var repeat = RepeatType.NONE
        w.find(Regex("\\b(tiap|setiap|tiap-tiap|per)\\s+(hari|harinya|pagi|siang|sore|malam|minggu|pekan|bulan|bulannya|tahun|senin|selasa|rabu|kamis|jumat|jum'at|sabtu|ahad)\\b"))?.let { m ->
            val unit = m.groupValues[2]
            repeat = when (unit) {
                "hari", "harinya", "pagi", "siang", "sore", "malam" -> RepeatType.DAILY
                "minggu", "pekan" -> RepeatType.WEEKLY
                "bulan", "bulannya" -> RepeatType.MONTHLY
                "tahun" -> RepeatType.YEARLY
                else -> RepeatType.WEEKLY
            }
            // Nama hari / bagian hari tetap dibaca di langkah tanggal & jam.
            val keep = unit in weekdays || unit in setOf("pagi", "siang", "sore", "malam")
            w.consume(if (keep) m.groups[1]!!.range else m.range)
        }
        if (repeat == RepeatType.NONE) {
            w.find(Regex("\\b(tiap|setiap)\\s+(?=(tgl|tanggal|tg)\\b)"))?.let { m ->
                repeat = RepeatType.MONTHLY
                w.consume(m.range)
            }
        }
        w.find(Regex("\\b(harian|mingguan|bulanan|tahunan)\\b"))?.let { m ->
            if (repeat == RepeatType.NONE && kind == Kind.REMINDER) {
                repeat = when (m.value) {
                    "harian" -> RepeatType.DAILY
                    "mingguan" -> RepeatType.WEEKLY
                    "bulanan" -> RepeatType.MONTHLY
                    else -> RepeatType.YEARLY
                }
                w.consume(m.range)
            }
        }

        val cal = Calendar.getInstance().apply { timeInMillis = now }
        var dayOffset: Int? = null          // relatif terhadap hari ini
        var absDay: Calendar? = null        // tanggal tertentu
        var hour: Int? = null
        var minute = 0
        var period: String? = null
        var relativeAt: Long? = null

        // 3) Waktu relatif ("30 menit lagi", "dalam 2 jam").
        w.find(Regex("\\b(dalam|sekitar)?\\s*(\\d{1,3})\\s*(menit|mnt|jam)\\s*(lagi|kemudian|dari sekarang)\\b"))?.let { m ->
            val n = m.groupValues[2].toLong()
            relativeAt = now + n * (if (m.groupValues[3] == "jam") 3_600_000L else 60_000L)
            w.consume(m.range)
        } ?: w.find(Regex("\\bdalam\\s+(\\d{1,3})\\s*(menit|mnt|jam)\\b"))?.let { m ->
            val n = m.groupValues[1].toLong()
            relativeAt = now + n * (if (m.groupValues[2] == "jam") 3_600_000L else 60_000L)
            w.consume(m.range)
        }

        // 4) Jam ("jam 3", "pukul 15.30", "jam 7 malam", "15:30", "7 pagi").
        w.find(Regex("\\b(jam|pukul|pkl|jm)\\s*(\\d{1,2})(?:[.:](\\d{2}))?(?:\\s*(pagi|siang|sore|malam|subuh))?\\b"))?.let { m ->
            hour = m.groupValues[2].toInt()
            minute = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt() ?: 0
            period = m.groupValues[4].takeIf { it.isNotEmpty() }
            w.consume(m.range)
        } ?: w.find(Regex("(?<![\\d.,])(\\d{1,2})[.:](\\d{2})(?![\\d.,])(?:\\s*(pagi|siang|sore|malam))?"))?.let { m ->
            val h = m.groupValues[1].toInt()
            val mi = m.groupValues[2].toInt()
            if (h in 0..23 && mi in 0..59) {
                hour = h; minute = mi
                period = m.groupValues[3].takeIf { it.isNotEmpty() }
                w.consume(m.range)
            }
        } ?: w.find(Regex("(?<![\\d.,])(\\d{1,2})\\s*(pagi|siang|sore|malam|subuh)\\b"))?.let { m ->
            hour = m.groupValues[1].toInt()
            period = m.groupValues[2]
            w.consume(m.range)
        }
        if (hour != null && hour!! > 23) hour = null

        // 5) Tanggal.
        fun weekdayOffset(target: Int, forceNextWeek: Boolean): Int {
            val today = cal.get(Calendar.DAY_OF_WEEK)
            var diff = (target - today + 7) % 7
            if (forceNextWeek && diff == 0) diff = 7
            return diff
        }
        w.find(Regex("\\b(hari ini|hr ini|sekarang|skrg|skr)\\b"))?.let { dayOffset = 0; w.consume(it.range) }
        w.find(Regex("\\b(besok|bsk|besoknya|esok)\\b"))?.let { dayOffset = 1; w.consume(it.range) }
        w.find(Regex("\\b(lusa)\\b"))?.let { dayOffset = 2; w.consume(it.range) }
        w.find(Regex("\\b(kemarin|kemaren|kmrn|kmarin)\\b"))?.let { dayOffset = -1; w.consume(it.range) }
        w.find(Regex("\\b(minggu|pekan)\\s+depan\\b"))?.let { dayOffset = 7; w.consume(it.range) }
        w.find(Regex("\\bbulan\\s+depan\\b"))?.let { m ->
            absDay = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            w.consume(m.range)
        }
        // "tadi"/"nanti" = hari ini, tapi tidak dihitung sebagai tanggal pasti.
        w.find(Regex("\\b(tadi|semalam)\\b"))?.let { m ->
            if (m.value == "semalam") {
                dayOffset = -1
                if (period == null) period = "malam"
            }
            w.consume(m.range)
        }
        w.find(Regex("\\b(nanti|ntar|entar)\\b"))?.let { m -> w.consume(m.range) }
        // Tanggal: "tgl 5", "tanggal 5 jan", "5 januari 2027", "5/1".
        w.find(Regex("\\b(tgl|tanggal|tg)\\.?\\s*(\\d{1,2})(?:\\s+($monthPattern))?(?:\\s+(\\d{4}))?\\b"))?.let { m ->
            absDay = dateFrom(cal, m.groupValues[2].toInt(), m.groupValues[3], m.groupValues[4])
            w.consume(m.range)
        } ?: w.find(Regex("\\b(\\d{1,2})\\s+($monthPattern)\\b(?:\\s+(\\d{4}))?"))?.let { m ->
            absDay = dateFrom(cal, m.groupValues[1].toInt(), m.groupValues[2], m.groupValues[3])
            w.consume(m.range)
        } ?: w.find(Regex("(?<![\\d.,])(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?(?![\\d.,])"))?.let { m ->
            val d = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            if (d in 1..31 && mo in 1..12) {
                val y = m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()?.let { if (it < 100) 2000 + it else it }
                absDay = dateFrom(cal, d, months[mo - 1][0], y?.toString() ?: "")
                w.consume(m.range)
            }
        }
        w.find(Regex("\\bakhir\\s+bulan\\b"))?.let { m ->
            absDay = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH)) }
            w.consume(m.range)
        }
        if (absDay == null && (dayOffset == null || dayOffset == 0)) {
            w.find(Regex("\\b(hari\\s+)?(senin|selasa|rabu|kamis|jumat|jum'at|sabtu|minggu|ahad)(\\s+(depan|ini|besok))?\\b"))?.let { m ->
                val target = weekdays.getValue(m.groupValues[2])
                dayOffset = weekdayOffset(target, m.groupValues[4] == "depan")
                w.consume(m.range)
            }
        }
        // Bagian hari tanpa jam ("makan siang", "pagi ini").
        if (period == null) {
            w.find(Regex("\\b(pagi|siang|sore|malam|subuh)\\b"))?.let { m ->
                period = m.value
                // "makan siang"/"makan malam": kata tetap jadi bagian judul.
                val before = w.lower.substring(0, m.range.first).trimEnd()
                if (!before.endsWith("makan")) w.consume(m.range)
            }
        }

        // 6) Nominal uang ("25rb", "1,5jt", "Rp25.000", "25k", "25000").
        var amount: Long? = null
        val moneyRegex = Regex(
            "(?<![\\p{L}\\d])(rp\\.?\\s*)?(\\d+(?:[.,]\\d+)*)\\s*(rb|ribu|rebu|k|jt|juta)?(?![\\p{L}\\d])"
        )
        var searchFrom = 0
        while (amount == null) {
            val m = w.find(moneyRegex, searchFrom) ?: break
            searchFrom = m.range.first + 1
            val hasRp = m.groupValues[1].isNotEmpty()
            val suffix = m.groupValues[3]
            val value = parseMoney(m.groupValues[2], suffix) ?: continue
            if (hasRp || suffix.isNotEmpty() || value >= 1_000) {
                amount = value
                w.consume(m.range)
            }
        }

        // 7) Jenis.
        val isIncome = w.hasWord(incomeWords)
        val hasDate = dayOffset != null || absDay != null
        val hasTime = hour != null || relativeAt != null
        val resolvedKind = kind ?: when {
            amount != null -> if (isIncome) Kind.INCOME else Kind.EXPENSE
            w.hasWord(eventWords) && (hasDate || hasTime) -> Kind.EVENT
            hasDate || hasTime || repeat != RepeatType.NONE -> if (w.hasWord(eventWords)) Kind.EVENT else Kind.REMINDER
            else -> Kind.NOTE
        }

        // 8) Waktu akhir.
        val isMoney = resolvedKind == Kind.EXPENSE || resolvedKind == Kind.INCOME
        fun adjustHour(h: Int): Int = when (period) {
            "pagi", "subuh" -> if (h == 12) 0 else h
            "siang" -> if (h in 1..10) h + 12 else h
            "sore" -> if (h in 1..11) h + 12 else h
            "malam" -> when {
                h == 12 -> 0
                h in 5..11 -> h + 12
                else -> h
            }
            else -> if (!isMoney && h in 1..6) h + 12 else h
        }
        val periodHour = when (period) {
            "subuh" -> 5; "pagi" -> 8; "siang" -> 12; "sore" -> 16; "malam" -> 19; else -> null
        }
        val at: Long? = when {
            resolvedKind == Kind.NOTE -> null
            relativeAt != null -> relativeAt
            else -> {
                val day = (absDay?.clone() as? Calendar) ?: (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, dayOffset ?: 0)
                }
                val h = hour?.let { adjustHour(it) }
                val (hh, mm) = when {
                    h != null -> h to minute
                    periodHour != null -> periodHour to 0
                    isMoney -> if (!hasDate || dayOffset == 0) cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE) else 12 to 0
                    resolvedKind == Kind.REMINDER && absDay == null && (dayOffset == null || dayOffset == 0) -> -1 to 0
                    else -> 9 to 0
                }
                if (hh < 0) {
                    // Pengingat tanpa tanggal & jam: satu jam lagi, dibulatkan ke menit.
                    ((now + 3_600_000L) / 60_000L) * 60_000L
                } else {
                    day.set(Calendar.HOUR_OF_DAY, hh)
                    day.set(Calendar.MINUTE, mm)
                    day.set(Calendar.SECOND, 0)
                    day.set(Calendar.MILLISECOND, 0)
                    var t = day.timeInMillis
                    // Acara/pengingat tanpa tanggal yang jamnya sudah lewat: besok.
                    if (!isMoney && !hasDate && t <= now && repeat == RepeatType.NONE) {
                        t = CalendarMath.addDays(t, 1)
                    }
                    // Transaksi hari ini tidak di masa depan.
                    if (isMoney && (!hasDate || dayOffset == 0) && t > now) t = now
                    t
                }
            }
        }

        // 9) Judul dari sisa teks.
        val title = cleanTitle(w.remaining()).ifBlank {
            when (resolvedKind) {
                Kind.EXPENSE -> "Pengeluaran"
                Kind.INCOME -> "Pemasukan"
                Kind.EVENT -> "Acara"
                Kind.REMINDER -> "Pengingat"
                Kind.NOTE -> input.trim()
            }
        }
        val lowerAll = input.lowercase(Locale.ROOT)
        val category = when (resolvedKind) {
            Kind.EXPENSE -> guessCategory(lowerAll, expenseCategories) ?: FinanceCatalog.defaultCategory(TxType.EXPENSE)
            Kind.INCOME -> guessCategory(lowerAll, incomeCategories) ?: FinanceCatalog.defaultCategory(TxType.INCOME)
            else -> ""
        }
        return Result(
            kind = resolvedKind,
            title = title,
            amount = amount,
            at = at,
            hasTime = hour != null || relativeAt != null || (periodHour != null && !isMoney),
            hasDate = hasDate,
            repeat = repeat,
            category = category,
            input = input
        )
    }

    /** "25" + "rb" -> 25.000; "1,5" + "jt" -> 1.500.000; "25.000" -> 25.000. */
    fun parseMoney(number: String, suffix: String): Long? {
        val multiplier = when (suffix) {
            "rb", "ribu", "rebu", "k" -> 1_000L
            "jt", "juta" -> 1_000_000L
            else -> 1L
        }
        return if (multiplier > 1L) {
            // Desimal Indonesia: koma; titik juga diterima ("1.5jt").
            val parts = number.split('.', ',')
            val text = if (parts.size == 2 && parts[1].length <= 2) parts[0] + "." + parts[1] else parts.joinToString("")
            val v = text.toDoubleOrNull() ?: return null
            Math.round(v * multiplier).takeIf { it > 0 }
        } else {
            // Ribuan dengan titik/koma; ",00" di akhir = sen (dibuang).
            val cleaned = if (Regex(",\\d{2}$").containsMatchIn(number)) number.substring(0, number.length - 3) else number
            val digits = cleaned.replace(".", "").replace(",", "")
            if (digits.length > 14) return null
            digits.toLongOrNull()?.takeIf { it > 0 }
        }
    }

    private fun dateFrom(now: Calendar, day: Int, monthWord: String, yearText: String): Calendar? {
        if (day !in 1..31) return null
        val monthIndex = if (monthWord.isEmpty()) -1 else months.indexOfFirst { monthWord in it }
        val explicitYear = yearText.toIntOrNull()
        val c = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val todayStart = c.timeInMillis
        fun build(year: Int, month: Int): Calendar = Calendar.getInstance().apply {
            clear()
            set(year, month, 1, 0, 0, 0)
            set(Calendar.DAY_OF_MONTH, day.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
        }
        val year = explicitYear ?: c.get(Calendar.YEAR)
        return if (monthIndex >= 0) {
            val d = build(year, monthIndex)
            if (explicitYear == null && d.timeInMillis < todayStart) build(year + 1, monthIndex) else d
        } else {
            val d = build(c.get(Calendar.YEAR), c.get(Calendar.MONTH))
            if (d.timeInMillis < todayStart) {
                val next = (c.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                build(next.get(Calendar.YEAR), next.get(Calendar.MONTH))
            } else d
        }
    }

    private val edgeWords = setOf(
        "di", "pada", "pd", "untuk", "buat", "utk", "bwt", "yang", "yg", "ke", "dan", "&", "sama", "jam", "pukul",
        "tanggal", "tgl", "seharga", "harga", "senilai", "sebesar", "rp", "aku", "saya", "gue", "gw", "ya", "dong", "nih", "tuh", "td", "tadi", "lagi"
    )

    private fun cleanTitle(text: String): String {
        var words = text.split(Regex("\\s+")).map { it.trim(',', ';', '-', ':', '.', '!', '?') }.filter { it.isNotEmpty() }
        while (words.isNotEmpty() && words.first().lowercase(Locale.ROOT) in edgeWords) words = words.drop(1)
        while (words.isNotEmpty() && words.last().lowercase(Locale.ROOT) in edgeWords) words = words.dropLast(1)
        val joined = words.joinToString(" ")
        return joined.replaceFirstChar { it.titlecase(locale) }
    }

    private fun guessCategory(text: String, table: List<Pair<String, List<String>>>): String? {
        for ((category, words) in table) {
            if (words.any { word -> Regex("(?<![\\p{L}])" + Regex.escape(word) + "(?![\\p{L}])").containsMatchIn(text) }) return category
        }
        return null
    }
}
