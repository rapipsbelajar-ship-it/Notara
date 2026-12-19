package com.notara.app.finance

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.room.withTransaction
import com.notara.app.CrashReporter
import com.notara.app.data.AppDatabase
import com.notara.app.data.FinanceMath
import com.notara.app.data.Money
import com.notara.app.data.RecurringMath
import com.notara.app.data.RecurringTx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v1.6: pemroses transaksi rutin.
 * - Jatuh tempo yang lewat: dicatat otomatis (bila [RecurringTx.autoLog]) atau
 *   diberitahukan "jatuh tempo hari ini" (bila harus dicatat manual).
 * - Pengingat N hari sebelumnya jam 09.00.
 * Dijalankan oleh alarm ([RecurringReceiver]), saat aplikasi dibuka, setelah
 * reboot/update, dan oleh pekerja berkala 6 jam sebagai jaring pengaman.
 */
object RecurringProcessor {

    private val mutex = Mutex()

    suspend fun process(context: Context, now: Long = System.currentTimeMillis()) {
        mutex.withLock {
            runCatching { processLocked(context, now) }
                .onFailure { CrashReporter.logError(context, "Proses transaksi rutin gagal", it) }
        }
        RecurringScheduler.scheduleNext(context)
    }

    private suspend fun processLocked(context: Context, now: Long) {
        val db = AppDatabase.get(context)
        val dao = db.recurringDao()
        var loggedAny = false
        dao.getEnabled().forEach { item ->
            var current = item
            if (item.autoLog) {
                val dues = RecurringMath.dueOccurrences(item, now)
                if (dues.isNotEmpty()) {
                    val next = RecurringMath.nextAfter(item.anchorAt, item.repeatType, dues.last())
                    db.withTransaction {
                        dues.forEach { due -> db.financeDao().insert(item.toTransaction(due)) }
                        current = item.copy(
                            nextDueAt = next ?: item.nextDueAt,
                            enabled = next != null,
                            lastLoggedAt = now,
                            updatedAt = now
                        )
                        dao.update(current)
                    }
                    loggedAny = true
                    val times = if (dues.size > 1) " (${dues.size}x)" else ""
                    FinanceNotifications.recurring(
                        context, item.id,
                        "${item.name.ifBlank { "Transaksi rutin" }} dicatat$times",
                        "${item.txType.label} ${Money.format(item.amount)} sudah masuk catatan keuangan."
                    )
                }
            } else if (item.nextDueAt <= now && item.dueNotifiedFor != item.nextDueAt) {
                FinanceNotifications.recurring(
                    context, item.id,
                    "${item.name.ifBlank { "Tagihan" }} jatuh tempo",
                    "${Money.format(item.amount)} jatuh tempo ${dayLabel(item.nextDueAt, now)}. " +
                        "Buka Notara › Keuangan untuk mencatatnya."
                )
                current = item.copy(dueNotifiedFor = item.nextDueAt, remindedForDue = item.nextDueAt)
                dao.update(current)
            }

            // Pengingat sebelum jatuh tempo (bila belum lewat jatuh temponya).
            val remind = RecurringMath.remindAt(current.nextDueAt, current.remindDaysBefore)
            if (current.enabled && remind != null && remind <= now && current.nextDueAt > now &&
                current.remindedForDue != current.nextDueAt
            ) {
                val what = if (current.autoLog) "akan dicatat otomatis" else "jatuh tempo"
                FinanceNotifications.recurring(
                    context, current.id,
                    "${current.name.ifBlank { "Tagihan" }} ${dayLabel(current.nextDueAt, now)}",
                    "${current.txType.label} ${Money.format(current.amount)} $what ${dayLabel(current.nextDueAt, now)}."
                )
                dao.update(current.copy(remindedForDue = current.nextDueAt))
            }
        }
        if (loggedAny) {
            BudgetAlerts.check(context)
            com.notara.app.widget.WidgetUpdater.updateAll(context)
        }
    }

    /**
     * Catat satu jatuh tempo sekarang (tombol "Catat") dan maju ke jatuh tempo
     * berikutnya. [occurredAt] waktu transaksinya (bawaan: sekarang).
     */
    suspend fun logNow(context: Context, item: RecurringTx, occurredAt: Long = System.currentTimeMillis()) {
        mutex.withLock {
            val db = AppDatabase.get(context)
            val now = System.currentTimeMillis()
            // v1.9: pakai data terbaru dari database. Ketuk "Catat" dua kali cepat (atau
            // setelah dicatat otomatis) dulu bisa mencatat jatuh tempo yang sama dua kali.
            val fresh = if (item.id == 0L) item else db.recurringDao().getById(item.id) ?: return
            if (item.id != 0L && fresh.nextDueAt != item.nextDueAt) return
            val next = RecurringMath.nextAfter(fresh.anchorAt, fresh.repeatType, fresh.nextDueAt)
            db.withTransaction {
                db.financeDao().insert(fresh.toTransaction(occurredAt))
                db.recurringDao().update(
                    fresh.copy(nextDueAt = next ?: fresh.nextDueAt, enabled = next != null, lastLoggedAt = now, updatedAt = now)
                )
            }
        }
        BudgetAlerts.check(context)
        com.notara.app.widget.WidgetUpdater.updateAll(context)
        RecurringScheduler.scheduleNext(context)
    }

    /** Lewati jatuh tempo ini tanpa mencatat. */
    suspend fun skip(context: Context, item: RecurringTx) {
        mutex.withLock {
            val dao = AppDatabase.get(context).recurringDao()
            val fresh = dao.getById(item.id) ?: return
            if (fresh.nextDueAt != item.nextDueAt) return
            val next = RecurringMath.nextAfter(fresh.anchorAt, fresh.repeatType, fresh.nextDueAt)
            dao.update(
                fresh.copy(nextDueAt = next ?: fresh.nextDueAt, enabled = next != null, updatedAt = System.currentTimeMillis())
            )
        }
        RecurringScheduler.scheduleNext(context)
    }

    private fun dayLabel(due: Long, now: Long): String {
        val dayMs = 24L * 60 * 60 * 1000
        val d = com.notara.app.data.CalendarMath.startOfDay(due)
        val today = com.notara.app.data.CalendarMath.startOfDay(now)
        val diff = ((d - today) / dayMs).toInt()
        return when {
            diff == 0 -> "hari ini"
            diff == 1 -> "besok"
            diff == -1 -> "kemarin"
            diff in 2..13 -> "$diff hari lagi"
            else -> "pada " + SimpleDateFormat("d MMM yyyy", Locale("id", "ID")).format(Date(due))
        }
    }
}

/** Satu alarm untuk waktu pemrosesan transaksi rutin terdekat. */
object RecurringScheduler {

    private const val REQUEST_CODE = 0x7E51 // < 0x10000, tidak bentrok dengan id pengingat kecil
    const val ACTION = "com.notara.app.ACTION_RECURRING"

    suspend fun scheduleNext(context: Context) {
        runCatching {
            val now = System.currentTimeMillis()
            val next = AppDatabase.get(context).recurringDao().getEnabled()
                .mapNotNull { RecurringMath.nextWakeUp(it, now) }
                .minOrNull()
            val am = context.getSystemService(AlarmManager::class.java) ?: return
            val pi = pendingIntent(context)
            if (next == null) {
                am.cancel(pi)
                return
            }
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            try {
                if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
            } catch (_: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
            }
        }.onFailure { CrashReporter.logError(context, "Gagal menjadwalkan transaksi rutin", it) }
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, RecurringReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class RecurringReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                RecurringProcessor.process(context.applicationContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * v1.6: peringatan anggaran. Setelah transaksi berubah, cek anggaran bulan ini;
 * kirim notifikasi saat sebuah kategori pertama kali mencapai 80% dan 100%.
 * Tingkat yang sudah diberitahukan disimpan per bulan agar tidak berulang.
 */
object BudgetAlerts {

    private const val PREFS = "notara_budget_alerts"

    suspend fun check(context: Context) {
        runCatching {
            val db = AppDatabase.get(context)
            val budgets = db.budgetDao().getAll()
            if (budgets.isEmpty()) return
            val month = FinanceMath.monthStart(System.currentTimeMillis())
            val monthKey = SimpleDateFormat("yyyyMM", Locale.US).format(Date(month))
            val txs = db.financeDao().getAll()
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            // Buang catatan bulan-bulan lalu.
            prefs.all.keys.filter { !it.startsWith("$monthKey|") }.forEach { editor.remove(it) }
            FinanceMath.budgetStatus(txs, budgets, month).forEach { st ->
                val key = "$monthKey|${st.budget.category.trim().lowercase()}"
                val previous = prefs.getInt(key, 0)
                val level = st.level.ordinal
                if (level > previous) {
                    val pct = (st.fraction * 100).toInt()
                    val (title, text) = if (st.level == FinanceMath.BudgetLevel.OVER) {
                        "Anggaran ${st.budget.category} habis" to
                            "Terpakai ${Money.format(st.spent)} dari ${Money.format(st.limit)} ($pct%)" +
                            (if (st.remaining < 0) ", lewat ${Money.format(-st.remaining)}." else ".")
                    } else {
                        "Anggaran ${st.budget.category} hampir habis" to
                            "Sudah $pct%: ${Money.format(st.spent)} dari ${Money.format(st.limit)}. Sisa ${Money.format(st.remaining)}."
                    }
                    FinanceNotifications.budget(context, st.budget.id, title, text)
                }
                editor.putInt(key, level)
            }
            editor.apply()
        }.onFailure { CrashReporter.logError(context, "Cek anggaran gagal", it) }
    }
}
