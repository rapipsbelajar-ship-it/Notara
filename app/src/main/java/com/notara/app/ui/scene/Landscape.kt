package com.notara.app.ui.scene

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * v3.1: pemandangan botani di halaman Jurnal, mengikuti suasana hati dan jam.
 *
 * Berkas ini hanya menghitung bentuk dan warna (Kotlin murni, satuannya dp), supaya bisa dites dan dilihat tanpa HP.
 * Yang menggambarnya di layar ada di SceneView.kt. Semua bentuk buatan sendiri: tidak ada gambar atau pustaka luar.
 */

/** Garis tepi sebuah bentuk. [native] menyimpan Path milik layar supaya tidak dirangkai ulang tiap gambar. */
class Outline {
    val ops = ArrayList<Char>()
    val pts = ArrayList<Float>()
    var native: Any? = null

    fun move(x: Float, y: Float) = apply { ops += 'M'; pts += x; pts += y }
    fun line(x: Float, y: Float) = apply { ops += 'L'; pts += x; pts += y }
    fun quad(cx: Float, cy: Float, x: Float, y: Float) = apply { ops += 'Q'; pts += cx; pts += cy; pts += x; pts += y }
    fun cubic(ax: Float, ay: Float, bx: Float, by: Float, x: Float, y: Float) = apply { ops += 'C'; pts += ax; pts += ay; pts += bx; pts += by; pts += x; pts += y }
    fun close() = apply { ops += 'Z' }

    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, turn: Float = 0f) = apply {
        val k = 0.5523f
        val c = cos(turn); val s = sin(turn)
        fun x(px: Float, py: Float) = cx + px * c - py * s
        fun y(px: Float, py: Float) = cy + px * s + py * c
        fun to(ax: Float, ay: Float, bx: Float, by: Float, ex: Float, ey: Float) = cubic(x(ax, ay), y(ax, ay), x(bx, by), y(bx, by), x(ex, ey), y(ex, ey))
        move(x(rx, 0f), y(rx, 0f))
        to(rx, ry * k, rx * k, ry, 0f, ry); to(-rx * k, ry, -rx, ry * k, -rx, 0f); to(-rx, -ry * k, -rx * k, -ry, 0f, -ry); to(rx * k, -ry, rx, -ry * k, rx, 0f)
        close()
    }

    /** Daun atau kelopak: lancip di pangkal, menggembung di [belly], ujungnya [tip] (0 lancip, 1 bulat). */
    fun leaf(x: Float, y: Float, length: Float, width: Float, turn: Float, belly: Float = 0.45f, tip: Float = 0f) = apply {
        val c = cos(turn); val s = sin(turn)
        fun px(a: Float, b: Float) = x + a * c - b * s
        fun py(a: Float, b: Float) = y + a * s + b * c
        val w = width / 2
        move(x, y)
        cubic(px(length * belly * 0.45f, -w * 0.9f), py(length * belly * 0.45f, -w * 0.9f), px(length * (belly + 0.2f), -w * 1.25f), py(length * (belly + 0.2f), -w * 1.25f), px(length, -w * 0.35f * tip), py(length, -w * 0.35f * tip))
        if (tip > 0f) quad(px(length * 1.04f, 0f), py(length * 1.04f, 0f), px(length, w * 0.35f * tip), py(length, w * 0.35f * tip))
        cubic(px(length * (belly + 0.2f), w * 1.25f), py(length * (belly + 0.2f), w * 1.25f), px(length * belly * 0.45f, w * 0.9f), py(length * belly * 0.45f, w * 0.9f), x, y)
        close()
    }

    /** Batang yang meruncing dari ([x0],[y0]) ke ([x1],[y1]), dibengkokkan sejauh [bend] ke samping. */
    fun blade(x0: Float, y0: Float, x1: Float, y1: Float, base: Float, bend: Float, end: Float = 0.15f) = apply {
        val mx = (x0 + x1) / 2 + bend; val my = (y0 + y1) / 2
        move(x0 - base / 2, y0)
        quad(mx - base * 0.35f, my, x1 - end / 2, y1)
        line(x1 + end / 2, y1)
        quad(mx + base * 0.35f, my, x0 + base / 2, y0)
        close()
    }
}

/** Warna sebuah bentuk: rata, menurun dari atas ke bawah, atau cahaya yang memudar dari tengah. */
sealed interface Ink {
    class Flat(val color: Int) : Ink
    class Down(val top: Int, val bottom: Int, val from: Float, val to: Float) : Ink
    class Glow(val x: Float, val y: Float, val r: Float, val color: Int) : Ink
}

/** [stroke] lebih dari 0 = digambar sebagai garis setebal itu. */
class Piece(val outline: Outline, val ink: Ink, val stroke: Float = 0f)

/** Tanaman di depan. Seluruhnya miring pelan dari pangkalnya. */
class Plant(val x: Float, val y: Float, val shapes: List<Piece>, val sway: Float, val phase: Float)

/** Awan atau kabut yang melintas; lebarnya [span] sebelum muncul lagi dari sisi lain. */
class Drift(val shape: Piece, val x: Float, val y: Float, val span: Float, val width: Float, val speed: Float)

/** Titik kecil yang bergerak: hujan, daun, kelopak, kupu-kupu, kunang-kunang. */
class Mote(val kind: Kind, val x: Float, val y: Float, val size: Float, val color: Int, val speed: Float, val phase: Float, val sway: Float) {
    enum class Kind { RAIN, LEAF, PETAL, BUTTERFLY, FIREFLY }
}

/** Seluruh pemandangan, dari belakang ke depan. */
class Landscape(
    val width: Float, val height: Float,
    val sky: List<Piece>, val clouds: List<Drift>, val land: List<Piece>, val mist: List<Drift>, val plants: List<Plant>, val front: List<Piece>, val motes: List<Mote>,
    /** Warna langit di balik sapaan, untuk memilih tinta tulisannya. */
    val behindText: Int
)

/** Bagian hari yang mewarnai langit. */
enum class Hour { DAWN, DAY, DUSK, NIGHT;
    companion object { fun of(hour: Int) = when (hour) { in 5..8 -> DAWN; in 9..15 -> DAY; in 16..18 -> DUSK; else -> NIGHT } }
}

internal fun mix(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun ch(s: Int) = ((a ushr s and 255) + ((b ushr s and 255) - (a ushr s and 255)) * k + 0.5f).toInt().coerceIn(0, 255) shl s
    return ch(24) or ch(16) or ch(8) or ch(0)
}

internal fun fade(color: Int, alpha: Float): Int = (color and 0xFFFFFF) or (((color ushr 24) * alpha.coerceIn(0f, 1f) + 0.5f).toInt() shl 24)

private fun rgb(v: Long) = v.toInt() or (0xFF shl 24)

/** Pengacak kecil yang hasilnya selalu sama untuk bibit yang sama. */
internal class Dice(seed: Int) {
    private var s = seed * 747796405 + 1013904223
    fun next(): Float { s = s * 1664525 + 1013904223; return (s ushr 8 and 0xFFFF) / 65536f }
    fun of(a: Float, b: Float) = a + (b - a) * next()
    fun int(n: Int) = (next() * n).toInt().coerceIn(0, n - 1)
}

/** Warna satu suasana. */
private class Mix(
    val skyTop: Int, val skyLow: Int, val glow: Int, val far: Int, val mid: Int, val near: Int, val tree: Int, val ground: Int, val groundLow: Int, val stem: Int, val haze: Int, val cloud: Int
)

object LandscapeArt {
    /**
     * [mood] 0 (belum dipilih) sampai 5. [paper] = warna kertas aplikasi: tepi atas dan bawah gambar melebur ke sana,
     * jadi pemandangannya terasa dilukis di halaman, bukan ditempel.
     */
    fun build(mood: Int, hour: Hour, width: Float, height: Float, paper: Int, dark: Boolean, seed: Int = 7): Landscape {
        val c = tint(palette(mood), mood, hour, paper, dark)
        val night = hour == Hour.NIGHT
        val horizon = height * 0.60f
        val dice = Dice(seed + mood * 31)
        val sky = ArrayList<Piece>()
        val land = ArrayList<Piece>()
        val front = ArrayList<Piece>()

        fun rect(top: Float, bottom: Float) = Outline().move(0f, top).line(width, top).line(width, bottom).line(0f, bottom).close()

        sky += Piece(rect(0f, height * 0.75f), Ink.Down(c.skyTop, c.skyLow, height * 0.10f, horizon))
        light(sky, c, mood, night, width, height, horizon, dice)
        if (night && mood != 1 && mood != 2) stars(sky, width, horizon, dice, if (dark) 0xFFE9E3CF.toInt() else rgb(0xF6F0DC))

        // Gunung jauh, lalu punggung bukit yang makin dekat makin pekat. Bagian bawah tiap lapis memudar jadi kabut.
        val peak = ridge(width, horizon - height * 0.13f, height * 0.085f, seed + mood, 1.15f, sharp = true)
        land += Piece(under(peak, width, height), Ink.Down(c.far, mix(c.far, c.haze, 0.85f), horizon - height * 0.22f, horizon + height * 0.05f))
        val second = ridge(width, horizon - height * 0.045f, height * 0.05f, seed + 11 + mood, 1.7f)
        land += Piece(under(second, width, height), Ink.Down(mix(c.far, c.mid, 0.55f), mix(c.mid, c.haze, 0.75f), horizon - height * 0.09f, horizon + height * 0.10f))
        if (mood == 1 || mood == 2 || mood == 3) land += Piece(woods(second, width, dice, 5.2f, 0.42f, if (mood == 1) 0.95f else 0.6f), Ink.Down(mix(c.far, c.mid, 0.9f), mix(c.mid, c.haze, 0.6f), horizon - height * 0.12f, horizon + height * 0.05f))

        val third = ridge(width, horizon + height * 0.055f, height * 0.05f, seed + 23 + mood * 3, 1.25f)
        land += Piece(under(third, width, height), Ink.Down(c.mid, mix(c.near, c.haze, 0.45f), horizon - height * 0.01f, horizon + height * 0.22f))
        if (mood != 1) fields(land, third, width, height, c, dice)
        grove(land, third, width, height, c, mood, dice)
        home(land, third, width, height, c, mood, night, dice)

        val fourth = ridge(width, horizon + height * 0.155f, height * 0.045f, seed + 41 + mood * 5, 0.9f)
        land += Piece(under(fourth, width, height), Ink.Down(c.near, mix(c.near, c.ground, 0.7f), horizon + height * 0.08f, horizon + height * 0.30f))
        if (mood == 1 || mood == 2) land += Piece(woods(fourth, width, dice, 9f, 1.05f, 0.62f, skip = 0.36f..0.66f), Ink.Down(c.tree, mix(c.tree, c.near, 0.35f), horizon - height * 0.02f, horizon + height * 0.24f))

        val blades = Outline()
        repeat((width * 0.55f).toInt()) {
            val px = dice.of(0f, width); val low = dice.next()
            val py = at(fourth, width, px) + height * (0.012f + 0.13f * low)
            val tall = 2.2f + 4.2f * low
            blades.blade(px, py, px + dice.of(-1.4f, 1.4f), py - tall, 1f, 0f)
        }
        land += Piece(blades, Ink.Flat(fade(mix(c.near, c.stem, 0.6f), 0.34f)))

        // Tanah di depan, tempat tanaman tumbuh, melebur ke kertas.
        val ground = ridge(width, height * 0.855f, height * 0.022f, seed + 61, 0.8f)
        front += Piece(under(ground, width, height), Ink.Down(c.ground, c.groundLow, height * 0.84f, height * 0.99f))
        val tufts = Outline()
        var x = -4f
        while (x < width + 4f) {
            val y = at(ground, width, x) + 2f
            tufts.blade(x, y, x + dice.of(-3f, 3f), y - dice.of(4f, 11f), 1.5f, dice.of(-1.5f, 1.5f))
            x += dice.of(2.2f, 5f)
        }
        front += Piece(tufts, Ink.Down(mix(c.ground, c.stem, 0.35f), c.ground, height * 0.80f, height * 0.88f))

        return Landscape(
            width, height, sky, clouds(c, mood, night, width, height, dice), land, mist(c, mood, night, width, height, horizon, dice),
            plants(c, mood, night, width, height, ground, dice), front, motes(c, mood, night, width, height, dice), c.skyTop
        )
    }

    // ------------------------------------------------------------ warna

    private fun palette(mood: Int): Mix = when (mood) {
        // Hujan: hijau tua, tetapi cakrawalanya hangat.
        1 -> Mix(rgb(0xAFBDB8), rgb(0xE9D3AC), rgb(0xF3C77F), rgb(0x8FA6A0), rgb(0x5F7F74), rgb(0x3F6055), rgb(0x2E4C43), rgb(0x3D5B49), rgb(0x5A7560), rgb(0x2F4B3C), rgb(0xD9D3BC), rgb(0x9FB0AB))
        // Mendung dan berkabut.
        2 -> Mix(rgb(0xCBD3CD), rgb(0xE6E3D5), rgb(0xF2E8CF), rgb(0xA9B9B0), rgb(0x86A092), rgb(0x64836F), rgb(0x4A6A58), rgb(0x68846A), rgb(0x8DA287), rgb(0x47634C), rgb(0xE5E6DB), rgb(0xE4E6DE))
        // Pagi cerah, padang bunga.
        4 -> Mix(rgb(0xCFE0DC), rgb(0xFBE9C6), rgb(0xFFE2A0), rgb(0xA9C1B4), rgb(0x8FB08F), rgb(0x7C9F6C), rgb(0x5E845A), rgb(0x86A366), rgb(0xB0C08B), rgb(0x55774A), rgb(0xF6EBCF), rgb(0xFBF6E8))
        // Keemasan, bunga mekar.
        5 -> Mix(rgb(0xF1DDB4), rgb(0xFBD79A), rgb(0xFFEBB4), rgb(0xC7B78F), rgb(0xA6AE74), rgb(0x879A58), rgb(0x667F49), rgb(0x8C9E55), rgb(0xBDBE7F), rgb(0x54713F), rgb(0xFBE3B2), rgb(0xFFF4DA))
        // Perbukitan biasa.
        else -> Mix(rgb(0xD5E0DA), rgb(0xEFEAD6), rgb(0xF8EFCF), rgb(0xA6BCB2), rgb(0x89A88F), rgb(0x6E9072), rgb(0x54775B), rgb(0x769468), rgb(0xA2B48C), rgb(0x4C6C4B), rgb(0xECEBDC), rgb(0xF6F4EA))
    }

    private fun tint(p: Mix, mood: Int, hour: Hour, paper: Int, dark: Boolean): Mix {
        fun all(skyTop: Int, skyLow: Int, wash: Int, k: Float, glow: Int = p.glow) = Mix(
            skyTop, skyLow, glow, mix(p.far, wash, k), mix(p.mid, wash, k), mix(p.near, wash, k * 0.9f), mix(p.tree, wash, k * 0.8f), mix(p.ground, wash, k * 0.8f), mix(p.groundLow, wash, k * 0.7f),
            mix(p.stem, wash, k * 0.6f), mix(p.haze, wash, k * 0.7f), mix(p.cloud, wash, k * 0.7f)
        )
        val timed = when (hour) {
            Hour.DAWN -> all(mix(p.skyTop, rgb(0xE9D8CC), 0.45f), mix(p.skyLow, rgb(0xF7CFA6), if (mood == 1 || mood == 2) 0.35f else 0.5f), rgb(0xD9B79A), 0.10f, mix(p.glow, rgb(0xFFD9A0), 0.5f))
            Hour.DAY -> p
            Hour.DUSK -> all(mix(p.skyTop, rgb(0xC9A7A0), 0.42f), mix(p.skyLow, rgb(0xF0AE7C), if (mood == 1 || mood == 2) 0.4f else 0.6f), rgb(0x7A5F5A), 0.20f, mix(p.glow, rgb(0xFFC587), 0.6f))
            Hour.NIGHT -> all(mix(rgb(0x2C3F47), p.skyTop, 0.10f), mix(rgb(0x5B6F6B), p.skyLow, if (mood == 5 || mood == 1) 0.26f else 0.16f), rgb(0x1E2F35), 0.60f, mix(p.glow, rgb(0xF3E3B4), 0.6f))
        }
        if (!dark) return timed
        // Mode gelap: redup supaya tidak menyilaukan, tetapi tetap berwarna.
        val ink = mix(paper, rgb(0x15201D), 0.5f)
        val k = if (hour == Hour.NIGHT) 0.22f else 0.46f
        fun d(v: Int, more: Float = 0f) = mix(v, ink, (k + more).coerceAtMost(0.8f))
        return timed.run { Mix(d(skyTop, 0.10f), d(skyLow), mix(glow, ink, 0.18f), d(far), d(mid), d(near), d(tree), d(ground), d(groundLow), d(stem, -0.05f), d(haze), d(cloud, 0.05f)) }
    }

    // ------------------------------------------------------------ bentuk daratan

    /** Tinggi punggung bukit di tiap titik; [sharp] = berpuncak seperti gunung. */
    private fun ridge(width: Float, base: Float, amp: Float, seed: Int, waves: Float, sharp: Boolean = false): FloatArray {
        val d = Dice(seed * 97 + 5)
        val p = FloatArray(4) { d.of(0f, 6.28f) }
        val n = 64
        return FloatArray(n + 1) { i ->
            val t = i / n.toFloat() * (width / 393f).coerceIn(0.8f, 1.9f) * 2 * PI.toFloat() * waves
            val v = if (!sharp) sin(t * 0.55f + p[0]) * 0.6f + sin(t * 1.15f + p[1]) * 0.3f + sin(t * 2.7f + p[2]) * 0.1f
            else 1f - 1.7f * abs(sin(t * 0.36f + p[0])).let { it * (0.75f + 0.25f * it) } + sin(t * 1.7f + p[1]) * 0.12f + sin(t * 4.3f + p[2]) * 0.05f
            base + v * amp
        }
    }

    private fun at(r: FloatArray, width: Float, x: Float): Float {
        val f = (x / width * (r.size - 1)).coerceIn(0f, r.size - 1.001f)
        val i = f.toInt()
        return r[i] + (r[i + 1] - r[i]) * (f - i)
    }

    /** Bidang dari punggung bukit [r] sampai bawah. */
    private fun under(r: FloatArray, width: Float, height: Float): Outline {
        val step = width / (r.size - 1)
        val o = Outline().move(0f, r[0])
        for (i in 1 until r.size) { val x = i * step; o.quad(x - step, r[i - 1], x - step / 2, (r[i - 1] + r[i]) / 2) }
        return o.line(width, r.last()).line(width, height).line(0f, height).close()
    }

    /** Barisan cemara di punggung bukit, jadi satu bentuk. */
    private fun woods(r: FloatArray, width: Float, d: Dice, step: Float, scale: Float, density: Float, skip: ClosedFloatingPointRange<Float> = 2f..3f): Outline {
        val o = Outline()
        var x = -6f
        while (x < width + 6f) {
            val clump = 0.5f + 0.5f * sin(x * 0.021f + r[0])
            val f = x / width
            if (d.next() < density * (0.45f + 0.75f * clump) && f !in skip) conifer(o, x, at(r, width, x) + 3f, (15f + 17f * d.next() * (0.5f + clump)) * scale, d)
            x += step * d.of(0.6f, 1.35f)
        }
        return o
    }

    private fun conifer(o: Outline, x: Float, y: Float, h: Float, d: Dice) {
        val half = h * d.of(0.16f, 0.21f)
        val tiers = if (h < 12f) 3 else 5
        val lean = d.of(-0.02f, 0.02f) * h
        o.move(x + lean, y - h)
        for (side in listOf(1f, -1f)) {
            val order = if (side > 0) 1..tiers else tiers downTo 1
            if (side < 0) o.line(x - half * 0.16f, y)
            for (i in order) {
                val t = i / tiers.toFloat()
                val ty = y - h * (1f - t * 0.88f)
                val w = half * (0.18f + 0.82f * t) * (0.9f + 0.2f * d.next())
                if (side > 0) { o.quad(x + side * w * 0.45f, ty - h * 0.07f, x + side * w, ty); o.line(x + side * w * 0.52f, ty - h * 0.015f) }
                else { o.line(x + side * w, ty); o.quad(x + side * w * 0.45f, ty - h * 0.07f, x + side * w * 0.42f, ty - h * 0.10f) }
            }
            if (side > 0) o.line(x + half * 0.16f, y)
        }
        o.close()
    }

    /** Pohon rindang: batang bercabang dan tajuk dari gumpalan daun yang makin kecil ke tepi. */
    private fun canopy(crown: Outline, light: Outline, trunk: Outline, x: Float, y: Float, h: Float, d: Dice) {
        val lean = h * d.of(-0.05f, 0.05f)
        trunk.blade(x, y + 1f, x + lean, y - h * 0.62f, h * 0.050f, lean * 0.2f, h * 0.018f)
        for (side in listOf(-1f, 1f)) trunk.blade(x + lean * 0.5f, y - h * d.of(0.30f, 0.38f), x + lean + side * h * d.of(0.12f, 0.19f), y - h * d.of(0.56f, 0.66f), h * 0.026f, side * h * 0.03f, h * 0.010f)
        // Tiga payung daun bertumpuk; tepinya digerigiti daun kecil supaya tidak bulat.
        for ((k, shelf) in listOf(Triple(-0.13f, 0.60f, 0.20f), Triple(0.12f, 0.68f, 0.21f), Triple(0f, 0.80f, 0.22f)).withIndex()) {
            val cx = x + lean + h * (shelf.first + d.of(-0.03f, 0.03f)); val cy = y - h * shelf.second
            val rx = h * shelf.third; val ry = h * 0.085f
            crown.oval(cx, cy, rx * 0.86f, ry)
            val n = 13
            for (i in 0 until n) {
                val a = i / n.toFloat() * 6.283f
                val px = cx + cos(a) * rx * 0.80f; val py = cy + sin(a) * ry * (if (sin(a) > 0) 0.62f else 1.02f)
                crown.oval(px, py, h * d.of(0.030f, 0.056f), h * d.of(0.022f, 0.038f), d.of(-0.6f, 0.6f))
                if (sin(a) < 0.15f && d.next() < 0.75f) light.oval(cx + (px - cx) * 0.78f, py + h * 0.012f, h * d.of(0.020f, 0.036f), h * d.of(0.010f, 0.018f), d.of(-0.4f, 0.2f))
            }
        }
    }

    /** Petak dan galur di lereng, seperti sawah berundak. */
    private fun fields(land: MutableList<Piece>, r: FloatArray, width: Float, height: Float, c: Mix, d: Dice) {
        val lines = Outline()
        for (k in 1..6) {
            val from = width * (0.26f + 0.035f * k + d.of(-0.03f, 0.03f)); val to = width * (0.66f - 0.012f * k + d.of(-0.05f, 0.03f))
            var x = from
            while (x <= to) {
                val t = (x - from) / (to - from)
                val y = at(r, width, x) + height * 0.017f * k * (1f + 0.35f * t) + sin(t * 3.14f) * height * 0.006f
                if (x == from) lines.move(x, y) else lines.line(x, y)
                x += 6f
            }
        }
        land += Piece(lines, Ink.Flat(fade(mix(c.mid, c.tree, 0.55f), 0.26f)), 0.7f)
    }

    private fun grove(land: MutableList<Piece>, r: FloatArray, width: Float, height: Float, c: Mix, mood: Int, d: Dice) {
        if (mood == 1) {
            land += Piece(woods(r, width, d, 6.4f, 0.80f, 1f, skip = 0.60f..0.80f), Ink.Down(mix(c.tree, c.mid, 0.35f), mix(c.near, c.mid, 0.3f), height * 0.50f, height * 0.72f))
            return
        }
        val crown = Outline(); val bright = Outline(); val trunk = Outline()
        val spots = when (mood) { 2 -> listOf(0.10f, 0.17f, 0.87f); 4 -> listOf(0.07f, 0.15f, 0.21f, 0.93f); 5 -> listOf(0.06f, 0.13f, 0.88f, 0.96f); else -> listOf(0.08f, 0.14f, 0.23f, 0.90f, 0.96f) }
        for (f in spots) canopy(crown, bright, trunk, width * (f + d.of(-0.012f, 0.012f)), at(r, width, width * f) + 5f, height * d.of(0.105f, 0.175f), d)
        land += Piece(trunk, Ink.Flat(mix(c.tree, rgb(0x4A3B2C), 0.45f)))
        land += Piece(crown, Ink.Down(mix(c.tree, c.mid, 0.45f), mix(c.tree, c.mid, 0.05f), height * 0.48f, height * 0.68f))
        land += Piece(bright, Ink.Flat(fade(mix(c.mid, c.haze, 0.35f), 0.42f)))
    }

    /** Pondok kecil dengan jendela yang menyala: tujuan pulang di setiap suasana. */
    private fun home(land: MutableList<Piece>, r: FloatArray, width: Float, height: Float, c: Mix, mood: Int, night: Boolean, d: Dice) {
        val x = width * 0.70f
        val s = height * 0.0092f
        val y = at(r, width, x) + s * 2.4f
        val lit = mood == 1 || night || mood == 2
        if (lit) land += Piece(Outline().oval(x, y - s * 2, s * 17, s * 17), Ink.Glow(x, y - s * 2, s * 17, fade(rgb(0xFFC873), if (night || mood == 1) 0.55f else 0.28f)))
        val wall = mix(c.haze, rgb(0xB99B77), 0.55f)
        land += Piece(Outline().move(x - s * 3.6f, y).line(x - s * 3.6f, y - s * 3.1f).line(x + s * 3.6f, y - s * 3.1f).line(x + s * 3.6f, y).close(), Ink.Flat(mix(wall, c.tree, if (night) 0.6f else 0.22f)))
        // Atap limasan.
        land += Piece(
            Outline().move(x - s * 5f, y - s * 2.8f).quad(x - s * 3f, y - s * 3.8f, x - s * 1.9f, y - s * 6f).line(x + s * 1.9f, y - s * 6f).quad(x + s * 3f, y - s * 3.8f, x + s * 5f, y - s * 2.8f).close(),
            Ink.Down(mix(rgb(0x93695A), c.tree, if (night) 0.6f else 0.28f), mix(rgb(0x775446), c.tree, if (night) 0.6f else 0.34f), y - s * 6f, y - s * 2.8f)
        )
        val window = if (lit) rgb(0xFFDA8E) else mix(rgb(0x5C4A3C), c.tree, 0.4f)
        for (dx in listOf(-2.1f, 1.1f)) land += Piece(Outline().move(x + s * dx, y - s * 2.2f).line(x + s * (dx + 1.1f), y - s * 2.2f).line(x + s * (dx + 1.1f), y - s * 0.9f).line(x + s * dx, y - s * 0.9f).close(), Ink.Flat(window))
        // Jalan setapak turun ke depan.
        val o = Outline().move(x - s * 0.4f, y).cubic(x - s * 3f, y + height * 0.05f, x - width * 0.12f, y + height * 0.07f, x - width * 0.10f, y + height * 0.14f)
        o.line(x - width * 0.055f, y + height * 0.14f).cubic(x - width * 0.09f, y + height * 0.07f, x + s, y + height * 0.05f, x + s * 0.8f, y).close()
        land += Piece(o, Ink.Down(fade(mix(c.haze, c.near, 0.35f), 0.75f), fade(mix(c.haze, c.near, 0.45f), 0.15f), y, y + height * 0.14f))
    }

    // ------------------------------------------------------------ langit

    private fun light(sky: MutableList<Piece>, c: Mix, mood: Int, night: Boolean, width: Float, height: Float, horizon: Float, d: Dice) {
        fun glow(x: Float, y: Float, r: Float, color: Int, a: Float) { sky += Piece(Outline().oval(x, y, r, r), Ink.Glow(x, y, r, fade(color, a))) }
        if (night) {
            // Bulan sabit untuk malam yang cerah, terhalang awan saat hujan atau mendung.
            val x = width * 0.80f; val y = height * 0.20f; val r = height * 0.042f
            glow(x, y, r * 6f, rgb(0xF4E7BE), if (mood == 1 || mood == 2) 0.20f else 0.30f)
            if (mood != 1 && mood != 2) {
                val o = Outline().move(x + r * 0.35f, y - r * 0.94f)
                o.cubic(x - r * 0.75f, y - r * 1.1f, x - r * 1.35f, y + r * 0.35f, x - r * 0.45f, y + r * 0.89f)
                o.cubic(x + r * 0.1f, y + r * 1.15f, x + r * 0.75f, y + r * 0.85f, x + r * 0.94f, y + r * 0.35f)
                o.cubic(x - r * 0.05f, y + r * 0.65f, x - r * 0.55f, y - r * 0.25f, x + r * 0.35f, y - r * 0.94f).close()
                sky += Piece(o, Ink.Flat(rgb(0xF6ECCB)))
            }
            if (mood == 1) glow(width * 0.66f, horizon, width * 0.42f, rgb(0xE2A965), 0.42f)
            return
        }
        // Matahari di sepertiga kanan, supaya tidak pernah duduk di belakang tulisan sapaan.
        when (mood) {
            1 -> { glow(width * 0.66f, horizon - height * 0.02f, width * 0.62f, c.glow, 0.85f); glow(width * 0.66f, horizon - height * 0.02f, width * 0.26f, rgb(0xFFE3AE), 0.70f) }
            2 -> glow(width * 0.40f, height * 0.33f, width * 0.46f, c.glow, 0.75f)
            4 -> { val y = horizon - height * 0.17f; glow(width * 0.84f, y, width * 0.62f, c.glow, 0.85f); disc(sky, width * 0.84f, y, height * 0.062f, rgb(0xFFF1CB)) }
            5 -> { val y = horizon - height * 0.21f; glow(width * 0.80f, y, width * 0.84f, c.glow, 0.95f); glow(width * 0.80f, y, width * 0.30f, rgb(0xFFF6DA), 0.85f); disc(sky, width * 0.80f, y, height * 0.080f, rgb(0xFFF6DA)) }
            else -> { val y = height * 0.30f; glow(width * 0.84f, y, width * 0.44f, c.glow, 0.80f); disc(sky, width * 0.84f, y, height * 0.046f, fade(rgb(0xFFF8E2), 0.85f)) }
        }
    }

    private fun disc(sky: MutableList<Piece>, x: Float, y: Float, r: Float, color: Int) { sky += Piece(Outline().oval(x, y, r, r), Ink.Flat(color)) }

    private fun stars(sky: MutableList<Piece>, width: Float, horizon: Float, d: Dice, color: Int) {
        for (tier in 0..1) {
            val o = Outline()
            repeat((width / if (tier == 0) 11f else 34f).toInt()) { val r = if (tier == 0) d.of(0.35f, 0.7f) else d.of(0.8f, 1.15f); o.oval(d.of(0f, width), d.of(4f, horizon * 0.80f), r, r) }
            sky += Piece(o, Ink.Flat(fade(color, if (tier == 0) 0.45f else 0.8f)))
        }
    }

    private fun clouds(c: Mix, mood: Int, night: Boolean, width: Float, height: Float, d: Dice): List<Drift> {
        val count = when (mood) { 1 -> 6; 2 -> 6; 3, 0 -> 4; 4 -> 2; else -> 2 }
        val alpha = when (mood) { 1 -> 0.62f; 2 -> 0.72f; 4 -> 0.80f; 5 -> 0.55f; else -> 0.88f } * if (night) 0.35f else 1f
        return List(count) { i ->
            val w = width * when (mood) { 1, 2 -> d.of(0.48f, 0.85f); else -> d.of(0.20f, 0.36f) } * min(1f, 520f / max(width, 393f))
            val h = w * if (mood == 1 || mood == 2) d.of(0.12f, 0.17f) else d.of(0.13f, 0.18f)
            val span = width + w * 1.4f
            val y = height * when (mood) { 1 -> d.of(0.02f, 0.26f); 2 -> d.of(0.04f, 0.34f); else -> 0.10f + 0.30f * ((i * 0.37f + d.next() * 0.25f) % 1f) }
            Drift(Piece(cloud(w, h, d), Ink.Down(fade(c.cloud, alpha), fade(mix(c.cloud, c.skyLow, 0.6f), alpha * 0.25f), 0f, h)), span * ((i + d.next() * 0.6f) / count), y, span, w, d.of(1.1f, 2.4f))
        }
    }

    /** Awan tipis memanjang: punggung bergelombang tak rata, alasnya hampir datar. */
    private fun cloud(w: Float, h: Float, d: Dice): Outline {
        val o = Outline()
        val cuts = listOf(0f, d.of(0.10f, 0.16f), d.of(0.27f, 0.34f), d.of(0.46f, 0.54f), d.of(0.66f, 0.72f), d.of(0.84f, 0.90f), 1f)
        val peak = d.of(0.34f, 0.62f)
        fun lift(t: Float) = (1f - abs(t - peak) / 0.68f).coerceIn(0.12f, 1f).let { it * it * (3 - 2 * it) }
        o.move(0f, h * 0.94f)
        for (i in 1 until cuts.size) {
            val a = cuts[i - 1]; val b = cuts[i]
            val top = h * (0.92f - 0.86f * lift((a + b) / 2) * d.of(0.86f, 1f))
            val end = if (i == cuts.size - 1) h * 0.94f else h * (0.94f - 0.60f * lift(b))
            o.cubic(w * (a + (b - a) * 0.08f), top + h * 0.05f, w * (a + (b - a) * 0.72f), top - h * 0.02f, w * b, end)
        }
        return o.cubic(w * 0.80f, h * 1.02f, w * 0.20f, h * 1.02f, 0f, h * 0.94f).close()
    }

    private fun mist(c: Mix, mood: Int, night: Boolean, width: Float, height: Float, horizon: Float, d: Dice): List<Drift> {
        val count = when (mood) { 1 -> 3; 2 -> 5; else -> 1 }
        return List(count) { i ->
            val w = width * d.of(0.9f, 1.4f)
            val h = height * d.of(0.07f, 0.11f)
            val a = (when (mood) { 1 -> 0.42f; 2 -> 0.66f; else -> 0.26f }) * if (night) 0.45f else 1f
            val y = horizon + height * (when (mood) { 2 -> -0.09f + 0.065f * i; 1 -> 0.02f + 0.06f * i; else -> 0.05f })
            Drift(Piece(Outline().oval(w / 2, h / 2, w / 2, h / 2), Ink.Glow(w / 2, h / 2, w / 2, fade(c.haze, a))), (width + w) * ((i * 0.41f + d.next() * 0.2f) % 1f), y, width + w, w, d.of(0.9f, 1.9f))
        }
    }

    // ------------------------------------------------------------ tanaman di depan

    private val Petals = mapOf(
        4 to intArrayOf(rgb(0xF6EEDC), rgb(0xE9C46A), rgb(0xD98F7A), rgb(0xB9A7C9)),
        5 to intArrayOf(rgb(0xD9765F), rgb(0xE8A0A0), rgb(0xF2C663), rgb(0xF9EEDD), rgb(0xC98BA5))
    )

    private fun plants(c: Mix, mood: Int, night: Boolean, width: Float, height: Float, ground: FloatArray, d: Dice): List<Plant> {
        val out = ArrayList<Plant>()
        fun petal(i: Int): Int { val all = Petals[mood] ?: return c.haze; return mix(all[i % all.size], c.tree, if (night) 0.38f else 0f) }
        val unit = height / 320f
        fun put(f: Float, tall: Float, make: (MutableList<Piece>, Float) -> Unit) {
            val x = width * f
            val s = ArrayList<Piece>()
            make(s, tall * unit)
            out += Plant(x, at(ground, width, x.coerceIn(0f, width)) + 5f, s, d.of(0.7f, 1.3f), d.of(0f, 6.28f))
        }
        val stem = c.stem
        // Dua kelompok di tepi, tengahnya terbuka supaya pemandangannya kelihatan.
        val edge = (width / 393f).coerceAtLeast(1f)
        fun left(v: Float) = v / edge
        fun right(v: Float) = 1f - (1f - v) / edge
        when (mood) {
            1 -> {
                for ((f, t) in listOf(left(0.02f) to 74f, left(0.09f) to 92f, left(0.17f) to 58f, right(0.93f) to 84f, right(0.995f) to 66f, right(0.86f) to 46f)) put(f, t) { s, h -> fern(s, stem, h, d) }
                for ((f, t) in listOf(left(0.055f) to 60f, right(0.965f) to 98f)) put(f, t) { s, h -> sprig(s, stem, mix(c.near, c.mid, 0.35f), h, d) }
            }
            2 -> {
                for ((f, t) in listOf(left(0.03f) to 88f, left(0.115f) to 66f, right(0.95f) to 96f, right(0.88f) to 58f)) put(f, t) { s, h -> sprig(s, stem, mix(c.near, c.mid, 0.4f), h, d) }
                for ((f, t) in listOf(left(0.075f) to 100f, left(0.16f) to 74f, right(0.915f) to 82f, right(0.99f) to 72f)) put(f, t) { s, h -> seedhead(s, mix(stem, rgb(0x8C8461), 0.5f), h, d) }
            }
            4 -> {
                for ((f, t) in listOf(left(0.03f) to 70f, left(0.12f) to 92f, right(0.90f) to 74f, right(0.98f) to 96f)) put(f, t) { s, h -> umbel(s, stem, petal(0), h, d) }
                for ((i, p) in listOf(left(0.075f) to 62f, left(0.17f) to 50f, left(0.235f) to 38f, 0.44f to 26f, 0.56f to 30f, right(0.82f) to 46f, right(0.94f) to 60f).withIndex()) put(p.first, p.second) { s, h -> bloom(s, stem, petal(i + 1), h, 8.2f * unit, d) }
                for ((f, t) in listOf(left(0.005f) to 84f, left(0.20f) to 62f, right(0.865f) to 60f)) put(f, t) { s, h -> seedhead(s, mix(stem, rgb(0xA89A62), 0.45f), h, d) }
            }
            5 -> {
                for ((f, t) in listOf(left(0.10f) to 98f, right(0.88f) to 80f, right(0.985f) to 104f)) put(f, t) { s, h -> umbel(s, stem, petal(3), h, d) }
                for ((f, t) in listOf(left(0.005f) to 60f, right(0.94f) to 58f)) put(f, t) { s, h -> sprig(s, stem, mix(c.near, c.mid, 0.3f), h, d) }
                for ((i, p) in listOf(left(0.045f) to 80f, left(0.15f) to 66f, left(0.215f) to 48f, left(0.28f) to 34f, 0.42f to 28f, 0.52f to 22f, 0.63f to 32f, right(0.78f) to 44f, right(0.845f) to 60f, right(0.955f) to 82f).withIndex())
                    put(p.first, p.second) { s, h -> bloom(s, stem, petal(i), h, (if (h > 60f * unit) 14f else 10f) * unit, d) }
            }
            else -> {
                for ((f, t) in listOf(left(0.02f) to 78f, left(0.135f) to 56f, right(0.965f) to 86f, right(0.87f) to 50f)) put(f, t) { s, h -> seedhead(s, mix(stem, rgb(0x9A9566), 0.4f), h, d) }
                for ((f, t) in listOf(left(0.075f) to 82f, right(0.915f) to 66f)) put(f, t) { s, h -> sprig(s, stem, mix(c.near, c.mid, 0.35f), h, d) }
                for ((f, t) in listOf(left(0.19f) to 40f, right(0.99f) to 60f)) put(f, t) { s, h -> umbel(s, stem, mix(c.haze, rgb(0xFFFFFF), 0.3f), h, d) }
            }
        }
        // Rumput panjang di sela-selanya.
        for (k in 0 until (22 * edge).toInt()) {
            val side = d.next()
            val f = if (side < 0.44f) left(d.of(-0.01f, 0.26f)) else if (side < 0.88f) right(d.of(0.77f, 1.01f)) else d.of(0.3f, 0.7f)
            put(f, if (side < 0.88f) d.of(24f, 62f) else d.of(10f, 20f)) { s, h ->
                val o = Outline()
                repeat(3) { i -> o.blade(i * 1.6f - 1.6f, 0f, d.of(-0.26f, 0.26f) * h, -h * d.of(0.7f, 1f), 2.1f * unit, d.of(-0.08f, 0.08f) * h) }
                s += Piece(o, Ink.Down(mix(c.stem, c.near, 0.45f), mix(c.stem, c.ground, 0.55f), -h, 0f))
            }
        }
        return out
    }

    /** Titik di batang lengkung setinggi [h] yang condong [lean]. */
    private fun bow(t: Float, h: Float, lean: Float) = lean * t * t to -h * t

    private fun fern(s: MutableList<Piece>, color: Int, h: Float, d: Dice) {
        val fronds = 3
        for (k in 0 until fronds) {
            val o = Outline()
            val len = h * d.of(0.72f, 1f)
            val lean = len * ((k - 1) * 0.62f + d.of(-0.12f, 0.12f))
            val n = 15
            o.blade(0f, 0f, lean, -len, h * 0.022f, -lean * 0.24f)
            for (i in 2..n) {
                val t = i / (n + 0.6f)
                val (x, y) = bow(t, len, lean)
                val size = len * 0.23f * sin(PI.toFloat() * (0.16f + 0.80f * t)).coerceAtLeast(0.12f)
                val dir = kotlin.math.atan2(-len, 2 * lean * t)
                o.leaf(x, y, size, size * 0.34f, dir - 1.08f, 0.35f); o.leaf(x, y, size, size * 0.34f, dir + 1.08f, 0.35f)
            }
            s += Piece(o, Ink.Down(mix(color, rgb(0x7E9C78), 0.32f + 0.10f * k), color, -len, 0f))
        }
    }

    private fun sprig(s: MutableList<Piece>, color: Int, leaf: Int, h: Float, d: Dice) {
        val lean = h * d.of(-0.16f, 0.16f)
        val stalk = Outline().blade(0f, 0f, lean, -h, h * 0.026f, -lean * 0.24f)
        val leaves = Outline(); val veins = Outline()
        val n = 6
        for (i in 1..n) {
            val t = 0.16f + 0.80f * i / n
            val (x, y) = bow(t, h, lean)
            val side = if (i % 2 == 0) 1f else -1f
            val size = h * (0.29f - 0.17f * t)
            val turn = -PI.toFloat() / 2 + side * (1.0f - 0.38f * t) + d.of(-0.12f, 0.12f)
            leaves.leaf(x, y, size, size * 0.42f, turn, 0.42f)
            veins.move(x, y).line(x + cos(turn) * size * 0.86f, y + sin(turn) * size * 0.86f)
        }
        val (tx, ty) = bow(1f, h, lean)
        leaves.leaf(tx, ty, h * 0.15f, h * 0.06f, -PI.toFloat() / 2 + lean / h, 0.42f)
        s += Piece(stalk, Ink.Flat(color)); s += Piece(leaves, Ink.Down(leaf, mix(leaf, color, 0.6f), -h, 0f)); s += Piece(veins, Ink.Flat(fade(mix(leaf, rgb(0xF2EED8), 0.45f), 0.55f)), max(0.5f, h * 0.007f))
    }

    private fun seedhead(s: MutableList<Piece>, color: Int, h: Float, d: Dice) {
        val lean = h * d.of(-0.26f, 0.26f)
        val o = Outline().blade(0f, 0f, lean, -h, h * 0.017f, -lean * 0.24f, h * 0.007f)
        for (i in 0 until 9) {
            val t = 0.60f + 0.40f * i / 8f
            val (x, y) = bow(t, h, lean)
            val dir = kotlin.math.atan2(-h, 2 * lean * t)
            val size = h * (0.078f - 0.035f * (i / 8f))
            o.leaf(x, y, size, size * 0.42f, dir - 0.42f, 0.5f); o.leaf(x, y, size, size * 0.42f, dir + 0.42f, 0.5f)
        }
        s += Piece(o, Ink.Flat(color))
        s += Piece(Outline().blade(0f, 0f, -lean * 0.8f - h * 0.10f, -h * 0.42f, h * 0.028f, h * 0.05f), Ink.Flat(mix(color, rgb(0x5C7A52), 0.45f)))
    }

    private fun umbel(s: MutableList<Piece>, color: Int, flower: Int, h: Float, d: Dice) {
        val lean = h * d.of(-0.10f, 0.10f)
        val stalk = Outline().blade(0f, 0f, lean, -h * 0.86f, h * 0.020f, -lean * 0.24f, h * 0.008f)
        val (x, y) = bow(1f, h * 0.86f, lean)
        val rays = Outline(); val dots = Outline(); val low = Outline()
        val n = 11
        for (i in 0 until n) {
            val a = -PI.toFloat() * (0.12f + 0.76f * i / (n - 1))
            val r = h * (0.150f + 0.020f * sin(a * -1f))
            val ex = x + cos(a) * r * 1.12f; val ey = y + sin(a) * r * 0.74f
            rays.move(x, y).quad(x + (ex - x) * 0.35f, y + (ey - y) * 0.75f, ex, ey)
            repeat(6) { val o = if (it < 4) dots else low; o.oval(ex + d.of(-1f, 1f) * h * 0.022f, ey + d.of(-1f, 1f) * h * 0.016f - if (it < 4) h * 0.004f else -h * 0.006f, h * 0.0115f, h * 0.0095f) }
        }
        s += Piece(stalk, Ink.Flat(color)); s += Piece(rays, Ink.Flat(color), max(0.45f, h * 0.0065f)); s += Piece(low, Ink.Flat(mix(flower, color, 0.35f))); s += Piece(dots, Ink.Flat(flower))
        val leaves = Outline()
        for (side in listOf(-1f, 1f)) { val (lx, ly) = bow(0.34f + 0.1f * side, h * 0.86f, lean); for (k in 0..2) leaves.leaf(lx, ly, h * (0.15f - 0.03f * k), h * 0.022f, -PI.toFloat() / 2 + side * (0.75f + 0.35f * k), 0.4f) }
        s += Piece(leaves, Ink.Flat(color))
    }

    /** Bunga berkelopak lebar, dilihat agak dari samping. */
    private fun bloom(s: MutableList<Piece>, color: Int, petal: Int, h: Float, r: Float, d: Dice) {
        val lean = h * d.of(-0.22f, 0.22f)
        s += Piece(Outline().blade(0f, 0f, lean, -h, max(1.1f, h * 0.020f), -lean * 0.24f, 0.8f), Ink.Flat(color))
        val leaves = Outline()
        for (k in 0..3) { val (x, y) = bow(0.22f + 0.14f * k, h, lean); leaves.leaf(x, y, h * 0.20f, h * 0.030f, -PI.toFloat() / 2 + (if (k % 2 == 0) 1 else -1) * d.of(0.5f, 0.95f), 0.4f) }
        s += Piece(leaves, Ink.Flat(color))
        val (x, y) = bow(1f, h, lean)
        val tilt = d.of(0.52f, 0.80f)
        val spin = d.of(0f, 1f)
        val n = 8
        // Kelopak belakang lebih gelap, depan lebih terang, supaya bentuknya terasa.
        val back = Outline(); val face = Outline(); val lines = Outline()
        for (i in 0 until n) {
            val a = (i + spin) / n * 2 * PI.toFloat()
            val ex = cos(a); val ey = sin(a) * tilt
            val len = r * kotlin.math.sqrt(ex * ex + ey * ey)
            val dir = kotlin.math.atan2(ey, ex)
            (if (ey < 0) back else face).leaf(x, y, len, r * 0.56f * (0.55f + 0.45f * abs(sin(a)).coerceAtLeast(0.35f)), dir, 0.62f, 1f)
            lines.move(x + ex * r * 0.28f, y + ey * r * 0.28f).line(x + ex * r * 0.74f, y + ey * r * 0.74f)
        }
        s += Piece(back, Ink.Down(mix(petal, rgb(0x7A3F3A), 0.10f), mix(petal, rgb(0x7A3F3A), 0.24f), y - r, y)); s += Piece(face, Ink.Down(mix(petal, rgb(0x7A3F3A), 0.08f), mix(petal, rgb(0xFFF8E8), 0.18f), y, y + r))
        s += Piece(lines, Ink.Flat(fade(mix(petal, rgb(0x7A3F3A), 0.45f), 0.32f)), max(0.4f, r * 0.035f))
        s += Piece(Outline().oval(x, y, r * 0.21f, r * 0.21f * (0.3f + 0.7f * tilt)), Ink.Flat(rgb(0xC98A35))); s += Piece(Outline().oval(x - r * 0.03f, y - r * 0.05f, r * 0.13f, r * 0.10f), Ink.Flat(rgb(0xEDBE62)))
    }

    // ------------------------------------------------------------ yang bergerak di udara

    private fun motes(c: Mix, mood: Int, night: Boolean, width: Float, height: Float, d: Dice): List<Mote> {
        val wide = (width / 393f).coerceIn(1f, 1.8f)
        fun many(n: Int, make: (Int) -> Mote) = List((n * wide).toInt(), make)
        return when (mood) {
            1 -> many(44) { Mote(Mote.Kind.RAIN, d.next(), d.next(), d.of(7f, 13f), fade(rgb(0xF4F1E4), if (night) d.of(0.12f, 0.26f) else d.of(0.22f, 0.46f)), d.of(0.36f, 0.52f), d.next(), 0f) }
            2 -> many(6) { Mote(Mote.Kind.LEAF, d.next(), d.next(), d.of(4.5f, 7f), mix(if (it % 2 == 0) rgb(0xB59A5B) else rgb(0x8FA06D), c.near, if (night) 0.45f else 0.12f), d.of(0.030f, 0.050f), d.next(), d.of(0.04f, 0.08f)) }
            5 -> if (night) fireflies(16, d, wide) else many(9) { Mote(Mote.Kind.PETAL, d.next(), d.next(), d.of(3f, 4.8f), Petals.getValue(5)[it % 5], d.of(0.026f, 0.046f), d.next(), d.of(0.03f, 0.07f)) } +
                listOf(Mote(Mote.Kind.BUTTERFLY, 0.34f, 0.60f, 7.6f, rgb(0xE59A4F), 1f, 0f, 0.05f), Mote(Mote.Kind.BUTTERFLY, 0.80f, 0.50f, 6.2f, rgb(0xF7EBD0), 0.8f, 0.4f, 0.04f))
            4 -> if (night) fireflies(9, d, wide) else listOf(Mote(Mote.Kind.BUTTERFLY, 0.30f, 0.66f, 6f, rgb(0xF4E6C2), 0.8f, 0.2f, 0.04f))
            else -> if (night) fireflies(5, d, wide) else emptyList()
        }
    }

    private fun fireflies(n: Int, d: Dice, wide: Float) = List((n * wide).toInt()) { Mote(Mote.Kind.FIREFLY, d.next(), d.of(0.62f, 0.90f), d.of(1.2f, 1.9f), rgb(0xFFE39A), d.of(0.6f, 1.2f), d.next(), d.of(0.015f, 0.04f)) }
}
