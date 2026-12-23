package com.notara.app.reminder

import android.app.Notification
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
import com.notara.app.CrashReporter
import com.notara.app.MainActivity
import com.notara.app.R
import com.notara.app.data.CalendarMath
import com.notara.app.data.Reminder
import com.notara.app.data.SnoozeChoices

/** Pembuatan notifikasi pengingat: bersuara, bergetar, ada tombol snooze. */
object Notifications {

    private const val CHANNEL_ID = "pengingat"
    /** v2.4: channel mode alarm (suara alarm, layar penuh). */
    const val ALARM_CHANNEL_ID = "alarm_pengingat"
    /** v2.4: pengingat yang terlewat (tanpa suara khusus). */
    private const val MISSED_CHANNEL_ID = "pengingat_terlewat"

    /** v2.4: berapa lama alarm berbunyi bila didiamkan. */
    const val ALARM_RING_MS = 10 * 60_000L

    private const val MISSED_NOTIFY_BASE = 600_000_000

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
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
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
            if (manager.getNotificationChannel(ALARM_CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(ALARM_CHANNEL_ID, "Alarm pengingat", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Pengingat mode alarm: nada dering berulang sampai dimatikan"
                        setSound(defaultAlarmUri(), alarmAttributes())
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 600, 400, 600, 400, 600)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    }
                )
            }
            if (manager.getNotificationChannel(MISSED_CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(MISSED_CHANNEL_ID, "Pengingat terlewat", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Pengingat yang tidak sempat berbunyi (HP mati, alarm dibuang sistem)"
                    }
                )
            }
        }
    }

    fun defaultAlarmUri(): android.net.Uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    fun alarmAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun openIntent(context: Context, reminderId: Long, openTab: Int): PendingIntent {
        // Ketuk notifikasi -> buka aplikasi.
        // v1.9: pengingat setoran tabungan / jatuh tempo utang membuka tab Keuangan.
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openTab >= 0) putExtra(com.notara.app.finance.FinanceNotifications.EXTRA_OPEN_TAB, openTab)
        }
        return PendingIntent.getActivity(
            context,
            reminderId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /**
     * Tampilkan notifikasi untuk pengingat yang berbunyi. [canFinish] = ada yang bisa ditandai
     * selesai langsung dari notifikasi (kebiasaan, tugas, pengingat biasa); tagihan dan tabungan
     * butuh nominal, jadi tetap dibuka lewat aplikasi.
     */
    fun showReminder(context: Context, reminder: Reminder, openTab: Int = -1, canFinish: Boolean = true) {
        ensureChannel(context)
        if (reminder.alarm) {
            showAlarm(context, reminder, canFinish)
            return
        }

        // v2.1: suara sendiri (per pengingat, atau suara pengingat bawaan Notara).
        val soundUri = reminder.soundUri ?: runCatching { com.notara.app.guard.GuardPrefs.reminderSound(context) }.getOrNull()
        val channel = runCatching {
            com.notara.app.sound.SoundStore.channelId(context, com.notara.app.sound.SoundStore.KIND_REMINDER, soundUri)
        }.getOrDefault(CHANNEL_ID)

        fun build(channelId: String, withCustomSound: Boolean): Notification {
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(reminder.title.ifBlank { "Pengingat" })
                .setContentText(reminder.description.ifBlank { "Sudah waktunya!" })
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText(reminder.description.ifBlank { "Sudah waktunya!" })
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                // Suara + getar untuk Android < 8.0 yang belum punya channel;
                // di Android 8.0+ pengaturan channel yang berlaku.
                .setDefaults(
                    if (soundUri == null || !withCustomSound) NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE
                    else NotificationCompat.DEFAULT_VIBRATE
                )
                .setAutoCancel(true)
                .setContentIntent(openIntent(context, reminder.id, openTab))
            if (withCustomSound && soundUri != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                runCatching { builder.setSound(android.net.Uri.parse(soundUri)) }
            }
            // v3.0: tiga tombol berlabel pendek; yang lebih panjang dulu terpotong di HP asli.
            if (canFinish) builder.addAction(0, "Selesai", donePendingIntent(context, reminder.id))
            ReminderPrefs.snoozes(context).forEach { minutes ->
                builder.addAction(0, SnoozeChoices.label(minutes), snoozePendingIntent(context, reminder.id, minutes))
            }
            return builder.build()
        }

        val ok = post(context, reminder.id.toInt(), build(channel, true))
        // v2.4: suara sendiri yang tidak bisa dibaca sistem (mis. file dihapus) bisa membuat
        // notifikasi ditolak. Jangan sampai pengingat hilang: ulangi dengan suara bawaan.
        if (!ok && channel != CHANNEL_ID) {
            post(context, reminder.id.toInt(), build(CHANNEL_ID, false))
        }
    }

    /**
     * v2.4: mode alarm. Notifikasi kategori alarm dengan layar penuh ([AlarmActivity]),
     * suara alarm yang diulang terus (FLAG_INSISTENT) sampai dimatikan/ditunda, atau
     * berhenti sendiri setelah [ALARM_RING_MS].
     */
    fun showAlarm(context: Context, reminder: Reminder, canFinish: Boolean = false) {
        ensureChannel(context)
        val custom = reminder.soundUri
        val channel = if (custom == null) ALARM_CHANNEL_ID else runCatching {
            com.notara.app.sound.SoundStore.channelId(context, com.notara.app.sound.SoundStore.KIND_ALARM, custom)
        }.getOrDefault(ALARM_CHANNEL_ID)

        fun build(channelId: String): Notification {
            val fullScreen = PendingIntent.getActivity(
                context,
                reminder.id.toInt(),
                AlarmActivity.intent(context, reminder.id, reminder.title, reminder.description, canFinish),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(reminder.title.ifBlank { "Alarm" })
                .setContentText(reminder.description.ifBlank { "Alarm Notara berbunyi" })
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setFullScreenIntent(fullScreen, true)
                .setContentIntent(fullScreen)
                .setOngoing(true)
                .setAutoCancel(false)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .setTimeoutAfter(ALARM_RING_MS)
                .setDeleteIntent(dismissPendingIntent(context, reminder.id))
                .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
            if (canFinish) builder.addAction(0, "Selesai", donePendingIntent(context, reminder.id))
            val snooze = ReminderPrefs.snoozes(context).first()
            builder.addAction(0, "Tunda " + SnoozeChoices.label(snooze), snoozePendingIntent(context, reminder.id, snooze))
            builder.addAction(0, "Matikan", dismissPendingIntent(context, reminder.id))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                @Suppress("DEPRECATION")
                builder.setSound(custom?.let { android.net.Uri.parse(it) } ?: defaultAlarmUri(), android.media.AudioManager.STREAM_ALARM)
            }
            return builder.build().apply { flags = flags or Notification.FLAG_INSISTENT }
        }

        val ok = post(context, reminder.id.toInt(), build(channel))
        if (!ok && channel != ALARM_CHANNEL_ID) post(context, reminder.id.toInt(), build(ALARM_CHANNEL_ID))
        AlarmActivity.markRinging(reminder.id)
    }

    /** v2.4: pengingat yang tidak sempat berbunyi tepat waktu. */
    fun showMissed(context: Context, reminder: Reminder) {
        ensureChannel(context)
        val time = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(reminder.triggerAt))
        val day = android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(reminder.triggerAt))
        val notification = NotificationCompat.Builder(context, MISSED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Terlewat: " + reminder.title.ifBlank { "Pengingat" })
            .setContentText("Harusnya berbunyi $day $time. Ketuk untuk cek pengaturan pengingat.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "Harusnya berbunyi $day $time, tapi HP tidak membangunkan Notara (mungkin HP mati atau dibatasi penghemat baterai). " +
                    "Buka Pengaturan › Cek pengingat untuk memperbaikinya."
            ))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openIntent(context, reminder.id, -1))
            .build()
        post(context, MISSED_NOTIFY_BASE + reminder.id.toInt(), notification)
        ReminderPrefs.logFire(context, reminder.triggerAt, reminder.title, "terlewat")
    }

    /** Kirim notifikasi; false bila ditolak (dicatat ke log diagnostik). */
    private fun post(context: Context, id: Int, notification: Notification): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            CrashReporter.log(context, "Notifikasi pengingat tidak tampil: izin notifikasi Notara mati")
        }
        return try {
            manager.notify(id, notification)
            true
        } catch (e: SecurityException) {
            CrashReporter.logError(context, "Notifikasi pengingat ditolak sistem", e)
            false
        } catch (e: Exception) {
            CrashReporter.logError(context, "Notifikasi pengingat gagal", e)
            false
        }
    }

    /** Tutup notifikasi pengingat tertentu (mis. setelah snooze dipilih). */
    fun dismiss(context: Context, reminderId: Long) {
        NotificationManagerCompat.from(context).cancel(reminderId.toInt())
        AlarmActivity.markStopped(reminderId)
    }

    fun snoozePendingIntent(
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
            // Request code unik per kombinasi pengingat + durasi snooze (98 dan 99 untuk Selesai dan Matikan).
            (reminderId * 100 + SnoozeChoices.All.indexOf(minutes).let { if (it < 0) 50 + minutes % 40 else it }).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** v3.0: tandai selesai tanpa membuka aplikasi. Harinya ikut dibawa (lihat EXTRA_DAY). */
    fun donePendingIntent(context: Context, reminderId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_DONE
            putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
            putExtra(ReminderScheduler.EXTRA_DAY, CalendarMath.dayKey(System.currentTimeMillis()))
        }
        return PendingIntent.getBroadcast(
            context,
            (reminderId * 100 + 98).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun dismissPendingIntent(context: Context, reminderId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_DISMISS
            putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            (reminderId * 100 + 99).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
