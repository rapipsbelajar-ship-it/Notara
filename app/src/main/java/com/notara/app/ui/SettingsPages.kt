package com.notara.app.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.notara.app.data.SnoozeChoices
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notara.app.BuildConfig
import com.notara.app.data.DrawInput
import com.notara.app.data.ThemeMode
import com.notara.app.features.Extras
import com.notara.app.finance.FinanceUiPrefs
import com.notara.app.finance.PlusMode
import com.notara.app.guard.GuardPrefs
import com.notara.app.reminder.ReminderPrefs
import com.notara.app.reminder.ReminderScheduler
import com.notara.app.sound.SoundStore
import com.notara.app.ui.kit.ColorDotChoice
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val Inset = 56.dp

/** Pilihan tunggal dengan penjelasan tiap pilihan. */
@Composable
private fun <T> ChoiceSection(header: String, options: List<T>, selected: T, label: (T) -> String, hint: (T) -> String?, onPick: (T) -> Unit) {
    val haptics = rememberHaptics()
    NtSection(header = header) {
        options.forEachIndexed { i, o ->
            if (i > 0) SectionDivider()
            NtRow(
                label(o), subtitle = hint(o),
                trailing = { if (o == selected) Icon(Icons.Rounded.Check, "Terpilih", tint = Nt.colors.accent) },
                onClick = { haptics.tick(); onPick(o) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LookPage(vm: AppViewModel) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val theme by vm.themeMode.collectAsStateWithLifecycle()
    val accent by vm.accentIndex.collectAsStateWithLifecycle()
    val glass by vm.glassBlur.collectAsStateWithLifecycle()
    val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
    val look by vm.look.collectAsStateWithLifecycle()
    val glow by vm.glowIndex.collectAsStateWithLifecycle()
    val moving by vm.movingLight.collectAsStateWithLifecycle()
    Column {
        SectionHeader("Gaya")
        com.notara.app.ui.aurora.LookPicker(look, glow, dark = com.notara.app.ui.resolveDark(theme), accent = accent) { haptics.tick(); vm.setLook(it) }
        if (look == com.notara.app.data.Look.AURORA) {
            NtSection(header = "Warna cahaya", footer = "Dipakai di latar, tombol, dan menu bawah. Gaya ini selalu gelap.") {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Glows.forEachIndexed { i, g -> ColorDotChoice(g.fill, selected = i == glow) { haptics.tick(); vm.setGlow(i) } }
                }
                SectionDivider()
                NtRow(Glows.getOrElse(glow) { Glows[0] }.name)
            }
            NtSection {
                NtRow(
                    "Cahaya bergerak", subtitle = "Diam sendiri kalau layar lama tidak disentuh, saat hemat baterai, atau kalau animasi HP dimatikan",
                    trailing = { NtSwitch(moving, vm::setMovingLight) }
                )
            }
        } else {
            SectionHeader("Tema")
            NtSegmented(listOf("Ikut sistem", "Terang", "Gelap"), modes.indexOf(theme), { vm.setThemeMode(modes[it]) }, Modifier.padding(horizontal = Nt.space.sheet))
            NtSection(header = "Warna aksen", footer = "Dipakai untuk tombol, pilihan aktif, dan batang kemajuan.") {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccentOrder.forEach { i ->
                        val choice = AccentChoices[i]
                        ColorDotChoice(if (c.dark) choice.dark else choice.light, selected = i == accent) { haptics.tick(); vm.setAccent(i) }
                    }
                }
                SectionDivider()
                NtRow(AccentChoices.getOrNull(accent)?.name ?: "Hutan")
            }
        }
        NtSection {
            NtRow(
                "Efek kaca di menu bawah", subtitle = if (NavBarSpec.blurSupported) "Isi di belakang menu terlihat samar. Sedikit lebih berat untuk HP" else "Butuh Android 12 ke atas",
                enabled = NavBarSpec.blurSupported, trailing = { NtSwitch(glass && NavBarSpec.blurSupported, vm::setGlassBlur, enabled = NavBarSpec.blurSupported) }
            )
        }
    }
}

@Composable
internal fun HomePage() {
    val context = LocalContext.current
    val today: TodayViewModel = viewModel()
    val layout by today.layout.collectAsStateWithLifecycle()
    val ui by FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val plus = remember(ui) { FinanceUiPrefs.plusMode(context) }
    Column {
        ChoiceSection("Tombol + di menu bawah", PlusMode.entries, plus, { it.label }, {
            when (it) {
                PlusMode.CONTEXT -> "Catatan baru di Catatan, transaksi di Keuangan, dan seterusnya. Tahan untuk semua aksi"
                PlusMode.TRANSACTION -> "Dari halaman mana pun. Tahan untuk aksi lain"
                PlusMode.HIDDEN -> "Tombol tambahnya ada di kanan atas tiap halaman"
            }
        }) { FinanceUiPrefs.setPlusMode(context, it) }
        SectionHeader("Susunan Hari ini")
        TodayLayoutEditor(layout, today::setLayout)
    }
}

@Composable
internal fun NotesPage(vm: AppViewModel) {
    val draw by vm.drawInput.collectAsStateWithLifecycle()
    ChoiceSection("Yang boleh menggambar", DrawInput.entries, draw, { it.label }, { it.hint }, vm::setDrawInput)
}

@Composable
internal fun AlertsPage(access: AlertAccess) {
    val c = Nt.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guard by GuardPrefs.changes(context).collectAsStateWithLifecycle()
    val reminderSound = remember(guard) { GuardPrefs.reminderSound(context) }
    val timerSound = remember(guard) { GuardPrefs.timerSound(context) }
    var reliable by remember { mutableStateOf(ReminderPrefs.reliable(context)) }
    var checking by remember { mutableStateOf(false) }
    val changes by ReminderPrefs.changes.collectAsStateWithLifecycle()
    val snoozes = remember(changes) { ReminderPrefs.snoozes(context) }
    var snoozing by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<String?>(null) }
    Column {
        NtSection(header = "Izin dari HP") {
            NtRow(
                "Notifikasi", icon = Icons.Rounded.NotificationsNone, iconColor = if (access.notifications) c.secondaryLabel else c.orange,
                value = if (access.notifications) "Diizinkan" else "Dimatikan", chevron = true, onClick = context::openNotificationSettings
            )
            SectionDivider(Inset)
            NtRow(
                "Alarm tepat waktu", icon = Icons.Rounded.Alarm, iconColor = if (access.exactAlarms) c.secondaryLabel else c.orange,
                subtitle = if (access.exactAlarms) null else "Tanpa ini pengingat bisa meleset beberapa menit",
                value = if (access.exactAlarms) "Diizinkan" else "Izinkan", chevron = !access.exactAlarms, onClick = if (access.exactAlarms) null else context::openExactAlarmSettings
            )
        }
        NtSection(header = "Pengingat") {
            NtRow("Pengingat super andal", subtitle = "Dibunyikan seperti alarm jam, jadi tahan penghemat baterai. Ikon jam muncul di status bar", trailing = {
                NtSwitch(reliable, {
                    ReminderPrefs.setReliable(context, it)
                    reliable = it
                    scope.launch(Dispatchers.IO) { runCatching { ReminderScheduler.rescheduleAll(context, "ganti mode andal") } }
                })
            })
            SectionDivider()
            NtRow("Tombol tunda", subtitle = "Dua pilihan tunda di notifikasi", value = snoozes.joinToString(" dan ") { SnoozeChoices.label(it) }, chevron = true, onClick = { snoozing = true })
            SectionDivider()
            NtRow("Cek pengingat", subtitle = "Kalau ada yang tidak bunyi", chevron = true, onClick = { checking = true })
        }
        NtSection(header = "Suara", footer = "Tiap pengingat juga bisa punya suara sendiri di halamannya.") {
            NtRow("Pengingat", icon = Icons.Rounded.MusicNote, value = SoundStore.label(context, reminderSound), chevron = true, onClick = { target = "reminder_default" })
            if (Extras.study(context)) {
                SectionDivider(Inset)
                NtRow("Timer fokus", icon = Icons.Rounded.Timer, value = SoundStore.label(context, timerSound), chevron = true, onClick = { target = "timer" })
            }
        }
    }
    if (checking) ReminderCheckSheet(onDismiss = { checking = false })
    if (snoozing) SnoozeSheet(snoozes, onDismiss = { snoozing = false }) { ReminderPrefs.setSnoozes(context, it) }
    target?.let { t ->
        val timer = t == "timer"
        SoundPickerSheet(
            title = if (timer) "Suara timer" else "Suara pengingat", target = t, current = if (timer) timerSound else reminderSound,
            kindLabel = if (timer) "suara timer" else "suara pengingat", onDismiss = { target = null },
            onPick = { uri -> if (timer) GuardPrefs.setTimerSound(context, uri) else GuardPrefs.setReminderSound(context, uri); target = null }
        )
    }
}

/** Dua durasi untuk tombol tunda di notifikasi. */
@Composable
internal fun SnoozeSheet(current: List<Int>, onDismiss: () -> Unit, onChange: (List<Int>) -> Unit) {
    com.notara.app.ui.kit.NtSheet(onDismissRequest = onDismiss) {
        com.notara.app.ui.kit.SheetTitle("Tombol tunda", "Dua pilihan ini tampil di notifikasi pengingat dan alarm.")
        listOf("Tombol pertama", "Tombol kedua").forEachIndexed { slot, label ->
            com.notara.app.ui.kit.SectionHeader(label)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page), Arrangement.spacedBy(8.dp)) {
                SnoozeChoices.All.forEach { m -> com.notara.app.ui.kit.NtChip(SnoozeChoices.longLabel(m), selected = current.getOrNull(slot) == m, onClick = { onChange(SnoozeChoices.with(current, slot, m)) }) }
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
internal fun MoneyPage() {
    val context = LocalContext.current
    val ui by FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val hidden = remember(ui) { FinanceUiPrefs.hideAmounts(context) }
    NtSection(footer = "Catat otomatis dari notifikasi e-wallet, anggaran, dan transaksi rutin diatur dari halaman Keuangan.") {
        NtRow("Sembunyikan nominal", icon = Icons.Rounded.VisibilityOff, subtitle = "Saldo dan jumlah ditutup titik-titik di Keuangan dan Hari ini", trailing = { NtSwitch(hidden, { FinanceUiPrefs.setHideAmounts(context, it) }) })
    }
}

@Composable
internal fun ExtrasPage(onOpenSync: () -> Unit) {
    val context = LocalContext.current
    val a by Extras.changes(context).collectAsStateWithLifecycle()
    val b by FinanceUiPrefs.changes(context).collectAsStateWithLifecycle()
    val on = remember(a, b) { ExtrasState.read(context) }
    NtSection(footer = "Mematikan fitur hanya menyembunyikannya. Datanya tetap tersimpan dan ikut backup.") {
        NtRow("Belajar dan fokus", icon = Icons.Rounded.School, subtitle = "Timer fokus, jadwal, tugas, ujian, nilai, kartu hafalan, dan PDF", trailing = {
            NtSwitch(on.study, { if (!Extras.setStudy(context, it)) Toast.makeText(context, "Fokus sedang berjalan. Akhiri dulu, baru bisa dimatikan.", Toast.LENGTH_LONG).show() })
        })
        SectionDivider(Inset)
        NtRow("Sinkron ke laptop", icon = Icons.Rounded.Laptop, subtitle = "Lewat Wi-Fi yang sama, tanpa server", trailing = { NtSwitch(on.laptopSync, { Extras.setLaptopSync(context, it) }) })
        if (on.laptopSync) { SectionDivider(Inset); NtRow("Buka sinkron laptop", modifier = Modifier.padding(start = 40.dp), titleColor = Nt.colors.accent, chevron = true, onClick = onOpenSync) }
    }
    NtSection(
        footer = "Satu-satunya fitur yang memakai internet. Yang diambil hanya kurs (data ECB lewat frankfurter.dev) dan harga emas dan perak dunia (currency-api lewat jsDelivr), " +
            "sekitar tiap 6 jam. Tidak ada catatan atau transaksi yang dikirim. Harga emasnya harga dunia, bukan Antam."
    ) {
        NtRow("Kurs dan emas online", icon = Icons.Rounded.Public, trailing = { NtSwitch(on.onlineRates, { Extras.setOnlineRates(context, it) }) })
    }
}

/** Nilai saklar fitur tambahan saat ini. */
internal data class ExtrasState(val laptopSync: Boolean, val study: Boolean, val onlineRates: Boolean) {
    companion object {
        fun read(context: Context) = ExtrasState(Extras.laptopSync(context), Extras.study(context), Extras.onlineRates(context))
    }
}

@Composable
internal fun SecurityPage(vm: AppViewModel, onOpenVault: () -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val biometric by vm.biometricEnabled.collectAsStateWithLifecycle()
    val available = rememberBiometricAvailable()
    var flow by remember { mutableStateOf<PinFlow?>(null) }
    Column {
        NtSection(
            header = "Kunci aplikasi",
            footer = if (hasPin) "Terkunci lagi setelah 1 menit di latar. Isinya tidak muncul di tangkapan layar dan daftar aplikasi terbaru."
            else "Tanpa PIN, siapa pun yang memegang HP-mu bisa membuka Notara."
        ) {
            if (!hasPin) NtRow("Pasang PIN", icon = Icons.Rounded.Lock, iconColor = c.accent, chevron = true, onClick = { flow = PinFlow.SET })
            else {
                NtRow("Ganti PIN", icon = Icons.Rounded.Key, chevron = true, onClick = { flow = PinFlow.CHANGE })
                SectionDivider(Inset)
                NtRow(
                    "Sidik jari atau wajah", icon = Icons.Rounded.Fingerprint, subtitle = if (available) null else "Tidak tersedia di HP ini", enabled = available,
                    trailing = { NtSwitch(biometric, vm::setBiometric, enabled = available) }
                )
                SectionDivider(Inset)
                NtRow("Matikan PIN", icon = Icons.Rounded.LockOpen, iconColor = c.red, titleColor = c.red, onClick = { flow = PinFlow.REMOVE })
            }
        }
        NtSection(footer = "Bisa juga dibuka dengan menahan judul Catatan.") {
            NtRow("Catatan rahasia", icon = Icons.Rounded.Shield, subtitle = "Brankas dengan PIN sendiri", chevron = true, onClick = onOpenVault)
        }
    }
    flow?.let { f ->
        PinFlowSheet(f, vm) { message ->
            flow = null
            if (message != null) { haptics.success(); Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
        }
    }
}

@Composable
internal fun AboutPage(vm: AppViewModel) {
    val c = Nt.colors
    val context = LocalContext.current
    val encrypted by vm.encrypted.collectAsStateWithLifecycle()
    var crashVersion by remember { mutableIntStateOf(0) }
    val crash = remember(crashVersion) { vm.readLastCrash() }
    var sheet by remember { mutableStateOf<Reading?>(null) }
    Column {
        NtSection(footer = "Notara bekerja tanpa internet. Datamu tidak dikirim ke mana pun" + if (Extras.onlineRates(context)) ", kecuali permintaan kurs dan harga emas yang kamu nyalakan." else ".") {
            NtRow("Versi", value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            SectionDivider()
            NtRow(
                "Enkripsi database", value = when (encrypted) { null -> "Memeriksa…"; true -> "Aktif"; false -> "Tidak aktif" },
                subtitle = if (encrypted == false) "Isi database bisa dibaca kalau file aplikasinya disalin" else null,
                trailing = if (encrypted == true) ({ Icon(Icons.Rounded.VerifiedUser, null, tint = c.accent) }) else null
            )
        }
        NtSection {
            NtRow("Log diagnostik", icon = Icons.Rounded.BugReport, chevron = true, onClick = {
                sheet = Reading("Log diagnostik", vm.readDiagnosticLog()?.takeIf { it.isNotBlank() } ?: "Log masih kosong.") { vm.clearDiagnosticLog() }
            })
            if (crash != null) {
                SectionDivider(Inset)
                NtRow("Laporan crash terakhir", icon = Icons.Rounded.BugReport, iconColor = c.orange, chevron = true, onClick = { sheet = Reading("Laporan crash", crash) { vm.clearLastCrash(); crashVersion++ } })
            }
            SectionDivider(Inset)
            NtRow("Lisensi huruf", icon = Icons.Rounded.TextFields, chevron = true, onClick = {
                val text = runCatching { context.assets.open("licenses/fonts.txt").bufferedReader().use { it.readText() } }.getOrDefault("Berkas lisensi tidak bisa dibuka.")
                sheet = Reading("Lisensi huruf", text, null)
            })
        }
    }
    sheet?.let { r -> ReadingSheet(r) { sheet = null } }
}

private class Reading(val title: String, val text: String, val onClear: (() -> Unit)?)

@Composable
private fun ReadingSheet(r: Reading, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            SheetHeader(r.title, confirmText = "Salin", cancelText = "Tutup", onCancel = onDismiss) {
                clipboard.setText(AnnotatedString(r.text))
                Toast.makeText(context, "Disalin", Toast.LENGTH_SHORT).show()
            }
            NtSection {
                SelectionContainer {
                    Text(r.text, fontSize = Nt.size.caption, fontFamily = FontFamily.Monospace, color = Nt.colors.label, modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).verticalScroll(rememberScrollState()).padding(14.dp))
                }
            }
            if (r.onClear != null) NtSection { NtActionRow("Hapus", color = Nt.colors.red, centered = true) { r.onClear.invoke(); onDismiss() } }
        }
    }
}
