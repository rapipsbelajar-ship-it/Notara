package com.notara.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import com.notara.app.data.RepeatType
import com.notara.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Penerima alarm pengingat dan aksi snooze dari notifikasi.
 * Saat alarm berbunyi: tampilkan notifikasi, lalu untuk pengingat berulang
 * hitung & simpan waktu berikutnya dan jadwalkan lagi.
 * Pengingat sekali yang sudah bunyi otomatis dimatikan.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, -1L)
        if (reminderId < 0) return

        when (intent.action) {
            ReminderScheduler.ACTION_SNOOZE -> {
                val minutes = intent.getIntExtra(ReminderScheduler.EXTRA_SNOOZE_MINUTES, 5)
                Notifications.dismiss(context, reminderId)
                // v1.4: perbaikan bug v1.3 — pengingat sekali sudah dinonaktifkan
                // saat berbunyi, jadi alarm tundanya dulu diabaikan receiver.
                // Sekarang pengingat sekali diaktifkan lagi dengan waktu tunda.
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val dao = AppDatabase.get(context).reminderDao()
                        val reminder = dao.getById(reminderId)
                        if (reminder != null && reminder.repeatType == RepeatType.NONE) {
                            val updated = reminder.copy(
                                enabled = true,
                                triggerAt = System.currentTimeMillis() + minutes * 60_000L
                            )
                            dao.update(updated)
                            WidgetUpdater.updateAll(context)
                        }
                        ReminderScheduler.snooze(context, reminderId, minutes)
                    } catch (_: Exception) {
                        runCatching { ReminderScheduler.snooze(context, reminderId, minutes) }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            else -> {
                // goAsync agar proses tidak dimatikan sebelum kerja database selesai.
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val dao = AppDatabase.get(context).reminderDao()
                        val reminder = dao.getById(reminderId) ?: return@launch
                        if (!reminder.enabled) return@launch

                        val financeOwner = runCatching {
                            com.notara.app.data.NotaraRepository.get(context).financeOwnerOf(reminder.id)
                        }.getOrNull()
                        // v2.0: pengingat kebiasaan yang sudah dicentang hari ini tidak berbunyi.
                        val habitDone = runCatching {
                            com.notara.app.data.NotaraRepository.get(context).habitDoneToday(reminder.id)
                        }.getOrNull()
                        // v2.1: pengingat tugas membuka layar Belajar.
                        val isTask = runCatching {
                            com.notara.app.data.NotaraRepository.get(context).isTaskReminder(reminder.id)
                        }.getOrDefault(false)
                        if (habitDone != true) {
                            Notifications.showReminder(
                                context, reminder,
                                openTab = when {
                                    financeOwner != null -> com.notara.app.finance.FinanceNotifications.TAB_FINANCE
                                    habitDone == false -> com.notara.app.finance.FinanceNotifications.TAB_SELF
                                    isTask -> com.notara.app.MainActivity.SCREEN_STUDY
                                    else -> -1
                                }
                            )
                        }

                        // v1.4: peringatan acara kalender dihitung ulang dari
                        // acaranya, agar acara tanggal 31 tidak bergeser.
                        val event = runCatching {
                            AppDatabase.get(context).eventDao().getByReminderId(reminder.id)
                        }.getOrNull()
                        if (event != null && reminder.repeatType != RepeatType.NONE) {
                            val next = CalendarMath.nextAlertTime(
                                event, System.currentTimeMillis() + 60_000L
                            )
                            val updated = if (next != null) {
                                reminder.copy(triggerAt = next)
                            } else {
                                reminder.copy(enabled = false)
                            }
                            dao.update(updated)
                            ReminderScheduler.schedule(context, updated)
                        } else if (reminder.repeatType == RepeatType.NONE) {
                            // Sekali bunyi lalu selesai.
                            dao.update(reminder.copy(enabled = false))
                        } else {
                            // Simpan waktu bunyi berikutnya, lalu jadwalkan.
                            val next = ReminderScheduler.nextTriggerFrom(
                                reminder,
                                System.currentTimeMillis()
                            )
                            if (next != null) {
                                val updated = reminder.copy(triggerAt = next)
                                dao.update(updated)
                                ReminderScheduler.schedule(context, updated)
                            }
                        }
                        WidgetUpdater.updateAll(context)
                    } catch (_: Exception) {
                        // Kegagalan database/alarm di latar tidak boleh
                        // menjatuhkan proses aplikasi.
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}

/** Setelah reboot/update aplikasi, semua alarm hilang dari sistem: jadwalkan ulang. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ReminderScheduler.rescheduleAll(context)
                // v1.6: alarm transaksi rutin juga hilang saat reboot/update.
                runCatching { com.notara.app.finance.RecurringProcessor.process(context) }
                runCatching { com.notara.app.backup.AutoBackup.reschedule(context) }
                // v2.1: alarm timer fokus juga hilang saat reboot/update.
                runCatching { com.notara.app.guard.FocusController.restore(context) }
                WidgetUpdater.updateAll(context)
            } catch (_: Exception) {
                // Sama seperti di atas: abaikan kegagalan latar dengan aman.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
