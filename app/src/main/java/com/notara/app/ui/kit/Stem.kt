package com.notara.app.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notara.app.ui.loopsOn
import com.notara.app.ui.rememberLoop

/*
 * Tanda pengenal Notara: batang yang tumbuh. Hari yang dijalani, kebiasaan, dan kemajuan
 * digambar sebagai batang; yang selesai menumbuhkan daun. Tidak dipakai sebagai hiasan kosong.
 */

private val LeafOutline = Path().apply {
    // Daun sepanjang 1 dari pangkal (0,0), sedikit tidak simetris seperti daun sungguhan.
    moveTo(0f, 0f)
    cubicTo(0.16f, -0.32f, 0.58f, -0.43f, 1f, -0.2f)
    cubicTo(0.76f, 0.2f, 0.32f, 0.3f, 0f, 0f)
    close()
}
private val LeafVein = Path().apply { moveTo(0.04f, -0.01f); quadraticBezierTo(0.45f, -0.12f, 0.86f, -0.17f) }

/** Satu daun sepanjang [length] dari [at]. [angle] 0 = ke kanan; negatif = ke atas. [vein] null = tanpa tulang daun. */
fun DrawScope.leaf(at: Offset, length: Float, angle: Float, color: Color, vein: Color? = null, mirror: Boolean = false) {
    if (length < 0.5f) return
    withTransform({
        translate(at.x, at.y)
        rotate(angle, Offset.Zero)
        scale(length, if (mirror) -length else length, Offset.Zero)
    }) {
        drawPath(LeafOutline, color)
        if (vein != null) drawPath(LeafVein, vein, style = Stroke(0.035f, cap = StrokeCap.Round))
    }
}

/**
 * Kemajuan sebagai batang: garis yang terisi, dan daun kecil di tiap [steps] yang terlewati.
 * [steps] 0 = garis saja.
 */
@Composable
fun StemProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    color: Color = Nt.colors.accent,
    description: String? = null
) {
    val c = Nt.colors
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), Nt.motion.grow(), label = "stem")
    Canvas(
        modifier.fillMaxWidth().height(if (steps > 0) 30.dp else 6.dp)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
    ) {
        val y = if (steps > 0) size.height * 0.62f else size.height / 2
        val w = 4.dp.toPx()
        val l = w / 2
        val span = size.width - w
        drawLine(c.fill, Offset(l, y), Offset(l + span, y), w, StrokeCap.Round)
        if (f > 0f) drawLine(color, Offset(l, y), Offset(l + span * f, y), w, StrokeCap.Round)
        for (i in 1..steps) {
            val at = i / steps.toFloat()
            // Daun terakhir ditarik sedikit ke dalam supaya tidak terpotong tepi.
            val p = Offset(l + (span * at).coerceAtMost(span - 9.dp.toPx()), y)
            val grown = ((f - at) * steps + 1f).coerceIn(0f, 1f)
            if (f >= at) leaf(p, 15.dp.toPx() * grown.coerceAtLeast(0.6f), if (i % 2 == 0) -128f else -52f, if (i % 2 == 0) c.leafYoung else c.leaf, mirror = i % 2 == 0)
            else drawCircle(c.fill, w * 0.95f, p)
        }
    }
}

/** Tunas kecil untuk layar kosong. Tumbuh sekali saat muncul, lalu diam. */
@Composable
fun Sprout(modifier: Modifier = Modifier, size: Dp = 72.dp) {
    val c = Nt.colors
    val grow = remember { Animatable(0f) }
    val still = !loopsOn()
    LaunchedEffect(Unit) { if (still) grow.snapTo(1f) else grow.animateTo(1f, Nt.motion.grow()) }
    Canvas(modifier.size(size).clearAndSetSemantics { }) {
        val g = grow.value
        val u = this.size.width / 72f
        val base = Offset(36f * u, 62f * u)
        drawLine(c.separator, Offset(10f * u, 62f * u), Offset(62f * u, 62f * u), 1.5f * u, StrokeCap.Round)
        val stem = Path().apply {
            moveTo(base.x, base.y)
            quadraticBezierTo(33f * u, 62f * u - 20f * u * g, 37f * u, 62f * u - 36f * u * g)
        }
        drawPath(stem, c.stem, style = Stroke(2.4f * u, cap = StrokeCap.Round))
        val top = Offset(37f * u, 62f * u - 35f * u * g)
        leaf(Offset(34.6f * u, 62f * u - 16f * u * g), 17f * u * g, 205f, c.leafYoung, c.groupedBackground, mirror = true)
        leaf(top, 25f * u * g, -28f, c.leaf, c.groupedBackground)
        leaf(top, 21f * u * g, -148f, c.leafYoung, c.groupedBackground, mirror = true)
    }
}

/** Sedang memuat: dua daun membuka bergantian. Diam bila animasi HP dimatikan. */
@Composable
fun GrowIndicator(modifier: Modifier = Modifier, size: Dp = 28.dp, color: Color = Nt.colors.accent) {
    val phase by rememberLoop(1400)
    Canvas(modifier.size(size).semantics { contentDescription = "Memuat" }) {
        val u = this.size.width / 28f
        val p = Offset(14f * u, 17f * u)
        drawLine(color, Offset(14f * u, 26f * u), p, 2.2f * u, StrokeCap.Round)
        fun open(shift: Float): Float { val t = (phase + shift) % 1f; return 0.45f + 0.55f * (if (t < 0.5f) t * 2 else 2 - t * 2) }
        leaf(p, 14f * u * open(0f), -40f, color)
        leaf(p, 14f * u * open(0.5f), -140f, color.copy(alpha = 0.6f), mirror = true)
    }
}

/** Daftar tanpa isi: apa yang akan muncul di sini, dan tombol untuk memulainya bila ada. */
@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val c = Nt.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Sprout()
        Spacer(Modifier.height(16.dp))
        Text(title, style = Nt.text.own, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            NtFilledButton(action, compact = true, onClick = onAction)
        }
    }
}

/** Sesuatu gagal dimuat atau disimpan: apa yang terjadi, dan satu jalan keluar. */
@Composable
fun ErrorState(title: String, message: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val c = Nt.colors
    Column(modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 20.dp)) {
        Text(title, fontSize = Nt.size.body, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, color = c.red)
        Text(message, fontSize = Nt.size.callout, color = c.label, modifier = Modifier.padding(top = 4.dp))
        if (action != null) BarTextButton(action, Modifier.padding(top = 4.dp), bold = true, onClick = onAction)
    }
}
