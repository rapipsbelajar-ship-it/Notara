package com.notara.app.data

/**
 * v3.2: meditasi napas, pengganti push up. Hitungan murni (diuji unit test): irama napas, kalimat yang menemani,
 * dan cara membuka kunci yang boleh dipakai.
 */
object CalmMath {
    const val DEFAULT_MINUTES = 5
    /** Pilihan lama meditasi, dari yang paling singkat. */
    val MINUTES = listOf(2, 3, 5, 7, 10, 15, 20, 30)

    enum class Breath(val label: String, val millis: Long) {
        IN("Tarik napas", 4_000), HOLD("Tahan", 4_000), OUT("Buang pelan-pelan", 6_000)
    }

    val CYCLE = Breath.entries.sumOf { it.millis }
    private const val SMALL = 0.55f

    /** Bagian napas pada [elapsed] milidetik, dan sudah sejauh mana (0..1). */
    fun breath(elapsed: Long): Pair<Breath, Float> {
        var t = elapsed.coerceAtLeast(0L) % CYCLE
        Breath.entries.forEach { b -> if (t < b.millis) return b to t / b.millis.toFloat(); t -= b.millis }
        return Breath.IN to 0f
    }

    /** Besar daunnya: membuka saat menarik napas, menguncup saat membuang. */
    fun bloom(elapsed: Long): Float {
        val (b, f) = breath(elapsed)
        return when (b) {
            Breath.IN -> SMALL + (1f - SMALL) * ease(f)
            Breath.HOLD -> 1f
            Breath.OUT -> 1f - (1f - SMALL) * ease(f)
        }
    }

    private fun ease(f: Float) = f * f * (3f - 2f * f)

    /** Kalimat yang menemani, dibagi rata sepanjang meditasinya. */
    fun line(lines: List<String>, elapsed: Long, total: Long): String =
        if (lines.isEmpty()) "" else lines[(elapsed.coerceIn(0L, total) * lines.size / total.coerceAtLeast(1L)).toInt().coerceAtMost(lines.size - 1)]

    val URGE = listOf(
        "Duduk yang nyaman, bahunya dilemaskan. Boleh sambil merem.",
        "Rasakan udaranya masuk lewat hidung, keluar lewat mulut.",
        "Rasa kepengen itu kayak ombak. Naik, lalu turun sendiri.",
        "Pikiran lari ke mana-mana itu wajar. Balik lagi ke napasmu.",
        "Sedikit lagi. Rasakan badanmu sekarang, lebih ringan?"
    )
    val FOCUS = listOf(
        "Duduk yang nyaman, bahunya dilemaskan. Boleh sambil merem.",
        "Rasakan udaranya masuk lewat hidung, keluar lewat mulut.",
        "Capek atau bosan itu wajar. Nggak perlu dilawan.",
        "Pikiran lari ke mana-mana itu wajar. Balik lagi ke napasmu.",
        "Sedikit lagi. Habis ini kamu yang memutuskan."
    )

    /** Pilihan lama berikutnya ([by] 1) atau sebelumnya ([by] -1). */
    fun step(minutes: Int, by: Int): Int {
        val i = MINUTES.indexOfFirst { it >= minutes }.let { if (it < 0) MINUTES.size - 1 else it }
        return MINUTES[(i + by).coerceIn(0, MINUTES.size - 1)]
    }
}

/**
 * Cara membuka kunci (mematikan pemblokir, selesai fokus lebih cepat). Sampai 3.1 pilihannya "PUSHUP"; nilai itu, dan
 * nilai apa pun yang tidak dikenal, dibaca sebagai meditasi, jadi tidak ada yang terkunci dari pemblokirnya sendiri.
 */
enum class UnlockWay {
    CALM, PIN, EITHER;

    /** Yang benar-benar ditawarkan di layar buka kunci. Tidak pernah kosong. */
    fun offers(hasPin: Boolean): List<UnlockWay> = buildList {
        if (this@UnlockWay != PIN || !hasPin) add(CALM)
        if (this@UnlockWay != CALM && hasPin) add(PIN)
    }

    companion object {
        fun of(stored: String?): UnlockWay = entries.firstOrNull { it.name == stored } ?: CALM
    }
}
