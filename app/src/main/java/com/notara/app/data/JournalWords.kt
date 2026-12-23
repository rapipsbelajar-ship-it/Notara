package com.notara.app.data

/** v3.1: kata-kata untuk suasana hati, emosi, dan penyebabnya. Yang disimpan di database hanya kuncinya. */
object Moods {
    val Labels = listOf("Sedih", "Kurang baik", "Biasa", "Baik", "Bahagia")
    fun label(mood: Int): String? = Labels.getOrNull(mood - 1)
}

/** Satu pilihan. [lean] -1 berat, 0 tengah, 1 ringan: hanya untuk mengurutkan pilihan, tidak pernah dinilai. */
class Word(val key: String, val label: String, val lean: Int = 0)

object Feelings {
    val All = listOf(
        Word("lelah", "Lelah", -1), Word("cemas", "Cemas", -1), Word("kesepian", "Kesepian", -1), Word("kecewa", "Kecewa", -1), Word("marah", "Marah", -1), Word("bingung", "Bingung", -1),
        Word("tenang", "Tenang", 1), Word("bersyukur", "Bersyukur", 1), Word("bangga", "Bangga", 1), Word("semangat", "Bersemangat", 1), Word("bahagia", "Bahagia", 1), Word("lega", "Lega", 1)
    )
    private val byKey = All.associateBy { it.key }
    fun label(key: String): String? = byKey[key]?.label
    fun lean(key: String): Int = byKey[key]?.lean ?: 0

    /** Yang paling mungkin dicari didahulukan; semuanya tetap bisa dipilih di suasana hati apa pun. */
    fun sortedFor(mood: Int): List<Word> = when (mood) { 1, 2 -> All.sortedBy { it.lean }; 4, 5 -> All.sortedByDescending { it.lean }; else -> All }
}

object Causes {
    const val OWN = "u:"
    const val MAX_LABEL = 24
    val All = listOf(
        Word("sekolah", "Sekolah"), Word("tugas", "Tugas"), Word("nilai", "Nilai"), Word("keluarga", "Keluarga"), Word("teman", "Pertemanan"), Word("hubungan", "Hubungan"),
        Word("pikiran", "Pikiran sendiri"), Word("kesehatan", "Kesehatan"), Word("tidur", "Kurang tidur"), Word("uang", "Keuangan"), Word("depan", "Masa depan"), Word("capaian", "Pencapaian"),
        Word("hobi", "Hobi"), Word("gerak", "Aktivitas fisik"), Word("lain", "Lainnya")
    )
    private val byKey = All.associateBy { it.key }

    /** Kategori buatan sendiri membawa namanya di kuncinya, jadi entri lama tetap terbaca walau kategorinya dihapus. */
    fun label(key: String): String = byKey[key]?.label ?: key.removePrefix(OWN)

    /** Kunci untuk nama buatan sendiri; null bila kosong. Nama yang sama dengan bawaan memakai yang bawaan. */
    fun own(name: String): String? {
        val clean = name.replace(Regex("[,\\n\\r]"), " ").replace(Regex("\\s+"), " ").trim().take(MAX_LABEL).trim()
        if (clean.isEmpty()) return null
        All.firstOrNull { it.label.equals(clean, ignoreCase = true) }?.let { return it.key }
        return OWN + clean
    }

    /** Daftar buatan sendiri di penyimpanan pribadi: satu kunci per baris. */
    fun decodeOwn(text: String?): List<String> = text.orEmpty().lines().filter { it.startsWith(OWN) && it.length > OWN.length }.distinctBy { it.lowercase() }
    fun encodeOwn(keys: List<String>): String = keys.distinctBy { it.lowercase() }.take(40).joinToString("\n")
}

/** Daftar kunci dalam satu kolom. */
object Keys {
    fun split(text: String): List<String> = text.split(',').filter { it.isNotBlank() }
    fun join(keys: Collection<String>): String = keys.filter { it.isNotBlank() && ',' !in it }.distinct().joinToString(",")
    fun toggle(text: String, key: String): String = split(text).let { if (key in it) join(it - key) else join(it + key) }
}
