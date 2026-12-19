package com.notara.app.data

import java.util.Calendar

/**
 * v1.8: membaca total, nama toko, dan tanggal dari teks struk belanja hasil
 * pengenalan teks di HP (ML Kit, tanpa internet). Logika murni, diuji unit test.
 *
 * Format struk Indonesia yang ditangani: "TOTAL", "TOTAL BELANJA", "GRAND TOTAL",
 * "JUMLAH", "Rp 25.000", "25,000", "25.000,00", titik sebagai pemisah ribuan.
 * Baris SUBTOTAL, TUNAI, KEMBALI, DISKON, PPN, dan jumlah item tidak dipakai sebagai total.
 */
object ReceiptParser {

    /** Satu baris teks dengan kotak posisinya di foto (piksel). */
    data class OcrLine(
        val text: String,
        val top: Int = 0,
        val bottom: Int = 0,
        val left: Int = 0,
        val right: Int = 0
    )

    data class Result(
        /** Total belanja dalam rupiah bulat; null bila tidak terbaca. */
        val total: Long?,
        /** Nama toko; null bila tidak terbaca. */
        val merchant: String?,
        /** Waktu transaksi dari struk; null bila tidak ada tanggal yang masuk akal. */
        val dateMillis: Long?,
        /** Tebakan kategori pengeluaran. */
        val category: String,
        /** True bila total diambil dari baris berlabel TOTAL (bukan tebakan angka terbesar). */
        val totalFromLabel: Boolean,
        /** Baris teks yang terbaca (sudah disusun per baris struk), untuk ditampilkan. */
        val rows: List<String>
    )

    private const val MAX_AMOUNT = 100_000_000_000L

    // ------------------------------------------------------------ baris

    /**
     * Gabungkan potongan teks yang sejajar (label di kiri, angka di kanan) jadi satu
     * baris struk. ML Kit sering memisah kolom kiri dan kanan ke blok berbeda.
     */
    fun toRows(lines: List<OcrLine>): List<String> {
        val clean = lines.filter { it.text.isNotBlank() }
        if (clean.isEmpty()) return emptyList()
        if (clean.all { it.top == 0 && it.bottom == 0 }) return clean.map { it.text.trim() }
        val sorted = clean.sortedBy { (it.top + it.bottom) / 2 }
        val rows = mutableListOf<MutableList<OcrLine>>()
        for (line in sorted) {
            val center = (line.top + line.bottom) / 2.0
            val height = (line.bottom - line.top).coerceAtLeast(1)
            val row = rows.lastOrNull()
            val rowCenter = row?.let { r -> r.sumOf { (it.top + it.bottom) / 2.0 } / r.size }
            val rowHeight = row?.let { r -> r.sumOf { (it.bottom - it.top).coerceAtLeast(1) } / r.size } ?: height
            if (row != null && rowCenter != null && kotlin.math.abs(center - rowCenter) < 0.55 * minOf(height, rowHeight)) {
                row += line
            } else {
                rows += mutableListOf(line)
            }
        }
        return rows.map { r -> r.sortedBy { it.left }.joinToString("  ") { it.text.trim() } }
    }

    // ------------------------------------------------------------ nominal

    private val dateNumeric = Regex("""(?<!\d)(\d{1,4})[/.\-](\d{1,2})[/.\-](\d{2,4})(?!\d)""")
    private val dateWords = Regex(
        """(?i)(?<!\d)(\d{1,2})[\s\-/.]*(jan|feb|mar|apr|mei|may|jun|jul|agu|agt|aug|ags|sep|okt|oct|nov|des|dec)[a-z]*[\s\-/.,]*(\d{2,4})(?!\d)"""
    )
    private val timePattern = Regex("""(?<![\d.,])([01]?\d|2[0-3])[:.]([0-5]\d)(?:[:.]([0-5]\d))?(?![\d,])""")
    private val amountPattern = Regex(
        """(?<![\d.,])(\d{1,3}(?:[.,]\d{3})+|\d{3,12})(?:[.,](\d{1,2}))?(?![\d.,]?\d)"""
    )
    private val percent = Regex("""\d+\s*%""")

    /** Semua nominal rupiah di [text], urut dari kiri ke kanan. Tanggal, jam, dan persen diabaikan. */
    fun amountsIn(text: String): List<Long> {
        var t = fixOcrDigits(text)
        t = dateNumeric.replace(t, " ")
        t = dateWords.replace(t, " ")
        t = timePattern.replace(t, " ")
        t = percent.replace(t, " ")
        // "Rp 25. 000" / "25 .000" -> "25.000"
        t = Regex("""(\d)\s*([.,])\s+(\d{3})(?!\d)""").replace(t, "$1$2$3")
        return amountPattern.findAll(t).mapNotNull { m ->
            val main = m.groupValues[1]
            // Nomor telepon/kode yang diawali 0 bukan nominal.
            if (main.length > 1 && main.startsWith("0") && !main.contains('.') && !main.contains(',')) return@mapNotNull null
            val digits = main.filter { it.isDigit() }
            val value = digits.toLongOrNull() ?: return@mapNotNull null
            if (main.none { it == '.' || it == ',' } && digits.length > 9) return@mapNotNull null
            value.takeIf { it in 1 until MAX_AMOUNT }
        }.toList()
    }

    /** Huruf yang sering salah baca di dalam angka: O/o/Q -> 0, l/I/| -> 1 (hanya di potongan yang berisi angka). */
    private fun fixOcrDigits(text: String): String =
        Regex("""[\dOoQlI|.,]{3,}""").replace(text) { m ->
            val v = m.value
            if (v.count { it.isDigit() } < 2) v
            else v.map { ch ->
                when (ch) {
                    'O', 'o', 'Q' -> '0'
                    'l', 'I', '|' -> '1'
                    else -> ch
                }
            }.joinToString("")
        }

    // ------------------------------------------------------------ total

    private val strongTotal = listOf(
        "grand total", "total bayar", "total belanja", "total pembayaran", "total tagihan",
        "total harga", "total penjualan", "total transaksi", "total yang harus dibayar",
        "harus dibayar", "total harus dibayar", "jumlah tagihan", "total amount", "amount due", "total due",
        "total rp", "total:"
    )
    private val weakTotal = listOf("total", "jumlah", "tagihan", "netto", "amount", "ttl", "tot.")
    private val notTotal = listOf(
        "subtotal", "sub total", "sub-total", "total item", "total qty", "total kuantitas", "jml item",
        "jumlah item", "jumlah barang", "total barang", "item", "qty", "total diskon", "total disc", "diskon", "disc",
        "potongan", "hemat", "total hemat", "ppn", "pajak", "tax", "pb1", "service", "kembali", "kembalian",
        "change", "tunai", "cash", "point", "poin", "voucher", "dpp", "pembulatan", "donasi"
    )
    private val paymentWords = listOf(
        "tunai", "cash", "kembali", "kembalian", "change", "bayar", "dibayar", "debit", "kredit", "credit",
        "kartu", "card", "edc", "qris", "gopay", "ovo", "dana", "shopeepay", "linkaja", "saldo"
    )

    private fun totalScore(lower: String): Int {
        val compact = lower.replace(Regex("\\s+"), " ")
        if (strongTotal.any { compact.contains(it) } && !compact.contains("sub")) return if (compact.contains("grand")) 6 else 5
        if (notTotal.any { compact.contains(it) }) return 0
        return when {
            Regex("""(?<![a-z])total(?![a-z])""").containsMatchIn(compact) -> 4
            weakTotal.any { Regex("""(?<![a-z])${Regex.escape(it)}""").containsMatchIn(compact) } -> 2
            else -> 0
        }
    }

    /** (total, dari label) */
    private fun findTotal(rows: List<String>): Pair<Long?, Boolean> {
        data class Candidate(val amount: Long, val score: Int, val index: Int)
        val candidates = mutableListOf<Candidate>()
        rows.forEachIndexed { i, row ->
            val lower = row.lowercase()
            val score = totalScore(lower)
            if (score == 0) return@forEachIndexed
            // Angka sesudah kata kunci di baris yang sama; bila tidak ada, baris berikutnya yang hanya angka.
            val keywordEnd = Regex("""(?i)(total|jumlah|tagihan|netto|amount|ttl|dibayar|due)""").findAll(row).lastOrNull()?.range?.last ?: -1
            val after = if (keywordEnd >= 0) row.substring(keywordEnd + 1) else row
            var amount = amountsIn(after).lastOrNull()
            if (amount == null) {
                val next = rows.getOrNull(i + 1)
                if (next != null && next.count { it.isLetter() } <= 3) amount = amountsIn(next).lastOrNull()
            }
            if (amount != null) candidates += Candidate(amount, score, i)
        }
        if (candidates.isNotEmpty()) {
            val best = candidates.maxWith(compareBy<Candidate> { it.score }.thenBy { it.amount })
            return best.amount to true
        }
        // Tanpa label: angka terbesar yang bukan baris pembayaran/kembalian.
        val fallback = rows.filter { row ->
            val lower = row.lowercase()
            paymentWords.none { lower.contains(it) } && !lower.contains("telp") && !lower.contains("npwp")
        }.flatMap { amountsIn(it) }.filter { it >= 100 }.maxOrNull()
        return fallback to false
    }

    // ------------------------------------------------------------ toko

    private val brands: List<Pair<List<String>, String>> = listOf(
        listOf("indomaret", "indomarco") to "Indomaret",
        listOf("alfamart", "sumber alfaria") to "Alfamart",
        listOf("alfamidi", "midi utama") to "Alfamidi",
        listOf("superindo", "super indo", "lion super") to "Superindo",
        listOf("hypermart") to "Hypermart",
        listOf("transmart") to "Transmart",
        listOf("lotte mart", "lottemart") to "Lotte Mart",
        listOf("giant") to "Giant",
        listOf("hero supermarket") to "Hero",
        listOf("lawson") to "Lawson",
        listOf("familymart", "family mart") to "FamilyMart",
        listOf("circle k") to "Circle K",
        listOf("starbucks") to "Starbucks",
        listOf("kopi kenangan") to "Kopi Kenangan",
        listOf("janji jiwa") to "Janji Jiwa",
        listOf("fore coffee") to "Fore Coffee",
        listOf("kfc", "fastfood indonesia") to "KFC",
        listOf("mcdonald") to "McDonald's",
        listOf("burger king") to "Burger King",
        listOf("pizza hut") to "Pizza Hut",
        listOf("richeese") to "Richeese Factory",
        listOf("solaria") to "Solaria",
        listOf("hokben", "hoka hoka bento") to "HokBen",
        listOf("mixue") to "Mixue",
        listOf("pertamina") to "Pertamina",
        listOf("shell indonesia", "shell ") to "Shell",
        listOf("guardian") to "Guardian",
        listOf("watsons") to "Watsons",
        listOf("kimia farma") to "Kimia Farma",
        listOf("century") to "Century",
        listOf("ace hardware") to "ACE",
        listOf("informa") to "Informa",
        listOf("miniso") to "Miniso",
        listOf("matahari") to "Matahari",
        listOf("gramedia") to "Gramedia",
        listOf("uniqlo") to "Uniqlo",
        listOf("ikea") to "IKEA"
    )

    private val notMerchantText = listOf(
        "telp", "tlp", "phone", "npwp", "struk", "receipt", "nota", "invoice", "faktur", "kasir", "cashier",
        "selamat datang", "welcome", "terima kasih", "thank", "tanggal", "date", "member", "www", ".com",
        ".co.id", "gedung", "kode", "order", "meja", "table", "pesanan", "copy", "tbk", "@", "jalan"
    )
    private val notMerchantWord = Regex("""(?<![a-z])(jl|jln|rt|rw|kec|kel|kab|kota|blok|ruko|lt|no|tgl|pt|cv)(?![a-z])""")

    /** Toko yang menjual banyak jenis barang: kategori tetap Belanja walau ada nama makanan di daftar barang. */
    private val generalStores = setOf(
        "Indomaret", "Alfamart", "Alfamidi", "Superindo", "Hypermart", "Transmart", "Lotte Mart", "Giant", "Hero",
        "Lawson", "FamilyMart", "Circle K", "ACE", "Informa", "Miniso", "Matahari", "Gramedia", "Uniqlo", "IKEA"
    )

    private fun findMerchant(rows: List<String>): String? {
        val all = rows.joinToString("\n").lowercase()
        brands.firstOrNull { (keys, _) -> keys.any { all.contains(it) } }?.let { return it.second }
        for (row in rows.take(6)) {
            val t = row.trim().trim('*', '-', '=', '.', ':', '#', '~', '_', ' ')
            val lower = t.lowercase()
            val letters = t.count { it.isLetter() }
            val digits = t.count { it.isDigit() }
            if (letters < 3 || letters < t.length * 0.5 || digits > 2) continue
            if (notMerchantText.any { lower.contains(it) } || notMerchantWord.containsMatchIn(lower)) continue
            if (totalScore(lower) > 0) continue
            return prettify(t).take(40)
        }
        return null
    }

    private fun prettify(text: String): String {
        val collapsed = text.replace(Regex("\\s+"), " ")
        val upper = collapsed.count { it.isUpperCase() }
        val lettersCount = collapsed.count { it.isLetter() }.coerceAtLeast(1)
        if (upper < lettersCount * 0.8) return collapsed
        return collapsed.lowercase().split(' ').joinToString(" ") { w ->
            if (w.length <= 2 && w.all { it.isLetter() } && w in setOf("pt", "cv", "rm")) w.uppercase()
            else w.replaceFirstChar { it.titlecase() }
        }
    }

    // ------------------------------------------------------------ tanggal

    private val monthNames = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "mei" to 5, "may" to 5, "jun" to 6, "jul" to 7,
        "agu" to 8, "agt" to 8, "aug" to 8, "ags" to 8, "sep" to 9, "okt" to 10, "oct" to 10, "nov" to 11,
        "des" to 12, "dec" to 12
    )

    fun findDate(rows: List<String>, nowMillis: Long): Long? {
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        for (row in rows) {
            val ymd = parseDateIn(row, now.get(Calendar.YEAR)) ?: continue
            val (y, m, d) = ymd
            val cal = Calendar.getInstance().apply {
                clear()
                set(y, m - 1, d, 12, 0, 0)
            }
            if (cal.get(Calendar.DAY_OF_MONTH) != d) continue // mis. 31 Februari
            val time = timePattern.find(row.replace(dateNumeric, " ").replace(dateWords, " "))
            val sameDay = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
            if (time != null) {
                cal.set(Calendar.HOUR_OF_DAY, time.groupValues[1].toInt())
                cal.set(Calendar.MINUTE, time.groupValues[2].toInt())
            } else if (sameDay) {
                return nowMillis
            }
            val millis = cal.timeInMillis
            // Struk dari masa depan atau lebih dari 2 tahun lalu: anggap salah baca.
            if (millis > nowMillis + 36 * 3_600_000L) continue
            if (millis < nowMillis - 2L * 366 * 86_400_000L) continue
            return minOf(millis, nowMillis)
        }
        return null
    }

    private fun parseDateIn(row: String, currentYear: Int): Triple<Int, Int, Int>? {
        dateNumeric.findAll(row).forEach { m ->
            val a = m.groupValues[1]
            val b = m.groupValues[2].toInt()
            val c = m.groupValues[3]
            val result = if (a.length == 4) {
                Triple(a.toInt(), b, c.toInt()) // 2026-12-19
            } else {
                Triple(fullYear(c.toInt(), currentYear), b, a.toInt()) // 19/12/2026
            }
            if (valid(result)) return result
        }
        dateWords.findAll(row).forEach { m ->
            val month = monthNames[m.groupValues[2].lowercase().take(3)] ?: return@forEach
            val result = Triple(fullYear(m.groupValues[3].toInt(), currentYear), month, m.groupValues[1].toInt())
            if (valid(result)) return result
        }
        return null
    }

    private fun fullYear(y: Int, currentYear: Int): Int = if (y < 100) 2000 + y else y

    private fun valid(t: Triple<Int, Int, Int>): Boolean =
        t.first in 2000..2100 && t.second in 1..12 && t.third in 1..31

    // ------------------------------------------------------------ kategori

    private val categoryHints = listOf(
        "Makan & minum" to listOf(
            "resto", "restoran", "rumah makan", "warung", "cafe", "café", "kafe", "coffee", "kopi", "bakso", "mie ",
            "ayam", "sate", "pizza", "burger", "kfc", "mcdonald", "starbucks", "solaria", "hokben", "mixue",
            "boba", "teh ", "food", "makan", "minum", "dine in", "take away", "bakery", "roti", "seafood", "rm.",
            "rm ", "nasi", "padang", "soto", "geprek", "martabak", "dimsum"
        ),
        "Transportasi" to listOf("spbu", "pertamina", "shell", "bbm", "pertalite", "pertamax", "solar", "parkir", "tol "),
        "Kesehatan" to listOf("apotek", "apotik", "farma", "klinik", "rumah sakit", "guardian", "watsons", "century", "obat"),
        "Pulsa & data" to listOf("pulsa", "paket data", "voucher data"),
        "Hiburan" to listOf("cinema", "bioskop", "xxi", "cgv", "tiket", "karaoke"),
        "Rumah" to listOf("ace hardware", "informa", "ikea", "bangunan", "listrik", "pln")
    )

    fun guessCategory(rows: List<String>, merchant: String?): String {
        if (merchant != null && merchant in generalStores) return "Belanja"
        // Hanya nama toko dan kepala struk: daftar barang (mis. "TEH BOTOL") tidak menentukan jenis toko.
        val text = (listOfNotNull(merchant) + rows.take(5)).joinToString("\n").lowercase() + "\n"
        return categoryHints.firstOrNull { (_, keys) -> keys.any { text.contains(it) } }?.first ?: "Belanja"
    }

    // ------------------------------------------------------------ utama

    fun parse(lines: List<OcrLine>, nowMillis: Long = System.currentTimeMillis()): Result {
        val rows = toRows(lines)
        val (total, fromLabel) = findTotal(rows)
        val merchant = findMerchant(rows)
        return Result(
            total = total,
            merchant = merchant,
            dateMillis = findDate(rows, nowMillis),
            category = guessCategory(rows, merchant),
            totalFromLabel = fromLabel,
            rows = rows
        )
    }

    /** Untuk tes: satu baris teks = satu baris struk. */
    fun parseText(text: String, nowMillis: Long = System.currentTimeMillis()): Result =
        parse(text.lines().map { OcrLine(it) }, nowMillis)
}
