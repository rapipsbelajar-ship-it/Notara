package com.notara.app.data

/**
 * v2.9: lebar kolom halaman catatan (dp) dan pengecilannya. Halaman yang sudah dicoret selalu ditata
 * selebar saat dicoret, supaya coretan tetap menempel pada kata yang sama walau HP diputar atau
 * catatannya dibuka di layar lain.
 */
data class PageSpec(val width: Int, val zoom: Float) {
    companion object {
        /** Baris yang lebih panjang dari ini melelahkan dibaca (layar mendatar, tablet). */
        const val MAX_TEXT = 640
        /** Di bawah ini tulisannya terlalu kecil; lebih baik ditata ulang. */
        private const val MIN_ZOOM = 0.72f

        /**
         * [inkWidth] = lebar halaman saat dicoret (0 = belum), [screen] = lebar layar sekarang,
         * [upright] = lebar layar saat HP tegak.
         */
        fun of(inkWidth: Int, drawing: Boolean, screen: Int, upright: Int): PageSpec {
            if (inkWidth <= 0 && !drawing) return PageSpec(minOf(screen, MAX_TEXT), 1f)
            val page = if (inkWidth > 0) inkWidth else minOf(upright, screen, MAX_TEXT)
            if (page <= screen) return PageSpec(page, 1f)
            val k = screen.toFloat() / page
            return PageSpec(screen, if (k >= MIN_ZOOM) k else 1f)
        }
    }
}
