package com.notara.app.guard

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.notara.app.CrashReporter
import com.notara.app.MainActivity
import com.notara.app.R
import com.notara.app.data.NotaraRepository
import com.notara.app.finance.FinanceNotifications
import com.notara.app.sound.SoundStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * v2.1: timer fokus belajar. Waktu selesai disimpan di [GuardPrefs] (dibaca
 * layanan Aksesibilitas untuk menutup aplikasi pengganggu), alarm tepat waktu
 * membunyikan notifikasi saat selesai, dan notifikasi berjalan menampilkan sisa waktu.
 * Tidak memakai layanan latar: hitung mundurnya cukup dari jam HP.
 */
object FocusController {

    const val ACTION_END = "com.notara.app.FOCUS_END"
    const val ACTION_WALK_END = "com.notara.app.WALK_END"

    private const val CHANNEL_RUNNING = "fokus_berjalan"
    private const val NOTIF_RUNNING = 72_001
    private const val NOTIF_DONE = 72_002
    private const val NOTIF_WALK = 72_003
    private const val REQ_END = 72_011
    private const val REQ_WALK = 72_012
    private const val REQ_OPEN = 72_013

    /** Mulai fokus [minutes] menit. Mengembalikan waktu selesai. */
    suspend fun start(
        context: Context,
        minutes: Int,
        subjectId: Long?,
        subjectName: String?,
        apps: Set<String>,
        strict: Boolean
    ): Long {
        val app = context.applicationContext
        // Sesi lama yang belum ditutup (mis. HP mati) ditutup dulu.
        if (GuardPrefs.focusSessionId(app) != 0L) finish(app, "STOP", completed = false)
        val start = System.currentTimeMillis()
        val end = start + minutes * 60_000L
        val id = NotaraRepository.get(app).startFocusSession(subjectId, minutes, start)
        GuardPrefs.setFocus(app, start, end, minutes, id, subjectId, apps, strict)
        scheduleEnd(app, end)
        showRunning(app, end, subjectName)
        return end
    }

    /**
     * Akhiri fokus. [endedBy]: "TIME", "CALM" (meditasi), "PIN", atau "STOP". Riwayat sampai 3.1 bisa berisi "PUSHUP".
     * Aman dipanggil berulang (sesi yang sudah ditutup diabaikan).
     */
    suspend fun finish(context: Context, endedBy: String, completed: Boolean) {
        val app = context.applicationContext
        val sessionId = GuardPrefs.focusSessionId(app)
        val minutes = GuardPrefs.focusMinutes(app)
        val subjectId = GuardPrefs.focusSubjectId(app)
        GuardPrefs.clearFocus(app)
        cancelEnd(app)
        NotificationManagerCompat.from(app).cancel(NOTIF_RUNNING)
        if (sessionId != 0L) {
            runCatching {
                NotaraRepository.get(app).finishFocusSession(sessionId, System.currentTimeMillis(), completed, endedBy)
            }.onFailure { CrashReporter.logError(app, "Sesi fokus gagal ditutup", it) }
        }
        if (completed) showDone(app, minutes, subjectId)
    }

    /** Setelah HP menyala ulang / aplikasi diperbarui: pasang lagi alarm, atau tutup sesi yang lewat. */
    suspend fun restore(context: Context) {
        val app = context.applicationContext
        val end = GuardPrefs.focusEndAt(app)
        if (GuardPrefs.focusSessionId(app) == 0L && end == 0L) return
        if (end > System.currentTimeMillis()) {
            scheduleEnd(app, end)
            showRunning(app, end, null)
        } else {
            finish(app, "TIME", completed = true)
        }
        val walk = GuardPrefs.walkEndAt(app)
        if (walk > System.currentTimeMillis()) setAlarm(app, walk, walkIntent(app)) else if (walk != 0L) GuardPrefs.setWalkEndAt(app, 0)
    }

    /** Timer jalan kaki dari "lagi kepengen". */
    fun startWalk(context: Context, minutes: Int) {
        val app = context.applicationContext
        val end = System.currentTimeMillis() + minutes * 60_000L
        GuardPrefs.setWalkEndAt(app, end)
        setAlarm(app, end, walkIntent(app))
    }

    // ------------------------------------------------------------ Alarm

    private fun endIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQ_END,
        Intent(context, FocusReceiver::class.java).setAction(ACTION_END),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun walkIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQ_WALK,
        Intent(context, FocusReceiver::class.java).setAction(ACTION_WALK_END),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun scheduleEnd(context: Context, at: Long) = setAlarm(context, at, endIntent(context))

    private fun cancelEnd(context: Context) {
        runCatching { context.getSystemService(AlarmManager::class.java)?.cancel(endIntent(context)) }
    }

    private fun setAlarm(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                return
            } catch (_: SecurityException) {
            }
        }
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
    }

    // ------------------------------------------------------------ Notifikasi

    fun openStudyIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, REQ_OPEN,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(FinanceNotifications.EXTRA_OPEN_TAB, MainActivity.SCREEN_STUDY)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun ensureRunningChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_RUNNING) != null) return
        runCatching {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_RUNNING, "Timer fokus berjalan", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Sisa waktu fokus (tanpa suara)"
                    setSound(null, null)
                }
            )
        }
    }

    private fun showRunning(context: Context, end: Long, subjectName: String?) {
        ensureRunningChannel(context)
        val apps = GuardPrefs.focusApps(context).size
        val text = buildString {
            append("Selesai pukul ").append(java.text.SimpleDateFormat("HH.mm", java.util.Locale("id", "ID")).format(java.util.Date(end)))
            if (apps > 0) append(" · $apps aplikasi dikunci")
        }
        val n = NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (subjectName.isNullOrBlank()) "Lagi fokus belajar" else "Fokus: $subjectName")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(end)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openStudyIntent(context))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_RUNNING, n)
        } catch (_: SecurityException) {
        }
    }

    private suspend fun showDone(context: Context, minutes: Int, subjectId: Long?) {
        val subject = subjectId?.let { id ->
            runCatching { com.notara.app.data.AppDatabase.get(context).studyDao().getSubjects().firstOrNull { it.id == id }?.name }.getOrNull()
        }
        post(
            context, NOTIF_DONE,
            "Fokus selesai",
            "$minutes menit" + (subject?.let { " $it" } ?: "") + " beres. Istirahat 5 menit dulu, kamu pantas dapat itu."
        )
    }

    fun showWalkDone(context: Context) {
        post(context, NOTIF_WALK, "Sudah 10 menit", "Mantap, kamu berhasil mengalihkan diri. Gimana rasanya sekarang?")
    }

    private fun post(context: Context, id: Int, title: String, text: String) {
        val sound = GuardPrefs.timerSound(context)
        val channel = SoundStore.channelId(context, SoundStore.KIND_TIMER, sound)
        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openStudyIntent(context))
            .setDefaults(
                if (sound == null) NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE
                else NotificationCompat.DEFAULT_VIBRATE
            )
        if (sound != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) runCatching { builder.setSound(Uri.parse(sound)) }
        try {
            NotificationManagerCompat.from(context).notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }
}

/** v2.1: alarm timer fokus & timer jalan kaki selesai. */
class FocusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    FocusController.ACTION_END -> {
                        // Alarm bisa datang sedikit lebih awal/lambat; hanya tutup bila memang sudah waktunya.
                        val end = GuardPrefs.focusEndAt(context)
                        if (end != 0L && end <= System.currentTimeMillis() + 60_000L) {
                            FocusController.finish(context, "TIME", completed = true)
                        }
                    }
                    FocusController.ACTION_WALK_END -> {
                        if (GuardPrefs.walkEndAt(context) != 0L) {
                            GuardPrefs.setWalkEndAt(context, 0)
                            FocusController.showWalkDone(context)
                        }
                    }
                }
            } catch (e: Exception) {
                CrashReporter.logError(context, "Alarm fokus gagal", e)
            } finally {
                pending.finish()
            }
        }
    }
}
