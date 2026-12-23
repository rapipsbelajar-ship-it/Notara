package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.notara.app.speech.Dictation
import com.notara.app.speech.DictationPrefs
import com.notara.app.speech.Ears
import com.notara.app.speech.SpeechLanguage
import com.notara.app.speech.VoiceRoute
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics

private enum class DictationAsk { NONE, ONLINE, LANGUAGE, NO_EARS }

/**
 * v3.2: bilah ngomong jadi tulisan, menggantikan bilah alat selama mendengar. Pengenal yang berjalan di HP dipakai
 * lebih dulu. Kalau yang ada hanya lewat internet, dijelaskan dan disetujui dulu; di curhatan ([private]) tiap kali.
 */
@Composable
fun DictationBar(
    editor: NoteEditorState, private: Boolean, mic: (() -> Unit) -> Unit, onRecord: () -> Unit, onSay: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier
) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val routes = remember { Ears.routes(context) }
    val target by rememberUpdatedState(editor)
    val hearing = remember { Dictation(context.applicationContext) { target.dictate(it) } }
    var ask by remember { mutableStateOf(DictationAsk.NONE) }
    fun begin(route: VoiceRoute) { ask = DictationAsk.NONE; mic { haptics.tap(); hearing.start(route) } }
    LaunchedEffect(Unit) {
        when {
            routes.isEmpty() -> ask = DictationAsk.NO_EARS
            VoiceRoute.DEVICE in routes -> begin(VoiceRoute.DEVICE)
            !private && DictationPrefs.onlineNotes(context) -> begin(VoiceRoute.ONLINE)
            else -> ask = DictationAsk.ONLINE
        }
    }
    LaunchedEffect(hearing.missingLanguage) { if (hearing.missingLanguage) { hearing.missingLanguage = false; ask = DictationAsk.LANGUAGE } }
    // Notara ditinggal: mikrofon langsung dilepas.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { hearing.stop() }
    DisposableEffect(Unit) { onDispose { hearing.stop() } }
    BackHandler { onClose() }

    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            MicButton(hearing.listening, hearing.level) {
                haptics.tap()
                if (hearing.listening) hearing.stop() else if (hearing.route != null) mic { hearing.resume() } else ask = if (routes.isEmpty()) DictationAsk.NO_EARS else DictationAsk.ONLINE
            }
            Text(
                hearing.message ?: hearing.partial.ifEmpty { if (hearing.listening) "Silakan bicara" else "Dijeda. Ketuk mikrofon untuk lanjut." },
                fontSize = Nt.size.callout, color = if (hearing.partial.isEmpty()) c.secondaryLabel else c.label, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 10.dp).semantics { if (hearing.message != null) liveRegion = LiveRegionMode.Polite }
            )
            BarTextButton("Selesai", bold = true) { haptics.success(); hearing.stop(); onClose() }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
            SpeechLanguage.entries.forEach { l -> NtChip(l.label, hearing.language == l, { hearing.speak(l) }) }
            when (hearing.route) {
                VoiceRoute.DEVICE -> Text("Diproses di HP ini", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 6.dp))
                VoiceRoute.ONLINE -> NtChip("Lewat internet", false, { hearing.stop(); ask = DictationAsk.ONLINE }, icon = Icons.Rounded.Public)
                null -> Unit
            }
        }
        Text(
            "Ucapkan \"tanda titik\", \"tanda koma\", atau \"baris baru\".", fontSize = Nt.size.caption, color = c.secondaryLabel, modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp)
        )
    }

    when (ask) {
        DictationAsk.NONE -> Unit
        DictationAsk.ONLINE -> OnlineSheet(
            private, allowed = !private && DictationPrefs.onlineNotes(context), onDismiss = { ask = DictationAsk.NONE; if (hearing.route == null) onClose() },
            onOnce = { DictationPrefs.setOnlineNotes(context, false); begin(VoiceRoute.ONLINE) }, onAlways = { DictationPrefs.setOnlineNotes(context, true); begin(VoiceRoute.ONLINE) },
            onRecord = { ask = DictationAsk.NONE; onClose(); onRecord() }
        )
        DictationAsk.LANGUAGE -> LanguageSheet(
            hearing.language, canDownload = android.os.Build.VERSION.SDK_INT >= 33, canOnline = VoiceRoute.ONLINE in routes, onDismiss = { ask = DictationAsk.NONE },
            onDownload = { ask = DictationAsk.NONE; onSay(if (Ears.download(context, hearing.language.tag)) "HP sedang mengunduh bahasanya. Coba lagi beberapa menit lagi." else "HP ini tidak bisa mengunduh bahasanya") },
            onOnline = { ask = DictationAsk.ONLINE }, onOther = { ask = DictationAsk.NONE; hearing.speak(if (hearing.language == SpeechLanguage.ID) SpeechLanguage.EN else SpeechLanguage.ID) }
        )
        DictationAsk.NO_EARS -> NtSheet(onDismissRequest = onClose) {
            Column(Modifier.fillMaxWidth().padding(bottom = 30.dp)) {
                SheetTitle("HP ini belum punya pengenal suara", "Biasanya terpasang bersama aplikasi Google. Kalau aplikasinya dimatikan, nyalakan lagi lewat Pengaturan HP.")
                NtSection {
                    NtRow("Rekam suara saja", subtitle = "Rekamannya disimpan terenkripsi di HP ini", icon = Icons.Rounded.Mic, chevron = true) { onClose(); onRecord() }
                }
            }
        }
    }
}

@Composable
private fun MicButton(on: Boolean, level: Float, onClick: () -> Unit) {
    val c = Nt.colors
    val ring by animateFloatAsState(if (on) 1f + level * 0.32f else 1f, tween(120), label = "mic")
    Box(Modifier.size(56.dp).semantics { contentDescription = if (on) "Jeda mendengar" else "Lanjut mendengar" }.bounceClick(pressedScale = 0.9f, onClick = onClick), contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(42.dp).graphicsLayer { scaleX = ring; scaleY = ring }.clip(CircleShape).background(c.accent.copy(alpha = 0.22f)))
        Box(Modifier.size(42.dp).clip(CircleShape).background(if (on) c.accent else c.fill), contentAlignment = Alignment.Center) {
            Icon(if (on) Icons.Rounded.Mic else Icons.Rounded.MicOff, null, tint = if (on) c.onTint else c.secondaryLabel, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun OnlineSheet(private: Boolean, allowed: Boolean, onDismiss: () -> Unit, onOnce: () -> Unit, onAlways: () -> Unit, onRecord: () -> Unit) {
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 30.dp)) {
            SheetTitle(
                "Suaramu dikirim lewat internet",
                "HP ini tidak punya pengenal suara yang bekerja di dalam HP. Yang ada bisa mengirim suaramu ke penyedianya, biasanya Google, untuk diubah jadi tulisan. Notara sendiri tidak menyimpan rekamannya." +
                    if (private) " Karena ini curhatan, aku tanya setiap kali. Kalau isinya pribadi, lebih aman diketik." else ""
            )
            NtSection {
                NtRow(if (private || !allowed) "Setuju, kali ini saja" else "Tanya aku tiap kali", icon = Icons.Rounded.RecordVoiceOver, chevron = true, onClick = onOnce)
                if (!private) { SectionDivider(56.dp); NtRow(if (allowed) "Tetap selalu boleh" else "Selalu boleh untuk catatan", subtitle = "Curhatan tetap ditanya tiap kali", icon = Icons.Rounded.Public, chevron = true, onClick = onAlways) }
                SectionDivider(56.dp)
                NtRow("Rekam suara saja", subtitle = "Tidak lewat internet, rekamannya terenkripsi di HP ini", icon = Icons.Rounded.Mic, chevron = true, onClick = onRecord)
            }
        }
    }
}

@Composable
private fun LanguageSheet(language: SpeechLanguage, canDownload: Boolean, canOnline: Boolean, onDismiss: () -> Unit, onDownload: () -> Unit, onOnline: () -> Unit, onOther: () -> Unit) {
    val other = if (language == SpeechLanguage.ID) SpeechLanguage.EN else SpeechLanguage.ID
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 30.dp)) {
            SheetTitle("Bahasa ${language.label} belum terpasang", "Pengenal suara di HP ini belum punya bahasanya.")
            NtSection {
                if (canDownload) { NtRow("Unduh bahasanya", subtitle = "HP yang mengunduh. Suaramu tidak dikirim.", icon = Icons.Rounded.Download, chevron = true, onClick = onDownload); SectionDivider(56.dp) }
                if (canOnline) { NtRow("Pakai yang lewat internet", icon = Icons.Rounded.Public, chevron = true, onClick = onOnline); SectionDivider(56.dp) }
                NtRow("Bicara bahasa ${other.label}", icon = Icons.Rounded.Language, chevron = true, onClick = onOther)
            }
        }
    }
}
