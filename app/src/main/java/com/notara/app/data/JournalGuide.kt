package com.notara.app.data

/** v3.1: bantuan menulis. Tiap panduan hanya memberi pertanyaan; menjawabnya selalu pilihan. */
class Guide(
    val key: String, val label: String, val about: String, val questions: List<String>,
    /** Kalimat pertama di halaman kosongnya. */
    val placeholder: String = Guides.PLACEHOLDER
)

object Guides {
    const val PLACEHOLDER = "Ceritakan apa yang terjadi hari ini..."
    const val LETTER = "surat"
    const val WEEK = "pekan"

    val Free = Guide("", "Curhat bebas", "Tanpa pertanyaan, langsung menulis", emptyList())

    val All = listOf(
        Free,
        Guide(
            "harian", "Refleksi harian", "Menengok hari ini dari awal sampai akhir",
            listOf("Apa hal paling berkesan hari ini?", "Apa yang membuatmu merasa lelah?", "Apa yang berjalan lebih baik dari dugaanmu?", "Apa yang ingin kamu lakukan berbeda?", "Apa satu hal kecil yang ingin kamu coba besok?")
        ),
        Guide(
            "syukur", "Jurnal rasa syukur", "Hal kecil yang terasa cukup",
            listOf("Apa tiga hal kecil yang terasa cukup hari ini?", "Siapa yang membuat harimu sedikit lebih mudah?", "Apa yang biasanya kamu anggap biasa, tapi hari ini terasa berarti?", "Tempat atau suasana apa yang kamu nikmati hari ini?"),
            "Tidak harus besar. Kopi yang pas pun boleh."
        ),
        Guide(
            "evaluasi", "Evaluasi diri", "Melihat usahamu dengan adil",
            listOf("Apa yang sudah kamu usahakan, apa pun hasilnya?", "Apa yang ternyata sulit, dan kenapa?", "Apa yang bisa kamu kendalikan?", "Bantuan apa yang mungkin kamu perlukan?", "Apa yang ingin kamu apresiasi dari dirimu hari ini?")
        ),
        Guide(
            "tidur", "Refleksi sebelum tidur", "Menurunkan yang masih berputar di kepala",
            listOf("Apa yang masih berputar di kepalamu?", "Mana yang bisa menunggu sampai besok?", "Apa yang ingin kamu ingat dari hari ini?", "Apa yang sebenarnya kamu butuhkan sekarang?"),
            "Taruh di sini dulu, besok bisa dilihat lagi."
        ),
        Guide(
            "bahagia", "Hal yang membuatku bahagia", "Mengumpulkan yang membuatmu tersenyum",
            listOf("Apa yang membuatmu tersenyum akhir-akhir ini?", "Dengan siapa kamu merasa paling jadi diri sendiri?", "Kegiatan apa yang membuatmu lupa waktu?", "Kenangan mana yang masih hangat sampai sekarang?")
        ),
        Guide(
            "pikiran", "Hal yang sedang kupikirkan", "Menata isi kepala satu per satu",
            listOf("Apa yang paling sering muncul di pikiranmu?", "Apa yang kamu tahu pasti, dan apa yang masih dugaan?", "Kalau temanmu ada di posisi ini, apa yang akan kamu katakan?", "Apa langkah paling kecil yang mungkin?")
        ),
        Guide(
            LETTER, "Surat untuk diri sendiri", "Bisa dibuka sekarang atau di masa depan",
            listOf("Apa yang ingin kamu ingat dari masa ini?", "Apa yang sedang kamu perjuangkan?", "Apa yang kamu harapkan saat surat ini dibuka?", "Apa yang ingin kamu katakan dengan lembut ke dirimu?"),
            "Halo, diriku..."
        ),
        Guide(
            "besok", "Target hari esok", "Secukupnya, bukan sebanyaknya",
            listOf("Apa satu hal yang paling penting besok?", "Apa yang cukup dikerjakan separuh dulu?", "Kapan kamu akan istirahat?", "Apa yang boleh tidak dikerjakan besok?"),
            "Besok aku ingin..."
        ),
        Guide(
            WEEK, "Evaluasi mingguan", "Melihat tujuh hari sekaligus",
            listOf("Hari mana yang paling kamu ingat minggu ini, dan kenapa?", "Apa yang sering menguras tenagamu?", "Apa yang diam-diam membantu?", "Siapa yang ingin kamu hubungi lagi?", "Apa yang ingin kamu bawa ke minggu depan?")
        )
    )
    private val byKey = All.associateBy { it.key }
    fun of(key: String): Guide = byKey[key] ?: Free

    /** Baru pertanyaan panduannya saja, belum ada satu jawaban pun: dianggap belum menulis. */
    fun unanswered(text: String): Boolean = text.lineSequence().map { it.trim() }.all { it.isEmpty() || it in asked }
    private val asked by lazy { All.flatMap { it.questions }.toSet() }

    /** Pertanyaan ringan untuk "Refleksi diri" setelah selesai menulis; [turn] menggeser pilihannya. */
    private val After = listOf(
        "Apa yang sebenarnya kamu butuhkan sekarang?", "Apa yang bisa kamu kendalikan?", "Apa satu hal kecil yang ingin kamu coba besok?", "Apa yang ingin kamu apresiasi dari dirimu hari ini?",
        "Apa yang berubah setelah kamu menuliskannya?", "Apa yang ingin kamu ingat dari hari ini?", "Siapa yang bisa kamu ajak bicara soal ini?"
    )
    fun reflection(turn: Int, count: Int = 3): List<String> = List(count) { After[(turn * count + it) % After.size] }

    /** Jawaban refleksi jadi bagian dari tulisannya, supaya bisa disunting seperti biasa. */
    fun withReflection(text: String, answers: List<Pair<String, String>>): String {
        val filled = answers.filter { it.second.isNotBlank() }
        if (filled.isEmpty()) return text
        val part = filled.joinToString("\n\n") { (q, a) -> "**$q**\n${a.trim()}" }
        return if (text.isBlank()) part else text.trimEnd() + "\n\n" + part
    }
}
