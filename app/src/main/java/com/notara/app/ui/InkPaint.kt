package com.notara.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.ui.kit.NotaraColors
import java.util.IdentityHashMap
import kotlin.math.hypot
import kotlin.random.Random

/*
 * v3.0: menggambar goresan. Dipakai halaman catatan, coretan di atas gambar, dan halaman PDF, jadi satu
 * goresan selalu tampak sama di mana pun.
 */

/** Titik-titik goresan jadi garis halus (melengkung lewat titik tengah antar titik). */
internal fun smoothPath(n: Int, x: (Int) -> Float, y: (Int) -> Float): Path = Path().apply {
    moveTo(x(0), y(0))
    if (n == 1) { lineTo(x(0) + 0.1f, y(0)); return@apply }
    for (i in 1 until n) quadraticTo(x(i - 1), y(i - 1), (x(i - 1) + x(i)) / 2, (y(i - 1) + y(i)) / 2)
    lineTo(x(n - 1), y(n - 1))
}

/** Satu ruas bertebal beda di kedua ujungnya, disambung dengan bulatan supaya sambungannya mulus. */
internal fun Path.addTaper(ax: Float, ay: Float, aw: Float, bx: Float, by: Float, bw: Float) {
    val d = hypot(bx - ax, by - ay)
    if (d > 0.01f) {
        val nx = -(by - ay) / d
        val ny = (bx - ax) / d
        moveTo(ax + nx * aw / 2, ay + ny * aw / 2)
        lineTo(bx + nx * bw / 2, by + ny * bw / 2)
        lineTo(bx - nx * bw / 2, by - ny * bw / 2)
        lineTo(ax - nx * aw / 2, ay - ny * aw / 2)
        close()
    }
    addOval(androidx.compose.ui.geometry.Rect(Offset(bx, by), bw / 2))
}

internal fun taperPath(n: Int, x: (Int) -> Float, y: (Int) -> Float, w: (Int) -> Float): Path = Path().apply {
    addOval(androidx.compose.ui.geometry.Rect(Offset(x(0), y(0)), w(0) / 2))
    // Titik tengah dihaluskan dulu supaya garis bertebal ubah tidak bersudut.
    for (i in 1 until n) {
        val steps = 3
        var px = if (i == 1) x(0) else (x(i - 2) + x(i - 1)) / 2
        var py = if (i == 1) y(0) else (y(i - 2) + y(i - 1)) / 2
        var pw = if (i == 1) w(0) else (w(i - 2) + w(i - 1)) / 2
        val ex = (x(i - 1) + x(i)) / 2
        val ey = (y(i - 1) + y(i)) / 2
        val ew = (w(i - 1) + w(i)) / 2
        val sx = px; val sy = py; val sw = pw
        for (k in 1..steps) {
            val t = k.toFloat() / steps
            val u = 1 - t
            val qx = u * u * sx + 2 * u * t * x(i - 1) + t * t * ex
            val qy = u * u * sy + 2 * u * t * y(i - 1) + t * t * ey
            val qw = sw + (ew - sw) * t
            addTaper(px, py, pw, qx, qy, qw)
            px = qx; py = qy; pw = qw
        }
    }
    if (n > 1) addTaper((x(n - 2) + x(n - 1)) / 2, (y(n - 2) + y(n - 1)) / 2, (w(n - 2) + w(n - 1)) / 2, x(n - 1), y(n - 1), w(n - 1))
}

/** Butiran grafit: bercak halus yang berulang, dibuat sekali. */
private val grain: ShaderBrush by lazy {
    val n = 96
    val rnd = Random(5)
    val px = IntArray(n * n) { val a = 105 + rnd.nextInt(150); (a shl 24) or 0xFFFFFF }
    ShaderBrush(ImageShader(Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** Gambar satu goresan yang bentuknya sudah jadi [path]. [variable] = path itu bidang, bukan garis. */
internal fun DrawScope.inkPath(path: Path, tool: InkTool, color: Color, widthPx: Float, opacity: Int, variable: Boolean) {
    val alpha = opacity / 100f * if (tool == InkTool.HIGHLIGHT) 0.38f else 1f
    val style = if (variable) Fill else Stroke(
        widthPx, cap = if (tool == InkTool.HIGHLIGHT) StrokeCap.Butt else StrokeCap.Round, join = StrokeJoin.Round
    )
    if (tool == InkTool.PENCIL) drawPath(path, grain, alpha = alpha * 0.92f, style = style, colorFilter = ColorFilter.tint(color, BlendMode.SrcIn))
    else drawPath(path, color, alpha = alpha, style = style)
}

/** Bentuk goresan yang sudah dirangkai, supaya menggulir tidak merangkai ulang. */
class InkPaths {
    private val made = IdentityHashMap<InkStroke, Path>()
    private var scale = 0f

    /** [k] = px untuk satu satuan goresan. */
    fun get(s: InkStroke, k: Float): Path {
        if (k != scale) { made.clear(); scale = k }
        return made.getOrPut(s) { build(s, k) }
    }

    fun trim(keep: Collection<InkStroke>) { if (made.size > keep.size + 64) made.keys.retainAll(keep.toSet()) }

    companion object {
        fun build(s: InkStroke, k: Float): Path {
            val ws = s.ws
            val x = { i: Int -> s.xs[i] / 10f * k }
            val y = { i: Int -> s.ys[i] / 10f * k }
            return if (ws == null) smoothPath(s.xs.size, x, y) else taperPath(s.xs.size, x, y) { s.width * k * ws[it] / 100f }
        }
    }
}

internal fun DrawScope.inkStroke(s: InkStroke, path: Path, k: Float, c: NotaraColors) =
    inkPath(path, s.tool, toolColor(c, s.tool, s.color), s.width * k, s.opacity, s.ws != null)

/**
 * Tebal pena tinta dan pensil di satu titik, dalam persen. Dengan stylus mengikuti tekanan; dengan jari
 * mengikuti kecepatan (pelan = tebal), dan selalu dihaluskan dari titik sebelumnya.
 */
internal fun inkWidth(tool: InkTool, pressure: Float?, speed: Float, before: Int?): Int {
    val aim = if (pressure != null) 45f + 110f * pressure.coerceIn(0f, 1f)
    else if (tool == InkTool.PENCIL) 112f - 34f * (speed / 1.6f).coerceIn(0f, 1f)
    else 135f - 85f * (speed / 1.5f).coerceIn(0f, 1f)
    return (if (before == null) aim * 0.6f else before + (aim - before) * 0.35f).toInt().coerceIn(20, 200)
}
