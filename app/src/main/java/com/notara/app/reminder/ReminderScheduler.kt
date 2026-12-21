package com.notara.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.notara.app.CrashReporter
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.Reminder
import com.notara.app.data.RepeatType
import java.util.Calendar

/**
 * Penjadwalan pengingat dengan AlarmManager.
 * - v2.4: bawaannya memakai setAlarmClock (jenis alarm yang paling tahan penghemat
 *   baterai & mode Doze, sama seperti aplikasi jam). Bisa dimatikan di Pengaturan
 *   ("Pengingat super andal"); pengingat mode alarm selalu memakainya.
 * - Tanpa itu: exact alarm bila izinnya ada (Android 12+ bisa menolak).
 * - Bila tidak diizinkan, fallback ke alarm biasa yang tetap membangunkan
 *   perangkat, hanya waktunya bisa meleset beberapa menit (kebijakan sistem).
 */
object ReminderScheduler {

    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val ACTION_FIRE = "com.notara.app.ACTION_FIRE"
    const val ACTION_SNOOZE = "com.notara.app.ACTION_SNOOZE"
    /** v2.4: matikan alarm yang sedang berbunyi. */
    const val ACTION_DISMISS = "com.notara.app.ACTION_DISMISS"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    /** v2.4: cadangan bila database tidak bisa dibuka saat alarm berbunyi. */
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_ALARM = "extra_alarm"
    const val EXTRA_SCHEDULED_AT = "extra_scheduled_at"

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
        setAlarm(context, reminder.id, triggerAt, reminder.title, reminder.alarm)
    }

    /** Jadwalkan alarm snooze: bunyi lagi [minutes] menit dari sekarang. */
    fun snooze(context: Context, reminderId: Long, minutes: Int, title: String = "", alarm: Boolean = false) {
        setAlarm(context, reminderId, System.currentTimeMillis() + minutes * 60_000L, title, alarm)
    }

    /** Batalkan alarm pengingat tertentu. */
    fun cancel(context: Context, reminderId: Long) {
        runCatching {
            val alarmManager = context.getSystemService(AlarmManager::class.java)
                ?: return
            alarmManager.cancel(pendingIntent(context, reminderId, "", false, 0L))
        }
    }

    /**
     * Jadwal ulang semua pengingat aktif (dipakai setelah reboot/update/import, saat
     * aplikasi dibuka, dan tiap 6 jam).
     *
     * v2.4: pengingat yang waktunya sudah lewat tapi belum pernah berbunyi (mis. alarm
     * dibuang sistem/penghemat baterai, HP mati) dimunculkan sebagai "Terlewat" lalu
     * dimajukan ke jadwal berikutnya, jadi tidak hilang diam-diam.
     */
    suspend fun rescheduleAll(context: Context, reason: String = "") {
        val dao = AppDatabase.get(context).reminderDao()
        val now = System.currentTimeMillis()
        var count = 0
        var missed = 0
        for (reminder in dao.getEnabled()) {
            var current: Reminder? = reminder
            if (MissedMath.isMissed(reminder.triggerAt, now)) {
                missed++
                current = runCatching { handleMissed(context, reminder, now) }
                    .onFailure { CrashReporter.logError(context, "Pengingat terlewat gagal diproses", it) }
                    .getOrDefault(reminder)
            }
            if (current != null) {
                schedule(context, current)
                count++
            }
        }
        ReminderPrefs.markRescheduled(context, now)
        if (reason.isNotEmpty() || missed > 0) {
            CrashReporter.log(context, "Pengingat dijadwal ulang ($reason): $count aktif, $missed terlewat")
        }
    }

    /**
     * Pengingat yang terlewat: tampilkan sekali, lalu simpan jadwal berikutnya.
     * Mengembalikan pengingat terbaru, atau null bila tidak aktif lagi.
     */
    private suspend fun handleMissed(context: Context, reminder: Reminder, now: Long): Reminder? {
        val dao = AppDatabase.get(context).reminderDao()
        if (MissedMath.worthAnnouncing(reminder.triggerAt, now) &&
            ReminderPrefs.shouldAnnounceMissed(context, reminder.id, reminder.triggerAt)
        ) {
            // Pengingat kebiasaan yang sudah dicentang hari ini tidak perlu diumumkan.
            val habitDone = runCatching {
                com.notara.app.data.NotaraRepository.get(context).habitDoneToday(reminder.id)
            }.getOrNull()
            if (habitDone != true) Notifications.showMissed(context, reminder)
        }
        val event = runCatching { AppDatabase.get(context).eventDao().getByReminderId(reminder.id) }.getOrNull()
        val updated = when {
            event != null && reminder.repeatType != RepeatType.NONE -> {
                val next = com.notara.app.data.CalendarMath.nextAlertTime(event, now + 60_000L)
                if (next != null) reminder.copy(triggerAt = next) else reminder.copy(enabled = false)
            }
            reminder.repeatType == RepeatType.NONE -> reminder.copy(enabled = false)
            else -> nextTriggerFrom(reminder, now)?.let { reminder.copy(triggerAt = it) } ?: reminder.copy(enabled = false)
        }
        dao.update(updated)
        return updated.takeIf { it.enabled }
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

    /** True bila HP mengizinkan alarm tepat waktu. */
    fun canExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return runCatching { context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true }
            .getOrDefault(false)
    }

    private fun setAlarm(context: Context, reminderId: Long, triggerAt: Long, title: String, alarm: Boolean) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = pendingIntent(context, reminderId, title, alarm, triggerAt)
        val canExact = canExact(context)
        if (canExact && (alarm || ReminderPrefs.reliable(context))) {
            try {
                // Jenis alarm jam: tidak ditunda Doze/penghemat baterai. Ketuk ikon alarm
                // di layar kunci membuka Notara.
                val show = PendingIntent.getActivity(
                    context, 7_000,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, show), pendingIntent)
                return
            } catch (e: Exception) {
                CrashReporter.logError(context, "setAlarmClock ditolak, pakai alarm tepat biasa", e)
            }
        }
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

    private fun pendingIntent(context: Context, reminderId: Long, title: String, alarm: Boolean, at: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_TITLE, title.take(200))
            putExtra(EXTRA_ALARM, alarm)
            putExtra(EXTRA_SCHEDULED_AT, at)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** v2.4: aturan "terlewat" (murni, diuji unit test). */
object MissedMath {
    /** Lewat lebih dari 2 menit (alarm yang telat sebentar tidak dihitung). */
    const val GRACE_MS = 2 * 60_000L
    /** Lebih dari 18 jam yang lalu tidak lagi diumumkan, hanya dimajukan. */
    const val ANNOUNCE_WINDOW_MS = 18 * 60 * 60_000L

    fun isMissed(triggerAt: Long, now: Long): Boolean = triggerAt in 1 until now - GRACE_MS

    fun worthAnnouncing(triggerAt: Long, now: Long): Boolean = isMissed(triggerAt, now) && now - triggerAt <= ANNOUNCE_WINDOW_MS
}
