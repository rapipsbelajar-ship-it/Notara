package com.notara.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import com.notara.app.data.CalmMath
import com.notara.app.data.CleanMath
import com.notara.app.data.UnlockWay
import com.notara.app.guard.BlockList
import com.notara.app.guard.FocusController
import com.notara.app.guard.GuardActivity
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.MonthDatePicker
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay

/**
 * v2.1: Diri › Jaga diri: hitungan hari bersih, tombol "lagi kepengen",
 * alasan berhenti, dan pemblokir konten dewasa (jalan di HP).
 */
@Composable
fun SelfGuardSection(onOpenStudy: () -> Unit, createRequest: Int = 0, onCreateHandled: () -> Unit = {}) {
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
    val waters by vm.plantWaters.collectAsStateWithLifecycle()
    val garden = remember(events, waters, now) { com.notara.app.data.PlantMath.garden(events, now, waters) }
    var urgeOpen by remember { mutableStateOf(false) }
    // v3.1: tombol + menambah target atau aturan; "Lagi kepengen" punya tombolnya sendiri di halaman ini.
    var addOpen by remember { mutableStateOf(false) }
    var editRule by remember { mutableIntStateOf(0) }
    LaunchedEffect(createRequest) { if (createRequest > 0) { addOpen = true; onCreateHandled() } }
    var confirmReset by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }

    // ---------------- Hari bersih
    if (!status.started) Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 18.dp)) {
        Text("Hari bersih", style = Nt.text.own, fontSize = Nt.size.title, color = c.label)
        Text(
            "Hitung berapa hari kamu bertahan. Tiap hari menumbuhkan tanamanmu, dan rekor terpanjangnya tersimpan.",
            fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
        )
        NtFilledButton("Mulai hari ini", Modifier.fillMaxWidth()) { haptics.success(); vm.start() }
        com.notara.app.ui.kit.MoreLink("Sudah mulai beberapa hari lalu", Modifier.padding(top = 4.dp)) { pickStart = true }
    } else {
        Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 10.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${animatedInt(status.days)}", style = Nt.text.amount, fontSize = 64.sp, lineHeight = 68.sp, color = c.label)
                Text("hari bersih", fontSize = Nt.size.heading, color = c.secondaryLabel, modifier = Modifier.padding(start = 10.dp, bottom = 13.dp))
            }
            status.nextMilestone?.let { next ->
                com.notara.app.ui.kit.StemProgress(CleanMath.progress(status), description = "Menuju $next hari")
                Text("${next - status.days} hari lagi ke $next", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 8.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 18.dp)) {
                MiniStat("${status.best}", "rekor", Modifier.weight(1f))
                MiniStat("${status.urgesThisRun}", "kali menahan", Modifier.weight(1f))
                MiniStat(Fmt.dayMonth(status.since), "mulai", Modifier.weight(1f))
            }
            NtFilledButton("Lagi kepengen", Modifier.fillMaxWidth()) { haptics.tap(); urgeOpen = true }
            Text(
                if (status.urgesToday > 0) "Hari ini kamu sudah menahan ${status.urgesToday} kali." else "Biasanya reda dalam 10 sampai 15 menit kalau dialihkan.",
                fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 8.dp, bottom = 22.dp)
            )
        }
    }

    PlantCard(garden)

    // ---------------- Alasan
    ReasonsEditor(reasonsRow?.text.orEmpty(), onSave = { vm.saveReasons(it) })

    // ---------------- Pemblokir
    BlockerSection(vm, version, editRule) { editRule = 0 }

    if (status.started) {
        NtSection {
            NtActionRow("Mulai lagi dari 0", color = c.red, centered = true) { confirmReset = true }
        }
    }

    if (addOpen) AddGuardSheet(
        started = status.started, onDismiss = { addOpen = false }, onStartToday = { addOpen = false; haptics.success(); vm.start() },
        onStartDate = { addOpen = false; pickStart = true }, onRule = { addOpen = false; editRule = it }
    )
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
                    "meditasi" -> context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_CALM))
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
private fun MiniStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = Nt.text.amount, fontSize = Nt.size.heading, color = Nt.colors.label)
        Text(label, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel)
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

@Composable
private fun UrgeSheet(reasons: String, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    val c = Nt.colors
    var showReasons by remember { mutableStateOf(false) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader(title = "Lagi kepengen", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
            Text(
                "Wajar kok. Rasa ini datang lalu pergi. Pilih satu cara buat mengalihkannya:",
                fontSize = Nt.size.body, color = c.label, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
            )
            NtSection {
                NtRow("Meditasi ${GuardPrefs.calmMinutes(LocalContext.current)} menit", subtitle = "Ikuti napasnya sampai rasanya lewat", icon = Icons.Rounded.SelfImprovement, chevron = true) { onChoose("meditasi") }
                SectionDivider(56.dp)
                NtRow("Tarik napas 1 menit", icon = Icons.Rounded.Spa, chevron = true) { onChoose("napas") }
                SectionDivider(56.dp)
                NtRow("Jalan kaki 10 menit", subtitle = "Notara kabari saat selesai", icon = Icons.AutoMirrored.Rounded.DirectionsWalk, chevron = true) { onChoose("jalan") }
                // v2.3: hanya bila fitur tambahan "Belajar & fokus" menyala.
                if (com.notara.app.features.Extras.study(LocalContext.current)) {
                    SectionDivider(56.dp)
                    NtRow("Mulai fokus belajar", icon = Icons.Rounded.Timer, iconColor = c.accent, chevron = true) { onChoose("fokus") }
                }
                SectionDivider(56.dp)
                NtRow("Baca alasanku", icon = Icons.AutoMirrored.Rounded.MenuBook) {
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

/** Yang bisa ditambah di Jaga diri. */
@Composable
private fun AddGuardSheet(started: Boolean, onDismiss: () -> Unit, onStartToday: () -> Unit, onStartDate: () -> Unit, onRule: (Int) -> Unit) {
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader(title = "Tambah ke Jaga diri", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
            if (!started) NtSection(header = "Target") {
                NtRow("Hari bersih mulai hari ini", icon = Icons.Rounded.Spa, chevron = true, onClick = onStartToday)
                SectionDivider(56.dp)
                NtRow("Sudah mulai beberapa hari lalu", subtitle = "Pilih tanggal mulainya", icon = Icons.Rounded.History, chevron = true, onClick = onStartDate)
            }
            NtSection(header = "Aturan pemblokir") {
                NtRow("Blokir satu situs", icon = Icons.Rounded.Language, chevron = true) { onRule(1) }
                SectionDivider(56.dp)
                NtRow("Blokir kata pencarian", icon = Icons.Rounded.TextFields, chevron = true) { onRule(2) }
                SectionDivider(56.dp)
                NtRow("Kunci satu aplikasi", icon = Icons.Rounded.Apps, chevron = true) { onRule(3) }
            }
        }
    }
}

@Composable
private fun StartDateSheet(onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val c = Nt.colors
    var day by remember { mutableLongStateOf(CalendarMath.startOfDay(System.currentTimeMillis())) }
    val today = CalendarMath.startOfDay(System.currentTimeMillis())
    NtSheet(onDismissRequest = onDismiss) {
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

// ================================================================== Pemblokir

@Composable
private fun BlockerSection(vm: GuardViewModel, version: Int, ask: Int = 0, onAsked: () -> Unit = {}) {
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
    LaunchedEffect(ask) { when (ask) { 1, 2 -> editList = ask; 3 -> { vm.loadApps(); pickApps = true } }; if (ask != 0) onAsked() }
    var pinFlow by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showTester by remember { mutableStateOf(false) }
    val screenScan = remember(version) { GuardPrefs.screenScan(context) }
    val lastBlocked = remember(version) { GuardPrefs.blockedLog(context).firstOrNull() }
    val locked = on || focusActive
    var detail by rememberSaveable { mutableStateOf(false) }

    val method = remember(version) { GuardPrefs.unlockWay(context) }
    val calm = remember(version) { GuardPrefs.calmMinutes(context) }
    val hasPin = remember(version) { GuardPrefs.hasControlPin(context) }
    // v2.7: kartu utama cukup saklar, izin, dan riwayat. Rinciannya dilipat di "Atur pemblokir".
    NtSection(
        header = "Pemblokir konten dewasa",
        footer = if (serviceOn) null
        else "Tombol izin abu-abu? Buka Info aplikasi Notara › titik tiga di pojok › Izinkan setelan terbatas, lalu coba lagi.",
        info = "Menutup situs dewasa, pencarian (termasuk pelesetan seperti b0kep), aplikasi dewasa, serta halaman di browser dalam aplikasi lain (X, Telegram, Instagram, TikTok, dll.). Semua dicek di HP, tanpa server.\n\n" +
            "Mematikan pemblokir butuh meditasi atau PIN kontrol. Izin Aksesibilitas tetap bisa kamu matikan dari Pengaturan HP, jadi ini alat bantu disiplin, bukan kunci mutlak."
    ) {
        NtRow(
            "Pemblokir", subtitle = if (on) "Menyala · $blockedCount kali memblokir" else "Mati",
            icon = Icons.Rounded.Shield,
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
            icon = Icons.Rounded.History, chevron = true
        ) { showLog = true }
        SectionDivider(56.dp)
        NtRow(
            if (detail) "Tutup pengaturan" else "Atur pemblokir",
            subtitle = if (detail) null else "Daftar blokir, cara buka, DNS",
            icon = Icons.Rounded.Tune,
            chevron = !detail
        ) { detail = !detail }
    }
    if (showLog) BlockedLogSheet(onDismiss = { showLog = false })
    if (showTester) BlockTesterSheet(onDismiss = { showTester = false })

    AnimatedVisibility(detail, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column {
            // ---------------- Daftar blokir
            NtSection(header = "Yang diblokir") {
                NtRow("Situs tambahan", value = if (sites.isEmpty()) "${compactCount(listSize)} bawaan" else "${sites.size} + bawaan", icon = Icons.Rounded.Language, chevron = true) { editList = 1 }
                SectionDivider(56.dp)
                NtRow("Kata pencarian tambahan", value = "${words.size}", icon = Icons.Rounded.TextFields, chevron = true) { editList = 2 }
                SectionDivider(56.dp)
                NtRow("Aplikasi yang selalu dikunci", value = "${blockedApps.size}", icon = Icons.Rounded.Apps, chevron = true) {
                    vm.loadApps(); pickApps = true
                }
                SectionDivider(56.dp)
                NtRow(
                    "Cek isi layar",
                    subtitle = if (screenScan) "Judul & teks halaman ikut dicek" else "Hanya alamat dan kolom cari",
                    icon = Icons.Rounded.Visibility,
                    trailing = {
                        NtSwitch(screenScan, { want ->
                            if (!want && on) {
                                Toast.makeText(context, "Matikan pemblokir dulu untuk mematikan ini", Toast.LENGTH_LONG).show()
                            } else GuardPrefs.setScreenScan(context, want)
                        })
                    }
                )
                SectionDivider(56.dp)
                NtRow("Cek situs atau kata", subtitle = "Kalau ada yang lolos", icon = Icons.Rounded.Search, chevron = true) {
                    showTester = true
                }
            }

            // ---------------- Cara membuka
            NtSection(
                header = "Cara membuka kunci",
                footer = if (locked) "Terkunci selama pemblokir menyala atau fokus berjalan. Matikan dulu untuk mengubah." else null,
                info = "Dipakai untuk mematikan pemblokir dan mengakhiri fokus ketat lebih cepat. Selama meditasi, keluar dari layarnya berarti mulai lagi dari awal. PIN bisa dipegang orang tua atau teman."
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    NtSegmented(
                        options = listOf("Meditasi", "PIN", "Salah satu"),
                        selected = method.ordinal,
                        onSelect = { i ->
                            if (locked) return@NtSegmented
                            val m = UnlockWay.entries[i]
                            if (m != UnlockWay.CALM && !hasPin) pinFlow = true
                            GuardPrefs.setUnlockWay(context, m)
                        }
                    )
                }
                SectionDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SelfImprovement, null, tint = c.accent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Lama meditasi", fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f))
                    StepButton(Icons.Rounded.Remove, "Kurangi lama meditasi", enabled = !locked && calm > CalmMath.MINUTES.first()) { GuardPrefs.setCalmMinutes(context, CalmMath.step(calm, -1)) }
                    Text("$calm mnt", fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, modifier = Modifier.widthIn(min = 64.dp), textAlign = TextAlign.Center)
                    StepButton(Icons.Rounded.Add, "Tambah lama meditasi", enabled = !locked && calm < CalmMath.MINUTES.last()) { GuardPrefs.setCalmMinutes(context, CalmMath.step(calm, 1)) }
                }
                SectionDivider(56.dp)
                NtRow(if (hasPin) "Ganti PIN kontrol" else "Atur PIN kontrol", icon = Icons.Rounded.Key, chevron = true, enabled = !locked) {
                    pinFlow = true
                }
                SectionDivider(56.dp)
                NtRow("Coba meditasinya", subtitle = "Tidak membuka apa pun, boleh berhenti kapan saja", icon = Icons.Rounded.Spa, chevron = true) {
                    context.startActivity(GuardActivity.intent(context, GuardActivity.MODE_CALM))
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
                    icon = Icons.Rounded.Dns, chevron = true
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
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Nt.colors
    Box(
        Modifier.size(44.dp).padding(4.dp).clip(CircleShape).background(c.fill).bounceClick(enabled = enabled, pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = if (enabled) c.accent else c.tertiaryLabel, modifier = Modifier.size(20.dp)) }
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
    NtSheet(onDismissRequest = onDismiss) {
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

/** v2.5: angka besar diringkas (1.154.563 -> "1,15 jt", 61.164 -> "61 rb") agar baris tidak sesak. */
internal fun compactCount(n: Int): String = when {
    n >= 1_000_000 -> String.format(java.util.Locale("id"), "%.2f jt", n / 1_000_000.0).replace(",00 jt", " jt")
    n >= 10_000 -> "${n / 1000} rb"
    else -> String.format(java.util.Locale("id"), "%,d", n)
}
