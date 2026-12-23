package com.notara.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.PinDots
import com.notara.app.ui.kit.PinKeypad
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Panjang PIN kontrol (pemblokir & fokus). */
const val CONTROL_PIN_LENGTH = 4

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
