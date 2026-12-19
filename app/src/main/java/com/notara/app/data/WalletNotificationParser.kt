package com.notara.app.data

import java.security.MessageDigest
import java.util.Locale

/** Aplikasi e-wallet yang notifikasinya boleh dibaca (dipilih pengguna). */
data class WalletSource(val id: String, val wallet: String, val packages: Set<String>)

/** Hasil baca satu notifikasi transaksi. */
data class ParsedWalletTx(
    val type: TxType,
    val amount: Long,
    /** Dompet tempat transaksi (untuk transfer/top up: dompet tujuan). */
    val wallet: String,
    /** Nama toko/penerima/pengirim bila terbaca, kosong bila tidak. */
    val counterpart: String,
    val category: String
)

/**
 * v1.5: membaca notifikasi transaksi aplikasi e-wallet Indonesia menjadi
 * transaksi keuangan. Logika murni (tanpa Android) agar bisa diuji unit test.
 *
 * Prinsip:
 * - Hanya notifikasi dari [SOURCES] yang dipilih pengguna yang diproses.
 * - Notifikasi berisi kode OTP/PIN/verifikasi selalu diabaikan dan tidak disimpan.
 * - Promo, transaksi gagal, dan tagihan yang belum dibayar diabaikan.
 * - Hasilnya hanya tebakan: transaksi disimpan sebagai "perlu dicek" dan
 *   pengguna yang memastikan nominal, jenis, dan kategorinya.
 *
 * Format notifikasi tiap aplikasi bisa berubah sewaktu-waktu; bila ada yang
 * tidak terbaca, aturan kata kunci di bawah yang perlu ditambah.
 */
object WalletNotificationParser {

    val SOURCES: List<WalletSource> = listOf(
        WalletSource("gopay", "GoPay", setOf("com.gojek.gopay", "com.gojek.app")),
        WalletSource("ovo", "OVO", setOf("ovo.id")),
        WalletSource("dana", "DANA", setOf("id.dana")),
        WalletSource("shopeepay", "ShopeePay", setOf("com.shopee.id")),
        WalletSource("linkaja", "LinkAja", setOf("com.telkom.mwallet"))
    )

    fun sourceFor(packageName: String): WalletSource? =
        SOURCES.firstOrNull { packageName in it.packages }

    private val ROOT = Locale.ROOT

    /** Kata yang menandai notifikasi rahasia: diabaikan total. */
    private val SENSITIVE = listOf(
        "otp", "kode verifikasi", "kode rahasia", "verification code", "one time password",
        "jangan berikan", "jangan bagikan", "jangan sebarkan", "kode keamanan", " pin ", "pin kamu",
        "pin anda", "password", "kata sandi", "kode login", "kode masuk"
    )

    private val FAILED = listOf(
        "gagal", "dibatalkan", "batal", "ditolak", "kedaluwarsa", "kadaluarsa", "expired", "failed",
        "menunggu pembayaran", "segera bayar", "belum dibayar", "belum lunas", "selesaikan pembayaran",
        "lanjutkan pembayaran", "sedang diproses", "dalam proses", "pending"
    )

    private val PROMO = listOf(
        "promo", "diskon", "voucher", "hemat", "s.d", "s/d", "hingga", "sampai dengan", "min.",
        "minimal", "gratis", "kode promo", "pakai kode", "klaim", "yuk", "ayo", "buruan",
        "jangan lewatkan", "berlaku", "khusus", "dapatkan", "flash sale", "spesial", "special",
        "potongan", "untung", "kesempatan"
    )

    /** Penanda transaksi benar-benar terjadi. */
    private val CONFIRMED = listOf(
        "berhasil", "sukses", "successful", "success", "telah", "sudah", "diterima", "menerima",
        "masuk", "received", "kamu terima", "selesai"
    )

    private val TOPUP = listOf("top up", "topup", "top-up", "isi saldo", "isi ulang saldo")
    private val REFUND = listOf("refund", "pengembalian dana", "dana dikembalikan", "dikembalikan")
    private val INCOME_FROM = listOf(
        "kiriman dari", "transfer dari", "dapat kiriman", "menerima", "kamu terima", "you received",
        "received from", "terima uang", "terima dana"
    )
    private val EXPENSE = listOf(
        "kirim uang", "berhasil kirim", "berhasil dikirim", "dikirim ke", "transfer ke", "mengirim",
        "pembayaran", "membayar", "berhasil bayar", "bayar ", "dibayar", "pembelian", "beli ",
        "tarik tunai", "payment", "paid", "qris", "pembayaranmu", "transaksi"
    )
    private val INCOME_OTHER = listOf(
        "uang masuk", "dana masuk", "saldo masuk", "telah masuk", "sudah masuk", "masuk ke",
        "diterima", "received"
    )

    private val AMOUNT = Regex("""(?i)(?:rp|idr)\s*\.?\s*([0-9][0-9.,]*)""")

    /**
     * Baca notifikasi. Null bila bukan transaksi yang jelas (promo, OTP,
     * gagal, tanpa nominal, dsb).
     */
    fun parse(wallet: String, title: String, text: String): ParsedWalletTx? {
        val full = "$title. $text".replace(Regex("\\s+"), " ").trim()
        val lower = " " + full.lowercase(ROOT) + " "
        if (isSensitive(lower)) return null
        if (FAILED.any { it in lower }) return null
        val amount = parseAmount(full) ?: return null
        if (amount <= 0L || amount > 100_000_000_000L) return null

        val confirmed = CONFIRMED.any { it in lower }
        if (!confirmed && PROMO.any { it in lower }) return null

        val type = when {
            TOPUP.any { it in lower } -> TxType.TRANSFER
            REFUND.any { it in lower } -> TxType.INCOME
            INCOME_FROM.any { it in lower } -> TxType.INCOME
            EXPENSE.any { it in lower } -> TxType.EXPENSE
            INCOME_OTHER.any { it in lower } -> TxType.INCOME
            "cashback" in lower && confirmed -> TxType.INCOME
            else -> return null
        }
        // Tanpa kata "berhasil/telah/masuk" dsb, hanya pembayaran yang jelas yang diterima.
        if (!confirmed && type != TxType.EXPENSE) return null

        val counterpart = counterpart(full, type)
        val category = when {
            type == TxType.TRANSFER -> "Top up"
            REFUND.any { it in lower } -> "Refund"
            "cashback" in lower && type == TxType.INCOME -> "Cashback"
            type == TxType.INCOME -> "Terima uang"
            else -> guessExpenseCategory(lower)
        }
        return ParsedWalletTx(type, amount, wallet, counterpart, category)
    }

    fun isSensitive(text: String): Boolean {
        val lower = " " + text.lowercase(ROOT) + " "
        return SENSITIVE.any { it in lower }
    }

    /**
     * Nominal transaksi dari teks. Melewati angka yang didahului "saldo",
     * "sisa", atau "biaya admin" (mis. "Saldo kamu sekarang Rp100.000").
     */
    fun parseAmount(text: String): Long? {
        val matches = AMOUNT.findAll(text).toList()
        if (matches.isEmpty()) return null
        fun value(m: MatchResult) = normalizeNumber(m.groupValues[1])
        val preferred = matches.firstOrNull { m ->
            val before = text.substring((m.range.first - 22).coerceAtLeast(0), m.range.first).lowercase(ROOT)
            listOf("saldo", "sisa", "biaya", "admin", "limit").none { it in before } && value(m) != null
        }
        return (preferred ?: matches.firstOrNull { value(it) != null })?.let { value(it) }
    }

    /** "1.500.000,00" -> 1500000; "25,000" -> 25000; "25.000." -> 25000. */
    fun normalizeNumber(raw: String): Long? {
        val token = raw.trimEnd('.', ',')
        if (token.isEmpty()) return null
        val grouped = Regex("""^(\d{1,3}(?:[.,]\d{3})+)(?:[.,](\d{1,2}))?$""").matchEntire(token)
        val digits = when {
            grouped != null -> grouped.groupValues[1].filter { it.isDigit() }
            Regex("""^\d+(?:[.,]\d{1,2})?$""").matches(token) -> token.takeWhile { it.isDigit() }
            else -> token.takeWhile { it.isDigit() || it == '.' || it == ',' }.filter { it.isDigit() }
        }
        if (digits.isEmpty() || digits.length > 13) return null
        return digits.toLong()
    }

    private val COUNTERPART_STOP =
        """(?i)\s+(?:berhasil|sebesar|senilai|sejumlah|pada|via|menggunakan|pakai|dengan|telah|sudah|untuk|dari|ke|di|rp|idr|tanggal|tgl|jam|pukul|saldo)\b|[.!,;:(\n]|$"""

    /** Nama toko/penerima/pengirim setelah "di", "ke", "kepada", "dari". */
    fun counterpart(full: String, type: TxType): String {
        val keys = when (type) {
            TxType.INCOME -> listOf("dari", "from")
            TxType.EXPENSE -> listOf("di", "ke", "kepada", "at", "to", "merchant")
            TxType.TRANSFER -> listOf("dari", "via", "melalui")
        }
        for (key in keys) {
            val m = Regex("""(?i)(?:^|\s)$key\s+(.+?)(?:$COUNTERPART_STOP)""").find(full) ?: continue
            val name = m.groupValues[1].trim().trim('*', '"', '\'', '-')
            if (name.isNotEmpty() && !AMOUNT.containsMatchIn(name) && name.length >= 2) {
                return name.take(40).trim()
            }
        }
        return ""
    }

    private val CATEGORY_WORDS: List<Pair<String, List<String>>> = listOf(
        "Pulsa & data" to listOf("pulsa", "paket data", "kuota", "telkomsel", "indosat", "im3", "xl ", "axis", "tri ", "smartfren", "by.u"),
        "Tagihan" to listOf("pln", "listrik", "token", "bpjs", "pdam", "air minum", "indihome", "internet", "wifi", "tagihan", "cicilan", "angsuran", "asuransi", "pajak", "pbb", "first media", "biznet", "myrepublic"),
        "Transportasi" to listOf("goride", "gocar", "gojek", "grab", "ojek", "maxim", "taksi", "taxi", "bluebird", "parkir", "tol", "e-toll", "bensin", "pertamina", "shell", "spbu", "krl", "mrt", "lrt", "transjakarta", "commuter", "kai", "kereta", "bus", "travel"),
        "Makan & minum" to listOf("gofood", "grabfood", "shopeefood", "resto", "restoran", "rumah makan", "warung", "warteg", "kopi", "coffee", "cafe", "kafe", "bakery", "roti", "mcd", "mcdonald", "kfc", "burger", "pizza", "bakso", "mie", "nasi", "ayam", "sate", "starbucks", "janji jiwa", "kenangan", "fore", "chatime", "mixue", "es teh", "boba", "food", "makan"),
        "Belanja" to listOf("tokopedia", "shopee", "lazada", "blibli", "tiktok shop", "alfamart", "indomaret", "alfamidi", "superindo", "hypermart", "transmart", "lotte", "minimarket", "mart", "toko", "store", "shop", "belanja"),
        "Hiburan" to listOf("netflix", "spotify", "youtube", "disney", "vidio", "game", "steam", "google play", "playstation", "bioskop", "cgv", "xxi", "cinepolis", "tiket.com", "loket"),
        "Kesehatan" to listOf("apotek", "apotik", "farmasi", "klinik", "rumah sakit", "rs ", "dokter", "halodoc", "alodokter", "kimia farma", "guardian", "watsons"),
        "Pendidikan" to listOf("sekolah", "kampus", "kuliah", "kursus", "les ", "ruangguru", "zenius", "buku", "gramedia", "spp", "ukt"),
        "Kirim uang" to listOf("kirim uang", "transfer ke", "dikirim ke", "berhasil kirim", "mengirim")
    )

    /** Kata kunci dicocokkan utuh (mis. "tol" tidak cocok dengan "tolong"). */
    private val CATEGORY_REGEX: List<Pair<String, Regex>> = CATEGORY_WORDS.map { (cat, words) ->
        cat to Regex(words.joinToString("|", "(?:^|[^a-z0-9])(?:", ")(?:$|[^a-z0-9])") { Regex.escape(it.trim()) })
    }

    fun guessExpenseCategory(lower: String): String =
        CATEGORY_REGEX.firstOrNull { (_, regex) -> regex.containsMatchIn(lower.lowercase(ROOT)) }?.first ?: "Lainnya"

    /**
     * Sidik notifikasi untuk mencegah catatan ganda saat aplikasi e-wallet
     * memperbarui notifikasi yang sama.
     */
    fun dedupKey(wallet: String, amount: Long, title: String, text: String): String {
        val basis = "$wallet|$amount|" + "$title|$text".lowercase(ROOT).replace(Regex("\\s+"), " ").trim()
        val digest = MessageDigest.getInstance("SHA-256").digest(basis.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
