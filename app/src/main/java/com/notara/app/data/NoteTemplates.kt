package com.notara.app.data

/**
 * v2.8: kerangka catatan siap isi. Judulnya diberi tanggal supaya mudah dicari lagi. v3.0: kerangka belajar,
 * sebagian dengan kertasnya sendiri.
 */
enum class NoteTemplate(val label: String, val detail: String, val markdown: String, val paper: Paper? = null) {
    LESSON("Pelajaran", "Poin penting, contoh, dan yang belum paham", "## Poin penting\n- \n\n## Contoh\n\n\n## Belum paham\n- \n\n## Tugas\n- [ ] "),
    CORNELL(
        "Cornell", "Kata kunci di kolom kiri, ringkasan di bawah", "## Catatan\n\n\n\n## Pertanyaan\n- \n\n## Ringkasan\n",
        Paper(PaperKind.CORNELL, PaperTone.DEFAULT)
    ),
    SUMMARY(
        "Rangkuman", "Inti satu bab dalam satu halaman",
        "**Mata pelajaran:** \n**Bab:** \n\n## Inti bab\n\n\n## Istilah penting\n- **Istilah**: artinya\n\n## Rumus atau aturan\n\n\n## Yang sering keluar di ujian\n- "
    ),
    EXERCISE(
        "Latihan soal", "Soal, cara, dan yang perlu diulang",
        "**Materi:** \n**Benar:** 0 dari 0\n\n## Soal 1\n\n**Diketahui:** \n**Ditanya:** \n**Jawab:** \n\n---\n\n## Perlu diulang\n- [ ] ",
        Paper(PaperKind.GRID, PaperTone.DEFAULT)
    ),
    SCHEDULE(
        "Jadwal belajar", "Rencana belajar seminggu",
        "**Target minggu ini:** \n\n## Senin\n- [ ] \n\n## Selasa\n- [ ] \n\n## Rabu\n- [ ] \n\n## Kamis\n- [ ] \n\n## Jumat\n- [ ] \n\n## Akhir pekan\n- [ ] \n\n## Evaluasi\n"
    ),
    MEETING("Rapat", "Yang dibahas, keputusan, dan tindak lanjut", "**Hadir:** \n\n## Yang dibahas\n- \n\n## Keputusan\n- \n\n## Tindak lanjut\n- [ ] "),
    SHOPPING("Belanja", "Daftar centang kosong", "- [ ] ");

    /** Judul untuk hari [date], mis. "22 Des". */
    fun title(date: String): String = "$label $date"

    companion object { val QUICK = listOf(LESSON, CORNELL, EXERCISE, SHOPPING) }
}
