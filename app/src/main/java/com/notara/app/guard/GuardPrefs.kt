package com.notara.app.guard

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.notara.app.data.PinHasher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.security.SecureRandom

/**
 * v2.1: pengaturan pemblokir, mode fokus, push up, dan suara. Disimpan di HP saja
 * (tidak ikut backup), supaya backup lama tidak bisa mematikan pemblokir.
 */
object GuardPrefs {

    private const val FILE = "notara_guard"

    /** Cara membuka kunci (matikan pemblokir / selesai fokus lebih cepat). */
    const val UNLOCK_PUSHUP = "PUSHUP"
    const val UNLOCK_PIN = "PIN"
    const val UNLOCK_EITHER = "EITHER"

    const val MODE_CAMERA = "CAMERA"
    const val MODE_PROXIMITY = "PROXIMITY"

    private fun p(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- Perubahan

    private val _version = MutableStateFlow(0)
    @Volatile private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Naik setiap ada pengaturan yang berubah (layar ikut menyegarkan diri). */
    fun changes(context: Context): StateFlow<Int> {
        if (listener == null) synchronized(this) {
            if (listener == null) {
                val l = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _version.value++ }
                p(context).registerOnSharedPreferenceChangeListener(l)
                listener = l
            }
        }
        return _version
    }

    // ---------------------------------------------------------------- Pemblokir

    fun blockerOn(c: Context) = p(c).getBoolean("blocker_on", false)
    fun setBlockerOn(c: Context, on: Boolean) {
        p(c).edit().putBoolean("blocker_on", on).putLong("blocker_changed_at", System.currentTimeMillis()).apply()
    }
    fun blockerSince(c: Context) = p(c).getLong("blocker_changed_at", 0L)

    fun extraSites(c: Context): Set<String> = p(c).getStringSet("extra_sites", null)?.toSet() ?: emptySet()
    fun setExtraSites(c: Context, v: Set<String>) = p(c).edit().putStringSet("extra_sites", v.toSet()).apply()
    fun extraWords(c: Context): Set<String> = p(c).getStringSet("extra_words", null)?.toSet() ?: emptySet()
    fun setExtraWords(c: Context, v: Set<String>) = p(c).edit().putStringSet("extra_words", v.toSet()).apply()
    /** Aplikasi yang selalu ditutup selama pemblokir menyala. */
    fun blockedApps(c: Context): Set<String> = p(c).getStringSet("blocked_apps", null)?.toSet() ?: emptySet()
    fun setBlockedApps(c: Context, v: Set<String>) = p(c).edit().putStringSet("blocked_apps", v.toSet()).apply()

    fun blockedCount(c: Context) = p(c).getInt("blocked_count", 0)
    fun recordBlocked(c: Context, app: String = "", reason: String = "") {
        val prefs = p(c)
        val edit = prefs.edit().putInt("blocked_count", prefs.getInt("blocked_count", 0) + 1).putLong("blocked_last", System.currentTimeMillis())
        // v2.4: riwayat 30 blokir terakhir (hanya di HP ini), supaya kelihatan apa yang ditutup.
        if (reason.isNotEmpty()) {
            val arr = runCatching { org.json.JSONArray(prefs.getString("blocked_log", "[]")) }.getOrDefault(org.json.JSONArray())
            val out = org.json.JSONArray()
            out.put(org.json.JSONObject().put("at", System.currentTimeMillis()).put("app", app.take(60)).put("why", reason.take(140)))
            for (i in 0 until minOf(arr.length(), 29)) out.put(arr.opt(i))
            edit.putString("blocked_log", out.toString())
        }
        edit.apply()
    }

    data class BlockedEntry(val at: Long, val app: String, val reason: String)

    fun blockedLog(c: Context): List<BlockedEntry> {
        val arr = runCatching { org.json.JSONArray(p(c).getString("blocked_log", "[]")) }.getOrDefault(org.json.JSONArray())
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map {
            BlockedEntry(it.optLong("at"), it.optString("app"), it.optString("why"))
        }
    }

    fun clearBlockedLog(c: Context) = p(c).edit().remove("blocked_log").apply()

    /** v2.4: cek isi layar (judul halaman, teks aplikasi). Bawaan nyala. */
    fun screenScan(c: Context) = p(c).getBoolean("screen_scan", true)
    fun setScreenScan(c: Context, v: Boolean) = p(c).edit().putBoolean("screen_scan", v).apply()

    // ---------------------------------------------------------------- Buka kunci

    fun unlockMethod(c: Context): String = p(c).getString("unlock_method", UNLOCK_PUSHUP) ?: UNLOCK_PUSHUP
    fun setUnlockMethod(c: Context, v: String) = p(c).edit().putString("unlock_method", v).apply()
    fun pushupTarget(c: Context) = p(c).getInt("pushup_target", 15).coerceIn(5, 100)
    fun setPushupTarget(c: Context, v: Int) = p(c).edit().putInt("pushup_target", v.coerceIn(5, 100)).apply()
    fun pushupMode(c: Context): String = p(c).getString("pushup_mode", MODE_CAMERA) ?: MODE_CAMERA
    fun setPushupMode(c: Context, v: String) = p(c).edit().putString("pushup_mode", v).apply()

    /** v2.2.1: ketelitian hitung push up kamera: 0 longgar, 1 normal, 2 ketat. */
    fun pushupSensitivity(c: Context): Int = p(c).getInt("pushup_sensitivity", 1).coerceIn(0, 2)
    fun setPushupSensitivity(c: Context, v: Int) = p(c).edit().putInt("pushup_sensitivity", v.coerceIn(0, 2)).apply()

    fun hasControlPin(c: Context) = p(c).contains("pin_hash")
    fun controlPinLength(c: Context) = p(c).getInt("pin_length", 4)

    /** Simpan PIN kontrol (PBKDF2). Berat: panggil dari thread latar. */
    fun setControlPin(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = PinHasher.pbkdf2(pin, salt, PIN_ITERATIONS)
        p(c).edit()
            .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin_hash", Base64.encodeToString(hash, Base64.NO_WRAP))
            .putInt("pin_length", pin.length)
            .remove("pin_failed").remove("pin_locked_until")
            .commit()
    }

    /** Cek PIN kontrol. Berat: panggil dari thread latar. */
    fun checkControlPin(c: Context, pin: String): Boolean {
        val prefs = p(c)
        val salt = prefs.getString("pin_salt", null)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() } ?: return false
        val hash = prefs.getString("pin_hash", null)?.let { runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull() } ?: return false
        val ok = PinHasher.matches(PinHasher.pbkdf2(pin, salt, PIN_ITERATIONS), hash)
        if (ok) {
            prefs.edit().remove("pin_failed").remove("pin_locked_until").apply()
        } else {
            val failed = prefs.getInt("pin_failed", 0) + 1
            val editor = prefs.edit().putInt("pin_failed", failed)
            if (failed >= 5) {
                val step = (failed - 5).coerceAtMost(5)
                editor.putLong("pin_locked_until", System.currentTimeMillis() + (30_000L shl step).coerceAtMost(15 * 60_000L))
            }
            editor.apply()
        }
        return ok
    }

    fun pinLockedUntil(c: Context) = p(c).getLong("pin_locked_until", 0L)

    // ---------------------------------------------------------------- Fokus

    fun focusEndAt(c: Context) = p(c).getLong("focus_end", 0L)
    fun focusStartAt(c: Context) = p(c).getLong("focus_start", 0L)
    fun focusMinutes(c: Context) = p(c).getInt("focus_minutes", 0)
    fun focusSessionId(c: Context) = p(c).getLong("focus_session", 0L)
    fun focusSubjectId(c: Context): Long? = p(c).getLong("focus_subject", 0L).takeIf { it > 0 }
    fun focusApps(c: Context): Set<String> = p(c).getStringSet("focus_apps", null)?.toSet() ?: emptySet()
    fun focusStrict(c: Context) = p(c).getBoolean("focus_strict", false)
    fun focusActive(c: Context, now: Long = System.currentTimeMillis()) = focusEndAt(c) > now

    fun setFocus(c: Context, start: Long, end: Long, minutes: Int, sessionId: Long, subjectId: Long?, apps: Set<String>, strict: Boolean) {
        p(c).edit()
            .putLong("focus_start", start)
            .putLong("focus_end", end)
            .putInt("focus_minutes", minutes)
            .putLong("focus_session", sessionId)
            .putLong("focus_subject", subjectId ?: 0L)
            .putStringSet("focus_apps", apps.toSet())
            .putBoolean("focus_strict", strict)
            .commit()
    }

    fun clearFocus(c: Context) {
        p(c).edit().remove("focus_start").remove("focus_end").remove("focus_minutes")
            .remove("focus_session").remove("focus_subject").remove("focus_apps").remove("focus_strict").commit()
    }

    /** Pilihan terakhir di layar timer (dipakai lagi lain kali). */
    fun defaultFocusApps(c: Context): Set<String> = p(c).getStringSet("focus_default_apps", null)?.toSet() ?: emptySet()
    fun setDefaultFocusApps(c: Context, v: Set<String>) = p(c).edit().putStringSet("focus_default_apps", v.toSet()).apply()
    fun defaultFocusMinutes(c: Context) = p(c).getInt("focus_default_minutes", 25)
    fun setDefaultFocusMinutes(c: Context, v: Int) = p(c).edit().putInt("focus_default_minutes", v).apply()
    /** v2.9: target fokus sehari, untuk batang kemajuan di Hari ini dan Belajar. */
    fun focusTargetMinutes(c: Context) = p(c).getInt("focus_target_minutes", 60).coerceIn(5, 600)
    fun setFocusTargetMinutes(c: Context, v: Int) = p(c).edit().putInt("focus_target_minutes", v).apply()
    fun defaultFocusLock(c: Context) = p(c).getBoolean("focus_default_lock", true)
    fun setDefaultFocusLock(c: Context, v: Boolean) = p(c).edit().putBoolean("focus_default_lock", v).apply()
    fun defaultFocusStrict(c: Context) = p(c).getBoolean("focus_default_strict", true)
    fun setDefaultFocusStrict(c: Context, v: Boolean) = p(c).edit().putBoolean("focus_default_strict", v).apply()

    /** Timer "jalan kaki" dari tombol lagi kepengen (0 = tidak ada). */
    fun walkEndAt(c: Context) = p(c).getLong("walk_end", 0L)
    fun setWalkEndAt(c: Context, v: Long) = p(c).edit().putLong("walk_end", v).apply()

    // ---------------------------------------------------------------- Suara

    /** URI suara pengingat bawaan Notara (null = suara notifikasi HP). */
    fun reminderSound(c: Context): String? = p(c).getString("sound_reminder", null)
    fun setReminderSound(c: Context, v: String?) = p(c).edit().putString("sound_reminder", v).apply()
    /** URI suara timer fokus selesai (null = suara notifikasi HP). */
    fun timerSound(c: Context): String? = p(c).getString("sound_timer", null)
    fun setTimerSound(c: Context, v: String?) = p(c).edit().putString("sound_timer", v).apply()

    private const val PIN_ITERATIONS = 60_000
}
