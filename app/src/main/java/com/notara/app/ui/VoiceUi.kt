package com.notara.app.ui

import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.StemProgress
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
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(c.accentFill)
                        .bounceClick(pressedScale = 0.85f) {
                            runCatching { VoicePlayer.toggle(context, v) }.onFailure {
                                Toast.makeText(context, "Rekaman tidak bisa diputar", Toast.LENGTH_SHORT).show()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Jeda" else "Putar", tint = Nt.colors.onAccent)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Rekaman ${i + 1}", fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = c.label)
                    if (active && state.durationMs > 0) {
                        Spacer(Modifier.height(4.dp))
                        StemProgress((state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f))
                        Spacer(Modifier.height(2.dp))
                        Text(durationLabel(state.positionMs.toLong()) + " / " + durationLabel(state.durationMs.toLong()), fontSize = Nt.size.caption, color = c.secondaryLabel)
                    } else {
                        Text(durationLabel(v.durationMs) + ", " + Fmt.noteDate(v.createdAt), fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    }
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).bounceClick(pressedScale = 0.9f) { pendingDelete = v },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, "Hapus rekaman", tint = c.tertiaryLabel, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    pendingDelete?.let { v ->
        NtAlert(
            title = "Hapus rekaman?",
            message = "Rekaman ini dihapus permanen.",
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
    val levels = remember { mutableStateListOf<Float>() }
    var failed by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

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
            levels.add(recorder.level())
            if (levels.size > LEVELS) levels.removeAt(0)
            if (elapsed >= com.notara.app.media.VoiceStore.MAX_DURATION_MS) { finish(true); break }
            delay(100)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (!failed) finish(true) }
    DisposableEffect(Unit) { onDispose { if (!done) { done = true; recorder.cancel() } } }

    NtSheet(onDismissRequest = { finish(save = !failed) }) {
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
            Spacer(Modifier.height(26.dp))
            LevelBars(levels, if (failed) c.gray else c.red)
            Spacer(Modifier.height(16.dp))
            Text(durationLabel(elapsed), style = Nt.text.number, fontSize = 52.sp, lineHeight = 60.sp, fontWeight = FontWeight.Medium, color = c.label)
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NtFilledButton("Batal", Modifier.weight(1f), quiet = true) { finish(false) }
                if (!failed) NtFilledButton("Simpan", Modifier.weight(1f)) { finish(true) }
            }
        }
    }
}

/** Jejak suara beberapa detik terakhir, supaya terlihat mikrofonnya benar-benar menangkap suara. */
@Composable
private fun LevelBars(levels: List<Float>, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val step = size.width / LEVELS
        val w = step * 0.42f
        for (i in 0 until LEVELS) {
            val v = levels.getOrElse(levels.size - LEVELS + i) { 0f }.coerceIn(0f, 1f)
            val h = (4.dp.toPx() + v * size.height).coerceAtMost(size.height)
            val x = step * (i + 0.5f)
            drawLine(color, Offset(x, (size.height - h) / 2 + w / 2), Offset(x, (size.height + h) / 2 - w / 2), w, StrokeCap.Round, alpha = 0.35f + 0.65f * i / LEVELS)
        }
    }
}

private const val LEVELS = 40
