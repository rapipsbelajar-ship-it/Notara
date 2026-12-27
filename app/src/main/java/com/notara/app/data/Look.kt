package com.notara.app.data

/** v3.3: gaya tampilan seluruh aplikasi. */
enum class Look(val label: String, val hint: String) {
    /** Bawaan sejak 3.3. Selalu gelap. */
    AURORA("Cahaya", "Gelap, cahayanya bergerak pelan, dan kartu dompetnya bisa dibalik"),
    /** Tampilan sampai 3.2: kertas, tinta, dan pigmen tanaman. Terang atau gelap. */
    BOTANI("Daun", "Tampilan sampai versi 3.2, bisa terang atau gelap")
}
