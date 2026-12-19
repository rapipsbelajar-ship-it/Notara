package com.notara.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.notara.app.data.AppDatabase
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import java.util.Calendar

/**
 * Penjadwalan pengingat dengan AlarmManager.
 * - Memakai exact alarm bila izinnya ada (Android 12+ bisa menolak).
 * - Bila tidak diizinkan, fallback ke alarm biasa yang tetap membangunkan
 *   perangkat, hanya waktunya bisa meleset beberapa menit (kebijakan sistem).
 */
object ReminderScheduler {

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val ACTION_FIRE = "com.notara.app.ACTION_FIRE"
    const val ACTION_SNOOZE = "com.notara.app.ACTION_SNOOZE"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"

    /** Jadwalkan satu pengingat pada waktu [Reminder.triggerAt]. */
    fun schedule(context: Context, reminder: Reminder) {
        if (!reminder.enabled) {
            cancel(context, reminder.id)
            return
        }
        val triggerAt = nextTriggerFrom(reminder, System.currentTimeMillis())
        if (triggerAt == null) {
            // Pengingat sekali yang waktunya sudah lewat: tidak dijadwalkan lagi.
            cancel(context, reminder.id)
            return
        }
        setAlarm(context, reminder.id, triggerAt)
    }

    /** Jadwalkan alarm snooze: bunyi lagi [minutes] menit dari sekarang. */
    fun snooze(context: Context, reminderId: Long, minutes: Int) {
        setAlarm(context, reminderId, System.currentTimeMillis() + minutes * 60_000L)
    }

    /** Batalkan alarm pengingat tertentu. */
    fun cancel(context: Context, reminderId: Long) {
        runCatching {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
                ?: return
            alarmManager.cancel(pendingIntent(context, reminderId))
        }
    }

    /** Jadwal ulang semua pengingat aktif (dipakai setelah reboot/import/dll). */
    suspend fun rescheduleAll(context: Context) {
        val dao = AppDatabase.get(context).reminderDao()
        dao.getEnabled().forEach { schedule(context, it) }
    }

    /**
     * Hitung waktu bunyi berikutnya >= [fromMillis].
     * Untuk pengulangan, lompat maju per periode sampai ketemu waktu di masa depan.
     * Null bila pengingat sekali dan waktunya sudah terlewat.
     */
    fun nextTriggerFrom(reminder: Reminder, fromMillis: Long): Long? {
        if (reminder.triggerAt > fromMillis) return reminder.triggerAt
        if (reminder.repeatType == RepeatType.NONE) return null
        val calendar = Calendar.getInstance().apply { timeInMillis = reminder.triggerAt }
        // Batasi iterasi agar tidak berputar selamanya pada data rusak.
        repeat(10_000) {
            when (reminder.repeatType) {
                RepeatType.DAILY -> calendar.add(Calendar.DAY_OF_YEAR, 1)
                RepeatType.WEEKLY -> calendar.add(Calendar.WEEK_OF_YEAR, 1)
                RepeatType.MONTHLY -> calendar.add(Calendar.MONTH, 1)
                RepeatType.YEARLY -> calendar.add(Calendar.YEAR, 1)
                RepeatType.NONE -> return null
            }
            if (calendar.timeInMillis > fromMillis) return calendar.timeInMillis
        }
        return null
    }

    private fun setAlarm(context: Context, reminderId: Long, triggerAt: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = pendingIntent(context, reminderId)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // Izin exact alarm dicabut di antara pemeriksaan dan pemakaian
                // (atau ditolak OEM): turun ke alarm biasa, jangan crash.
            }
        }
        // Fallback aman: tetap bunyi, mungkin tidak persis di menitnya.
        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent
            )
        }
    }

    private fun pendingIntent(context: Context, reminderId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
