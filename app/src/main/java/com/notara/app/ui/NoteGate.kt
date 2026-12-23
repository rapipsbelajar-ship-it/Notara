package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay

/** Halaman PIN sebelum satu catatan terkunci dibuka. Kuncinya sama dengan kunci Notara. */
@Composable
fun NoteGate(vm: AppViewModel, title: String, onOpen: () -> Unit, onBack: () -> Unit, what: String = "catatan") {
    val haptics = rememberHaptics()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val biometricEnabled by vm.biometricEnabled.collectAsStateWithLifecycle()
    val until by vm.lockedUntil.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    val available = rememberBiometricAvailable()
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val biometric = biometricEnabled && available && activity != null
    var shake by remember { mutableIntStateOf(0) }
    var reset by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Kunci Notara sudah dimatikan: tidak ada lagi PIN yang bisa ditanyakan.
    if (!hasPin) { LaunchedEffect(Unit) { onOpen() }; return }
    fun scan() { activity?.let { showBiometricPrompt(it, "Buka $what") { haptics.success(); onOpen() } } }
    LaunchedEffect(biometric) { if (biometric) { delay(350); scan() } }
    LaunchedEffect(until) { while (System.currentTimeMillis() < until) { now = System.currentTimeMillis(); delay(500) }; now = System.currentTimeMillis() }
    val wait = ((until - now + 999) / 1000).coerceAtLeast(0)
    BackHandler { onBack() }
    Column(Modifier.fillMaxSize().background(Nt.colors.background).statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { BackButton("Kembali", onBack) }
        Spacer(Modifier.weight(1f))
        PinEntryPage(
            title = title.ifBlank { what.replaceFirstChar { it.uppercase() } + " terkunci" }, subtitle = "Masukkan PIN Notara untuk membukanya", length = vm.pinLength, resetKey = reset, shakeKey = shake, busy = checking,
            enabled = wait == 0L, message = if (wait > 0) "Terlalu banyak percobaan. Coba lagi dalam $wait detik" else error, topIcon = Icons.Rounded.Lock,
            onComplete = { pin ->
                vm.verifyPin(pin) { ok ->
                    if (ok) { haptics.success(); onOpen() } else { haptics.error(); shake++; reset++; error = "PIN salah" }
                }
            },
            extraIcon = if (biometric) Icons.Rounded.Fingerprint else null, extraDescription = "Buka dengan sidik jari / wajah", onExtra = if (biometric) ({ scan() }) else null
        )
        Spacer(Modifier.weight(1f))
    }
}
