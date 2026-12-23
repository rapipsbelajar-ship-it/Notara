package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Reminder
import com.notara.app.reminder.ReminderPrefs
import com.notara.app.reminder.ReminderScheduler
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** v2.4: hasil pemeriksaan hal-hal yang bisa membuat pengingat tidak muncul. */
data class ReminderHealth(
    val notifications: Boolean,
    val channelOn: Boolean,
    val exact: Boolean,
    val batteryFree: Boolean,
    val fullScreen: Boolean,
    val backgroundRestricted: Boolean,
    val dnd: Boolean
) {
    val problems: Int
        get() = listOf(!notifications, !channelOn, !exact, !batteryFree, !fullScreen, backgroundRestricted).count { it }

    companion object {
        fun read(context: Context): ReminderHealth {
            val nm = context.getSystemService(NotificationManager::class.java)
            val notif = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
            val channel = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || runCatching {
                listOf("pengingat", com.notara.app.reminder.Notifications.ALARM_CHANNEL_ID).all { id ->
                    val ch = nm?.getNotificationChannel(id)
                    ch == null || ch.importance != NotificationManager.IMPORTANCE_NONE
                }
            }.getOrDefault(true)
            val battery = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || runCatching {
                context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true
            }.getOrDefault(false)
            val full = Build.VERSION.SDK_INT < 34 || runCatching { nm?.canUseFullScreenIntent() == true }.getOrDefault(true)
            val restricted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && runCatching {
                context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
            }.getOrDefault(false)
            val dnd = runCatching {
                (nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL) > NotificationManager.INTERRUPTION_FILTER_ALL
            }.getOrDefault(false)
            return ReminderHealth(notif, channel, ReminderScheduler.canExact(context), battery, full, restricted, dnd)
        }
    }
}

private fun open(context: Context, intent: Intent, fallback: Intent? = null) {
    val ok = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    if (!ok && fallback != null) runCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun appDetails(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

private fun notificationSettings(context: Context) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
} else appDetails(context)

/** Saran khusus merek HP yang terkenal suka mematikan aplikasi di latar. */
private fun brandTip(): String? {
    val brand = (Build.MANUFACTURER ?: "").lowercase()
    return when {
        brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") ->
            "HP Xiaomi/Redmi/POCO: buka Info aplikasi Notara › Mulai otomatis (nyalakan) dan Penghemat baterai › Tidak ada batasan."
        brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") ->
            "HP OPPO/realme: Info aplikasi Notara › Penggunaan baterai › izinkan aktivitas latar belakang dan Mulai otomatis."
        brand.contains("vivo") || brand.contains("iqoo") ->
            "HP vivo: i Manager/Baterai › Konsumsi daya latar tinggi › izinkan Notara, dan nyalakan Mulai otomatis."
        brand.contains("huawei") || brand.contains("honor") ->
            "HP Huawei/Honor: Baterai › Peluncuran aplikasi › Notara: kelola manual, nyalakan semua."
        brand.contains("samsung") ->
            "HP Samsung: Baterai › Batas penggunaan latar › pastikan Notara tidak ada di Aplikasi tidur / tidur nyenyak."
        brand.contains("infinix") || brand.contains("tecno") || brand.contains("itel") ->
            "HP Infinix/Tecno: Phone Master › Mulai otomatis › izinkan Notara, dan matikan pembersih latar untuk Notara."
        else -> null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderCheckSheet(onDismiss: () -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val health by produceState(ReminderHealth.read(context)) {
        while (true) {
            delay(1_500)
            value = ReminderHealth.read(context)
        }
    }
    val logVersion by ReminderPrefs.changes.collectAsState()
    val fires = remember(logVersion) { ReminderPrefs.fires(context) }
    val timeFmt = remember { SimpleDateFormat("d MMM HH.mm", Locale("id")) }

    fun test(alarm: Boolean) {
        scope.launch {
            runCatching {
                NotaraRepository.get(context).saveReminder(
                    Reminder(
                        title = if (alarm) "Tes alarm Notara" else "Tes pengingat Notara",
                        description = "Kalau ini muncul tepat waktu, pengingat di HP ini sudah beres. Boleh dihapus.",
                        triggerAt = System.currentTimeMillis() + 60_000L,
                        alarm = alarm
                    )
                )
            }.onSuccess {
                Toast.makeText(context, "Dipasang 1 menit lagi. Coba kunci layar dan tunggu.", Toast.LENGTH_LONG).show()
            }.onFailure {
                Toast.makeText(context, "Gagal memasang tes: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = "Cek pengingat", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                Text(
                    if (health.problems == 0) "Semua pengaturan di HP ini sudah mendukung pengingat."
                    else "${health.problems} hal bisa membuat pengingat telat atau tidak muncul. Ketuk untuk memperbaiki.",
                    fontSize = Nt.size.callout,
                    color = if (health.problems == 0) c.green else c.orange,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
                NtSection(header = "Izin & pengaturan HP") {
                    CheckRow("Izin notifikasi", health.notifications, Icons.Filled.Notifications,
                        if (health.notifications) "Nyala" else "Mati: pengingat tidak bisa tampil") {
                        open(context, notificationSettings(context))
                    }
                    SectionDivider(56.dp)
                    CheckRow("Kategori notifikasi", health.channelOn, Icons.Filled.Notifications,
                        if (health.channelOn) "Pengingat & Alarm nyala" else "Kategori Pengingat/Alarm dimatikan") {
                        open(context, notificationSettings(context))
                    }
                    SectionDivider(56.dp)
                    CheckRow("Alarm tepat waktu", health.exact, Icons.Filled.Alarm,
                        if (health.exact) "Diizinkan" else "Belum diizinkan: bisa telat beberapa menit") {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            open(context, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")), appDetails(context))
                        }
                    }
                    SectionDivider(56.dp)
                    CheckRow("Optimasi baterai", health.batteryFree, Icons.Filled.BatteryAlert,
                        if (health.batteryFree) "Notara tidak dibatasi" else "Dibatasi: pilih Notara › Jangan optimalkan") {
                        open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), appDetails(context))
                    }
                    if (health.backgroundRestricted) {
                        SectionDivider(56.dp)
                        CheckRow("Aktivitas latar", false, Icons.Filled.BatteryAlert, "Dibatasi: izinkan di Info aplikasi › Baterai") {
                            open(context, appDetails(context))
                        }
                    }
                    SectionDivider(56.dp)
                    CheckRow("Layar penuh untuk alarm", health.fullScreen, Icons.Filled.Fullscreen,
                        if (health.fullScreen) "Diizinkan" else "Belum: alarm hanya muncul di atas layar") {
                        if (Build.VERSION.SDK_INT >= 34) {
                            open(context, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")), appDetails(context))
                        }
                    }
                    if (health.dnd) {
                        SectionDivider(56.dp)
                        NtRow(
                            title = "Jangan Ganggu sedang nyala",
                            subtitle = "Pengingat biasa bisa senyap. Mode alarm tetap berbunyi bila alarm diizinkan di Jangan Ganggu.",
                            icon = Icons.Filled.DoNotDisturbOn,
                            iconColor = c.indigo
                        )
                    }
                }
                brandTip()?.let { tip ->
                    NtSection(header = "Khusus merek HP ini", footer = tip) {
                        NtRow(title = "Buka Info aplikasi Notara", icon = Icons.Filled.PhoneAndroid, iconColor = c.gray, chevron = true) {
                            open(context, appDetails(context))
                        }
                    }
                }
                NtSection(
                    header = "Coba sekarang",
                    footer = "Pengingat tes dipasang 1 menit lagi. Kunci layar lalu tunggu; kalau tidak muncul, cek lagi daftar di atas."
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp)) {
                        NtFilledButton("Tes pengingat", Modifier.weight(1f)) { test(false) }
                        Spacer(Modifier.width(10.dp))
                        NtFilledButton("Tes alarm", Modifier.weight(1f), color = c.orange) { test(true) }
                    }
                }
                NtSection(
                    header = "Riwayat bunyi",
                    footer = if (fires.isEmpty()) "Belum ada catatan. Setiap pengingat yang berbunyi (atau terlewat) dicatat di sini, hanya di HP ini."
                    else "Telat lebih dari 1 menit biasanya tanda HP membatasi Notara di latar."
                ) {
                    if (fires.isEmpty()) {
                        NtRow(title = "Kosong", titleColor = c.secondaryLabel)
                    }
                    fires.take(12).forEachIndexed { i, f ->
                        if (i > 0) SectionDivider()
                        val lateMin = if (f.scheduledAt > 0) ((f.at - f.scheduledAt) / 60_000L) else 0L
                        val status = when (f.kind) {
                            "terlewat" -> "Terlewat"
                            "gagal" -> "Muncul darurat"
                            else -> if (lateMin <= 1) "Tepat" else "Telat $lateMin mnt"
                        }
                        NtRow(
                            title = f.title.ifBlank { "Pengingat" },
                            subtitle = (if (f.kind == "alarm") "Alarm · " else "") +
                                "jadwal " + (if (f.scheduledAt > 0) timeFmt.format(Date(f.scheduledAt)) else "-"),
                            value = status
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun CheckRow(title: String, ok: Boolean, icon: ImageVector, subtitle: String, onFix: () -> Unit) {
    val c = Nt.colors
    NtRow(
        title = title,
        subtitle = subtitle,
        icon = if (ok) Icons.Filled.CheckCircle else icon,
        iconColor = if (ok) c.green else c.orange,
        chevron = !ok,
        onClick = if (ok) null else onFix,
        trailing = if (ok) null else ({ androidx.compose.material3.Icon(Icons.Filled.Warning, null, tint = c.orange) })
    )
}
