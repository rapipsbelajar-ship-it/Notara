package com.notara.app

import android.app.Application
import android.os.Handler
import android.os.Looper
import com.notara.app.reminder.Notifications
import com.notara.app.reminder.RescheduleWorker

/** Titik awal aplikasi: siapkan channel notifikasi & pekerja berkala. */
class NotaraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Pasang penangkap crash paling awal agar kegagalan startup pun
        // tercatat dan bisa dilaporkan pengguna.
        runCatching { CrashReporter.install(this) }
        // Startup tidak boleh gagal hanya karena channel notifikasi atau
        // penjadwalan berkala bermasalah di perangkat tertentu.
        runCatching { Notifications.ensureChannel(this) }
        // WorkManager ditunda beberapa detik agar tidak membebani startup;
        // alarm tepat waktu tetap ditangani AlarmManager.
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { RescheduleWorker.enqueue(this) }
        }, 3_000)
    }
}
