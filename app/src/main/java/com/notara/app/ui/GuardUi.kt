package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.PinDots
import com.notara.app.ui.kit.PinKeypad
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Panjang PIN kontrol (pemblokir & fokus). */
const val CONTROL_PIN_LENGTH = 4

/** v2.1: latihan napas 1 menit (tarik 4 dtk, tahan 4, buang 6). */
@Composable
fun BreathPanel(onFinished: () -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val scale = remember { Animatable(0.55f) }
    var phase by remember { mutableStateOf("Siap…") }
    var left by remember { mutableIntStateOf(60) }
    LaunchedEffect(Unit) {
        val end = System.currentTimeMillis() + 60_000L
        launch {
            while (System.currentTimeMillis() < end) {
                left = ((end - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
                delay(250)
            }
            left = 0
        }
        while (System.currentTimeMillis() < end) {
            phase = "Tarik napas"
            scale.animateTo(1f, tween(4_000, easing = LinearEasing))
            phase = "Tahan"
            delay(4_000)
            phase = "Buang pelan-pelan"
            scale.animateTo(0.55f, tween(6_000, easing = LinearEasing))
        }
        phase = "Selesai. Lebih tenang?"
        onFinished()
    }
    // v2.5: bunga napas: enam kelopak tembus yang mekar saat tarik napas dan menguncup saat buang,
    // berputar pelan, dengan cincin sisa waktu di luarnya. Teks tahap berganti memudar.
    val teal = c.teal
    val green = c.green
    val track = c.fill
    val spin by rememberLoop(30_000)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val r = size.minDimension / 2
                val ring = r - 6.dp.toPx()
                drawCircle(track, ring, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
                drawArc(
                    teal, -90f, 360f * (left / 60f), false,
                    androidx.compose.ui.geometry.Offset(center.x - ring, center.y - ring),
                    androidx.compose.ui.geometry.Size(ring * 2, ring * 2),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                )
                val k = scale.value
                val petalR = r * 0.34f * k
                val dist = r * 0.3f * k
                for (i in 0 until 6) {
                    val a = Math.toRadians((spin * 360f + i * 60f).toDouble())
                    val pc = androidx.compose.ui.geometry.Offset(
                        center.x + (kotlin.math.cos(a) * dist).toFloat(),
                        center.y + (kotlin.math.sin(a) * dist).toFloat()
                    )
                    drawCircle(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            listOf((if (i % 2 == 0) teal else green).copy(alpha = 0.55f), teal.copy(alpha = 0.18f)), pc, petalR
                        ),
                        petalR, pc
                    )
                }
                drawCircle(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.25f + 0.2f * k), r * 0.12f * k, center)
            }
        }
        Spacer(Modifier.height(16.dp))
        androidx.compose.animation.AnimatedContent(
            targetState = phase,
            transitionSpec = {
                (androidx.compose.animation.fadeIn(tween(400)) + androidx.compose.animation.slideInVertically(tween(400)) { it / 3 }) togetherWith
                    androidx.compose.animation.fadeOut(tween(250))
            },
            label = "breathPhase"
        ) { text ->
            Text(text, fontSize = Nt.size.title, fontWeight = FontWeight.SemiBold, color = c.label)
        }
        Text(if (left > 0) "$left detik lagi" else "", fontSize = Nt.size.callout, color = c.secondaryLabel)
    }
}

/**
 * v2.1: masukkan PIN kontrol. [onResult] menerima true bila benar.
 * Salah 5 kali = jeda bertahap.
 */
@Composable
fun ControlPinEntry(title: String, onResult: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var shake by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var lockedUntil by remember { mutableLongStateOf(GuardPrefs.pinLockedUntil(context)) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lockedUntil) {
        while (lockedUntil > System.currentTimeMillis()) {
            now = System.currentTimeMillis()
            delay(500)
        }
        now = System.currentTimeMillis()
    }
    val locked = lockedUntil > now
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = Nt.size.heading, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            if (locked) "Terlalu sering salah. Coba lagi ${((lockedUntil - now) / 1000 + 1)} detik lagi." else "Masukkan PIN kontrol",
            fontSize = Nt.size.callout, color = if (locked) c.red else c.secondaryLabel, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        PinDots(pin.length, CONTROL_PIN_LENGTH, shake)
        Spacer(Modifier.height(28.dp))
        PinKeypad(
            enabled = !busy && !locked,
            onDigit = { d ->
                if (pin.length < CONTROL_PIN_LENGTH) {
                    pin += d
                    if (pin.length == CONTROL_PIN_LENGTH) {
                        busy = true
                        val attempt = pin
                        scope.launch {
                            val ok = withContext(Dispatchers.Default) { GuardPrefs.checkControlPin(context, attempt) }
                            busy = false
                            if (ok) {
                                haptics.success()
                                onResult(true)
                            } else {
                                haptics.error()
                                shake++
                                pin = ""
                                lockedUntil = GuardPrefs.pinLockedUntil(context)
                            }
                        }
                    }
                }
            },
            onDelete = { if (pin.isNotEmpty()) pin = pin.dropLast(1) }
        )
    }
}

/** v2.1: buat/ganti PIN kontrol: ketik dua kali. [onDone] menerima PIN baru. */
@Composable
fun ControlPinCreate(onDone: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var shake by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("Pilih $CONTROL_PIN_LENGTH angka. Bisa juga minta orang tua atau teman yang mengetikkannya.") }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (first == null) "PIN kontrol baru" else "Ketik sekali lagi", fontSize = Nt.size.heading, fontWeight = FontWeight.SemiBold, color = c.label)
        Spacer(Modifier.height(6.dp))
        Text(message, fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
        Spacer(Modifier.height(20.dp))
        PinDots(pin.length, CONTROL_PIN_LENGTH, shake)
        Spacer(Modifier.height(28.dp))
        PinKeypad(
            onDigit = { d ->
                if (pin.length < CONTROL_PIN_LENGTH) {
                    pin += d
                    if (pin.length == CONTROL_PIN_LENGTH) {
                        val f = first
                        if (f == null) {
                            first = pin
                            pin = ""
                        } else if (f == pin) {
                            haptics.success()
                            onDone(pin)
                        } else {
                            haptics.error()
                            shake++
                            first = null
                            pin = ""
                            message = "PIN tidak sama. Ulangi dari awal."
                        }
                    }
                }
            },
            onDelete = { if (pin.isNotEmpty()) pin = pin.dropLast(1) }
        )
    }
}
