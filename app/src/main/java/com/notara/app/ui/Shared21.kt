package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.MainActivity
import com.notara.app.guard.GuardService
import com.notara.app.sound.SoundStore
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSearchField
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionFooter
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.groupedCell
import kotlinx.coroutines.delay

/** v2.1: status izin Aksesibilitas Notara, dicek ulang tiap 1,5 detik selama tampil. */
@Composable
fun rememberGuardServiceEnabled(): Boolean {
    val context = LocalContext.current
    val enabled by produceState(GuardService.isEnabled(context)) {
        while (true) {
            value = GuardService.isEnabled(context)
            delay(1_500)
        }
    }
    return enabled
}

/** v2.1: baris peringatan + tombol ke Pengaturan Aksesibilitas. */
@Composable
fun GuardServiceRow(purpose: String) {
    val c = Nt.colors
    val context = LocalContext.current
    NtRow(
        title = "Nyalakan izin Aksesibilitas",
        subtitle = purpose,
        icon = Icons.Filled.Apps,
        iconColor = c.orange,
        chevron = true,
        onClick = { runCatching { context.startActivity(GuardService.settingsIntent()) } }
    )
}

/** v2.1: pilih aplikasi (dikunci saat fokus / selalu diblokir). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPickerSheet(
    title: String,
    apps: List<InstalledApp>?,
    initial: Set<String>,
    onLoad: () -> Unit,
    onDismiss: () -> Unit,
    onDone: (Set<String>) -> Unit,
    footer: String? = null
) {
    val c = Nt.colors
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { onLoad() }
    val shown = remember(apps, query) {
        apps.orEmpty().filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth()) {
                SheetHeader(title = title, confirmText = "Selesai", onCancel = onDismiss, onConfirm = { onDone(selected) })
                NtSearchField(query = query, onQueryChange = { query = it }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Text(
                    "${selected.size} dipilih" + (footer?.let { " · $it" } ?: ""),
                    fontSize = Nt.size.footnote, color = c.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 6.dp)
                )
                if (apps == null) {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.accent) }
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
                        itemsIndexed(shown, key = { _, a -> a.packageName }) { i, a ->
                            val on = a.packageName in selected
                            Row(
                                Modifier
                                    .groupedCell(i, shown.size, 68.dp)
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (a.icon != null) {
                                    Image(a.icon.asImageBitmap(), null, modifier = Modifier.size(36.dp).clip(Nt.shape.small))
                                } else {
                                    Spacer(Modifier.size(36.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(a.label, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                CheckCircle(on, onToggle = {
                                    selected = if (on) selected - a.packageName else selected + a.packageName
                                })
                            }
                        }
                        item { Spacer(Modifier.size(32.dp)) }
                    }
                }
            }
        }
    }
}

/**
 * v2.1: pilih suara: bawaan HP, nada dari HP (pemilih sistem), atau file lagu sendiri.
 * Hasil pemilih sistem datang lewat SoundPickBus dengan [target].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundPickerSheet(
    title: String,
    target: String,
    current: String?,
    kindLabel: String,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit
) {
    val c = Nt.colors
    val context = LocalContext.current
    val activity = context as? MainActivity
    DisposableEffect(Unit) { onDispose { SoundStore.stop() } }
    LaunchedEffect(target) {
        com.notara.app.sound.SoundPickBus.result.collect { pick ->
            if (pick != null && pick.target == target) {
                com.notara.app.sound.SoundPickBus.result.value = null
                onPick(pick.uri)
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                SheetHeader(title = title, onCancel = onDismiss, onConfirm = null, cancelText = "Tutup")
                NtSection(footer = "Sekarang: ${SoundStore.label(context, current)}. File lagu disalin ke Notara (maks 15 MB) dan dipakai sebagai $kindLabel.") {
                    NtRow("Bawaan HP", icon = Icons.Filled.NotificationsActive, iconColor = c.gray, trailing = {
                        if (current == null) Text("✓", color = c.accent, fontSize = Nt.size.body)
                    }) { onPick(null) }
                    SectionDivider(56.dp)
                    NtRow("Nada dari HP…", subtitle = "Nada dering & notifikasi bawaan", icon = Icons.Filled.MusicNote, iconColor = c.pink, chevron = true) {
                        activity?.launchRingtonePicker(target, current)
                    }
                    SectionDivider(56.dp)
                    NtRow("File lagu sendiri…", subtitle = "MP3, M4A, OGG, WAV", icon = Icons.Filled.LibraryMusic, iconColor = c.purple, chevron = true) {
                        activity?.launchAudioFilePicker(target)
                    }
                    SectionDivider(56.dp)
                    NtRow("Coba putar", icon = Icons.Filled.PlayArrow, iconColor = c.green) { SoundStore.play(context, current) }
                }
                SectionFooter("Di Android 8 ke atas, suara juga bisa diubah dari Pengaturan HP › Notifikasi Notara.")
            }
        }
    }
}
