package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.CrashReporter
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.PinDots
import com.notara.app.ui.kit.PinKeypad
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay

// ------------------------------------------------------------ Biometrik

/** Cari FragmentActivity di balik Context Compose (dibutuhkan BiometricPrompt). */
fun Context.findFragmentActivity(): FragmentActivity? {
    var ctx: Context? = this
    while (ctx != null) {
        if (ctx is FragmentActivity) return ctx
        ctx = (ctx as? ContextWrapper)?.baseContext
    }
    return null
}

@Composable
fun rememberBiometricAvailable(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            BiometricManager.from(context).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            ) == BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
    }
}

/**
 * Tampilkan BiometricPrompt. Perangkat/OEM tertentu bisa melempar exception
 * saat prompt dibuat; PIN tetap jadi jalan masuk, aplikasi tidak boleh crash.
 */
fun showBiometricPrompt(
    activity: FragmentActivity,
    title: String,
    onSuccess: () -> Unit
) {
    runCatching {
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle("Gunakan sidik jari / wajah")
                .setNegativeButtonText("Pakai PIN")
                .build()
        )
    }.onFailure { CrashReporter.logError(activity, "BiometricPrompt gagal dibuka", it) }
}

// ------------------------------------------------------------ Halaman PIN

/**
 * Halaman masukan PIN ala iPhone: judul, titik, papan angka bulat.
 * [length] > 0 = kirim otomatis saat penuh; 0 = panjang tak diketahui
 * (PIN lama v1.0–1.3), tampilkan tombol "OK".
 */
@Composable
fun PinEntryPage(
    title: String,
    subtitle: String?,
    length: Int,
    resetKey: Int,
    shakeKey: Int,
    busy: Boolean,
    enabled: Boolean,
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    messageIsError: Boolean = true,
    topIcon: ImageVector? = null,
    extraIcon: ImageVector? = null,
    extraDescription: String = "",
    onExtra: (() -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null
) {
    val c = Nt.colors
    var pin by remember(resetKey) { mutableStateOf("") }
    val maxLen = if (length > 0) length else 12

    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (topIcon != null) {
            Icon(topIcon, null, tint = c.label, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(14.dp))
        }
        Text(title, fontSize = Nt.size.title, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.secondaryLabel)
            } else {
                PinDots(filled = pin.length, total = if (length > 0) length else pin.length.coerceAtLeast(4), shakeKey = shakeKey)
            }
        }
        Box(Modifier.height(44.dp).padding(top = 12.dp), contentAlignment = Alignment.TopCenter) {
            if (message != null) {
                Text(
                    message,
                    fontSize = Nt.size.small,
                    color = if (messageIsError) c.red else c.secondaryLabel,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
            }
        }
        PinKeypad(
            onDigit = { d ->
                if (pin.length < maxLen) {
                    pin += d
                    if (length > 0 && pin.length == length) onComplete(pin)
                }
            },
            onDelete = { pin = pin.dropLast(1) },
            enabled = enabled && !busy,
            extraIcon = extraIcon,
            extraDescription = extraDescription,
            onExtra = onExtra
        )
        Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) {
            if (length <= 0 && pin.length >= 4) {
                BarTextButton("OK", bold = true, enabled = enabled && !busy) { onComplete(pin) }
            } else {
                footer?.invoke()
            }
        }
    }
}

// ------------------------------------------------------------ Layar kunci

/**
 * Layar kunci v1.4: titik PIN + papan angka, getar & goyang saat salah,
 * jeda bertahap setelah 5 kali salah (dihitung di Preferences), dan
 * tombol sidik jari/wajah bila diaktifkan.
 */
@Composable
fun LockScreen(vm: AppViewModel) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val biometricEnabled by vm.biometricEnabled.collectAsStateWithLifecycle()
    val lockedUntil by vm.lockedUntil.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    val biometricAvailable = rememberBiometricAvailable()
    val activity = remember(context) { context.findFragmentActivity() }

    var shakeKey by remember { mutableIntStateOf(0) }
    var resetKey by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var autoPrompted by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(lockedUntil) {
        while (System.currentTimeMillis() < lockedUntil) {
            now = System.currentTimeMillis()
            delay(500)
        }
        now = System.currentTimeMillis()
    }

    val waitSeconds = ((lockedUntil - now + 999) / 1000).coerceAtLeast(0)
    val lockedOut = waitSeconds > 0
    val canBiometric = biometricEnabled && biometricAvailable && activity != null

    fun biometric() {
        activity?.let { a ->
            showBiometricPrompt(a, "Buka Notara") {
                haptics.success()
                vm.unlock()
            }
        }
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric && !autoPrompted) {
            autoPrompted = true
            delay(350)
            biometric()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(c.accent.copy(alpha = if (c.dark) 0.28f else 0.16f), c.groupedBackground, c.groupedBackground)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(Nt.shape.large)
                    .background(Brush.linearGradient(listOf(c.accent, c.indigo))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, null, tint = Nt.colors.onTint, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(16.dp))
            PinEntryPage(
                title = "Masukkan PIN",
                subtitle = "Notara terkunci",
                length = vm.pinLength,
                resetKey = resetKey,
                shakeKey = shakeKey,
                busy = checking,
                enabled = !lockedOut,
                message = when {
                    lockedOut -> "Terlalu banyak percobaan. Coba lagi dalam " +
                        if (waitSeconds >= 60) "${waitSeconds / 60}:${(waitSeconds % 60).toString().padStart(2, '0')}" else "$waitSeconds detik"
                    else -> error
                },
                onComplete = { pin ->
                    vm.verifyPin(pin) { ok ->
                        if (ok) {
                            haptics.success()
                            error = null
                            vm.unlock()
                        } else {
                            haptics.error()
                            shakeKey++
                            resetKey++
                            error = "PIN salah"
                        }
                    }
                },
                extraIcon = if (canBiometric) Icons.Rounded.Fingerprint else null,
                extraDescription = "Buka dengan sidik jari / wajah",
                onExtra = if (canBiometric) ({ biometric() }) else null
            )
        }
    }
}
