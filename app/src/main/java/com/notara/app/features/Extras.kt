package com.notara.app.features

import android.content.Context
import android.content.SharedPreferences
import com.notara.app.finance.FinanceUiPrefs
import com.notara.app.finance.OnlineRates
import com.notara.app.guard.GuardPrefs
import com.notara.app.sync.LanSyncServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * v2.3: saklar "Fitur tambahan". Inti Notara (catatan, pengingat + kalender, keuangan,
 * Diri) selalu ada; fitur di sini mati dari awal dan bisa dinyalakan di Pengaturan.
 *
 * Mematikan fitur hanya menyembunyikannya: data tetap tersimpan dan ikut backup.
 * Yang berjalan di latar ikut dihentikan (server sinkron, pengambilan kurs).
 * File prefs sendiri, tidak ikut backup.
 */
object Extras {
    private const val FILE = "notara_features"
    private const val KEY_LAPTOP_SYNC = "laptop_sync"
    private const val KEY_STUDY = "study"

    private fun p(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _version = MutableStateFlow(0)
    @Volatile private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Naik setiap ada saklar yang berubah (layar ikut menyegarkan diri). */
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

    /** v3.2: saklar hitung push up lewat kamera tidak dipakai lagi. */
    fun leavePushup(c: Context) { if (p(c).contains("pushup_camera")) p(c).edit().remove("pushup_camera").apply() }

    // ------------------------------------------------------------ Sinkron laptop

    fun laptopSync(c: Context) = p(c).getBoolean(KEY_LAPTOP_SYNC, false)
    fun setLaptopSync(c: Context, on: Boolean) {
        p(c).edit().putBoolean(KEY_LAPTOP_SYNC, on).apply()
        if (!on) runCatching { LanSyncServer.stop("Berhenti: sinkron laptop dimatikan di Pengaturan") }
    }

    // ------------------------------------------------------------ Belajar & fokus

    /**
     * Mode belajar (timer fokus, jadwal pelajaran, tugas). Bawaan mati, kecuali saat
     * pertama dibaca ada sesi fokus yang sedang berjalan (pembaruan dari 2.2.x).
     */
    fun study(c: Context): Boolean {
        val prefs = p(c)
        if (!prefs.contains(KEY_STUDY)) {
            val initial = runCatching { GuardPrefs.focusActive(c) }.getOrDefault(false)
            prefs.edit().putBoolean(KEY_STUDY, initial).apply()
            return initial
        }
        return prefs.getBoolean(KEY_STUDY, false)
    }

    /** Selama fokus berjalan, mode belajar tidak bisa dimatikan. Kembalikan false bila ditolak. */
    fun setStudy(c: Context, on: Boolean): Boolean {
        if (!on && GuardPrefs.focusActive(c)) return false
        p(c).edit().putBoolean(KEY_STUDY, on).apply()
        return true
    }

    // ------------------------------------------------------------ Kurs & emas online

    /** Sama dengan "Mode online" 2.2 (nilainya dipertahankan saat pembaruan). */
    fun onlineRates(c: Context) = FinanceUiPrefs.onlineMode(c)
    fun setOnlineRates(c: Context, on: Boolean) {
        FinanceUiPrefs.setOnlineMode(c, on)
        if (!on) FinanceUiPrefs.clearRates(c)
        runCatching { OnlineRates.schedule(c) }
    }
}
