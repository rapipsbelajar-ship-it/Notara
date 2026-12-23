package com.notara.app.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.notara.app.BuildConfig
import com.notara.app.CrashReporter
import com.notara.app.backup.AutoBackup
import com.notara.app.backup.BackupCounts
import com.notara.app.backup.BackupEngine
import com.notara.app.backup.BackupReport
import com.notara.app.backup.BackupTarget
import com.notara.app.data.BackupCrypto
import com.notara.app.finance.FinanceNotifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * v3.0: backup terenkripsi ke folder aplikasi di Google Drive pengguna.
 *
 * Isinya dibuat [BackupEngine], sama persis dengan backup ke folder: dienkripsi di HP dengan kata sandi
 * backup dan dibuka lagi untuk dicek sebelum satu byte pun diunggah. Google hanya menerima file terkunci.
 */
object CloudBackup {
    private const val PREFS = "notara_cloud"
    private const val WORK = "notara-drive-backup"
    val KEEP = listOf(3, 5, 10)

    data class State(
        val email: String? = null, val name: String = "",
        /** Izin Drive sudah diberikan. */
        val drive: Boolean = false,
        val frequency: AutoBackup.Frequency = AutoBackup.Frequency.OFF,
        val wifiOnly: Boolean = true, val keep: Int = 5,
        val lastAt: Long = 0, val lastOk: Boolean = true, val lastMessage: String? = null, val lastSize: Long = 0,
        /** Media yang tidak ikut karena filenya di HP tidak bisa dibaca; null = lengkap. */
        val lastMissing: String? = null,
        /** Google minta persetujuan ulang; hanya bisa dilakukan pengguna. */
        val needsConsent: Boolean = false,
        /** Backup Drive terakhir yang berhasil; tidak hilang walau yang sesudahnya gagal. */
        val goodAt: Long = 0, val goodMissing: String? = null
    ) {
        /** Ada backup di Drive yang masih baru: tiga minggu bila terjadwal, seminggu bila dibuat sendiri. */
        fun protects(now: Long): Boolean = drive && goodAt > 0 && now - goodAt < (if (frequency != AutoBackup.Frequency.OFF) 21 else 7) * 86_400_000L

        /** Status backup keseluruhan: yang berhasil di Drive dipakai bila lebih baru daripada backup di HP. */
        fun over(local: AutoBackup.State): AutoBackup.State =
            if (drive && goodAt > local.lastAt) local.copy(lastAt = goodAt, lastOk = true, lastMessage = null, lastMissing = goodMissing) else local
    }

    /** Diganti di tes. */
    internal var grant: (Context, String) -> GoogleAccess.Grant = GoogleAccess::authorize
    internal var base = "https://www.googleapis.com"

    private val mutex = Mutex()
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun folder(c: Context) = File(c.cacheDir, "drive").apply { mkdirs() }

    fun state(c: Context): State = prefs(c).let { p ->
        State(
            p.getString("email", null), p.getString("name", "").orEmpty(), p.getBoolean("drive", false), AutoBackup.Frequency.fromName(p.getString("frequency", null)),
            p.getBoolean("wifi", true), p.getInt("keep", 5), p.getLong("last_at", 0), p.getBoolean("last_ok", true), p.getString("last_message", null), p.getLong("last_size", 0), p.getString("last_missing", null), p.getBoolean("consent", false),
            p.getLong("good_at", 0), p.getString("good_missing", null)
        )
    }

    fun signedIn(c: Context, who: GoogleAccess.Person) = prefs(c).edit().putString("email", who.email).putString("name", who.name).putBoolean("consent", false).apply()
    fun driveGranted(c: Context) { prefs(c).edit().putBoolean("drive", true).putBoolean("consent", false).apply(); schedule(c) }
    fun setFrequency(c: Context, f: AutoBackup.Frequency) { prefs(c).edit().putString("frequency", f.name).apply(); schedule(c) }
    fun setWifiOnly(c: Context, on: Boolean) { prefs(c).edit().putBoolean("wifi", on).apply(); schedule(c) }
    fun setKeep(c: Context, n: Int) = prefs(c).edit().putInt("keep", n).apply()

    fun metered(c: Context): Boolean = runCatching { c.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered }.getOrDefault(false)

    fun schedule(c: Context) = runCatching {
        val s = state(c)
        val wm = WorkManager.getInstance(c)
        if (!s.drive || s.frequency == AutoBackup.Frequency.OFF || s.email == null) { wm.cancelUniqueWork(WORK); return@runCatching }
        val request = PeriodicWorkRequestBuilder<CloudWorker>(s.frequency.days, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (s.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES).setInitialDelay(20, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }.onFailure { CrashReporter.logError(c, "Gagal menjadwalkan backup Drive", it) }

    class ConsentNeeded : IOException("Google minta persetujuan ulang")

    /** Token yang dipakai ulang selama satu pekerjaan, diperbarui sekali bila ternyata basi. */
    private class Session(private val c: Context, private val email: String) {
        private var token: String? = null
        fun value(): String = token ?: when (val g = grant(c, email)) { is GoogleAccess.Grant.Token -> g.value.also { token = it }; is GoogleAccess.Grant.Ask -> throw ConsentNeeded() }
        fun drop() { token?.let { GoogleAccess.forgetToken(c, it) }; token = null }
    }

    /** Jalankan [block] dengan akses Drive. Token basi diganti sekali tanpa bertanya. */
    suspend fun <T> drive(c: Context, block: (DriveApi) -> T): T = withContext(Dispatchers.IO) {
        val session = Session(c, state(c).email ?: error("Belum masuk ke akun Google"))
        val api = DriveApi(base, token = session::value)
        try {
            try { block(api) } catch (e: DriveException) { if (!e.expired) throw e; session.drop(); block(api) }
        } catch (e: ConsentNeeded) { prefs(c).edit().putBoolean("consent", true).apply(); throw e }
    }

    /** Satu backup penuh. [stopped] diperiksa di sela potongan, supaya pekerja latar bisa berhenti rapi. */
    suspend fun run(c: Context, manual: Boolean, stopped: () -> Boolean = { false }, progress: (Float) -> Unit = {}): Result<CloudFile> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val p = prefs(c)
            val result = runCatching {
                val s = state(c)
                check(s.drive) { "Backup Drive belum dinyalakan" }
                val key = AutoBackup.savedKey(c) ?: error("Kata sandi backup belum diatur")
                val pending = pending(c, manual)
                val name: String
                val file: File
                val note: String
                if (pending != null) { file = pending; name = pending.name; note = p.getString("pending_counts", "").orEmpty() } else {
                    folder(c).listFiles()?.forEach { it.delete() }
                    name = AutoBackup.FILE_PREFIX + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(Date()) + "." + BackupCrypto.FILE_EXTENSION
                    file = File(folder(c), name)
                    val report: BackupReport = BackupEngine.create(c, BackupTarget(name, { file.outputStream() }, { file.inputStream() }), key, AutoBackup.state(c).includeTrash, AutoBackup.state(c).includeJournal) { progress(it * 0.4f) }
                    note = report.counts.let { n -> listOfNotNull("${n[BackupCounts.NOTES]} catatan", n["Foto"].takeIf { it > 0 }?.let { "$it foto" }).joinToString(", ") }
                    p.edit().putString("last_missing", if (report.complete) null else com.notara.app.backup.missingText(report.missing)).apply()
                    p.edit().putString("pending", name).putString("pending_counts", note).remove("pending_session").putLong("pending_at", System.currentTimeMillis()).apply()
                }
                val about = mapOf("counts" to note, "device" to "${Build.MANUFACTURER} ${Build.MODEL}".take(60), "app" to BuildConfig.VERSION_NAME)
                val saved = drive(c) { api ->
                    CloudFlow.run(api, file, name, about, s.keep, p.getString("pending_session", null), { p.edit().putString("pending_session", it).apply() }) {
                        if (stopped()) throw CancellationException("dihentikan sistem")
                        progress(0.4f + it * 0.6f)
                    }
                }
                clearPending(c)
                saved
            }
            val error = result.exceptionOrNull()
            if (error is CancellationException) throw error
            p.edit().putLong("last_at", System.currentTimeMillis()).putBoolean("last_ok", error == null).putString("last_message", error?.let(::friendly))
                .apply { result.getOrNull()?.let { putLong("last_size", it.size).putLong("good_at", System.currentTimeMillis()).putString("good_missing", p.getString("last_missing", null)) } }.apply()
            if (error != null) CrashReporter.logError(c, "Backup Drive gagal", error) else CrashReporter.log(c, "Backup Drive selesai: ${result.getOrNull()?.name}")
            result
        }
    }

    /** File yang sudah jadi dari percobaan sebelumnya. Untuk tombol manual, hanya kalau belum sejam. */
    private fun pending(c: Context, manual: Boolean): File? {
        val p = prefs(c)
        val file = p.getString("pending", null)?.let { File(folder(c), it) }?.takeIf { it.isFile } ?: return null
        val age = System.currentTimeMillis() - p.getLong("pending_at", 0)
        return file.takeIf { age in 0..(if (manual) 3_600_000L else 3 * 86_400_000L) }
    }

    private fun clearPending(c: Context) {
        folder(c).listFiles()?.forEach { it.delete() }
        prefs(c).edit().remove("pending").remove("pending_session").remove("pending_at").remove("pending_counts").apply()
    }

    /** Unduh satu versi ke tempat sementara untuk diperiksa pemulih backup. */
    suspend fun download(c: Context, file: CloudFile, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val target = File(folder(c), "pulih." + BackupCrypto.FILE_EXTENSION)
        drive(c) { it.download(file, target, progress) }
        target
    }

    /** Putuskan akun. File di Drive hanya dihapus bila [deleteFiles]. */
    suspend fun disconnect(c: Context, deleteFiles: Boolean) = withContext(Dispatchers.IO) {
        if (deleteFiles) drive(c) { api -> api.list().forEach { api.delete(it.id) } }
        val email = state(c).email
        val token = runCatching { email?.let { (grant(c, it) as? GoogleAccess.Grant.Token)?.value } }.getOrNull()
        GoogleAccess.leave(c, token)
        clearPending(c)
        prefs(c).edit().clear().commit()
        schedule(c)
    }

    fun friendly(e: Throwable): String = when {
        e is ConsentNeeded -> "Google minta persetujuan ulang. Buka Pengaturan, Backup, lalu sambungkan lagi"
        e is DriveException && e.reason == "storageQuotaExceeded" -> "Penyimpanan Google penuh. Kosongkan ruang atau kurangi jumlah versi"
        e is DriveException && (e.status == 401 || e.status == 403) -> "Google menolak akses Drive (${e.reason.ifEmpty { "${e.status}" }}). Sambungkan lagi akunnya"
        e is DriveException -> "Google Drive sedang bermasalah (${e.status}). Dicoba lagi nanti"
        e is java.net.UnknownHostException || e is java.net.ConnectException -> "Tidak ada internet. Backup terakhir di Drive tetap aman"
        e is IllegalStateException -> e.message ?: "Backup Drive gagal"
        e.message?.contains("ENOSPC") == true -> "Penyimpanan HP penuh, jadi file backup tidak bisa dibuat"
        e is IOException -> "Koneksinya terputus. Backup terakhir di Drive tetap aman"
        else -> "Backup Drive gagal: " + (e.message ?: e.javaClass.simpleName)
    }
}

/** Backup Drive terjadwal. Putus di tengah dilanjutkan di kesempatan berikutnya. */
class CloudWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result = CloudBackup.run(applicationContext, manual = false, stopped = { isStopped }).fold({ Result.success() }) { e ->
        val again = e is IOException && e !is CloudBackup.ConsentNeeded && (e !is DriveException || e.temporary)
        if (again && runAttemptCount < 4) Result.retry()
        else { FinanceNotifications.backupFailed(applicationContext, CloudBackup.friendly(e)); Result.success() }
    }
}
