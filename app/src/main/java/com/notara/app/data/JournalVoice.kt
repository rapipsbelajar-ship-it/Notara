package com.notara.app.data

/**
 * v3.1: tanggapan singkat setelah suasana hati dipilih. Bagian dari Notara Intelligence Lite: seluruhnya kalimat yang
 * sudah ditulis di sini dan dipilih di HP, tanpa internet dan tanpa AI.
 *
 * Yang dilihat hanya pilihan pengguna sendiri (suasana hati, emosi, jam, dan nama panggilan). Isi tulisannya tidak
 * pernah dibaca. Kalimatnya tidak menebak penyebab, tidak menasihati, tidak menyebut kondisi mental, dan selalu boleh
 * tidak dijawab.
 */
object JournalVoice {
    data class Reply(val open: String, val ask: String) {
        val whole get() = if (ask.isEmpty()) open else "$open\n$ask"
    }

    /** "{n}" diganti ", Nama", atau hilang sama sekali bila namanya tidak dipakai. */
    private val Lines: Map<Int, List<Pair<String, String>>> = mapOf(
        1 to listOf(
            "Hari ini terasa berat{n}?" to "Kalau kamu mau, ceritakan apa yang terjadi.",
            "Tidak apa-apa kalau hari ini tidak baik-baik saja." to "Mulai dari mana saja, satu kalimat pun cukup.",
            "Terima kasih sudah jujur soal hari ini{n}." to "Apa yang paling ingin kamu keluarkan?",
            "Ada hari yang memang berat." to "Kalau belum mau cerita, mencatat rasanya saja sudah cukup.",
            "Pelan-pelan saja{n}." to "Apa yang masih terasa sampai sekarang?",
            "Halaman ini hanya untukmu." to "Tulis apa adanya, tidak perlu rapi.",
            "Sedih boleh dirasakan tanpa buru-buru dibereskan." to "Mau menuliskannya sedikit?",
            "Sepertinya ada yang mengganjal hari ini." to "Kapan mulai terasanya?",
            "Kamu tidak harus kuat di halaman ini{n}." to "Apa yang sedang kamu simpan sendiri?",
            "Hari yang berat juga boleh dicatat." to "Apa satu hal yang ingin kamu ingat tentang rasa ini?",
            "Belum tahu harus menulis apa? Tidak masalah." to "Coba mulai dengan \"Hari ini aku...\"",
            "Rasa ini nyata, dan boleh ada di sini." to "Apa yang sebenarnya kamu butuhkan sekarang?"
        ),
        2 to listOf(
            "Sepertinya hari ini cukup melelahkan." to "Apa yang paling menguras energimu?",
            "Ada yang kurang pas hari ini{n}?" to "Ceritakan bagian yang paling terasa.",
            "Hari yang seret juga bagian dari cerita." to "Apa yang membuatnya terasa begitu?",
            "Tidak semua hari harus lancar." to "Apa yang ingin kamu lepaskan dulu?",
            "Hari ini agak mendung ya{n}." to "Ada yang ingin kamu tuliskan?",
            "Capek itu wajar." to "Bagian mana dari hari ini yang paling panjang?",
            "Kurang baik pun layak dicatat." to "Apa yang tidak berjalan seperti maumu?",
            "Kadang yang bikin berat justru hal kecil yang menumpuk." to "Hal kecil apa yang menempel di kepalamu?",
            "Oke, hari ini tidak ideal." to "Apa yang masih bisa kamu kendalikan?",
            "Tarik napas dulu{n}." to "Kalau sudah siap, tulis apa yang lewat di pikiranmu.",
            "Boleh mengeluh di sini." to "Apa yang paling ingin kamu keluhkan?",
            "Hari ini mungkin tidak sesuai rencana." to "Apa yang tadinya kamu harapkan?"
        ),
        3 to listOf(
            "Bagaimana harimu sejauh ini{n}?" to "Ada hal kecil yang ingin kamu ingat?",
            "Hari biasa juga punya cerita." to "Apa yang kamu lakukan hari ini?",
            "Tidak naik, tidak turun. Itu juga kabar." to "Apa yang membuat hari ini terasa tenang-tenang saja?",
            "Hari yang datar kadang yang paling mudah terlupa." to "Satu hal apa yang ingin kamu simpan?",
            "Biasa saja itu tidak apa-apa." to "Siapa yang kamu temui hari ini?",
            "Hari ini berjalan apa adanya{n}." to "Ada yang sempat membuatmu berhenti sejenak?",
            "Catat sebentar, sebelum lewat begitu saja." to "Apa yang kamu dengar, lihat, atau makan hari ini?",
            "Di antara hal-hal biasa, mungkin ada yang menarik." to "Apa yang sedikit berbeda dari kemarin?",
            "Hari yang tenang untuk menengok ke dalam." to "Apa yang sedang kamu pikirkan akhir-akhir ini?",
            "Tidak perlu ada kejadian besar untuk menulis." to "Apa yang tadi kamu lihat atau dengar?",
            "Lumayan{n}?" to "Kalau hari ini diberi judul, judulnya apa?",
            "Hari ini cukup." to "Apa yang ingin kamu coba besok?"
        ),
        4 to listOf(
            "Senang mendengar harimu berjalan baik." to "Apa yang membuatmu merasa lebih baik hari ini?",
            "Hari yang baik layak disimpan{n}." to "Bagian mana yang paling kamu suka?",
            "Ada yang berjalan sesuai harapan?" to "Ceritakan sedikit, biar bisa dibaca lagi nanti.",
            "Enak ya, hari seperti ini." to "Siapa atau apa yang ikut membuatnya baik?",
            "Baik itu tidak harus sempurna." to "Apa yang cukup membuatmu puas hari ini?",
            "Simpan rasanya selagi masih hangat{n}." to "Apa yang ingin kamu ingat dari hari ini?",
            "Hari ini terasa ringan." to "Apa yang kamu lakukan berbeda dari biasanya?",
            "Syukurlah harimu baik." to "Hal kecil apa yang diam-diam membantu?",
            "Bagus{n}." to "Apa yang ingin kamu apresiasi dari dirimu hari ini?",
            "Hari baik sering lewat tanpa dicatat." to "Yuk, tulis satu momennya.",
            "Ada senyum hari ini?" to "Karena apa?",
            "Kamu melewati hari ini dengan baik." to "Apa yang ingin kamu ulangi lagi?"
        ),
        5 to listOf(
            "Ada sesuatu yang menyenangkan hari ini{n}?" to "Simpan kenangan kecil itu di jurnalmu.",
            "Wah, hari yang cerah." to "Ceritakan dari awal, sedetail yang kamu mau.",
            "Ikut senang mendengarnya{n}." to "Momen mana yang paling ingin kamu ingat?",
            "Rasa seperti ini layak punya halaman sendiri." to "Apa yang terjadi?",
            "Hari yang ingin diulang ya?" to "Siapa saja yang ada di dalamnya?",
            "Simpan ini untuk dibaca suatu hari nanti." to "Apa yang membuatmu tersenyum?",
            "Senang sekali{n}." to "Kalau bisa membekukan satu menit hari ini, menit yang mana?",
            "Tulis selagi masih terasa." to "Bagaimana rasanya di badan dan di kepala?",
            "Ada kabar baik?" to "Ceritakan ke dirimu yang akan membaca ini nanti.",
            "Hari ini mekar." to "Apa yang menumbuhkannya?",
            "Kebahagiaan kecil juga dihitung." to "Apa saja yang kamu syukuri hari ini?",
            "Mungkin ada fotonya juga?" to "Tempelkan di halaman ini, lalu tulis ceritanya."
        )
    )

    /** Tambahan untuk emosi yang dipilih. Dipakai bergantian dengan kalimat suasana hati. */
    private val Felt: Map<String, List<Pair<String, String>>> = mapOf(
        "lelah" to listOf("Capeknya terasa ya{n}." to "Lelah badan, lelah pikiran, atau dua-duanya?", "Lelah juga butuh diakui." to "Apa yang bisa ditunda sampai besok?"),
        "cemas" to listOf("Ada yang membuatmu waswas?" to "Coba tulis satu per satu, biar tidak berputar di kepala.", "Cemas sering datang membawa banyak \"kalau\"." to "Yang mana yang benar-benar ada di kendalimu?"),
        "kesepian" to listOf("Sepi itu rasa yang nyata{n}." to "Siapa yang sedang kamu rindukan?", "Rasa sepi boleh ditulis di sini." to "Kapan terakhir kali kamu merasa ditemani?"),
        "kecewa" to listOf("Kecewa biasanya berarti ada yang kamu harapkan." to "Apa yang tadinya kamu harapkan?", "Boleh kecewa." to "Apa yang paling mengena?"),
        "marah" to listOf("Marah boleh punya tempat di halaman ini." to "Tulis saja, tidak ada yang perlu diperhalus.", "Ada yang melewati batasmu?" to "Apa yang ingin kamu katakan kalau bisa?"),
        "bingung" to listOf("Belum jelas itu tidak apa-apa{n}." to "Pilihan apa saja yang ada di kepalamu?", "Kalau belum tahu rasanya apa, itu juga jawaban." to "Tulis apa yang sudah kamu tahu dulu."),
        "tenang" to listOf("Tenang seperti ini enak disimpan." to "Apa yang membuat suasananya pas?", "Pelan dan cukup." to "Di mana kamu merasa paling tenang hari ini?"),
        "bersyukur" to listOf("Ada yang terasa cukup hari ini." to "Sebutkan tiga, sekecil apa pun.", "Rasa syukur yang ditulis lebih mudah diingat." to "Untuk siapa atau apa?"),
        "bangga" to listOf("Boleh bangga{n}." to "Apa yang berhasil kamu lewati?", "Ini hasil usahamu." to "Bagian mana yang paling sulit?"),
        "semangat" to listOf("Lagi bersemangat ya{n}." to "Apa yang ingin kamu mulai?", "Energinya terasa." to "Mau dipakai untuk apa?"),
        "bahagia" to listOf("Bahagia yang mana hari ini?" to "Ceritakan momennya.", "Rasa ini boleh dinikmati tanpa alasan." to "Apa yang ingin kamu ingat?"),
        "lega" to listOf("Akhirnya ya{n}." to "Apa yang baru saja selesai?", "Satu beban turun." to "Bagaimana rasanya sekarang?")
    )

    private val Night: Map<Int, List<Pair<String, String>>> = mapOf(
        1 to listOf("Malam sering membuat semuanya terasa lebih berat." to "Tuliskan dulu, sisanya boleh menunggu besok."),
        2 to listOf("Harinya sudah hampir selesai{n}." to "Apa yang ingin kamu tinggalkan di hari ini?"),
        3 to listOf("Sebelum tidur, satu hal saja." to "Apa yang ingin kamu ingat dari hari ini?"),
        4 to listOf("Penutup hari yang baik{n}." to "Apa yang ingin kamu bawa ke besok?"),
        5 to listOf("Tidur dengan perasaan seperti ini enak ya." to "Tulis satu momennya sebelum lupa.")
    )
    private val Morning: Map<Int, List<Pair<String, String>>> = mapOf(
        1 to listOf("Pagi yang berat{n}?" to "Apa satu hal kecil yang bisa membuat hari ini sedikit lebih mudah?"),
        2 to listOf("Harinya baru mulai, tidak harus langsung baik." to "Apa yang kamu bawa dari kemarin?"),
        3 to listOf("Hari baru saja mulai{n}." to "Apa yang ingin kamu lakukan hari ini?"),
        4 to listOf("Pagi yang baik." to "Apa yang kamu nantikan hari ini?"),
        5 to listOf("Bangun dengan perasaan senang itu hadiah kecil." to "Ada apa pagi ini?")
    )

    private val Heavy = listOf(
        "Beberapa hari ini kamu mencatat hari yang berat." to "Kalau ada orang yang kamu percaya, bercerita ke mereka juga boleh.",
        "Hari-hari belakangan tidak ringan ya{n}." to "Menulis membantu mengingat, dan bicara dengan orang dekat juga pilihan yang baik."
    )

    /**
     * [turn] = sudah berapa kali suasana hati dipilih hari ini, supaya tiap perubahan mendapat kalimat lain.
     * [heavyDays] = berapa dari tujuh hari terakhir yang dicatat pengguna sebagai sedih atau kurang baik.
     */
    fun reply(mood: Int, emotions: List<String> = emptyList(), name: String = "", hour: Int = 12, dayKey: Int = 20260101, turn: Int = 0, heavyDays: Int = 0): Reply? {
        val base = Lines[mood] ?: return null
        val day = ordinal(dayKey)
        val step = day * 5 + turn * 3 + mood
        val timed = when (hour) { in 4..9 -> Morning; in 21..23, in 0..3 -> Night; else -> emptyMap() }[mood].orEmpty()
        val felt = emotions.lastOrNull { it in Felt }?.let { Felt.getValue(it) }
        val line = when {
            // Disebut paling sering dua hari sekali, dan hanya saat harinya memang dicatat berat.
            mood <= 2 && heavyDays >= HEAVY_FROM && turn == 0 && day % 2 == 0 -> Heavy[day / 2 % Heavy.size]
            felt != null -> felt[(day + turn) % felt.size]
            timed.isNotEmpty() && step % 4 == 0 -> timed[day % timed.size]
            else -> base[step % base.size]
        }
        // Hanya sebagian kalimat yang punya tempat untuk nama; tiap kalimat menyapa terasa seperti mesin.
        val called = if (name.isNotBlank()) ", ${name.trim()}" else ""
        return Reply(line.first.replace("{n}", called), line.second)
    }

    const val HEAVY_FROM = 4

    /** Semua kalimat, untuk diperiksa tes. */
    internal val everything: List<String> get() = (Lines.values + Felt.values + Night.values + Morning.values + listOf(Heavy)).flatten().flatMap { listOf(it.first, it.second) }
    internal fun count(mood: Int) = Lines.getValue(mood).size

    /** Nomor urut hari, supaya hari berikutnya selalu mendapat giliran kalimat berikutnya. */
    private fun ordinal(dayKey: Int): Int = (HabitMath.startOfDayKey(dayKey) / 86_400_000.0).let { kotlin.math.ceil(it).toInt() }

    // ------------------------------------------------------------ sapaan

    /** Kalimat di langit halaman Jurnal sebelum suasana hati dipilih. */
    fun hello(name: String, hour: Int, dayKey: Int, wroteToday: Boolean): Pair<String, String> {
        val time = when (hour) { in 4..10 -> "Selamat pagi"; in 11..14 -> "Selamat siang"; in 15..18 -> "Selamat sore"; else -> "Selamat malam" }
        val who = if (name.isBlank()) "$time." else "$time, ${name.trim()}."
        val asks = if (wroteToday) listOf("Ada yang ingin kamu tambahkan?", "Halaman hari ini masih terbuka.", "Bagaimana perasaanmu sekarang?")
        else listOf("Bagaimana perasaanmu hari ini?", "Apa kabar hatimu hari ini?", "Hari ini rasanya bagaimana?", "Bagaimana harimu sejauh ini?")
        return who to asks[ordinal(dayKey) % asks.size]
    }

    /** Judul halaman menulis. */
    fun heading(name: String): String = if (name.isBlank()) "Apa yang sedang kamu rasakan?" else "Apa yang sedang kamu rasakan, ${name.trim()}?"

    /** Setelah disimpan. Sama hangatnya untuk hari sedih dan hari bahagia. */
    fun saved(mood: Int, dayKey: Int, turn: Int): String {
        val any = listOf("Tersimpan. Terima kasih sudah menulis hari ini.", "Sudah aman di sini, hanya untukmu.", "Tersimpan. Kapan pun mau dilanjutkan, halamannya ada.", "Satu halaman lagi tentang kamu.", "Tersimpan. Semoga sekarang terasa sedikit lebih ringan.")
        val calm = any.take(4)
        return if (mood in 4..5) calm[(ordinal(dayKey) + turn) % calm.size] else any[(ordinal(dayKey) + turn) % any.size]
    }
}
