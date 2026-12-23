package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notara.app.data.BlockMatcher
import com.notara.app.data.CalendarMath
import com.notara.app.data.CleanMath
import com.notara.app.guard.BlockList
import com.notara.app.guard.FocusController
import com.notara.app.guard.GuardActivity
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.MonthDatePicker
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionFooter
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay

/**
 * v2.1: Diri › Jaga diri: hitungan hari bersih, tombol "lagi kepengen",
 * alasan berhenti, dan pemblokir konten dewasa (jalan di HP).
 */
@Composable
fun SelfGuardSection(onOpenStudy: () -> Unit) {
    val vm: GuardViewModel = viewModel()
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val events by vm.cleanEvents.collectAsStateWithLifecycle()
    val reasonsRow by vm.reasons.collectAsStateWithLifecycle()
    val version by vm.guardVersion.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = System.currentTimeMillis() }
    val status = remember(events, now) { CleanMath.status(events, now) }
    // v2.4: tanaman motivasi dari catatan hari bersih yang sama.
    val garden = remember(events, now) { com.notara.app.data.PlantMath.garden(events, now) }
    var urgeOpen by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }

    // ---------------- Hari bersih
    NtSection {
        Column(Modifier.fillMaxWidth().padding(vertical = 22.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!status.started) {
                Text("Hari bersih", fontSize = Nt.size.title, fontWeight = FontWeight.Bold, color = c.label)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Hitung berapa hari kamu bertahan. Rekor terpanjangmu ikut tersimpan.",
                    fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                NtFilledButton("Mulai hari ini", Modifier.fillMaxWidth()) { haptics.success(); vm.start() }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Sudah bersih sejak beberapa hari lalu?",
                    fontSize = Nt.size.callout, color = c.accent,
                    modifier = Modifier.clip(CircleShape).bounceClick { pickStart = true }.padding(10.dp)
                )
            } else {
                // v2.5: cincin menuju target berikutnya, angka berhitung naik saat dibuka.
                CleanRing(
                    days = status.days,
                    progress = if (status.nextMilestone != null) CleanMath.progress(status) else 1f
                )
                Spacer(Modifier.height(10.dp))
                status.nextMilestone?.let { next ->
                    Text("Target berikutnya $next hari (${next - status.days} lagi)", fontSize = Nt.size.footnote, color = c.secondaryLabel)
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    MiniStat("${status.best}", "rekor hari")
                    MiniStat("${status.urgesThisRun}", "kali menahan")
                    MiniStat(Fmt.dayMonth(status.since), "mulai")
                }
            }
        }
    }
    if (status.started || events.isNotEmpty()) {
        NtFilledButton(
            "Lagi kepengen",
            color = c.orange,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp).fillMaxWidth()
        ) { haptics.tap(); urgeOpen = true }
        SectionFooter(
            if (status.urgesToday > 0) "Hari ini kamu sudah menahan ${status.urgesToday} kali. Itu kemenangan." else
                "Biasanya reda dalam 10-15 menit kalau dialihkan."
        )
    }

    // ---------------- Tanamanku (v2.4)
    PlantCard(garden)

    // ---------------- Alasan
    ReasonsEditor(reasonsRow?.text.orEmpty(), onSave = { vm.saveReasons(it) })

    // ---------------- Pemblokir
    BlockerSection(vm, version)

    if (status.started) {
        NtSection {
            NtActionRow("Mulai lagi dari 0", color = c.red, centered = true) { confirmReset = true }
        }
    }

    if (urgeOpen) {
        UrgeSheet(
            reasons = reasonsRow?.text.orEmpty(),
            onDismiss = { urgeOpen = false },
            onChoose = { note ->
                vm.urge(note)
                if (status.started && garden.plant.wateredToday < 3) {
                    Toast.makeText(context, "Tanamanmu disiram. Kamu hebat bertahan.", Toast.LENGTH_SHORT).show()
                }
                when (note) {
                    "pushup" -> context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_PUSHUP, target = 20))
                    "napas" -> context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_BREATH))
                    "jalan" -> {
                        FocusController.startWalk(context, 10)
                        Toast.makeText(context, "Taruh HP, jalan dulu 10 menit. Nanti Notara kabari.", Toast.LENGTH_LONG).show()
                    }
                    "fokus" -> onOpenStudy()
                }
                if (note != "alasan") urgeOpen = false
            }
        )
    }
    if (confirmReset) {
        NtAlert(
            title = "Mulai lagi dari 0?",
            message = "Tidak apa-apa, yang penting kamu mulai lagi. Rekor ${status.best} hari tetap tersimpan.",
            confirmText = "Mulai lagi",
            destructive = true,
            onConfirm = { vm.reset() },
            onDismiss = { confirmReset = false }
        )
    }
    if (pickStart) {
        StartDateSheet(onDismiss = { pickStart = false }, onPick = { day -> vm.startAt(day); pickStart = false })
    }
}

@Composable
private fun MiniStat(value: String, label: String) {
    val c = Nt.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = Nt.size.heading, fontWeight = FontWeight.SemiBold, color = c.label)
        Text(label, fontSize = Nt.size.caption, color = c.secondaryLabel)
    }
}

@Composable
private fun ReasonsEditor(saved: String, onSave: (String) -> Unit) {
    val c = Nt.colors
    androidx.compose.runtime.key(saved.isEmpty()) {
        var text by rememberSaveable { mutableStateOf(saved) }
        var dirty by remember { mutableStateOf(false) }
        LaunchedEffect(saved) { if (!dirty && saved != text) text = saved }
        val latest by rememberUpdatedState(text)
        LaunchedEffect(text) {
            if (!dirty) return@LaunchedEffect
            delay(1_000)
            onSave(latest); dirty = false
        }
        DisposableEffect(Unit) { onDispose { if (dirty) onSave(latest) } }
        NtSection(header = "Alasanku berhenti", info = "Baca lagi saat lagi kepengen. Tersimpan terenkripsi di HP ini.") {
            Box(Modifier.fillMaxWidth().heightIn(min = 110.dp).padding(16.dp)) {
                if (text.isEmpty()) Text("Mis. biar fokus sekolah, biar lebih percaya diri, buat orang yang aku sayang…", fontSize = Nt.size.body, color = c.tertiaryLabel)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(5_000); dirty = true },
                    textStyle = TextStyle(fontSize = Nt.size.body, lineHeight = 24.sp, color = c.label),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UrgeSheet(reasons: String, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    val c = Nt.colors
    var showReasons by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = "Lagi kepengen", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                Text(
                    "Wajar kok. Rasa ini datang lalu pergi. Pilih satu cara buat mengalihkannya:",
                    fontSize = Nt.size.body, color = c.label, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
                NtSection {
                    NtRow("Push up 20 kali", subtitle = if (com.notara.app.features.Extras.pushupCamera(LocalContext.current)) "Dihitung kamera atau sensor" else "Dihitung sensor jarak", icon = Icons.Filled.FitnessCenter, iconColor = c.orange, chevron = true) { onChoose("pushup") }
                    SectionDivider(56.dp)
                    NtRow("Tarik napas 1 menit", icon = Icons.Filled.Spa, iconColor = c.teal, chevron = true) { onChoose("napas") }
                    SectionDivider(56.dp)
                    NtRow("Jalan kaki 10 menit", subtitle = "Notara kabari saat selesai", icon = Icons.AutoMirrored.Filled.DirectionsWalk, iconColor = c.green, chevron = true) { onChoose("jalan") }
                    // v2.3: hanya bila fitur tambahan "Belajar & fokus" menyala.
                    if (com.notara.app.features.Extras.study(LocalContext.current)) {
                        SectionDivider(56.dp)
                        NtRow("Mulai fokus belajar", icon = Icons.Filled.Timer, iconColor = c.accent, chevron = true) { onChoose("fokus") }
                    }
                    SectionDivider(56.dp)
                    NtRow("Baca alasanku", icon = Icons.AutoMirrored.Filled.MenuBook, iconColor = c.blue) {
                        if (!showReasons) onChoose("alasan")
                        showReasons = true
                    }
                }
                if (showReasons) {
                    NtSection(header = "Alasanku") {
                        Text(
                            reasons.ifBlank { "Belum ada. Tulis alasanmu di bagian Jaga diri, biar bisa dibaca di saat seperti ini." },
                            fontSize = Nt.size.body, lineHeight = 24.sp, color = if (reasons.isBlank()) c.secondaryLabel else c.label,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDateSheet(onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val c = Nt.colors
    var day by remember { mutableLongStateOf(CalendarMath.startOfDay(System.currentTimeMillis())) }
    val today = CalendarMath.startOfDay(System.currentTimeMillis())
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                SheetHeader(title = "Bersih sejak", confirmText = "Mulai", onCancel = onDismiss, onConfirm = {
                    // Siang hari itu, supaya tidak bergeser bila jam HP berubah.
                    onPick(day.coerceAtMost(today) + 12 * 60 * 60_000L)
                })
                NtSection(footer = "Pilih hari pertama kamu bersih. Tanggal setelah hari ini diabaikan.") {
                    MonthDatePicker(selectedDay = day, onSelect = { day = it.coerceAtMost(today) })
                }
            }
        }
    }
}

// ================================================================== Pemblokir

@Composable
private fun BlockerSection(vm: GuardViewModel, version: Int) {
    val c = Nt.colors
    val context = LocalContext.current
    val serviceOn = rememberGuardServiceEnabled()
    val on = remember(version) { GuardPrefs.blockerOn(context) }
    val blockedCount = remember(version) { GuardPrefs.blockedCount(context) }
    val sites = remember(version) { GuardPrefs.extraSites(context) }
    val words = remember(version) { GuardPrefs.extraWords(context) }
    val blockedApps = remember(version) { GuardPrefs.blockedApps(context) }
    val focusActive = remember(version) { GuardPrefs.focusActive(context) }
    val listSize = remember(version) { BlockList.size(context) }
    val appsList by vm.apps.collectAsStateWithLifecycle()
    var editList by remember { mutableIntStateOf(0) } // 1 situs, 2 kata
    var pickApps by remember { mutableStateOf(false) }
    var pinFlow by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showTester by remember { mutableStateOf(false) }
    val screenScan = remember(version) { GuardPrefs.screenScan(context) }
    val lastBlocked = remember(version) { GuardPrefs.blockedLog(context).firstOrNull() }
    val locked = on || focusActive
    var detail by rememberSaveable { mutableStateOf(false) }

    val method = remember(version) { GuardPrefs.unlockMethod(context) }
    val target = remember(version) { GuardPrefs.pushupTarget(context) }
    val hasPin = remember(version) { GuardPrefs.hasControlPin(context) }
    // v2.7: kartu utama cukup saklar, izin, dan riwayat. Rinciannya dilipat di "Atur pemblokir".
    NtSection(
        header = "Pemblokir konten dewasa",
        footer = if (serviceOn) null
        else "Tombol izin abu-abu? Buka Info aplikasi Notara › titik tiga di pojok › Izinkan setelan terbatas, lalu coba lagi.",
        info = "Menutup situs dewasa, pencarian (termasuk pelesetan seperti b0kep), aplikasi dewasa, serta halaman di browser dalam aplikasi lain (X, Telegram, Instagram, TikTok, dll.). Semua dicek di HP, tanpa server.\n\n" +
            "Mematikan pemblokir butuh push up atau PIN kontrol. Izin Aksesibilitas tetap bisa kamu matikan dari Pengaturan HP, jadi ini alat bantu disiplin, bukan kunci mutlak."
    ) {
        NtRow(
            "Pemblokir", subtitle = if (on) "Menyala · $blockedCount kali memblokir" else "Mati",
            icon = Icons.Filled.Shield, iconColor = c.indigo,
            trailing = {
                NtSwitch(on, { want ->
                    if (want) {
                        GuardPrefs.setBlockerOn(context, true)
                        if (!serviceOn) Toast.makeText(context, "Nyalakan juga izin Aksesibilitas Notara di bawah", Toast.LENGTH_LONG).show()
                    } else {
                        context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_UNLOCK, GuardActivity.ACTION_BLOCKER_OFF))
                    }
                })
            }
        )
        if (on && !serviceOn) {
            SectionDivider(56.dp)
            GuardServiceRow("Pemblokir belum bisa bekerja tanpa izin ini")
        }
        SectionDivider(56.dp)
        NtRow(
            "Riwayat blokir",
            subtitle = lastBlocked?.let { "Terakhir: " + it.reason } ?: "Belum ada",
            icon = Icons.Filled.History, iconColor = c.gray, chevron = true
        ) { showLog = true }
        SectionDivider(56.dp)
        NtRow(
            if (detail) "Tutup pengaturan" else "Atur pemblokir",
            subtitle = if (detail) null else "Daftar blokir, cara buka, DNS",
            icon = Icons.Filled.Tune, iconColor = c.teal,
            chevron = !detail
        ) { detail = !detail }
    }
    if (showLog) BlockedLogSheet(onDismiss = { showLog = false })
    if (showTester) BlockTesterSheet(onDismiss = { showTester = false })

    AnimatedVisibility(detail, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column {
            // ---------------- Daftar blokir
            NtSection(header = "Yang diblokir") {
                NtRow("Situs tambahan", value = if (sites.isEmpty()) "${compactCount(listSize)} bawaan" else "${sites.size} + bawaan", icon = Icons.Filled.Language, iconColor = c.blue, chevron = true) { editList = 1 }
                SectionDivider(56.dp)
                NtRow("Kata pencarian tambahan", value = "${words.size}", icon = Icons.Filled.TextFields, iconColor = c.teal, chevron = true) { editList = 2 }
                SectionDivider(56.dp)
                NtRow("Aplikasi yang selalu dikunci", value = "${blockedApps.size}", icon = Icons.Filled.Apps, iconColor = c.orange, chevron = true) {
                    vm.loadApps(); pickApps = true
                }
                SectionDivider(56.dp)
                NtRow(
                    "Cek isi layar",
                    subtitle = if (screenScan) "Judul & teks halaman ikut dicek" else "Hanya alamat dan kolom cari",
                    icon = Icons.Filled.Visibility, iconColor = c.purple,
                    trailing = {
                        NtSwitch(screenScan, { want ->
                            if (!want && on) {
                                Toast.makeText(context, "Matikan pemblokir dulu untuk mematikan ini", Toast.LENGTH_LONG).show()
                            } else GuardPrefs.setScreenScan(context, want)
                        })
                    }
                )
                SectionDivider(56.dp)
                NtRow("Cek situs atau kata", subtitle = "Kalau ada yang lolos", icon = Icons.Filled.Search, iconColor = c.green, chevron = true) {
                    showTester = true
                }
            }

            // ---------------- Cara membuka
            NtSection(
                header = "Cara membuka kunci",
                footer = if (locked) "Terkunci selama pemblokir menyala atau fokus berjalan. Matikan dulu untuk mengubah." else null,
                info = "Dipakai untuk mematikan pemblokir dan mengakhiri fokus ketat lebih cepat. PIN bisa dipegang orang tua atau teman."
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    NtSegmented(
                        options = listOf("Push up", "PIN", "Salah satu"),
                        selected = when (method) { GuardPrefs.UNLOCK_PIN -> 1; GuardPrefs.UNLOCK_EITHER -> 2; else -> 0 },
                        onSelect = { i ->
                            if (locked) return@NtSegmented
                            val m = listOf(GuardPrefs.UNLOCK_PUSHUP, GuardPrefs.UNLOCK_PIN, GuardPrefs.UNLOCK_EITHER)[i]
                            if (m != GuardPrefs.UNLOCK_PUSHUP && !hasPin) pinFlow = true
                            GuardPrefs.setUnlockMethod(context, m)
                        }
                    )
                }
                SectionDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FitnessCenter, null, tint = c.orange, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Jumlah push up", fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f))
                    StepButton(Icons.Filled.Remove, enabled = !locked && target > 5) { GuardPrefs.setPushupTarget(context, target - 5) }
                    Text("$target", fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label, modifier = Modifier.width(44.dp), textAlign = TextAlign.Center)
                    StepButton(Icons.Filled.Add, enabled = !locked) { GuardPrefs.setPushupTarget(context, target + 5) }
                }
                SectionDivider(56.dp)
                NtRow(if (hasPin) "Ganti PIN kontrol" else "Atur PIN kontrol", icon = Icons.Filled.Key, iconColor = c.gray, chevron = true, enabled = !locked) {
                    pinFlow = true
                }
                SectionDivider(56.dp)
                NtRow("Coba hitung push up", subtitle = "Latihan 5 kali, tidak membuka apa pun", icon = Icons.Filled.FitnessCenter, iconColor = c.green, chevron = true) {
                    context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_PUSHUP, target = 5))
                }
            }

            // v2.4: lapisan kedua di luar Notara (DNS pribadi), dengan tombol salin.
            NtSection(
                header = "Lapisan kedua (disarankan)",
                footer = "Tempel di Pengaturan HP › Koneksi/Jaringan › DNS pribadi.",
                info = "Itu layanan CleanBrowsing (bukan Notara): menyaring situs dewasa di semua aplikasi dan memaksa SafeSearch Google/YouTube, jadi gambar dewasa di hasil cari ikut tersaring."
            ) {
                NtRow(
                    SuggestedPrivateDns,
                    subtitle = "Ketuk untuk menyalin",
                    icon = Icons.Filled.Dns, iconColor = c.blue, chevron = true
                ) { copyText(context, SuggestedPrivateDns) }
            }
        }
    }

    if (editList != 0) {
        WordListSheet(
            title = if (editList == 1) "Situs tambahan" else "Kata tambahan",
            placeholder = if (editList == 1) "contoh.com" else "kata atau frasa",
            items = if (editList == 1) sites else words,
            canRemove = !on,
            normalize = { raw ->
                if (editList == 1) BlockMatcher.normalizeHost(raw)?.takeIf { it.contains('.') }
                else raw.trim().lowercase().takeIf { it.length >= 2 }
            },
            onDismiss = { editList = 0 },
            onChange = { set -> if (editList == 1) GuardPrefs.setExtraSites(context, set) else GuardPrefs.setExtraWords(context, set) }
        )
    }
    if (pickApps) {
        AppPickerSheet(
            title = "Selalu dikunci",
            apps = appsList,
            initial = blockedApps,
            onLoad = { vm.loadApps() },
            onDismiss = { pickApps = false },
            onDone = { picked ->
                // Saat pemblokir menyala, daftar hanya bisa ditambah.
                GuardPrefs.setBlockedApps(context, if (on) blockedApps + picked else picked)
                if (on && !picked.containsAll(blockedApps)) Toast.makeText(context, "Matikan pemblokir dulu untuk mengurangi daftar", Toast.LENGTH_LONG).show()
                pickApps = false
            },
            footer = "ditutup selama pemblokir menyala"
        )
    }
    if (pinFlow) {
        ControlPinDialog(hasPin = hasPin, onDismiss = { pinFlow = false }, onSet = { pin ->
            vm.setControlPin(pin) {
                Toast.makeText(context, "PIN kontrol disimpan", Toast.LENGTH_SHORT).show()
            }
            pinFlow = false
        })
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val c = Nt.colors
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(c.fill).bounceClick(enabled = enabled, pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = if (enabled) c.accent else c.tertiaryLabel, modifier = Modifier.size(20.dp)) }
}

/** Buat/ganti PIN kontrol (ganti butuh PIN lama). */
@Composable
private fun ControlPinDialog(hasPin: Boolean, onDismiss: () -> Unit, onSet: (String) -> Unit) {
    val c = Nt.colors
    var verified by remember { mutableStateOf(!hasPin) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(c.groupedBackground).padding(vertical = 40.dp)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!verified) {
                    ControlPinEntry("PIN kontrol lama", onResult = { ok -> if (ok) verified = true })
                } else {
                    ControlPinCreate(onDone = onSet)
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "Batal", fontSize = Nt.size.body, color = c.accent,
                    modifier = Modifier.clip(CircleShape).bounceClick(onClick = onDismiss).padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WordListSheet(
    title: String,
    placeholder: String,
    items: Set<String>,
    canRemove: Boolean,
    normalize: (String) -> String?,
    onDismiss: () -> Unit,
    onChange: (Set<String>) -> Unit
) {
    val c = Nt.colors
    var list by remember { mutableStateOf(items.sorted()) }
    var input by remember { mutableStateOf("") }
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
                SheetHeader(title = title, cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                NtSection(footer = if (canRemove) "Ketuk × untuk menghapus." else "Saat pemblokir menyala, daftar hanya bisa ditambah.") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CellTextField(input, { input = it.take(80) }, placeholder, modifier = Modifier.weight(1f))
                        Text(
                            "Tambah", fontSize = Nt.size.body, color = c.accent, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 12.dp).clip(CircleShape).bounceClick {
                                val value = normalize(input)
                                if (value == null) {
                                    Toast.makeText(context, "Isinya belum benar", Toast.LENGTH_SHORT).show()
                                } else {
                                    list = (list + value).distinct().sorted()
                                    onChange(list.toSet())
                                    input = ""
                                }
                            }.padding(8.dp)
                        )
                    }
                    list.forEach { item ->
                        SectionDivider()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item, fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f))
                            if (canRemove) {
                                Text(
                                    "×", fontSize = Nt.size.title, color = c.red,
                                    modifier = Modifier.clip(CircleShape).bounceClick {
                                        list = list - item
                                        onChange(list.toSet())
                                    }.padding(horizontal = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** v2.5: cincin hari bersih (busur hijau bergradasi yang mengisi dengan pegas + angka berhitung). */
@Composable
private fun CleanRing(days: Int, progress: Float) {
    val c = Nt.colors
    val p by androidx.compose.animation.core.animateFloatAsState(
        progress.coerceIn(0f, 1f),
        androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = androidx.compose.animation.core.Spring.StiffnessVeryLow),
        label = "cleanRing"
    )
    val glow by rememberPulse(2600)
    val track = c.fill
    val green = c.green
    val teal = c.teal
    Box(Modifier.size(176.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val stroke = size.minDimension * 0.075f
            val inset = stroke / 2 + size.minDimension * 0.04f
            val arcSize = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawCircle(green.copy(alpha = 0.10f + 0.08f * glow), radius = size.minDimension / 2 - inset + stroke * (1.2f + 0.4f * glow), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * 0.5f))
            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            if (p > 0.001f) drawArc(
                androidx.compose.ui.graphics.Brush.sweepGradient(listOf(teal, green, green, teal)),
                -90f, 360f * p, false, topLeft, arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${animatedInt(days)}", fontSize = 60.sp, fontWeight = FontWeight.Bold, color = c.green, lineHeight = 62.sp)
            Text("hari bersih", fontSize = Nt.size.callout, color = c.secondaryLabel)
        }
    }
}

/** v2.5: angka besar diringkas (1.154.563 -> "1,15 jt", 61.164 -> "61 rb") agar baris tidak sesak. */
internal fun compactCount(n: Int): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale("id"), "%.2f jt", n / 1_000_000.0).replace(",00 jt", " jt")
    n >= 10_000 -> "${n / 1000} rb"
    else -> String.format(java.util.Locale("id"), "%,d", n)
}
