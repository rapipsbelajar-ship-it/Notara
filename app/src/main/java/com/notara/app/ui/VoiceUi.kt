package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.VoiceNote
import com.notara.app.media.VoicePlayer
import com.notara.app.media.VoiceRecorder
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay

fun durationLabel(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

/** v2.0: daftar rekaman suara di catatan (putar, jeda, hapus). */
@Composable
fun VoiceStrip(voices: List<VoiceNote>, onDelete: (VoiceNote) -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val context = LocalContext.current
    val state by VoicePlayer.state.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<VoiceNote?>(null) }
    LaunchedEffect(state.voiceId, state.playing) {
        while (state.playing) {
            VoicePlayer.tick()
            delay(200)
        }
    }
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop(context) } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { VoicePlayer.stop(context) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        voices.forEachIndexed { i, v ->
            val active = state.voiceId == v.id
            val playing = active && state.playing
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Nt.shape.medium)
                    .background(cellColor())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .bounceClick(pressedScale = 0.85f) {
                            runCatching { VoicePlayer.toggle(context, v) }.onFailure {
                                Toast.makeText(context, "Rekaman tidak bisa diputar", Toast.LENGTH_SHORT).show()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Jeda" else "Putar", tint = Nt.colors.onTint)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Rekaman ${i + 1}", fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = c.label)
                    if (active && state.durationMs > 0) {
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) },
                            color = c.accent,
                            trackColor = c.fill,
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(durationLabel(state.positionMs.toLong()) + " / " + durationLabel(state.durationMs.toLong()), fontSize = Nt.size.caption, color = c.secondaryLabel)
                    } else {
                        Text(durationLabel(v.durationMs) + " · " + Fmt.noteDate(v.createdAt), fontSize = Nt.size.caption, color = c.secondaryLabel)
                    }
                }
                Box(
                    Modifier.size(34.dp).clip(CircleShape).bounceClick(pressedScale = 0.85f) { pendingDelete = v },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Close, "Hapus rekaman", tint = c.tertiaryLabel, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    pendingDelete?.let { v ->
        NtAlert(
            title = "Hapus rekaman?",
            message = "Rekaman ini dihapus dari catatan.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = {
                if (state.voiceId == v.id) VoicePlayer.stop(context)
                onDelete(v)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

/**
 * v2.0: lembar perekam. Mulai merekam saat dibuka; "Simpan" menyimpan
 * terenkripsi ke catatan. Bila aplikasi ditinggal saat merekam, rekaman
 * yang sudah ada tetap disimpan.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceRecorderSheet(
    onDismiss: () -> Unit,
    onSaved: (java.io.File, Long) -> Unit
) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val recorder = remember { VoiceRecorder(context.applicationContext) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var level by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun finish(save: Boolean) {
        if (done) return
        done = true
        if (save) {
            val result = recorder.stop()
            if (result != null && result.second >= 700) {
                onSaved(result.first, result.second)
            } else {
                result?.first?.delete()
                Toast.makeText(context, "Rekaman terlalu pendek", Toast.LENGTH_SHORT).show()
            }
        } else {
            recorder.cancel()
        }
        onDismiss()
    }

    LaunchedEffect(Unit) {
        runCatching { recorder.start() }.onFailure {
            com.notara.app.CrashReporter.logError(context, "Mulai merekam gagal", it)
            failed = true
        }
        if (!failed) haptics.press()
        while (!done && !failed) {
            elapsed = recorder.elapsedMs()
            level = recorder.level()
            if (elapsed >= com.notara.app.media.VoiceStore.MAX_DURATION_MS) { finish(true); break }
            delay(100)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (!failed) finish(true) }
    DisposableEffect(Unit) { onDispose { if (!done) { done = true; recorder.cancel() } } }

    ModalBottomSheet(
        onDismissRequest = { finish(save = !failed) },
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 40.dp, top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(if (failed) "Mikrofon tidak bisa dipakai" else "Merekam…", fontSize = Nt.size.heading, fontWeight = FontWeight.SemiBold, color = c.label)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (failed) "Mungkin aplikasi lain sedang memakai mikrofon." else "Disimpan terenkripsi di HP ini",
                    fontSize = Nt.size.small, color = c.secondaryLabel
                )
                Spacer(Modifier.height(24.dp))
                val pulse by animateFloatAsState(1f + level * 0.6f, label = "micPulse")
                Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(90.dp).scale(if (failed) 1f else pulse).clip(CircleShape).background(c.red.copy(alpha = 0.18f)))
                    Box(Modifier.size(70.dp).clip(CircleShape).background(if (failed) c.gray else c.red), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Mic, null, tint = Nt.colors.onTint, modifier = Modifier.size(34.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(durationLabel(elapsed), fontSize = Nt.size.hero, fontWeight = FontWeight.Light, color = c.label)
                Spacer(Modifier.height(24.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        "Batal",
                        color = c.red,
                        fontSize = Nt.size.body,
                        modifier = Modifier.clip(Nt.shape.medium).bounceClick { finish(false) }.padding(horizontal = 24.dp, vertical = 12.dp)
                    )
                    if (!failed) {
                        Row(
                            Modifier.clip(Nt.shape.medium).background(c.accent).bounceClick { finish(true) }.padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Stop, null, tint = Nt.colors.onTint, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Simpan", color = Nt.colors.onTint, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
