package com.notara.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.notara.app.data.ThemeMode

/**
 * Tema Notara v1.4 bergaya iOS: latar abu "grouped", sel putih (terang) atau
 * hitam pekat + sel abu gelap (gelap), garis pemisah tipis, satu warna aksen
 * yang bisa dipilih, dan skala huruf mirip iOS (judul besar 34, isi 17).
 *
 * Semua warna dibuat sendiri; tidak ada aset/ikon Apple yang dipakai.
 * Sengaja tanpa blur RenderEffect (pelajaran v1.1: berat di GPU tertentu);
 * bar "transparan" memakai warna semi-transparan saja.
 * v1.7: pengecualian satu-satunya: menu bawah kaca (GlassTabBar) memakai blur
 * di Android 12+, hanya seluas bar, dan bisa dimatikan di Pengaturan.
 */
@Immutable
data class NotaraColors(
    val dark: Boolean,
    /** Latar layar daftar berkelompok. */
    val groupedBackground: Color,
    /** Latar sel/kartu di atas [groupedBackground]. */
    val cell: Color,
    /** Sel yang ditumpuk di atas sel (lembar, menu). */
    val elevated: Color,
    /** Latar polos (layar editor). */
    val background: Color,
    val separator: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    /** Isian abu (kolom cari, segmented control, tombol sekunder). */
    val fill: Color,
    val accent: Color,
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
    /** Latar bar atas/bawah (v2.7: padat, tulisan di belakangnya tidak terlihat). */
    val bar: Color
)

/** Pilihan warna aksen (nama ditampilkan di Pengaturan). */
data class AccentChoice(val name: String, val light: Color, val dark: Color)

val AccentChoices = listOf(
    AccentChoice("Biru", Color(0xFF2A6FD6), Color(0xFF3D86E8)),
    AccentChoice("Indigo", Color(0xFF5457C4), Color(0xFF6C6FDB)),
    AccentChoice("Ungu", Color(0xFF9549BE), Color(0xFFA866D0)),
    AccentChoice("Merah muda", Color(0xFFD33F6B), Color(0xFFE0567F)),
    AccentChoice("Oranye", Color(0xFFD97A1C), Color(0xFFE8943A)),
    AccentChoice("Hijau", Color(0xFF2B9A52), Color(0xFF3FB267)),
    AccentChoice("Toska", Color(0xFF1F9191), Color(0xFF35A9A6))
)

// v2.7: abu-abunya condong hijau daun dan warna fitur memakai pigmen tanaman Notara. Bar
// atas sekarang padat: isi yang digulir di belakang judul tidak lagi tembus.
private fun lightPalette(accent: Color) = NotaraColors(
    dark = false,
    groupedBackground = Color(0xFFEEF3EE),
    cell = Color(0xFFFFFFFF),
    elevated = Color(0xFFFFFFFF),
    background = Color(0xFFFAFCFA),
    separator = Color(0xFFD2DAD3),
    label = Color(0xFF16201A),
    secondaryLabel = Color(0xFF5C6A61),
    tertiaryLabel = Color(0xFF9BA79F),
    fill = Color(0x1F5F7867),
    accent = accent,
    red = Color(0xFFD94335),
    orange = Color(0xFFD97A1C),
    yellow = Color(0xFFD9A514),
    green = Color(0xFF2B9A52),
    teal = Color(0xFF1F9191),
    blue = Color(0xFF2A6FD6),
    indigo = Color(0xFF5457C4),
    purple = Color(0xFF9549BE),
    pink = Color(0xFFD33F6B),
    gray = Color(0xFF7F8A83),
    bar = Color(0xFFF7FAF7)
)

// v1.7: gelap ala referensi: latar hitam kebiruan yang lembut (bukan hitam
// pekat), kartu abu gelap membulat, garis pemisah lebih samar.
private fun darkPalette(accent: Color) = NotaraColors(
    dark = true,
    groupedBackground = Color(0xFF0B100D),
    cell = Color(0xFF151C18),
    elevated = Color(0xFF1F2823),
    background = Color(0xFF0B100D),
    separator = Color(0xFF29332D),
    label = Color(0xFFF3F7F3),
    secondaryLabel = Color(0xFF9FABA3),
    tertiaryLabel = Color(0xFF66726A),
    fill = Color(0x3D6F8577),
    accent = accent,
    red = Color(0xFFEF5B4C),
    orange = Color(0xFFE8943A),
    yellow = Color(0xFFE9C046),
    green = Color(0xFF3FB267),
    teal = Color(0xFF35A9A6),
    blue = Color(0xFF3D86E8),
    indigo = Color(0xFF6C6FDB),
    purple = Color(0xFFA866D0),
    pink = Color(0xFFE0567F),
    gray = Color(0xFF85918A),
    bar = Color(0xFF101612)
)

val LocalNotaraColors = staticCompositionLocalOf { darkPalette(AccentChoices[0].dark) }

/** Akses singkat palet aktif: `Ios.colors.accent`. */
object Ios {
    val colors: NotaraColors
        @Composable get() = LocalNotaraColors.current
}

/** Warna acara kalender (indeks disimpan di Event.colorIndex). */
val EventColorNames = listOf("Merah", "Oranye", "Kuning", "Hijau", "Biru", "Ungu", "Cokelat")

@Composable
fun eventColor(index: Int): Color {
    val c = Ios.colors
    return when (index.mod(EventColorNames.size)) {
        0 -> c.red
        1 -> c.orange
        2 -> c.yellow
        3 -> c.green
        4 -> c.blue
        5 -> c.purple
        else -> Color(0xFFA2845E)
    }
}

// Skala huruf mirip iOS (Large Title 34, Title 28/22/20, Headline 17
// semibold, Body 17, Subheadline 15, Footnote 13, Caption 12).
private val Sans = FontFamily.SansSerif
val IosTypography = Typography(
    displaySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 41.sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 17.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 13.sp)
)

/** True bila tema gelap yang dipakai, sesuai pilihan pengguna. */
@Composable
fun resolveDark(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

/** True bila tema yang sedang aktif adalah tema gelap. */
@Composable
fun isDarkThemeActive(): Boolean = Ios.colors.dark

/**
 * Tema Notara. Mode mengikuti pilihan pengguna (sistem/terang/gelap);
 * bawaan aplikasi tetap gelap seperti v1.3.
 */
@Composable
fun NotaraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentIndex: Int = 0,
    content: @Composable () -> Unit
) {
    val dark = resolveDark(themeMode)
    val choice = AccentChoices[accentIndex.coerceIn(0, AccentChoices.lastIndex)]
    val palette = remember(dark, choice) {
        if (dark) darkPalette(choice.dark) else lightPalette(choice.light)
    }
    val scheme = remember(palette) {
        if (dark) {
            darkColorScheme(
                primary = palette.accent, onPrimary = Color.White,
                secondary = palette.accent, onSecondary = Color.White,
                tertiary = palette.orange,
                background = palette.groupedBackground, onBackground = palette.label,
                surface = palette.cell, onSurface = palette.label,
                surfaceVariant = palette.elevated, onSurfaceVariant = palette.secondaryLabel,
                surfaceContainer = palette.cell, surfaceContainerHigh = palette.elevated,
                surfaceContainerLow = palette.cell, surfaceContainerHighest = palette.elevated,
                surfaceContainerLowest = palette.groupedBackground,
                outline = palette.separator, outlineVariant = palette.separator,
                error = palette.red, onError = Color.White
            )
        } else {
            lightColorScheme(
                primary = palette.accent, onPrimary = Color.White,
                secondary = palette.accent, onSecondary = Color.White,
                tertiary = palette.orange,
                background = palette.groupedBackground, onBackground = palette.label,
                surface = palette.cell, onSurface = palette.label,
                surfaceVariant = Color(0xFFE1E9E2), onSurfaceVariant = palette.secondaryLabel,
                surfaceContainer = palette.cell, surfaceContainerHigh = palette.cell,
                surfaceContainerLow = palette.cell, surfaceContainerHighest = Color(0xFFE1E9E2),
                surfaceContainerLowest = palette.groupedBackground,
                outline = palette.separator, outlineVariant = palette.separator,
                error = palette.red, onError = Color.White
            )
        }
    }
    CompositionLocalProvider(LocalNotaraColors provides palette) {
        MaterialTheme(colorScheme = scheme, typography = IosTypography, content = content)
    }
}
