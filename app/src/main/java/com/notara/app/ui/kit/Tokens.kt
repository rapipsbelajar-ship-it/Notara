package com.notara.app.ui.kit

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.notara.app.R

/*
 * Sistem desain Notara 2.9, "herbarium": kertas gading, tinta arang, dan pigmen tanaman yang
 * diredam (gaya Daun). v3.3 menambah gaya Cahaya, lihat ui/aurora. Dua suara huruf: Caladea (serif) untuk hal yang milik pengguna (sapaan, judul catatan,
 * jurnal, nama tanaman), Inter untuk alatnya (tombol, daftar, angka). Semua layar mengambil
 * warna, ukuran, jarak, sudut, dan gerak dari sini.
 */

@Immutable
data class NotaraColors(
    val dark: Boolean,
    /** Kertas: latar semua layar. */
    val groupedBackground: Color,
    /** Lembar di atas kertas: kelompok isian, kartu yang memang benda (dompet, catatan). */
    val cell: Color,
    /** Di atas segalanya: menu, dialog, lembar di mode gelap. */
    val elevated: Color,
    /** Halaman tulis di editor. */
    val background: Color,
    val separator: Color,
    val label: Color,
    val secondaryLabel: Color,
    /** Hanya untuk petunjuk kosong, panah, dan yang nonaktif; jangan untuk isi. */
    val tertiaryLabel: Color,
    val fill: Color,
    val accent: Color,
    /** Sapuan tipis warna aksen: latar pilihan aktif. */
    val accentWash: Color,
    /** Tulisan & ikon di atas [accent] dan semua pigmen di bawah. */
    val onTint: Color,
    val red: Color,
    val orange: Color,
    val yellow: Color,
    val green: Color,
    val teal: Color,
    val blue: Color,
    val indigo: Color,
    val purple: Color,
    val pink: Color,
    val gray: Color,
    val bar: Color,
    // Tanaman: batang, daun tua, daun muda.
    val stem: Color,
    val leaf: Color,
    val leafYoung: Color,
    /** v3.3: isi tombol utama dan pilihan aktif. Terpisah dari [accent], yang juga dipakai sebagai tulisan. */
    val accentFill: Color = accent,
    /** Tulisan & ikon di atas [accentFill]. */
    val onAccent: Color = onTint,
    /** Kelompok baris di halaman terbuka; di gaya Cahaya sedikit tembus. */
    val glassCell: Color = cell,
    /** Bagian terpilih di pilihan sejajar. */
    val raised: Color = elevated,
    /** v3.3: null = gaya Daun. */
    val glow: Glow? = null
) {
    /** Gaya Cahaya. */
    val aurora: Boolean get() = glow != null
}

/** Dua cahaya di latar gaya Cahaya: [high] di atas, [low] di pinggir bawahnya. */
@Immutable
data class Glow(val high: Color, val low: Color)

val LocalNotaraColors = staticCompositionLocalOf<NotaraColors> { error("NotaraTheme belum dipasang") }

/** Pintu ke semua token: `Nt.colors.accent`, `Nt.size.body`, `Nt.shape.medium`. */
object Nt {
    val colors: NotaraColors
        @Composable get() = LocalNotaraColors.current

    /** Ukuran huruf. [tiny] hanya untuk label menu bawah dan sumbu grafik. */
    object size {
        val tiny = 11.sp
        val caption = 12.sp
        val footnote = 13.sp
        val small = 14.sp
        val callout = 15.sp
        val body = 16.sp
        val heading = 18.sp
        val title = 22.sp
        val display = 27.sp
        val hero = 32.sp
    }

    object font {
        val sans = FontFamily(
            Font(R.font.inter_regular, FontWeight.Normal),
            Font(R.font.inter_medium, FontWeight.Medium),
            Font(R.font.inter_semibold, FontWeight.SemiBold),
            Font(R.font.inter_semibold, FontWeight.Bold)
        )
        val serif = FontFamily(
            Font(R.font.caladea_regular, FontWeight.Normal),
            Font(R.font.caladea_bold, FontWeight.Bold)
        )
        /** v3.3: Archivo yang dilebarkan, untuk judul halaman dan angka besar di gaya Cahaya. */
        val wide = FontFamily(
            Font(R.font.archivo_wide_medium, FontWeight.Medium),
            Font(R.font.archivo_wide_bold, FontWeight.Bold)
        )
    }

    /**
     * Gaya sampai 3.2. Halaman yang bisa dicoret (catatan dan curhatan) selalu memakai ini, apa pun gayanya:
     * coretan menempel di tempatnya, jadi tinggi tulisan di sana tidak boleh berubah.
     */
    object classic {
        val page = TextStyle(fontFamily = font.serif, fontSize = size.hero, lineHeight = 1.16.em, letterSpacing = (-0.005).em)
        val own = TextStyle(fontFamily = font.serif, fontWeight = FontWeight.Bold, fontSize = size.heading, lineHeight = 1.25.em)
        val amount = TextStyle(fontFamily = font.sans, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum", letterSpacing = (-0.02).em)
    }

    /** Gaya Cahaya. */
    object light {
        val page = TextStyle(fontFamily = font.wide, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 1.2.em, letterSpacing = (-0.015).em)
        val own = TextStyle(fontFamily = font.sans, fontWeight = FontWeight.SemiBold, fontSize = size.heading, lineHeight = 1.3.em, letterSpacing = (-0.01).em)
        val amount = TextStyle(fontFamily = font.wide, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum", letterSpacing = (-0.03).em)
    }

    object text {
        /** Judul halaman dan sapaan. */
        val page: TextStyle @Composable get() = if (colors.aurora) light.page else classic.page
        /** Judul milik pengguna di dalam daftar (catatan, jurnal, tanaman). */
        val own: TextStyle @Composable get() = if (colors.aurora) light.own else classic.own
        /** Nominal dan angka besar: lebar tiap angka sama, jadi tidak bergeser saat berubah. */
        val amount: TextStyle @Composable get() = if (colors.aurora) light.amount else classic.amount
        val number = TextStyle(fontFamily = font.sans, fontFeatureSettings = "tnum")
    }

    object space {
        /** Tepi kiri-kanan isi layar. */
        val page = 20.dp
        /** Tepi lembar isian ([NtSection]). */
        val sheet = 14.dp
        val s = 8.dp
        val m = 14.dp
        val l = 24.dp
        /** Jarak antarbagian di halaman terbuka. */
        val section = 30.dp
    }

    object shape {
        val small = RoundedCornerShape(10.dp)
        val medium = RoundedCornerShape(14.dp)
        val large = RoundedCornerShape(18.dp)
        val sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        /** Daun: hanya untuk tombol + dan tanda merek, bukan hiasan. */
        val leaf = RoundedCornerShape(topStartPercent = 50, topEndPercent = 20, bottomEndPercent = 50, bottomStartPercent = 20)
    }

    object motion {
        /** Keluar cepat, mendarat pelan. */
        val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        fun <T> quick() = tween<T>(140, easing = ease)
        fun <T> move() = tween<T>(240, easing = ease)
        fun <T> settle() = spring<T>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
        /** Untuk hal yang memang tumbuh (daun, batang), bukan untuk navigasi. */
        fun <T> grow() = spring<T>(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow)
    }
}
