package com.notara.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Penangkap crash terakhir: simpan stack trace ke file, lalu tampilkan
 * layar error sederhana (tanpa Compose) agar pengguna bisa menyalin /
 * membagikan laporannya. Ini membantu diagnosis bila aplikasi force close
 * di perangkat tertentu tanpa akses logcat.
 */
object CrashReporter {

    private const val FILE_NAME = "last_crash.txt"
    const val EXTRA_TRACE = "extra_crash_trace"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val trace = buildString {
                append("Notara crash report\n")
                append("Thread: ").append(thread.name).append('\n')
                append("Android: ").append(android.os.Build.VERSION.RELEASE)
                append(" (API ").append(android.os.Build.VERSION.SDK_INT).append(")\n")
                append("Notara: ").append(BuildConfig.VERSION_NAME)
                append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
                append("Perangkat: ").append(android.os.Build.MANUFACTURER)
                append(' ').append(android.os.Build.MODEL).append("\n\n")
                append(error.stackTraceToString())
            }
            runCatching {
                File(appContext.filesDir, FILE_NAME).writeText(trace)
            }
            // Jangan loop bila layar error itu sendiri yang crash.
            val inCrashScreen = error.stackTrace.any {
                it.className == CrashActivity::class.java.name
            }
            val shown = !inCrashScreen && runCatching {
                val intent = Intent(appContext, CrashActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
                    putExtra(EXTRA_TRACE, trace.take(12_000))
                }
                appContext.startActivity(intent)
            }.isSuccess
            if (shown) {
                // v1.9: layar error berjalan di proses terpisah (":crash"), jadi proses
                // utama dihentikan langsung. Dulu dialog crash sistem ikut menutup
                // layar error sebelum sempat tampil.
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
            // Serahkan ke handler bawaan agar proses tetap dihentikan sistem.
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    // ------------------------------------------------------------------
    // v1.4: log diagnostik ringan (bukan crash), mis. hasil migrasi
    // enkripsi database. Disimpan lokal saja, dibatasi ±32 KB, dan bisa
    // disalin dari Pengaturan -> Log diagnostik.
    // ------------------------------------------------------------------

    private const val LOG_FILE = "notara_diagnostic.log"
    private const val LOG_MAX_BYTES = 32 * 1024

    /** Catat satu baris peristiwa ke log diagnostik. Tidak pernah melempar. */
    @Synchronized
    fun log(context: Context, message: String) {
        runCatching {
            val file = File(context.applicationContext.filesDir, LOG_FILE)
            if (file.exists() && file.length() > LOG_MAX_BYTES) {
                // Simpan separuh terakhir agar log tidak membengkak.
                val tail = file.readText().takeLast(LOG_MAX_BYTES / 2)
                file.writeText(tail)
            }
            val stamp = java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss", java.util.Locale.US
            ).format(java.util.Date())
            file.appendText("[$stamp] $message\n")
        }
    }

    /** Catat error yang sudah ditangani (aplikasi tetap jalan). */
    fun logError(context: Context, message: String, error: Throwable) {
        log(context, "$message\n" + error.stackTraceToString().take(4_000))
    }

    @Synchronized
    fun readLog(context: Context): String? = runCatching {
        val file = File(context.filesDir, LOG_FILE)
        if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    @Synchronized
    fun clearLog(context: Context) {
        runCatching { File(context.filesDir, LOG_FILE).delete() }
    }

    /** Baca laporan crash terakhir (bila ada), untuk ditampilkan sekali. */
    fun readLastCrash(context: Context): String? = runCatching {
        val file = File(context.filesDir, FILE_NAME)
        if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
    }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}

/** Layar error polos (View biasa, tanpa Compose) penampil stack trace. */
class CrashActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trace = intent.getStringExtra(CrashReporter.EXTRA_TRACE)
            ?: CrashReporter.readLastCrash(this)
            ?: "(tidak ada detail crash)"

        val title = TextView(this).apply {
            text = "Notara mengalami error"
            textSize = 20f
            setPadding(48, 48, 48, 16)
        }
        val hint = TextView(this).apply {
            text = "Salin teks di bawah ini dan kirim ke pengembang agar " +
                "penyebabnya bisa ditemukan."
            setPadding(48, 0, 48, 24)
        }
        val body = TextView(this).apply {
            text = trace
            textSize = 12f
            setPadding(48, 0, 48, 48)
            setTextIsSelectable(true)
        }
        val scroll = ScrollView(this).apply {
            addView(body)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val copyButton = Button(this).apply {
            text = "Salin laporan"
            setOnClickListener {
                val clipboard =
                    getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Notara crash", trace))
                Toast.makeText(this@CrashActivity, "Laporan disalin", Toast.LENGTH_SHORT)
                    .show()
            }
        }
        val shareButton = Button(this).apply {
            text = "Bagikan"
            setOnClickListener {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Notara crash report")
                    putExtra(Intent.EXTRA_TEXT, trace)
                }
                runCatching {
                    startActivity(Intent.createChooser(share, "Bagikan laporan"))
                }
            }
        }
        val closeButton = Button(this).apply {
            text = "Tutup"
            setOnClickListener {
                CrashReporter.clearLastCrash(this@CrashActivity)
                finish()
            }
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(32, 16, 32, 32)
            addView(copyButton)
            addView(shareButton)
            addView(closeButton)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(hint)
            addView(scroll)
            addView(buttons)
        }
        setContentView(root)
    }
}
