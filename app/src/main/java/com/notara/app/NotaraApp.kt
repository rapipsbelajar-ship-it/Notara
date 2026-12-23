package com.notara.app

import android.app.Application
import android.os.Handler
import android.os.Looper
import com.notara.app.reminder.Notifications
import com.notara.app.reminder.RescheduleWorker
import com.notara.app.backup.AutoBackup
import com.notara.app.finance.FinanceNotifications
import com.notara.app.media.AttachmentStore

/** Titik awal aplikasi: siapkan channel notifikasi & pekerja berkala. */
class NotaraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // v1.9: proses ":crash" hanya menampilkan layar error; tidak perlu persiapan lain.
        if (isCrashProcess()) return
        // Pasang penangkap crash paling awal agar kegagalan startup pun
        // tercatat dan bisa dilaporkan pengguna.
        runCatching { CrashReporter.install(this) }
        com.notara.app.ui.NoteFonts.init(this)
        // Startup tidak boleh gagal hanya karena channel notifikasi atau
        // penjadwalan berkala bermasalah di perangkat tertentu.
        runCatching { Notifications.ensureChannel(this) }
        runCatching { FinanceNotifications.ensureChannel(this) }
        // WorkManager ditunda beberapa detik agar tidak membebani startup;
        // alarm tepat waktu tetap ditangani AlarmManager.
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching { RescheduleWorker.enqueue(this) }
            // v2.2: Mode online (kurs) hanya dijadwalkan bila dinyalakan pengguna.
            runCatching { com.notara.app.finance.OnlineRates.schedule(this) }
            // v1.6: jadwal backup otomatis & bersihkan file foto sementara.
            // v1.9: di thread latar (membaca kunci Keystore bisa lambat di HP murah).
            Thread {
                // v2.4: pasang ulang alarm pengingat setiap aplikasi dibuka (alarm bisa dibuang
                // penghemat baterai HP) dan umumkan pengingat yang terlewat.
                runCatching {
                    kotlinx.coroutines.runBlocking {
                        com.notara.app.data.NotaraRepository.get(this@NotaraApp).refreshHabitTexts()
                        com.notara.app.reminder.ReminderScheduler.rescheduleAll(this@NotaraApp, "aplikasi dibuka")
                    }
                }.onFailure { CrashReporter.logError(this, "Jadwal ulang pengingat saat start gagal", it) }
                runCatching { AutoBackup.reschedule(this) }
                runCatching { AttachmentStore.cleanupTemp(this) }
                // v3.2: pengaturan push up dari versi lama.
                runCatching { com.notara.app.guard.GuardPrefs.leavePushup(this); com.notara.app.features.Extras.leavePushup(this) }
                // v3.0: kebiasaan yang dicentang mulai hari ini ikut menyiram tanaman; yang lama tidak dihitung ulang.
                runCatching {
                    kotlinx.coroutines.runBlocking {
                        val book = com.notara.app.data.NotaraRepository.get(this@NotaraApp).book
                        if (book.value(com.notara.app.data.PersonalKeys.PLANT_HABITS) == null) {
                            book.put(com.notara.app.data.PersonalKeys.PLANT_HABITS, com.notara.app.data.CalendarMath.startOfDay(System.currentTimeMillis()).toString())
                        }
                    }
                }.onFailure { CrashReporter.logError(this, "Awal siraman kebiasaan gagal dicatat", it) }
                runCatching { com.notara.app.media.PdfStore.cleanupTemp(this) }
                // v2.9: pemulihan backup yang terputus karena aplikasi mati.
                runCatching { kotlinx.coroutines.runBlocking { com.notara.app.backup.RestoreEngine.recover(this@NotaraApp) } }
                    .onFailure { CrashReporter.logError(this, "Pemulihan terputus gagal dibereskan", it) }
                // v2.8: isi Tempat sampah yang lewat 30 hari & stiker yang tidak terpakai.
                runCatching {
                    kotlinx.coroutines.runBlocking {
                        val repo = com.notara.app.data.NotaraRepository.get(this@NotaraApp)
                        repo.purgeExpiredTrash()
                        repo.cleanupStickers()
                    }
                }.onFailure { CrashReporter.logError(this, "Bersih-bersih Tempat sampah gagal", it) }
            }.start()
        }, 3_000)
    }

    /** v3.0: HP kehabisan memori atau Notara di latar: lepaskan gambar yang disimpan, supaya aplikasinya tidak ditutup sistem. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == TRIM_MEMORY_RUNNING_MODERATE || level == TRIM_MEMORY_UI_HIDDEN) return
        runCatching { AttachmentStore.forget(); com.notara.app.media.StickerStore.forget(); com.notara.app.media.DeviceGallery.forget() }
    }

    private fun isCrashProcess(): Boolean = runCatching {
        val name = if (android.os.Build.VERSION.SDK_INT >= 28) Application.getProcessName()
        else java.io.File("/proc/self/cmdline").readText().trim { it <= ' ' || it == '\u0000' }
        name.endsWith(":crash")
    }.getOrDefault(false)
}
