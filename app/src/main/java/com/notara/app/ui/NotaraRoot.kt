package com.notara.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CoPresent
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notara.app.MainActivity
import com.notara.app.backup.BackupPrompt
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.FinanceTx
import com.notara.app.data.Reminder
import com.notara.app.data.Setup
import com.notara.app.data.TxType
import com.notara.app.features.Extras
import com.notara.app.finance.FinanceUiPrefs
import com.notara.app.finance.PlusMode
import com.notara.app.media.DeviceGallery
import com.notara.app.ui.aurora.Opening
import com.notara.app.ui.aurora.OpeningCurtain
import com.notara.app.ui.aurora.Pill
import com.notara.app.ui.aurora.PillHost
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.TitleTabs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private val Tabs = listOf(
    NavTab("Hari ini", Icons.Rounded.WbSunny, Icons.Outlined.WbSunny),
    NavTab("Catatan", Icons.Rounded.Description, Icons.Outlined.Description),
    NavTab("Jadwal", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    NavTab("Keuangan", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavTab("Diri", Icons.Rounded.Spa, Icons.Outlined.Spa)
)

/** Permintaan dari luar satu layar ke layar itu: buat baru, atau buka satu isi. */
private class Requests {
    var reminder by mutableIntStateOf(0)
    var event by mutableIntStateOf(0)
    var self by mutableIntStateOf(0)
    var tx by mutableIntStateOf(0)
    var txType by mutableStateOf(TxType.EXPENSE)
    var openReminder by mutableStateOf<Reminder?>(null)
    var openEvent by mutableStateOf<Event?>(null)
    var openTx by mutableStateOf<FinanceTx?>(null)
    /** Pengaturan dibuka langsung ke halaman ini. */
    var settings by mutableStateOf<SettingsPage?>(null)
    var profile by mutableStateOf(ProfilePage.MAIN)
}

/** Seluruh isi aplikasi: layar kunci, lima tab, halaman di atasnya, menu bawah, dan lembar global. */
@Composable
fun NotaraRoot(vm: AppViewModel, activity: MainActivity) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val locked by vm.locked.collectAsStateWithLifecycle()
    val nav = rememberRootNav()
    val asks = remember { Requests() }
    // Isi aplikasi baru disusun setelah kunci pertama kali dibuka.
    var everUnlocked by rememberSaveable { mutableStateOf(!locked) }

    val setup by vm.setup.collectAsStateWithLifecycle()
    val greeting = setup == Setup.NEW
    LaunchedEffect(locked, greeting) {
        if (locked) focusManager.clearFocus(force = true)
        else if (!greeting) {
            everUnlocked = true
            // Diminta sekali per sesi, setelah layarnya sempat tampil.
            if (!vm.notificationAsked) {
                vm.notificationAsked = true
                delay(1_000)
                activity.requestNotificationPermissionIfNeeded()
            }
        }
    }
    // v3.3: di gaya Cahaya pesannya turun dari atas. Lembar dan dialog punya jendela sendiri di atas halaman, jadi di
    // sana (dan di layar kunci) pesannya tetap lewat Android.
    val aurora = Nt.colors.aurora
    val window = LocalWindowInfo.current
    val pill by rememberUpdatedState(aurora && !locked)
    LaunchedEffect(Unit) { vm.repo.messages.collect { if (pill && window.isWindowFocused) Pill.show(it) else Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
    // Yang tidak menunggu data: layar kunci dan perkenalan.
    LaunchedEffect(locked, greeting) { if (locked || greeting) Opening.ready = true }
    BackHandler(enabled = locked) { activity.moveTaskToBack(true) }

    // Saat terkunci, isi aplikasi tidak disusun sama sekali: lembar dan dialog punya jendela sendiri,
    // jadi akan tampil di atas layar kunci. State-nya disimpan di sini dan kembali saat kunci dibuka.
    val holder = rememberSaveableStateHolder()
    Box(Modifier.fillMaxSize().background(Nt.colors.groupedBackground)) {
        if (everUnlocked && !locked) holder.SaveableStateProvider("root") {
            androidx.compose.animation.Crossfade(greeting, animationSpec = tween(320), label = "setup") { new ->
                if (new) SetupScreen(
                    vm, viewModel(), viewModel(), viewModel(), fresh = true, onClose = { vm.setSetup(Setup.DONE) },
                    onRestore = { vm.setSetup(Setup.DONE); asks.settings = SettingsPage.BACKUP; nav.open(Layer.SETTINGS) }
                ) else Shell(vm, activity, nav, asks)
            }
        }
        AnimatedVisibility(locked, enter = fadeIn(tween(120)), exit = fadeOut(tween(220)) + slideOutVertically(tween(260, easing = Nt.motion.ease)) { -it / 8 }) {
            // Menelan semua sentuhan agar isi di bawahnya tak tersentuh.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) { LockScreen(vm) }
        }
        if (aurora && !locked) PillHost(Modifier.align(Alignment.TopCenter))
        if (Opening.wanted) OpeningCurtain()
    }
    if (!locked) { GlobalSheets(vm, activity); ConsentHost(viewModel()) }
}

@Composable
private fun Shell(vm: AppViewModel, activity: MainActivity, nav: RootNav, asks: Requests) {
    val c = Nt.colors
    val context = LocalContext.current
    val notesVm: NotesViewModel = viewModel()
    val remindersVm: RemindersViewModel = viewModel()
    val calendarVm: CalendarViewModel = viewModel()
    val financeVm: FinanceViewModel = viewModel()
    val todayVm: TodayViewModel = viewModel()
    val selfVm: SelfViewModel = viewModel()
    val studyVm: StudyViewModel = viewModel()
    val learnVm: LearnViewModel = viewModel()
    val vaultVm: VaultViewModel = viewModel()
    val backupVm: BackupViewModel = viewModel()
    val personalVm: PersonalViewModel = viewModel()
    val cloudVm: CloudViewModel = viewModel()
    val journalVm: JournalViewModel = viewModel()
    val focusManager = LocalFocusManager.current
    val cloud by cloudVm.state.collectAsStateWithLifecycle()
    val setup by vm.setup.collectAsStateWithLifecycle()
    var setupOpen by rememberSaveable { mutableStateOf(false) }

    val extras by Extras.changes(context).collectAsStateWithLifecycle()
    val studyOn = remember(extras) { Extras.study(context) }
    val syncOn = remember(extras) { Extras.laptopSync(context) }
    LaunchedEffect(studyOn, syncOn) { if (!studyOn) { nav.close(Layer.STUDY); nav.close(Layer.PDF) }; if (!syncOn) nav.close(Layer.SYNC) }
    var quickOpen by rememberSaveable { mutableStateOf(false) }
    /** Yang dilanjutkan setelah PIN Notara dipasang (mengunci satu catatan). */
    var lockFirst by remember { mutableStateOf<(() -> Unit)?>(null) }
    // Catatan terkunci minta PIN lagi setelah Notara ditinggal lebih dari semenit.
    var leftAt by remember { mutableStateOf(0L) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leftAt = System.currentTimeMillis() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (leftAt > 0 && System.currentTimeMillis() - leftAt > 60_000) { notesVm.unlocked = emptySet(); journalVm.relock() } }

    // v3.1: kunci dan pratinjau jurnal.
    val journalRules by journalVm.settings.collectAsStateWithLifecycle()
    val pinOn by vm.hasPin.collectAsStateWithLifecycle()
    val journalClosed = journalRules?.lockAll == true && pinOn && !journalVm.opened
    var journalGate by rememberSaveable { mutableStateOf(false) }
    val selfPart by selfVm.section.collectAsStateWithLifecycle()
    val journalShown = nav.diary != null || nav.isOpen(Layer.SHELF) || nav.isOpen(Layer.LETTERS) || nav.tab == MainActivity.SCREEN_SELF && selfPart == 0
    LaunchedEffect(journalShown, journalRules?.hideRecents) { activity.privatePage = journalShown && journalRules?.hideRecents != false }

    // Hanya nama bagian dan jamnya yang dihitung, untuk usulan susunan Hari ini.
    LaunchedEffect(nav.tab) {
        when (nav.tab) {
            MainActivity.SCREEN_NOTES -> "tab.notes"; MainActivity.SCREEN_REMINDERS, MainActivity.SCREEN_CALENDAR -> "tab.calendar"
            MainActivity.SCREEN_FINANCE -> "tab.finance"; MainActivity.SCREEN_SELF -> "tab.self"; else -> null
        }?.let(personalVm::used)
    }
    val studying = nav.isOpen(Layer.STUDY)
    LaunchedEffect(studying) { if (studying) personalVm.used("study") }
    val sharedPdf by vm.pdfRequest.collectAsStateWithLifecycle()
    LaunchedEffect(sharedPdf) { sharedPdf?.let { uri -> vm.pdfRequest.value = null; learnVm.say("Menyimpan PDF…"); learnVm.import(uri) { nav.openDoc(it) } } }
    // Salinan sementara PDF dihapus begitu halamannya selesai bergeser keluar.
    val pdfOpen = nav.isOpen(Layer.PDF)
    LaunchedEffect(pdfOpen) { if (!pdfOpen) { delay(400); learnVm.close() } }
    OutsideRequests(vm, activity, nav, asks, notesVm, selfVm, studyOn)
    BackHandler(enabled = !nav.covered && nav.tab != MainActivity.SCREEN_TODAY) { nav.show(MainActivity.SCREEN_TODAY) }

    // Pembuka membuka Hari ini begitu rencananya terbaca, jadi yang terlihat bukan halaman kosong.
    val planned by todayVm.reminders.collectAsStateWithLifecycle()
    LaunchedEffect(planned != null) { if (planned != null) Opening.ready = true }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentBottom = NavBarSpec.Occupied + navBottom
    val holder = rememberSaveableStateHolder()

    // Isi tab direkam hanya bila menu bawah memakai latar kaca.
    val glass by vm.glassBlur.collectAsStateWithLifecycle()
    val useBlur = glass && NavBarSpec.blurSupported
    val backdrop = rememberGraphicsLayer()
    var backdropOrigin by remember { mutableStateOf(Offset.Zero) }

    fun newTx(type: TxType) { nav.go(MainActivity.SCREEN_FINANCE); asks.txType = type; asks.tx++ }
    /** + di Jurnal langsung membuka halaman menulis: tanpa menu, tanpa editor catatan. */
    fun write(mood: Int = 0, emotions: String = "", dayKey: Int = CalendarMath.dayKey(System.currentTimeMillis()), template: String = "") { focusManager.clearFocus(); nav.writeDiary(dayKey, mood, emotions, template) }
    val needLock: (() -> Unit) -> Unit = { then -> if (vm.hasPin.value) then() else lockFirst = then }
    val doors = remember(nav, activity) {
        JournalDoors(
            onWrite = { day, mood, emotions -> write(mood, emotions, day) }, onOpen = nav::openDiary, onShelf = { journalVm.shelf = it; nav.open(Layer.SHELF) }, onLetters = { nav.open(Layer.LETTERS) },
            onPrivacy = { asks.settings = SettingsPage.JOURNAL; nav.open(Layer.SETTINGS) }, onUnlock = { journalGate = true }, onNeedLock = needLock
        )
    }
    fun create(screen: Int) {
        when (screen) {
            MainActivity.SCREEN_NOTES -> nav.openNote(0L)
            MainActivity.SCREEN_REMINDERS -> { nav.show(screen); asks.reminder++ }
            MainActivity.SCREEN_CALENDAR -> { nav.show(screen); asks.event++ }
            MainActivity.SCREEN_FINANCE -> newTx(TxType.EXPENSE)
            MainActivity.SCREEN_SELF -> { nav.show(screen); if (selfVm.section.value == 0) write() else asks.self++ }
            else -> quickOpen = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().onGloballyPositioned { backdropOrigin = it.positionInRoot() }.then(
                if (useBlur) Modifier.drawWithContent { backdrop.record { this@drawWithContent.drawContent() }; drawLayer(backdrop) } else Modifier
            )
        ) {
            TabHost(nav, holder) { current ->
                when (current) {
                    MainActivity.SCREEN_NOTES -> NotesScreen(
                        vm = notesVm, bottomPadding = contentBottom,
                        onOpenNote = nav::openNote, onNewNote = { nav.openNote(0L) },
                        onOpenReminders = { nav.show(MainActivity.SCREEN_REMINDERS) }, onOpenCalendar = { nav.show(MainActivity.SCREEN_CALENDAR) },
                        onSearchAll = { nav.open(Layer.SEARCH) }, onOpenVault = { nav.open(Layer.VAULT) },
                        showVaultShortcut = vaultVm.shortcut.collectAsStateWithLifecycle().value, onOpenTrash = { nav.open(Layer.TRASH) }
                    )
                    MainActivity.SCREEN_REMINDERS -> RemindersScreen(
                        titleTabs = TitleTabs(listOf("Pengingat", "Kalender"), 0) { nav.show(MainActivity.SCREEN_CALENDAR) },
                        vm = remindersVm, bottomPadding = contentBottom, createRequest = asks.reminder, onCreateHandled = { asks.reminder = 0 },
                        onOpenCalendarAt = { day -> calendarVm.select(day); nav.show(MainActivity.SCREEN_CALENDAR) },
                        onSearch = { nav.open(Layer.SEARCH) }, openRequest = asks.openReminder, onOpenHandled = { asks.openReminder = null },
                        onOpenFinance = { nav.show(MainActivity.SCREEN_FINANCE) }
                    )
                    MainActivity.SCREEN_CALENDAR -> CalendarScreen(
                        titleTabs = TitleTabs(listOf("Pengingat", "Kalender"), 1) { nav.show(MainActivity.SCREEN_REMINDERS) },
                        vm = calendarVm, bottomPadding = contentBottom, createRequest = asks.event, onCreateHandled = { asks.event = 0 },
                        onOpenReminders = { nav.show(MainActivity.SCREEN_REMINDERS) }, onSearch = { nav.open(Layer.SEARCH) },
                        openRequest = asks.openEvent, onOpenHandled = { asks.openEvent = null }
                    )
                    MainActivity.SCREEN_FINANCE -> {
                        val receipt by vm.receiptResult.collectAsStateWithLifecycle()
                        FinanceScreen(
                            vm = financeVm, bottomPadding = contentBottom,
                            createRequest = asks.tx, createType = asks.txType, onCreateHandled = { asks.tx = 0 },
                            onOpenNotificationAccess = activity::openNotificationAccessSettings, onOpenAppInfo = activity::openAppInfo,
                            onSearch = { nav.open(Layer.SEARCH) }, onScanReceipt = activity::startReceiptScan,
                            receiptResult = receipt, onReceiptHandled = { vm.receiptResult.value = null },
                            onExportReport = activity::launchExportReport, openTxRequest = asks.openTx, onOpenTxHandled = { asks.openTx = null }
                        )
                    }
                    MainActivity.SCREEN_SELF -> SelfScreen(
                        vm = selfVm, bottomPadding = contentBottom, onOpenSettings = { nav.open(Layer.SETTINGS) },
                        journal = journalVm, closed = journalClosed, doors = doors, createRequest = asks.self, onCreateHandled = { asks.self = 0 },
                        onOpenStudy = { if (studyOn) { studyVm.section.value = 0; nav.open(Layer.STUDY) } }
                    )
                    else -> TodayScreen(
                        vm = todayVm, bottomPadding = contentBottom,
                        onOpenSettings = { nav.open(Layer.SETTINGS) }, onSearch = { nav.open(Layer.SEARCH) },
                        onOpenEvent = { e -> calendarVm.select(CalendarMath.startOfDay(e.startAt)); nav.show(MainActivity.SCREEN_CALENDAR); asks.openEvent = e },
                        onOpenReminder = { r -> nav.show(MainActivity.SCREEN_REMINDERS); asks.openReminder = r },
                        onOpenCalendar = { nav.show(MainActivity.SCREEN_CALENDAR) }, onOpenFinance = { nav.show(MainActivity.SCREEN_FINANCE) },
                        onOpenSelf = { section -> if (section >= 0) selfVm.section.value = section; nav.show(MainActivity.SCREEN_SELF) },
                        onOpenStudy = { section -> studyVm.section.value = section; nav.open(Layer.STUDY) },
                        journal = journalVm, journalClosed = journalClosed || journalRules == null, onWriteJournal = { write() },
                        personal = personalVm, onProfile = { asks.profile = it; nav.open(Layer.PROFILE) },
                        offer = setup == Setup.OFFER, onOffer = { setupOpen = true }, onOfferClose = { vm.setSetup(Setup.DONE) },
                        backupCard = if (cloud.protects(System.currentTimeMillis())) null else backupPromptCard(backupVm, activity, nav.tab)
                    )
                }
            }
        }

        // Isi yang lewat di belakang menu bawah memudar, jadi tulisannya tidak bertabrakan.
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(contentBottom + 18.dp).background(
                Brush.verticalGradient(0f to c.groupedBackground.copy(alpha = 0f), 0.34f to c.groupedBackground.copy(alpha = 0.94f), 0.5f to c.groupedBackground, 1f to c.groupedBackground)
            )
        )
        UndoTrashPill(notesVm, Modifier.align(Alignment.BottomCenter).padding(bottom = contentBottom + 6.dp))

        val finUi by FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
        val plusMode = remember(finUi) { FinanceUiPrefs.plusMode(context) }
        val pending by financeVm.pendingCount.collectAsStateWithLifecycle()
        QuickActionMenu(quickOpen, quickActions(activity, nav, asks, selfVm, studyVm, studyOn, { write() }, ::newTx), onDismiss = { quickOpen = false })
        NotaraNavBar(
            tabs = Tabs, selected = nav.tabIndex, badges = mapOf(RootNav.indexOf(MainActivity.SCREEN_FINANCE) to pending),
            modifier = Modifier.align(Alignment.BottomCenter).behindPage(nav.covered),
            backdrop = if (useBlur) backdrop else null, backdropOrigin = { backdropOrigin },
            onSelect = { quickOpen = false; nav.select(it) },
            onLongPress = { i -> val s = RootNav.TABS[i]; create(if (i == nav.tabIndex) nav.tab else s) },
            plus = if (plusMode == PlusMode.HIDDEN) null else ({
                PlusLeaf(
                    open = quickOpen,
                    description = if (quickOpen) "Tutup menu" else if (plusMode == PlusMode.TRANSACTION) "Catat transaksi" else plusLabel(nav.tab, selfVm.section.collectAsStateWithLifecycle().value),
                    onLongClick = { quickOpen = !quickOpen }
                ) { if (quickOpen) quickOpen = false else create(if (plusMode == PlusMode.TRANSACTION) MainActivity.SCREEN_FINANCE else nav.tab) }
            })
        )

        // ------------------------------------------------ halaman di atas tab
        LayerPage(nav, Layer.SHELF, holder) { JournalBehindLock(vm, journalVm, { nav.close(Layer.SHELF) }) { JournalShelf(journalVm, navBottom, doors) { nav.close(Layer.SHELF) } } }
        LayerPage(nav, Layer.LETTERS, holder) { JournalBehindLock(vm, journalVm, { nav.close(Layer.LETTERS) }) { JournalLetters(journalVm, navBottom) { nav.close(Layer.LETTERS) } } }
        LayerPage(nav, Layer.PROFILE, holder) {
            ProfileScreen(
                vm = personalVm, backupVm = backupVm, cloud = cloud, bottomPadding = navBottom, start = asks.profile,
                onSettings = { asks.settings = null; nav.open(Layer.SETTINGS) }, onBackup = { asks.settings = SettingsPage.BACKUP; nav.open(Layer.SETTINGS) },
                onSetup = { setupOpen = true }, onOpenHabits = { selfVm.section.value = 1; nav.go(MainActivity.SCREEN_SELF) }, onBack = { nav.close(Layer.PROFILE) }
            )
        }
        LayerPage(nav, Layer.SETTINGS, holder) {
            val profile by personalVm.profile.collectAsStateWithLifecycle()
            val avatar by personalVm.avatar.collectAsStateWithLifecycle()
            SettingsScreen(
                startPage = asks.settings, profile = profile, avatar = avatar,
                // Profil ada di bawah Pengaturan, jadi cukup dibuka lalu Pengaturan digeser pergi.
                onOpenProfile = { asks.profile = ProfilePage.MAIN; nav.open(Layer.PROFILE); nav.close(Layer.SETTINGS) },
                vm = vm, backupVm = backupVm, cloudVm = cloudVm, bottomPadding = navBottom,
                onExport = activity::launchExportDocument, onImport = activity::launchImportDocument, onPickBackupFolder = activity::launchPickBackupFolder,
                onBack = { nav.close(Layer.SETTINGS); asks.settings = null }, onOpenVault = { nav.open(Layer.VAULT) },
                onOpenSync = { if (syncOn) nav.open(Layer.SYNC) }, onOpenTrash = { nav.open(Layer.TRASH) },
                journal = journalVm, onUnlockJournal = { journalGate = true }
            )
        }
        LayerPage(nav, Layer.STUDY, holder) { StudyScreen(vm = studyVm, learn = learnVm, bottomPadding = navBottom, onOpenDoc = { nav.openDoc(it) }, onBoard = { vm.boardAsk.value = 0L }, onClose = { nav.close(Layer.STUDY) }) }
        LayerPage(nav, Layer.PDF, null) {
            val drawInput by vm.drawInput.collectAsStateWithLifecycle()
            val notes by notesVm.allNotes.collectAsStateWithLifecycle()
            PdfScreen(learnVm, nav.doc, notes, nav.beside, onBeside = { nav.beside = it }, drawInput, vm::setDrawInput, onClose = { nav.close(Layer.PDF) }) { id ->
                // Tautan ke catatan lain dibuka di bagian yang sama, jadi PDF-nya tetap terlihat.
                NoteScreen(
                    noteId = id, vm = notesVm, drawInput = drawInput, onDrawInput = vm::setDrawInput,
                    actions = noteActions(vm, activity, follow = { _, to -> nav.beside = to }, openDoc = nav::openDoc) { lockFirst = it }, onBack = { nav.beside = 0L }
                )
            }
        }
        LayerPage(nav, Layer.VAULT, null) { VaultScreen(vm = vaultVm, onClose = { nav.close(Layer.VAULT) }) }
        LayerPage(nav, Layer.SYNC, null) { SyncScreen(onClose = { nav.close(Layer.SYNC) }) }
        LayerPage(nav, Layer.TRASH, null) { TrashScreen(notesVm, bottomPadding = navBottom, onClose = { nav.close(Layer.TRASH) }) }
        LayerPage(nav, Layer.SEARCH, null) {
            BackHandler { nav.close(Layer.SEARCH) }
            GlobalSearchScreen(
                notesVm = notesVm, remindersVm = remindersVm, calendarVm = calendarVm, financeVm = financeVm, journalVm = journalVm,
                onOpenPage = { id -> nav.close(Layer.SEARCH); nav.openDiary(id) },
                onClose = { nav.close(Layer.SEARCH) },
                onOpenNote = { id -> nav.close(Layer.SEARCH); nav.openNote(id) },
                onOpenReminder = { r -> nav.go(MainActivity.SCREEN_REMINDERS); asks.openReminder = r },
                onOpenEvent = { e -> calendarVm.select(CalendarMath.startOfDay(e.startAt)); nav.go(MainActivity.SCREEN_CALENDAR); asks.openEvent = e },
                onOpenTx = { t -> financeVm.showMonthOf(t.occurredAt); nav.go(MainActivity.SCREEN_FINANCE); asks.openTx = t }
            )
        }
        Page(nav.note != null) {
            // Catatan lain = editor baru, jadi isi catatan sebelumnya tidak terbawa.
            key(nav.note ?: nav.lastNote) {
                val drawInput by vm.drawInput.collectAsStateWithLifecycle()
                NoteScreen(
                    noteId = nav.note ?: nav.lastNote, vm = notesVm, drawInput = drawInput, onDrawInput = vm::setDrawInput,
                    actions = noteActions(vm, activity, nav::followNote, nav::openDoc) { lockFirst = it },
                    onBack = nav::closeNote
                )
            }
        }
    }
    Page(nav.diary != null) {
        val ask = nav.diary ?: nav.lastDiary
        // Halaman baru tidak memperlihatkan apa pun dari jurnal, jadi boleh ditulis tanpa membuka kuncinya.
        if (ask != null) key(ask.seq) {
            JournalBehindLock(vm, journalVm, nav::closeDiary, fresh = ask.id == 0L) {
                JournalEditor(
                    ask.id, ask.dayKey, ask.template, ask.mood, ask.emotions, journalVm, notesVm,
                    noteActions(vm, activity, { _, _ -> }, { _, _ -> }, what = "curhatan") { lockFirst = it }, onBack = nav::closeDiary
                )
            }
        }
    }
    Page(journalGate) { NoteGate(vm, "Jurnal terkunci", { journalVm.opened = true; journalGate = false }, { journalGate = false }, what = "jurnal") }
    Page(setupOpen) { SetupScreen(vm, personalVm, todayVm, cloudVm, fresh = false, onRestore = {}) { setupOpen = false; vm.setSetup(Setup.DONE) } }
    BackupHost(backupVm)
    BoardHost(vm, activity, studyVm, nav)
    lockFirst?.let { then ->
        PinFlowSheet(PinFlow.SET, vm) { message ->
            lockFirst = null
            if (message != null) { Toast.makeText(context, message, Toast.LENGTH_SHORT).show(); then() }
        }
    }
}

/** v3.2: foto papan tulis dari catatan, Belajar, atau menu +, sampai tersimpan. */
@Composable
private fun BoardHost(vm: AppViewModel, activity: MainActivity, studyVm: StudyViewModel, nav: RootNav) {
    val board: BoardViewModel = viewModel()
    val ask by vm.boardAsk.collectAsStateWithLifecycle()
    ask?.let { id -> BoardSourceSheet({ vm.boardAsk.value = null; activity.startBoard(id, it) }) { vm.boardAsk.value = null } }
    val request by vm.boardRequest.collectAsStateWithLifecycle()
    LaunchedEffect(request) { request?.let { vm.boardRequest.value = null; board.open(it) } }
    val subjects by studyVm.subjects.collectAsStateWithLifecycle()
    BoardDialog(board, subjects) { id -> if (id != null) nav.openNote(id) }
}

/** v3.1: isi jurnal baru disusun setelah pilihannya terbaca dan, bila seluruh jurnal dikunci, PIN-nya benar. */
@Composable
private fun JournalBehindLock(vm: AppViewModel, journal: JournalViewModel, onBack: () -> Unit, fresh: Boolean = false, content: @Composable () -> Unit) {
    val rules by journal.settings.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val r = rules
    when {
        r == null -> { BackHandler(onBack = onBack); Box(Modifier.fillMaxSize().background(Nt.colors.background)) }
        r.lockAll && hasPin && !journal.opened && !fresh -> NoteGate(vm, "Jurnal terkunci", { journal.opened = true }, onBack, what = "jurnal")
        else -> content()
    }
}

@Composable
private fun noteActions(vm: AppViewModel, activity: MainActivity, follow: (Long, Long) -> Unit, openDoc: (Long, Long) -> Unit, what: String = "catatan", needLock: (() -> Unit) -> Unit): NoteActions = remember(activity) {
    NoteActions(
        onPickPhoto = activity::launchPickImage, onTakePhoto = activity::launchCamera, onPickPhotoSystem = activity::launchSystemPhotoPicker,
        onMic = activity::withMic, onBoard = { vm.boardAsk.value = it }, onStraighten = { photo, id -> vm.boardRequest.value = BoardRequest(id, photo = photo) },
        onSharePhoto = activity::shareAttachment, onRecordVoice = activity::launchRecordVoice, onPickStickerFolder = activity::launchPickStickerFolder,
        onFollow = follow, onOpenDoc = openDoc, onNeedLock = { then -> if (vm.hasPin.value) then() else needLock(then) },
        gate = { title, onOpen, onClose -> NoteGate(vm, title, onOpen, onClose, what) }
    )
}

/** Isi tab. Pindah tab cukup memudar singkat; halaman yang menutupinya mendorong tab sedikit ke kiri. */
@Composable
private fun TabHost(nav: RootNav, holder: SaveableStateHolder, content: @Composable (Int) -> Unit) {
    val pushed by animateFloatAsState(if (nav.covered) 1f else 0f, tween(280, easing = Nt.motion.ease), label = "pushed")
    AnimatedContent(
        targetState = nav.tab,
        transitionSpec = {
            val dir = (RootNav.indexOf(targetState) - RootNav.indexOf(initialState)).coerceIn(-1, 1)
            (fadeIn(tween(160, 40)) + slideInHorizontally(tween(200, easing = Nt.motion.ease)) { it * dir / 24 }) togetherWith fadeOut(tween(90))
        },
        label = "tabs",
        modifier = Modifier.fillMaxSize().graphicsLayer { translationX = -size.width * 0.1f * pushed }
            .drawWithContent { drawContent(); if (pushed > 0.01f) drawRect(Color.Black.copy(alpha = 0.16f * pushed)) }.behindPage(nav.covered)
    ) { current -> CompositionLocalProvider(LocalCovered provides nav.covered) { holder.SaveableStateProvider(current) { content(current) } } }
}

@Composable
private fun LayerPage(nav: RootNav, layer: Layer, holder: SaveableStateHolder?, content: @Composable () -> Unit) =
    Page(nav.isOpen(layer)) {
        Box(Modifier.fillMaxSize().behindPage(nav.diary != null)) {
            CompositionLocalProvider(LocalCovered provides nav.isBehind(layer)) { if (holder != null) holder.SaveableStateProvider(layer.name) { content() } else content() }
        }
    }

/** v3.1: halaman yang tertutup halaman lain tidak dibacakan TalkBack dan tidak bisa ditekan lewat layanan aksesibilitas. */
private fun Modifier.behindPage(covered: Boolean): Modifier = if (covered) clearAndSetSemantics { } else this

/** Halaman penuh yang masuk dari kanan. */
@Composable
private fun Page(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = slideInHorizontally(tween(280, easing = Nt.motion.ease)) { it },
        exit = slideOutHorizontally(tween(220, easing = Nt.motion.ease)) { it }
    ) { content() }
}

/** Nama tindakan + di tab ini (dibacakan TalkBack). */
private fun plusLabel(tab: Int, selfSection: Int) = when (tab) {
    MainActivity.SCREEN_NOTES -> "Catatan baru"
    MainActivity.SCREEN_REMINDERS -> "Pengingat baru"
    MainActivity.SCREEN_CALENDAR -> "Acara baru"
    MainActivity.SCREEN_FINANCE -> "Transaksi baru"
    MainActivity.SCREEN_SELF -> when (selfSection) { 0 -> "Tulis curhatan"; 1 -> "Kebiasaan baru"; else -> "Tambah target atau aturan" }
    else -> "Aksi cepat"
}

/** Dari yang paling dekat jempol. */
private fun quickActions(
    activity: MainActivity, nav: RootNav, asks: Requests, selfVm: SelfViewModel, studyVm: StudyViewModel, studyOn: Boolean, write: () -> Unit, newTx: (TxType) -> Unit
): List<QuickAction> = buildList {
    add(QuickAction("Catatan", Icons.Rounded.EditNote) { nav.openNote(0L) })
    add(QuickAction("Pengeluaran", Icons.Rounded.NorthEast) { newTx(TxType.EXPENSE) })
    add(QuickAction("Pengingat", Icons.Rounded.NotificationsNone) { nav.go(MainActivity.SCREEN_REMINDERS); asks.reminder++ })
    add(QuickAction("Acara", Icons.Rounded.Event) { nav.go(MainActivity.SCREEN_CALENDAR); asks.event++ })
    add(QuickAction("Jurnal", Icons.Rounded.MenuBook) { selfVm.section.value = 0; nav.go(MainActivity.SCREEN_SELF); write() })
    if (studyOn) add(QuickAction("Fokus belajar", Icons.Rounded.Timer) { studyVm.section.value = 0; nav.open(Layer.STUDY) })
    if (studyOn) add(QuickAction("Papan tulis", Icons.Rounded.CoPresent) { activity.startBoard(0L, ReceiptSource.CAMERA) })
    add(QuickAction("Pemasukan", Icons.Rounded.SouthWest) { newTx(TxType.INCOME) })
    add(QuickAction("Scan struk", Icons.Rounded.DocumentScanner) { nav.go(MainActivity.SCREEN_FINANCE); activity.startReceiptScan(ReceiptSource.CAMERA) })
}

/** Yang datang dari notifikasi, widget, menu Bagikan, dan hasil pindai struk. */
@Composable
private fun OutsideRequests(vm: AppViewModel, activity: MainActivity, nav: RootNav, asks: Requests, notesVm: NotesViewModel, selfVm: SelfViewModel, studyOn: Boolean) {
    val openTab by vm.openTabRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openTab) {
        if (openTab < 0) return@LaunchedEffect
        when (openTab) {
            MainActivity.SCREEN_SETTINGS -> { nav.closeNote(); nav.closeDiary(); nav.open(Layer.SETTINGS) }
            // Belajar mati: tugas sekolah tetap pengingat biasa di Jadwal.
            MainActivity.SCREEN_STUDY -> { nav.go(if (studyOn) nav.tab else MainActivity.SCREEN_REMINDERS); if (studyOn) nav.open(Layer.STUDY) }
            MainActivity.SCREEN_GUARD -> { selfVm.section.value = 2; nav.go(MainActivity.SCREEN_SELF) }
            MainActivity.SCREEN_LETTERS -> { selfVm.section.value = 0; nav.go(MainActivity.SCREEN_SELF); nav.open(Layer.LETTERS) }
            else -> nav.go(if (RootNav.isTab(openTab)) openTab else MainActivity.SCREEN_TODAY)
        }
        vm.openTabRequest.value = -1
    }
    // Hasil pindai struk diperiksa di Keuangan.
    val receipt by vm.receiptResult.collectAsStateWithLifecycle()
    LaunchedEffect(receipt) { if (receipt != null) nav.go(MainActivity.SCREEN_FINANCE) }

    val openNote by vm.openNoteRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openNote) {
        if (openNote == 0L) return@LaunchedEffect
        if (openNote < 0L) { nav.go(MainActivity.SCREEN_NOTES); nav.openNote(0L); vm.openNoteRequest.value = 0L; return@LaunchedEffect }
        // Tunggu catatannya muncul di daftar agar editor tidak terbuka kosong.
        withTimeoutOrNull(3_000L) { notesVm.allNotes.first { list -> list?.any { it.id == openNote } == true } }
        nav.go(MainActivity.SCREEN_NOTES)
        nav.openNote(openNote)
        vm.openNoteRequest.value = 0L
    }
    val quickAdd by vm.quickAddRequest.collectAsStateWithLifecycle()
    LaunchedEffect(quickAdd) {
        val kind = quickAdd ?: return@LaunchedEffect
        vm.quickAddRequest.value = null
        // v3.2: pintasan ikon. Curhatan baru boleh ditulis tanpa membuka kunci jurnal.
        if (kind == MainActivity.QUICK_JOURNAL) {
            selfVm.section.value = 0
            nav.go(MainActivity.SCREEN_SELF)
            nav.writeDiary(CalendarMath.dayKey(System.currentTimeMillis()))
            return@LaunchedEffect
        }
        nav.go(MainActivity.SCREEN_FINANCE)
        if (kind == "SCAN") activity.startReceiptScan(ReceiptSource.CAMERA)
        else { asks.txType = if (kind == "INCOME") TxType.INCOME else TxType.EXPENSE; asks.tx++ }
    }
}

/** Ajakan backup untuk Hari ini, atau null bila tidak perlu. */
@Composable
private fun backupPromptCard(vm: BackupViewModel, activity: MainActivity, tab: Int): (@Composable () -> Unit)? {
    val state by vm.state.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val kind = remember(state, loaded, tab) { if (loaded) BackupPrompt.kind(state, state.snoozedUntil, System.currentTimeMillis()) else null }
    var guide by rememberSaveable { mutableStateOf(false) }
    // Backup terjadwal bisa selesai atau gagal saat Notara di latar.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    if (guide) BackupSetupSheet(vm, activity::launchPickBackupFolder) { guide = false }
    if (kind == null) return null
    val partial = kind == BackupPrompt.Kind.PARTIAL
    return {
        BackupPromptCard(
            kind, if (partial) state.lastMissing else state.lastMessage,
            onSetup = { if (partial) vm.runNow() else guide = true }, onLater = { if (partial) vm.acknowledgePartial() else vm.snoozePrompt() }
        )
    }
}

/** Lembar dan dialog yang bisa muncul dari layar mana pun selama tidak terkunci. */
@Composable
private fun GlobalSheets(vm: AppViewModel, activity: MainActivity) {
    val context = LocalContext.current
    val reading by vm.receiptReading.collectAsStateWithLifecycle()
    if (reading) ReceiptReadingOverlay()

    val voiceFor by vm.voiceRecordRequest.collectAsStateWithLifecycle()
    if (voiceFor != 0L) key(voiceFor) {
        VoiceRecorderSheet(onDismiss = { vm.voiceRecordRequest.value = 0L }, onSaved = { file, duration -> vm.saveVoice(voiceFor, file, duration) })
    }

    val galleryFor by vm.galleryRequest.collectAsStateWithLifecycle()
    val galleryVersion by vm.galleryVersion.collectAsStateWithLifecycle()
    if (galleryFor != 0L) key(galleryVersion) {
        val receipt = galleryFor == MainActivity.RECEIPT_GALLERY
        val board = galleryFor == MainActivity.BOARD_GALLERY
        DeviceGalleryDialog(
            partialAccess = DeviceGallery.hasPartialAccess(context), onDismiss = { vm.galleryRequest.value = 0L },
            onPicked = { uris -> activity.addPhotos(galleryFor, uris) }, onRequestMore = activity::requestMorePhotos,
            onUseSystemPicker = { activity.launchSystemPhotoPicker(galleryFor) }, maxSelection = if (receipt || board) 1 else 10,
            title = if (receipt) "Pilih foto struk" else if (board) "Pilih foto papan" else "Galeri HP", confirmText = if (receipt) "Baca" else if (board) "Pilih" else "Tambah"
        )
    }

    val dbError by vm.dbError.collectAsStateWithLifecycle()
    dbError?.let { message ->
        NtAlert(
            title = "Database bermasalah", message = "$message\n\nDatamu tidak dihapus. Detailnya tercatat di Pengaturan, bagian Tentang.",
            confirmText = "Mengerti", dismissText = "Tutup", onConfirm = { }, onDismiss = { vm.repo.dbError.value = null }
        )
    }
    CrashDialog(vm)
}

@Composable
private fun CrashDialog(vm: AppViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var trace by remember { mutableStateOf(vm.readLastCrash()) }
    val text = trace ?: return
    val close = { vm.clearLastCrash(); trace = null }
    NtDialog("Notara sempat tertutup sendiri", onDismiss = close, buttons = {
        BarTextButton("Tutup", color = Nt.colors.secondaryLabel, onClick = close)
        BarTextButton("Salin laporan", bold = true) {
            clipboard.setText(AnnotatedString(text))
            Toast.makeText(context, "Laporan disalin", Toast.LENGTH_SHORT).show()
        }
    }) {
        Text("Datamu aman. Kalau mau dicari penyebabnya, salin laporan ini.", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel)
        SelectionContainer(Modifier.padding(top = 10.dp)) {
            Text(text, fontSize = Nt.size.tiny, color = Nt.colors.secondaryLabel, modifier = Modifier.verticalScroll(rememberScrollState()))
        }
    }
}
