package com.notara.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.notara.app.MainActivity
import com.notara.app.R
import com.notara.app.data.AppDatabase

/** v3.0: widget catatan. Hanya judul, dan catatan terkunci tidak ikut. Bila PIN aktif, catatannya terbuka setelah kunci dibuka. */
class NotesWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) = runInBackground {
        val top = runCatching {
            kotlinx.coroutines.runBlocking {
                val db = AppDatabase.get(context)
                val metas = db.metaDao().getAll().associateBy { it.noteId }
                db.noteDao().getAll().filter { it.deletedAt == 0L && metas[it.id]?.locked != true }
                    .sortedWith(compareByDescending<com.notara.app.data.Note> { it.pinned }.thenByDescending { metas[it.id]?.favorite == true }.thenByDescending { it.updatedAt })
                    .take(ROWS.size).map { it.id to it.title.ifBlank { com.notara.app.data.GlobalSearch.plain(it.content.take(200)).take(60).ifBlank { "Tanpa judul" } } }
            }
        }.getOrDefault(emptyList())
        val views = RemoteViews(context.packageName, lay(context, R.layout.widget_notes, R.layout.widget_notes_cahaya)).apply {
            setOnClickPendingIntent(R.id.notes_new, open(context, 9300, 0L))
            setViewVisibility(R.id.notes_empty, if (top.isEmpty()) View.VISIBLE else View.GONE)
            ROWS.forEachIndexed { i, row ->
                val note = top.getOrNull(i)
                setTextViewText(row, note?.second.orEmpty())
                setViewVisibility(row, if (note == null) View.GONE else View.VISIBLE)
                if (note != null) setOnClickPendingIntent(row, open(context, 9301 + i, note.first))
            }
        }
        appWidgetIds.forEach { id -> runCatching { appWidgetManager.updateAppWidget(id, views) } }
    }

    companion object {
        private val ROWS = listOf(R.id.note_1, R.id.note_2, R.id.note_3, R.id.note_4)

        private fun open(context: Context, code: Int, noteId: Long): PendingIntent = PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_OPEN_NOTE, if (noteId == 0L) -1L else noteId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        /** Dipanggil setelah catatan disimpan; tidak melakukan apa-apa bila widgetnya tidak dipasang. */
        fun refresh(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, NotesWidget::class.java))
                if (ids.isNotEmpty()) context.sendBroadcast(Intent(context, NotesWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            }
        }
    }
}
