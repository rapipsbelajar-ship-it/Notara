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
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQUEST_EXPORT_DOCUMENT -> exportBackupTo(uri)
            REQUEST_IMPORT_DOCUMENT -> importBackupFrom(uri)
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
                val text = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("File tidak bisa dibaca")
                }
                val parsed = repo.importJson(text)
                "Import berhasil: ${parsed.notes.size} catatan, ${parsed.reminders.size} pengingat, " +
                    "${parsed.events.size} acara" +
                    (if (parsed.hasFinance) ", ${parsed.finance.size} transaksi" else "")
            }.getOrElse {
                CrashReporter.logError(this@MainActivity, "Import backup gagal", it)
                "Import gagal: file backup tidak valid"
            }
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        // Semua requestCode WAJIB < 0x10000 (batas FragmentActivity).
        private const val REQUEST_NOTIFICATION_PERMISSION = 1001
        private const val REQUEST_EXPORT_DOCUMENT = 1002
        private const val REQUEST_IMPORT_DOCUMENT = 1003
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
                                onImport = { activity.launchImportDocument() }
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
                        onBack = { noteRoute = null }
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
