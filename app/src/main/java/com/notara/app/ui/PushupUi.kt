package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.notara.app.CrashReporter
import com.notara.app.data.PoseFrame
import com.notara.app.data.PoseRepCounter
import com.notara.app.data.ProximityRepCounter
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.rememberHaptics
import java.util.concurrent.Executors

/**
 * v2.1: hitung push up sampai [target]. [requestCamera] meminta izin kamera lalu
 * memanggil balik hasilnya. [onDone] dipanggil sekali saat target tercapai.
 *
 * v2.2.1: tampilan baru. Mode kamera: kamera penuh dengan kerangka badan yang terbaca,
 * cincin hitungan, pengukur kedalaman, label TURUN/NAIK, dan pilihan ketelitian.
 */
@Composable
fun PushupPanel(
    target: Int,
    requestCamera: ((Boolean) -> Unit) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val hasProximity = remember { (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null }
    // v2.3: kamera = fitur tambahan. Saat mati, hitung lewat sensor jarak saja
    // (kecuali HP tanpa sensor jarak: kamera tetap dipakai agar kunci tetap bisa dibuka).
    val cameraFeature = remember { com.notara.app.features.Extras.pushupCamera(context) || !hasProximity }
    var mode by remember {
        mutableStateOf(
            when {
                !hasProximity -> GuardPrefs.MODE_CAMERA
                !cameraFeature -> GuardPrefs.MODE_PROXIMITY
                else -> GuardPrefs.pushupMode(context)
            }
        )
    }
    var sensitivity by remember { mutableIntStateOf(GuardPrefs.pushupSensitivity(context)) }
    var count by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    var cameraAllowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var cameraAsked by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf("") }
    val latestDone by rememberUpdatedState(onDone)
    val overlay = remember { PoseOverlayState() }

    val onRep: () -> Unit = {
        if (!done) {
            count++
            haptics.tick()
            if (count >= target) {
                done = true
                haptics.success()
                latestDone()
            }
        }
    }

    LaunchedEffect(mode) {
        if (mode == GuardPrefs.MODE_CAMERA && !cameraAllowed && !cameraAsked) {
            cameraAsked = true
            requestCamera { granted -> cameraAllowed = granted }
        }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (hasProximity && cameraFeature) {
            NtSegmented(
                options = listOf("Kamera", "Sensor jarak"),
                selected = if (mode == GuardPrefs.MODE_CAMERA) 0 else 1,
                onSelect = { i ->
                    mode = if (i == 0) GuardPrefs.MODE_CAMERA else GuardPrefs.MODE_PROXIMITY
                    GuardPrefs.setPushupMode(context, mode)
                },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }

        val cameraLive = mode == GuardPrefs.MODE_CAMERA && cameraAllowed && cameraError == null
        if (cameraLive) {
            Box(
                Modifier
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(Nt.shape.large)
                    .background(Color.Black)
                    .border(1.dp, Color.White.copy(alpha = 0.12f), Nt.shape.large)
            ) {
                PoseCamera(
                    sensitivity = PoseRepCounter.Sensitivity.fromIndex(sensitivity),
                    overlay = overlay,
                    onRep = onRep,
                    onHint = { hint = it },
                    onError = { cameraError = it }
                )
                SkeletonOverlay(overlay, accent = c.accent, modifier = Modifier.fillMaxSize())
                // Bayangan atas & bawah agar tulisan terbaca di atas gambar kamera.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                )
                CountRing(
                    count = count,
                    target = target,
                    done = done,
                    accent = c.accent,
                    success = c.green,
                    ringSize = 96.dp,
                    onDark = true,
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp)
                )
                PhaseChip(overlay, done, c.accent, c.green, Modifier.align(Alignment.TopEnd).padding(18.dp))
                DepthMeter(overlay, c.accent, c.green, Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
                Text(
                    if (done) "Beres! Mantap." else hint.ifEmpty { "Taruh HP berdiri di lantai, 1-2 meter di sampingmu. Bahu, siku, dan tangan harus kelihatan." },
                    color = Color.White,
                    fontSize = Nt.size.callout,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .clip(Nt.shape.large)
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text("Ketelitian hitung", fontSize = Nt.size.footnote, color = c.secondaryLabel)
            NtSegmented(
                options = PoseRepCounter.Sensitivity.entries.map { it.label },
                selected = sensitivity,
                onSelect = { i ->
                    sensitivity = i
                    GuardPrefs.setPushupSensitivity(context, i)
                },
                modifier = Modifier.padding(horizontal = 40.dp, vertical = 6.dp)
            )
            Text(
                when (sensitivity) {
                    0 -> "Longgar: turun setengah juga dihitung. Cocok bila HP di depanmu."
                    2 -> "Ketat: dada harus turun dalam dan siku menekuk penuh."
                    else -> "Normal: siku menekuk jelas dan badan ikut turun."
                },
                fontSize = Nt.size.footnote,
                color = c.secondaryLabel,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        } else {
            Spacer(Modifier.height(8.dp))
            CountRing(
                count = count,
                target = target,
                done = done,
                accent = c.accent,
                success = c.green,
                ringSize = 180.dp,
                onDark = c.dark,
                modifier = Modifier
            )
            Spacer(Modifier.height(16.dp))
            if (mode == GuardPrefs.MODE_CAMERA) {
                Text(
                    if (!cameraAllowed) "Izin kamera dibutuhkan untuk menghitung. Gambar kamera hanya dibaca di HP, tidak disimpan."
                    else cameraError.orEmpty(),
                    fontSize = Nt.size.callout,
                    color = if (cameraError != null) c.red else c.secondaryLabel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            } else {
                ProximityCounter(onRep = onRep)
                Text(
                    "Taruh HP telentang di lantai, tepat di bawah dada atau dagu. Tiap turun sampai dekat layar lalu naik lagi dihitung satu.",
                    fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            }
        }
    }
}

/** Cincin progres dengan angka hitungan di tengah. */
@Composable
private fun CountRing(
    count: Int,
    target: Int,
    done: Boolean,
    accent: Color,
    success: Color,
    ringSize: Dp,
    onDark: Boolean,
    modifier: Modifier
) {
    val progress by animateFloatAsState(
        if (target <= 0) 0f else (count.toFloat() / target).coerceIn(0f, 1f),
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow),
        label = "ring"
    )
    val pop by animateFloatAsState(
        if (count % 2 == 0) 1f else 1.1f,
        spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium),
        label = "pop"
    )
    val color by animateColorAsState(if (done) success else accent, tween(300), label = "ringColor")
    val textColor = if (onDark) Color.White else Nt.colors.label
    val track = if (onDark) Color.White.copy(alpha = 0.18f) else Nt.colors.fill
    Box(modifier.size(ringSize), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .then(if (onDark) Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)) else Modifier)
        ) {
            val stroke = size.minDimension * 0.085f
            val inset = stroke / 2f + 2f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(track, -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (progress > 0.001f) {
                drawArc(
                    color, -90f, 360f * progress, false, Offset(inset, inset), arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }) {
            Text(
                "$count",
                fontSize = (ringSize.value * 0.36f).sp,
                fontWeight = FontWeight.Bold,
                color = if (done) success else textColor
            )
            Text(
                "dari $target",
                fontSize = (ringSize.value * 0.1f).coerceAtLeast(11f).sp,
                color = textColor.copy(alpha = 0.7f)
            )
        }
    }
}

/** Data pose terakhir untuk digambar di atas kamera (diperbarui dari pembaca pose). */
@Stable
internal class PoseOverlayState {
    /** 9 titik x,y (lihat konstanta); NaN = tidak terlihat. */
    var points by mutableStateOf(FloatArray(0))
    var imageWidth by mutableFloatStateOf(0f)
    var imageHeight by mutableFloatStateOf(0f)
    var depth by mutableFloatStateOf(0f)
    var isDown by mutableStateOf(false)
    var tracking by mutableStateOf(false)

    companion object {
        const val LS = 0
        const val RS = 1
        const val LE = 2
        const val RE = 3
        const val LW = 4
        const val RW = 5
        const val LH = 6
        const val RH = 7
        const val NOSE = 8
        const val COUNT = 9
    }
}

/** Kerangka badan (garis bahu-siku-pergelangan) di atas gambar kamera depan (dicerminkan). */
@Composable
private fun SkeletonOverlay(state: PoseOverlayState, accent: Color, modifier: Modifier) {
    val lineColor by animateColorAsState(if (state.isDown) Color(0xFF34E37A) else accent, tween(160), label = "bone")
    Canvas(modifier) {
        val pts = state.points
        val iw = state.imageWidth
        val ih = state.imageHeight
        if (pts.size < PoseOverlayState.COUNT * 2 || iw <= 0f || ih <= 0f) return@Canvas
        // Sama seperti PreviewView FILL_CENTER: perbesar sampai menutupi, potong tengah.
        val scale = maxOf(size.width / iw, size.height / ih)
        val offX = (size.width - iw * scale) / 2f
        val offY = (size.height - ih * scale) / 2f
        fun p(i: Int): Offset? {
            val x = pts[i * 2]
            val y = pts[i * 2 + 1]
            if (x.isNaN() || y.isNaN()) return null
            // Kamera depan tampil seperti cermin.
            return Offset(size.width - (x * scale + offX), y * scale + offY)
        }
        val w = 5.dp.toPx()
        val shadow = Color.Black.copy(alpha = 0.35f)
        fun bone(a: Int, b: Int, color: Color) {
            val pa = p(a) ?: return
            val pb = p(b) ?: return
            drawLine(shadow, pa, pb, strokeWidth = w + 4.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color, pa, pb, strokeWidth = w, cap = StrokeCap.Round)
        }
        val soft = Color.White.copy(alpha = 0.55f)
        bone(PoseOverlayState.LS, PoseOverlayState.RS, soft)
        bone(PoseOverlayState.LS, PoseOverlayState.LH, soft)
        bone(PoseOverlayState.RS, PoseOverlayState.RH, soft)
        bone(PoseOverlayState.LH, PoseOverlayState.RH, soft)
        bone(PoseOverlayState.LS, PoseOverlayState.LE, lineColor)
        bone(PoseOverlayState.LE, PoseOverlayState.LW, lineColor)
        bone(PoseOverlayState.RS, PoseOverlayState.RE, lineColor)
        bone(PoseOverlayState.RE, PoseOverlayState.RW, lineColor)
        for (i in 0 until PoseOverlayState.COUNT) {
            val o = p(i) ?: continue
            val r = if (i == PoseOverlayState.NOSE) 5.dp.toPx() else 6.dp.toPx()
            drawCircle(Color.White, r, o)
            drawCircle(lineColor, r * 0.55f, o)
        }
    }
}

/** Label fase di pojok: CARI BADAN / TURUN / NAIK / BERES. */
@Composable
private fun PhaseChip(state: PoseOverlayState, done: Boolean, accent: Color, success: Color, modifier: Modifier) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.55f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulseA"
    )
    val (text, color) = when {
        done -> "BERES" to success
        !state.tracking -> "CARI BADAN" to Color(0xFFFFB340)
        state.isDown -> "NAIK!" to success
        else -> "TURUN" to accent
    }
    Row(
        modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(9.dp)
                .graphicsLayer { alpha = if (done) 1f else pulse }
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(7.dp))
        Text(text, color = Color.White, fontSize = Nt.size.footnote, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

/** Pengukur kedalaman tegak: penuh = cukup dalam untuk dihitung. */
@Composable
private fun DepthMeter(state: PoseOverlayState, accent: Color, success: Color, modifier: Modifier) {
    val depth by animateFloatAsState(state.depth, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium), label = "depth")
    val color = if (depth >= 0.99f) success else accent
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.width(14.dp).height(150.dp)) { drawMeter(depth, color) }
        Spacer(Modifier.height(4.dp))
        Text("dalam", color = Color.White.copy(alpha = 0.75f), fontSize = Nt.size.tiny)
    }
}

private fun DrawScope.drawMeter(fraction: Float, color: Color) {
    val r = size.width / 2f
    drawRoundRect(Color.White.copy(alpha = 0.2f), cornerRadius = CornerRadius(r))
    val h = size.height * fraction.coerceIn(0f, 1f)
    if (h > 0.5f) {
        drawRoundRect(
            color,
            topLeft = Offset(0f, size.height - h),
            size = Size(size.width, h),
            cornerRadius = CornerRadius(r)
        )
    }
    // Garis target di puncak.
    drawLine(Color.White.copy(alpha = 0.8f), Offset(-3f, 1.5f), Offset(size.width + 3f, 1.5f), strokeWidth = 2f)
}

@Composable
private fun ProximityCounter(onRep: () -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onRep)
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        val counter = ProximityRepCounter()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val value = event.values.firstOrNull() ?: return
                val near = value < minOf(sensor?.maximumRange ?: 5f, 5f)
                if (counter.feed(near, SystemClock.uptimeMillis())) latest()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sm != null && sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(listener) }
    }
    Spacer(Modifier.size(4.dp))
}

/** Kamera depan + pembaca pose (ML Kit, jalan di HP) yang menghitung push up. */
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun PoseCamera(
    sensitivity: PoseRepCounter.Sensitivity,
    overlay: PoseOverlayState,
    onRep: () -> Unit,
    onHint: (String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestRep by rememberUpdatedState(onRep)
    val latestHint by rememberUpdatedState(onHint)
    val latestError by rememberUpdatedState(onError)
    val latestSensitivity by rememberUpdatedState(sensitivity)
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val detector = PoseDetection.getClient(
            PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()
        )
        val counter = PoseRepCounter(latestSensitivity)
        val main = ContextCompat.getMainExecutor(context)
        var provider: ProcessCameraProvider? = null
        var lastHintAt = 0L
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy ->
                    val media = proxy.image
                    if (media == null) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    val rotation = proxy.imageInfo.rotationDegrees
                    val image = InputImage.fromMediaImage(media, rotation)
                    // Ukuran gambar tegak (sesudah diputar), untuk menolak titik di luar gambar.
                    val imgW = (if (rotation % 180 == 0) proxy.width else proxy.height).toFloat()
                    val imgH = (if (rotation % 180 == 0) proxy.height else proxy.width).toFloat()
                    detector.process(image)
                        .addOnSuccessListener(main) { pose ->
                            counter.sensitivity = latestSensitivity
                            // Titik harus cukup yakin terlihat DAN di dalam gambar. ML Kit kadang
                            // menebak siku/tangan di luar layar (2.1: anggukan ikut terhitung).
                            // v2.2.1: ambang siku/pergelangan 0.8 -> 0.6 (0.8 membuat push up asli hilang).
                            fun lm(type: Int, min: Float = 0.5f) = pose.getPoseLandmark(type)?.takeIf {
                                it.inFrameLikelihood > min &&
                                    it.position.x in (imgW * 0.01f)..(imgW * 0.99f) &&
                                    it.position.y in (imgH * 0.01f)..(imgH * 0.99f)
                            }
                            val ls = lm(PoseLandmark.LEFT_SHOULDER)
                            val rs = lm(PoseLandmark.RIGHT_SHOULDER)
                            val le = lm(PoseLandmark.LEFT_ELBOW, 0.6f)
                            val re = lm(PoseLandmark.RIGHT_ELBOW, 0.6f)
                            val lw = lm(PoseLandmark.LEFT_WRIST, 0.6f)
                            val rw = lm(PoseLandmark.RIGHT_WRIST, 0.6f)
                            val lh = lm(PoseLandmark.LEFT_HIP)
                            val rh = lm(PoseLandmark.RIGHT_HIP)
                            val nose = lm(PoseLandmark.NOSE)
                            fun d(a: PoseLandmark, b: PoseLandmark) = PoseRepCounter.distance(
                                a.position.x.toDouble(), a.position.y.toDouble(),
                                b.position.x.toDouble(), b.position.y.toDouble()
                            )
                            fun side(s: PoseLandmark?, e: PoseLandmark?, w: PoseLandmark?): Double? {
                                if (s == null || e == null || w == null) return null
                                // Lengan yang terlalu pendek di gambar biasanya tebakan, bukan lengan.
                                if (d(s, e) < imgH * 0.035f || d(e, w) < imgH * 0.035f) return null
                                return PoseRepCounter.angle(
                                    s.position.x.toDouble(), s.position.y.toDouble(),
                                    e.position.x.toDouble(), e.position.y.toDouble(),
                                    w.position.x.toDouble(), w.position.y.toDouble()
                                )
                            }
                            val leftAngle = side(ls, le, lw)
                            val rightAngle = side(rs, re, rw)
                            val angle = PoseRepCounter.average(leftAngle, rightAngle)
                            val shoulders = listOfNotNull(ls, rs)
                            val upperArm = PoseRepCounter.average(
                                if (leftAngle != null) d(ls!!, le!!) else null,
                                if (rightAngle != null) d(rs!!, re!!) else null
                            )
                            val frame = PoseFrame(
                                elbowAngle = angle,
                                shoulderX = shoulders.takeIf { it.isNotEmpty() }?.map { it.position.x.toDouble() }?.average(),
                                shoulderY = shoulders.takeIf { it.isNotEmpty() }?.map { it.position.y.toDouble() }?.average(),
                                upperArm = upperArm,
                                shoulderSpan = if (ls != null && rs != null) d(ls, rs) else null,
                                noseX = nose?.position?.x?.toDouble(),
                                noseY = nose?.position?.y?.toDouble()
                            )
                            if (counter.feed(frame, SystemClock.uptimeMillis())) latestRep()

                            // Kerangka untuk digambar di atas kamera.
                            val pts = FloatArray(PoseOverlayState.COUNT * 2) { Float.NaN }
                            listOf(ls, rs, le, re, lw, rw, lh, rh, nose).forEachIndexed { i, l ->
                                if (l != null) {
                                    pts[i * 2] = l.position.x
                                    pts[i * 2 + 1] = l.position.y
                                }
                            }
                            overlay.imageWidth = imgW
                            overlay.imageHeight = imgH
                            overlay.points = pts
                            overlay.depth = counter.depth
                            overlay.isDown = counter.isDown
                            overlay.tracking = shoulders.isNotEmpty() && (angle != null || counter.isDown)

                            val now = SystemClock.uptimeMillis()
                            if (now - lastHintAt > 700) {
                                lastHintAt = now
                                latestHint(
                                    when {
                                        shoulders.isEmpty() -> "Badanmu belum kelihatan. Mundurkan HP sedikit."
                                        angle == null && !counter.isDown -> "Siku dan tanganmu harus kelihatan. Taruh HP agak ke samping."
                                        counter.isDown -> "Bagus, sekarang dorong naik"
                                        counter.lastRejection == PoseRepCounter.Rejection.HEAD_ONLY ->
                                            "Itu cuma kepala. Turunkan badan, bukan kepala saja."
                                        counter.lastRejection == PoseRepCounter.Rejection.BODY_STILL ->
                                            "Badan kurang turun. Turunkan dada mendekati lantai."
                                        counter.lastRejection == PoseRepCounter.Rejection.SHALLOW ->
                                            "Hampir! Tekuk siku sedikit lagi sampai pengukur penuh."
                                        else -> "Turun sampai siku menekuk"
                                    }
                                )
                            }
                        }
                        .addOnCompleteListener { proxy.close() }
                }
                p.unbindAll()
                p.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            } catch (e: Exception) {
                CrashReporter.logError(context, "Kamera push up gagal dibuka", e)
                latestError("Kamera tidak bisa dibuka. Coba pakai sensor jarak.")
            }
        }, main)
        onDispose {
            runCatching { provider?.unbindAll() }
            runCatching { detector.close() }
            executor.shutdown()
            // Ringkasan untuk Pengaturan › Tentang › Log diagnostik (bila hitungan terasa meleset).
            runCatching {
                val r = counter.rejections
                val parts = PoseRepCounter.Rejection.entries
                    .filter { r[it.ordinal] > 0 }
                    .joinToString { "${it.name.lowercase()} ${r[it.ordinal]}" }
                CrashReporter.log(
                    context,
                    "Push up kamera (${counter.sensitivity.label}): ${counter.count} terhitung" +
                        if (parts.isNotEmpty()) "; ditolak: $parts" else ""
                )
            }
        }
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}
