package com.notara.app.ui

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.backup.AutoBackup
import com.notara.app.backup.fileSizeText
import com.notara.app.cloud.CloudBackup
import com.notara.app.cloud.CloudFile
import com.notara.app.cloud.CloudQuota
import com.notara.app.cloud.GoogleAccess
import com.notara.app.ui.kit.GrowIndicator
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.StemProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pekerjaan Drive yang sedang jalan. */
sealed interface CloudJob {
    data object Idle : CloudJob
    data object Connecting : CloudJob
    class Uploading(val progress: Float) : CloudJob
    class Downloading(val progress: Float) : CloudJob
    class Failed(val message: String) : CloudJob
}

/** v3.0: akun Google dan backup Drive. Tidak menyentuh jaringan sebelum pengguna menekan tombolnya. */
class CloudViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()
    val configured = GoogleAccess.configured(app)

    private val _state = MutableStateFlow(CloudBackup.State())
    val state: StateFlow<CloudBackup.State> = _state
    private val _job = MutableStateFlow<CloudJob>(CloudJob.Idle)
    val job: StateFlow<CloudJob> = _job
    /** null = belum dimuat. */
    val versions = MutableStateFlow<List<CloudFile>?>(null)
    val quota = MutableStateFlow<CloudQuota?>(null)
    val listError = MutableStateFlow<String?>(null)
    /** Layar persetujuan Google yang harus dibuka. */
    val consent = MutableStateFlow<android.app.PendingIntent?>(null)

    init { refresh() }

    fun refresh() { viewModelScope.launch { _state.value = withContext(Dispatchers.IO) { CloudBackup.state(context) } } }
    private fun change(block: () -> Unit) { viewModelScope.launch { withContext(Dispatchers.IO) { block() }; refresh() } }
    fun setFrequency(f: AutoBackup.Frequency) = change { CloudBackup.setFrequency(context, f) }
    fun setWifiOnly(on: Boolean) = change { CloudBackup.setWifiOnly(context, on) }
    fun setKeep(n: Int) = change { CloudBackup.setKeep(context, n) }
    fun clearJob() { if (_job.value is CloudJob.Failed) _job.value = CloudJob.Idle }

    /** Hasil [block] dijalankan setelah pekerjaannya dianggap selesai, jadi boleh memulai yang berikutnya. */
    private fun work(start: CloudJob, block: suspend () -> (() -> Unit)?) {
        if (_job.value !is CloudJob.Idle && _job.value !is CloudJob.Failed) return
        _job.value = start
        viewModelScope.launch(NonCancellable) {
            var next: (() -> Unit)? = null
            _job.value = try { next = block(); CloudJob.Idle } catch (e: GoogleAccess.Cancelled) { CloudJob.Idle } catch (e: Throwable) {
                CrashReporter.logError(context, "Google Drive", e); CloudJob.Failed(CloudBackup.friendly(e))
            }
            refresh()
            next?.invoke()
        }
    }

    /** Masuk saja: nama dan email. Izin Drive diminta terpisah lewat [askDrive]. */
    fun signIn(activity: Activity, then: (GoogleAccess.Person) -> Unit = {}) = work(CloudJob.Connecting) {
        val who = GoogleAccess.signIn(activity)
        withContext(Dispatchers.IO) { CloudBackup.signedIn(context, who) }
        val next: () -> Unit = { then(who) }
        next
    }

    fun askDrive(then: () -> Unit = {}) = work(CloudJob.Connecting) {
        val email = withContext(Dispatchers.IO) { CloudBackup.state(context).email } ?: error("Belum masuk ke akun Google")
        when (val g = withContext(Dispatchers.IO) { CloudBackup.grant(context, email) }) {
            is GoogleAccess.Grant.Ask -> { afterConsent = then; consent.value = g.intent; null }
            is GoogleAccess.Grant.Token -> { withContext(Dispatchers.IO) { CloudBackup.driveGranted(context) }; then }
        }
    }

    private var afterConsent: () -> Unit = {}
    fun consentAnswered(data: android.content.Intent?) {
        consent.value = null
        if (GoogleAccess.granted(context, data) != null) { change { CloudBackup.driveGranted(context) }; afterConsent() }
        else _job.value = CloudJob.Failed("Izin Drive belum diberikan, jadi backup Drive belum menyala. Notara tetap jalan seperti biasa")
        afterConsent = {}
    }

    fun backupNow() = work(CloudJob.Uploading(0f)) {
        CloudBackup.run(context, manual = true) { p -> step(p) { CloudJob.Uploading(it) } }.getOrThrow()
        loadVersions()
        null
    }

    private fun step(p: Float, make: (Float) -> CloudJob) {
        val old = when (val j = _job.value) { is CloudJob.Uploading -> j.progress; is CloudJob.Downloading -> j.progress; else -> return }
        if (p - old >= 0.01f) _job.value = make(p.coerceAtMost(1f))
    }

    suspend fun loadVersions() {
        listError.value = null
        runCatching { CloudBackup.drive(context) { it.list() to runCatching { it.quota() }.getOrNull() } }
            .onSuccess { versions.value = it.first; quota.value = it.second }.onFailure { listError.value = CloudBackup.friendly(it) }
    }

    fun delete(f: CloudFile) = work(CloudJob.Connecting) { CloudBackup.drive(context) { it.delete(f.id) }; loadVersions(); null }

    /** Unduh lalu serahkan ke pemulih backup, yang memeriksa isinya sebelum menyentuh data. */
    fun restore(f: CloudFile, onReady: (Uri) -> Unit) = work(CloudJob.Downloading(0f)) {
        val file = CloudBackup.download(context, f) { p -> step(p) { CloudJob.Downloading(it) } }
        val ready: () -> Unit = { onReady(Uri.fromFile(file)) }
        ready
    }

    fun disconnect(deleteFiles: Boolean) = work(CloudJob.Connecting) { CloudBackup.disconnect(context, deleteFiles); versions.value = null; quota.value = null; null }

    fun metered() = CloudBackup.metered(context)
}

/** Membuka layar persetujuan Google saat diminta [CloudViewModel]. */
@Composable
fun ConsentHost(vm: CloudViewModel) {
    val ask by vm.consent.collectAsStateWithLifecycle()
    val launcher: ActivityResultLauncher<IntentSenderRequest> = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.consentAnswered(it.data) }
    LaunchedEffect(ask) { ask?.let { launcher.launch(IntentSenderRequest.Builder(it.intentSender).build()) } }
}

/** Bagian Google Drive di halaman Backup. */
@Composable
fun CloudSection(vm: CloudViewModel, backupVm: BackupViewModel, onNeedPassword: () -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val job by vm.job.collectAsStateWithLifecycle()
    val backup by backupVm.state.collectAsStateWithLifecycle()
    var showVersions by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var overData by rememberSaveable { mutableStateOf(false) }
    val busy = job !is CloudJob.Idle && job !is CloudJob.Failed

    if (!vm.configured) {
        NtSection(header = "Google Drive") {
            NtRow("Belum tersedia di versi ini", icon = Icons.Rounded.CloudOff, subtitle = "Pembuat aplikasi perlu mendaftarkan Notara di Google Cloud dulu. Backup ke folder tetap bisa dipakai.")
        }
        return
    }
    NtSection(
        header = "Google Drive",
        info = "File backup dikunci di HP dengan kata sandi backup sebelum diunggah, jadi Google pun tidak bisa membacanya. Notara hanya bisa melihat file buatannya sendiri, bukan isi Drive kamu yang lain.",
        footer = if (state.email == null) "Tidak wajib. Tanpa akun pun semua fitur lain tetap jalan." else null
    ) {
        if (state.email == null) {
            NtRow("Lanjutkan dengan Google", icon = Icons.Rounded.Login, iconColor = c.accent, subtitle = "Supaya datamu bisa dipulihkan di HP baru", chevron = true, enabled = !busy, onClick = {
                (context as? Activity)?.let { vm.signIn(it) }
            })
        } else {
            NtRow(state.email.orEmpty(), icon = Icons.Rounded.CloudDone, subtitle = cloudLine(state))
            SectionDivider(56.dp)
            when {
                !state.drive || state.needsConsent -> NtActionRow(if (state.needsConsent) "Sambungkan lagi" else "Izinkan backup ke Drive") { vm.askDrive() }
                !backup.hasPassword -> NtActionRow("Atur kata sandi backup dulu", onClick = onNeedPassword)
                else -> {
                    MenuPickerRow(title = "Jadwal", value = state.frequency.label, options = AutoBackup.Frequency.entries.map { it to it.label }, onPick = vm::setFrequency, icon = Icons.Rounded.Schedule)
                    SectionDivider(56.dp)
                    NtRow("Hanya lewat Wi-Fi", icon = Icons.Rounded.CloudSync, trailing = { NtSwitch(state.wifiOnly, vm::setWifiOnly) }, onClick = { vm.setWifiOnly(!state.wifiOnly) })
                    SectionDivider(56.dp)
                    MenuPickerRow(title = "Simpan versi terakhir", value = "${state.keep}", options = CloudBackup.KEEP.map { it to "$it versi" }, onPick = vm::setKeep, icon = Icons.Rounded.Layers)
                    SectionDivider(56.dp)
                    NtRow("Versi di Drive", icon = Icons.Rounded.History, chevron = true, onClick = { showVersions = true })
                    SectionDivider()
                    if (busy) CloudProgress(job) else NtActionRow("Backup ke Drive sekarang") { if (state.wifiOnly && vm.metered()) overData = true else vm.backupNow() }
                }
            }
            SectionDivider()
            NtActionRow("Putuskan akun Google", color = c.red) { leaving = true }
        }
    }
    if (busy && (state.email == null || !state.drive)) NtSection { CloudProgress(job) }

    (job as? CloudJob.Failed)?.let { NtAlert("Google Drive", it.message, confirmText = "Mengerti", dismissText = "Tutup", onConfirm = vm::clearJob, onDismiss = vm::clearJob) }
    if (overData) NtAlert(
        "Pakai data seluler?", "HP sedang tidak memakai Wi-Fi. Backup terakhir berukuran ${if (state.lastSize > 0) fileSizeText(state.lastSize) else "belum diketahui"}.",
        confirmText = "Backup sekarang", dismissText = "Tunggu Wi-Fi", onConfirm = { overData = false; vm.backupNow() }, onDismiss = { overData = false }
    )
    if (leaving) NtDialog("Putuskan akun Google?", onDismiss = { leaving = false }, buttons = {
        BarTextButton("Batal", color = c.secondaryLabel) { leaving = false }
        if (state.drive) BarTextButton("Putuskan dan hapus", color = c.red) { leaving = false; vm.disconnect(true) }
        BarTextButton("Putuskan", bold = true) { leaving = false; vm.disconnect(false) }
    }) {
        Text("Data di HP tidak berubah. File backup di Drive tetap ada dan bisa dipakai lagi setelah kamu masuk, kecuali kamu pilih hapus.", fontSize = Nt.size.callout, color = c.secondaryLabel)
    }
    if (showVersions) VersionsInDrive(vm, backupVm) { showVersions = false }
}

@Composable
private fun CloudProgress(job: CloudJob) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
        val p = when (job) { is CloudJob.Uploading -> job.progress; is CloudJob.Downloading -> job.progress; else -> null }
        Text(
            when (job) {
                is CloudJob.Uploading -> if (job.progress < 0.4f) "Mengunci dan memeriksa isi…" else "Mengunggah, ${((job.progress - 0.4f) / 0.6f * 100).toInt().coerceIn(0, 100)}%"
                is CloudJob.Downloading -> "Mengunduh, ${(job.progress * 100).toInt()}%"
                else -> "Menghubungi Google…"
            }, fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(bottom = 10.dp)
        )
        if (p != null) StemProgress(p, description = "Kemajuan ${(p * 100).toInt()} persen") else GrowIndicator()
    }
}

internal fun cloudLine(s: CloudBackup.State): String = when {
    s.needsConsent -> "Perlu disambungkan lagi"
    !s.drive -> "Sudah masuk, Drive belum diizinkan"
    s.lastAt <= 0L -> "Belum ada backup di Drive dari HP ini"
    !s.lastOk -> "Gagal ${Fmt.relativeDay(s.lastAt).lowercase()} ${Fmt.time(s.lastAt)}. ${s.lastMessage.orEmpty()}"
    else -> "Backup terakhir ${Fmt.relativeDay(s.lastAt).lowercase()} ${Fmt.time(s.lastAt)}, ${fileSizeText(s.lastSize)}" + (s.lastMissing?.let { ". $it tidak ikut" } ?: "")
}

/** Semua versi di Drive: pulihkan atau hapus satu per satu, dan ruang yang tersisa. */
@Composable
private fun VersionsInDrive(vm: CloudViewModel, backupVm: BackupViewModel, onDismiss: () -> Unit) {
    val c = Nt.colors
    val list by vm.versions.collectAsStateWithLifecycle()
    val quota by vm.quota.collectAsStateWithLifecycle()
    val error by vm.listError.collectAsStateWithLifecycle()
    val job by vm.job.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<CloudFile?>(null) }
    var deleting by remember { mutableStateOf<CloudFile?>(null) }
    LaunchedEffect(Unit) { vm.loadVersions() }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            SheetTitle("Versi di Drive", "Pilih satu untuk dipulihkan. Isinya diperiksa dan dibandingkan dulu sebelum mengganti data di HP ini.")
            val files = list
            when {
                job is CloudJob.Downloading -> CloudProgress(job)
                error != null -> NtSection { NtRow("Daftarnya tidak bisa dimuat", subtitle = error, icon = Icons.Rounded.CloudOff, iconColor = c.orange) }
                files == null -> CloudProgress(CloudJob.Connecting)
                files.isEmpty() -> NtSection { NtRow("Belum ada backup di Drive", icon = Icons.Rounded.CloudOff) }
                else -> NtSection {
                    files.forEachIndexed { i, f ->
                        if (i > 0) SectionDivider()
                        NtRow(
                            "${Fmt.relativeDay(f.createdAt)}, ${Fmt.time(f.createdAt)}", subtitle = listOf(f.counts, f.device).filter { it.isNotBlank() }.joinToString(" · "),
                            value = fileSizeText(f.size), chevron = true, onClick = { picked = f }
                        )
                    }
                }
            }
            val q = quota
            if (files != null && files.isNotEmpty()) Text(
                "Notara memakai ${fileSizeText(files.sumOf { it.size })}" + if (q != null && q.limit > 0) ". Sisa ruang Google ${fileSizeText((q.limit - q.used).coerceAtLeast(0))}" else "",
                fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 12.dp)
            )
        }
    }
    picked?.let { f ->
        NtDialog("${Fmt.relativeDay(f.createdAt)}, ${Fmt.time(f.createdAt)}", onDismiss = { picked = null }, buttons = {
            BarTextButton("Hapus", color = c.red) { picked = null; deleting = f }
            BarTextButton("Pulihkan", bold = true) { picked = null; vm.restore(f) { uri -> onDismiss(); backupVm.startRestore(uri) } }
        }) { Text(listOf(f.counts, fileSizeText(f.size), f.device).filter { it.isNotBlank() }.joinToString("\n"), fontSize = Nt.size.callout, color = c.secondaryLabel) }
    }
    deleting?.let { f ->
        NtAlert("Hapus versi ini dari Drive?", "Tidak bisa dikembalikan. Versi lain dan data di HP tetap ada.", confirmText = "Hapus", destructive = true, onConfirm = { deleting = null; vm.delete(f) }, onDismiss = { deleting = null })
    }
}
