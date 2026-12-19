package com.notara.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.notara.app.MainActivity
import com.notara.app.R
import com.notara.app.data.Reminder

/** Pembuatan notifikasi pengingat: bersuara, bergetar, ada tombol snooze. */
object Notifications {

    private const val CHANNEL_ID = "pengingat"

    /**
     * Buat channel notifikasi (aman dipanggil berulang kali).
     * NotificationChannel baru ada di API 26; di API 24/25 (minSdk aplikasi)
     * fungsi ini harus jadi no-op, kalau tidak aplikasi force close saat
     * startup karena NoClassDefFoundError. Di Android lama suara/getar
     * diatur lewat builder notifikasi (lihat showReminder).
     */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pengingat",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifikasi pengingat Notara"
                setSound(
                    sound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /** Tampilkan notifikasi untuk pengingat yang berbunyi. */
    fun showReminder(context: Context, reminder: Reminder, openTab: Int = -1) {
        ensureChannel(context)

        // Ketuk notifikasi -> buka aplikasi.
        // v1.9: pengingat setoran tabungan / jatuh tempo utang membuka tab Keuangan.
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openTab >= 0) putExtra(com.notara.app.finance.FinanceNotifications.EXTRA_OPEN_TAB, openTab)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            reminder.id.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // v2.1: suara sendiri (per pengingat, atau suara pengingat bawaan Notara).
        val soundUri = reminder.soundUri ?: runCatching { com.notara.app.guard.GuardPrefs.reminderSound(context) }.getOrNull()
        val channel = runCatching {
            com.notara.app.sound.SoundStore.channelId(context, com.notara.app.sound.SoundStore.KIND_REMINDER, soundUri)
        }.getOrDefault(CHANNEL_ID)
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title.ifBlank { "Pengingat" })
            .setContentText(reminder.description.ifBlank { "Sudah waktunya!" })
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(reminder.description.ifBlank { "Sudah waktunya!" })
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // Suara + getar untuk Android < 8.0 yang belum punya channel;
            // di Android 8.0+ pengaturan channel yang berlaku.
            .setDefaults(
                if (soundUri == null) NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE
                else NotificationCompat.DEFAULT_VIBRATE
            )
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
        if (soundUri != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            runCatching { builder.setSound(android.net.Uri.parse(soundUri)) }
        }

        // Tombol snooze 5 / 10 / 30 menit.
        listOf(5, 10, 30).forEach { minutes ->
            builder.addAction(
                0,
                "Tunda $minutes mnt",
                snoozePendingIntent(context, reminder.id, minutes)
            )
        }

        try {
            NotificationManagerCompat.from(context)
                .notify(reminder.id.toInt(), builder.build())
        } catch (_: SecurityException) {
            // Izin notifikasi belum diberikan pengguna; abaikan dengan aman.
        }
    }

    /** Tutup notifikasi pengingat tertentu (mis. setelah snooze dipilih). */
    fun dismiss(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(reminderId.toInt())
    }

    private fun snoozePendingIntent(
        context: Context,
        reminderId: Long,
        minutes: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_SNOOZE
            putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderScheduler.EXTRA_SNOOZE_MINUTES, minutes)
        }
        return PendingIntent.getBroadcast(
            context,
            // Request code unik per kombinasi pengingat + durasi snooze.
            (reminderId * 100 + minutes).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
