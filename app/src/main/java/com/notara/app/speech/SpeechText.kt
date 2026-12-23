package com.notara.app.speech

/** v3.2: merapikan hasil pengenal suara sebelum masuk ke tulisan (murni, diuji unit test). */
object SpeechText {
    private val marks = listOf(
        "tanda titik koma" to ";", "tanda titik dua" to ":", "tanda titik" to ".", "tanda koma" to ",", "tanda tanya" to "?", "tanda seru" to "!",
        "paragraf baru" to "\n\n", "baris baru" to "\n"
    )

    /** "tanda titik" jadi ".", "baris baru" jadi ganti baris. Kata "titik" biasa dibiarkan. */
    fun commands(heard: String): String {
        var text = heard.trim().replace(Regex("\\s+"), " ")
        for ((words, mark) in marks) text = text.replace(Regex("\\s*\\b${Regex.escape(words)}\\b\\s*", RegexOption.IGNORE_CASE)) { if (mark[0] == '\n') mark else "$mark " }
        return text.trim(' ')
    }

    /** Teks yang disisipkan di belakang [before]: spasi dan huruf besarnya menyesuaikan. */
    fun next(before: String, heard: String): String {
        val text = commands(heard)
        if (text.isEmpty()) return ""
        val out = StringBuilder()
        val last = before.lastOrNull()
        if (last != null && !last.isWhitespace() && last !in "([\"'" && text[0] !in ".,?!;:\n") out.append(' ')
        // Awal tulisan, awal baris, dan sesudah tanda baca penutup: huruf besar.
        var capital = before.trimEnd(' ').lastOrNull().let { it == null || it in ".?!\n" }
        for (ch in text) {
            if (capital && ch.isLetterOrDigit()) { out.append(ch.uppercaseChar()); capital = false } else out.append(ch)
            if (ch in ".?!\n") capital = true
        }
        return out.toString()
    }
}
