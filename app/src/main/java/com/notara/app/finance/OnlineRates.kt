package com.notara.app.finance

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.notara.app.CrashReporter
import com.notara.app.data.RateSnapshot
import com.notara.app.data.RatesParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * v2.2 "Mode online": ambil kurs mata uang ke rupiah (dan harga emas/perak dunia) beberapa kali sehari.
 *
 * Hanya permintaan GET ke alamat tetap di bawah, tanpa parameter tentang pengguna, tanpa cookie,
 * tanpa data catatan/keuangan. Bila Mode online mati, tidak ada koneksi sama sekali.
 */
object OnlineRates {
    /** Kurs ECB (hari kerja). */
    private const val ECB_URL = "https://api.frankfurter.dev/v1/latest?base=USD&symbols=IDR,SGD,EUR,MYR,JPY"
    private const val ECB_URL_OLD = "https://api.frankfurter.app/latest?from=USD&to=IDR,SGD,EUR,MYR,JPY"
    /** fawazahmed0 currency-api: kurs harian + emas/perak (troy ounce). Dua alamat cermin. */
    private val CURRENCY_API_URLS = listOf(
        "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.min.json",
        "https://latest.currency-api.pages.dev/v1/currencies/usd.min.json"
    )

    /** Ambil lagi bila data terakhir lebih tua dari ini. */
    const val REFRESH_MS = 4 * 60 * 60_000L
    /** Jangan coba ulang lebih cepat dari ini setelah gagal. */
    private const val RETRY_MS = 15 * 60_000L

    private const val WORK_NAME = "notara-online-rates"
    private val mutex = Mutex()

    fun snapshot(context: Context): RateSnapshot? = RateSnapshot.fromJson(FinanceUiPrefs.ratesJson(context))

    /** True bila sudah waktunya mengambil lagi. */
    fun isStale(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val snap = snapshot(context)
        val tried = FinanceUiPrefs.ratesTriedAt(context)
        if (snap != null && now - snap.fetchedAt < REFRESH_MS) return false
        return now - tried >= RETRY_MS || snap == null && tried == 0L
    }

    /** Ambil kurs sekarang. [force] = abaikan jeda. Tidak melakukan apa pun bila Mode online mati. */
    suspend fun refresh(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (!FinanceUiPrefs.onlineMode(app)) return@withContext false
        mutex.withLock {
            if (!force && !isStale(app)) return@withLock true
            try {
                val ecb = (fetch(ECB_URL) ?: fetch(ECB_URL_OLD))?.let { RatesParser.parseFrankfurter(it) }
                val second = CURRENCY_API_URLS.firstNotNullOfOrNull { url -> fetch(url)?.let { RatesParser.parseCurrencyApi(it) } }
                val merged = RatesParser.merge(ecb?.first, second?.first)
                if (merged.isEmpty()) {
                    FinanceUiPrefs.saveRatesError(app, "Kurs belum bisa diambil. Cek koneksi internet.")
                    return@withLock false
                }
                if (!FinanceUiPrefs.onlineMode(app)) return@withLock false // dimatikan saat sedang mengambil
                val source = listOfNotNull(
                    if (ecb != null) "ECB (Frankfurter)" else null,
                    if (second != null) "currency-api" else null
                ).joinToString(" + ")
                val snap = RateSnapshot(merged, ecb?.second ?: second?.second.orEmpty(), System.currentTimeMillis(), source)
                FinanceUiPrefs.saveRates(app, snap.toJson())
                true
            } catch (e: Exception) {
                CrashReporter.logError(app, "Ambil kurs gagal", e)
                FinanceUiPrefs.saveRatesError(app, "Kurs belum bisa diambil. Cek koneksi internet.")
                false
            }
        }
    }

    private fun fetch(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            requestMethod = "GET"
            useCaches = false
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Notara")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            // Batas ukuran: jawaban kurs hanya beberapa puluh KB.
            conn.inputStream.use { input ->
                val bytes = input.readNBytesCompat(512 * 1024)
                String(bytes, Charsets.UTF_8)
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Jadwalkan pengambilan berkala (tiap 6 jam) atau hentikan, sesuai Mode online. */
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (FinanceUiPrefs.onlineMode(context)) {
            val request = PeriodicWorkRequestBuilder<RatesWorker>(6, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } else {
            wm.cancelUniqueWork(WORK_NAME)
        }
    }
}

/** Pekerja berkala Mode online. Tanpa syarat jaringan (izin status jaringan sengaja tidak dipakai). */
class RatesWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (!FinanceUiPrefs.onlineMode(applicationContext)) return Result.success()
        OnlineRates.refresh(applicationContext)
        return Result.success()
    }
}
