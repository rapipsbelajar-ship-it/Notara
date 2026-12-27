package com.notara.app.ui.aurora

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.notara.app.ui.kit.leaf

/** Bahan satu kartu dompet: warna dasarnya, pita cahaya yang memantul, dan tinta yang terbaca di atasnya. */
class CardFinish(
    val name: String, val base: List<Color>, val shine: List<Color>, val ink: Color, val soft: Color,
    /** Cahaya kedua di sudut kanan bawah. */
    val corner: Color
) {
    val light: Boolean get() = ink.red + ink.green + ink.blue < 1.5f
}

private val White = Color(0xFFFFFFFF)
private val SoftWhite = Color(0xE6FFFFFF)

private val Pelangi = CardFinish(
    "pelangi", listOf(Color(0xFF38324A), Color(0xFF4A4260), Color(0xFF5B3F86)),
    listOf(Color(0x005A6A8C), Color(0xB36F86A6), Color(0xD9C9BE8E), Color(0xD9E0A98A), Color(0xB3A57BB8), Color(0x005B4A8C)), White, SoftWhite, Color(0xFF6E2BD8)
)
private val Violet = CardFinish("violet", listOf(Color(0xFF4A08D6), Color(0xFF6A12F5), Color(0xFF5207E0)), listOf(Color(0x00B45CFF), Color(0xB3A64BF7), Color(0xE0C883F5), Color(0xB3A64BF7), Color(0x00B45CFF)), White, SoftWhite, Color(0xFF8A2BFF))
private val Krem = CardFinish(
    "krem", listOf(Color(0xFFE9DDC6), Color(0xFFF6EEDD), Color(0xFFE6D8BE)), listOf(Color(0x00FFFFFF), Color(0xCCFFFBF0), Color(0xFFFFFFFF), Color(0xCCFFFBF0), Color(0x00FFFFFF)),
    Color(0xFF2A2140), Color(0xD92A2140), Color(0xFFF4D9A8)
)
private val Laut = CardFinish("laut", listOf(Color(0xFF0A2AA8), Color(0xFF1547D6), Color(0xFF0B2FB4)), listOf(Color(0x005EA0FF), Color(0x994C8BF0), Color(0xCC7DB0F5), Color(0x994C8BF0), Color(0x005EA0FF)), White, SoftWhite, Color(0xFF1C6BFF))
private val Toska = CardFinish("toska", listOf(Color(0xFF064A57), Color(0xFF0A6B78), Color(0xFF075463)), listOf(Color(0x0047D6C8), Color(0x9938AFA8), Color(0xCC6CC9BD), Color(0x9938AFA8), Color(0x0047D6C8)), White, SoftWhite, Color(0xFF0E8F96))
private val Bara = CardFinish("bara", listOf(Color(0xFF8E2A0C), Color(0xFFB8430F), Color(0xFF93300F)), listOf(Color(0x00FFB26B), Color(0x99DD7A38), Color(0xCCE9A05C), Color(0x99DD7A38), Color(0x00FFB26B)), White, SoftWhite, Color(0xFFC9521A))
private val Mawar = CardFinish("mawar", listOf(Color(0xFF8A0F3C), Color(0xFFB01A55), Color(0xFF8E1144)), listOf(Color(0x00FF9AC0), Color(0x99D85A8C), Color(0xCCE58BAE), Color(0x99D85A8C), Color(0x00FF9AC0)), White, SoftWhite, Color(0xFFC22B7A))
private val Grafit = CardFinish("grafit", listOf(Color(0xFF1E1C29), Color(0xFF2F2C40), Color(0xFF22202F)), listOf(Color(0x00A9A4CC), Color(0x807C7899), Color(0xB39B97B8), Color(0x807C7899), Color(0x00A9A4CC)), White, SoftWhite, Color(0xFF4B4470))
private val Emas = CardFinish("emas", listOf(Color(0xFF6B4A12), Color(0xFF8C651C), Color(0xFF6F4D14)), listOf(Color(0x00FFE2A0), Color(0x99BF9543), Color(0xCCD9B667), Color(0x99BF9543), Color(0x00FFE2A0)), White, SoftWhite, Color(0xFFA67A26))

private val Own = listOf(Grafit, Emas, Toska, Mawar, Laut, Violet)

/** Bahan kartu tiap dompet. Dompet buatan sendiri mendapat bahan tetap dari namanya. */
internal fun finishOf(name: String): CardFinish = when (val key = name.trim().lowercase()) {
    "bank" -> Pelangi
    "tunai" -> Krem
    "ovo" -> Violet
    "gopay" -> Toska
    "dana" -> Laut
    "shopeepay" -> Bara
    "linkaja" -> Mawar
    else -> Own[Math.floorMod(key.hashCode(), Own.size)]
}

/** Semua bahan, untuk tes kontras. */
internal val AllFinishes = listOf(Pelangi, Violet, Krem, Laut, Toska, Bara, Mawar, Grafit, Emas)

/**
 * Muka kartu. [tilt] -1..1 menggeser pita cahayanya (mengikuti miringnya HP), [sweep] 0..1 = kilau yang
 * menyapu sekali dari kiri ke kanan; di luar itu tidak digambar.
 */
internal fun DrawScope.cardFace(f: CardFinish, tilt: Float, sweep: Float) {
    val w = size.width
    val h = size.height
    drawRect(Brush.linearGradient(f.base, Offset(0f, 0f), Offset(w, h)))
    drawRect(Brush.radialGradient(0f to f.corner.copy(alpha = 0.75f), 1f to f.corner.copy(alpha = 0f), center = Offset(w * 0.98f, h * 1.02f), radius = w * 0.55f))
    // Pita cahaya miring; arahnya tegak lurus garis pitanya.
    val mid = w * (0.44f + 0.20f * tilt)
    val half = w * 0.27f
    val lean = h * 0.30f
    val stops = f.shine.mapIndexed { i, c -> i / (f.shine.size - 1f) to c }.toTypedArray()
    band(stops, Offset(mid, h * 0.5f), Offset(half, lean))
    drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.10f), 0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = if (f.light) 0.05f else 0.18f)))
    if (sweep > 0f && sweep < 1f) {
        val x = w * (-0.35f + 1.7f * sweep)
        val b = w * 0.17f
        val a = kotlin.math.sin(sweep * Math.PI).toFloat()
        val glint = arrayOf(
            0f to Color.White.copy(alpha = 0f), 0.38f to Color.White.copy(alpha = 0.28f * a), 0.5f to Color.White.copy(alpha = 0.92f * a), 0.62f to Color.White.copy(alpha = 0.28f * a), 1f to Color.White.copy(alpha = 0f)
        )
        band(glint, Offset(x, h * 0.5f), Offset(b, b * 0.36f))
    }
}

/**
 * Pita gradasi di sekitar [mid], sejauh [reach] ke tiap sisi. Ujung gradasinya dilempar jauh ke luar kartu, karena di sebagian
 * penggambar garis tempat gradasi mulai terlihat sebagai titik-titik terang.
 */
private fun DrawScope.band(stops: Array<Pair<Float, Color>>, mid: Offset, reach: Offset) {
    val inner = stops.map { (t, c) -> 0.5f + (t - 0.5f) / FAR to c }
    drawRect(Brush.linearGradient(0f to stops.first().second, *inner.toTypedArray(), 1f to stops.last().second, start = mid - reach * FAR, end = mid + reach * FAR))
}

private const val FAR = 8f

/** Tepi kartu yang menangkap cahaya, supaya kartu yang bertumpuk tetap terpisah. */
internal fun DrawScope.cardEdge(f: CardFinish, radius: Float) {
    val line = 1.dp.toPx()
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (f.light) 0.85f else 0.42f), Color.White.copy(alpha = if (f.light) 0.25f else 0.08f))),
        Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(radius), style = Stroke(line)
    )
}

/** Lempeng kecil dengan daun Notara timbul di tengahnya. */
internal fun DrawScope.leafPlate(f: CardFinish) {
    val r = CornerRadius(size.height * 0.24f)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFDF6), Color(0xFFE6DDF7), Color(0xFFFFF6E2)), Offset.Zero, Offset(size.width, size.height)), cornerRadius = r)
    drawRoundRect(Color(0x33453A6B), cornerRadius = r, style = Stroke(1.dp.toPx()))
    val ink = if (f.light) Color(0xFF8A7BB0) else Color(0xFF7B6AAE)
    val foot = Offset(size.width * 0.34f, size.height * 0.74f)
    rotate(0f) { leaf(foot, size.height * 0.66f, -38f, ink.copy(alpha = 0.72f), Color(0xFFF7F2FF)) }
}
