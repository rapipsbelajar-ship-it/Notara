package com.notara.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notara.app.CrashReporter
import com.notara.app.data.AppDatabase
import com.notara.app.data.Reminder
import com.notara.app.data.CalendarMath
import com.notara.app.data.ReminderRepeat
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
            ReminderScheduler.ACTION_DISMISS -> {
                // v2.4: matikan alarm yang berbunyi (tombol Matikan / waktu bunyi habis).
                Notifications.dismiss(context, reminderId)
            }

            ReminderScheduler.ACTION_DONE -> {
                // Notifikasinya langsung hilang; pencatatannya menyusul di latar.
                Notifications.dismiss(context, reminderId)
                val day = intent.getIntExtra(ReminderScheduler.EXTRA_DAY, 0)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        com.notara.app.data.NotaraRepository.get(context).finishFromNotification(reminderId, day)
                    } catch (e: Exception) {
                        CrashReporter.logError(context, "Selesai dari notifikasi gagal dicatat", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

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
                        ReminderScheduler.snooze(context, reminderId, minutes, reminder?.title.orEmpty(), reminder?.alarm == true)
                    } catch (e: Exception) {
                        CrashReporter.logError(context, "Tunda pengingat: database gagal dibuka", e)
                        runCatching { ReminderScheduler.snooze(context, reminderId, minutes) }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            else -> {
                val fallbackTitle = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty()
                val fallbackAlarm = intent.getBooleanExtra(ReminderScheduler.EXTRA_ALARM, false)
                val scheduledAt = intent.getLongExtra(ReminderScheduler.EXTRA_SCHEDULED_AT, 0L)
                // goAsync agar proses tidak dimatikan sebelum kerja database selesai.
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    var shown = false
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
                            // v2.4: notifikasi dulu, baru urusan jadwal berikutnya, supaya kegagalan
                            // di bawah tidak membuat pengingat diam.
                            // v3.0: kalimat kebiasaan dirangkai saat berbunyi, jadi pengingat yang dibuat
                            // versi lama ikut memakai kalimat baru.
                            val habit = if (habitDone == null) null else runCatching {
                                com.notara.app.data.NotaraRepository.get(context).habitNameOf(reminder.id)
                            }.getOrNull()
                            val said = habit?.let { com.notara.app.data.HabitPhrases.of(it) }
                            Notifications.showReminder(
                                context, if (said == null) reminder else reminder.copy(title = said.title, description = said.body),
                                canFinish = financeOwner == null,
                                openTab = when {
                                    financeOwner == "letter" -> com.notara.app.MainActivity.SCREEN_LETTERS
                                    financeOwner != null -> com.notara.app.finance.FinanceNotifications.TAB_FINANCE
                                    habitDone == false -> com.notara.app.finance.FinanceNotifications.TAB_SELF
                                    isTask -> com.notara.app.MainActivity.SCREEN_STUDY
                                    else -> -1
                                }
                            )
                            shown = true
                            ReminderPrefs.logFire(context, scheduledAt.takeIf { it > 0 } ?: reminder.triggerAt, reminder.title, if (reminder.alarm) "alarm" else "pengingat")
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
                            val updated = ReminderRepeat.advance(reminder, System.currentTimeMillis())
                            if (updated != null) {
                                dao.update(updated)
                                ReminderScheduler.schedule(context, updated)
                            }
                        }
                        WidgetUpdater.updateAll(context)
                    } catch (e: Exception) {
                        // v2.4: dulu kegagalan di sini ditelan diam-diam (pengingat tidak muncul
                        // sama sekali). Sekarang dicatat, dan bila notifikasi belum tampil,
                        // tampilkan dari judul cadangan yang ikut di alarm.
                        CrashReporter.logError(context, "Pengingat berbunyi tapi gagal diproses", e)
                        if (!shown) {
                            runCatching {
                                Notifications.showReminder(
                                    context,
                                    Reminder(id = reminderId, title = fallbackTitle.ifBlank { "Pengingat" }, triggerAt = scheduledAt, alarm = fallbackAlarm)
                                )
                                ReminderPrefs.logFire(context, scheduledAt, fallbackTitle, "gagal")
                            }
                        }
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
                runCatching { com.notara.app.data.NotaraRepository.get(context).refreshHabitTexts() }
                ReminderScheduler.rescheduleAll(context, intent.action?.substringAfterLast('.') ?: "boot")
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
