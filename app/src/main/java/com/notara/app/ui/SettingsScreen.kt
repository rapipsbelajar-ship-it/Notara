package com.notara.app.ui

import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import com.notara.app.ui.ios.bounceClick
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.BuildConfig
import com.notara.app.data.ThemeMode
import com.notara.app.ui.ios.BarTextButton
import com.notara.app.ui.ios.ColorDotChoice
import com.notara.app.ui.ios.InSheet
import com.notara.app.ui.ios.IosActionRow
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.IosRow
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.IosSegmented
import com.notara.app.ui.ios.IosSwitch
import com.notara.app.ui.ios.LargeTitleScreen
import com.notara.app.ui.ios.SectionDivider
import com.notara.app.ui.ios.SectionFooter
import com.notara.app.ui.ios.SheetHeader
import com.notara.app.ui.ios.rememberHaptics
import kotlinx.coroutines.delay

private enum class PinFlow { SET, CHANGE, REMOVE }
private enum class PinStep { VERIFY, NEW, CONFIRM }

/**
 * Tab "Pengaturan" v1.4 dalam gaya daftar berkelompok iOS.
 * Semua fitur pengaturan v1.3 tetap ada (tema, backup JSON, PIN,
 * biometrik, alarm exact), ditambah warna aksen, status enkripsi,
 * log diagnostik, dan laporan crash terakhir.
 */
@Composable
fun SettingsScreen(
    vm: AppViewModel,
    bottomPadding: Dp,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onPickBackupFolder: () -> Unit = {},
    // v2.0: Pengaturan dibuka dari tombol roda gigi (bukan tab lagi).
    onBack: (() -> Unit)? = null,
    onOpenVault: () -> Unit = {},
    onOpenSync: () -> Unit = {}
) {
    val c = Ios.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val accent by vm.accentIndex.collectAsStateWithLifecycle()
    val glassBlur by vm.glassBlur.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val biometricEnabled by vm.biometricEnabled.collectAsStateWithLifecycle()
    val encrypted by vm.encrypted.collectAsStateWithLifecycle()
    val biometricAvailable = rememberBiometricAvailable()

    var pinFlow by remember { mutableStateOf<PinFlow?>(null) }
    var showReminderCheck by remember { mutableStateOf(false) }
    var reliable by remember { mutableStateOf(com.notara.app.reminder.ReminderPrefs.reliable(context)) }
    val scope = rememberCoroutineScope()
    var confirmImport by remember { mutableStateOf(false) }
    var logSheet by remember { mutableStateOf<Pair<String, String>?>(null) } // judul, isi
    var crashVersion by remember { mutableIntStateOf(0) }
    val lastCrash = remember(crashVersion) { vm.readLastCrash() }

    LaunchedEffect(Unit) { vm.refreshEncryptionStatus() }

    // v2.3: saklar fitur tambahan (ikut berubah bila diubah dari tempat lain).
    val extrasVersion by com.notara.app.features.Extras.changes(context).collectAsStateWithLifecycle()
    val financeVersion by com.notara.app.finance.FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val extras = remember(extrasVersion, financeVersion) { ExtrasState.read(context) }

    // Status izin bisa berubah di Pengaturan sistem; cek ulang berkala selama layar tampil.
    val permissions by produceState(Pair(true, true)) {
        while (true) {
            val notif = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                runCatching { context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true }.getOrDefault(true)
            value = notif to exact
            delay(2_000)
        }
    }
    val (notifAllowed, exactAllowed) = permissions

    if (onBack != null) androidx.activity.compose.BackHandler { onBack() }
    LargeTitleScreen(
        title = "Pengaturan",
        bottomPadding = bottomPadding + 24.dp,
        leading = {
            if (onBack != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).bounceClick { onBack() }.padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = c.accent, modifier = Modifier.size(32.dp))
                    Text("Kembali", color = c.accent, fontSize = 17.sp)
                }
            }
        }
    ) {
        item(key = "profile") {
            IosSection {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(listOf(c.accent, c.indigo))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.EditNote, null, tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Notara", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = c.label)
                        Text(
                            "Catatan, pengingat, kalender, dan keuangan pribadi. Semua tersimpan di perangkat ini.",
                            fontSize = 14.sp,
                            color = c.secondaryLabel
                        )
                    }
                }
            }
        }

        // v2.3: urutan baru: keamanan & privasi, tampilan, notifikasi & suara,
        // keuangan, fitur tambahan, lalu data.
        item(key = "security") {
            IosSection(
                header = "Keamanan & privasi",
                footer = if (hasPin)
                    "Saat PIN aktif, isi Notara disembunyikan dari tangkapan layar dan daftar aplikasi terbaru, dan aplikasi terkunci lagi setelah 1 menit di latar. Catatan rahasia juga bisa dibuka dengan menekan lama judul \"Catatan\"."
                else "PIN mengunci Notara saat dibuka. Setelah 5 kali salah, ada jeda sebelum bisa mencoba lagi. Catatan rahasia juga bisa dibuka dengan menekan lama judul \"Catatan\"."
            ) {
                if (!hasPin) {
                    IosRow(
                        title = "Aktifkan PIN",
                        icon = Icons.Filled.Lock,
                        iconColor = c.green,
                        chevron = true,
                        onClick = { pinFlow = PinFlow.SET }
                    )
                } else {
                    IosRow(
                        title = "Ganti PIN",
                        icon = Icons.Filled.Key,
                        iconColor = c.green,
                        chevron = true,
                        onClick = { pinFlow = PinFlow.CHANGE }
                    )
                    SectionDivider(56.dp)
                    IosRow(
                        title = "Matikan PIN",
                        icon = Icons.Filled.LockOpen,
                        iconColor = c.red,
                        titleColor = c.red,
                        onClick = { pinFlow = PinFlow.REMOVE }
                    )
                }
                SectionDivider(56.dp)
                IosRow(
                    title = "Sidik jari / wajah",
                    subtitle = when {
                        !biometricAvailable -> "Tidak tersedia di perangkat ini"
                        !hasPin -> "Aktifkan PIN dulu"
                        else -> null
                    },
                    icon = Icons.Filled.Fingerprint,
                    iconColor = c.pink,
                    enabled = hasPin && biometricAvailable,
                    trailing = {
                        IosSwitch(
                            checked = biometricEnabled && hasPin,
                            onCheckedChange = { vm.setBiometric(it) },
                            enabled = hasPin && biometricAvailable
                        )
                    }
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Catatan rahasia",
                    subtitle = "Brankas dengan PIN sendiri",
                    icon = Icons.Filled.Shield,
                    iconColor = c.indigo,
                    chevron = true,
                    onClick = onOpenVault
                )
            }
        }

        item(key = "appearance") {
            IosSection(header = "Tampilan") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    IosSegmented(
                        options = listOf("Sistem", "Terang", "Gelap"),
                        selected = when (themeMode) {
                            ThemeMode.SYSTEM -> 0
                            ThemeMode.LIGHT -> 1
                            ThemeMode.DARK -> 2
                        },
                        onSelect = { i ->
                            vm.setThemeMode(listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)[i])
                        }
                    )
                }
                SectionDivider()
                IosRow(title = "Warna aksen", value = AccentChoices[accent.mod(AccentChoices.size)].name)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentChoices.forEachIndexed { i, choice ->
                        ColorDotChoice(if (c.dark) choice.dark else choice.light, selected = i == accent) {
                            haptics.tick()
                            vm.setAccent(i)
                        }
                    }
                }
                SectionDivider()
                // v1.7: blur di menu bawah kaca (RenderEffect, Android 12+).
                IosRow(
                    title = "Efek kaca",
                    subtitle = if (GlassBar.blurSupported) "Menu bawah memburamkan isi di belakangnya"
                    else "Butuh Android 12 ke atas",
                    enabled = GlassBar.blurSupported,
                    trailing = {
                        IosSwitch(
                            checked = glassBlur && GlassBar.blurSupported,
                            onCheckedChange = { vm.setGlassBlur(it) },
                            enabled = GlassBar.blurSupported
                        )
                    }
                )
            }
        }

        // v2.1: suara notifikasi sendiri (v2.3: digabung dengan izin notifikasi).
        item(key = "notifications") {
            val guardVersion by com.notara.app.guard.GuardPrefs.changes(context).collectAsStateWithLifecycle()
            val reminderSound = remember(guardVersion) { com.notara.app.guard.GuardPrefs.reminderSound(context) }
            val timerSound = remember(guardVersion) { com.notara.app.guard.GuardPrefs.timerSound(context) }
            var soundTarget by remember { mutableStateOf<String?>(null) }
            IosSection(
                header = "Notifikasi & suara",
                footer = if (!exactAllowed) "Tanpa izin alarm tepat waktu, pengingat dan peringatan acara bisa meleset beberapa menit."
                else "Tiap pengingat juga bisa punya suara sendiri di halaman detailnya."
            ) {
                IosRow(
                    title = "Izin notifikasi",
                    icon = Icons.Filled.Notifications,
                    iconColor = c.red,
                    value = if (notifAllowed) "Aktif" else "Mati",
                    chevron = true,
                    onClick = {
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        } else {
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        }
                        runCatching { context.startActivity(intent) }
                    }
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Alarm tepat waktu",
                    icon = Icons.Filled.Alarm,
                    iconColor = c.orange,
                    value = if (exactAllowed) "Aktif" else "Perlu izin",
                    chevron = !exactAllowed,
                    onClick = if (exactAllowed || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) null else ({
                        val intent = Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}")
                        )
                        runCatching { context.startActivity(intent) }
                    })
                )
                SectionDivider(56.dp)
                // v2.4: pengingat super andal (setAlarmClock) + pemeriksaan pengingat.
                IosRow(
                    title = "Pengingat super andal",
                    subtitle = "Dibunyikan seperti alarm jam, tahan penghemat baterai. Ikon jam muncul di status bar.",
                    icon = Icons.Filled.Alarm,
                    iconColor = c.indigo,
                    trailing = {
                        IosSwitch(reliable, {
                            com.notara.app.reminder.ReminderPrefs.setReliable(context, it)
                            reliable = it
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { com.notara.app.reminder.ReminderScheduler.rescheduleAll(context, "ganti mode andal") }
                            }
                        })
                    }
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Cek pengingat",
                    subtitle = "Kalau pengingat tidak muncul: cek izin, baterai, dan coba tes",
                    icon = Icons.Filled.Notifications,
                    iconColor = c.green,
                    chevron = true,
                    onClick = { showReminderCheck = true }
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Suara pengingat",
                    value = com.notara.app.sound.SoundStore.label(context, reminderSound),
                    icon = Icons.Filled.MusicNote,
                    iconColor = c.pink,
                    chevron = true,
                    onClick = { soundTarget = "reminder_default" }
                )
                if (extras.study) {
                    SectionDivider(56.dp)
                    IosRow(
                        title = "Suara timer fokus",
                        value = com.notara.app.sound.SoundStore.label(context, timerSound),
                        icon = Icons.Filled.Timer,
                        iconColor = c.accent,
                        chevron = true,
                        onClick = { soundTarget = "timer" }
                    )
                }
            }
            if (showReminderCheck) ReminderCheckSheet(onDismiss = { showReminderCheck = false })
            soundTarget?.let { target ->
                SoundPickerSheet(
                    title = if (target == "timer") "Suara timer" else "Suara pengingat",
                    target = target,
                    current = if (target == "timer") timerSound else reminderSound,
                    kindLabel = if (target == "timer") "suara timer" else "suara pengingat",
                    onDismiss = { soundTarget = null },
                    onPick = { uri ->
                        if (target == "timer") com.notara.app.guard.GuardPrefs.setTimerSound(context, uri)
                        else com.notara.app.guard.GuardPrefs.setReminderSound(context, uri)
                        soundTarget = null
                    }
                )
            }
        }

        // v2.2: tampilan Keuangan (Mode online pindah ke Fitur tambahan di v2.3).
        item(key = "finance22") {
            val finVersion by com.notara.app.finance.FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
            val centerAdd = remember(finVersion) { com.notara.app.finance.FinanceUiPrefs.centerAdd(context) }
            val hideAmounts = remember(finVersion) { com.notara.app.finance.FinanceUiPrefs.hideAmounts(context) }
            IosSection(header = "Keuangan") {
                IosRow(
                    title = "Tombol + di menu bawah",
                    subtitle = "Catat transaksi dari tab mana pun",
                    icon = Icons.Filled.AddCircle,
                    iconColor = c.accent,
                    trailing = {
                        IosSwitch(checked = centerAdd, onCheckedChange = { com.notara.app.finance.FinanceUiPrefs.setCenterAdd(context, it) })
                    }
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Sembunyikan nominal",
                    subtitle = "Saldo jadi titik-titik. Bisa juga lewat ikon mata.",
                    icon = Icons.Filled.VisibilityOff,
                    iconColor = c.gray,
                    trailing = {
                        IosSwitch(checked = hideAmounts, onCheckedChange = { com.notara.app.finance.FinanceUiPrefs.setHideAmounts(context, it) })
                    }
                )
            }
        }

        // v2.3: fitur tambahan, mati dari awal. Mematikan hanya menyembunyikan, data tetap ada.
        item(key = "extras23") {
            ExtrasSection(extras = extras, onOpenSync = onOpenSync)
        }

        item(key = "data") {
            IosSection(
                header = "Data",
                footer = "Export menghasilkan file JSON biasa (tidak terenkripsi, termasuk foto catatan), simpan di tempat aman. Import menerima file JSON maupun file backup otomatis terenkripsi (.ntbak) dan mengganti semua data saat ini; bagian yang tidak ada di backup versi lama (mis. keuangan atau anggaran) tidak dihapus. Backup otomatis Android dimatikan agar data tidak keluar dari perangkat tanpa sepengetahuanmu."
            ) {
                IosRow(
                    title = "Export backup",
                    icon = Icons.Filled.Upload,
                    iconColor = c.blue,
                    chevron = true,
                    onClick = onExport
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Import backup",
                    icon = Icons.Filled.Download,
                    iconColor = c.teal,
                    chevron = true,
                    onClick = { confirmImport = true }
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Backup Android (cloud)",
                    icon = Icons.Filled.CloudOff,
                    iconColor = c.gray,
                    value = "Mati"
                )
            }
        }

        item(key = "autobackup") {
            AutoBackupSection(vm = vm, onPickFolder = onPickBackupFolder)
        }

        item(key = "about") {
            IosSection(header = "Tentang") {
                IosRow(
                    title = "Versi",
                    icon = Icons.Filled.Info,
                    iconColor = c.gray,
                    value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Enkripsi database",
                    icon = Icons.Filled.Shield,
                    iconColor = c.green,
                    value = when (encrypted) {
                        null -> "Memeriksa…"
                        true -> "Aktif"
                        false -> "Tidak aktif"
                    }
                )
                SectionDivider(56.dp)
                IosRow(
                    title = "Log diagnostik",
                    icon = Icons.Filled.BugReport,
                    iconColor = c.indigo,
                    chevron = true,
                    onClick = {
                        logSheet = "Log diagnostik" to (vm.readDiagnosticLog()?.takeIf { it.isNotBlank() } ?: "Log masih kosong.")
                    }
                )
                if (lastCrash != null) {
                    SectionDivider(56.dp)
                    IosRow(
                        title = "Laporan crash terakhir",
                        icon = Icons.Filled.Warning,
                        iconColor = c.red,
                        chevron = true,
                        onClick = { logSheet = "Laporan crash" to lastCrash }
                    )
                }
            }
        }

        item(key = "footer") {
            Text(
                "Notara bekerja tanpa internet. Datamu tidak dikirim ke mana pun.",
                fontSize = 13.sp,
                color = c.secondaryLabel,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 20.dp)
            )
        }
    }

    pinFlow?.let { flow ->
        PinFlowSheet(
            flow = flow,
            vm = vm,
            onFinished = { message ->
                pinFlow = null
                if (message != null) {
                    haptics.success()
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (confirmImport) {
        IosAlert(
            title = "Import backup?",
            message = "Semua catatan, foto, pengingat, acara, dan data keuangan saat ini akan diganti isi file backup. Export dulu bila ingin menyimpan data sekarang.",
            confirmText = "Pilih File",
            destructive = true,
            onConfirm = onImport,
            onDismiss = { confirmImport = false }
        )
    }

    logSheet?.let { (title, text) ->
        LogSheet(
            title = title,
            text = text,
            onDismiss = { logSheet = null },
            onClear = {
                if (title == "Laporan crash") {
                    vm.clearLastCrash()
                    crashVersion++
                } else {
                    vm.clearDiagnosticLog()
                }
                logSheet = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinFlowSheet(flow: PinFlow, vm: AppViewModel, onFinished: (String?) -> Unit) {
    val c = Ios.colors
    val haptics = rememberHaptics()
    val checking by vm.checking.collectAsStateWithLifecycle()
    val lockedUntil by vm.lockedUntil.collectAsStateWithLifecycle()
    var step by remember { mutableStateOf(if (flow == PinFlow.SET) PinStep.NEW else PinStep.VERIFY) }
    var newLength by remember { mutableIntStateOf(6) }
    var firstPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var shakeKey by remember { mutableIntStateOf(0) }
    var resetKey by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun fail(text: String) {
        haptics.error()
        shakeKey++
        resetKey++
        message = text
    }

    ModalBottomSheet(
        onDismissRequest = { onFinished(null) },
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BarTextButton("Batal") { onFinished(null) }
                    Spacer(Modifier.weight(1f))
                    Text(
                        when (flow) {
                            PinFlow.SET -> "Aktifkan PIN"
                            PinFlow.CHANGE -> "Ganti PIN"
                            PinFlow.REMOVE -> "Matikan PIN"
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label
                    )
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(64.dp))
                }
                Spacer(Modifier.height(20.dp))
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally { it / 2 } + androidx.compose.animation.fadeIn()) togetherWith
                            (slideOutHorizontally { -it / 2 } + androidx.compose.animation.fadeOut())
                    },
                    label = "pinStep"
                ) { current ->
                    when (current) {
                        PinStep.VERIFY -> {
                            val wait = ((lockedUntil - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
                            PinEntryPage(
                                title = "Masukkan PIN saat ini",
                                subtitle = null,
                                length = vm.pinLength,
                                resetKey = resetKey,
                                shakeKey = shakeKey,
                                busy = checking,
                                enabled = wait == 0L,
                                message = if (wait > 0) "Terlalu banyak percobaan. Coba lagi nanti." else message,
                                onComplete = { pin ->
                                    vm.verifyPin(pin) { ok ->
                                        when {
                                            !ok -> fail("PIN salah")
                                            flow == PinFlow.REMOVE -> {
                                                vm.clearPin()
                                                onFinished("PIN dimatikan")
                                            }
                                            else -> {
                                                message = null
                                                step = PinStep.NEW
                                            }
                                        }
                                    }
                                }
                            )
                        }
                        PinStep.NEW -> PinEntryPage(
                            title = "Masukkan PIN baru",
                            subtitle = "$newLength digit",
                            length = newLength,
                            resetKey = resetKey + newLength * 1000,
                            shakeKey = shakeKey,
                            busy = false,
                            enabled = true,
                            message = message,
                            onComplete = { pin ->
                                firstPin = pin
                                message = null
                                step = PinStep.CONFIRM
                            },
                            footer = {
                                BarTextButton(if (newLength == 6) "Pakai PIN 4 digit" else "Pakai PIN 6 digit") {
                                    newLength = if (newLength == 6) 4 else 6
                                }
                            }
                        )
                        PinStep.CONFIRM -> PinEntryPage(
                            title = "Ketik ulang PIN baru",
                            subtitle = null,
                            length = newLength,
                            resetKey = resetKey,
                            shakeKey = shakeKey,
                            busy = saving,
                            enabled = !saving,
                            message = message,
                            onComplete = { pin ->
                                if (pin == firstPin) {
                                    saving = true
                                    vm.setPin(pin) {
                                        saving = false
                                        onFinished(if (flow == PinFlow.SET) "PIN aktif" else "PIN diganti")
                                    }
                                } else {
                                    fail("PIN tidak cocok. Ulangi dari awal.")
                                    firstPin = ""
                                    step = PinStep.NEW
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogSheet(title: String, text: String, onDismiss: () -> Unit, onClear: () -> Unit) {
    val c = Ios.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                SheetHeader(
                    title = title,
                    confirmText = "Salin",
                    cancelText = "Tutup",
                    onCancel = onDismiss,
                    onConfirm = {
                        clipboard.setText(AnnotatedString(text))
                        Toast.makeText(context, "Disalin", Toast.LENGTH_SHORT).show()
                    }
                )
                IosSection {
                    SelectionContainer {
                        Text(
                            text,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = c.label,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
                IosSection {
                    IosActionRow(if (title == "Laporan crash") "Hapus Laporan" else "Hapus Log", color = c.red, centered = true, onClick = onClear)
                }
            }
        }
    }
}

// ================================================================ v2.3 Fitur tambahan

/** Nilai saklar fitur tambahan saat ini. */
internal data class ExtrasState(
    val pushupCamera: Boolean,
    val laptopSync: Boolean,
    val study: Boolean,
    val onlineRates: Boolean
) {
    companion object {
        fun read(context: android.content.Context) = ExtrasState(
            pushupCamera = com.notara.app.features.Extras.pushupCamera(context),
            laptopSync = com.notara.app.features.Extras.laptopSync(context),
            study = com.notara.app.features.Extras.study(context),
            onlineRates = com.notara.app.features.Extras.onlineRates(context)
        )
    }
}

@Composable
private fun ExtrasSection(extras: ExtrasState, onOpenSync: () -> Unit) {
    val c = Ios.colors
    val context = LocalContext.current
    val E = com.notara.app.features.Extras
    IosSection(
        header = "Fitur tambahan",
        footer = "Semua mati dari awal biar Notara tetap ringan. Mematikan fitur hanya menyembunyikannya: data yang sudah ada tetap tersimpan dan ikut backup."
    ) {
        IosRow(
            title = "Belajar & fokus",
            subtitle = "Timer fokus, jadwal pelajaran, tugas sekolah",
            icon = Icons.Filled.School,
            iconColor = c.indigo,
            trailing = {
                IosSwitch(checked = extras.study, onCheckedChange = { on ->
                    if (!E.setStudy(context, on)) {
                        Toast.makeText(context, "Fokus sedang berjalan. Akhiri dulu, baru bisa dimatikan.", Toast.LENGTH_LONG).show()
                    }
                })
            }
        )
        SectionDivider(56.dp)
        IosRow(
            title = "Push up pakai kamera",
            subtitle = if (extras.pushupCamera) "Kamera depan menghitung push up"
            else "Push up dihitung sensor jarak saja",
            icon = Icons.Filled.PhotoCamera,
            iconColor = c.orange,
            trailing = { IosSwitch(checked = extras.pushupCamera, onCheckedChange = { E.setPushupCamera(context, it) }) }
        )
        SectionDivider(56.dp)
        IosRow(
            title = "Kurs & emas online",
            subtitle = "Kurs ke rupiah dan harga emas dunia di Keuangan",
            icon = Icons.Filled.Public,
            iconColor = c.blue,
            trailing = { IosSwitch(checked = extras.onlineRates, onCheckedChange = { E.setOnlineRates(context, it) }) }
        )
        SectionDivider(56.dp)
        IosRow(
            title = "Sinkron ke laptop",
            subtitle = "Buka Notara di browser laptop lewat Wi-Fi yang sama",
            icon = Icons.Filled.Laptop,
            iconColor = c.teal,
            trailing = { IosSwitch(checked = extras.laptopSync, onCheckedChange = { E.setLaptopSync(context, it) }) }
        )
        if (extras.laptopSync) {
            SectionDivider(56.dp)
            IosRow(title = "Buka sinkron laptop", titleColor = c.accent, chevron = true, onClick = onOpenSync)
        }
    }
    if (extras.onlineRates) {
        SectionFooter("Kurs & emas online: Notara hanya mengambil kurs (data ECB lewat frankfurter.dev) dan harga emas & perak dunia (currency-api lewat jsDelivr) sekitar tiap 6 jam. Tidak ada catatan atau transaksi yang dikirim. Harga emas ini harga dunia, bukan harga Antam.")
    }
}
