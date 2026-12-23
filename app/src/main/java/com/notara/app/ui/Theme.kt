package com.notara.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.notara.app.data.ThemeMode
import com.notara.app.ui.kit.LocalNotaraColors
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt

/** Pilihan warna aksen. Urutan 0-6 sama sejak v1.4 karena nomornya tersimpan di pengaturan. */
data class AccentChoice(val name: String, val light: Color, val dark: Color)

val AccentChoices = listOf(
    AccentChoice("Biru", Color(0xFF3A6491), Color(0xFF92B8DC)),
    AccentChoice("Indigo", Color(0xFF555A94), Color(0xFFA9AEDF)),
    AccentChoice("Ungu", Color(0xFF7A5673), Color(0xFFCBA2C4)),
    AccentChoice("Merah muda", Color(0xFFA34C66), Color(0xFFE29BB0)),
    AccentChoice("Oranye", Color(0xFF9E541F), Color(0xFFE3A06C)),
    AccentChoice("Hijau", Color(0xFF47703A), Color(0xFFA3C68A)),
    AccentChoice("Toska", Color(0xFF2E6E6C), Color(0xFF84C2BD)),
    AccentChoice("Hutan", Color(0xFF2C5A41), Color(0xFF9CC2A0))
)

/** Urutan tampil di Pengaturan: warna khas Notara di depan. */
val AccentOrder = listOf(7, 5, 6, 0, 1, 2, 3, 4)

private val Paper = Color(0xFFF3F2EA)
private val Ink = Color(0xFF20261F)
private val Night = Color(0xFF141713)

// Semua pigmen lolos kontras 4,5:1 terhadap kertas dan terhadap tulisan di atasnya.
private fun lightPalette(accent: Color) = NotaraColors(
    dark = false,
    groupedBackground = Paper,
    cell = Color(0xFFFBFAF5),
    elevated = Color(0xFFFDFCF8),
    background = Color(0xFFFBFAF5),
    separator = Color(0xFFDDDCCF),
    label = Ink,
    secondaryLabel = Color(0xFF4D5549),
    tertiaryLabel = Color(0xFF666D60),
    fill = Color(0xFFE8E7DB),
    accent = accent,
    accentWash = accent.copy(alpha = 0.13f).compositeOver(Paper),
    onTint = Color(0xFFF8F6EE),
    red = Color(0xFFA34B35),
    orange = Color(0xFF9E541F),
    yellow = Color(0xFF826610),
    green = Color(0xFF2C5A41),
    teal = Color(0xFF2E6E6C),
    blue = Color(0xFF3A6491),
    indigo = Color(0xFF555A94),
    purple = Color(0xFF7A5673),
    pink = Color(0xFFA34C66),
    gray = Color(0xFF666E62),
    bar = Paper,
    stem = Color(0xFF7D9A79),
    leaf = Color(0xFF5F8566),
    leafYoung = Color(0xFF93AD8B)
)

private fun darkPalette(accent: Color) = NotaraColors(
    dark = true,
    groupedBackground = Night,
    cell = Color(0xFF1C201B),
    elevated = Color(0xFF262B24),
    background = Color(0xFF171A16),
    separator = Color(0xFF30362D),
    label = Color(0xFFECE9DF),
    secondaryLabel = Color(0xFFB6BDB0),
    tertiaryLabel = Color(0xFF959D8F),
    fill = Color(0xFF2A3028),
    accent = accent,
    accentWash = accent.copy(alpha = 0.18f).compositeOver(Night),
    onTint = Night,
    red = Color(0xFFE08E77),
    orange = Color(0xFFE3A06C),
    yellow = Color(0xFFDDBF5E),
    green = Color(0xFF9CC2A0),
    teal = Color(0xFF84C2BD),
    blue = Color(0xFF92B8DC),
    indigo = Color(0xFFA9AEDF),
    purple = Color(0xFFCBA2C4),
    pink = Color(0xFFE29BB0),
    gray = Color(0xFF98A092),
    bar = Night,
    stem = Color(0xFF6E8E6E),
    leaf = Color(0xFF7FA585),
    leafYoung = Color(0xFFA9C4A0)
)

/** Nomor warna aksen yang dipakai, untuk bagian yang membuat paletnya sendiri (kertas catatan). */
val LocalAccentIndex = androidx.compose.runtime.staticCompositionLocalOf { 7 }

fun notaraColors(dark: Boolean, accentIndex: Int): NotaraColors {
    val choice = AccentChoices.getOrElse(accentIndex) { AccentChoices[AccentOrder.first()] }
    return if (dark) darkPalette(choice.dark) else lightPalette(choice.light)
}

/** Warna acara kalender (indeks disimpan di Event.colorIndex). */
val EventColorNames = listOf("Merah", "Oranye", "Kuning", "Hijau", "Biru", "Ungu", "Cokelat")

@Composable
fun eventColor(index: Int): Color {
    val c = Nt.colors
    return when (index.mod(EventColorNames.size)) {
        0 -> c.red
        1 -> c.orange
        2 -> c.yellow
        3 -> c.green
        4 -> c.blue
        5 -> c.purple
        else -> if (c.dark) Color(0xFFC4A98A) else Color(0xFF7D6243)
    }
}

// v3.1: suasana hati. Sapuannya lembut untuk isi, pigmennya untuk garis dan tulisan; tidak ada yang merah.
private val MoodWashLight = listOf(Color(0xFFBCD0DC), Color(0xFFD6C6D3), Color(0xFFD9D6C6), Color(0xFFBFD3B5), Color(0xFFEBD08A))
private val MoodWashDark = listOf(Color(0xFF3E5266), Color(0xFF574A58), Color(0xFF474B43), Color(0xFF41583F), Color(0xFF6B5826))

/** Pigmen suasana hati 1..5; boleh di antara dua angka. */
fun moodInk(c: NotaraColors, mood: Float): Color = between(listOf(c.blue, c.purple, c.gray, c.green, c.yellow), mood)
/** Warna isi yang lembut untuk suasana hati 1..5. */
fun moodWash(c: NotaraColors, mood: Float): Color = between(if (c.dark) MoodWashDark else MoodWashLight, mood)

private fun between(list: List<Color>, mood: Float): Color {
    val at = (mood - 1f).coerceIn(0f, 4f)
    val i = at.toInt().coerceAtMost(3)
    return androidx.compose.ui.graphics.lerp(list[i], list[i + 1], at - i)
}

// Tinggi baris ikut ukuran huruf (em), jadi teks kecil tidak lagi berjarak sebesar teks isi.
private fun sans(size: androidx.compose.ui.unit.TextUnit, weight: FontWeight = FontWeight.Normal, line: Float = 1.4f) =
    TextStyle(fontFamily = Nt.font.sans, fontWeight = weight, fontSize = size, lineHeight = line.em)

val NtTypography = Typography(
    displaySmall = Nt.text.page,
    headlineLarge = Nt.text.page.copy(fontSize = Nt.size.display),
    headlineMedium = Nt.text.own.copy(fontSize = Nt.size.title),
    headlineSmall = Nt.text.own,
    titleLarge = sans(Nt.size.heading, FontWeight.SemiBold, 1.3f),
    titleMedium = sans(Nt.size.body, FontWeight.SemiBold, 1.35f),
    titleSmall = sans(Nt.size.callout, FontWeight.SemiBold, 1.35f),
    bodyLarge = sans(Nt.size.body),
    bodyMedium = sans(Nt.size.callout),
    bodySmall = sans(Nt.size.footnote),
    labelLarge = sans(Nt.size.callout, FontWeight.SemiBold),
    labelMedium = sans(Nt.size.footnote, FontWeight.Medium),
    labelSmall = sans(Nt.size.tiny, FontWeight.Medium, 1.2f)
)

/** True bila tema gelap yang dipakai, sesuai pilihan pengguna. */
@Composable
fun resolveDark(themeMode: ThemeMode): Boolean = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun NotaraTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentIndex: Int = AccentOrder.first(),
    content: @Composable () -> Unit
) {
    val dark = resolveDark(themeMode)
    val palette = remember(dark, accentIndex) { notaraColors(dark, accentIndex) }
    val scheme = remember(palette) {
        val base = if (dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = palette.accent, onPrimary = palette.onTint,
            primaryContainer = palette.accentWash, onPrimaryContainer = palette.label,
            secondary = palette.accent, onSecondary = palette.onTint,
            tertiary = palette.orange,
            background = palette.groupedBackground, onBackground = palette.label,
            surface = palette.cell, onSurface = palette.label,
            surfaceVariant = palette.fill, onSurfaceVariant = palette.secondaryLabel,
            surfaceContainer = palette.cell, surfaceContainerHigh = palette.elevated,
            surfaceContainerLow = palette.cell, surfaceContainerHighest = palette.fill,
            surfaceContainerLowest = palette.groupedBackground,
            outline = palette.separator, outlineVariant = palette.separator,
            error = palette.red, onError = palette.onTint
        )
    }
    CompositionLocalProvider(LocalNotaraColors provides palette, LocalAccentIndex provides accentIndex) {
        MaterialTheme(colorScheme = scheme, typography = NtTypography, content = content)
    }
}
