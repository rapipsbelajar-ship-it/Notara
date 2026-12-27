package com.notara.app.ui.aurora

import com.notara.app.ui.kit.softRadial
import android.os.Build
import android.os.Process
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.ui.kit.Nt
import kotlin.math.hypot

/*
 * Pembuka gaya Cahaya. Cincin cahaya tergambar, daun Notara mekar di dalamnya, namanya muncul, lalu cincinnya
 * melebar dan membuka halaman di baliknya. Halamannya disusun selama itu juga, jadi waktu yang dipakai adalah waktu
 * yang memang dibutuhkan untuk membaca data. Sentuhan di mana pun langsung membukanya.
 */
object Opening {
    /** Dinyalakan MainActivity saat Notara dibuka dari ikonnya dan layarnya benar-benar baru. */
    var wanted by mutableStateOf(false)
    /** Isi di baliknya sudah lengkap (atau memang tidak ada yang ditunggu, seperti layar kunci). */
    var ready by mutableStateOf(false)
    /** Kapan cincin mulai digambar oleh layar pembuka sistem (uptime); 0 = belum, cincinnya digambar di sini. */
    var ringStart by mutableLongStateOf(0L)
    private var lastPlayed = 0L

    /** Dibuka lagi tidak lama setelah ditutup: langsung ke isinya. */
    fun ask() {
        val now = SystemClock.uptimeMillis()
        wanted = lastPlayed == 0L || now - lastPlayed > AGAIN_MS
        ready = false
        // Di Android 12+ cincinnya sudah digambar sistem sejak ikonnya ditekan. Waktu pastinya baru dikabarkan sesudah gambar
        // pertama Notara, jadi sampai saat itu dipakai perkiraan: cincinnya tidak sempat hilang di antara keduanya.
        ringStart = if (Build.VERSION.SDK_INT < 31) 0L else (Process.getStartUptimeMillis() + SPLASH_MS).let { if (now - it in 0..COLD_MS) it else now }
    }
    internal fun done() { lastPlayed = SystemClock.uptimeMillis(); wanted = false }

    private const val AGAIN_MS = 5 * 60_000L
    /** Kira-kira jarak dari proses dimulai sampai cincin sistem bergerak. */
    private const val SPLASH_MS = 120L
    /** Proses yang lebih tua dari ini sudah berjalan sebelum ikonnya ditekan. */
    private const val COLD_MS = 6_000L
}

/** Sama dengan @color/notara_night. */
private val Night = Color(0xFF050409)
private val Glow = Color(0xFF7A3BFF)
private val Core = Color(0xFFF3ECFF)

/** Cincin dan daunnya selesai. */
private const val DRAWN_MS = 560
/** Paling cepat dibuka setelah selama ini, supaya cincinnya tidak terpotong. */
private const val LEAST_MS = 660
/** Paling lama ditahan, walau datanya belum terbaca. */
private const val MOST_MS = 2_200
private const val OPEN_MS = 560
/** Perkiraan jarak dari menggambar sampai terlihat, untuk gambar pertama. */
private const val AHEAD_MS = 160L
private val Widen = CubicBezierEasing(0.55f, 0f, 0.25f, 1f)

private val LeafDeep = PathParser().parsePathString("M40.00,38.00 C42.73,55.95 57.39,69.11 68.00,70.00 C59.96,58.39 50.44,47.51 40.00,38.00 Z").toPath()
private val LeafLight = PathParser().parsePathString("M40.00,38.00 C50.65,37.72 64.95,50.07 68.00,70.00 C59.96,58.39 50.44,47.51 40.00,38.00 Z").toPath()

@Composable
fun OpeningCurtain() {
    val ready by rememberUpdatedState(Opening.ready)
    var clock by remember { mutableLongStateOf(0L) }
    // Saat yang digambar. Cincinnya tidak pernah mundur: gambar pertama baru sampai di layar beberapa saat sesudah disusun, dan
    // selama itu cincin sistem jalan terus. Jadi mulainya sedikit lebih maju, lalu melambat sampai pas lagi.
    val seen = remember { LongArray(2) }
    val shown = {
        var c = clock
        if (Opening.ringStart > 0L) {
            val now = SystemClock.uptimeMillis()
            if (seen[1] == 0L) seen[1] = now
            if (c == 0L) c = now - Opening.ringStart
            c += (AHEAD_MS - (now - seen[1]) / 2).coerceAtLeast(0L)
        }
        seen[0] = maxOf(seen[0], c)
        seen[0]
    }
    var skipped by remember { mutableStateOf(false) }
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val first = SystemClock.uptimeMillis()
        withFrameMillis { }
        while (true) {
            val began = if (Opening.ringStart > 0L) Opening.ringStart else first
            clock = SystemClock.uptimeMillis() - began
            if (skipped || clock >= LEAST_MS && ready || clock >= MOST_MS) break
            withFrameMillis { }
        }
        // Dua gambar lagi, supaya isi yang baru datang sudah tersusun sebelum terlihat.
        if (!skipped) repeat(2) { withFrameMillis { } }
        clock = maxOf(clock, DRAWN_MS.toLong())
        open.animateTo(1f, tween(if (skipped) OPEN_MS / 2 else OPEN_MS, easing = Widen))
        Opening.done()
    }
    val measurer = rememberTextMeasurer()
    val name = remember(measurer) { measurer.measure("Notara", Nt.light.page.copy(fontSize = 27.sp)) }
    // Namanya di lapisan sendiri karena munculnya dari kabur.
    val opening by remember { derivedStateOf { open.value > 0f } }
    Spacer(
        // Begitu mulai membuka, sentuhan sudah sampai ke halamannya.
        Modifier.fillMaxSize().clearAndSetSemantics { }.then(if (opening) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onPress = { skipped = true }) }).drawBehind {
            val e = open.value
            val reach = hypot(size.width, size.height) / 2
            val r0 = 44.dp.toPx()
            val r = r0 + (reach - r0) * e
            if (e <= 0f) drawRect(Night)
            else drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(center, r)) }, Night)
            // Di dalam lubangnya masih gelap sebentar, jadi isinya menyala dari tengah.
            if (e > 0f && e < 0.45f) drawCircle(Night, r, alpha = (1f - e / 0.45f))
            val now = shown()
            ring(now, r, e)
            mark(now, e)
        }
    )
    Spacer(
        Modifier.fillMaxSize().clearAndSetSemantics { }.graphicsLayer {
            val named = part(shown(), 300, 320)
            alpha = named * (1f - (open.value / 0.22f).coerceIn(0f, 1f))
            val blur = (1f - named) * 14.dp.toPx()
            renderEffect = if (Build.VERSION.SDK_INT >= 31 && blur > 0.5f) androidx.compose.ui.graphics.BlurEffect(blur, blur, androidx.compose.ui.graphics.TileMode.Decal) else null
        }.drawBehind {
            drawText(name, Core, Offset(center.x - name.size.width / 2f, center.y + 44.dp.toPx() + 22.dp.toPx()))
        }
    )
}

/** Bagian 0..1 dari gerak yang mulai di [from] dan lamanya [span] milidetik; lengkungnya sama dengan drawable/splash_ring. */
private fun part(clock: Long, from: Int, span: Int) = FastOutSlowInEasing.transform(((clock - from) / span.toFloat()).coerceIn(0f, 1f))

private fun DrawScope.ring(clock: Long, r: Float, e: Float) {
    val drawn = part(clock, 0, 480)
    if (drawn <= 0f) return
    val fade = 1f - e * e
    val box = Offset(center.x - r, center.y - r)
    val area = Size(r * 2, r * 2)
    val sweep = 360f * drawn
    withTransform({
        rotate(-20f * (1f - drawn), center)
        scale(1f, 0.4f + 0.6f * drawn, center)
    }) {
        fun arc(color: Color, width: Float, alpha: Float) = drawArc(color, -90f, sweep, false, box, area, alpha * fade, Stroke(width.dp.toPx() * (1f + e * 1.4f), cap = StrokeCap.Round))
        arc(Glow, 24f, 0.094f)
        arc(Glow, 14f, 0.18f)
        arc(Color(0xFF9A66FF), 7f, 0.44f)
        arc(Core, 3.2f, 1f)
    }
    // Cincin kedua menyusul sedikit di dalam, seperti riak.
    if (e > 0.02f) drawCircle(Core, r * (0.90f + 0.06f * e), alpha = 0.30f * fade, style = Stroke(1.4.dp.toPx()))
    // Titik terang di kepala garis selama masih digambar.
    if (drawn < 1f) {
        val a = Math.toRadians(sweep - 90.0)
        val head = Offset(center.x + r * kotlin.math.cos(a).toFloat(), center.y + r * kotlin.math.sin(a).toFloat() * (0.4f + 0.6f * drawn))
        val g = 30.dp.toPx()
        drawCircle(softRadial(0f to Core.copy(alpha = 0.95f), 0.25f to Glow.copy(alpha = 0.55f), 1f to Glow.copy(alpha = 0f), center = head, radius = g), g, head, alpha = 1f - drawn * 0.5f)
    }
}

private fun DrawScope.mark(clock: Long, e: Float) {
    val stems = part(clock, 180, 200)
    val leaf = part(clock, 260, 300)
    val fade = (1f - e / 0.2f).coerceIn(0f, 1f)
    if (stems <= 0f || fade <= 0f) return
    val s = 1.05f * density
    withTransform({
        translate(center.x - 54f * s, center.y - 54f * s)
        scale(s, s, Offset.Zero)
    }) {
        for (x in floatArrayOf(40f, 68f)) drawLine(Core, Offset(x, 71f), Offset(x, 37f), 6f, StrokeCap.Round, alpha = stems * fade)
        withTransform({ scale(leaf, leaf, Offset(40f, 38f)) }) {
            drawPath(LeafDeep, Color(0xFF8A5CFF), alpha = fade)
            drawPath(LeafLight, Color(0xFFCDB8FF), alpha = fade)
        }
    }
}
