package com.notara.app.data

import org.json.JSONObject

/**
 * v2.2: kurs ke rupiah untuk "Mode online" (logika murni, diuji unit test).
 * Yang disimpan hanya angka kurs dan jam ambil. Tidak ada data pengguna yang dikirim.
 */
data class RateSnapshot(
    /** Kode -> harga 1 unit dalam rupiah. "XAU_G" = emas per gram, "XAG_G" = perak per gram. */
    val idrPer: Map<String, Double>,
    /** Tanggal data dari sumbernya (yyyy-MM-dd), bila ada. */
    val sourceDate: String,
    /** Jam HP saat diambil (epoch millis). */
    val fetchedAt: Long,
    val source: String
) {
    fun toJson(): String = JSONObject().apply {
        put("rates", JSONObject().apply { idrPer.forEach { (k, v) -> put(k, v) } })
        put("date", sourceDate)
        put("fetchedAt", fetchedAt)
        put("source", source)
    }.toString()

    companion object {
        fun fromJson(text: String?): RateSnapshot? = runCatching {
            if (text.isNullOrBlank()) return null
            val o = JSONObject(text)
            val r = o.getJSONObject("rates")
            val map = linkedMapOf<String, Double>()
            r.keys().forEach { k -> r.optDouble(k).takeIf { it.isFinite() && it > 0 }?.let { map[k] = it } }
            if (map.isEmpty()) null
            else RateSnapshot(map, o.optString("date"), o.optLong("fetchedAt"), o.optString("source"))
        }.getOrNull()
    }
}

object RatesParser {
    /** Mata uang yang ditampilkan, urut. */
    val currencies = listOf("USD", "SGD", "EUR", "MYR", "JPY", "SAR")
    const val GOLD_GRAM = "XAU_G"
    const val SILVER_GRAM = "XAG_G"
    const val TROY_OUNCE_GRAMS = 31.1034768

    fun label(code: String): String = when (code) {
        GOLD_GRAM -> "Emas/gr"
        SILVER_GRAM -> "Perak/gr"
        else -> code
    }

    /**
     * Frankfurter (kurs ECB): {"base":"USD","date":"...","rates":{"IDR":16000.0,"EUR":0.9,...}}.
     * Rupiah per X = IDR per USD / X per USD.
     */
    fun parseFrankfurter(json: String): Pair<Map<String, Double>, String>? = runCatching {
        val o = JSONObject(json)
        val rates = o.getJSONObject("rates")
        val base = o.optString("base", "USD").uppercase()
        val idrPerBase = rates.optDouble("IDR")
        if (!idrPerBase.isFinite() || idrPerBase <= 0) return null
        val out = linkedMapOf<String, Double>()
        for (code in currencies) {
            val v = if (code == base) 1.0 else rates.optDouble(code)
            if (v.isFinite() && v > 0) out[code] = idrPerBase / v
        }
        if (out.isEmpty()) null else out to o.optString("date")
    }.getOrNull()

    /**
     * fawazahmed0 currency-api: {"date":"...","usd":{"idr":16000.0,"xau":0.00025,...}}.
     * Logam dalam troy ounce, diubah ke gram.
     */
    fun parseCurrencyApi(json: String): Pair<Map<String, Double>, String>? = runCatching {
        val o = JSONObject(json)
        val base = o.keys().asSequence().firstOrNull { it != "date" } ?: return null
        val r = o.getJSONObject(base)
        val idrPerBase = r.optDouble("idr")
        if (!idrPerBase.isFinite() || idrPerBase <= 0) return null
        val out = linkedMapOf<String, Double>()
        for (code in currencies) {
            val v = if (code.equals(base, ignoreCase = true)) 1.0 else r.optDouble(code.lowercase())
            if (v.isFinite() && v > 0) out[code] = idrPerBase / v
        }
        r.optDouble("xau").takeIf { it.isFinite() && it > 0 }?.let { out[GOLD_GRAM] = idrPerBase / it / TROY_OUNCE_GRAMS }
        r.optDouble("xag").takeIf { it.isFinite() && it > 0 }?.let { out[SILVER_GRAM] = idrPerBase / it / TROY_OUNCE_GRAMS }
        if (out.isEmpty()) null else out to o.optString("date")
    }.getOrNull()

    /**
     * Gabungkan: kurs mata uang dari ECB bila ada, logam (dan mata uang yang tidak ada di ECB)
     * dari sumber kedua. Angka yang tidak masuk akal dibuang.
     */
    fun merge(primary: Map<String, Double>?, secondary: Map<String, Double>?): Map<String, Double> {
        val out = linkedMapOf<String, Double>()
        (currencies + listOf(GOLD_GRAM, SILVER_GRAM)).forEach { code ->
            val v = primary?.get(code) ?: secondary?.get(code)
            if (v != null && plausible(code, v)) out[code] = v
        }
        return out
    }

    /** Batas kasar agar data rusak tidak tampil (mis. kurs dolar Rp5 atau emas Rp100 juta/gram). */
    fun plausible(code: String, idr: Double): Boolean = when (code) {
        "USD" -> idr in 5_000.0..60_000.0
        "EUR" -> idr in 5_000.0..70_000.0
        "SGD" -> idr in 3_000.0..50_000.0
        "MYR" -> idr in 1_000.0..20_000.0
        "SAR" -> idr in 1_000.0..20_000.0
        "JPY" -> idr in 20.0..500.0
        GOLD_GRAM -> idr in 200_000.0..20_000_000.0
        SILVER_GRAM -> idr in 2_000.0..500_000.0
        else -> idr > 0
    }

    /** Format kurs: Rp16.350, JPY dengan dua desimal ("Rp108,25"). */
    fun formatIdr(idr: Double): String =
        if (idr < 1000) "Rp" + String.format(java.util.Locale.US, "%.2f", idr).replace('.', ',')
        else Money.format(Math.round(idr))
}
