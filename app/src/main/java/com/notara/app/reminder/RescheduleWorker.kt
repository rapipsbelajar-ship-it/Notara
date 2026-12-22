package com.notara.app.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.notara.app.widget.WidgetUpdater
import java.util.concurrent.TimeUnit

/**
 * Pekerja latar WorkManager: secara berkala memastikan semua pengingat aktif
 * tetap terjadwal (jaring pengaman bila alarm pernah dibersihkan sistem)
 * dan menyegarkan widget. Alarm tepat waktu tetap ditangani AlarmManager.
 */
class RescheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ReminderScheduler.rescheduleAll(applicationContext, "berkala")
        // v1.6: jaring pengaman transaksi rutin (bila alarmnya pernah dibersihkan sistem).
        runCatching { com.notara.app.finance.RecurringProcessor.process(applicationContext) }
        // v2.8: Tempat sampah tetap dikosongkan walau Notara lama tidak dibuka.
        runCatching { com.notara.app.data.NotaraRepository.get(applicationContext).purgeExpiredTrash() }
        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "notara-reschedule"

        /** Daftarkan pengecekan berkala tiap 6 jam (aman dipanggil berulang). */
        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<RescheduleWorker>(6, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
