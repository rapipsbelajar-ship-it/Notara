package com.notara.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.notara.app.MainActivity
import com.notara.app.R
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.concurrent.thread

/** Satu baris agenda widget: jam + judul. */
private data class WidgetItem(val time: Long, val title: String, val allDay: Boolean)

/**
 * Agenda hari ini (00.00–23.59 waktu setempat): pengingat aktif + acara
 * kalender v1.4 (termasuk acara berulang). Pengingat milik acara tidak
 * ditampilkan dua kali.
 */
private fun todaysItems(context: Context): List<WidgetItem> {
    val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val end = (start.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59)
    }
    val database = AppDatabase.get(context)
    val events = runCatching { database.eventDao().getAllBlocking() }.getOrDefault(emptyList())
    val eventReminderIds = events.mapNotNull { it.reminderId }.toSet()
    val reminders = database.reminderDao()
        .getBetweenBlocking(start.timeInMillis, end.timeInMillis)
        .filter { it.id !in eventReminderIds }
        .map { WidgetItem(it.triggerAt, it.title, false) }
    val eventItems = events.flatMap { event ->
        CalendarMath.occurrences(
            event.startAt, event.durationMillis, event.repeatType,
            start.timeInMillis, end.timeInMillis + 1
        ).map { WidgetItem(it, event.title, event.allDay) }
    }
    return (reminders + eventItems).sortedWith(compareBy({ !it.allDay }, { it.time }))
}

/** PendingIntent untuk membuka aplikasi saat widget diketuk. */
private fun openAppIntent(context: Context): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context, 0, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** Widget 1x1: jumlah agenda (pengingat + acara) hari ini. */
class ReminderWidgetSmall : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        // Query database di thread latar agar tidak memblokir UI sistem.
        // v1.9: goAsync agar proses tidak dihentikan sebelum widget selesai diisi.
        runInBackground {
            val count = runCatching { todaysItems(context).size }.getOrDefault(0)
            appWidgetIds.forEach { id ->
                val views = RemoteViews(context.packageName, lay(context, R.layout.widget_small, R.layout.widget_small_cahaya)).apply {
                    setTextViewText(R.id.widget_count, count.toString())
                    setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
                }
                runCatching { appWidgetManager.updateAppWidget(id, views) }
            }
        }
    }
}

/** Widget 4x2: daftar agenda hari ini (maks. 4 baris). */
class ReminderWidgetLarge : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        runInBackground {
            val items = runCatching { todaysItems(context) }
                .getOrDefault(emptyList())
            val timeFormat = SimpleDateFormat("HH:mm", Locale("id", "ID"))
            val text = if (items.isEmpty()) {
                "Tidak ada agenda hari ini"
            } else {
                items.take(4).joinToString("\n") {
                    val time = if (it.allDay) "Hari ini" else timeFormat.format(it.time)
                    "$time  ${it.title.ifBlank { "(Tanpa judul)" }}"
                }
            }
            appWidgetIds.forEach { id ->
                val views = RemoteViews(context.packageName, lay(context, R.layout.widget_large, R.layout.widget_large_cahaya)).apply {
                    setTextViewText(R.id.widget_list, text)
                    setOnClickPendingIntent(R.id.widget_root, openAppIntent(context))
                }
                runCatching { appWidgetManager.updateAppWidget(id, views) }
            }
        }
    }
}

/**
 * v1.9: jalankan [block] di thread latar sambil menahan receiver tetap hidup
 * (goAsync), agar sistem tidak menghentikan proses sebelum widget terisi.
 */
internal fun AppWidgetProvider.runInBackground(block: () -> Unit) {
    val pending = runCatching { goAsync() }.getOrNull()
    thread {
        try {
            block()
        } catch (_: Throwable) {
        } finally {
            runCatching { pending?.finish() }
        }
    }
}

/** v3.3: widget mengikuti gaya yang dipilih di Tampilan. */
internal fun lay(context: Context, daun: Int, cahaya: Int): Int =
    if (runCatching { com.notara.app.data.Preferences(context).look }.getOrNull() == com.notara.app.data.Look.BOTANI) daun else cahaya

/** Minta sistem menyegarkan semua widget (dipanggil setelah data berubah). */
object WidgetUpdater {
    fun updateAll(context: Context) {
        runCatching {
        val manager = AppWidgetManager.getInstance(context)
        listOf(
            ReminderWidgetSmall::class.java, ReminderWidgetLarge::class.java,
            // v1.9
            QuickAddWidget::class.java, FinanceSummaryWidget::class.java,
            // v3.0
            NotesWidget::class.java
        )
            .forEach { widgetClass ->
                val ids = manager.getAppWidgetIds(ComponentName(context, widgetClass))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, widgetClass).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
