package com.notara.app.ui.scene

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max

/**
 * v3.1: wajah suasana hati Notara, sebutir benih dengan dua daun. [mood] boleh di antara dua angka, jadi ekspresinya
 * berubah mulus: daun terkulai lalu terangkat, mulut dan mata mengikuti. Gambar mengisi kotak -1..1 dan berpusat di 0.
 */
object FaceArt {
    private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)

    fun build(mood: Float, body: Int, line: Int, leaf: Int, young: Int): List<Piece> {
        val m = mood.coerceIn(1f, 5f)
        val up = (m - 1f) / 4f
        val out = ArrayList<Piece>(10)
        fun fill(color: Int, o: Outline) { out += Piece(o, Ink.Flat(color)) }
        fun stroke(width: Float, o: Outline) { out += Piece(o, Ink.Flat(line), width) }

        // Benih: melebar ke bawah saat berat, membulat dan sedikit terangkat saat ringan.
        val w = mix(0.80f, 0.755f, up)
        val top = mix(-0.40f, -0.52f, up)
        val low = mix(0.90f, 0.93f, up)
        val belly = mix(0.36f, 0.22f, up)

        // Batang dan daun digambar dulu, jadi pangkalnya masuk ke benih.
        val neck = top - mix(0.06f, 0.16f, up)
        stroke(0.075f, Outline().move(0f, top + 0.1f).quad(0.02f, (top + neck) / 2, 0f, neck))
        val turn = mix(0.62f, -0.80f, up * up * 0.35f + up * 0.65f)
        val length = mix(0.50f, 0.56f, up)
        fun leaves() {
            fill(leaf, Outline().leaf(0f, neck, length, 0.30f, turn, 0.42f))
            fill(young, Outline().leaf(0f, neck, length * 0.92f, 0.28f, PI.toFloat() - turn, 0.42f))
        }
        // Daun yang terkulai menyampir di atas benihnya.
        val draped = up < 0.36f
        if (!draped) leaves()

        fill(body, Outline().move(0f, top)
            .cubic(w * 0.62f, top, w, belly - 0.50f, w, belly)
            .cubic(w, belly + (low - belly) * 0.62f, w * 0.60f, low, 0f, low)
            .cubic(-w * 0.60f, low, -w, belly + (low - belly) * 0.62f, -w, belly)
            .cubic(-w, belly - 0.50f, -w * 0.62f, top, 0f, top).close())
        if (draped) leaves()

        // Mata: titik yang menunduk saat sedih, jadi lengkung tersenyum saat bahagia.
        val eyeY = mix(0.20f, 0.12f, up)
        val eyeX = 0.30f
        val smile = max(0f, m - 4f)
        if (smile < 1f) for (s in SIDES) fill(line, Outline().oval(eyeX * s, eyeY, 0.075f * (1f - smile * 0.4f), 0.090f * (1f - smile)))
        if (smile > 0f) for (s in SIDES) stroke(0.075f, Outline().move(eyeX * s - 0.115f * smile, eyeY + 0.03f).quad(eyeX * s, eyeY - 0.17f * smile, eyeX * s + 0.115f * smile, eyeY + 0.03f))
        // Alis yang terangkat di tengah, hanya untuk hari yang berat.
        val brow = max(0f, 2f - m)
        if (brow > 0f) for (s in SIDES) stroke(0.055f, Outline().move((eyeX - 0.10f) * s, eyeY - 0.20f - 0.03f * brow).quad(eyeX * s, eyeY - 0.205f, (eyeX + 0.10f) * s, eyeY - 0.18f + 0.015f * brow))

        // Lengkung sedihnya kecil: wajah ini menemani, bukan memperagakan tangis.
        val bend = if (m < 3f) (m - 3f) / 2f * 0.62f else (m - 3f) / 2f
        val half = 0.15f + 0.055f * abs(bend) + 0.03f * smile
        val y = mix(0.52f, 0.44f, up)
        stroke(0.08f, Outline().move(-half, y).quad(0f, y + 0.34f * bend, half, y))
        return out
    }

    private val SIDES = floatArrayOf(-1f, 1f)
}
