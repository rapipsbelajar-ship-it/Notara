package com.notara.app.data

/** Calon kartu dari isi catatan, belum disimpan. [from] = sebabnya, supaya pengguna tahu dari mana. */
data class CardDraft(val front: String, val back: String, val from: String)

/**
 * v3.0: kartu hafalan. Jadwal ulangnya memakai kotak Leitner: setiap kali ingat, kartunya pindah ke kotak yang
 * lebih jarang ditanyakan; begitu lupa, kembali ke kotak pertama. Calon kartu dicari dengan aturan sederhana
 * dari cara orang menulis catatan, hanya saat diminta.
 */
object CardMath {
    /** Jeda hari sampai ditanyakan lagi, menurut kotaknya. */
    val DAYS = intArrayOf(0, 1, 3, 7, 14, 30)
    const val AGAIN_MINUTES = 10
    /** Mulai kotak ini kartunya disebut hafal. */
    const val KNOWN = 4

    fun answer(card: Flashcard, remembered: Boolean, now: Long): Flashcard {
        if (!remembered) return card.copy(box = 0, dueAt = now + AGAIN_MINUTES * 60_000L, lastAt = now, reviews = card.reviews + 1, lapses = card.lapses + 1)
        val box = (card.box + 1).coerceAtMost(DAYS.size - 1)
        return card.copy(box = box, dueAt = CalendarMath.addDays(CalendarMath.startOfDay(now), DAYS[box]), lastAt = now, reviews = card.reviews + 1)
    }

    /** Yang sudah waktunya diulang: yang paling lama menunggu dulu. */
    fun due(cards: List<Flashcard>, now: Long): List<Flashcard> = cards.filter { it.dueAt <= now }.sortedWith(compareBy({ it.dueAt }, { it.id }))

    /** Kapan ditanyakan lagi kalau ingat, untuk tulisan di tombolnya. */
    fun nextLabel(card: Flashcard): String = DAYS[(card.box + 1).coerceAtMost(DAYS.size - 1)].let { if (it == 1) "besok" else "$it hari lagi" }

    const val MAX_DRAFTS = 60
    private val DEFINES = Regex("^(.{2,60}?)\\s+(adalah|ialah|merupakan|yaitu|artinya|disebut juga|is|are|means)\\s+(.{4,})$", RegexOption.IGNORE_CASE)
    private val PAIR = Regex("^(.{2,60}?)(?:\\s*(?:→|=>|->)\\s*|\\s+[=–—-]\\s+)(.{2,})$")
    private val COLON = Regex("^([^:]{2,60}):\\s+(.{2,})$")

    /** Cari pasangan tanya-jawab di [text] dan [tables]. */
    fun suggest(text: RichText, tables: List<TableData> = emptyList()): List<CardDraft> {
        val out = LinkedHashMap<String, CardDraft>()
        fun put(front: String, back: String, from: String) {
            val f = front.trim().trimEnd('=', '-').trim()
            val b = back.trim()
            if (f.length in 2..300 && b.isNotEmpty() && b.length <= 1_200 && !f.equals(b, ignoreCase = true)) out.putIfAbsent(f.lowercase(), CardDraft(f, b, from))
        }
        val starts = text.starts()
        val body = text.lines.indices.map { i -> text.text.substring(starts[i], text.lineEnd(starts[i])).replace(RichText.GUARD.toString(), "").trim() }
        // Baris yang sudah jadi jawaban tidak dijadikan kartu lagi.
        val used = BooleanArray(body.size)
        body.forEachIndexed { i, line ->
            if (line.isEmpty() || used[i] || text.lines[i].kind == LineKind.CODE) return@forEachIndexed
            val kind = text.lines[i].kind
            if (line.endsWith("?") && line.length > 4) {
                val answer = ArrayList<String>()
                var j = i + 1
                while (j < body.size && answer.size < 6 && body[j].isNotEmpty() && !body[j].endsWith("?") && !text.lines[j].kind.isHeading) { answer += body[j]; used[j] = true; j++ }
                if (answer.isNotEmpty()) put(line, answer.joinToString("\n").removePrefix("Jawab:").removePrefix("jawab:"), "Pertanyaan")
                return@forEachIndexed
            }
            if (kind.isHeading) {
                val list = ArrayList<String>()
                var j = i + 1
                while (j < body.size && text.lines[j].kind.isList && body[j].isNotEmpty()) { list += body[j]; j++ }
                // Daftar yang tiap barisnya sudah berpasangan lebih berguna sebagai kartu sendiri-sendiri.
                if (list.size in 2..8 && list.count { pair(it) != null } * 2 < list.size) {
                    put(line, list.joinToString("\n") { "• $it" }, "Judul dan daftarnya")
                    for (k in i + 1 until j) used[k] = true
                }
                return@forEachIndexed
            }
            pair(line)?.let { (f, b, from) -> put(f, b, from); return@forEachIndexed }
            cloze(text, starts[i], line)?.let { (f, b) -> put(f, b, "Teks yang distabilo") }
        }
        tables.forEach { t ->
            if (t.columns < 2) return@forEach
            t.rows.drop(if (t.header) 1 else 0).forEach { r -> put(r[0], r.drop(1).filter { it.isNotBlank() }.joinToString("\n"), "Tabel") }
        }
        return out.values.take(MAX_DRAFTS)
    }

    private fun pair(line: String): Triple<String, String, String>? {
        DEFINES.find(line)?.let { m ->
            val (what, verb, rest) = m.destructured
            if (what.split(' ').size > 8) return@let
            return Triple(if (verb.equals("artinya", true) || verb.equals("means", true)) "Apa arti ${what.trim()}?" else "Apa itu ${what.trim()}?", rest, "Definisi")
        }
        COLON.find(line)?.let { m ->
            val (term, rest) = m.destructured
            // "Pukul 10: ..." dan sejenisnya tetap boleh; alamat web dan jam tidak kena karena butuh spasi setelah titik dua.
            if (term.split(' ').size <= 8) return Triple(term, rest, "Istilah dan penjelasan")
        }
        PAIR.find(line)?.let { m ->
            val (a, b) = m.destructured
            if (a.split(' ').size <= 6 && a.any { it.isLetter() }) return Triple(a, b, "Pasangan")
        }
        return null
    }

    /** Kalimat dengan kata yang distabilo dikosongkan. */
    private fun cloze(text: RichText, start: Int, line: String): Pair<String, String>? {
        val end = text.lineEnd(start)
        val raw = text.text.substring(start, end)
        val marked = BooleanArray(raw.length) { RichStyle.look(text.styles[start + it]).mark != 0 }
        if (marked.none { it } || line.split(' ').size < 4) return null
        val front = StringBuilder()
        val back = ArrayList<String>()
        var i = 0
        while (i < raw.length) {
            if (!marked[i]) { front.append(raw[i++]); continue }
            val from = i
            while (i < raw.length && marked[i]) i++
            val word = raw.substring(from, i)
            if (word.isBlank()) { front.append(word); continue }
            back += word.trim()
            front.append(word.takeWhile { it == ' ' }).append("_____").append(word.takeLastWhile { it == ' ' })
        }
        // Kalimat yang distabilo semuanya tidak menyisakan petunjuk.
        val hint = front.toString().replace("_____", " ").count { it.isLetterOrDigit() }
        return if (back.isEmpty() || hint < 6) null else front.toString().trim() to back.joinToString(", ")
    }
}
