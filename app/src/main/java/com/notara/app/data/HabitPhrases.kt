package com.notara.app.data

/**
 * v3.0: kalimat pengingat kebiasaan (murni, diuji JVM). Nama kebiasaan ditulis bebas oleh pengguna,
 * jadi kalimatnya dirangkai dari kata depannya, bukan dari daftar kebiasaan tertentu.
 */
object HabitPhrases {
    data class Phrase(val title: String, val body: String)

    private val spaces = Regex("\\s+")
    /** Takaran dan target di belakang nama: "8 gelas", "20 menit", "1 halaman", "sebelum jam 11". */
    private val amount = Regex("\\s+(\\d.*|sebelum\\s.*|jam\\s.*|pukul\\s.*|setiap\\s.*|tiap\\s.*)$", RegexOption.IGNORE_CASE)

    fun of(name: String): Phrase {
        val clean = name.trim().replace(spaces, " ").trimEnd('.', '!', '?')
        if (clean.isEmpty()) return Phrase("Waktunya kebiasaanmu", "Sudah dikerjakan hari ini?")
        // Nama diri dan singkatan ("Al-Kahfi", "IELTS") tidak dikecilkan.
        val said = if (clean.length > 1 && clean[1].isUpperCase()) clean else clean.replaceFirstChar { it.lowercaseChar() }
        val action = when (said) { "minum", "air", "air putih", "minum air putih" -> "minum air"; else -> said }
        val core = action.replace(amount, "").ifBlank { action }
        val first = core.substringBefore(' ')
        val body = when (first) {
            "tidur", "istirahat" -> "Sudah siap istirahat?"
            "bangun" -> "Sudah bangun dan siap mulai?"
            else -> "Sudah $core hari ini?"
        }
        return Phrase("Waktunya $action", body)
    }
}

/** v3.0: durasi tunda di tombol notifikasi. Labelnya pendek supaya tidak terpotong di layar kecil. */
object SnoozeChoices {
    val All = listOf(5, 10, 15, 30, 60, 120)
    val Default = listOf(10, 30)

    fun label(minutes: Int): String = if (minutes >= 60 && minutes % 60 == 0) "${minutes / 60} jam" else "$minutes mnt"
    fun longLabel(minutes: Int): String = if (minutes >= 60 && minutes % 60 == 0) "${minutes / 60} jam" else "$minutes menit"

    /** Dua durasi berbeda, terurut; pilihan tersimpan yang rusak kembali ke bawaan. */
    fun parse(text: String?): List<Int> {
        val picked = text.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in All }.distinct().sorted()
        return if (picked.size == 2) picked else Default
    }

    /** Ganti tombol ke-[slot] menjadi [minutes]; bila bentrok dengan tombol satunya, keduanya bertukar. */
    fun with(current: List<Int>, slot: Int, minutes: Int): List<Int> {
        val other = current[1 - slot]
        val next = if (other == minutes) listOf(current[slot], minutes) else listOf(other, minutes)
        return if (next[0] == next[1]) Default else next.sorted()
    }
}
