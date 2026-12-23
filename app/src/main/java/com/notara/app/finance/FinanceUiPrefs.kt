package com.notara.app.finance

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Apa yang dilakukan daun + di menu bawah saat diketuk. Tekan lama selalu membuka aksi cepat. */
enum class PlusMode(val label: String) {
    CONTEXT("Sesuai halaman"), TRANSACTION("Selalu catat transaksi"), HIDDEN("Sembunyikan")
}

/**
 * v2.2: pengaturan tampilan Keuangan & Mode online (file prefs sendiri, tidak ikut backup).
 * - hide_amounts: nominal di tab Keuangan ditutup titik-titik.
 * - online_mode: ambil kurs mata uang/emas beberapa kali sehari. Bawaan MATI.
 * - plus_mode: perilaku tombol + di menu bawah (v2.9; sebelumnya center_add nyala/mati).
 */
object FinanceUiPrefs {
    private const val FILE = "notara_finance_ui"
    private const val KEY_HIDE = "hide_amounts"
    private const val KEY_ONLINE = "online_mode"
    /** Pengaturan lama v2.2-2.8, dibaca sekali sebagai bawaan [plusMode]. */
    private const val KEY_CENTER_ADD = "center_add"
    private const val KEY_PLUS = "plus_mode"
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

    /** Yang dulu mematikan tombol + tetap tanpa tombol; yang lain mendapat + yang mengikuti halaman. */
    fun plusMode(context: Context): PlusMode {
        val p = p(context)
        return PlusMode.entries.firstOrNull { it.name == p.getString(KEY_PLUS, null) }
            ?: if (p.getBoolean(KEY_CENTER_ADD, true)) PlusMode.CONTEXT else PlusMode.HIDDEN
    }
    fun setPlusMode(context: Context, mode: PlusMode) = p(context).edit().putString(KEY_PLUS, mode.name).apply()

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
