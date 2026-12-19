package com.notara.app.data

/**
 * v1.6: olahan teks catatan yang tidak butuh UI (diuji unit test):
 * progres checklist, hapus semua centang, pindah item selesai ke bawah, dan tag.
 */
object NoteText {

    private val unchecked = Regex("^(\\s*)- \\[ \\]")
    private val checked = Regex("^(\\s*)- \\[[xX]\\]")

    fun isChecklistLine(line: String): Boolean = unchecked.containsMatchIn(line) || checked.containsMatchIn(line)
    fun isChecked(line: String): Boolean = checked.containsMatchIn(line)

    /** (selesai, total) item checklist di [content]. */
    fun checklistProgress(content: String): Pair<Int, Int> {
        var done = 0
        var total = 0
        content.lineSequence().forEach { line ->
            when {
                checked.containsMatchIn(line) -> { done++; total++ }
                unchecked.containsMatchIn(line) -> total++
            }
        }
        return done to total
    }

    /** Hapus semua centang ("- [x]" -> "- [ ]"), mis. untuk memakai ulang daftar belanja. */
    fun uncheckAll(content: String): String =
        content.lines().joinToString("\n") { line ->
            checked.find(line)?.let { m -> m.groupValues[1] + "- [ ]" + line.substring(m.range.last + 1) } ?: line
        }

    /**
     * Pindahkan item checklist yang sudah dicentang ke akhir kelompoknya.
     * Kelompok = baris checklist yang berurutan; baris lain tidak bergeser.
     */
    fun moveCheckedToBottom(content: String): String {
        val lines = content.lines()
        val out = ArrayList<String>(lines.size)
        var i = 0
        while (i < lines.size) {
            if (!isChecklistLine(lines[i])) {
                out += lines[i]; i++; continue
            }
            val group = mutableListOf<String>()
            while (i < lines.size && isChecklistLine(lines[i])) { group += lines[i]; i++ }
            out += group.filter { !isChecked(it) }
            out += group.filter { isChecked(it) }
        }
        return out.joinToString("\n")
    }

    /** Daftar tag bersih (tanpa #, tanpa spasi tepi, tanpa duplikat, urutan tetap). */
    fun parseTags(raw: String): List<String> =
        raw.split(',', '\n')
            .map { it.trim().removePrefix("#").trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

    fun joinTags(tags: List<String>): String = parseTags(tags.joinToString(",")).joinToString(",")
}
