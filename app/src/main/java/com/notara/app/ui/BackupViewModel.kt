package com.notara.app.ui

import android.app.Application
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.backup.AutoBackup
import com.notara.app.backup.BackupContents
import com.notara.app.backup.BackupCounts
import com.notara.app.backup.BackupEngine
import com.notara.app.backup.BackupEstimate
import com.notara.app.backup.BackupKey
import com.notara.app.backup.BackupPrompt
import com.notara.app.backup.BackupReport
import com.notara.app.backup.BackupTarget
import com.notara.app.backup.NotBackupException
import com.notara.app.backup.PreparedRestore
import com.notara.app.backup.RestoreEngine
import com.notara.app.data.BackupCrypto
import com.notara.app.data.NotaraRepository
import java.io.FilterInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Backup yang sedang dibuat atau baru selesai. */
sealed interface BackupJob {
    data object Idle : BackupJob
    data class Running(val progress: Float) : BackupJob
    data class Done(val report: BackupReport) : BackupJob
    data class Failed(val message: String) : BackupJob
}

/** Pemulihan, dari file dipilih sampai selesai. */
sealed interface RestoreJob {
    data object Idle : RestoreJob
    /** [progress] null = ukuran file tidak diketahui. */
    data class Checking(val progress: Float?) : RestoreJob
    data class NeedsPassword(val wrong: Boolean) : RestoreJob
    /** Utuh dan siap; [current] = isi HP sekarang, untuk dibandingkan. */
    data class Ready(val contents: BackupContents, val current: BackupCounts) : RestoreJob
    data object Applying : RestoreJob
    data class Done(val counts: BackupCounts) : RestoreJob
    data class Failed(val message: String) : RestoreJob
}

/** v2.9: semua urusan backup & pemulihan. Hidup selama Activity, jadi tidak terputus saat layar diputar. */
class BackupViewModel(app: Application) : AndroidViewModel(app) {
    private val context get() = getApplication<Application>()

    // Status (membuka kunci Keystore) dibaca di latar, bukan saat aplikasi dibuka.
    private val _state = MutableStateFlow(AutoBackup.State(null, null, AutoBackup.Frequency.OFF, false, 0L, true, null))
    val state: StateFlow<AutoBackup.State> = _state.asStateFlow()

    /** False sampai status pertama kali terbaca, supaya ajakan di Hari ini tidak berkedip. */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _job = MutableStateFlow<BackupJob>(BackupJob.Idle)
    val job: StateFlow<BackupJob> = _job.asStateFlow()

    private val _restore = MutableStateFlow<RestoreJob>(RestoreJob.Idle)
    val restore: StateFlow<RestoreJob> = _restore.asStateFlow()

    private val _estimate = MutableStateFlow<BackupEstimate?>(null)
    val estimate: StateFlow<BackupEstimate?> = _estimate.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) { AutoBackup.state(context) }
            _loaded.value = true
        }
    }

    private fun update(block: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { block() }
            refresh()
        }
    }

    fun setFolder(uri: Uri) = update { AutoBackup.setFolder(context, uri) }
    fun setFrequency(f: AutoBackup.Frequency) = update { AutoBackup.setFrequency(context, f) }
    fun setIncludeTrash(on: Boolean) = update { AutoBackup.setIncludeTrash(context, on) }
    fun setIncludeJournal(on: Boolean) = update { AutoBackup.setIncludeJournal(context, on) }
    fun snoozePrompt() = update { AutoBackup.snoozePrompt(context, System.currentTimeMillis() + BackupPrompt.SNOOZE_LATER) }
    fun acknowledgePartial() = update { AutoBackup.acknowledgePartial(context) }
    fun reset() = update { AutoBackup.reset(context) }

    /** Kata sandi baru (PBKDF2 berat, di thread latar). */
    fun setPassword(password: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = savePassword(password)
            refresh()
            onDone(ok)
        }
    }

    private suspend fun savePassword(password: String): Boolean = withContext(Dispatchers.Default) {
        runCatching { AutoBackup.setPassword(context, password) }
            .onFailure { CrashReporter.logError(context, "Gagal mengatur kata sandi backup", it) }.getOrDefault(false)
    }

    // ------------------------------------------------------------ membuat backup

    fun loadEstimate() {
        viewModelScope.launch {
            _estimate.value = runCatching { BackupEngine.estimate(context) }
                .onFailure { CrashReporter.logError(context, "Ukuran backup gagal dihitung", it) }.getOrNull()
        }
    }

    private class Pending(val encrypted: Boolean, val includeTrash: Boolean, val includeJournal: Boolean, val password: String?)
    private var pending: Pending? = null

    /**
     * Pilihan pengguna diingat sampai pemilih file kembali. [password] null = kata sandi backup yang
     * sudah tersimpan. Mengembalikan nama file yang disarankan.
     */
    fun prepareFile(encrypted: Boolean, includeTrash: Boolean, includeJournal: Boolean, password: String?): String {
        pending = Pending(encrypted, includeTrash, includeJournal, password)
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "Notara-$day." + if (encrypted) BackupCrypto.FILE_EXTENSION else "json"
    }

    /** Tulis ke file yang baru dipilih pengguna. */
    fun writeTo(uri: Uri) {
        val wish = pending
        pending = null
        if (_job.value is BackupJob.Running) return
        launchJob {
            if (wish == null) {
                // Aplikasi sempat dimatikan saat pemilih file terbuka: kata sandinya tidak pernah disimpan.
                deleteQuietly(uri)
                error("Pilihan backup hilang karena Notara sempat ditutup sistem. Buat sekali lagi")
            }
            val key = when {
                !wish.encrypted -> null
                wish.password != null -> withContext(Dispatchers.Default) { BackupKey.fromPassword(wish.password) }
                else -> AutoBackup.savedKey(context) ?: error("Kata sandi backup perlu diatur ulang")
            }
            val resolver = context.contentResolver
            val target = BackupTarget(
                name = nameOf(uri) ?: "Backup Notara",
                // "wt" mengosongkan file lama dulu; tanpa itu sebagian penyedia menyisakan ekor file lama.
                open = {
                    runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull() ?: resolver.openOutputStream(uri)
                        ?: error("Tidak bisa membuka file tujuan")
                },
                reopen = { resolver.openInputStream(uri) }
            )
            try {
                BackupEngine.create(context, target, key, wish.includeTrash, wish.includeJournal, ::onProgress)
            } catch (e: Throwable) {
                deleteQuietly(uri)
                throw e
            }
        }
    }

    /** Buat satu backup di folder backup otomatis sekarang juga. */
    fun runNow() = launchJob { AutoBackup.runOnce(context, ::onProgress).getOrThrow() }

    /** Langkah terakhir panduan: simpan kata sandi, nyalakan jadwal, buat backup pertama. */
    fun finishSetup(password: String?, frequency: AutoBackup.Frequency) = launchJob {
        check(password == null || savePassword(password)) { "Kata sandi gagal disimpan" }
        withContext(Dispatchers.IO) { AutoBackup.setFrequency(context, frequency) }
        AutoBackup.runOnce(context, ::onProgress).getOrThrow()
    }

    private fun launchJob(block: suspend () -> BackupReport) {
        if (_job.value is BackupJob.Running) return
        _job.value = BackupJob.Running(0f)
        viewModelScope.launch(NonCancellable) {
            _job.value = runCatching { block() }.fold(
                { BackupJob.Done(it) },
                { CrashReporter.logError(context, "Backup gagal", it); BackupJob.Failed(AutoBackup.friendlyError(it)) }
            )
            refresh()
        }
    }

    private fun onProgress(p: Float) {
        // Satu langkah per persen: tidak membanjiri layar.
        val old = (_job.value as? BackupJob.Running)?.progress ?: return
        if (p - old >= 0.01f) _job.value = BackupJob.Running(p.coerceAtMost(1f))
    }

    fun clearJob() { if (_job.value !is BackupJob.Running) _job.value = BackupJob.Idle }

    // ------------------------------------------------------------ memulihkan

    private var source: Uri? = null
    private var prepared: PreparedRestore? = null

    fun startRestore(uri: Uri) {
        if (_restore.value is RestoreJob.Checking || _restore.value is RestoreJob.Applying) return
        source = uri
        // Kunci tersimpan dicoba dulu: backup dari HP ini terbuka tanpa bertanya.
        inspect { salt, _ -> AutoBackup.savedKeyFor(context, salt) }
    }

    fun tryPassword(password: String) = inspect { salt, n -> BackupCrypto.deriveKey(password, salt, n) }

    private fun inspect(keyFor: (ByteArray, Int) -> ByteArray?) {
        val uri = source ?: return
        dropPrepared()
        _restore.value = RestoreJob.Checking(null)
        viewModelScope.launch(NonCancellable) {
            _restore.value = try {
                val size = withContext(Dispatchers.IO) { sizeOf(uri) }
                val free = context.filesDir.usableSpace
                if (size > free) error("Penyimpanan HP tidak cukup. Backup ini ${com.notara.app.backup.fileSizeText(size)}, sisa ruang ${com.notara.app.backup.fileSizeText(free)}")
                val ready = RestoreEngine.prepare(context, { counted(uri, size) }, keyFor)
                if (ready == null) RestoreJob.NeedsPassword(wrong = false)
                else {
                    prepared = ready
                    RestoreJob.Ready(ready.contents, BackupEngine.estimate(context).counts)
                }
            } catch (e: BackupCrypto.WrongPasswordException) {
                RestoreJob.NeedsPassword(wrong = true)
            } catch (e: Throwable) {
                CrashReporter.logError(context, "Backup tidak bisa dibaca", e)
                RestoreJob.Failed(restoreError(e))
            }
        }
    }

    fun applyRestore() {
        val ready = prepared ?: return
        if (_restore.value !is RestoreJob.Ready) return
        prepared = null
        _restore.value = RestoreJob.Applying
        viewModelScope.launch(NonCancellable) {
            _restore.value = try {
                RestoreEngine.apply(context, ready)
                RestoreJob.Done(ready.contents.counts)
            } catch (e: Throwable) {
                CrashReporter.logError(context, "Pemulihan gagal", e)
                RestoreJob.Failed("Pemulihan gagal, jadi tidak ada yang diubah. Data di HP masih seperti semula")
            }
        }
    }

    /** Tutup lembar pemulihan. Yang sudah disalin ke tempat singgah dihapus. */
    fun closeRestore() {
        if (_restore.value is RestoreJob.Checking || _restore.value is RestoreJob.Applying) return
        dropPrepared()
        source = null
        _restore.value = RestoreJob.Idle
    }

    private fun dropPrepared() {
        val old = prepared ?: return
        prepared = null
        viewModelScope.launch(NonCancellable + Dispatchers.IO) { old.discard() }
    }

    override fun onCleared() {
        prepared?.discard()
    }

    private fun restoreError(e: Throwable): String = when (e) {
        is NotBackupException, is IllegalStateException -> e.message ?: "File tidak bisa dibaca"
        is BackupCrypto.DamagedException -> "File backup ini rusak atau terpotong, jadi tidak dipakai. Data di HP tidak berubah"
        is SecurityException, is java.io.FileNotFoundException -> "File tidak bisa dibuka. Coba salin ke penyimpanan HP dulu"
        is OutOfMemoryError -> "Memori HP tidak cukup untuk membaca backup ini"
        else -> if (e.message?.contains("ENOSPC") == true) "Penyimpanan HP penuh" else "File backup tidak bisa dibaca. Data di HP tidak berubah"
    }

    private fun counted(uri: Uri, size: Long): InputStream {
        val input = context.contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException()
        var read = 0L
        return object : FilterInputStream(input) {
            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
                if (it <= 0 || size <= 0) return@also
                read += it
                val p = (read.toFloat() / size).coerceAtMost(1f)
                val old = _restore.value as? RestoreJob.Checking ?: return@also
                if (p - (old.progress ?: 0f) >= 0.01f) _restore.value = RestoreJob.Checking(p)
            }
        }
    }

    private fun sizeOf(uri: Uri): Long = column(uri, OpenableColumns.SIZE) { getLong(it) } ?: -1L
    private fun nameOf(uri: Uri): String? = column(uri, OpenableColumns.DISPLAY_NAME) { getString(it) }

    private fun <T> column(uri: Uri, name: String, get: android.database.Cursor.(Int) -> T): T? = runCatching {
        context.contentResolver.query(uri, arrayOf(name), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.get(0) else null }
    }.getOrNull()

    private fun deleteQuietly(uri: Uri) { runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) } }
}
