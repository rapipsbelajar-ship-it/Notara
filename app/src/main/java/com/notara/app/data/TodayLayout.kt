package com.notara.app.data

/** Bagian halaman Hari ini yang bisa diurutkan dan disembunyikan. Sapaan dan ringkasan selalu di atas. */
enum class TodayPart(val label: String, val hint: String) {
    CAPTURE("Ketik cepat", "Tulis bebas, Notara yang memilah"),
    AGENDA("Rencana hari ini", "Pengingat dan acara di satu batang"),
    HABITS("Kebiasaan", "Yang dicentang tiap hari"),
    STUDY("Belajar", "Fokus, pelajaran, dan tugas"),
    MOOD("Mood dan jurnal", "Catatan singkat tentang harimu"),
    MONEY("Keuangan", "Anggaran dan tagihan terdekat"),
    PLANT("Tanaman", "Berdiri di samping sapaan")
}

/** Urutan dan bagian yang disembunyikan (murni, diuji JVM). Disimpan sebagai "AGENDA,-MONEY,HABITS". */
data class TodayLayout(val order: List<TodayPart>, val hidden: Set<TodayPart>) {
    val visible get() = order.filter { it !in hidden }

    /** Bagian yang ikut diurutkan. Tanaman selalu berdiri di samping sapaan. */
    val movable get() = order.filter { it != TodayPart.PLANT }

    /** Pindahkan yang ke-[from] ke posisi [to] di [movable]. */
    fun move(from: Int, to: Int): TodayLayout {
        val list = movable
        if (from !in list.indices || to !in list.indices || from == to) return this
        val moved = list.toMutableList().apply { add(to, removeAt(from)) }
        return copy(order = moved + TodayPart.PLANT)
    }

    fun show(part: TodayPart, on: Boolean) = copy(hidden = if (on) hidden - part else hidden + part)
    fun encode() = order.joinToString(",") { (if (it in hidden) "-" else "") + it.name }

    companion object {
        // Untuk pengguna tanpa susunan tersimpan, tampilkan rencana dan kebiasaan dulu.
        // Ketik cepat dan semua bagian lama tetap ada; parse tidak mengubah susunan tersimpan.
        val Default = TodayLayout(
            listOf(TodayPart.AGENDA, TodayPart.HABITS, TodayPart.CAPTURE) +
                TodayPart.entries.filter { it !in setOf(TodayPart.AGENDA, TodayPart.HABITS, TodayPart.CAPTURE) },
            emptySet()
        )

        /** Nama yang tidak dikenal dilewati; bagian baru dari versi berikutnya masuk di urutan bawaannya. */
        fun parse(text: String?): TodayLayout {
            if (text.isNullOrBlank()) return Default
            val hidden = mutableSetOf<TodayPart>()
            val order = text.split(',').mapNotNull { raw ->
                TodayPart.entries.firstOrNull { it.name == raw.trim().removePrefix("-") }?.also { if (raw.trim().startsWith("-")) hidden += it }
            }.distinct().toMutableList()
            TodayPart.entries.forEach { if (it !in order) order.add(it.ordinal.coerceAtMost(order.size), it) }
            return TodayLayout(order, hidden)
        }
    }
}
