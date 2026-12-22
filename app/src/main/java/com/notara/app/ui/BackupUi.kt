package com.notara.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.backup.AutoBackup
import com.notara.app.backup.BackupPrompt
import com.notara.app.ui.ios.InSheet
import com.notara.app.ui.ios.IosActionRow
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.IosRow
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.SectionDivider
import com.notara.app.ui.ios.SheetHeader

/*
 * v1.6: tampilan backup otomatis terenkripsi (Pengaturan › Backup otomatis)
 * dan dialog kata sandi saat mengimport file backup terenkripsi.
 */

private const val MIN_PASSWORD = 6

@Composable
fun AutoBackupSection(vm: AppViewModel, onPickFolder: () -> Unit) {
    val c = Ios.colors
    val context = LocalContext.current
    val state by vm.backupState.collectAsStateWithLifecycle()
    val busy by vm.backupBusy.collectAsStateWithLifecycle()
    var passwordSheet by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.refreshBackupState() }

    val ready = state.treeUri != null && state.hasPassword
    val footer = buildString {
        append("Backup berisi semua data termasuk foto, dikunci dengan kata sandi backup, dan disimpan di folder pilihanmu (HP, kartu SD, atau penyimpanan lain yang muncul di pemilih folder). ")
        append("${AutoBackup.KEEP_FILES} file terbaru disimpan. Untuk memulihkan, pakai Import backup lalu masukkan kata sandinya. ")
        append("Kata sandi yang lupa tidak bisa dipulihkan.")
        if (state.lastAt > 0L) {
            append("\n\nTerakhir: ")
            append(Fmt.relativeDay(state.lastAt)).append(" ").append(Fmt.time(state.lastAt))
            append(if (state.lastOk) " · berhasil" else " · gagal")
            if (!state.lastOk && state.lastMessage != null) append(". ").append(state.lastMessage)
        }
    }

    IosSection(header = "Backup otomatis", footer = footer) {
        if (!ready || state.frequency == AutoBackup.Frequency.OFF) {
            IosRow(
                title = "Nyalakan backup otomatis",
                subtitle = "Belum jalan. Dipandu langkah demi langkah",
                icon = Icons.Filled.Backup,
                iconColor = c.accent,
                chevron = true,
                onClick = { guide = true }
            )
            SectionDivider(56.dp)
        }
        IosRow(
            title = "Folder",
            icon = Icons.Filled.Folder,
            iconColor = c.blue,
            value = state.folderName ?: "Pilih",
            chevron = true,
            onClick = onPickFolder
        )
        SectionDivider(56.dp)
        IosRow(
            title = "Kata sandi backup",
            icon = Icons.Filled.Key,
            iconColor = c.orange,
            value = if (state.hasPassword) "Sudah diatur" else "Atur",
            chevron = true,
            onClick = { passwordSheet = true }
        )
        SectionDivider(56.dp)
        MenuPickerRow(
            title = "Jadwal",
            value = state.frequency.label,
            options = AutoBackup.Frequency.entries.map { it to it.label },
            onPick = { vm.setBackupFrequency(it) },
            icon = Icons.Filled.Schedule,
            iconColor = c.purple
        )
        SectionDivider(56.dp)
        IosRow(
            title = if (busy) "Membuat backup…" else "Backup sekarang",
            icon = Icons.Filled.Backup,
            iconColor = c.green,
            enabled = ready && !busy,
            subtitle = if (!ready) "Pilih folder dan atur kata sandi dulu" else null,
            onClick = {
                vm.runBackupNow { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            }
        )
        if (state.treeUri != null || state.hasPassword) {
            SectionDivider()
            IosActionRow("Matikan & lupakan pengaturan backup", color = c.red) { confirmReset = true }
        }
    }

    if (guide) BackupSetupSheet(vm, onPickFolder) { guide = false }

    if (passwordSheet) {
        BackupPasswordSheet(
            hasPassword = state.hasPassword,
            busy = busy,
            onDismiss = { passwordSheet = false },
            onSave = { pw ->
                vm.setBackupPassword(pw) { msg ->
                    passwordSheet = false
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (confirmReset) {
        IosAlert(
            title = "Matikan backup otomatis?",
            message = "Jadwal, folder, dan kata sandi backup dilupakan. File backup yang sudah ada di folder tidak dihapus.",
            confirmText = "Matikan",
            destructive = true,
            onConfirm = { vm.resetBackup() },
            onDismiss = { confirmReset = false }
        )
    }
}

/** v2.6: ajakan di Hari ini selama data belum punya backup, atau saat backup terakhir gagal. */
@Composable
fun BackupPromptCard(kind: BackupPrompt.Kind, message: String?, onSetup: () -> Unit, onLater: () -> Unit) {
    val c = Ios.colors
    val failed = kind == BackupPrompt.Kind.FAILED
    IosSection {
        IosRow(
            title = if (failed) "Backup terakhir gagal" else "Datamu belum punya backup",
            subtitle = if (failed) message ?: "Cek folder dan kata sandinya"
            else "Kalau HP hilang atau rusak, isi Notara ikut hilang",
            icon = Icons.Filled.Backup,
            iconColor = if (failed) c.red else c.orange,
            onClick = onSetup
        )
        SectionDivider()
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f)) { IosActionRow("Nanti", color = c.secondaryLabel, centered = true) { onLater() } }
            Box(Modifier.weight(1f)) { IosActionRow(if (failed) "Perbaiki" else "Atur sekarang", color = c.accent, centered = true) { onSetup() } }
        }
    }
}

/**
 * v2.6: panduan backup satu lembar: folder, kata sandi, jadwal, lalu backup pertama langsung
 * dibuat. Kata sandi selalu dari pengguna; tidak ada backup tanpa kunci.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupSetupSheet(vm: AppViewModel, onPickFolder: () -> Unit, onDismiss: () -> Unit) {
    val c = Ios.colors
    val context = LocalContext.current
    val state by vm.backupState.collectAsStateWithLifecycle()
    val busy by vm.backupBusy.collectAsStateWithLifecycle()
    // Kata sandi sengaja tidak ikut disimpan ke state layar (remember, bukan rememberSaveable).
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var frequency by rememberSaveable {
        mutableStateOf(state.frequency.takeIf { it != AutoBackup.Frequency.OFF } ?: AutoBackup.Frequency.DAILY)
    }
    var error by remember { mutableStateOf<String?>(null) }
    val hasFolder = state.treeUri != null
    val passwordOk = state.hasPassword || (first.length >= MIN_PASSWORD && first == second)

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = "Backup Otomatis",
                    confirmText = if (busy) "Membuat…" else "Nyalakan",
                    confirmEnabled = hasFolder && passwordOk && !busy,
                    onCancel = { if (!busy) onDismiss() },
                    onConfirm = {
                        error = null
                        vm.finishBackupSetup(first.takeIf { !state.hasPassword }, frequency) { ok, message ->
                            if (ok) {
                                Toast.makeText(context, "Backup otomatis nyala. Backup pertama sudah tersimpan.", Toast.LENGTH_LONG).show()
                                onDismiss()
                            } else error = message
                        }
                    }
                )
                IosSection(
                    header = "1. Pilih folder",
                    footer = "Folder di HP ini aman kalau Notara terhapus, tapi ikut hilang kalau HP-nya hilang. Lebih aman pilih kartu SD, atau sesekali salin file backup terbaru ke Google Drive atau laptop."
                ) {
                    IosRow(
                        title = if (hasFolder) state.folderName ?: "Folder terpilih" else "Pilih folder",
                        icon = Icons.Filled.Folder,
                        iconColor = if (hasFolder) c.green else c.blue,
                        value = if (hasFolder) "Ganti" else null,
                        chevron = true,
                        enabled = !busy,
                        onClick = onPickFolder
                    )
                }
                IosSection(
                    header = "2. Buat kata sandi",
                    footer = if (state.hasPassword) "Mau ganti? Lewat Pengaturan, bagian Backup otomatis."
                    else "Minimal $MIN_PASSWORD karakter. Simpan di tempat aman: tanpa kata sandi ini backup tidak bisa dibuka, dan kalau lupa tidak bisa dipulihkan."
                ) {
                    if (state.hasPassword) {
                        IosRow(title = "Sudah diatur", icon = Icons.Filled.Key, iconColor = c.green)
                    } else {
                        PasswordField(first, { first = it.take(64) }, "Kata sandi baru")
                        SectionDivider()
                        PasswordField(second, { second = it.take(64) }, "Ulangi kata sandi")
                    }
                }
                val hint = when {
                    error != null -> error
                    state.hasPassword -> null
                    first.isNotEmpty() && first.length < MIN_PASSWORD -> "Kata sandi terlalu pendek."
                    second.isNotEmpty() && first != second -> "Kata sandi tidak sama."
                    else -> null
                }
                if (hint != null) {
                    Text(hint, fontSize = 13.sp, color = c.red, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 8.dp))
                }
                IosSection(
                    header = "3. Pilih jadwal",
                    footer = "Setelah ini semuanya jalan sendiri. ${AutoBackup.KEEP_FILES} file terbaru disimpan."
                ) {
                    MenuPickerRow(
                        title = "Jadwal",
                        value = frequency.label,
                        options = AutoBackup.Frequency.entries.filter { it != AutoBackup.Frequency.OFF }.map { it to it.label },
                        onPick = { frequency = it },
                        icon = Icons.Filled.Schedule,
                        iconColor = c.purple
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupPasswordSheet(
    hasPassword: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val c = Ios.colors
    var first by rememberSaveable { mutableStateOf("") }
    var second by rememberSaveable { mutableStateOf("") }
    val longEnough = first.length >= MIN_PASSWORD
    val same = first == second
    val valid = longEnough && same && !busy

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = if (hasPassword) "Ganti Kata Sandi" else "Kata Sandi Backup",
                    confirmText = if (busy) "Menyimpan…" else "Simpan",
                    confirmEnabled = valid,
                    onCancel = onDismiss,
                    onConfirm = { onSave(first) }
                )
                IosSection(
                    footer = buildString {
                        append("Minimal $MIN_PASSWORD karakter. Kata sandi ini dibutuhkan untuk memulihkan backup di HP ini atau HP baru, dan tidak bisa dipulihkan kalau lupa. ")
                        if (hasPassword) append("Backup lama tetap memakai kata sandi lamanya.")
                    }
                ) {
                    PasswordField(first, { first = it.take(64) }, "Kata sandi baru")
                    SectionDivider()
                    PasswordField(second, { second = it.take(64) }, "Ulangi kata sandi")
                }
                val hint = when {
                    first.isNotEmpty() && !longEnough -> "Kata sandi terlalu pendek."
                    second.isNotEmpty() && !same -> "Kata sandi tidak sama."
                    else -> null
                }
                if (hint != null) {
                    Text(hint, fontSize = 13.sp, color = c.red, modifier = Modifier.padding(start = 32.dp, top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, placeholder: String) {
    val c = Ios.colors
    Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (value.isEmpty()) Text(placeholder, fontSize = 17.sp, color = c.tertiaryLabel)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 17.sp, color = c.label),
            cursorBrush = SolidColor(c.accent),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Dialog kata sandi untuk import file backup terenkripsi. Bila file dibuat di
 * HP ini dengan kata sandi yang sama, langsung dibuka tanpa bertanya.
 */
@Composable
fun EncryptedImportDialog(vm: AppViewModel) {
    val c = Ios.colors
    val context = LocalContext.current
    val busy by vm.importBusy.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var askPassword by remember { mutableStateOf(false) }

    fun handle(message: String?, wrongPassword: Boolean) {
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        } else {
            askPassword = true
            wrong = wrongPassword
        }
    }

    // Coba kunci tersimpan dulu.
    LaunchedEffect(Unit) { vm.importEncrypted(null, ::handle) }

    if (!askPassword) return

    AlertDialog(
        onDismissRequest = { if (!busy) vm.cancelEncryptedImport() },
        containerColor = c.elevated,
        shape = RoundedCornerShape(16.dp),
        title = { Text("Backup terenkripsi", color = c.label, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Text(
                    "Masukkan kata sandi backup. Semua data saat ini akan diganti isi backup.",
                    fontSize = 14.sp,
                    color = c.label
                )
                Spacer(Modifier.height(12.dp))
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(c.fill)) {
                    PasswordField(password, { password = it.take(64); wrong = false }, "Kata sandi")
                }
                if (wrong) {
                    Text("Kata sandi salah.", fontSize = 13.sp, color = c.red, modifier = Modifier.padding(top = 6.dp))
                }
                if (busy) {
                    Text("Membuka backup…", fontSize = 13.sp, color = c.secondaryLabel, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.importEncrypted(password, ::handle) },
                enabled = password.isNotEmpty() && !busy
            ) {
                Text(
                    "Pulihkan",
                    color = if (password.isNotEmpty() && !busy) c.red else c.tertiaryLabel,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { vm.cancelEncryptedImport() }, enabled = !busy) {
                Text("Batal", color = c.accent)
            }
        }
    )
}

