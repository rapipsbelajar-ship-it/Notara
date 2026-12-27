package com.notara.app.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.notara.app.ui.Glows
import com.notara.app.ui.aurora.AllFinishes
import com.notara.app.ui.auroraColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** v3.3: gaya Cahaya: tulisan tetap terbaca di latar yang paling terang, dan geraknya berhenti di angka yang tepat. */
class LookTest {
    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance() + 0.05f
        val y = b.luminance() + 0.05f
        return maxOf(x, y) / minOf(x, y)
    }

    private fun mix(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k)

    private fun step(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /** Latar paling terang di tiap ketinggian: batas atas rumus shader di ui/aurora/Backdrop.kt. */
    private fun brightest(glow: Int): List<Color> {
        val c = auroraColors(glow)
        val g = c.glow!!
        return (0..142 step 4).flatMap { y100 ->
            val y = y100 / 100f
            val fall = 1f - step(0.24f, 1.30f, y - 0.14f)
            listOf(-1f, 0f, 1f).map { s ->
                val k = fall * (0.44f + 0.80f * 0.9f) * 0.86f
                val over = mix(g.high, g.low, (0.10f + 0.55f * step(0.35f, 1f, y + 0.10f) + 0.17f * s).coerceIn(0f, 1f))
                Color((c.groupedBackground.red + over.red * k).coerceIn(0f, 1f), (c.groupedBackground.green + over.green * k).coerceIn(0f, 1f), (c.groupedBackground.blue + over.blue * k).coerceIn(0f, 1f))
            }
        }
    }

    @Test
    fun tulisanTerbacaDiAtasCahaya() {
        Glows.indices.forEach { i ->
            val c = auroraColors(i)
            brightest(i).forEachIndexed { m, bg ->
                val name = "${Glows[i].name} titik $m"
                assertTrue("$name judul ${contrast(c.label, bg)}", contrast(c.label, bg) >= 5.5f)
                assertTrue("$name keterangan ${contrast(c.secondaryLabel, bg)}", contrast(c.secondaryLabel, bg) >= 4.3f)
            }
            // Di kartu, lembar, dan halaman tulis: semua warna tulisan.
            val glassOver = brightest(i).map { c.glassCell.compositeOver(it) }
            (listOf(c.groupedBackground, c.cell, c.background, c.elevated) + glassOver).forEach { bg ->
                listOf("label" to c.label, "secondary" to c.secondaryLabel, "tertiary" to c.tertiaryLabel, "accent" to c.accent, "red" to c.red, "orange" to c.orange, "yellow" to c.yellow, "green" to c.green, "teal" to c.teal, "blue" to c.blue, "indigo" to c.indigo, "purple" to c.purple, "pink" to c.pink, "gray" to c.gray)
                    .forEach { (n, ink) -> assertTrue("${Glows[i].name} $n di $bg: ${contrast(ink, bg)}", contrast(ink, bg) >= 4.5f) }
            }
            assertTrue("${Glows[i].name} tulisan tombol ${contrast(c.onAccent, c.accentFill)}", contrast(c.onAccent, c.accentFill) >= 4.5f)
        }
    }

    @Test
    fun tulisanTerbacaDiKartuDompet() = AllFinishes.forEach { f ->
        // Pojok paling terang dan paling gelap kartunya, termasuk pita cahayanya.
        val under = f.base + f.base.map { f.corner.copy(alpha = 0.75f).compositeOver(it) } + f.shine.flatMap { s -> f.base.map { s.compositeOver(it) } }
        val worst = under.minOf { contrast(f.ink, it) }
        println("UKUR kartu ${f.name}: kontras terendah $worst")
        assertTrue("${f.name}: dasar ${f.base.minOf { contrast(f.ink, it) }}", f.base.all { contrast(f.ink, it) >= 4.5f })
        assertTrue("${f.name}: di pita cahaya $worst", worst >= 2.2f)
    }

    @Test
    fun angkaBergulirBerhentiTepat() {
        for (value in listOf("0", "7", "2.240.000", "15.093.250", "999")) for (up in listOf(true, false)) for (first in listOf(true, false)) {
            val to = value.filter { it.isDigit() }.map { it - '0' }
            val wheels = RollMath.wheels(listOf(3f, 9.5f, 0f, 1f), to, up, first)
            wheels.forEachIndexed { i, w ->
                val end = w.at(1f)
                assertTrue("$value ke-$i berhenti di $end", abs(end - to[i]) < 0.002f || abs(end - to[i] - 10f) < 0.002f || abs(end - to[i] + 10f) < 0.002f)
                for (p in 0..20) assertTrue(w.at(p / 20f) in 0f..10f)
            }
        }
    }

    @Test
    fun esMenutupSeluruhKartuDanBisaMencair() {
        val f = FrostMath(96, 54)
        val px = IntArray(96 * 54)
        f.paint(px, 0f, 0xFFFFFF); assertTrue("belum beku = tidak ada es", px.all { it ushr 24 == 0 })
        f.paint(px, 1f, 0xFFFFFF); assertTrue("beku = tertutup semua", px.all { it ushr 24 > 80 })
        val half = IntArray(96 * 54).also { f.paint(it, 0.5f, 0xFFFFFF) }.count { it ushr 24 > 0 }
        assertTrue("di tengah jalan sebagian: $half", half in 96 * 54 / 5..96 * 54 * 9 / 10)
        // Mulai dari sudut kiri bawah.
        f.paint(px, 0.12f, 0xFFFFFF); assertTrue(px[53 * 96] ushr 24 > 0); assertEquals(0, px[95] ushr 24)
    }

    @Test
    fun gayaBawaan() {
        assertEquals(listOf("AURORA", "BOTANI"), Look.entries.map { it.name })
        assertEquals("nomornya tersimpan, jadi urutannya tetap", listOf("Ungu", "Biru", "Toska", "Magenta", "Jingga"), Glows.map { it.name })
    }
}
