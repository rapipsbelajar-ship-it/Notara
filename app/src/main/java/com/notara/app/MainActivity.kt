package com.notara.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.notara.app.data.NotaraRepository
import com.notara.app.data.NoteAttachment
import com.notara.app.finance.FinanceNotifications
import com.notara.app.media.AttachmentStore
import com.notara.app.media.DeviceGallery
import com.notara.app.data.Preferences
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.BackupViewModel
import com.notara.app.ui.NotaraRoot
import com.notara.app.finance.NotificationAccess
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.NotaraTheme
import com.notara.app.data.SecretVault
import com.notara.app.sync.LanSyncServer
import com.notara.app.ui.ReceiptSource
import com.notara.app.ui.ReportFormat
import com.notara.app.data.FinanceReport
import com.notara.app.data.Look
import com.notara.app.ui.aurora.Opening
import com.notara.app.ui.animationsOff
import com.notara.app.ui.resolveDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Activity utama: jendela, izin, dan semua pemilih sistem (foto, file, folder, suara).
 * Isi layarnya di [NotaraRoot]. FragmentActivity dipakai karena BiometricPrompt membutuhkannya.
 */
class MainActivity : FragmentActivity() {

    private val appViewModel: AppViewModel by lazy {
        ViewModelProvider(this)[AppViewModel::class.java]
    }
    /** v3.1: halaman yang sedang tampil berisi jurnal dan pratinjaunya harus kosong. Diatur NotaraRoot. */
    var privatePage by mutableStateOf(false)
    private val backupViewModel: BackupViewModel by lazy { ViewModelProvider(this)[BackupViewModel::class.java] }

    override fun onCreate(savedInstanceState: Bundle?) {
        // v3.3: latar jendela mengikuti gaya yang dipilih, dari gambar yang pertama.
        val look = runCatching { Preferences(this).look }.getOrDefault(Look.AURORA)
        if (look == Look.BOTANI) setTheme(R.style.Theme_Notara_Daun)
        super.onCreate(savedInstanceState)
        // Notara yang dibuka dari notifikasi atau widget, lalu ditekan ikonnya: Android menumpuk layar baru di atasnya.
        // Layar baru itu ditutup, jadi yang tampil halaman yang tadi sedang dibuka.
        if (savedInstanceState == null && !isTaskRoot && intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) { finish(); return }
        // Pembuka hanya saat Notara dibuka dari ikonnya: dari notifikasi, widget, atau berbagi langsung ke tujuannya.
        val fromIcon = savedInstanceState == null && intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER) &&
            intent.getIntExtra(FinanceNotifications.EXTRA_OPEN_TAB, -1) < 0 && !intent.hasExtra(EXTRA_QUICK_ADD) && !intent.hasExtra(EXTRA_OPEN_NOTE)
        if (fromIcon && look == Look.AURORA && !animationsOff(this)) { Opening.ask(); followSplash() }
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
            pendingBoardFile = it.getString(STATE_BOARD_FILE)
            pendingBoardNote = it.getLong(STATE_BOARD_NOTE, 0L)
        }
        // Sekali saja, bukan saat layar dibangun lagi setelah aplikasi ditutup sistem: intent lamanya ikut kembali, dan
        // tanpa syarat ini halaman yang sedang ditulis tergantikan tab dari notifikasi yang dulu membuka Notara.
        if (savedInstanceState == null) {
            handleOpenTab(intent)
            // v1.8: isi dari menu Bagikan aplikasi lain.
            handleShareIntent(intent)
        }

        setContent {
            val vm = appViewModel
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val accent by vm.accentIndex.collectAsStateWithLifecycle()
            val hasPin by vm.hasPin.collectAsStateWithLifecycle()
            val look by vm.look.collectAsStateWithLifecycle()
            val glow by vm.glowIndex.collectAsStateWithLifecycle()
            val moving by vm.movingLight.collectAsStateWithLifecycle()
            val dark = resolveDark(themeMode, look)
            // Layar pembuka sistem berikutnya sudah memakai gaya yang dipilih.
            LaunchedEffect(look) { splashFor(look) }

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
            LaunchedEffect(hasPin, privatePage) { applySecureFlag(hasPin, privatePage) }

            NotaraTheme(themeMode = themeMode, accentIndex = accent, look = look, glowIndex = glow, movingLight = moving) {
                CompositionLocalProvider(LocalContentColor provides Nt.colors.label) {
                    NotaraRoot(vm = vm, activity = this@MainActivity)
                }
            }
        }
    }

    private fun splashFor(look: Look) {
        if (Build.VERSION.SDK_INT < 31) return
        runCatching { splashScreen.setSplashScreenTheme(if (look == Look.BOTANI) R.style.Theme_Notara_Daun else R.style.Theme_Notara) }
    }

    /** v3.3: cincin di layar pembuka sistem diteruskan [Opening] tepat dari tempatnya, jadi terlihat sebagai satu gerak. */
    private fun followSplash() {
        if (Build.VERSION.SDK_INT < 31) return
        splashScreen.setOnExitAnimationListener { view ->
            view.iconAnimationStart?.let { began ->
                val ago = (System.currentTimeMillis() - began.toEpochMilli()).coerceIn(0L, 5_000L)
                Opening.ringStart = SystemClock.uptimeMillis() - ago
            }
            // Baru dilepas setelah Opening sempat menggambar dengan waktu itu.
            view.postOnAnimation { view.postOnAnimation { runCatching { view.remove() } } }
        }
    }

    /** v3.3: cahaya di latar diam kalau layar lama tidak disentuh, dan bergerak lagi di sini. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        com.notara.app.ui.aurora.Touches.now()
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
        pendingBoardFile?.let { outState.putString(STATE_BOARD_FILE, it) }
        outState.putLong(STATE_BOARD_NOTE, pendingBoardNote)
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
        intent.getLongExtra(EXTRA_OPEN_NOTE, 0L).takeIf { it != 0L }?.let { id ->
            appViewModel.openNoteRequest.value = id
            intent.removeExtra(EXTRA_OPEN_NOTE)
        }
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
        if (requestCode == REQUEST_DICTATION) {
            val then = micThen
            micThen = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) then?.invoke()
            else Toast.makeText(this, "Izin mikrofon ditolak. Nyalakan di Pengaturan HP › Aplikasi › Notara › Izin.", Toast.LENGTH_LONG).show()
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
        if (noteId == BOARD_GALLERY) {
            uris.firstOrNull()?.let { appViewModel.boardRequest.value = com.notara.app.ui.BoardRequest(pendingBoardNote, uri = it) }
            return
        }
        if (noteId == 0L || uris.isEmpty()) return
        val repo = NotaraRepository.get(this)
        lifecycleScope.launch {
            var ok = 0
            var firstError: Throwable? = null
            uris.forEach { uri ->
                runCatching { attach(repo, noteId, uri) }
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

    /** v3.1: nomor pemilik curhatan memakai rentangnya sendiri ([com.notara.app.data.Diary.ownerOf]). */
    private suspend fun attach(repo: NotaraRepository, owner: Long, uri: Uri) {
        val page = com.notara.app.data.Diary.pageOf(owner)
        if (page != null) repo.diary.addPhoto(page, uri) else repo.addAttachment(owner, uri)
    }

    private fun addPhoto(noteId: Long, uri: Uri, tempFile: String?) {
        val repo = NotaraRepository.get(this)
        lifecycleScope.launch {
            val result = runCatching { attach(repo, noteId, uri) }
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

    // ------------------------------------------------------------------ v3.2

    private var micThen: (() -> Unit)? = null

    /** Jalankan [then] bila mikrofon boleh dipakai; minta izinnya dulu bila belum. */
    fun withMic(then: () -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { then(); return }
        micThen = then
        runCatching { ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_DICTATION) }
            .onFailure { micThen = null; Toast.makeText(this, "Izin mikrofon tidak bisa diminta", Toast.LENGTH_SHORT).show() }
    }

    private var pendingBoardFile: String? = null
    private var pendingBoardNote: Long = 0L

    /** Foto papan tulis untuk catatan [noteId]; 0 = catatannya dipilih setelah fotonya diluruskan. */
    fun startBoard(noteId: Long, source: ReceiptSource) {
        pendingBoardNote = noteId
        when (source) {
            ReceiptSource.CAMERA -> {
                val ok = runCatching {
                    val dir = java.io.File(cacheDir, "camera").apply { mkdirs() }
                    val file = java.io.File(dir, "PAPAN_${System.currentTimeMillis()}.jpg")
                    val uri = androidx.core.content.FileProvider.getUriForFile(this, FILE_AUTHORITY, file)
                    pendingBoardFile = file.absolutePath
                    @Suppress("DEPRECATION")
                    startActivityForResult(
                        Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION), REQUEST_BOARD_CAMERA
                    )
                }.isSuccess
                if (!ok) Toast.makeText(this, "Aplikasi kamera tidak tersedia", Toast.LENGTH_SHORT).show()
            }
            ReceiptSource.GALLERY -> launchPickImage(BOARD_GALLERY)
            ReceiptSource.SYSTEM_PICKER -> launchSystemPhotoPicker(BOARD_GALLERY)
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
            // v3.0: PDF yang dibagikan disimpan ke Belajar lalu dibuka.
            streams.firstOrNull { uri -> runCatching { contentResolver.getType(uri) }.getOrNull() == "application/pdf" || type == "application/pdf" }?.let { appViewModel.pdfRequest.value = it; return@runCatching }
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
    private fun applySecureFlag(hasPin: Boolean, private: Boolean = false) {
        // v3.1: jurnal disembunyikan dari daftar aplikasi terakhir. Android 13 ke atas bisa mengosongkan pratinjaunya saja;
        // di bawah itu satu-satunya cara adalah FLAG_SECURE selama jurnalnya terbuka.
        if (Build.VERSION.SDK_INT >= 33) runCatching { setRecentsScreenshotEnabled(!private) }
        val secure = hasPin || private && Build.VERSION.SDK_INT < 33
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

    /** Pilih tempat menyimpan file backup bernama [name] (.ntbak atau .json). */
    fun launchExportDocument(name: String) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // Jenis generik untuk .ntbak: dengan jenis lain, sebagian HP menambahkan akhiran sendiri.
            type = if (name.endsWith(".json")) "application/json" else "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, name)
        }
        val ok = runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_EXPORT_DOCUMENT)
        }.isSuccess
        if (!ok) {
            Toast.makeText(this, "Pemilih file tidak tersedia di HP ini", Toast.LENGTH_SHORT).show()
        }
    }

    /** Pilih file backup untuk dipulihkan. */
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
            Toast.makeText(this, "Pemilih file tidak tersedia di HP ini", Toast.LENGTH_SHORT).show()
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
        if (requestCode == REQUEST_BOARD_CAMERA) {
            val file = pendingBoardFile?.let { java.io.File(it) }
            pendingBoardFile = null
            val returned = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            when {
                resultCode != RESULT_OK -> file?.delete()
                file != null && file.length() > 0 -> appViewModel.boardRequest.value = com.notara.app.ui.BoardRequest(pendingBoardNote, file = file)
                returned != null -> { file?.delete(); appViewModel.boardRequest.value = com.notara.app.ui.BoardRequest(pendingBoardNote, uri = returned) }
                else -> { file?.delete(); Toast.makeText(this, "Aplikasi kamera tidak mengirim foto. Coba lewat Galeri HP.", Toast.LENGTH_LONG).show() }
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
            REQUEST_EXPORT_DOCUMENT -> backupViewModel.writeTo(uri)
            REQUEST_IMPORT_DOCUMENT -> backupViewModel.startRestore(uri)
            REQUEST_BACKUP_FOLDER -> {
                val ok = runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }.onFailure { CrashReporter.logError(this, "Izin folder backup ditolak", it) }.isSuccess
                if (ok) {
                    backupViewModel.setFolder(uri)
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
                if (noteId == BOARD_GALLERY) appViewModel.boardRequest.value = com.notara.app.ui.BoardRequest(pendingBoardNote, uri = uri)
                else if (noteId != 0L) addPhoto(noteId, uri, null)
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
        // v3.2 (1012 pernah dipakai, jangan dipakai lagi)
        private const val REQUEST_BOARD_CAMERA = 1016
        private const val REQUEST_DICTATION = 1017
        private const val STATE_BOARD_FILE = "pending_board_file"
        private const val STATE_BOARD_NOTE = "pending_board_note"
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
        /** v3.1: surat untuk diri sendiri yang harinya sudah tiba. */
        const val SCREEN_LETTERS = 9

        /** Penanda galeri Notara sedang dipakai untuk scan struk (bukan id catatan). */
        const val RECEIPT_GALLERY = -1L
        const val BOARD_GALLERY = -2L
        const val FILE_AUTHORITY = "com.notara.app.fileprovider"
        /** v1.9: widget catat cepat ("EXPENSE", "INCOME", "SCAN"). */
        const val EXTRA_QUICK_ADD = "quick_add"
        /** Isi [EXTRA_QUICK_ADD] untuk membuka halaman curhatan baru. */
        const val QUICK_JOURNAL = "JOURNAL"
        /** v3.0: buka satu catatan (id), atau -1 untuk catatan baru. */
        const val EXTRA_OPEN_NOTE = "open_note"
    }
}
