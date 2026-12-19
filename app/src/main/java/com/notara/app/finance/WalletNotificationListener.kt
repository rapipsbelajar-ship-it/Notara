package com.notara.app.finance

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.notara.app.CrashReporter
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Preferences
import com.notara.app.data.WalletNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * v1.5: pembaca notifikasi transaksi e-wallet (opsional).
 *
 * - Hanya bekerja bila pengguna (1) memberi izin "Akses notifikasi" di
 *   pengaturan Android dan (2) menyalakan "Catat otomatis" di tab Keuangan.
 * - Notifikasi dari aplikasi lain langsung diabaikan berdasarkan nama paket,
 *   sebelum isinya dibaca.
 * - Hasilnya disimpan lokal di database terenkripsi sebagai "perlu dicek".
 *   Notara tidak punya izin internet, jadi tidak ada yang dikirim ke mana pun.
 */
class WalletNotificationListener : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        runCatching { handle(sbn ?: return) }
            .onFailure { CrashReporter.logError(applicationContext, "Gagal membaca notifikasi e-wallet", it) }
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val source = WalletNotificationParser.sourceFor(sbn.packageName) ?: return
        val prefs = Preferences(this)
        if (!prefs.autoLogEnabled || source.id !in prefs.autoLogSources) return

        val notification = sbn.notification ?: return
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (notification.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val extras = notification.extras ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = bigText?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(" ")
            ?: ""
        if (title.isBlank() && text.isBlank()) return

        val parsed = WalletNotificationParser.parse(source.wallet, title, text) ?: return
        val postedAt = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val app = applicationContext
        scope.launch {
            runCatching { NotaraRepository.get(app).logAutoTransaction(parsed, title, text, postedAt) }
                .onFailure { CrashReporter.logError(app, "Gagal menyimpan transaksi otomatis", it) }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

/** Status & pintasan pengaturan "Akses notifikasi" untuk catat otomatis. */
object NotificationAccess {

    fun isGranted(context: Context): Boolean = runCatching {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }.getOrDefault(false)

    /** Intent ke halaman izin akses notifikasi (langsung ke Notara bila Android 11+). */
    fun settingsIntent(context: Context): Intent {
        val component = ComponentName(context, WalletNotificationListener::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    }

    fun fallbackIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    /**
     * Info aplikasi Notara. Di Android 13+ izin akses notifikasi untuk APK yang
     * diinstall manual bisa terkunci ("Setelan terbatas"); dibuka dari menu ⋮
     * di halaman ini ("Izinkan setelan terbatas").
     */
    fun appInfoIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
}
