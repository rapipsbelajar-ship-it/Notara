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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.notara.app.ui.GlassBar
import com.notara.app.ui.GlassTab
import com.notara.app.ui.GlassTabBar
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
import com.notara.app.ui.GlobalSearchScreen
import com.notara.app.ui.TodayScreen
import com.notara.app.ui.TodayViewModel
import com.notara.app.ui.SelfScreen
import com.notara.app.ui.SelfViewModel
import com.notara.app.ui.StudyScreen
import com.notara.app.ui.StudyViewModel
import com.notara.app.ui.VaultScreen
import com.notara.app.ui.VaultViewModel
import com.notara.app.ui.SyncScreen
import com.notara.app.ui.VoiceRecorderSheet
import com.notara.app.data.SecretVault
import com.notara.app.sync.LanSyncServer
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.WbSunny
import com.notara.app.ui.ReceiptReadingOverlay
import com.notara.app.ui.ReceiptSource
import com.notara.app.ui.ReportFormat
import com.notara.app.data.FinanceReport
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.FinanceTx
import com.notara.app.data.Reminder
import com.notara.app.data.TxType
import com.notara.app.ui.ios.Hairline
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.rememberHaptics
import com.notara.app.ui.resolveDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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
 * v1.7: menu bawah kaca melayang (GlassTabBar) dengan gelembung yang bisa digeser.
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
            pendingReceiptFile = it.getString(STATE_RECEIPT_FILE)
            pendingReportMonth = it.getLong(STATE_REPORT_MONTH, 0L)
            pendingReportFormat = it.getString(STATE_REPORT_FORMAT)
            pendingVoiceNoteId = it.getLong(STATE_VOICE_NOTE, 0L)
        }
        handleOpenTab(intent)
        // v1.8: isi dari menu Bagikan aplikasi lain (sekali saja, bukan saat layar dibuat ulang).
        if (savedInstanceState == null) handleShareIntent(intent)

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
        handleShareIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_PHOTO_NOTE, pendingPhotoNoteId)
        pendingCameraFile?.let { outState.putString(STATE_CAMERA_FILE, it) }
        pendingReceiptFile?.let { outState.putString(STATE_RECEIPT_FILE, it) }
        outState.putLong(STATE_REPORT_MONTH, pendingReportMonth)
        outState.putLong(STATE_VOICE_NOTE, pendingVoiceNoteId)
        pendingReportFormat?.let { outState.putString(STATE_REPORT_FORMAT, it) }
    }

    /** v1.6: notifikasi keuangan/backup membuka tab tertentu. */
    private fun handleOpenTab(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val tab = intent.getIntExtra(FinanceNotifications.EXTRA_OPEN_TAB, -1)
        if (tab >= 0) {
            appViewModel.openTabRequest.value = tab
            intent.removeExtra(FinanceNotifications.EXTRA_OPEN_TAB)
        }
        // v1.9: tombol catat cepat di widget (dikerjakan setelah kunci dibuka).
        intent.getStringExtra(EXTRA_QUICK_ADD)?.let { kind ->
            appViewModel.quickAddRequest.value = kind
            intent.removeExtra(EXTRA_QUICK_ADD)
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

    /** v2.8: pilih folder stiker WhatsApp (sekali saja, hanya izin baca folder itu). */
    fun launchPickStickerFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            if (Build.VERSION.SDK_INT >= 26) {
                putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, com.notara.app.media.StickerFolder.startUri())
            }
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_STICKER_FOLDER)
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
        if (noteId == RECEIPT_GALLERY) {
            appViewModel.galleryRequest.value = 0L
            launchReceiptSystemPicker()
            return
        }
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
        if (requestCode == REQUEST_RECORD_AUDIO) {
            val noteId = pendingVoiceNoteId
            pendingVoiceNoteId = 0L
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted && noteId != 0L) {
                appViewModel.voiceRecordRequest.value = noteId
            } else if (!granted) {
                Toast.makeText(this, "Izin mikrofon ditolak. Nyalakan di Pengaturan HP › Aplikasi › Notara › Izin.", Toast.LENGTH_LONG).show()
            }
            return
        }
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
        if (noteId == RECEIPT_GALLERY) {
            uris.firstOrNull()?.let { appViewModel.scanReceipt(it, null) }
            return
        }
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
        // v2.0: brankas rahasia ditutup & sinkron laptop dimatikan saat aplikasi ditinggal.
        if (!isChangingConfigurations) {
            SecretVault.close()
            LanSyncServer.stop("Berhenti: Notara ditutup atau layar HP mati")
        }
    }

    // ------------------------------------------------------------------ v2.0

    /** Rekam suara untuk catatan [noteId]; minta izin mikrofon dulu bila perlu. */
    fun launchRecordVoice(noteId: Long) {
        if (noteId == 0L) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            appViewModel.voiceRecordRequest.value = noteId
            return
        }
        pendingVoiceNoteId = noteId
        val ok = runCatching {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_RECORD_AUDIO)
        }.isSuccess
        if (!ok) Toast.makeText(this, "Izin mikrofon tidak bisa diminta", Toast.LENGTH_SHORT).show()
    }

    private var pendingVoiceNoteId: Long = 0L

    // ------------------------------------------------------------------ v1.8

    private var pendingReceiptFile: String? = null
    private var pendingReportMonth: Long = 0L
    private var pendingReportFormat: String? = null

    /** Scan struk: foto dari kamera, Galeri HP di Notara, atau pemilih foto sistem. */
    fun startReceiptScan(source: ReceiptSource) {
        when (source) {
            ReceiptSource.CAMERA -> launchReceiptCamera()
            ReceiptSource.SYSTEM_PICKER -> launchReceiptSystemPicker()
            ReceiptSource.GALLERY -> {
                pendingPhotoNoteId = RECEIPT_GALLERY
                if (DeviceGallery.hasAnyAccess(this)) {
                    appViewModel.galleryRequest.value = RECEIPT_GALLERY
                } else {
                    val ok = runCatching {
                        ActivityCompat.requestPermissions(this, DeviceGallery.permissions(), REQUEST_MEDIA_PERMISSION)
                    }.isSuccess
                    if (!ok) launchReceiptSystemPicker()
                }
            }
        }
    }

    private fun launchReceiptCamera() {
        val ok = runCatching {
            val dir = java.io.File(cacheDir, "camera").apply { mkdirs() }
            val file = java.io.File(dir, "STRUK_${System.currentTimeMillis()}.jpg")
            val uri = androidx.core.content.FileProvider.getUriForFile(this, FILE_AUTHORITY, file)
            val intent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingReceiptFile = file.absolutePath
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_RECEIPT_CAMERA)
        }.isSuccess
        if (!ok) Toast.makeText(this, "Aplikasi kamera tidak tersedia", Toast.LENGTH_SHORT).show()
    }

    private fun launchReceiptSystemPicker() {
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
                startActivityForResult(intent, REQUEST_RECEIPT_PICK)
            }.isSuccess
        }
        if (!ok) Toast.makeText(this, "Pemilih foto tidak tersedia", Toast.LENGTH_SHORT).show()
    }

    /** Laporan bulanan: pengguna memilih folder & nama file di penyimpanan HP. */
    fun launchExportReport(monthStart: Long, format: ReportFormat) {
        pendingReportMonth = monthStart
        pendingReportFormat = format.name
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = format.mimeType
            putExtra(Intent.EXTRA_TITLE, FinanceReport.fileName(monthStart, format.extension))
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_EXPORT_REPORT)
        }.isSuccess
        if (!ok) Toast.makeText(this, "Pemilih file tidak tersedia", Toast.LENGTH_SHORT).show()
    }

    /**
     * Simpan cepat: teks, link, atau foto yang dibagikan dari aplikasi lain jadi
     * catatan baru. Catatan disimpan langsung; isinya baru terlihat setelah kunci dibuka.
     */
    private fun handleShareIntent(intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val result = runCatching {
            val type = intent.type.orEmpty()
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            val subject = intent.getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString()
            val streams = buildList {
                if (action == Intent.ACTION_SEND) {
                    androidx.core.content.IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { add(it) }
                } else {
                    androidx.core.content.IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { addAll(it) }
                }
                intent.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i)?.uri?.let { add(it) } }
            }.distinct()
            val images = streams.filter { uri ->
                val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
                mime.startsWith("image/") || (mime.isEmpty() && type.startsWith("image/"))
            }
            appViewModel.saveShared(subject, text, images)
        }
        result.onFailure {
            CrashReporter.logError(this, "Isi dari aplikasi lain tidak bisa dibaca", it)
            Toast.makeText(this, "Isi yang dibagikan tidak bisa dibaca", Toast.LENGTH_SHORT).show()
        }
        // Jangan diproses ulang (mis. saat onNewIntent berikutnya atau dibuka dari riwayat).
        setIntent(Intent(this, MainActivity::class.java))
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
        // v2.1: pemilih suara.
        if (requestCode == REQUEST_RINGTONE) {
            if (resultCode == RESULT_OK) {
                @Suppress("DEPRECATION")
                val picked = data?.getParcelableExtra<Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                // "Bawaan" dari pemilih = suara notifikasi HP.
                val isDefault = picked == null || android.media.RingtoneManager.isDefault(picked)
                deliverSound(if (isDefault) null else picked.toString())
            } else pendingSoundTarget = null
            return
        }
        if (requestCode == REQUEST_AUDIO_FILE) {
            val source = data?.data
            if (resultCode == RESULT_OK && source != null) {
                val app = applicationContext
                lifecycleScope.launch {
                    val copied = withContext(Dispatchers.IO) { com.notara.app.sound.SoundStore.importFile(app, source) }
                    if (copied == null) {
                        pendingSoundTarget = null
                        Toast.makeText(this@MainActivity, "File itu tidak bisa dipakai (maks 15 MB).", Toast.LENGTH_LONG).show()
                    } else deliverSound(copied)
                }
            } else pendingSoundTarget = null
            return
        }
        // v1.8: scan struk & laporan bulanan.
        if (requestCode == REQUEST_RECEIPT_CAMERA) {
            val file = pendingReceiptFile?.let { java.io.File(it) }
            pendingReceiptFile = null
            if (resultCode == RESULT_OK && file != null && file.exists() && file.length() > 0) {
                appViewModel.scanReceipt(null, file)
            } else {
                file?.delete()
                val returned = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (resultCode == RESULT_OK && returned != null) appViewModel.scanReceipt(returned, null)
                else if (resultCode == RESULT_OK) Toast.makeText(this, "Aplikasi kamera tidak mengirim foto. Coba lewat Galeri HP.", Toast.LENGTH_LONG).show()
            }
            return
        }
        if (requestCode == REQUEST_RECEIPT_PICK) {
            val uri = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            if (resultCode == RESULT_OK && uri != null) appViewModel.scanReceipt(uri, null)
            return
        }
        if (requestCode == REQUEST_EXPORT_REPORT) {
            val uri = data?.data
            val format = pendingReportFormat?.let { name -> ReportFormat.entries.firstOrNull { it.name == name } }
            val month = pendingReportMonth
            pendingReportFormat = null
            if (resultCode == RESULT_OK && uri != null && format != null && month != 0L) {
                appViewModel.exportReport(uri, month, format)
            }
            return
        }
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
            REQUEST_STICKER_FOLDER -> {
                val ok = runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }.onFailure { CrashReporter.logError(this, "Izin folder stiker ditolak", it) }.isSuccess
                if (ok) com.notara.app.media.StickerFolder.set(this, uri)
                else Toast.makeText(this, "Folder itu tidak bisa dibaca. Coba folder lain.", Toast.LENGTH_LONG).show()
            }
            REQUEST_PICK_IMAGE -> {
                val noteId = pendingPhotoNoteId
                if (noteId != 0L) addPhoto(noteId, uri, null)
            }
        }
    }

    // ------------------------------------------------------------------ v2.1
    // Pemilih suara: nada HP (pemilih sistem) atau file lagu sendiri. Hasilnya
    // dikirim lewat SoundPickBus ke layar yang meminta ([pendingSoundTarget]).

    private var pendingSoundTarget: String? = null

    fun launchRingtonePicker(target: String, current: String?) {
        pendingSoundTarget = target
        val intent = Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_NOTIFICATION or android.media.RingtoneManager.TYPE_ALARM or android.media.RingtoneManager.TYPE_RINGTONE)
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "Pilih suara")
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            current?.takeIf { !it.startsWith("content://$FILE_AUTHORITY") }?.let {
                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it))
            }
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_RINGTONE)
        }.isSuccess
        if (!ok) Toast.makeText(this, "Pemilih nada tidak tersedia di HP ini. Coba pilih file lagu.", Toast.LENGTH_LONG).show()
    }

    fun launchAudioFilePicker(target: String) {
        pendingSoundTarget = target
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_AUDIO_FILE)
        }.isSuccess
        if (!ok) Toast.makeText(this, "Pemilih file tidak tersedia", Toast.LENGTH_SHORT).show()
    }

    private fun deliverSound(uri: String?) {
        val target = pendingSoundTarget ?: return
        pendingSoundTarget = null
        com.notara.app.sound.SoundPickBus.result.value = com.notara.app.sound.SoundPick(target, uri)
    }

    // v1.9: export/import dijalankan di ViewModel (tidak terputus saat layar diputar).
    private fun exportBackupTo(uri: Uri) = appViewModel.exportBackup(uri)

    private fun importBackupFrom(uri: Uri) = appViewModel.importBackup(uri)

    companion object {
        // Semua requestCode WAJIB < 0x10000 (batas FragmentActivity).
        private const val REQUEST_NOTIFICATION_PERMISSION = 1001
        private const val REQUEST_EXPORT_DOCUMENT = 1002
        private const val REQUEST_IMPORT_DOCUMENT = 1003
        private const val REQUEST_BACKUP_FOLDER = 1004
        private const val REQUEST_PICK_IMAGE = 1005
        private const val REQUEST_TAKE_PHOTO = 1006
        private const val REQUEST_MEDIA_PERMISSION = 1007
        private const val REQUEST_RECEIPT_CAMERA = 1008
        private const val REQUEST_RECEIPT_PICK = 1009
        private const val REQUEST_EXPORT_REPORT = 1010
        // v2.0
        private const val REQUEST_RECORD_AUDIO = 1011
        // v2.1: pemilih suara notifikasi.
        private const val REQUEST_RINGTONE = 1013
        private const val REQUEST_AUDIO_FILE = 1014
        // v2.8
        private const val REQUEST_STICKER_FOLDER = 1015
        private const val STATE_PHOTO_NOTE = "pending_photo_note"
        private const val STATE_CAMERA_FILE = "pending_camera_file"
        private const val STATE_RECEIPT_FILE = "pending_receipt_file"
        private const val STATE_REPORT_MONTH = "pending_report_month"
        private const val STATE_REPORT_FORMAT = "pending_report_format"
        private const val STATE_VOICE_NOTE = "pending_voice_note"

        // v2.0: nomor layar (nilai lama 0-4 tetap dipakai notifikasi & widget).
        const val SCREEN_NOTES = 0
        const val SCREEN_REMINDERS = 1
        const val SCREEN_CALENDAR = 2
        const val SCREEN_FINANCE = 3
        const val SCREEN_SETTINGS = 4
        const val SCREEN_TODAY = 5
        const val SCREEN_SELF = 6
        // v2.1: layar Belajar (timer fokus, jadwal, tugas) dan Diri › Jaga diri.
        const val SCREEN_STUDY = 7
        const val SCREEN_GUARD = 8

        /** Penanda galeri Notara sedang dipakai untuk scan struk (bukan id catatan). */
        const val RECEIPT_GALLERY = -1L
        const val FILE_AUTHORITY = "com.notara.app.fileprovider"
        /** v1.9: widget catat cepat ("EXPENSE", "INCOME", "SCAN"). */
        const val EXTRA_QUICK_ADD = "quick_add"
    }
}

/**
 * v2.3: menu bawah 4 tab (standar 3-5 tab): Hari ini, Catatan, Jadwal (Pengingat ·
 * Kalender), Keuangan. Diri dibuka dari Hari ini; Pengaturan dari roda gigi.
 * [TabScreens] = nomor layar utama tiap posisi tab (Jadwal juga mencakup Kalender).
 */
private val Tabs = listOf(
    GlassTab("Hari ini", Icons.Filled.WbSunny, Icons.Outlined.WbSunny),
    GlassTab("Catatan", Icons.Filled.EditNote, Icons.Outlined.EditNote),
    GlassTab("Jadwal", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    GlassTab("Keuangan", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet)
)
private val TabScreens = listOf(
    MainActivity.SCREEN_TODAY, MainActivity.SCREEN_NOTES, MainActivity.SCREEN_REMINDERS, MainActivity.SCREEN_FINANCE
)
private const val TAB_SCHEDULE = 2

/** Posisi tab untuk nomor layar (Pengingat & Kalender sama-sama di tab Jadwal). */
private fun tabIndexOf(screen: Int): Int = when (screen) {
    MainActivity.SCREEN_REMINDERS, MainActivity.SCREEN_CALENDAR -> TAB_SCHEDULE
    else -> TabScreens.indexOf(screen)
}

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
    val todayVm: TodayViewModel = viewModel()
    val selfVm: SelfViewModel = viewModel()
    val studyVm: StudyViewModel = viewModel()
    val vaultVm: VaultViewModel = viewModel()
    val pendingFinance by financeVm.pendingCount.collectAsStateWithLifecycle()
    val vaultShortcut by vaultVm.shortcut.collectAsStateWithLifecycle()

    // v2.0: [tab] = nomor layar (lihat MainActivity.SCREEN_*). Dibuka di Hari ini.
    var tab by rememberSaveable { mutableIntStateOf(MainActivity.SCREEN_TODAY) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var vaultOpen by rememberSaveable { mutableStateOf(false) }
    var syncOpen by rememberSaveable { mutableStateOf(false) }
    // v2.8: Tempat sampah (dari Catatan atau Pengaturan).
    var trashOpen by rememberSaveable { mutableStateOf(false) }
    // v2.1: layar Belajar menutupi tab (seperti Pengaturan).
    var studyOpen by rememberSaveable { mutableStateOf(false) }
    // v2.3: Diri juga menutupi tab (dibuka dari Hari ini).
    var selfOpen by rememberSaveable { mutableStateOf(false) }
    // v2.3: bagian Jadwal terakhir (Pengingat / Kalender) saat tab Jadwal diketuk.
    var lastSchedule by rememberSaveable { mutableIntStateOf(MainActivity.SCREEN_REMINDERS) }
    if (tab == MainActivity.SCREEN_REMINDERS || tab == MainActivity.SCREEN_CALENDAR) lastSchedule = tab
    // Diri dulu tab (state lama 6): buka sebagai lapisan di atas Hari ini.
    if (tab == MainActivity.SCREEN_SELF) {
        tab = MainActivity.SCREEN_TODAY
        selfOpen = true
    }
    // v2.3: fitur tambahan (saklar di Pengaturan).
    val extrasVersion by com.notara.app.features.Extras.changes(context).collectAsStateWithLifecycle()
    val studyOn = remember(extrasVersion) { com.notara.app.features.Extras.study(context) }
    val syncOn = remember(extrasVersion) { com.notara.app.features.Extras.laptopSync(context) }
    if (!studyOn && studyOpen) studyOpen = false
    if (!syncOn && syncOpen) syncOpen = false
    // Layar Pengaturan lama (versi tab) disimpan di state 4: arahkan ke Pengaturan baru.
    if (tab == MainActivity.SCREEN_SETTINGS) {
        tab = MainActivity.SCREEN_TODAY
        settingsOpen = true
    }
    // null = tidak ada halaman catatan; 0 = catatan baru; selain itu id catatan.
    var noteRoute by rememberSaveable { mutableStateOf<Long?>(null) }
    var lastNoteRoute by rememberSaveable { mutableStateOf(0L) }
    var reminderCreate by remember { mutableIntStateOf(0) }
    var eventCreate by remember { mutableIntStateOf(0) }
    var financeCreate by remember { mutableIntStateOf(0) }
    var financeCreateType by remember { mutableStateOf(TxType.EXPENSE) }
    // v2.2: tombol + di tengah menu bawah (bisa dimatikan di Pengaturan).
    val financeUiVersion by com.notara.app.finance.FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val centerAddOn = remember(financeUiVersion) { com.notara.app.finance.FinanceUiPrefs.centerAdd(context) }
    // Isi aplikasi baru disusun setelah kunci pertama kali dibuka.
    var everUnlocked by rememberSaveable { mutableStateOf(!locked) }
    var lastCrash by remember { mutableStateOf(vm.readLastCrash()) }
    // v1.8: pencarian global dan item yang dibuka dari hasilnya.
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var reminderOpen by remember { mutableStateOf<Reminder?>(null) }
    var eventOpen by remember { mutableStateOf<Event?>(null) }
    var txOpen by remember { mutableStateOf<FinanceTx?>(null) }
    val receiptResult by vm.receiptResult.collectAsStateWithLifecycle()
    val receiptReading by vm.receiptReading.collectAsStateWithLifecycle()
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
            // v1.9: diminta sekali per sesi aplikasi, bukan setiap kunci dibuka.
            if (!vm.notificationAsked) {
                vm.notificationAsked = true
                delay(1_000)
                activity.requestNotificationPermissionIfNeeded()
            }
        }
    }

    // v1.6: notifikasi keuangan/backup meminta tab tertentu.
    val openTab by vm.openTabRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openTab) {
        if (openTab >= 0) {
            noteRoute = null
            trashOpen = false
            vaultOpen = false
            syncOpen = false
            if (openTab == MainActivity.SCREEN_SETTINGS) {
                settingsOpen = true
            } else if (openTab == MainActivity.SCREEN_STUDY && studyOn) {
                settingsOpen = false
                searchOpen = false
                studyOpen = true
            } else if (openTab == MainActivity.SCREEN_GUARD || openTab == MainActivity.SCREEN_SELF) {
                settingsOpen = false
                studyOpen = false
                searchOpen = false
                if (openTab == MainActivity.SCREEN_GUARD) selfVm.section.value = 2
                tab = MainActivity.SCREEN_TODAY
                selfOpen = true
            } else {
                studyOpen = false
                settingsOpen = false
                selfOpen = false
                tab = when {
                    // Belajar mati: tugas sekolah tetap pengingat biasa di Jadwal.
                    openTab == MainActivity.SCREEN_STUDY -> MainActivity.SCREEN_REMINDERS
                    openTab in TabScreens || openTab == MainActivity.SCREEN_CALENDAR -> openTab
                    else -> MainActivity.SCREEN_TODAY
                }
            }
            vm.openTabRequest.value = -1
        }
    }

    // Pesan gagal simpan/hapus dari ViewModel.
    LaunchedEffect(Unit) {
        vm.repo.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    BackHandler(enabled = locked) { activity.moveTaskToBack(true) }
    BackHandler(enabled = !locked && noteRoute == null && tab != MainActivity.SCREEN_TODAY) { tab = MainActivity.SCREEN_TODAY }
    BackHandler(enabled = !locked && noteRoute == null && searchOpen) { searchOpen = false }

    // v1.8: hasil scan struk diperiksa di tab Keuangan.
    LaunchedEffect(receiptResult, locked) {
        if (receiptResult != null && !locked) {
            noteRoute = null
            searchOpen = false
            settingsOpen = false
            vaultOpen = false
            syncOpen = false
            selfOpen = false
            tab = 3
        }
    }

    // v1.8: catatan dari Simpan cepat (menu Bagikan) dibuka setelah kunci dibuka.
    val openNoteId by vm.openNoteRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openNoteId, locked) {
        if (openNoteId != 0L && !locked) {
            // Tunggu catatannya muncul di daftar agar editor tidak terbuka kosong.
            kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                notesVm.allNotes.first { list -> list?.any { it.id == openNoteId } == true }
            }
            searchOpen = false
            settingsOpen = false
            vaultOpen = false
            syncOpen = false
            selfOpen = false
            tab = 0
            openNote(openNoteId)
            vm.openNoteRequest.value = 0L
        }
    }

    // v1.9: catat cepat dari widget layar utama (setelah kunci dibuka).
    val quickAdd by vm.quickAddRequest.collectAsStateWithLifecycle()
    LaunchedEffect(quickAdd, locked) {
        val kind = quickAdd ?: return@LaunchedEffect
        if (locked) return@LaunchedEffect
        vm.quickAddRequest.value = null
        noteRoute = null
        searchOpen = false
        settingsOpen = false
        vaultOpen = false
        syncOpen = false
        selfOpen = false
        studyOpen = false
        tab = 3
        when (kind) {
            "SCAN" -> activity.startReceiptScan(ReceiptSource.CAMERA)
            "INCOME" -> { financeCreateType = TxType.INCOME; financeCreate++ }
            else -> { financeCreateType = TxType.EXPENSE; financeCreate++ }
        }
    }

    // v2.6: ajakan menyiapkan backup di Hari ini, sampai backup otomatisnya benar-benar jalan.
    val backupState by vm.backupState.collectAsStateWithLifecycle()
    val backupLoaded by vm.backupLoaded.collectAsStateWithLifecycle()
    val backupPrompt = remember(backupState, backupLoaded, tab) {
        if (backupLoaded) com.notara.app.backup.BackupPrompt.kind(backupState, backupState.snoozedUntil, System.currentTimeMillis()) else null
    }
    var backupGuide by rememberSaveable { mutableStateOf(false) }
    // Backup terjadwal bisa selesai/gagal saat Notara di latar.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { vm.refreshBackupState() }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // v1.7: menu bawah melayang; daftar diberi ruang agar item terakhir tidak tertutup.
    val contentBottom = GlassBar.Occupied + navBottom

    // v1.7: isi tab direkam ke GraphicsLayer supaya menu kaca bisa memburamkannya
    // (Android 12+ dan efek kaca menyala). Selain itu bar memakai warna tembus biasa.
    val glassBlurOn by vm.glassBlur.collectAsStateWithLifecycle()
    val useBlur = glassBlurOn && GlassBar.blurSupported
    val backdrop = rememberGraphicsLayer()
    var backdropOrigin by remember { mutableStateOf(Offset.Zero) }

    // v1.9: saat terkunci, isi aplikasi tidak disusun sama sekali. Dulu lembar, dialog,
    // dan penampil foto yang sedang terbuka tetap tampil di atas layar kunci (karena
    // jendelanya terpisah). State layar disimpan di [rootHolder] dan kembali saat dibuka.
    val rootHolder = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(c.groupedBackground)) {
        if (everUnlocked && !locked) rootHolder.SaveableStateProvider("root") {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { backdropOrigin = it.positionInRoot() }
                        .then(
                            if (useBlur) Modifier.drawWithContent {
                                backdrop.record { this@drawWithContent.drawContent() }
                                drawLayer(backdrop)
                            } else Modifier
                        )
                ) {
                // v2.5: pindah tab bergeser searah urutan tab (kiri/kanan) + memudar;
                // Pengingat <-> Kalender cukup memudar. Saat lapisan (catatan, Diri, Pengaturan, ...)
                // menutupi tab, isi tab bergeser sedikit ke kiri dan meredup seperti tumpukan halaman.
                val overlayOn = noteRoute != null || selfOpen || settingsOpen || (studyOpen && studyOn) ||
                    vaultOpen || (syncOpen && syncOn) || searchOpen
                val pushed by animateFloatAsState(
                    if (overlayOn) 1f else 0f,
                    spring(dampingRatio = 0.95f, stiffness = Spring.StiffnessMediumLow),
                    label = "pushed"
                )
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val from = tabIndexOf(initialState)
                        val to = tabIndexOf(targetState)
                        if (from == to || from < 0 || to < 0) {
                            fadeIn(tween(200)) togetherWith fadeOut(tween(140))
                        } else {
                            val dir = if (to > from) 1 else -1
                            (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it * dir / 5 } +
                                fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(tween(220)) { -it * dir / 7 } + fadeOut(tween(160)))
                        }
                    },
                    label = "tabs",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            if (pushed > 0f) {
                                translationX = -size.width * 0.16f * pushed
                                val sc = 1f - 0.03f * pushed
                                scaleX = sc
                                scaleY = sc
                            }
                        }
                        .drawWithContent {
                            drawContent()
                            if (pushed > 0.01f) drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.22f * pushed))
                        }
                ) { current ->
                    holder.SaveableStateProvider(current) {
                        when (current) {
                            0 -> NotesScreen(
                                vm = notesVm,
                                bottomPadding = contentBottom,
                                onOpenNote = { openNote(it) },
                                onNewNote = { openNote(0L) },
                                onOpenReminders = { tab = 1 },
                                onOpenCalendar = { tab = 2 },
                                onSearchAll = { searchOpen = true },
                                onOpenVault = { vaultOpen = true },
                                showVaultShortcut = vaultShortcut,
                                onOpenTrash = { trashOpen = true }
                            )
                            1 -> RemindersScreen(
                                titleTabs = com.notara.app.ui.ios.TitleTabs(listOf("Pengingat", "Kalender"), 0) { tab = MainActivity.SCREEN_CALENDAR },
                                vm = remindersVm,
                                bottomPadding = contentBottom,
                                createRequest = reminderCreate,
                                onCreateHandled = { reminderCreate = 0 },
                                onOpenCalendarAt = { day ->
                                    calendarVm.select(day)
                                    tab = 2
                                },
                                onSearch = { searchOpen = true },
                                openRequest = reminderOpen,
                                onOpenHandled = { reminderOpen = null },
                                onOpenFinance = { tab = 3 }
                            )
                            2 -> CalendarScreen(
                                titleTabs = com.notara.app.ui.ios.TitleTabs(listOf("Pengingat", "Kalender"), 1) { tab = MainActivity.SCREEN_REMINDERS },
                                vm = calendarVm,
                                bottomPadding = contentBottom,
                                createRequest = eventCreate,
                                onCreateHandled = { eventCreate = 0 },
                                onOpenReminders = { tab = 1 },
                                onSearch = { searchOpen = true },
                                openRequest = eventOpen,
                                onOpenHandled = { eventOpen = null }
                            )
                            3 -> FinanceScreen(
                                vm = financeVm,
                                bottomPadding = contentBottom,
                                createRequest = financeCreate,
                                createType = financeCreateType,
                                onCreateHandled = { financeCreate = 0 },
                                onOpenNotificationAccess = { activity.openNotificationAccessSettings() },
                                onOpenAppInfo = { activity.openAppInfo() },
                                onSearch = { searchOpen = true },
                                onScanReceipt = { activity.startReceiptScan(it) },
                                // Lembar hasil scan baru muncul setelah kunci dibuka (lembar tampil di atas layar kunci).
                                receiptResult = if (locked) null else receiptResult,
                                onReceiptHandled = { vm.receiptResult.value = null },
                                onExportReport = { month, format -> activity.launchExportReport(month, format) },
                                openTxRequest = txOpen,
                                onOpenTxHandled = { txOpen = null }
                            )
                            else -> TodayScreen(
                                vm = todayVm,
                                bottomPadding = contentBottom,
                                onOpenSettings = { settingsOpen = true },
                                onSearch = { searchOpen = true },
                                onOpenEvent = { e ->
                                    calendarVm.select(CalendarMath.startOfDay(e.startAt))
                                    tab = 2
                                    eventOpen = e
                                },
                                onOpenReminder = { r ->
                                    tab = 1
                                    reminderOpen = r
                                },
                                onOpenCalendar = { tab = 2 },
                                onOpenFinance = { tab = 3 },
                                onOpenSelf = { section ->
                                    if (section >= 0) selfVm.section.value = section
                                    selfOpen = true
                                },
                                onOpenStudy = { section ->
                                    studyVm.section.value = section
                                    studyOpen = true
                                },
                                backupCard = if (backupPrompt == null) null else ({
                                    com.notara.app.ui.BackupPromptCard(
                                        backupPrompt, backupState.lastMessage,
                                        onSetup = { backupGuide = true },
                                        onLater = { vm.snoozeBackupPrompt() }
                                    )
                                })
                            )
                        }
                    }
                }

                }

                // v2.6: isi yang lewat di belakang menu memudar, jadi tulisannya tidak bertabrakan.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(contentBottom + 20.dp)
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to c.groupedBackground.copy(alpha = 0f),
                                // v2.7: sudah padat di belakang menu, tidak ada tulisan mengintip di bawahnya.
                                0.3f to c.groupedBackground.copy(alpha = 0.92f),
                                0.45f to c.groupedBackground,
                                1f to c.groupedBackground
                            )
                        )
                )

                GlassTabBar(
                    tabs = Tabs,
                    selected = tabIndexOf(tab).coerceAtLeast(0),
                    badges = mapOf(tabIndexOf(MainActivity.SCREEN_FINANCE) to pendingFinance),
                    backdrop = if (useBlur) backdrop else null,
                    backdropOrigin = { backdropOrigin },
                    modifier = Modifier.align(Alignment.BottomCenter),
                    // Hari ini & Diri tidak punya aksi "buat baru" (tahan = mulai geser).
                    longPressEnabled = { TabScreens.getOrNull(it) in setOf(0, 1, 2, 3) },
                    // v2.2: tombol + di tengah = catat transaksi dari tab mana pun.
                    centerAction = if (centerAddOn) ({
                        searchOpen = false
                        settingsOpen = false
                        selfOpen = false
                        studyOpen = false
                        tab = MainActivity.SCREEN_FINANCE
                        financeCreateType = TxType.EXPENSE
                        financeCreate++
                    }) else null,
                    onSelect = { index ->
                        tab = if (index == TAB_SCHEDULE) {
                            // Sudah di Jadwal: tetap di bagian yang sedang dibuka.
                            if (tabIndexOf(tab) == TAB_SCHEDULE) tab else lastSchedule
                        } else TabScreens.getOrElse(index) { MainActivity.SCREEN_TODAY }
                    },
                    onLongPress = { index ->
                        // Tekan lama ikon tab = buat item baru di tab itu.
                        when (TabScreens.getOrNull(index)) {
                            0 -> openNote(0L)
                            1 -> if (tab == MainActivity.SCREEN_CALENDAR) eventCreate++ else { tab = 1; reminderCreate++ }
                            3 -> { tab = 3; financeCreateType = TxType.EXPENSE; financeCreate++ }
                        }
                    }
                )

                if (backupGuide) com.notara.app.ui.BackupSetupSheet(
                    vm, onPickFolder = { activity.launchPickBackupFolder() }, onDismiss = { backupGuide = false }
                )

                // v2.3: Diri (jurnal, kebiasaan, jaga diri) menutupi tab, dibuka dari Hari ini.
                AnimatedVisibility(
                    visible = selfOpen,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    holder.SaveableStateProvider("self") {
                        SelfScreen(
                            vm = selfVm,
                            bottomPadding = navBottom,
                            onOpenSettings = { settingsOpen = true },
                            onOpenStudy = { if (studyOn) { studyVm.section.value = 0; studyOpen = true } },
                            onBack = { selfOpen = false }
                        )
                    }
                }

                // v2.0: Pengaturan, catatan rahasia, dan sinkron laptop menutupi tab.
                AnimatedVisibility(
                    visible = settingsOpen,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    holder.SaveableStateProvider("settings") {
                        SettingsScreen(
                            vm = vm,
                            bottomPadding = navBottom,
                            onExport = { activity.launchExportDocument() },
                            onImport = { activity.launchImportDocument() },
                            onPickBackupFolder = { activity.launchPickBackupFolder() },
                            onBack = { settingsOpen = false },
                            onOpenVault = { vaultOpen = true },
                            onOpenSync = { if (syncOn) syncOpen = true },
                            onOpenTrash = { trashOpen = true }
                        )
                    }
                }
                // v2.1: Belajar (timer fokus, jadwal, tugas).
                AnimatedVisibility(
                    visible = studyOpen && studyOn,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    holder.SaveableStateProvider("study") {
                        StudyScreen(vm = studyVm, bottomPadding = navBottom, onClose = { studyOpen = false })
                    }
                }
                AnimatedVisibility(
                    visible = vaultOpen,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    VaultScreen(vm = vaultVm, onClose = { vaultOpen = false })
                }
                AnimatedVisibility(
                    visible = syncOpen && syncOn,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    SyncScreen(onClose = { syncOpen = false })
                }

                AnimatedVisibility(
                    visible = trashOpen,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    com.notara.app.ui.TrashScreen(notesVm, bottomPadding = navBottom, onClose = { trashOpen = false })
                }

                // v2.8: catatan yang baru dihapus bisa langsung dibalikin.
                if (noteRoute == null && !trashOpen) com.notara.app.ui.UndoTrashPill(
                    notesVm, Modifier.align(Alignment.BottomCenter).padding(bottom = contentBottom + 10.dp)
                )

                // v1.8: pencarian global menutupi tab dan menu bawah.
                AnimatedVisibility(
                    visible = searchOpen,
                    enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 12 },
                    exit = fadeOut(tween(160))
                ) {
                    GlobalSearchScreen(
                        notesVm = notesVm,
                        remindersVm = remindersVm,
                        calendarVm = calendarVm,
                        financeVm = financeVm,
                        onClose = { searchOpen = false },
                        onOpenNote = { id ->
                            searchOpen = false
                            openNote(id)
                        },
                        onOpenReminder = { r ->
                            searchOpen = false
                            tab = 1
                            reminderOpen = r
                        },
                        onOpenEvent = { e ->
                            searchOpen = false
                            calendarVm.select(CalendarMath.startOfDay(e.startAt))
                            tab = 2
                            eventOpen = e
                        },
                        onOpenTx = { t ->
                            searchOpen = false
                            financeVm.showMonthOf(t.occurredAt)
                            tab = 3
                            txOpen = t
                        }
                    )
                }

                // Halaman catatan didorong dari kanan, menutupi tab bar.
                AnimatedVisibility(
                    visible = noteRoute != null,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    // v1.9: catatan lain = editor baru (dulu isi catatan sebelumnya bisa terbawa).
                    androidx.compose.runtime.key(noteRoute ?: lastNoteRoute) {
                    NoteScreen(
                        noteId = noteRoute ?: lastNoteRoute,
                        vm = notesVm,
                        onBack = { noteRoute = null },
                        onPickPhoto = { activity.launchPickImage(it) },
                        onPickPhotoSystem = { activity.launchSystemPhotoPicker(it) },
                        onTakePhoto = { activity.launchCamera(it) },
                        onSharePhoto = { activity.shareAttachment(it) },
                        onRecordVoice = { activity.launchRecordVoice(it) },
                        onPickStickerFolder = { activity.launchPickStickerFolder() }
                    )
                    }
                }
            }
        }

        if (receiptReading && !locked) ReceiptReadingOverlay()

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
        // v2.0: perekam suara catatan.
        val voiceFor by vm.voiceRecordRequest.collectAsStateWithLifecycle()
        if (voiceFor != 0L) {
            androidx.compose.runtime.key(voiceFor) {
                VoiceRecorderSheet(
                    onDismiss = { vm.voiceRecordRequest.value = 0L },
                    onSaved = { file, duration -> vm.saveVoice(voiceFor, file, duration) }
                )
            }
        }

        // v1.6.2: galeri HP di dalam Notara.
        val galleryFor by vm.galleryRequest.collectAsStateWithLifecycle()
        val galleryVersion by vm.galleryVersion.collectAsStateWithLifecycle()
        if (galleryFor != 0L) {
            androidx.compose.runtime.key(galleryVersion) {
                val forReceipt = galleryFor == MainActivity.RECEIPT_GALLERY
                DeviceGalleryDialog(
                    partialAccess = DeviceGallery.hasPartialAccess(context),
                    onDismiss = { vm.galleryRequest.value = 0L },
                    onPicked = { uris -> activity.addPhotos(galleryFor, uris) },
                    onRequestMore = { activity.requestMorePhotos() },
                    onUseSystemPicker = { activity.launchSystemPhotoPicker(galleryFor) },
                    maxSelection = if (forReceipt) 1 else 10,
                    title = if (forReceipt) "Pilih foto struk" else "Galeri HP",
                    confirmText = if (forReceipt) "Baca" else "Tambah"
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
