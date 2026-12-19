package com.notara.app.ui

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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.notara.app.ui.ios.IosSegmented
import com.notara.app.ui.ios.rememberHaptics
import java.util.concurrent.Executors

/**
 * v2.1: hitung push up sampai [target]. [requestCamera] meminta izin kamera lalu
 * memanggil balik hasilnya. [onDone] dipanggil sekali saat target tercapai.
 */
@Composable
fun PushupPanel(
    target: Int,
    requestCamera: ((Boolean) -> Unit) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Ios.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val hasProximity = remember { (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null }
    var mode by remember { mutableStateOf(GuardPrefs.pushupMode(context).let { if (!hasProximity) GuardPrefs.MODE_CAMERA else it }) }
    var count by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    var cameraAllowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var cameraAsked by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf("") }
    val latestDone by rememberUpdatedState(onDone)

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
        if (hasProximity) {
            IosSegmented(
                options = listOf("Kamera", "Sensor jarak"),
                selected = if (mode == GuardPrefs.MODE_CAMERA) 0 else 1,
                onSelect = { i ->
                    mode = if (i == 0) GuardPrefs.MODE_CAMERA else GuardPrefs.MODE_PROXIMITY
                    GuardPrefs.setPushupMode(context, mode)
                },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
        }
        val pop by animateFloatAsState(
            if (count % 2 == 0) 1f else 1.08f,
            spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium),
            label = "count"
        )
        Text(
            "$count",
            fontSize = 88.sp,
            fontWeight = FontWeight.Bold,
            color = if (done) c.green else c.label,
            modifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }
        )
        Text("dari $target push up", fontSize = 17.sp, color = c.secondaryLabel)
        Spacer(Modifier.height(14.dp))

        if (mode == GuardPrefs.MODE_CAMERA) {
            when {
                !cameraAllowed -> Text(
                    "Izin kamera dibutuhkan untuk menghitung. Gambar kamera hanya dibaca di HP, tidak disimpan.",
                    fontSize = 15.sp, color = c.secondaryLabel, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                cameraError != null -> Text(
                    cameraError!!, fontSize = 15.sp, color = c.red, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                else -> {
                    Box(
                        Modifier
                            .padding(horizontal = 40.dp)
                            .fillMaxWidth()
                            .aspectRatio(3f / 4f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black)
                    ) {
                        PoseCamera(
                            onRep = onRep,
                            onHint = { hint = it },
                            onError = { cameraError = it }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        hint.ifEmpty { "Taruh HP berdiri di lantai, sekitar 1-2 meter di sampingmu, kamera depan menghadap badan. Bahu, siku, dan tangan harus kelihatan." },
                        fontSize = 14.sp, color = c.secondaryLabel, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            }
        } else {
            ProximityCounter(onRep = onRep)
            Text(
                "Taruh HP telentang di lantai, tepat di bawah dada atau dagu. Tiap turun sampai dekat layar lalu naik lagi dihitung satu.",
                fontSize = 15.sp, color = c.secondaryLabel, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
    }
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
private fun PoseCamera(onRep: () -> Unit, onHint: (String) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestRep by rememberUpdatedState(onRep)
    val latestHint by rememberUpdatedState(onHint)
    val latestError by rememberUpdatedState(onError)
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val detector = PoseDetection.getClient(
            PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()
        )
        val counter = PoseRepCounter()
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
                            // v2.2: titik harus yakin terlihat DAN di dalam gambar. ML Kit kadang
                            // menebak siku/tangan di luar layar; tebakan itu dulu bikin anggukan terhitung.
                            fun lm(type: Int, min: Float = 0.5f) = pose.getPoseLandmark(type)?.takeIf {
                                it.inFrameLikelihood > min &&
                                    it.position.x in (imgW * 0.02f)..(imgW * 0.98f) &&
                                    it.position.y in (imgH * 0.02f)..(imgH * 0.98f)
                            }
                            val ls = lm(PoseLandmark.LEFT_SHOULDER)
                            val rs = lm(PoseLandmark.RIGHT_SHOULDER)
                            val le = lm(PoseLandmark.LEFT_ELBOW, 0.8f)
                            val re = lm(PoseLandmark.RIGHT_ELBOW, 0.8f)
                            val lw = lm(PoseLandmark.LEFT_WRIST, 0.8f)
                            val rw = lm(PoseLandmark.RIGHT_WRIST, 0.8f)
                            fun d(a: PoseLandmark, b: PoseLandmark) = PoseRepCounter.distance(
                                a.position.x.toDouble(), a.position.y.toDouble(),
                                b.position.x.toDouble(), b.position.y.toDouble()
                            )
                            fun side(s: PoseLandmark?, e: PoseLandmark?, w: PoseLandmark?): Double? {
                                if (s == null || e == null || w == null) return null
                                // Lengan yang terlalu pendek di gambar biasanya tebakan, bukan lengan.
                                val upper = d(s, e)
                                val fore = d(e, w)
                                if (upper < imgH * 0.04f || fore < imgH * 0.04f) return null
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
                            val nose = lm(PoseLandmark.NOSE)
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
                            val now = SystemClock.uptimeMillis()
                            if (now - lastHintAt > 700) {
                                lastHintAt = now
                                latestHint(
                                    when {
                                        shoulders.isEmpty() -> "Badanmu belum kelihatan. Mundurkan HP sedikit."
                                        angle == null -> "Siku dan tanganmu harus kelihatan. Taruh HP agak ke samping."
                                        counter.isDown -> "Bagus, sekarang dorong naik"
                                        counter.lastRejection == PoseRepCounter.Rejection.HEAD_ONLY ->
                                            "Itu cuma kepala. Turunkan badan, bukan kepala saja."
                                        counter.lastRejection == PoseRepCounter.Rejection.BODY_STILL ->
                                            "Badan kurang turun. Turunkan dada mendekati lantai."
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
        }
    }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
}
