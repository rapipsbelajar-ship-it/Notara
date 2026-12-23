package com.notara.app.data

/** Satu pilihan huruf di catatan. [weights] = ketebalan yang benar-benar ada di berkasnya. */
class NoteFont(val key: String, val label: String, val about: String, val weights: List<Int>)

object NoteFontList {
    private fun range(from: Int, to: Int) = (from..to step 100).toList()

    val builtIn = listOf(
        NoteFont("", "Notara", "Bawaan aplikasi: Inter, judulnya Caladea", listOf(400, 500, 600)),
        NoteFont("system", "Bawaan HP", "Ikut huruf perangkatmu", listOf(300, 400, 500, 700)),
        NoteFont("inter", "Inter", "Bersih, enak dibaca lama", listOf(400, 500, 600)),
        NoteFont("poppins", "Poppins", "Bulat dan tegas", listOf(400, 500, 700)),
        NoteFont("manrope", "Manrope", "Modern dan ringan", range(200, 800)),
        NoteFont("nunito", "Nunito", "Lembut dan ramah", range(200, 900)),
        NoteFont("lora", "Lora", "Seperti buku cerita", range(400, 700)),
        NoteFont("playfair", "Playfair Display", "Anggun untuk judul", range(400, 900)),
        NoteFont("caveat", "Caveat", "Tulisan tangan", range(400, 700)),
        NoteFont("jetbrains", "JetBrains Mono", "Lebar sama, untuk kode", range(100, 800)),
        NoteFont("naskh", "Noto Naskh Arabic", "Arab dengan harakat jelas", range(400, 700))
    )

    /** Kunci huruf milik pengguna: sidik berkasnya. */
    const val USER = "u:"
    fun find(key: String): NoteFont? = builtIn.firstOrNull { it.key == key }
    fun weightName(w: Int): String = when {
        w <= 250 -> "Sangat tipis"
        w <= 350 -> "Tipis"
        w <= 450 -> "Biasa"
        w <= 550 -> "Sedang"
        w <= 650 -> "Agak tebal"
        w <= 750 -> "Tebal"
        else -> "Sangat tebal"
    }
}
