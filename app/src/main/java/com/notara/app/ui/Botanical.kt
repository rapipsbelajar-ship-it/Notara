package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/*
 * v2.7: ciri khas Notara, diturunkan dari gambar tanaman Jaga diri (PlantArt.kt):
 * bentuk daun untuk ikon, bukit & tanaman di judul tiap bagian, dan batang bertunas
 * sebagai garis kemajuan. Semuanya digambar sendiri dan diam (tidak memakan baterai).
 */

/** Bentuk daun: dua sudut bulat, dua sudut runcing (pangkal kiri bawah, ujung kanan atas). */
val LeafShape = RoundedCornerShape(topStartPercent = 50, topEndPercent = 16, bottomEndPercent = 50, bottomStartPercent = 16)

/** Tanaman tiap bagian (nomor jenis di PlantMath.SpeciesNames). */
object SectionPlant {
    const val SELF = 0
    const val SETTINGS = 1
    const val FINANCE = 2
    const val SCHEDULE = 3
    const val NOTES = 4
    const val TODAY = 5
}

/** Tanaman bagian yang sedang dibuka (dipakai layar kosong). */
val LocalSectionPlant = compositionLocalOf { SectionPlant.SELF }

/** Bukit landai di belakang judul besar, memudar ke latar layar di bawahnya. */
fun Modifier.headerHills(): Modifier = composed {
    val c = Nt.colors
    val far = c.green.copy(alpha = if (c.dark) 0.10f else 0.12f)
    val near = c.green.copy(alpha = if (c.dark) 0.14f else 0.17f)
    drawBehind {
        val w = size.width
        val h = size.height
        val end = h + 72.dp.toPx()
        fun hill(color: Color, build: Path.() -> Unit) = drawPath(
            Path().apply { build(); lineTo(w, end); lineTo(0f, end); close() },
            Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), h - 26.dp.toPx(), end)
        )
        hill(far) {
            moveTo(0f, h + 2.dp.toPx())
            cubicTo(w * 0.28f, h - 6.dp.toPx(), w * 0.5f, h - 34.dp.toPx(), w * 0.74f, h - 26.dp.toPx())
            cubicTo(w * 0.88f, h - 21.dp.toPx(), w * 0.95f, h - 12.dp.toPx(), w, h - 16.dp.toPx())
        }
        hill(near) {
            moveTo(0f, h + 20.dp.toPx())
            cubicTo(w * 0.35f, h + 14.dp.toPx(), w * 0.62f, h - 12.dp.toPx(), w * 0.86f, h - 9.dp.toPx())
            cubicTo(w * 0.93f, h - 8.dp.toPx(), w * 0.97f, h - 4.dp.toPx(), w, h)
        }
    }
}

/** Daun kecil sepanjang [length] dari [at], miring [angle] derajat. */
internal fun DrawScope.sprigLeaf(at: Offset, length: Float, angle: Float, color: Color) {
    if (length <= 0.5f) return
    val path = PlantShapes.path("sprig") {
        moveTo(0f, 0f)
        cubicTo(0.2f, -0.42f, 0.75f, -0.4f, 1f, 0f)
        cubicTo(0.75f, 0.4f, 0.2f, 0.42f, 0f, 0f)
        close()
    }
    withTransform({
        translate(at.x, at.y)
        rotate(angle, Offset.Zero)
        scale(length, length, Offset.Zero)
    }) { drawPath(path, color) }
}

/**
 * Satu garis tumbuh untuk Tanamanku: batang dari biji sampai masuk kebun. Tiap tahap yang
 * dilewati menumbuhkan daun, ujung batang berhenti tepat di poin sekarang.
 */
@Composable
fun GrowthStem(stage: Int, progress: Float, stages: Int, description: String, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val pulse by rememberPulse(1600)
    val reach by animateFloatAsState(
        (stage + progress.coerceIn(0f, 1f)).coerceIn(0f, stages.toFloat()),
        spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessVeryLow),
        label = "stem"
    )
    val green = c.green
    val track = if (c.dark) Color(0xFF354039) else Color(0xFFD3DDD4)
    Canvas(modifier.fillMaxWidth().height(44.dp).semantics { contentDescription = description }) {
        val u = 1.dp.toPx()
        val y = size.height * 0.56f
        val left = 7 * u
        val step = (size.width - left - 9 * u) / stages
        fun x(at: Float) = left + step * at
        drawLine(track, Offset(x(0f), y), Offset(x(stages.toFloat()), y), 4 * u, StrokeCap.Round)
        for (i in 1..stages) if (i > reach) drawCircle(track, 4.5f * u, Offset(x(i.toFloat()), y))
        drawLine(green, Offset(x(0f), y), Offset(x(reach), y), 4 * u, StrokeCap.Round)
        for (i in 1..stages) if (i <= reach) {
            val up = i % 2 == 1
            val grown = ((reach - i) * 4f).coerceIn(0.55f, 1f)
            val p = Offset(x(i.toFloat()), y)
            sprigLeaf(p, 17 * u * grown, if (up) -52f else 52f, green)
            sprigLeaf(p, 11 * u * grown, if (up) 140f else -140f, lerp(green, Color.White, if (c.dark) 0.25f else 0.35f))
        }
        // Biji di pangkal, kuncup di ujung.
        drawCircle(Color(0xFF9A6B45), 5 * u, Offset(x(0f), y))
        val tip = Offset(x(reach), y)
        drawCircle(green.copy(alpha = 0.28f * (1f - pulse)), (8 + 5 * pulse) * u, tip)
        drawCircle(green, 7 * u, tip)
        drawCircle(Color.White, 2.6f * u, tip)
    }
}
