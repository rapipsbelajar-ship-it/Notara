package com.notara.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.notara.app.MainActivity
import com.notara.app.R
import com.notara.app.data.AppDatabase
import com.notara.app.data.FinanceMath
import com.notara.app.data.Money
import com.notara.app.finance.FinanceNotifications
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * v1.9: widget keuangan di layar utama.
 * - QuickAddWidget: tombol catat Pengeluaran / Pemasukan / Scan struk.
 * - FinanceSummaryWidget: saldo semua dompet + pemasukan & pengeluaran bulan ini.
 * Tombol membuka Notara; bila kunci PIN aktif, lembar catat muncul setelah dibuka.
 */

private const val WIDGET_PREFS = "notara_widgets"
private const val KEY_HIDE_AMOUNTS = "hide_amounts"
internal const val ACTION_TOGGLE_AMOUNTS = "com.notara.app.widget.TOGGLE_AMOUNTS"

private fun quickAddIntent(context: Context, requestCode: Int, kind: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_QUICK_ADD, kind)
    }
    return PendingIntent.getActivity(
        context, requestCode, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

private fun openFinanceIntent(context: Context): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(FinanceNotifications.EXTRA_OPEN_TAB, FinanceNotifications.TAB_FINANCE)
    }
    return PendingIntent.getActivity(
        context, 9105, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** Widget catat cepat (4x1). */
class QuickAddWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = RemoteViews(context.packageName, lay(context, R.layout.widget_quick_add, R.layout.widget_quick_add_cahaya)).apply {
            setOnClickPendingIntent(R.id.quick_expense, quickAddIntent(context, 9101, "EXPENSE"))
            setOnClickPendingIntent(R.id.quick_income, quickAddIntent(context, 9102, "INCOME"))
            setOnClickPendingIntent(R.id.quick_scan, quickAddIntent(context, 9103, "SCAN"))
        }
        appWidgetIds.forEach { id -> runCatching { appWidgetManager.updateAppWidget(id, views) } }
    }
}

/** Widget ringkasan keuangan bulan ini (3x2). */
class FinanceSummaryWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TOGGLE_AMOUNTS) {
            val prefs = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
            prefs.edit().putBoolean(KEY_HIDE_AMOUNTS, !prefs.getBoolean(KEY_HIDE_AMOUNTS, false)).apply()
            WidgetUpdater.updateAll(context)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        runInBackground {
            val hide = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_HIDE_AMOUNTS, false)
            val now = System.currentTimeMillis()
            val month = FinanceMath.monthStart(now)
            val data = runCatching {
                val txs = kotlinx.coroutines.runBlocking { AppDatabase.get(context).financeDao().getConfirmed() }
                Triple(
                    FinanceMath.balance(txs),
                    FinanceMath.summary(txs, month, FinanceMath.addMonths(month, 1)),
                    true
                )
            }.getOrNull()
            fun amount(v: Long, sign: Boolean = false) = if (hide) "Rp•••" else Money.format(v, withSign = sign)
            val monthName = SimpleDateFormat("MMMM", Locale("id", "ID")).format(Date(now))
            appWidgetIds.forEach { id ->
                val views = RemoteViews(context.packageName, lay(context, R.layout.widget_finance, R.layout.widget_finance_cahaya)).apply {
                    setTextViewText(R.id.fin_title, "Keuangan · $monthName")
                    setTextViewText(R.id.fin_toggle, if (hide) "Tampilkan" else "Sembunyikan")
                    if (data == null) {
                        setTextViewText(R.id.fin_balance, "Buka Notara")
                        setTextViewText(R.id.fin_income, "–")
                        setTextViewText(R.id.fin_expense, "–")
                        setTextViewText(R.id.fin_extra, "Data belum bisa dibaca")
                    } else {
                        val (balance, summary) = data
                        setTextViewText(R.id.fin_balance, amount(balance))
                        setTextViewText(R.id.fin_income, amount(summary.income))
                        setTextViewText(R.id.fin_expense, amount(summary.expense))
                        setTextViewText(
                            R.id.fin_extra,
                            if (summary.income == 0L && summary.expense == 0L) "Belum ada transaksi bulan ini"
                            else "Selisih bulan ini " + amount(summary.net, sign = true)
                        )
                    }
                    setOnClickPendingIntent(R.id.fin_root, openFinanceIntent(context))
                    setOnClickPendingIntent(R.id.fin_add, quickAddIntent(context, 9104, "EXPENSE"))
                    setOnClickPendingIntent(
                        R.id.fin_toggle,
                        PendingIntent.getBroadcast(
                            context, 9106,
                            Intent(context, FinanceSummaryWidget::class.java).setAction(ACTION_TOGGLE_AMOUNTS),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
                runCatching { appWidgetManager.updateAppWidget(id, views) }
            }
        }
    }
}
