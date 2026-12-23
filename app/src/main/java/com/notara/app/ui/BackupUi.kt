package com.notara.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.backup.AutoBackup
import com.notara.app.backup.BackupCounts
import com.notara.app.backup.BackupPrompt
import com.notara.app.backup.BackupReport
import com.notara.app.backup.MissingMedia
import com.notara.app.backup.fileSizeText
import com.notara.app.backup.missingText
import com.notara.app.ui.kit.ErrorState
import com.notara.app.ui.kit.GrowIndicator
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.StemProgress

/*
 * Tampilan backup. Aturannya: hasil selalu disebut apa adanya (lengkap, sebagian, atau gagal),
 * dan data di HP tidak disentuh sebelum isi backup terbukti utuh lalu dibandingkan di layar.
 */

private const val MIN_PASSWORD = 6
private val RowInset = 56.dp

// ------------------------------------------------------------------ halaman di Pengaturan

/** Isi halaman "Backup & pemulihan". [onCreateFile] membuka pemilih tempat simpan dengan nama itu. */
@Composable
fun BackupPage(vm: BackupViewModel, cloud: CloudViewModel, onPickFolder: () -> Unit, onCreateFile: (String) -> Unit, onPickRestore: () -> Unit) {
    val c = Nt.colors
    val state by vm.state.collectAsStateWithLifecycle()
    val job by vm.job.collectAsStateWithLifecycle()
    val busy = job is BackupJob.Running
    var passwordSheet by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var guide by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refresh() }

    val ready = state.treeUri != null && state.hasPassword
    val scheduled = ready && state.frequency != AutoBackup.Frequency.OFF

    Column {
        val drive by cloud.state.collectAsStateWithLifecycle()
        BackupStatus(drive.over(state), inDrive = drive.over(state) !== state)

        NtSection(header = "File backup", footer = "Memulihkan akan mengganti isi Notara di HP ini. Isi filenya diperiksa dan dibandingkan dulu.") {
            NtRow("Buat file backup", icon = Icons.Rounded.Save, subtitle = "Simpan di mana saja: HP, kartu SD, atau Drive", chevron = true, onClick = { creating = true })
            SectionDivider(RowInset)
            NtRow("Pulihkan dari file", icon = Icons.Rounded.Restore, chevron = true, onClick = onPickRestore)
        }

        CloudSection(cloud, vm) { passwordSheet = true }

        NtSection(
            header = "Backup otomatis ke folder",
            info = "Semua data termasuk foto, suara, dan stiker dikunci dengan kata sandi backup, lalu disimpan di folder pilihanmu. " +
                "${AutoBackup.KEEP_FILES} file terbaru disimpan, yang lebih lama dihapus.",
            footer = "Kata sandi yang lupa tidak bisa dipulihkan. Simpan juga di tempat lain."
        ) {
            if (!scheduled) {
                NtRow("Nyalakan backup otomatis", icon = Icons.Rounded.Schedule, iconColor = c.accent, subtitle = "Folder, kata sandi, jadwal. Selesai dalam satu lembar", chevron = true, onClick = { guide = true })
                SectionDivider(RowInset)
            }
            NtRow("Folder", icon = Icons.Rounded.FolderOpen, value = state.folderName ?: "Pilih", chevron = true, onClick = onPickFolder)
            SectionDivider(RowInset)
            NtRow("Kata sandi backup", icon = Icons.Rounded.Key, value = if (state.hasPassword) "Sudah diatur" else "Atur", chevron = true, onClick = { passwordSheet = true })
            if (ready) {
                SectionDivider(RowInset)
                MenuPickerRow(
                    title = "Jadwal", value = state.frequency.label, options = AutoBackup.Frequency.entries.map { it to it.label },
                    onPick = vm::setFrequency, icon = Icons.Rounded.Schedule
                )
                SectionDivider(RowInset)
                NtRow(
                    "Sertakan Tempat sampah", subtitle = "Catatan yang sudah dihapus ikut di file backup",
                    trailing = { NtSwitch(state.includeTrash, vm::setIncludeTrash) }
                )
                SectionDivider(RowInset)
                NtRow(
                    "Sertakan jurnal", subtitle = "Curhatan, suasana hati, foto, rekaman, dan surat. Berlaku juga untuk Google Drive",
                    trailing = { NtSwitch(state.includeJournal, vm::setIncludeJournal) }
                )
                SectionDivider()
                NtActionRow(if (busy) "Membuat backup…" else "Backup sekarang") { if (!busy) vm.runNow() }
            }
            if (state.treeUri != null || state.hasPassword) {
                SectionDivider()
                NtActionRow("Matikan dan lupakan", color = c.red) { confirmReset = true }
            }
        }
    }

    if (guide) BackupSetupSheet(vm, onPickFolder) { guide = false }
    if (creating) CreateBackupSheet(vm, onDismiss = { creating = false }) { name -> creating = false; onCreateFile(name) }
    if (passwordSheet) PasswordSheet(state.hasPassword, onDismiss = { passwordSheet = false }) { pw, done ->
        vm.setPassword(pw) { ok -> if (ok) passwordSheet = false; done(ok) }
    }
    if (confirmReset) NtAlert(
        title = "Matikan backup otomatis?",
        message = "Jadwal, folder, dan kata sandinya dilupakan. File yang sudah ada di folder tetap ada.",
        confirmText = "Matikan", destructive = true, onConfirm = vm::reset, onDismiss = { confirmReset = false }
    )
}

/** Satu kalimat jujur tentang backup terakhir. Dipakai di halaman backup dan daftar Pengaturan. */
@Composable
fun backupSummary(state: AutoBackup.State): Pair<String, Color> {
    val c = Nt.colors
    val time = Fmt.relativeDay(state.lastAt) + " " + Fmt.time(state.lastAt)
    return when {
        state.lastAt <= 0L -> "Belum pernah" to c.orange
        !state.lastOk -> "Gagal, $time" to c.red
        state.lastMissing != null -> "Sebagian, $time" to c.orange
        else -> "Lengkap, $time" to c.accent
    }
}

@Composable
private fun BackupStatus(state: AutoBackup.State, inDrive: Boolean) {
    val c = Nt.colors
    val (_, tint) = backupSummary(state)
    val icon: ImageVector
    val title: String
    val body: String
    when {
        state.lastAt <= 0L -> { icon = Icons.Rounded.CloudOff; title = "Belum ada backup"; body = "Isi Notara hanya ada di HP ini. Kalau HP hilang, semuanya ikut hilang." }
        !state.lastOk -> { icon = Icons.Rounded.ErrorOutline; title = "Backup terakhir gagal"; body = state.lastMessage ?: "Cek folder dan kata sandinya." }
        state.lastMissing != null -> { icon = Icons.Rounded.ErrorOutline; title = "Backup terakhir tidak lengkap"; body = "${state.lastMissing} tidak ikut karena filenya tidak bisa dibaca lagi. Sisanya tersimpan." }
        else -> { icon = Icons.Rounded.CheckCircle; title = "Backup terakhir lengkap"; body = if (inDrive) "Tersimpan di Google Drive, ukuran dan sidiknya cocok." else "Sudah dibuka lagi dan isinya cocok." }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 12.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(26.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Nt.text.own, color = c.label)
            if (state.lastAt > 0L) Text("${Fmt.relativeDay(state.lastAt)} pukul ${Fmt.time(state.lastAt)}", fontSize = Nt.size.callout, color = c.secondaryLabel)
            Text(body, fontSize = Nt.size.callout, color = c.secondaryLabel)
        }
    }
}

// ------------------------------------------------------------------ ajakan di Hari ini

/** Muncul di Hari ini selama data belum punya backup, atau saat backup terakhir gagal/tidak lengkap. */
@Composable
fun BackupPromptCard(kind: BackupPrompt.Kind, message: String?, onSetup: () -> Unit, onLater: () -> Unit) {
    val c = Nt.colors
    SlimCard(
        icon = if (kind == BackupPrompt.Kind.SETUP) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
        tint = if (kind == BackupPrompt.Kind.FAILED) c.red else c.orange,
        title = when (kind) {
            BackupPrompt.Kind.SETUP -> "Datamu belum punya backup"
            BackupPrompt.Kind.FAILED -> "Backup terakhir gagal"
            BackupPrompt.Kind.PARTIAL -> "Backup terakhir tidak lengkap"
        },
        message = when (kind) {
            BackupPrompt.Kind.SETUP -> "Kalau HP hilang, isi Notara ikut hilang"
            BackupPrompt.Kind.FAILED -> message ?: "Cek folder dan kata sandinya"
            BackupPrompt.Kind.PARTIAL -> "${message ?: "Sebagian media"} tidak ikut karena filenya tidak bisa dibaca"
        },
        action = when (kind) { BackupPrompt.Kind.SETUP -> "Atur sekarang"; BackupPrompt.Kind.FAILED -> "Perbaiki"; BackupPrompt.Kind.PARTIAL -> "Lihat" },
        onAction = onSetup, close = if (kind == BackupPrompt.Kind.PARTIAL) "Mengerti" else "Nanti", onClose = onLater
    )
}

// ------------------------------------------------------------------ menyiapkan backup otomatis

@Composable
fun BackupSetupSheet(vm: BackupViewModel, onPickFolder: () -> Unit, onDismiss: () -> Unit) {
    NtSheet(onDismissRequest = onDismiss) { BackupSetupContent(vm, onPickFolder, onDismiss) }
}

/** Isi panduan (terpisah dari lembarnya supaya bisa digambar di tes). */
@Composable
internal fun BackupSetupContent(vm: BackupViewModel, onPickFolder: () -> Unit, onDismiss: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    // Kata sandi sengaja tidak ikut disimpan ke state layar (remember, bukan rememberSaveable).
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var frequency by rememberSaveable { mutableStateOf(state.frequency.takeIf { it != AutoBackup.Frequency.OFF } ?: AutoBackup.Frequency.DAILY) }
    val hasFolder = state.treeUri != null
    val ok = state.hasPassword || passwordHint(first, second) == null && second.isNotEmpty()

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
        SheetHeader("Backup otomatis", confirmText = "Nyalakan", confirmEnabled = hasFolder && ok, onCancel = onDismiss) {
            // Hasilnya (lengkap, sebagian, gagal) tampil di lembar hasil.
            vm.finishSetup(first.takeIf { !state.hasPassword }, frequency)
            onDismiss()
        }
        NtSection(
            header = "Disimpan di mana",
            footer = "Folder di HP aman kalau Notara terhapus, tapi hilang bersama HP-nya. Kartu SD atau folder yang tersinkron lebih aman."
        ) {
            NtRow(
                if (hasFolder) state.folderName ?: "Folder terpilih" else "Pilih folder", icon = Icons.Rounded.FolderOpen,
                value = if (hasFolder) "Ganti" else null, chevron = true, onClick = onPickFolder
            )
        }
        NtSection(
            header = "Dikunci dengan apa",
            footer = if (state.hasPassword) null else "Minimal $MIN_PASSWORD karakter. Kalau lupa, backup tidak bisa dibuka oleh siapa pun, termasuk Notara."
        ) {
            if (state.hasPassword) NtRow("Kata sandi sudah diatur", icon = Icons.Rounded.Key)
            else PasswordPair(first, { first = it }, second, { second = it })
        }
        PasswordHint(if (state.hasPassword) null else passwordHint(first, second))
        NtSection(header = "Seberapa sering") {
            MenuPickerRow(
                title = "Jadwal", value = frequency.label,
                options = AutoBackup.Frequency.entries.filter { it != AutoBackup.Frequency.OFF }.map { it to it.label },
                onPick = { frequency = it }, icon = Icons.Rounded.Schedule
            )
        }
    }
}

@Composable
private fun PasswordSheet(hasPassword: Boolean, onDismiss: () -> Unit, onSave: (String, (Boolean) -> Unit) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader(
                if (hasPassword) "Ganti kata sandi" else "Kata sandi backup", confirmText = if (busy) "Menyimpan…" else "Simpan",
                confirmEnabled = !busy && second.isNotEmpty() && passwordHint(first, second) == null, onCancel = onDismiss
            ) { busy = true; failed = false; onSave(first) { ok -> busy = false; failed = !ok } }
            NtSection(
                footer = "Minimal $MIN_PASSWORD karakter. Dibutuhkan untuk memulihkan di HP ini atau HP baru, dan tidak bisa dipulihkan kalau lupa." +
                    if (hasPassword) " File backup lama tetap memakai kata sandi lamanya." else ""
            ) { PasswordPair(first, { first = it }, second, { second = it }) }
            PasswordHint(if (failed) "Kata sandi gagal disimpan. Coba sekali lagi." else passwordHint(first, second))
        }
    }
}

private fun passwordHint(first: String, second: String): String? = when {
    first.isNotEmpty() && first.length < MIN_PASSWORD -> "Masih terlalu pendek, minimal $MIN_PASSWORD karakter."
    second.isNotEmpty() && first != second -> "Dua kata sandi itu belum sama."
    else -> null
}

@Composable
private fun PasswordHint(text: String?) {
    AnimatedVisibility(text != null) {
        Text(text.orEmpty(), fontSize = Nt.size.footnote, color = Nt.colors.red, modifier = Modifier.padding(start = Nt.space.page, end = Nt.space.page, top = 8.dp))
    }
}

@Composable
private fun ColumnScope.PasswordPair(first: String, onFirst: (String) -> Unit, second: String, onSecond: (String) -> Unit) {
    PasswordField(first, onFirst, "Kata sandi baru")
    SectionDivider()
    PasswordField(second, onSecond, "Tulis sekali lagi")
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, placeholder: String) {
    val c = Nt.colors
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) Text(placeholder, fontSize = Nt.size.body, color = c.tertiaryLabel)
        BasicTextField(
            value = value, onValueChange = { onChange(it.take(64)) }, singleLine = true,
            textStyle = TextStyle(fontFamily = Nt.font.sans, fontSize = Nt.size.body, color = c.label), cursorBrush = SolidColor(c.accent),
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ------------------------------------------------------------------ membuat file backup

@Composable
private fun CreateBackupSheet(vm: BackupViewModel, onDismiss: () -> Unit, onPickPlace: (String) -> Unit) {
    NtSheet(onDismissRequest = onDismiss) { CreateBackupContent(vm, onPickPlace) }
}

@Composable
internal fun CreateBackupContent(vm: BackupViewModel, onPickPlace: (String) -> Unit) {
    val c = Nt.colors
    val state by vm.state.collectAsStateWithLifecycle()
    val estimate by vm.estimate.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadEstimate() }
    var encrypted by rememberSaveable { mutableStateOf(true) }
    var trash by rememberSaveable { mutableStateOf(state.includeTrash) }
    var journal by rememberSaveable { mutableStateOf(state.includeJournal) }
    var useSaved by rememberSaveable { mutableStateOf(true) }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val saved = state.hasPassword && useSaved
    val ok = !encrypted || saved || second.isNotEmpty() && passwordHint(first, second) == null

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 28.dp)) {
        SheetTitle("Buat file backup")
        Column(Modifier.padding(horizontal = Nt.space.sheet, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FormatOption(encrypted, "Terkunci kata sandi", "Hanya bisa dibuka dengan kata sandinya. Aman disimpan di Drive atau dikirim.", Icons.Rounded.Lock) { encrypted = true }
            FormatOption(!encrypted, "JSON biasa", "Siapa pun yang memegang filenya bisa membaca isinya. Catatan rahasia tetap terkunci PIN-nya.", null) { encrypted = false }
        }
        if (encrypted) NtSection(footer = if (saved) null else "Minimal $MIN_PASSWORD karakter. Tanpa kata sandi ini filenya tidak bisa dibuka lagi.") {
            if (state.hasPassword) {
                NtRow("Pakai kata sandi backup yang ada", trailing = { NtSwitch(useSaved, { useSaved = it }) })
                if (!useSaved) SectionDivider()
            }
            if (!saved) PasswordPair(first, { first = it }, second, { second = it })
        }
        PasswordHint(if (encrypted && !saved) passwordHint(first, second) else null)

        NtSection {
            val n = estimate?.trashNotes ?: 0
            NtRow(
                "Sertakan Tempat sampah",
                subtitle = when { n == 0 -> "Sekarang kosong"; trash -> "$n catatan yang sudah dihapus ikut di file ini"; else -> "$n catatan yang sudah dihapus tidak ikut" },
                trailing = { NtSwitch(trash, { trash = it }) }
            )
            SectionDivider()
            NtRow(
                "Sertakan jurnal", subtitle = if (journal) "Curhatan, suasana hati, dan surat ikut di file ini" else "Tidak ada bagian jurnal di file ini",
                trailing = { NtSwitch(journal, { journal = it }) }
            )
        }
        val e = estimate
        Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 14.dp)) {
            if (e == null) Text("Menghitung isinya…", fontSize = Nt.size.callout, color = c.secondaryLabel)
            else {
                val size = if (encrypted) e.sealedBytes(trash, journal) else e.jsonBytes(trash, journal)
                Text("Sekitar ${fileSizeText(size)}", style = Nt.text.amount, fontSize = Nt.size.heading, color = c.label)
                Text(countsLine(e.counts, trash, journal), fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
                if (e.lost.isNotEmpty()) Text(
                    "${missingText(e.lost)} sudah tidak ada filenya di HP ini, jadi tidak bisa ikut.",
                    fontSize = Nt.size.callout, color = c.orange, modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        NtFilledButton("Pilih tempat simpan", Modifier.fillMaxWidth().padding(horizontal = Nt.space.page), enabled = ok) {
            onPickPlace(vm.prepareFile(encrypted, trash, journal, first.takeIf { encrypted && !saved }))
        }
    }
}

private fun countsLine(counts: BackupCounts, withTrash: Boolean, withJournal: Boolean): String =
    counts.shown.filter { (withTrash || it.first != BackupCounts.TRASH) && (withJournal || it.first !in BackupCounts.JOURNAL) }.joinToString(", ") { "${it.second} ${it.first.replaceFirstChar(Char::lowercase)}" }

@Composable
private fun FormatOption(selected: Boolean, title: String, body: String, icon: ImageVector?, onClick: () -> Unit) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().clip(Nt.shape.large).background(if (selected) c.accentWash else Color.Transparent)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) c.accent else c.separator, Nt.shape.large)
            .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(16.dp)
    ) {
        Box(Modifier.padding(top = 2.dp).size(20.dp).border(1.6.dp, if (selected) c.accent else c.tertiaryLabel, CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(c.accent))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label)
                if (icon != null) { Spacer(Modifier.width(6.dp)); Icon(icon, null, tint = c.accent, modifier = Modifier.size(16.dp)) }
            }
            Text(body, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

// ------------------------------------------------------------------ hasil backup & pemulihan

/** Lembar yang bisa muncul di atas layar mana pun: jalannya backup, hasilnya, dan pemulihan. */
@Composable
fun BackupHost(vm: BackupViewModel) {
    val job by vm.job.collectAsStateWithLifecycle()
    val restore by vm.restore.collectAsStateWithLifecycle()
    if (job != BackupJob.Idle) {
        val running = job is BackupJob.Running
        NtSheet(onDismissRequest = vm::clearJob, dismissable = !running) { BackupJobContent(job, onRetry = null, onClose = vm::clearJob) }
    }
    if (restore != RestoreJob.Idle) {
        val locked = restore is RestoreJob.Checking || restore is RestoreJob.Applying
        NtSheet(onDismissRequest = vm::closeRestore, dismissable = !locked) {
            RestoreContent(restore, onPassword = vm::tryPassword, onApply = vm::applyRestore, onClose = vm::closeRestore)
        }
    }
}

@Composable
internal fun BackupJobContent(job: BackupJob, onRetry: (() -> Unit)?, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
        when (job) {
            BackupJob.Idle -> Unit
            is BackupJob.Running -> Working("Membuat backup", "Biarkan Notara terbuka sampai selesai.", job.progress)
            is BackupJob.Failed -> {
                ErrorState("Backup gagal", "${job.message}. Tidak ada file setengah jadi yang disisakan.")
                CloseButton(onClose)
            }
            is BackupJob.Done -> BackupResult(job.report, onClose)
        }
    }
}

@Composable
private fun BackupResult(r: BackupReport, onClose: () -> Unit) {
    val c = Nt.colors
    ResultHead(
        if (r.complete) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, if (r.complete) c.accent else c.orange,
        if (r.complete) "Backup lengkap" else "Backup sebagian",
        if (r.complete) "Semua data tersimpan." + if (r.verified) " Filenya sudah dibuka lagi dan isinya cocok." else " Filenya belum bisa diperiksa ulang karena penyimpanannya tidak mengizinkan."
        else "${missingText(r.missing).replaceFirstChar(Char::uppercase)} tidak ikut karena filenya tidak bisa dibaca. Data lainnya tersimpan."
    )
    if (!r.complete) MissingList(r.missing)
    NtSection(footer = if (r.encrypted) null else "File ini tidak dikunci. Jangan taruh di tempat yang bisa dibuka orang lain.") {
        NtRow(r.fileName, value = fileSizeText(r.fileBytes))
        CountRows(r.counts)
        if (!r.trashIncluded) { SectionDivider(); NtRow("Tempat sampah", value = "Tidak disertakan") }
        if (!r.journalIncluded) { SectionDivider(); NtRow("Jurnal", value = "Tidak disertakan") }
    }
    CloseButton(onClose)
}

@Composable
private fun MissingList(missing: List<MissingMedia>) {
    val shown = missing.take(6)
    NtSection(header = "Yang tidak ikut", footer = if (missing.size > shown.size) "dan ${missing.size - shown.size} lainnya" else null) {
        shown.forEachIndexed { i, m ->
            if (i > 0) SectionDivider()
            NtRow(m.owner.ifBlank { "Tanpa judul" }, value = m.kind.label)
        }
    }
}

@Composable
private fun CountRows(counts: BackupCounts) {
    counts.shown.forEach { (label, n) -> SectionDivider(); NtRow(label, value = n.toString()) }
}

@Composable
internal fun RestoreContent(job: RestoreJob, onPassword: (String) -> Unit, onApply: () -> Unit, onClose: () -> Unit) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 28.dp)) {
        when (job) {
            RestoreJob.Idle -> Unit
            is RestoreJob.Checking -> Working("Memeriksa backup", "Seluruh isi file dibaca dulu. Data di HP belum disentuh.", job.progress)
            is RestoreJob.NeedsPassword -> {
                var password by remember { mutableStateOf("") }
                SheetTitle("Backup ini terkunci", "Masukkan kata sandi yang dipakai saat backup dibuat.")
                NtSection { PasswordField(password, { password = it }, "Kata sandi") }
                PasswordHint(if (job.wrong && password.isEmpty()) "Kata sandinya tidak cocok." else null)
                Spacer(Modifier.height(18.dp))
                NtFilledButton("Buka", Modifier.fillMaxWidth().padding(horizontal = Nt.space.page), enabled = password.isNotEmpty()) { onPassword(password); password = "" }
            }
            is RestoreJob.Ready -> {
                val b = job.contents
                SheetTitle(
                    "Ganti isi Notara?",
                    (if (b.at > 0L) "Backup ini dibuat ${Fmt.fullDate(b.at)} pukul ${Fmt.time(b.at)}. " else "") +
                        "Isinya utuh. Semua yang ada di HP sekarang akan diganti dengan isi backup."
                )
                CompareTable(b.counts, job.current)
                if (b.missing.isNotEmpty()) Text(
                    "${missingText(b.missing).replaceFirstChar(Char::uppercase)} memang tidak ada di backup ini sejak dibuat.",
                    fontSize = Nt.size.callout, color = c.orange, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 8.dp)
                )
                Spacer(Modifier.height(14.dp))
                NtFilledButton("Ganti dengan backup ini", Modifier.fillMaxWidth().padding(horizontal = Nt.space.page), color = c.red, onClick = onApply)
                Spacer(Modifier.height(8.dp))
                NtFilledButton("Batal", Modifier.fillMaxWidth().padding(horizontal = Nt.space.page), color = c.secondaryLabel, quiet = true, onClick = onClose)
            }
            RestoreJob.Applying -> Working("Memulihkan", "Kalau prosesnya terputus, data lama yang dipakai kembali.", null)
            is RestoreJob.Done -> {
                ResultHead(Icons.Rounded.CheckCircle, c.accent, "Selesai dipulihkan", "Pengingat dan jadwalnya sudah dipasang lagi.")
                NtSection { job.counts.shown.forEachIndexed { i, (label, n) -> if (i > 0) SectionDivider(); NtRow(label, value = n.toString()) } }
                CloseButton(onClose)
            }
            is RestoreJob.Failed -> { ErrorState("Tidak dipulihkan", job.message + "."); CloseButton(onClose) }
        }
    }
}

/** Isi backup berdampingan dengan isi HP. Yang akan berkurang ditandai. */
@Composable
private fun CompareTable(backup: BackupCounts, current: BackupCounts) {
    val c = Nt.colors
    val labels = (backup.items + current.items).map { it.first }.distinct().filter { backup[it] > 0 || current[it] > 0 }
    NtSection {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Spacer(Modifier.weight(1f))
            Text("Backup", fontSize = Nt.size.caption, color = c.secondaryLabel, modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text("Di HP", fontSize = Nt.size.caption, color = c.secondaryLabel, modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        labels.forEach { label ->
            SectionDivider()
            val less = backup[label] < current[label]
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = Nt.size.callout, color = c.label, modifier = Modifier.weight(1f))
                Text(
                    "${backup[label]}", style = Nt.text.number, fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold,
                    color = if (less) c.orange else c.label, modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
                Text(
                    "${current[label]}", style = Nt.text.number, fontSize = Nt.size.callout, color = c.secondaryLabel,
                    modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun Working(title: String, message: String, progress: Float?) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GrowIndicator()
            Spacer(Modifier.width(12.dp))
            Text(title, style = Nt.text.own, color = c.label, modifier = Modifier.weight(1f))
            if (progress != null) Text("${(progress * 100).toInt()}%", style = Nt.text.number, fontSize = Nt.size.callout, color = c.secondaryLabel)
        }
        Spacer(Modifier.height(14.dp))
        if (progress != null) StemProgress(progress, description = "$title ${(progress * 100).toInt()} persen")
        Text(message, fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun ResultHead(icon: ImageVector, tint: Color, title: String, message: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 12.dp)) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, color = Nt.colors.label)
        Text(message, fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    Spacer(Modifier.height(18.dp))
    NtFilledButton("Selesai", Modifier.fillMaxWidth().padding(horizontal = Nt.space.page), onClick = onClose)
}
