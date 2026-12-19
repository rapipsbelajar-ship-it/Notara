package com.notara.app.finance

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * v2.2: pengaturan tampilan Keuangan & Mode online (file prefs sendiri, tidak ikut backup).
 * - hide_amounts: nominal di tab Keuangan ditutup titik-titik.
 * - online_mode: ambil kurs mata uang/emas beberapa kali sehari. Bawaan MATI.
 * - center_add: tombol + di tengah menu bawah. Bawaan menyala.
 */
object FinanceUiPrefs {
    private const val FILE = "notara_finance_ui"
    private const val KEY_HIDE = "hide_amounts"
    private const val KEY_ONLINE = "online_mode"
    private const val KEY_CENTER_ADD = "center_add"
    private const val KEY_RATES = "rates_snapshot"
    private const val KEY_RATES_ERROR = "rates_error"
    private const val KEY_RATES_TRIED = "rates_tried_at"

    private fun p(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private val _version = MutableStateFlow(0)
    @Volatile private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Naik setiap ada yang berubah (layar ikut menyegarkan diri). */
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

    fun hideAmounts(context: Context) = p(context).getBoolean(KEY_HIDE, false)
    fun setHideAmounts(context: Context, on: Boolean) = p(context).edit().putBoolean(KEY_HIDE, on).apply()

    fun onlineMode(context: Context) = p(context).getBoolean(KEY_ONLINE, false)
    fun setOnlineMode(context: Context, on: Boolean) = p(context).edit().putBoolean(KEY_ONLINE, on).apply()

    fun centerAdd(context: Context) = p(context).getBoolean(KEY_CENTER_ADD, true)
    fun setCenterAdd(context: Context, on: Boolean) = p(context).edit().putBoolean(KEY_CENTER_ADD, on).apply()

    fun ratesJson(context: Context): String? = p(context).getString(KEY_RATES, null)
    fun ratesError(context: Context): String? = p(context).getString(KEY_RATES_ERROR, null)
    fun ratesTriedAt(context: Context): Long = p(context).getLong(KEY_RATES_TRIED, 0L)

    internal fun saveRates(context: Context, json: String) =
        p(context).edit().putString(KEY_RATES, json).remove(KEY_RATES_ERROR).putLong(KEY_RATES_TRIED, System.currentTimeMillis()).apply()

    internal fun saveRatesError(context: Context, message: String) =
        p(context).edit().putString(KEY_RATES_ERROR, message).putLong(KEY_RATES_TRIED, System.currentTimeMillis()).apply()

    /** Saat Mode online dimatikan: kurs tersimpan dihapus juga. */
    fun clearRates(context: Context) =
        p(context).edit().remove(KEY_RATES).remove(KEY_RATES_ERROR).remove(KEY_RATES_TRIED).apply()
}
