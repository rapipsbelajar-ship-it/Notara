package com.notara.app.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.notara.app.CrashReporter
import com.notara.app.data.BackupCrypto
import com.notara.app.data.LocalKeys
import com.notara.app.finance.FinanceNotifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * v1.6: backup otomatis terenkripsi ke folder pilihan pengguna.
 *
 * - Folder dipilih lewat pemilih folder sistem (Storage Access Framework):
 *   bisa folder di HP, kartu SD, atau penyimpanan lain yang muncul di pemilih.
 * - Isinya dibuat [BackupEngine], jalur yang sama dengan backup manual, dan dienkripsi
 *   dengan kata sandi backup (lihat BackupCrypto).
 * - Dijadwalkan WorkManager (harian/mingguan); [KEEP_FILES] file terbaru disimpan,
 *   yang lebih lama dihapus.
 */
object AutoBackup {

    enum class Frequency(val label: String, val days: Long) {
        OFF("Mati", 0), DAILY("Setiap hari", 1), WEEKLY("Setiap minggu", 7);

        companion object {
            fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: OFF
        }
    }

    private const val PREFS = "notara_backup"
    private const val KEY_TREE = "tree_uri"
    private const val KEY_FREQ = "frequency"
    private const val KEY_SALT = "salt"
    private const val KEY_ITER = "iterations"
    private const val KEY_LAST_AT = "last_at"
    private const val KEY_LAST_OK = "last_ok"
    private const val KEY_LAST_MSG = "last_message"
    private const val KEY_SNOOZE = "prompt_snoozed_until"
    private const val KEY_LAST_MISSING = "last_missing"
    private const val KEY_SEEN_MISSING = "seen_missing"
    private const val KEY_TRASH = "include_trash"
    private const val KEY_JOURNAL = "include_journal"
    private const val WORK_NAME = "notara-auto-backup"
    const val FILE_PREFIX = "Notara-backup-"
    const val KEEP_FILES = 10

    private val mutex = Mutex()

    data class State(
        val treeUri: String?,
        val folderName: String?,
        val frequency: Frequency,
        val hasPassword: Boolean,
        val lastAt: Long,
        val lastOk: Boolean,
        val lastMessage: String?,
        /** v2.6: ajakan di Hari ini disembunyikan sampai waktu ini. */
        val snoozedUntil: Long = 0L,
        /** v2.9: media yang tidak ikut di backup terakhir ("2 foto"), null = lengkap. */
        val lastMissing: String? = null,
        /** Pengguna sudah tahu soal [lastMissing] itu. */
        val missingSeen: Boolean = false,
        val includeTrash: Boolean = true,
        /** v3.1: jurnal ikut di backup otomatis dan Google Drive. */
        val includeJournal: Boolean = true
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun state(context: Context): State {
        val p = prefs(context)
        val tree = p.getString(KEY_TREE, null)
        return State(
            treeUri = tree,
            folderName = tree?.let { folderLabel(it) },
            frequency = Frequency.fromName(p.getString(KEY_FREQ, null)),
            hasPassword = p.contains(KEY_SALT) && LocalKeys.backupKey(context) != null,
            lastAt = p.getLong(KEY_LAST_AT, 0L),
            lastOk = p.getBoolean(KEY_LAST_OK, true),
            lastMessage = p.getString(KEY_LAST_MSG, null),
            snoozedUntil = p.getLong(KEY_SNOOZE, 0L),
            lastMissing = p.getString(KEY_LAST_MISSING, null),
            missingSeen = p.getString(KEY_LAST_MISSING, null) == p.getString(KEY_SEEN_MISSING, null),
            includeTrash = p.getBoolean(KEY_TRASH, true),
            includeJournal = p.getBoolean(KEY_JOURNAL, true)
        )
    }

    /** Nama folder yang mudah dibaca dari URI pohon SAF ("primary:Documents/Notara" -> "Documents/Notara"). */
    fun folderLabel(tree: String): String = runCatching {
        val id = DocumentsContract.getTreeDocumentId(Uri.parse(tree))
        val path = id.substringAfter(':', id)
        val volume = id.substringBefore(':', "")
        when {
            path.isBlank() && volume == "primary" -> "Penyimpanan internal"
            path.isBlank() -> volume.ifBlank { "Folder terpilih" }
            volume == "primary" || volume.isBlank() -> path
            else -> "$volume/$path"
        }
    }.getOrDefault("Folder terpilih")

    fun setFolder(context: Context, tree: Uri) {
        prefs(context).edit().putString(KEY_TREE, tree.toString()).apply()
        reschedule(context)
    }

    /** Atur kata sandi backup baru (berat: PBKDF2, panggil dari thread latar). */
    fun setPassword(context: Context, password: String): Boolean {
        val salt = BackupCrypto.newSalt()
        val key = BackupCrypto.deriveKey(password, salt, BackupCrypto.ITERATIONS)
        if (!LocalKeys.saveBackupKey(context, key)) return false
        prefs(context).edit()
            .putString(KEY_SALT, android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            .putInt(KEY_ITER, BackupCrypto.ITERATIONS)
            .commit()
        reschedule(context)
        return true
    }

    fun setFrequency(context: Context, frequency: Frequency) {
        prefs(context).edit().putString(KEY_FREQ, frequency.name).apply()
        reschedule(context)
    }

    fun setIncludeTrash(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_TRASH, on).apply()
    fun setIncludeJournal(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_JOURNAL, on).apply()

    /** v2.9: "Mengerti" untuk backup sebagian; ditanyakan lagi hanya bila yang hilang berubah. */
    fun acknowledgePartial(context: Context) {
        val p = prefs(context)
        p.edit().putString(KEY_SEEN_MISSING, p.getString(KEY_LAST_MISSING, null)).apply()
    }

    /** v2.6: tombol "Nanti" di ajakan backup. */
    fun snoozePrompt(context: Context, until: Long) {
        prefs(context).edit().putLong(KEY_SNOOZE, until).apply()
    }

    /** Matikan backup otomatis dan lupakan folder & kata sandinya. */
    fun reset(context: Context) {
        val tree = prefs(context).getString(KEY_TREE, null)
        val journal = prefs(context).getBoolean(KEY_JOURNAL, true)
        prefs(context).edit().clear()
            // Pilihan soal data pribadi tidak ikut terlupakan.
            .putBoolean(KEY_JOURNAL, journal)
            .putLong(KEY_SNOOZE, System.currentTimeMillis() + BackupPrompt.SNOOZE_TURNED_OFF)
            .apply()
        LocalKeys.clearBackupKey(context)
        tree?.let { t ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(t),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        reschedule(context)
    }

    /** Kunci dari kata sandi backup yang tersimpan, atau null bila belum diatur. */
    fun savedKey(context: Context): BackupKey? {
        val p = prefs(context)
        val salt = p.getString(KEY_SALT, null)?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) } ?: return null
        return LocalKeys.backupKey(context)?.let { BackupKey(it, salt, p.getInt(KEY_ITER, BackupCrypto.ITERATIONS)) }
    }

    /** Kunci untuk membuka file dengan [salt] itu: hanya cocok bila dibuat dengan kata sandi yang sama di HP ini. */
    fun savedKeyFor(context: Context, salt: ByteArray): ByteArray? =
        runCatching { savedKey(context) }.getOrNull()?.takeIf { it.salt.contentEquals(salt) }?.key

    /** Jadwalkan / batalkan pekerjaan berkala sesuai pengaturan. */
    fun reschedule(context: Context) {
        runCatching {
            val s = state(context)
            val wm = WorkManager.getInstance(context)
            if (s.frequency == Frequency.OFF || s.treeUri == null || !s.hasPassword) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(s.frequency.days, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }.onFailure { CrashReporter.logError(context, "Gagal menjadwalkan backup otomatis", it) }
    }

    /** Buat satu file backup sekarang. Dipakai tombol "Backup sekarang" dan pekerja terjadwal. */
    suspend fun runOnce(context: Context, progress: (Float) -> Unit = {}): Result<BackupReport> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val result = runCatching {
                val p = prefs(context)
                val tree = Uri.parse(p.getString(KEY_TREE, null) ?: error("Folder backup belum dipilih"))
                if (!p.contains(KEY_SALT)) error("Kata sandi backup belum diatur")
                val key = savedKey(context) ?: error("Kata sandi backup perlu diatur ulang")
                val name = FILE_PREFIX + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(Date()) +
                    "." + BackupCrypto.FILE_EXTENSION
                val report = writeToTree(context, tree, name) { target ->
                    BackupEngine.create(context, target, key, p.getBoolean(KEY_TRASH, true), p.getBoolean(KEY_JOURNAL, true), progress)
                }
                // File lama hanya dirapikan sesudah yang baru selesai dan terbukti utuh.
                pruneOld(context, tree)
                report
            }
            val report = result.getOrNull()
            prefs(context).edit()
                .putLong(KEY_LAST_AT, System.currentTimeMillis())
                .putBoolean(KEY_LAST_OK, result.isSuccess)
                .putString(KEY_LAST_MSG, report?.headline() ?: friendlyError(result.exceptionOrNull()!!))
                .apply { if (report != null) putString(KEY_LAST_MISSING, missingText(report.missing).ifEmpty { null }) }
                .apply()
            result.onFailure { CrashReporter.logError(context, "Backup otomatis gagal", it) }
                .onSuccess { CrashReporter.log(context, "${it.headline()}: ${it.fileName}") }
        }
    }

    /** Alasan gagal dalam bahasa sehari-hari. */
    fun friendlyError(error: Throwable): String = when {
        error is SecurityException -> "Notara tidak lagi punya akses ke folder backup. Pilih folder lagi."
        error is IllegalStateException -> error.message ?: "Backup gagal"
        error is java.io.FileNotFoundException -> "Folder backup tidak ditemukan. Pilih folder lagi."
        error is BackupCrypto.DamagedException -> "File yang baru ditulis tidak cocok saat dicek ulang, jadi dihapus. Coba folder lain."
        error.message?.contains("ENOSPC") == true -> "Penyimpanan penuh. Kosongkan ruang atau pilih folder lain."
        else -> "Backup gagal: " + (error.message ?: error.javaClass.simpleName)
    }

    private fun parentDoc(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private suspend fun <T> writeToTree(context: Context, tree: Uri, name: String, write: suspend (BackupTarget) -> T): T {
        val resolver = context.contentResolver
        val doc = DocumentsContract.createDocument(resolver, parentDoc(tree), "application/octet-stream", name)
            ?: error("File backup tidak bisa dibuat di folder itu")
        try {
            return write(
                BackupTarget(name, { resolver.openOutputStream(doc, "w") ?: error("File backup tidak bisa ditulis") }, { resolver.openInputStream(doc) })
            )
        } catch (e: Throwable) {
            // File setengah jadi dihapus agar tidak dikira backup utuh.
            runCatching { DocumentsContract.deleteDocument(resolver, doc) }
            throw e
        }
    }

    /** Simpan [KEEP_FILES] backup otomatis terbaru, hapus yang lebih lama. */
    private fun pruneOld(context: Context, tree: Uri) {
        runCatching {
            val resolver = context.contentResolver
            val parentId = DocumentsContract.getTreeDocumentId(tree)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            val found = mutableListOf<Pair<String, String>>() // id, nama
            resolver.query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (name.startsWith(FILE_PREFIX) && name.endsWith("." + BackupCrypto.FILE_EXTENSION)) found += id to name
                }
            }
            found.sortedByDescending { it.second }.drop(KEEP_FILES).forEach { (id, _) ->
                runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
            }
        }.onFailure { CrashReporter.logError(context, "Gagal merapikan backup lama", it) }
    }
}

/** Pekerja WorkManager untuk backup terjadwal. */
class AutoBackupWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        AutoBackup.runOnce(applicationContext).fold(
            { report ->
                // Media rusak yang sama tidak diberitahukan setiap hari.
                val s = AutoBackup.state(applicationContext)
                if (!report.complete && !s.missingSeen) FinanceNotifications.backupPartial(applicationContext, report.headline())
            },
            { FinanceNotifications.backupFailed(applicationContext, AutoBackup.friendlyError(it)) }
        )
        // Selalu sukses: kegagalan dicatat & diberitahukan, dicoba lagi di jadwal berikutnya.
        return Result.success()
    }
}
