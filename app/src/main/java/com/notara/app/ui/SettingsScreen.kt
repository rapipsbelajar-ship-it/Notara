package com.notara.app.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.notara.app.BuildConfig
import com.notara.app.data.ThemeMode
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSearchField
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.rowClick
import kotlinx.coroutines.delay

/** Halaman-halaman Pengaturan. [words] = kata lain yang mungkin diketik orang saat mencari. */
enum class SettingsPage(val title: String, val icon: ImageVector) {
    LOOK("Tampilan", Icons.Rounded.Palette),
    HOME("Hari ini dan menu bawah", Icons.Rounded.WbSunny),
    NOTES("Editor catatan", Icons.Rounded.Draw),
    ALERTS("Notifikasi dan suara", Icons.Rounded.NotificationsNone),
    MONEY("Keuangan", Icons.Rounded.Payments),
    JOURNAL("Jurnal", Icons.Rounded.AutoStories),
    EXTRAS("Fitur tambahan", Icons.Rounded.Extension),
    SECURITY("Kunci dan privasi", Icons.Rounded.Lock),
    BACKUP("Backup", Icons.Rounded.Backup),
    ABOUT("Tentang Notara", Icons.Rounded.Info)
}

private class Findable(val title: String, val page: SettingsPage, val words: String = "")

private val Index = listOf(
    Findable("Tombol tunda di notifikasi", SettingsPage.ALERTS, "snooze menit pengingat kebiasaan"),
    Findable("Gaya tampilan", SettingsPage.LOOK, "cahaya daun aurora desain baru lama kembali"),
    Findable("Warna cahaya", SettingsPage.LOOK, "ungu biru toska magenta jingga"),
    Findable("Cahaya bergerak", SettingsPage.LOOK, "animasi latar baterai panas"),
    Findable("Tema terang atau gelap", SettingsPage.LOOK, "dark mode malam sistem"),
    Findable("Warna aksen", SettingsPage.LOOK, "hijau biru hutan"),
    Findable("Efek kaca di menu bawah", SettingsPage.LOOK, "blur transparan"),
    Findable("Urutan halaman Hari ini", SettingsPage.HOME, "beranda sembunyikan bagian susun"),
    Findable("Tombol +", SettingsPage.HOME, "tambah transaksi cepat"),
    Findable("Menggambar dengan jari atau stylus", SettingsPage.NOTES, "pena spidol coretan palm"),
    Findable("Izin notifikasi", SettingsPage.ALERTS, "tidak bunyi pemberitahuan"),
    Findable("Alarm tepat waktu", SettingsPage.ALERTS, "telat meleset pengingat"),
    Findable("Pengingat super andal", SettingsPage.ALERTS, "baterai telat"),
    Findable("Cek pengingat", SettingsPage.ALERTS, "tidak bunyi"),
    Findable("Suara pengingat", SettingsPage.ALERTS, "nada dering lagu"),
    Findable("Suara timer fokus", SettingsPage.ALERTS, "nada belajar"),
    Findable("Sembunyikan nominal", SettingsPage.MONEY, "saldo rahasia uang"),
    Findable("Kunci seluruh jurnal", SettingsPage.JOURNAL, "curhatan diary pin privasi rahasia"),
    Findable("Sembunyikan jurnal di aplikasi terakhir", SettingsPage.JOURNAL, "recent apps pratinjau screenshot"),
    Findable("Jurnal di pencarian", SettingsPage.JOURNAL, "cari curhatan global"),
    Findable("Sertakan jurnal dalam backup", SettingsPage.JOURNAL, "curhatan cadangan google drive"),
    Findable("Kenangan", SettingsPage.JOURNAL, "setahun lalu memori curhatan"),
    Findable("Hapus semua jurnal", SettingsPage.JOURNAL, "curhatan permanen bersihkan"),
    Findable("Belajar dan fokus", SettingsPage.EXTRAS, "sekolah pelajaran timer tugas ujian nilai kartu hafalan pdf papan tulis"),
    Findable("Kurs dan emas online", SettingsPage.EXTRAS, "dolar internet"),
    Findable("Sinkron ke laptop", SettingsPage.EXTRAS, "komputer browser wifi"),
    Findable("PIN", SettingsPage.SECURITY, "kunci sandi password"),
    Findable("Sidik jari atau wajah", SettingsPage.SECURITY, "biometrik fingerprint"),
    Findable("Catatan rahasia", SettingsPage.SECURITY, "brankas tersembunyi"),
    Findable("Buat file backup", SettingsPage.BACKUP, "export ekspor cadangan simpan json"),
    Findable("Pulihkan dari file", SettingsPage.BACKUP, "import impor restore"),
    Findable("Backup ke Google Drive", SettingsPage.BACKUP, "akun google awan cloud hp baru"),
    Findable("Backup otomatis", SettingsPage.BACKUP, "jadwal folder cadangan"),
    Findable("Kata sandi backup", SettingsPage.BACKUP, "password"),
    Findable("Versi aplikasi", SettingsPage.ABOUT, "update"),
    Findable("Enkripsi database", SettingsPage.ABOUT, "keamanan"),
    Findable("Log diagnostik dan laporan crash", SettingsPage.ABOUT, "error bug"),
    Findable("Lisensi huruf", SettingsPage.ABOUT, "font")
)

/** Izin sistem yang memengaruhi pengingat. */
class AlertAccess(val notifications: Boolean, val exactAlarms: Boolean)

fun Context.openNotificationSettings() {
    val intent = if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
    runCatching { startActivity(intent) }
}

fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT >= 31) runCatching { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) }
}

/** Dibaca ulang tiap 2 detik selama layar di depan, karena izinnya diubah di luar Notara. */
@Composable
fun rememberAlertAccess(): AlertAccess {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val access by produceState(AlertAccess(true, true), owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val on = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
                val exact = Build.VERSION.SDK_INT < 31 || runCatching { context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true }.getOrDefault(true)
                if (value.notifications != on || value.exactAlarms != exact) value = AlertAccess(on, exact)
                delay(2_000)
            }
        }
    }
    return access
}

/** Pengaturan: daftar pendek yang bisa dicari, peringatan penting di atas, rinciannya di halaman sendiri. */
@Composable
fun SettingsScreen(
    vm: AppViewModel,
    backupVm: BackupViewModel,
    cloudVm: CloudViewModel,
    bottomPadding: Dp,
    onExport: (String) -> Unit,
    onImport: () -> Unit,
    onPickBackupFolder: () -> Unit,
    onBack: () -> Unit,
    onOpenVault: () -> Unit = {},
    onOpenSync: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    journal: JournalViewModel? = null, onUnlockJournal: () -> Unit = {},
    startPage: SettingsPage? = null,
    onOpenProfile: (() -> Unit)? = null, profile: com.notara.app.data.Profile = com.notara.app.data.Profile(), avatar: com.notara.app.data.Avatar = com.notara.app.data.Avatar.Plant(0)
) {
    var page by rememberSaveable(startPage) { mutableStateOf(startPage) }
    val access = rememberAlertAccess()
    BackHandler { if (page != null) page = null else onBack() }
    AnimatedContent(
        page,
        transitionSpec = {
            if (targetState != null) (slideInHorizontally(tween(260, easing = Nt.motion.ease)) { it } togetherWith slideOutHorizontally(tween(260, easing = Nt.motion.ease)) { -it / 8 })
                .apply { targetContentZIndex = 1f } using SizeTransform(clip = false)
            else (slideInHorizontally(tween(220, easing = Nt.motion.ease)) { -it / 8 } togetherWith (slideOutHorizontally(tween(220, easing = Nt.motion.ease)) { it } + fadeOut(tween(220))))
                .apply { targetContentZIndex = -1f } using SizeTransform(clip = false)
        },
        modifier = Modifier.fillMaxSize(), label = "settings"
    ) { current ->
        if (current == null) SettingsHub(vm, backupVm, cloudVm, bottomPadding, access, onBack, onOpenTrash, onOpenProfile, profile, avatar) { page = it }
        else LargeTitleScreen(
            title = current.title, bottomPadding = bottomPadding, modifier = Modifier.imePadding(),
            leading = { BackButton { page = null } }
        ) {
            item(key = "page") {
                when (current) {
                    SettingsPage.LOOK -> LookPage(vm)
                    SettingsPage.HOME -> HomePage()
                    SettingsPage.NOTES -> NotesPage(vm)
                    SettingsPage.ALERTS -> AlertsPage(access)
                    SettingsPage.MONEY -> MoneyPage()
                    SettingsPage.JOURNAL -> JournalPrivacyPage(vm, journal ?: androidx.lifecycle.viewmodel.compose.viewModel(), backupVm, onUnlockJournal)
                    SettingsPage.EXTRAS -> ExtrasPage(onOpenSync)
                    SettingsPage.SECURITY -> SecurityPage(vm, onOpenVault)
                    SettingsPage.BACKUP -> BackupPage(backupVm, cloudVm, onPickBackupFolder, onExport, onImport)
                    SettingsPage.ABOUT -> AboutPage(vm)
                }
            }
        }
    }
}

@Composable
private fun SettingsHub(vm: AppViewModel, backupVm: BackupViewModel, cloudVm: CloudViewModel, bottomPadding: Dp, access: AlertAccess, onBack: () -> Unit, onOpenTrash: () -> Unit,
    onOpenProfile: (() -> Unit)?, profile: com.notara.app.data.Profile, avatar: com.notara.app.data.Avatar, onOpen: (SettingsPage) -> Unit
) {
    val c = Nt.colors
    val context = LocalContext.current
    val theme by vm.themeMode.collectAsStateWithLifecycle()
    val accent by vm.accentIndex.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val encrypted by vm.encrypted.collectAsStateWithLifecycle()
    val draw by vm.drawInput.collectAsStateWithLifecycle()
    val local by backupVm.state.collectAsStateWithLifecycle()
    val drive by cloudVm.state.collectAsStateWithLifecycle()
    val backup = drive.over(local)
    val backupLoaded by backupVm.loaded.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.refreshEncryptionStatus(); backupVm.refresh() }
    val look by vm.look.collectAsStateWithLifecycle()
    val glow by vm.glowIndex.collectAsStateWithLifecycle()
    val themeName = when (theme) { ThemeMode.SYSTEM -> "Ikut sistem"; ThemeMode.LIGHT -> "Terang"; ThemeMode.DARK -> "Gelap" }

    val backupLine = if (backupLoaded) backupSummary(backup).first else null

    LargeTitleScreen(title = "Pengaturan", bottomPadding = bottomPadding, modifier = Modifier.imePadding(), leading = { BackButton(onClick = onBack) }) {
        item(key = "search") { NtSearchField(query, { query = it }, Modifier.padding(top = 4.dp), placeholder = "Cari pengaturan") }
        val q = query.trim().lowercase()
        if (q.isNotEmpty()) {
            val hits = Index.filter { f -> q.split(' ').all { it in (f.title + " " + f.words + " " + f.page.title).lowercase() } }
            item(key = "hits") {
                if (hits.isEmpty()) EmptyState("Tidak ketemu", "Coba kata lain, misalnya suara, kunci, atau backup.")
                else NtSection {
                    hits.forEachIndexed { i, f ->
                        if (i > 0) SectionDivider(56.dp)
                        NtRow(f.title, subtitle = f.page.title, icon = f.page.icon, chevron = true, onClick = { onOpen(f.page) })
                    }
                }
            }
            return@LargeTitleScreen
        }

        if (onOpenProfile != null) item(key = "profile") {
            NtSection(Modifier.padding(top = 6.dp)) {
                Row(Modifier.fillMaxWidth().rowClick(onClick = onOpenProfile).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AvatarView(avatar, 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(profile.name.trim().ifEmpty { "Profil kamu" }, style = Nt.text.own, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Profil, saran pintar, dan ringkasan pekan", fontSize = Nt.size.footnote, color = c.secondaryLabel)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.tertiaryLabel, modifier = Modifier.size(20.dp))
                }
            }
        }

        val warnings = buildList<Triple<String, String, () -> Unit>> {
            if (!access.notifications) add(Triple("Notifikasi dimatikan", "Pengingat tidak akan muncul", context::openNotificationSettings))
            if (!access.exactAlarms) add(Triple("Alarm tepat waktu belum diizinkan", "Pengingat bisa meleset beberapa menit", context::openExactAlarmSettings))
            if (encrypted == false) add(Triple("Database tidak terenkripsi", "Lihat rinciannya di Tentang Notara", { onOpen(SettingsPage.ABOUT) }))
            if (backupLoaded) when {
                backup.lastAt <= 0L -> add(Triple("Belum ada backup", "Kalau HP hilang, isinya ikut hilang", { onOpen(SettingsPage.BACKUP) }))
                !backup.lastOk -> add(Triple("Backup terakhir gagal", backup.lastMessage ?: "Cek folder dan kata sandinya", { onOpen(SettingsPage.BACKUP) }))
                backup.lastMissing != null -> add(Triple("Backup terakhir tidak lengkap", "${backup.lastMissing} tidak ikut", { onOpen(SettingsPage.BACKUP) }))
            }
        }
        if (warnings.isNotEmpty()) item(key = "warnings") {
            NtSection(header = "Perlu perhatian") {
                warnings.forEachIndexed { i, (title, sub, action) ->
                    if (i > 0) SectionDivider(56.dp)
                    NtRow(title, subtitle = sub, icon = Icons.Rounded.ErrorOutline, iconColor = c.orange, chevron = true, onClick = action)
                }
            }
        }

        fun group(key: String, vararg rows: Pair<SettingsPage, String?>, extra: (@Composable () -> Unit)? = null) = item(key = key) {
            NtSection {
                rows.forEachIndexed { i, (p, value) ->
                    if (i > 0) SectionDivider(56.dp)
                    NtRow(p.title, icon = p.icon, value = value, chevron = true, onClick = { onOpen(p) })
                }
                extra?.let { SectionDivider(56.dp); it() }
            }
        }
        group("use", SettingsPage.LOOK to if (look == com.notara.app.data.Look.AURORA) "${look.label}, ${Glows.getOrElse(glow) { Glows[0] }.name.lowercase()}" else "$themeName, ${AccentChoices.getOrNull(accent)?.name.orEmpty()}", SettingsPage.HOME to null, SettingsPage.NOTES to draw.label)
        group("features", SettingsPage.JOURNAL to null, SettingsPage.ALERTS to null, SettingsPage.MONEY to null, SettingsPage.EXTRAS to null)
        group("safe", SettingsPage.SECURITY to (if (hasPin) "PIN aktif" else "Tanpa PIN"), SettingsPage.BACKUP to backupLine) {
            NtRow("Tempat sampah", icon = Icons.Rounded.DeleteOutline, value = "30 hari", chevron = true, onClick = onOpenTrash)
        }
        group("about", SettingsPage.ABOUT to BuildConfig.VERSION_NAME)
    }
}
