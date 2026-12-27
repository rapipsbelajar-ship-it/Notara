package com.notara.app.ui.kit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/*
 * Gradasi dengan tiga warna atau lebih yang ujungnya dilempar ke luar gambarnya. Warnanya di setiap titik sama persis; bedanya,
 * garis tempat gradasi mulai dan berakhir tidak pernah ikut tergambar. Di sebagian penggambar garis itu terlihat sebagai
 * titik-titik terang.
 */

private const val PAD = 1.25f

/** Pengganti [Brush.radialGradient]. */
fun softRadial(vararg stops: Pair<Float, Color>, center: Offset = Offset.Unspecified, radius: Float): Brush =
    Brush.radialGradient(*Array(stops.size + 1) { i -> stops.getOrNull(i)?.let { it.first / PAD to it.second } ?: (1f to stops.last().second) }, center = center, radius = radius * PAD)

/** Pengganti [Brush.linearGradient] dari [start] ke [end]. */
fun softLinear(vararg stops: Pair<Float, Color>, start: Offset, end: Offset): Brush {
    val mid = (start + end) / 2f
    val reach = (end - start) / 2f
    val inner = Array(stops.size) { i -> 0.5f + (stops[i].first - 0.5f) / FAR to stops[i].second }
    return Brush.linearGradient(0f to stops.first().second, *inner, 1f to stops.last().second, start = mid - reach * FAR, end = mid + reach * FAR)
}

private const val FAR = 8f
