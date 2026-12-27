package com.notara.app.ui.aurora

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

/**
 * Miringnya HP ke kiri atau kanan, -1..1, dihaluskan. Hanya mendengarkan sensor selama [on] dan layarnya di depan.
 * Sensor gravitasi tidak butuh izin; tanpa sensor nilainya tetap 0.
 */
@Composable
fun rememberTilt(on: Boolean): FloatState {
    val tilt = remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(on, owner) {
        val manager = if (on) context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager else null
        val sensor = manager?.let { it.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: it.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
        val listener = object : SensorEventListener {
            private var smooth = 0f
            override fun onSensorChanged(e: SensorEvent) {
                val goal = (-e.values[0] / 5.5f).coerceIn(-1f, 1f)
                smooth += (goal - smooth) * 0.14f
                // Getaran kecil tangan tidak perlu menggambar ulang kartunya.
                if (abs(smooth - tilt.floatValue) > 0.012f) tilt.floatValue = smooth
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        fun listen(yes: Boolean) {
            if (manager == null || sensor == null) return
            runCatching { if (yes) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) else manager.unregisterListener(listener) }
        }
        val watch = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) listen(true) else if (event == Lifecycle.Event.ON_PAUSE) listen(false)
        }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); listen(false) }
    }
    return tilt
}
