package com.notara.app.reminder

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.4: pengaturan & catatan diagnosa pengingat (SharedPreferences, tidak ikut backup).
 * - "Pengingat super andal" (bawaan nyala): semua pengingat memakai setAlarmClock.
 * - Riwayat bunyi 20 terakhir (waktu jadwal vs waktu bunyi) untuk layar "Cek pengingat",
 *   supaya kelihatan apakah pengingat telat/terlewat di HP ini.
 */
object ReminderPrefs {

    private const val PREFS = "notara_reminder"
    private const val KEY_RELIABLE = "reliable"
    private const val KEY_LOG = "fire_log"
    private const val KEY_MISSED = "missed_announced"
    private const val KEY_RESCHEDULED = "rescheduled_at"
    private const val KEY_SNOOZES = "snooze_minutes"
    private const val MAX_LOG = 20

    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> get() = _changes

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun reliable(context: Context): Boolean = prefs(context).getBoolean(KEY_RELIABLE, true)

    fun setReliable(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_RELIABLE, on).apply()
        _changes.value++
    }

    /** v3.0: dua durasi tunda di tombol notifikasi (menit). */
    fun snoozes(context: Context): List<Int> = com.notara.app.data.SnoozeChoices.parse(prefs(context).getString(KEY_SNOOZES, null))

    fun setSnoozes(context: Context, minutes: List<Int>) {
        prefs(context).edit().putString(KEY_SNOOZES, minutes.joinToString(",")).apply()
        _changes.value++
    }

    data class Fire(val at: Long, val scheduledAt: Long, val title: String, val kind: String)

    /** Catat satu bunyi. [kind]: "pengingat", "alarm", "terlewat", "gagal", "tes". */
    @Synchronized
    fun logFire(context: Context, scheduledAt: Long, title: String, kind: String) {
        val p = prefs(context)
        val arr = runCatching { JSONArray(p.getString(KEY_LOG, "[]")) }.getOrDefault(JSONArray())
        val list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.toMutableList()
        list.add(0, JSONObject().put("at", System.currentTimeMillis()).put("s", scheduledAt).put("t", title.take(60)).put("k", kind))
        val out = JSONArray()
        list.take(MAX_LOG).forEach { out.put(it) }
        p.edit().putString(KEY_LOG, out.toString()).apply()
        _changes.value++
    }

    fun fires(context: Context): List<Fire> {
        val arr = runCatching { JSONArray(prefs(context).getString(KEY_LOG, "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map {
            Fire(it.optLong("at"), it.optLong("s"), it.optString("t"), it.optString("k"))
        }
    }

    fun clearLog(context: Context) {
        prefs(context).edit().remove(KEY_LOG).apply()
        _changes.value++
    }

    /** True sekali per (pengingat, waktu) supaya "Terlewat" tidak muncul berulang. */
    @Synchronized
    fun shouldAnnounceMissed(context: Context, id: Long, triggerAt: Long): Boolean {
        val p = prefs(context)
        val key = "$id@$triggerAt"
        val set = p.getStringSet(KEY_MISSED, emptySet()).orEmpty()
        if (key in set) return false
        val next = (set.toList().takeLast(60) + key).toSet()
        p.edit().putStringSet(KEY_MISSED, next).apply()
        return true
    }

    fun markRescheduled(context: Context, at: Long) {
        prefs(context).edit().putLong(KEY_RESCHEDULED, at).apply()
    }

    fun lastRescheduled(context: Context): Long = prefs(context).getLong(KEY_RESCHEDULED, 0L)
}
