package com.notara.app

import androidx.compose.runtime.DisposableEffect
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notara.app.media.DeviceGallery
import com.notara.app.ui.DeviceGalleryDialog
import com.notara.app.ui.EncryptedImportDialog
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
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.WbSunny
import com.notara.app.ui.ReceiptReadingOverlay
import com.notara.app.ui.ReceiptSource
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.FinanceTx
import com.notara.app.data.Reminder
import com.notara.app.data.TxType
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * v2.0: menu bawah = Hari ini, Catatan, Pengingat, Kalender, Keuangan, Diri.
 * Pengaturan pindah ke tombol roda gigi di Hari ini & Diri.
 * [TabScreens] = nomor layar untuk tiap posisi tab.
 */
private val Tabs = listOf(
    GlassTab("Hari ini", Icons.Filled.WbSunny, Icons.Outlined.WbSunny),
    GlassTab("Catatan", Icons.Filled.EditNote, Icons.Outlined.EditNote),
    GlassTab("Pengingat", Icons.Filled.Checklist, Icons.Outlined.Checklist),
    GlassTab("Kalender", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    GlassTab("Keuangan", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    GlassTab("Diri", Icons.Filled.SelfImprovement, Icons.Outlined.SelfImprovement)
)
private val TabScreens = listOf(
    MainActivity.SCREEN_TODAY, MainActivity.SCREEN_NOTES, MainActivity.SCREEN_REMINDERS,
    MainActivity.SCREEN_CALENDAR, MainActivity.SCREEN_FINANCE, MainActivity.SCREEN_SELF
)

@Composable
internal fun NotaraRoot(vm: AppViewModel, activity: MainActivity) {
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
    // v2.1: layar Belajar menutupi tab (seperti Pengaturan).
    var studyOpen by rememberSaveable { mutableStateOf(false) }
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
            vaultOpen = false
            syncOpen = false
            if (openTab == MainActivity.SCREEN_SETTINGS) {
                settingsOpen = true
            } else if (openTab == MainActivity.SCREEN_STUDY) {
                settingsOpen = false
                searchOpen = false
                studyOpen = true
            } else if (openTab == MainActivity.SCREEN_GUARD) {
                settingsOpen = false
                studyOpen = false
                searchOpen = false
                selfVm.section.value = 2
                tab = MainActivity.SCREEN_SELF
            } else {
                studyOpen = false
                settingsOpen = false
                tab = if (openTab in TabScreens) openTab else MainActivity.SCREEN_TODAY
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
        tab = 3
        when (kind) {
            "SCAN" -> activity.startReceiptScan(ReceiptSource.CAMERA)
            "INCOME" -> { financeCreateType = TxType.INCOME; financeCreate++ }
            else -> { financeCreateType = TxType.EXPENSE; financeCreate++ }
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // v1.7: menu bawah melayang; daftar diberi ruang agar item terakhir tidak tertutup.
    val contentBottom = GlassBar.Occupied + navBottom

    // v1.7: isi tab direkam ke GraphicsLayer supaya menu kaca bisa memburamkannya
    // (Android 12+ dan efek kaca menyala). Selain itu bar memakai warna tembus biasa.
    val glassBlurOn by vm.glassBlur.collectAsStateWithLifecycle()
    val economical = rememberEconomicalGraphics()
    val useBlur = glassBlurOn && GlassBar.blurSupported && !economical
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
                                onOpenCalendar = { tab = 2 },
                                onSearchAll = { searchOpen = true },
                                onOpenVault = { vaultOpen = true },
                                showVaultShortcut = vaultShortcut
                            )
                            1 -> RemindersScreen(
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
                            MainActivity.SCREEN_SELF -> SelfScreen(
                                vm = selfVm,
                                bottomPadding = contentBottom,
                                onOpenSettings = { settingsOpen = true },
                                onOpenStudy = { studyVm.section.value = 0; studyOpen = true }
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
                                    selfVm.section.value = section
                                    tab = MainActivity.SCREEN_SELF
                                },
                                onOpenStudy = { section ->
                                    studyVm.section.value = section
                                    studyOpen = true
                                }
                            )
                        }
                    }
                }

                }

                GlassTabBar(
                    tabs = Tabs,
                    selected = TabScreens.indexOf(tab).coerceAtLeast(0),
                    badges = mapOf(TabScreens.indexOf(MainActivity.SCREEN_FINANCE) to pendingFinance),
                    backdrop = if (useBlur) backdrop else null,
                    backdropOrigin = { backdropOrigin },
                    modifier = Modifier.align(Alignment.BottomCenter),
                    // Hari ini & Diri tidak punya aksi "buat baru" (tahan = mulai geser).
                    longPressEnabled = { TabScreens.getOrNull(it) in setOf(0, 1, 2, 3) },
                    // v2.2: tombol + di tengah = catat transaksi dari tab mana pun.
                    centerAction = if (centerAddOn) ({
                        searchOpen = false
                        settingsOpen = false
                        tab = MainActivity.SCREEN_FINANCE
                        financeCreateType = TxType.EXPENSE
                        financeCreate++
                    }) else null,
                    onSelect = { index -> tab = TabScreens.getOrElse(index) { MainActivity.SCREEN_TODAY } },
                    onLongPress = { index ->
                        // Tekan lama ikon tab = buat item baru di tab itu.
                        when (TabScreens.getOrNull(index)) {
                            0 -> openNote(0L)
                            1 -> { tab = 1; reminderCreate++ }
                            2 -> { tab = 2; eventCreate++ }
                            3 -> { tab = 3; financeCreateType = TxType.EXPENSE; financeCreate++ }
                        }
                    }
                )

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
                            onOpenSync = { syncOpen = true }
                        )
                    }
                }
                // v2.1: Belajar (timer fokus, jadwal, tugas).
                AnimatedVisibility(
                    visible = studyOpen,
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
                    visible = syncOpen,
                    enter = slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(220))
                ) {
                    SyncScreen(onClose = { syncOpen = false })
                }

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
                        onRecordVoice = { activity.launchRecordVoice(it) }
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

/** Jangan rekam seluruh layar ketika sistem menghemat baterai atau RAM terbatas. */
@Composable
private fun rememberEconomicalGraphics(): Boolean {
    val app = LocalContext.current.applicationContext
    val power = remember(app) { app.getSystemService(android.os.PowerManager::class.java) }
    val lowRam = remember(app) { app.getSystemService(android.app.ActivityManager::class.java)?.isLowRamDevice == true }
    var saving by remember(app) { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(app) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                saving = power?.isPowerSaveMode == true
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(app, receiver,
            android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { app.unregisterReceiver(receiver) }
    }
    return lowRam || saving
}
