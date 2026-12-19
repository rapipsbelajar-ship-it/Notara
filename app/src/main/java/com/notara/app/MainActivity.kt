package com.notara.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notara.app.data.NotaraRepository
import com.notara.app.data.BackupCrypto
import com.notara.app.data.NoteAttachment
import com.notara.app.finance.FinanceNotifications
import com.notara.app.media.AttachmentStore
import com.notara.app.media.DeviceGallery
import com.notara.app.ui.DeviceGalleryDialog
import com.notara.app.ui.EncryptedImportDialog
import com.notara.app.data.Preferences
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.CalendarScreen
import com.notara.app.ui.CalendarViewModel
import com.notara.app.ui.FinanceScreen
import com.notara.app.ui.FinanceViewModel
import com.notara.app.finance.NotificationAccess
import com.notara.app.ui.Ios
import com.notara.app.ui.LockScreen
import com.notara.app.ui.NoteScreen
import com.notara.app.ui.NotesScreen
import com.notara.app.ui.NotesViewModel
import com.notara.app.ui.NotaraTheme
import com.notara.app.ui.RemindersScreen
import com.notara.app.ui.RemindersViewModel
import com.notara.app.ui.SettingsScreen
import com.notara.app.ui.ios.Hairline
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.rememberHaptics
import com.notara.app.ui.resolveDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activity utama Notara.
 * FragmentActivity dipakai agar BiometricPrompt (sidik jari) bisa bekerja.
 *
 * v1.4: UI ala iOS dengan 4 tab (Catatan, Pengingat, Kalender, Pengaturan),
 * state di ViewModel, FLAG_SECURE saat kunci PIN aktif, dan kunci ulang
 * otomatis setelah 1 menit di latar.
 * v1.5: tab ke-5 "Keuangan" (catatan keuangan + catat otomatis e-wallet).
 */
class MainActivity : FragmentActivity() {

    private val appViewModel: AppViewModel by lazy {
        ViewModelProvider(this)[AppViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Pasang FLAG_SECURE sebelum frame pertama agar layar kunci pun tidak
        // sempat terekam di daftar aplikasi terbaru.
        applySecureFlag(runCatching { Preferences(this).hasPin }.getOrDefault(false))
        savedInstanceState?.let {
            pendingPhotoNoteId = it.getLong(STATE_PHOTO_NOTE, 0L)
            pendingCameraFile = it.getString(STATE_CAMERA_FILE)
        }
        handleOpenTab(intent)

        setContent {
            val vm = appViewModel
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val accent by vm.accentIndex.collectAsStateWithLifecycle()
            val hasPin by vm.hasPin.collectAsStateWithLifecycle()
            val dark = resolveDark(themeMode)

            // Ikon status bar/navigasi mengikuti tema aplikasi (bukan tema sistem).
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                )
                onDispose { }
            }
            LaunchedEffect(hasPin) { applySecureFlag(hasPin) }

            NotaraTheme(themeMode = themeMode, accentIndex = accent) {
                CompositionLocalProvider(LocalContentColor provides Ios.colors.label) {
                    NotaraRoot(vm = vm, activity = this@MainActivity)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appViewModel.onAppForeground()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpenTab(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_PHOTO_NOTE, pendingPhotoNoteId)
        pendingCameraFile?.let { outState.putString(STATE_CAMERA_FILE, it) }
    }

    /** v1.6: notifikasi keuangan/backup membuka tab tertentu. */
    private fun handleOpenTab(intent: Intent?) {
        val tab = intent?.getIntExtra(FinanceNotifications.EXTRA_OPEN_TAB, -1) ?: -1
        if (tab >= 0) {
            appViewModel.openTabRequest.value = tab
            intent?.removeExtra(FinanceNotifications.EXTRA_OPEN_TAB)
        }
    }

    // ------------------------------------------------------------------ v1.6
    // Pemilih folder backup, foto galeri, dan kamera: tetap mekanisme klasik
    // startActivityForResult dengan requestCode kecil (lihat catatan di bawah).

    /** Catatan yang sedang menunggu foto (bertahan bila activity dibuat ulang). */
    private var pendingPhotoNoteId: Long = 0L
    private var pendingCameraFile: String? = null

    /** Pilih folder tujuan backup otomatis. */
    fun launchPickBackupFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_BACKUP_FOLDER)
        }.isSuccess
        if (!ok) Toast.makeText(this, "Pemilih folder tidak tersedia di HP ini", Toast.LENGTH_LONG).show()
    }

    /**
     * Pilih foto untuk catatan [noteId].
     * v1.6.1: pakai pemilih foto sistem Android (Android 11+ dengan pembaruan
     * sistem, atau 13+) yang selalu memberi izin baca; bila tidak ada, pakai
     * pemilih dokumen (ACTION_OPEN_DOCUMENT). Galeri bawaan sebagian HP lewat
     * ACTION_GET_CONTENT mengembalikan foto tanpa izin baca, itulah sebab
     * "Foto gagal ditambahkan" di 1.6.
     */
    fun launchSystemPhotoPicker(noteId: Long) {
        if (noteId == 0L) return
        appViewModel.galleryRequest.value = 0L
        pendingPhotoNoteId = noteId
        val candidates = buildList {
            if (systemPhotoPickerAvailable()) add(Intent(android.provider.MediaStore.ACTION_PICK_IMAGES).apply { type = "image/*" })
            add(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            })
            add(Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            })
        }
        val ok = candidates.any { intent ->
            runCatching {
                @Suppress("DEPRECATION")
                startActivityForResult(intent, REQUEST_PICK_IMAGE)
            }.isSuccess
        }
        if (!ok) Toast.makeText(this, "Pemilih foto tidak tersedia", Toast.LENGTH_SHORT).show()
    }

    /**
     * v1.6.2: pilih foto lewat galeri di dalam Notara, yang membaca langsung
     * dari penyimpanan internal HP. Minta izin foto dulu bila belum ada; bila
     * ditolak, pakai pemilih foto sistem.
     */
    fun launchPickImage(noteId: Long) {
        if (noteId == 0L) return
        pendingPhotoNoteId = noteId
        if (DeviceGallery.hasAnyAccess(this)) {
            appViewModel.galleryRequest.value = noteId
            return
        }
        val ok = runCatching {
            ActivityCompat.requestPermissions(this, DeviceGallery.permissions(), REQUEST_MEDIA_PERMISSION)
        }.isSuccess
        if (!ok) launchSystemPhotoPicker(noteId)
    }

    /** Android 14: izinkan foto lain (akses sebagian). */
    fun requestMorePhotos() {
        runCatching {
            ActivityCompat.requestPermissions(this, DeviceGallery.permissions(), REQUEST_MEDIA_PERMISSION)
        }
    }

    @Deprecated("Mekanisme klasik disengaja, lihat catatan di bawah")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_MEDIA_PERMISSION) return
        val noteId = pendingPhotoNoteId
        if (DeviceGallery.hasAnyAccess(this)) {
            appViewModel.galleryVersion.value++
            if (noteId != 0L) appViewModel.galleryRequest.value = noteId
        } else if (appViewModel.galleryRequest.value == 0L && noteId != 0L) {
            Toast.makeText(this, "Izin foto tidak diberikan, membuka pemilih foto sistem", Toast.LENGTH_LONG).show()
            launchSystemPhotoPicker(noteId)
        }
    }

    /** Tambahkan beberapa foto sekaligus dari galeri Notara. */
    fun addPhotos(noteId: Long, uris: List<Uri>) {
        appViewModel.galleryRequest.value = 0L
        if (noteId == 0L || uris.isEmpty()) return
        val repo = NotaraRepository.get(this)
        lifecycleScope.launch {
            var ok = 0
            var firstError: Throwable? = null
            uris.forEach { uri ->
                runCatching { repo.addAttachment(noteId, uri) }
                    .onSuccess { ok++ }
                    .onFailure {
                        if (firstError == null) firstError = it
                        CrashReporter.logError(this@MainActivity, "Tambah foto gagal (${uri.scheme}://${uri.authority})", it)
                    }
            }
            val err = firstError
            val message = when {
                err == null -> if (ok == 1) "Foto ditambahkan" else "$ok foto ditambahkan"
                ok == 0 -> "Foto gagal ditambahkan: " + AttachmentStore.friendlyError(err)
                else -> "$ok foto ditambahkan, ${uris.size - ok} gagal: " + AttachmentStore.friendlyError(err)
            }
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun systemPhotoPickerAvailable(): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> true
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            runCatching { android.os.ext.SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2 }.getOrDefault(false)
        else -> false
    }

    /** Ambil foto dengan kamera untuk catatan [noteId] (lewat aplikasi kamera HP). */
    fun launchCamera(noteId: Long) {
        if (noteId == 0L) return
        val ok = runCatching {
            val dir = java.io.File(cacheDir, "camera").apply { mkdirs() }
            val file = java.io.File(dir, "IMG_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(this, FILE_AUTHORITY, file)
            val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingPhotoNoteId = noteId
            pendingCameraFile = file.absolutePath
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_TAKE_PHOTO)
        }.isSuccess
        if (!ok) Toast.makeText(this, "Aplikasi kamera tidak tersedia", Toast.LENGTH_SHORT).show()
    }

    /** Bagikan foto lampiran (salinan sementara, dihapus otomatis setelah 1 jam). */
    fun shareAttachment(attachment: NoteAttachment) {
        lifecycleScope.launch {
            val ok = runCatching {
                val file = withContext(Dispatchers.IO) { AttachmentStore.exportForShare(this@MainActivity, attachment.fileName) }
                val uri = androidx.core.content.FileProvider.getUriForFile(this@MainActivity, FILE_AUTHORITY, file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(send, "Bagikan foto"))
            }.onFailure { CrashReporter.logError(this@MainActivity, "Bagikan foto gagal", it) }.isSuccess
            if (!ok) Toast.makeText(this@MainActivity, "Foto gagal dibagikan", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addPhoto(noteId: Long, uri: Uri, tempFile: String?) {
        val repo = NotaraRepository.get(this)
        lifecycleScope.launch {
            val result = runCatching { repo.addAttachment(noteId, uri) }
                .onFailure { CrashReporter.logError(this@MainActivity, "Tambah foto gagal (${uri.scheme}://${uri.authority})", it) }
            tempFile?.let { withContext(Dispatchers.IO) { runCatching { java.io.File(it).delete() } } }
            Toast.makeText(
                this@MainActivity,
                result.fold(
                    { "Foto ditambahkan" },
                    { "Foto gagal ditambahkan: " + AttachmentStore.friendlyError(it) }
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onStop() {
        super.onStop()
        appViewModel.onAppBackground()
    }

    /**
     * Saat PIN aktif: isi aplikasi tidak bisa di-screenshot/direkam dan
     * pratinjaunya kosong di daftar aplikasi terbaru.
     */
    private fun applySecureFlag(secure: Boolean) {
        runCatching {
            if (secure) {
                window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // ------------------------------------------------------------------
    // Permintaan izin & pemilih file: SENGAJA memakai mekanisme klasik
    // (requestPermissions / startActivityForResult) dengan requestCode
    // kecil yang dikendalikan sendiri.
    //
    // JANGAN ganti kembali ke launcher activity-result Compose
    // (rememberLauncherForActivityResult / ActivityResultContracts /
    // registerForActivityResult): MainActivity adalah FragmentActivity
    // (dibutuhkan BiometricPrompt), dan FragmentActivity menolak
    // requestCode di atas 16 bit ("Can only use lower 16 bits for
    // requestCode"), sedangkan ActivityResultRegistry ComponentActivity
    // menghasilkan requestCode acak yang bisa melebihi batas itu.
    // Itulah penyebab force close startup v1.0/v1.1 di Tecno LH7n
    // (Android 14) saat izin notifikasi diminta.
    // ------------------------------------------------------------------

    /** Minta izin notifikasi (Android 13+) bila belum diberikan. */
    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            // Hasilnya tidak memblokir aplikasi; notifikasi saja yang
            // terpengaruh. runCatching agar OEM aneh tidak menjatuhkan app.
            runCatching {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQUEST_NOTIFICATION_PERMISSION
                )
            }
        }
    }

    /** Buka pemilih file sistem untuk export backup JSON. */
    fun launchExportDocument() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "notara-backup.json")
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_EXPORT_DOCUMENT)
        }.isSuccess
        if (!ok) {
            Toast.makeText(this, "Export gagal: pemilih file tidak tersedia", Toast.LENGTH_SHORT).show()
        }
    }

    /** Buka pemilih file sistem untuk import backup JSON. */
    fun launchImportDocument() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "*/*"))
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_IMPORT_DOCUMENT)
        }.isSuccess
        if (!ok) {
            Toast.makeText(this, "Import gagal: pemilih file tidak tersedia", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * v1.5: buka halaman izin "Akses notifikasi" Android untuk catat otomatis.
     * Cukup startActivity biasa (tanpa hasil); statusnya dicek ulang saat
     * kembali ke aplikasi.
     */
    fun openNotificationAccessSettings() {
        val opened = runCatching { startActivity(NotificationAccess.settingsIntent(this)) }.isSuccess ||
            runCatching { startActivity(NotificationAccess.fallbackIntent()) }.isSuccess
        if (!opened) {
            Toast.makeText(this, "Buka Pengaturan › Notifikasi › Akses notifikasi secara manual", Toast.LENGTH_LONG).show()
        }
    }

    /** v1.5: halaman Info aplikasi (untuk "Izinkan setelan terbatas" di Android 13+). */
    fun openAppInfo() {
        val ok = runCatching { startActivity(NotificationAccess.appInfoIntent(this)) }.isSuccess
        if (!ok) Toast.makeText(this, "Info aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Mekanisme klasik disengaja, lihat catatan di atas")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_TAKE_PHOTO) {
            val path = pendingCameraFile
            val noteId = pendingPhotoNoteId
            pendingCameraFile = null
            val file = path?.let { java.io.File(it) }
            if (resultCode == RESULT_OK && file != null && file.exists() && file.length() > 0 && noteId != 0L) {
                addPhoto(noteId, Uri.fromFile(file), file.absolutePath)
            } else {
                file?.delete()
                // Sebagian aplikasi kamera mengabaikan file tujuan dan mengirim URI sendiri.
                val returned = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (resultCode == RESULT_OK && returned != null && noteId != 0L) {
                    addPhoto(noteId, returned, null)
                } else if (resultCode == RESULT_OK) {
                    Toast.makeText(this, "Aplikasi kamera tidak mengirim foto. Coba lewat Galeri HP.", Toast.LENGTH_LONG).show()
                }
            }
            return
        }
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri ?: run {
            if (requestCode == REQUEST_PICK_IMAGE) {
                Toast.makeText(this, "Pemilih tidak mengirim foto. Coba lewat Galeri HP.", Toast.LENGTH_LONG).show()
            }
            return
        }
        when (requestCode) {
            REQUEST_EXPORT_DOCUMENT -> exportBackupTo(uri)
            REQUEST_IMPORT_DOCUMENT -> importBackupFrom(uri)
            REQUEST_BACKUP_FOLDER -> {
                val ok = runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }.onFailure { CrashReporter.logError(this, "Izin folder backup ditolak", it) }.isSuccess
                if (ok) {
                    appViewModel.setBackupFolder(uri)
                    Toast.makeText(this, "Folder backup dipilih", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Folder itu tidak bisa dipakai. Coba folder lain.", Toast.LENGTH_LONG).show()
                }
            }
            REQUEST_PICK_IMAGE -> {
                val noteId = pendingPhotoNoteId
                if (noteId != 0L) addPhoto(noteId, uri, null)
            }
        }
    }

    private fun exportBackupTo(uri: Uri) {
        // Data dibaca segar dari database saat hasil kembali, jadi tidak ada
        // callback/snapshot yang nyangkut bila activity dibuat ulang (mis.
        // rotasi) selagi pemilih file terbuka.
        val repo = NotaraRepository.get(this)
        lifecycleScope.launch {
            val ok = runCatching {
                val json = repo.exportJson()
                withContext(Dispatchers.IO) {
                    contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Tidak bisa membuka file tujuan")
                }
            }.onFailure { CrashReporter.logError(this@MainActivity, "Export backup gagal", it) }.isSuccess
            Toast.makeText(
                this@MainActivity,
                if (ok) "Backup berhasil diexport" else "Export gagal",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun importBackupFrom(uri: Uri) {
        val repo = NotaraRepository.get(this)
        lifecycleScope.launch {
            val message = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("File tidak bisa dibaca")
                }
                // v1.6: file backup terenkripsi (.ntbak) minta kata sandi dulu.
                if (BackupCrypto.isEncryptedBackup(bytes)) {
                    appViewModel.offerEncryptedImport(bytes)
                    return@runCatching null
                }
                val parsed = repo.importJson(String(bytes, Charsets.UTF_8))
                com.notara.app.ui.importSummary(parsed)
            }.getOrElse {
                CrashReporter.logError(this@MainActivity, "Import backup gagal", it)
                "Import gagal: file backup tidak valid"
            }
            if (message != null) Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        // Semua requestCode WAJIB < 0x10000 (batas FragmentActivity).
        private const val REQUEST_NOTIFICATION_PERMISSION = 1001
        private const val REQUEST_EXPORT_DOCUMENT = 1002
        private const val REQUEST_IMPORT_DOCUMENT = 1003
        private const val REQUEST_BACKUP_FOLDER = 1004
        private const val REQUEST_PICK_IMAGE = 1005
        private const val REQUEST_TAKE_PHOTO = 1006
        private const val REQUEST_MEDIA_PERMISSION = 1007
        private const val STATE_PHOTO_NOTE = "pending_photo_note"
        private const val STATE_CAMERA_FILE = "pending_camera_file"
        const val FILE_AUTHORITY = "com.notara.app.fileprovider"
    }
}

private data class TabItem(val label: String, val selected: ImageVector, val normal: ImageVector)

private val Tabs = listOf(
    TabItem("Catatan", Icons.Filled.EditNote, Icons.Outlined.EditNote),
    TabItem("Pengingat", Icons.Filled.Checklist, Icons.Outlined.Checklist),
    TabItem("Kalender", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    TabItem("Keuangan", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    TabItem("Pengaturan", Icons.Filled.Settings, Icons.Outlined.Settings)
)

private val TabBarHeight = 50.dp

@Composable
private fun NotaraRoot(vm: AppViewModel, activity: MainActivity) {
    val c = Ios.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current
    val locked by vm.locked.collectAsStateWithLifecycle()
    val dbError by vm.dbError.collectAsStateWithLifecycle()

    val notesVm: NotesViewModel = viewModel()
    val remindersVm: RemindersViewModel = viewModel()
    val calendarVm: CalendarViewModel = viewModel()
    val financeVm: FinanceViewModel = viewModel()
    val pendingFinance by financeVm.pendingCount.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    // null = tidak ada halaman catatan; 0 = catatan baru; selain itu id catatan.
    var noteRoute by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastNoteRoute by rememberSaveable { mutableStateOf(0L) }
    var reminderCreate by remember { mutableIntStateOf(0) }
    var eventCreate by remember { mutableIntStateOf(0) }
    var financeCreate by remember { mutableIntStateOf(0) }
    // Isi aplikasi baru disusun setelah kunci pertama kali dibuka.
    var everUnlocked by rememberSaveable { mutableStateOf(!locked) }
    var lastCrash by remember { mutableStateOf(vm.readLastCrash()) }
    val clipboard = LocalClipboardManager.current
    val holder = rememberSaveableStateHolder()

    fun openNote(id: Long) {
        lastNoteRoute = id
        noteRoute = id
    }

    LaunchedEffect(locked) {
        if (locked) {
            focusManager.clearFocus(force = true)
        } else {
            everUnlocked = true
            // Tunda sebentar agar UI tampil dulu sebelum dialog izin muncul.
            delay(1_000)
            activity.requestNotificationPermissionIfNeeded()
        }
    }

    // v1.6: notifikasi keuangan/backup meminta tab tertentu.
    val openTab by vm.openTabRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openTab) {
        if (openTab >= 0) {
            noteRoute = null
            tab = openTab.coerceIn(0, Tabs.size - 1)
            vm.openTabRequest.value = -1
        }
    }

    // Pesan gagal simpan/hapus dari ViewModel.
    LaunchedEffect(Unit) {
        vm.repo.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    BackHandler(enabled = locked) { activity.moveTaskToBack(true) }
    BackHandler(enabled = !locked && noteRoute == null && tab != 0) { tab = 0 }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentBottom = TabBarHeight + navBottom

    Box(Modifier.fillMaxSize().background(c.groupedBackground)) {
        if (everUnlocked) {
            Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics { } else Modifier)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "tabs",
                    modifier = Modifier.fillMaxSize()
                ) { current ->
                    holder.SaveableStateProvider(current) {
                        when (current) {
                            0 -> NotesScreen(
                                vm = notesVm,
                                bottomPadding = contentBottom,
                                onOpenNote = { openNote(it) },
                                onNewNote = { openNote(0L) },
                                onOpenReminders = { tab = 1 },
                                onOpenCalendar = { tab = 2 }
                            )
                            1 -> RemindersScreen(
                                vm = remindersVm,
                                bottomPadding = contentBottom,
                                createRequest = reminderCreate,
                                onCreateHandled = { reminderCreate = 0 },
                                onOpenCalendarAt = { day ->
                                    calendarVm.select(day)
                                    tab = 2
                                }
                            )
                            2 -> CalendarScreen(
                                vm = calendarVm,
                                bottomPadding = contentBottom,
                                createRequest = eventCreate,
                                onCreateHandled = { eventCreate = 0 },
                                onOpenReminders = { tab = 1 }
                            )
                            3 -> FinanceScreen(
                                vm = financeVm,
                                bottomPadding = contentBottom,
                                createRequest = financeCreate,
                                onCreateHandled = { financeCreate = 0 },
                                onOpenNotificationAccess = { activity.openNotificationAccessSettings() },
                                onOpenAppInfo = { activity.openAppInfo() }
                            )
                            else -> SettingsScreen(
                                vm = vm,
                                bottomPadding = contentBottom,
                                onExport = { activity.launchExportDocument() },
                                onImport = { activity.launchImportDocument() },
                                onPickBackupFolder = { activity.launchPickBackupFolder() }
                            )
                        }
                    }
                }

                TabBar(
                    selected = tab,
                    badges = mapOf(3 to pendingFinance),
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onSelect = { index ->
                        if (index != tab) haptics.tick()
                        tab = index
                    },
                    onLongPress = { index ->
                        // Tekan lama ikon tab = buat item baru di tab itu.
                        haptics.longPress()
                        when (index) {
                            0 -> openNote(0L)
                            1 -> { tab = 1; reminderCreate++ }
                            2 -> { tab = 2; eventCreate++ }
                            3 -> { tab = 3; financeCreate++ }
                        }
                    }
                )

                // Halaman catatan didorong dari kanan, menutupi tab bar.
                AnimatedVisibility(
                    visible = noteRoute != null,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    NoteScreen(
                        noteId = noteRoute ?: lastNoteRoute,
                        vm = notesVm,
                        onBack = { noteRoute = null },
                        onPickPhoto = { activity.launchPickImage(it) },
                        onPickPhotoSystem = { activity.launchSystemPhotoPicker(it) },
                        onTakePhoto = { activity.launchCamera(it) },
                        onSharePhoto = { activity.shareAttachment(it) }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = locked,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(250)) + slideOutVertically(tween(300)) { -it / 6 }
        ) {
            // Lapisan kunci menelan semua sentuhan agar isi di bawahnya tak tersentuh.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                LockScreen(vm)
            }
        }
    }

    if (!locked) {
        // v1.6.2: galeri HP di dalam Notara.
        val galleryFor by vm.galleryRequest.collectAsStateWithLifecycle()
        val galleryVersion by vm.galleryVersion.collectAsStateWithLifecycle()
        if (galleryFor != 0L) {
            androidx.compose.runtime.key(galleryVersion) {
                DeviceGalleryDialog(
                    partialAccess = DeviceGallery.hasPartialAccess(context),
                    onDismiss = { vm.galleryRequest.value = 0L },
                    onPicked = { uris -> activity.addPhotos(galleryFor, uris) },
                    onRequestMore = { activity.requestMorePhotos() },
                    onUseSystemPicker = { activity.launchSystemPhotoPicker(galleryFor) }
                )
            }
        }

        // v1.6: import backup terenkripsi menunggu kata sandi.
        val pendingEncrypted by vm.pendingEncryptedImport.collectAsStateWithLifecycle()
        if (pendingEncrypted != null) {
            EncryptedImportDialog(vm = vm)
        }

        dbError?.let { message ->
            IosAlert(
                title = "Database bermasalah",
                message = "$message\n\nDetailnya tercatat di Pengaturan › Tentang › Log diagnostik. Datamu tidak dihapus.",
                confirmText = "Mengerti",
                dismissText = "Tutup",
                onConfirm = { },
                onDismiss = { vm.repo.dbError.value = null }
            )
        }

        lastCrash?.let { trace ->
            AlertDialog(
                onDismissRequest = {
                    vm.clearLastCrash()
                    lastCrash = null
                },
                containerColor = c.elevated,
                shape = RoundedCornerShape(16.dp),
                title = { Text("Error pada sesi sebelumnya", color = c.label, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text("Notara sempat force close. Salin laporan ini dan kirim ke pengembang:", color = c.label)
                        SelectionContainer {
                            Text(trace, fontSize = 11.sp, color = c.secondaryLabel, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(trace))
                        Toast.makeText(context, "Laporan disalin", Toast.LENGTH_SHORT).show()
                    }) { Text("Salin laporan", color = c.accent) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        vm.clearLastCrash()
                        lastCrash = null
                    }) { Text("Tutup", color = c.accent) }
                }
            )
        }
    }
}

/** Tab bar tembus pandang ala iOS: garis rambut di atas, ikon memantul saat dipilih. */
@Composable
private fun TabBar(
    selected: Int,
    badges: Map<Int, Int>,
    modifier: Modifier,
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit
) {
    val c = Ios.colors
    Column(
        modifier
            .fillMaxWidth()
            .background(c.bar)
            .pointerInput(Unit) { detectTapGestures { } }
            .navigationBarsPadding()
    ) {
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .height(TabBarHeight)
        ) {
            Tabs.forEachIndexed { index, item ->
                val isSelected = index == selected
                val scale by animateFloatAsState(
                    if (isSelected) 1f else 0.92f,
                    spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow),
                    label = "tabScale"
                )
                val tint = if (isSelected) c.accent else c.gray
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .bounceClick(
                            pressedScale = 0.85f,
                            onLongClick = if (index < Tabs.size - 1) ({ onLongPress(index) }) else null,
                            onClick = { onSelect(index) }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    Box {
                        Icon(
                            if (isSelected) item.selected else item.normal,
                            contentDescription = item.label,
                            tint = tint,
                            modifier = Modifier
                                .size(26.dp)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                        )
                        // v1.5: titik merah = ada transaksi otomatis yang perlu dicek.
                        if ((badges[index] ?: 0) > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .size(9.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(c.red)
                            )
                        }
                    }
                    Text(item.label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}
