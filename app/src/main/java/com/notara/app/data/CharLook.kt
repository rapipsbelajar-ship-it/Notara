package com.notara.app.data

/** Gaya huruf (bit per huruf) di [RichText]. Bit 8 ke atas = nomor [CharLook]. */
object RichStyle {
    const val BOLD = 1
    const val ITALIC = 2
    const val STRIKE = 4
    const val CODE = 8
    /** v3.0. */
    const val UNDERLINE = 16

    /** Yang bisa ditulis sebagai markdown; sisanya disimpan [NoteFormat]. */
    const val MARKDOWN = BOLD or ITALIC or STRIKE or CODE

    fun bits(style: Int): Int = style and 0xFF
    fun look(style: Int): CharLook = CharLooks.of(style ushr 8)
    fun withLook(style: Int, look: CharLook): Int = (style and 0xFF) or (CharLooks.id(look) shl 8)
}

/**
 * v3.0: penampilan huruf di luar tebal dan miring. Nilai 0 atau kosong = ikut huruf dasar catatannya.
 * Warna: 1..31 = nomor warna di palet (ikut tema terang dan gelap), selain itu ARGB penuh.
 */
data class CharLook(
    /** Kunci huruf (lihat NoteFont); kosong = huruf dasar. */
    val font: String = "",
    /** Ukuran 8..72. */
    val size: Int = 0,
    /** Ketebalan 100..900. */
    val weight: Int = 0,
    /** Jarak antarhuruf, seperseratus em; bisa negatif. */
    val spacing: Int = 0,
    val color: Int = 0,
    /** Warna latar (stabilo teks). */
    val mark: Int = 0,
    /** Alamat yang dibuka saat diketuk; ikut disimpan di markdown. */
    val link: String = ""
) {
    val isPlain: Boolean get() = this == NONE
    /** Tanpa tautan, untuk bagian yang disimpan di luar markdown. */
    fun unlinked(): CharLook = if (link.isEmpty()) this else copy(link = "")

    companion object {
        val NONE = CharLook()
        const val MIN_SIZE = 8
        const val MAX_SIZE = 72
    }
}

/**
 * Daftar [CharLook] yang pernah dipakai selama aplikasi hidup. Tiap huruf cukup menyimpan nomornya,
 * jadi catatan panjang tetap ringan dan gaya dua huruf bisa dibandingkan sebagai angka.
 */
object CharLooks {
    private val ids = HashMap<CharLook, Int>().apply { put(CharLook.NONE, 0) }
    @Volatile private var all: Array<CharLook> = arrayOf(CharLook.NONE)

    @Synchronized
    fun id(look: CharLook): Int = ids.getOrPut(look) {
        all = all + look
        all.size - 1
    }

    fun of(id: Int): CharLook = all.getOrElse(id) { CharLook.NONE }
}

/** Rata paragraf. [JUSTIFY] hanya tersedia untuk seluruh catatan (batas penata teks Android). */
enum class TextAlign { START, CENTER, END }

/** v3.0: tata letak satu paragraf. 0 = ikut dasar catatan. */
data class ParaLook(
    val align: TextAlign = TextAlign.START,
    /** Jarak baris dalam persen (100 = rapat bawaan). */
    val lineGap: Int = 0,
    /** Ruang di bawah paragraf, dp. */
    val space: Int = 0
) {
    companion object { val NONE = ParaLook() }
}
