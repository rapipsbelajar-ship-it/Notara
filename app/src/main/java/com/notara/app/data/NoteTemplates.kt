package com.notara.app.data

/** v2.8: kerangka catatan siap isi. Judulnya diberi tanggal supaya mudah dicari lagi. */
enum class NoteTemplate(val label: String, private val body: String) {
    LESSON("Pelajaran", "## Poin penting\n- \n\n## Contoh\n\n\n## Belum paham\n- \n\n## Tugas\n- [ ] "),
    MEETING("Rapat", "**Hadir:** \n\n## Yang dibahas\n- \n\n## Keputusan\n- \n\n## Tindak lanjut\n- [ ] "),
    SHOPPING("Belanja", "- [ ] ");

    /** Judul dan isi (markdown) untuk hari [date], mis. "22 Des". */
    fun title(date: String): String = "$label $date"
    val markdown: String get() = body
}
