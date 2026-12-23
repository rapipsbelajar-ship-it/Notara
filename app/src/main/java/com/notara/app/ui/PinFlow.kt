package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.rememberHaptics

enum class PinFlow(val title: String) { SET("Pasang PIN"), CHANGE("Ganti PIN"), REMOVE("Matikan PIN") }
private enum class PinStep { VERIFY, NEW, CONFIRM }

/** Pasang, ganti, atau matikan PIN. [onFinished] menerima pesan singkat, atau null bila dibatalkan. */
@Composable
fun PinFlowSheet(flow: PinFlow, vm: AppViewModel, onFinished: (String?) -> Unit) {
    val haptics = rememberHaptics()
    val checking by vm.checking.collectAsStateWithLifecycle()
    val lockedUntil by vm.lockedUntil.collectAsStateWithLifecycle()
    var step by remember { mutableStateOf(if (flow == PinFlow.SET) PinStep.NEW else PinStep.VERIFY) }
    var newLength by remember { mutableIntStateOf(6) }
    var firstPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var shakeKey by remember { mutableIntStateOf(0) }
    var resetKey by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }

    fun fail(text: String) {
        haptics.error()
        shakeKey++
        resetKey++
        message = text
    }

    NtSheet(
        onDismissRequest = { onFinished(null) }
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                SheetHeader(flow.title, onCancel = { onFinished(null) }, onConfirm = null)
                Spacer(Modifier.height(20.dp))
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally { it / 2 } + androidx.compose.animation.fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 2 } + androidx.compose.animation.fadeOut())
                    },
                    label = "pinStep"
                ) { current ->
                    when (current) {
                        PinStep.VERIFY -> {
                            val wait = ((lockedUntil - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
                            PinEntryPage(
                                title = "Masukkan PIN saat ini",
                                subtitle = null,
                                length = vm.pinLength,
                                resetKey = resetKey,
                                shakeKey = shakeKey,
                                busy = checking,
                                enabled = wait == 0L,
                                message = if (wait > 0) "Terlalu banyak percobaan. Coba lagi nanti." else message,
                                onComplete = { pin ->
                                    vm.verifyPin(pin) { ok ->
                                        when {
                                            !ok -> fail("PIN salah")
                                            flow == PinFlow.REMOVE -> {
                                                vm.clearPin()
                                                onFinished("PIN dimatikan")
                                            }
                                            else -> {
                                                message = null
                                                step = PinStep.NEW
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        PinStep.NEW -> PinEntryPage(
                            title = "Masukkan PIN baru",
                            subtitle = "$newLength digit",
                            length = newLength,
                            resetKey = resetKey + newLength * 1000,
                            shakeKey = shakeKey,
                            busy = false,
                            enabled = true,
                            message = message,
                            onComplete = { pin ->
                                firstPin = pin
                                message = null
                                step = PinStep.CONFIRM
                            },
                            footer = {
                                BarTextButton(if (newLength == 6) "Pakai PIN 4 digit" else "Pakai PIN 6 digit") {
                                    newLength = if (newLength == 6) 4 else 6
                                }
                            }
                        )
                        PinStep.CONFIRM -> PinEntryPage(
                            title = "Ketik ulang PIN baru",
                            subtitle = null,
                            length = newLength,
                            resetKey = resetKey,
                            shakeKey = shakeKey,
                            busy = saving,
                            enabled = !saving,
                            message = message,
                            onComplete = { pin ->
                                if (pin == firstPin) {
                                    saving = true
                                    vm.setPin(pin) {
                                        saving = false
                                        onFinished(if (flow == PinFlow.SET) "PIN aktif" else "PIN diganti")
                                    }
                                } else {
                                    fail("PIN tidak cocok. Ulangi dari awal.")
                                    firstPin = ""
                                    step = PinStep.NEW
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
