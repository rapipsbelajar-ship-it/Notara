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
import com.notara.app.data.NotaraRepository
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
 *   bisa folder di HP, kartu SD, atau folder Google Drive/penyimpanan lain yang
 *   muncul di pemilih. Notara sendiri tetap tanpa izin internet.
 * - Isi backup sama dengan Export JSON (termasuk foto catatan), dikompres dan
 *   dienkripsi dengan kata sandi backup (lihat BackupCrypto).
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
        val snoozedUntil: Long = 0L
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
            snoozedUntil = p.getLong(KEY_SNOOZE, 0L)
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

    /** v2.6: tombol "Nanti" di ajakan backup. */
    fun snoozePrompt(context: Context, until: Long) {
        prefs(context).edit().putLong(KEY_SNOOZE, until).apply()
    }

    /** Matikan backup otomatis dan lupakan folder & kata sandinya. */
    fun reset(context: Context) {
        val tree = prefs(context).getString(KEY_TREE, null)
        prefs(context).edit().clear()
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

    /**
     * Kunci tersimpan bisa langsung membuka file backup bila file itu dibuat
     * dengan kata sandi yang sama (salt sama). Null bila tidak cocok.
     */
    fun savedKeyFor(context: Context, file: ByteArray): ByteArray? {
        return try {
            val p = prefs(context)
            val saltText = p.getString(KEY_SALT, null) ?: return null
            val salt = android.util.Base64.decode(saltText, android.util.Base64.NO_WRAP)
            val header = BackupCrypto.readHeader(file)
            if (!header.salt.contentEquals(salt)) null else LocalKeys.backupKey(context)
        } catch (e: Exception) {
            null
        }
    }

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

    /**
     * Buat satu file backup sekarang. Mengembalikan pesan untuk pengguna.
     * Dipakai tombol "Backup sekarang" dan pekerja terjadwal.
     */
    suspend fun runOnce(context: Context, fromWorker: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val result = runCatching {
                val p = prefs(context)
                val tree = Uri.parse(p.getString(KEY_TREE, null) ?: error("Folder backup belum dipilih"))
                val salt = p.getString(KEY_SALT, null)?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
                    ?: error("Kata sandi backup belum diatur")
                val iterations = p.getInt(KEY_ITER, BackupCrypto.ITERATIONS)
                val key = LocalKeys.backupKey(context) ?: error("Kata sandi backup perlu diatur ulang")

                val name = FILE_PREFIX + SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US).format(Date()) +
                    "." + BackupCrypto.FILE_EXTENSION
                // v1.9: ditulis bertahap langsung ke file (dulu seluruh backup disusun
                // di memori beberapa kali dan bisa membuat HP kehabisan memori).
                writeToTree(context, tree, name) { out ->
                    BackupCrypto.encryptingStream(out, key, salt, iterations).use { enc ->
                        NotaraRepository.get(context).exportTo(enc, includePhotos = true)
                    }
                }
                pruneOld(context, tree)
                "Backup tersimpan: $name"
            }
            val now = System.currentTimeMillis()
            prefs(context).edit()
                .putLong(KEY_LAST_AT, now)
                .putBoolean(KEY_LAST_OK, result.isSuccess)
                .putString(KEY_LAST_MSG, result.fold({ it }, { friendlyError(it) }))
                .apply()
            result.onFailure {
                CrashReporter.logError(context, "Backup otomatis gagal", it)
                if (fromWorker) FinanceNotifications.backupFailed(context, friendlyError(it))
            }.onSuccess { CrashReporter.log(context, it) }
            if (result.isSuccess) result
            else Result.failure(Exception(friendlyError(result.exceptionOrNull() ?: Exception())))
        }
    }

    private fun friendlyError(error: Throwable): String = when (error) {
        is SecurityException -> "Notara tidak lagi punya akses ke folder backup. Pilih folder lagi."
        is IllegalStateException -> error.message ?: "Backup gagal"
        is java.io.FileNotFoundException -> "Folder backup tidak ditemukan. Pilih folder lagi."
        else -> "Backup gagal: " + (error.message ?: error.javaClass.simpleName)
    }

    private fun parentDoc(tree: Uri): Uri =
        DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    private suspend fun writeToTree(
        context: Context,
        tree: Uri,
        name: String,
        write: suspend (java.io.OutputStream) -> Unit
    ) {
        val resolver = context.contentResolver
        val doc = DocumentsContract.createDocument(resolver, parentDoc(tree), "application/octet-stream", name)
            ?: error("File backup tidak bisa dibuat di folder itu")
        try {
            val out = resolver.openOutputStream(doc, "w") ?: error("File backup tidak bisa ditulis")
            // Ditutup oleh write() (lewat aliran enkripsi); use() menjaga bila gagal di tengah.
            out.use { write(it) }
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
        AutoBackup.runOnce(applicationContext, fromWorker = true)
        // Selalu sukses: kegagalan dicatat & diberitahukan, dicoba lagi di jadwal berikutnya.
        return Result.success()
    }
}
