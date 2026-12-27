package com.notara.app.ui.aurora

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.notara.app.ui.LocalCovered
import com.notara.app.ui.kit.Glow
import com.notara.app.ui.kit.Nt
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Latar gaya Cahaya: biru ke ungu di atas, bergerak pelan seperti aurora, lalu hampir hitam. Di Android 13 ke
 * atas digambar shader; di bawahnya dari beberapa gradasi bulat yang gerakannya sama.
 */

/** Halaman penuh dengan latar sesuai gayanya. Pengganti `Box(Modifier.background(groupedBackground))`. */
@Composable
inline fun PageBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(Nt.colors.groupedBackground)) {
        PageLight()
        content()
    }
}

/**
 * Cahaya di atas halaman. Digambar di lapisannya sendiri, jadi geraknya tidak ikut menggambar ulang isi halaman.
 * [alpha] dibaca saat menggambar. Tidak menggambar apa pun di gaya Daun.
 */
@Composable
fun PageLight(modifier: Modifier = Modifier, alpha: () -> Float = { 1f }) {
    val glow = Nt.colors.glow ?: return
    val base = Nt.colors.groupedBackground
    val light = LocalLight.current
    val covered = LocalCovered.current
    // Halaman yang tertutup halaman lain berhenti di keadaan terakhirnya.
    val held = remember(covered) { if (covered) Snapshot.withoutReadObservation { light.floatValue } else null }
    if (!covered) DisposableEffect(Unit) { LightUse.readers.update { it + 1 }; onDispose { LightUse.readers.update { it - 1 } } }
    val painter = remember { if (Build.VERSION.SDK_INT >= 33) ShaderAurora() else PlainAurora() }
    val screen = LocalConfiguration.current
    // Di HP miring atau tablet cahayanya mengikuti sisi pendek, supaya tidak memenuhi seluruh layar.
    val unit = min(screen.screenWidthDp, 480).dp
    Box(modifier.fillMaxWidth().height(unit * REACH).graphicsLayer { this.alpha = alpha() }) {
        // Cahayanya halus, jadi digambar seperempat ukuran lalu dibesarkan: enam belas kali lebih ringan, dan selama
        // diam lapisannya dipakai ulang tanpa digambar lagi.
        Spacer(
            Modifier.layout { box, room ->
                val w = (room.maxWidth + SMALL - 1) / SMALL
                val h = (room.maxHeight + SMALL - 1) / SMALL
                val p = box.measure(Constraints.fixed(w, h))
                layout(room.maxWidth, room.maxHeight) { p.place(0, 0) }
            }.graphicsLayer {
                scaleX = SMALL.toFloat(); scaleY = SMALL.toFloat()
                transformOrigin = TransformOrigin(0f, 0f)
                compositingStrategy = CompositingStrategy.Offscreen
            }.drawBehind { if (alpha() > 0f) painter.paint(this, unit.toPx() / SMALL, held ?: light.floatValue, glow, base) }
        )
        Spacer(Modifier.matchParentSize().graphicsLayer().drawBehind { if (alpha() > 0f) specks(unit.toPx(), held ?: light.floatValue) })
    }
}

/** Cahaya digambar sekecil 1/4 lebar dan tingginya. */
private const val SMALL = 4

/** Sejauh mana cahayanya turun, dalam lebar layar. */
private const val REACH = 1.42f

private interface Aurora {
    fun paint(on: DrawScope, unit: Float, t: Float, glow: Glow, base: Color)
}

/** Butir cahaya kecil. Letaknya tetap, terangnya berganti pelan. */
private fun DrawScope.specks(unit: Float, t: Float) {
    for (i in 0 until 26) {
        val x = frac(sin(i * 12.9898f) * 43758.547f) * size.width
        val y = frac(sin(i * 78.233f + 3f) * 12543.31f)
        val glow = 0.5f + 0.5f * sin(t * (0.35f + 0.05f * (i % 7)) + i * 1.7f)
        drawCircle(Color.White, (0.55f + 0.55f * ((i * 7) % 5) / 4f) * density, Offset(x, y * y * unit * 1.05f), alpha = (0.10f + 0.42f * glow) * (1f - y * 0.7f))
    }
}

private fun frac(v: Float) = v - kotlin.math.floor(v)

@RequiresApi(33)
private class ShaderAurora : Aurora {
    private val shader = RuntimeShader(SOURCE)
    private val brush = ShaderBrush(shader)

    private val plain = PlainAurora()

    override fun paint(on: DrawScope, unit: Float, t: Float, glow: Glow, base: Color) = with(on) {
        // Kanvas biasa (misalnya saat layar digambar ke gambar) tidak mengenal shader ini.
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return@with plain.paint(this, unit, t, glow, base)
        shader.setFloatUniform("unit", unit)
        shader.setFloatUniform("t", t)
        shader.setFloatUniform("high", glow.high.red, glow.high.green, glow.high.blue)
        shader.setFloatUniform("low", glow.low.red, glow.low.green, glow.low.blue)
        shader.setFloatUniform("base", base.red, base.green, base.blue)
        drawRect(brush)
    }

    private companion object {
        // Kebisingan halus di akhir mencegah garis-garis pada gradasi gelap.
        const val SOURCE = """
uniform float unit;
uniform float t;
uniform float3 high;
uniform float3 low;
uniform float3 base;
float hash(float2 p) { p = fract(p * float2(123.34, 345.45)); p += dot(p, p + 34.345); return fract(p.x * p.y); }
float noise(float2 p) {
  float2 i = floor(p); float2 f = fract(p); float2 u = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + float2(1, 0)), u.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), u.x), u.y);
}
half4 main(float2 at) {
  float2 p = at / unit;
  float2 w = float2(p.x + 0.14 * sin(p.y * 2.3 + t * 0.23) + 0.05 * sin(p.y * 6.1 - t * 0.31), p.y + 0.07 * sin(p.x * 3.1 - t * 0.19));
  float n = noise(float2(w.x * 2.1 + t * 0.05, w.y * 1.5 - t * 0.04)) * 0.65 + noise(float2(w.x * 4.7 - t * 0.03, w.y * 3.1 + t * 0.06)) * 0.35;
  float fall = 1.0 - smoothstep(0.24, 1.30, w.y + 0.07 * sin(p.x * 4.0 + t * 0.27));
  float k = fall * (0.44 + 0.80 * n) * 0.86;
  float m = clamp(0.10 + 0.55 * smoothstep(0.35, 1.0, p.y + 0.25 * (n - 0.5)) + 0.17 * sin(p.x * 2.6 + t * 0.17 + 1.0), 0.0, 1.0);
  float3 c = base + mix(high, low, m) * k + (hash(at) - 0.5) * 0.010;
  return half4(half3(clamp(c, 0.0, 1.0)), 1.0);
}
"""
    }
}

private class PlainAurora : Aurora {
    override fun paint(on: DrawScope, unit: Float, t: Float, glow: Glow, base: Color) = with(on) {
        fun blob(color: Color, x: Float, y: Float, r: Float, a: Float) {
            val at = Offset(x * size.width, y * unit)
            drawRect(Brush.radialGradient(0f to color.copy(alpha = a), 0.45f to color.copy(alpha = a * 0.55f), 1f to color.copy(alpha = 0f), center = at, radius = r * unit))
        }
        fun sway(speed: Float, shift: Float) = sin((t * speed + shift * 2 * PI).toFloat())
        blob(glow.high, 0.30f + 0.12f * sway(0.23f, 0.1f), 0.10f + 0.05f * sway(0.17f, 0.4f), 0.95f, 0.72f)
        blob(glow.high, 0.92f + 0.10f * sway(0.19f, 0.7f), 0.22f + 0.06f * cos(t * 0.21f), 0.80f, 0.62f)
        blob(glow.low, 0.68f + 0.16f * sway(0.15f, 0.3f), 0.72f + 0.06f * sway(0.27f, 0.9f), 0.62f, 0.30f)
        blob(base, 0.18f + 0.14f * sway(0.16f, 0.55f), 0.66f + 0.07f * sway(0.22f, 0.2f), 0.48f, 0.62f)
        // Bagian bawahnya selalu habis tepat di tepi cahayanya, juga saat yang digambar hanya potongan atasnya (bilah judul).
        val from = unit * 0.55f
        drawRect(Brush.verticalGradient(0f to base.copy(alpha = 0f), 1f to base, startY = from, endY = unit * REACH), topLeft = Offset(0f, from), size = Size(size.width, unit * REACH - from))
    }
}
