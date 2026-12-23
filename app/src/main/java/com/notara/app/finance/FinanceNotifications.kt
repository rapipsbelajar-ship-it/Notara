package com.notara.app.finance

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.notara.app.MainActivity
import com.notara.app.R

/**
 * v1.6: notifikasi kategori "Keuangan & backup" (terpisah dari pengingat
 * agar bisa diatur sendiri di pengaturan Android): peringatan anggaran,
 * transaksi rutin, dan backup otomatis yang gagal.
 */
object FinanceNotifications {

    private const val CHANNEL_ID = "keuangan"
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_FINANCE = 3
    /** v2.0: layar Pengaturan, beranda Hari ini, dan bagian Diri. */
    const val TAB_SETTINGS = 4
    const val TAB_TODAY = 5
    const val TAB_SELF = 6

    // Rentang id notifikasi (pengingat biasa memakai id pengingat).
    private const val BASE_RECURRING = 1_500_000
    private const val BASE_BUDGET = 1_600_000
    private const val ID_BACKUP = 1_700_001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Keuangan & backup", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Anggaran, transaksi rutin, dan backup otomatis Notara"
                }
            )
        }
    }

    private fun openIntent(context: Context, requestCode: Int, tab: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, tab)
        }
        return PendingIntent.getActivity(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun post(context: Context, id: Int, title: String, text: String, tab: Int) {
        ensureChannel(context)
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, id, tab))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
            // Izin notifikasi belum diberikan; abaikan.
        } catch (_: Exception) {
        }
    }

    fun recurring(context: Context, recurringId: Long, title: String, text: String) =
        post(context, BASE_RECURRING + (recurringId % 90_000).toInt(), title, text, TAB_FINANCE)

    fun budget(context: Context, budgetId: Long, title: String, text: String) =
        post(context, BASE_BUDGET + (budgetId % 90_000).toInt(), title, text, TAB_FINANCE)

    fun backupPartial(context: Context, message: String) =
        post(context, ID_BACKUP, "Backup otomatis tidak lengkap", message, 4)

    fun backupFailed(context: Context, message: String) =
        post(context, ID_BACKUP, "Backup otomatis gagal", message, 4)
}
