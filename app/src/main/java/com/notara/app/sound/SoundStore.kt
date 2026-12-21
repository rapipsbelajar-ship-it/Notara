package com.notara.app.sound

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.notara.app.CrashReporter
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * v2.1: suara notifikasi sendiri untuk pengingat dan timer.
 *
 * Android 8+ mengatur suara per "channel" notifikasi, jadi tiap suara pilihan
 * mendapat channel sendiri. Suara bisa nada dari HP (pemilih nada sistem) atau
 * file lagu sendiri yang disalin ke folder aplikasi (files/sounds/) dan diberikan
 * ke sistem lewat FileProvider (hanya baca).
 */
object SoundStore {

    const val KIND_REMINDER = "pengingat"
    const val KIND_TIMER = "timer"
    /** v2.4: pengingat mode alarm (suara diputar sebagai alarm, diulang terus). */
    const val KIND_ALARM = "alarm"

    private const val TIMER_CHANNEL = "timer_fokus"
    private const val MAX_FILE_BYTES = 15L * 1024 * 1024

    private fun audioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * Id channel notifikasi untuk [kind] dengan suara [uri] (null = suara bawaan HP).
     * Di bawah Android 8 mengembalikan id biasa; suara diatur lewat builder.
     */
    fun channelId(context: Context, kind: String, uri: String?): String {
        val base = when (kind) {
            KIND_TIMER -> TIMER_CHANNEL
            KIND_ALARM -> com.notara.app.reminder.Notifications.ALARM_CHANNEL_ID
            else -> KIND_REMINDER
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return base
        val manager = context.getSystemService(NotificationManager::class.java) ?: return base
        if (uri.isNullOrBlank()) {
            if (kind == KIND_TIMER && manager.getNotificationChannel(TIMER_CHANNEL) == null) {
                runCatching {
                    manager.createNotificationChannel(
                        NotificationChannel(TIMER_CHANNEL, "Timer fokus", NotificationManager.IMPORTANCE_HIGH).apply {
                            description = "Bunyi saat timer fokus selesai"
                            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), audioAttributes())
                            enableVibration(true)
                        }
                    )
                }
            }
            return base
        }
        val id = "snd_${kind}_" + Integer.toHexString(uri.hashCode())
        if (manager.getNotificationChannel(id) == null) {
            val parsed = Uri.parse(uri)
            grantToSystem(context, parsed)
            runCatching {
                manager.createNotificationChannel(
                    NotificationChannel(
                        id,
                        (when (kind) { KIND_TIMER -> "Timer fokus"; KIND_ALARM -> "Alarm"; else -> "Pengingat" }) + " · " + label(context, uri),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Suara pilihan sendiri"
                        setSound(parsed, if (kind == KIND_ALARM) com.notara.app.reminder.Notifications.alarmAttributes() else audioAttributes())
                        enableVibration(true)
                        if (kind == KIND_ALARM) lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    }
                )
            }.onFailure {
                CrashReporter.logError(context, "Channel suara gagal dibuat", it)
                return base
            }
        } else {
            grantToSystem(context, Uri.parse(uri))
        }
        return id
    }

    /** File milik Notara harus bisa dibaca sistem (yang memutar suara notifikasi). */
    private fun grantToSystem(context: Context, uri: Uri) {
        if (uri.authority != AUTHORITY) return
        listOf("com.android.systemui", "android").forEach { pkg ->
            runCatching { context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }

    /** Nama suara untuk ditampilkan. */
    fun label(context: Context, uri: String?): String {
        if (uri.isNullOrBlank()) return "Bawaan HP"
        val parsed = Uri.parse(uri)
        if (parsed.authority == AUTHORITY) {
            return parsed.lastPathSegment?.substringAfter('_')?.substringBeforeLast('.')?.ifBlank { null } ?: "File sendiri"
        }
        return runCatching { RingtoneManager.getRingtone(context, parsed)?.getTitle(context) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "Nada HP"
    }

    /** Salin file lagu pilihan ke folder aplikasi. Mengembalikan URI-nya, atau null bila gagal. */
    fun importFile(context: Context, source: Uri): String? = runCatching {
        val resolver = context.contentResolver
        var name = "suara"
        var size = -1L
        resolver.query(source, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                name = c.getString(0)?.takeIf { it.isNotBlank() } ?: name
                size = if (c.isNull(1)) -1L else c.getLong(1)
            }
        }
        require(size <= MAX_FILE_BYTES) { "File terlalu besar" }
        val clean = name.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().take(60).ifEmpty { "suara" }
        val ext = clean.substringAfterLast('.', "").lowercase().takeIf { it in AudioExt } ?: "mp3"
        val base = clean.substringBeforeLast('.').ifEmpty { "suara" }.replace(' ', '-')
        val dir = File(context.filesDir, "sounds").apply { mkdirs() }
        val target = File(dir, "${System.currentTimeMillis()}_$base.$ext")
        resolver.openInputStream(source)?.use { input ->
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_FILE_BYTES) { "File terlalu besar" }
                    out.write(buffer, 0, n)
                }
            }
        } ?: error("File tidak bisa dibuka")
        FileProvider.getUriForFile(context, AUTHORITY, target).toString()
    }.onFailure { CrashReporter.logError(context, "File suara gagal disalin", it) }.getOrNull()

    /** Hapus file suara sendiri yang tidak dipakai lagi. */
    fun cleanup(context: Context, inUse: Set<String>) {
        val dir = File(context.filesDir, "sounds")
        dir.listFiles()?.forEach { f ->
            val uri = runCatching { FileProvider.getUriForFile(context, AUTHORITY, f).toString() }.getOrNull()
            if (uri != null && uri !in inUse) f.delete()
        }
    }

    // ------------------------------------------------------------ Coba putar

    private var preview: Ringtone? = null

    fun play(context: Context, uri: String?) {
        stop()
        val target = uri?.let(Uri::parse) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        preview = runCatching { RingtoneManager.getRingtone(context, target)?.also { it.play() } }.getOrNull()
    }

    fun stop() {
        runCatching { preview?.stop() }
        preview = null
    }

    private val AudioExt = setOf("mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "mid", "amr")
    private const val AUTHORITY = "com.notara.app.fileprovider"
}

/**
 * v2.1: hasil pemilih suara (dari MainActivity) untuk layar yang memintanya.
 * [target] = siapa yang meminta ("reminder_default", "timer", "reminder_edit").
 * [uri] null = kembali ke suara bawaan HP.
 */
data class SoundPick(val target: String, val uri: String?)

object SoundPickBus {
    val result = MutableStateFlow<SoundPick?>(null)
}
