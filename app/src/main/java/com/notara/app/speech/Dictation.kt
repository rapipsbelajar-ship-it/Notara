package com.notara.app.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Bahasa yang bisa diucapkan. */
enum class SpeechLanguage(val tag: String, val label: String) { ID("id-ID", "Indonesia"), EN("en-US", "Inggris") }

/** Pilihan yang diingat di HP ini. Curhatan sengaja tidak punya "selalu boleh". */
object DictationPrefs {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("notara_dictation", Context.MODE_PRIVATE)
    fun onlineNotes(c: Context): Boolean = prefs(c).getBoolean("online_notes", false)
    fun setOnlineNotes(c: Context, on: Boolean) = prefs(c).edit().putBoolean("online_notes", on).apply()
    fun language(c: Context): SpeechLanguage = SpeechLanguage.entries.firstOrNull { it.name == prefs(c).getString("language", null) } ?: SpeechLanguage.ID
    fun setLanguage(c: Context, l: SpeechLanguage) = prefs(c).edit().putString("language", l.name).apply()
}

/**
 * v3.2: mendengar terus sampai dihentikan. Pengenal suara Android berhenti tiap satu kalimat, jadi dinyalakan
 * lagi sesudahnya. [onText] menerima tiap potongan yang sudah pasti.
 */
@Stable
class Dictation(private val context: Context, private val onText: (String) -> Unit) {
    var listening by mutableStateOf(false)
        private set
    /** Yang terdengar sejauh ini tapi belum pasti. */
    var partial by mutableStateOf("")
        private set
    var level by mutableFloatStateOf(0f)
        private set
    /** Kenapa berhenti, untuk dibaca pengguna. */
    var message by mutableStateOf<String?>(null)
        private set
    /** Bahasa ini belum ada di pengenal HP. */
    var missingLanguage by mutableStateOf(false)
    var language by mutableStateOf(DictationPrefs.language(context))
        private set
    var route by mutableStateOf<VoiceRoute?>(null)
        private set

    private val main = Handler(Looper.getMainLooper())
    private var ears: Ears? = null
    private var quiet = 0
    private var busy = 0
    /** Panggilan dari sesi lama diabaikan. */
    private var session = 0

    fun start(route: VoiceRoute) {
        release()
        this.route = route
        ears = Ears.open(context, route)
        quiet = 0
        busy = 0
        message = null
        missingLanguage = false
        listening = true
        listen()
    }

    fun resume() { route?.let(::start) }

    private fun listen() {
        val mine = ++session
        fun current() = mine == session && listening
        ears?.start(language.tag, object : HearListener {
            override fun level(value: Float) { if (current()) level = value }
            override fun partial(text: String) { if (current()) { partial = text; quiet = 0; busy = 0 } }
            override fun final(text: String) {
                if (!current()) return
                partial = ""
                quiet = 0
                busy = 0
                onText(text)
                again(150)
            }
            override fun problem(kind: HearProblem) {
                if (!current()) return
                keepPartial()
                when (kind) {
                    HearProblem.SILENCE -> if (++quiet >= 3) halt("Berhenti karena tidak ada suara. Ketuk mikrofon untuk lanjut.") else again(150)
                    HearProblem.BUSY -> if (++busy >= 4) halt("Pengenal suaranya sedang dipakai aplikasi lain. Coba lagi sebentar.") else again(600)
                    HearProblem.LANGUAGE -> { halt("Bahasa ${language.label} belum terpasang di pengenal suara HP ini."); missingLanguage = true }
                    HearProblem.NETWORK -> halt("Pengenal suara HP ini butuh internet, dan sekarang tidak tersambung.")
                    HearProblem.PERMISSION -> halt("Izin mikrofon belum diberikan.")
                    HearProblem.OTHER -> halt("Pengenal suara HP berhenti. Ketuk mikrofon untuk mencoba lagi.")
                }
            }
        })
    }

    private fun again(delay: Long) {
        level = 0f
        val mine = session
        main.postDelayed({ if (listening && mine == session) listen() }, delay)
    }

    /** Kalimat yang terputus galat tetap disimpan daripada hilang. */
    private fun keepPartial() { if (partial.isNotBlank()) { val t = partial; partial = ""; onText(t) } }

    private fun halt(why: String?) {
        message = why
        listening = false
        release()
    }

    /** Jeda atau selesai: yang sudah terdengar ikut ditulis. */
    fun stop() {
        keepPartial()
        halt(null)
    }

    fun speak(next: SpeechLanguage) {
        if (next == language) return
        keepPartial()
        language = next
        DictationPrefs.setLanguage(context, next)
        resume()
    }

    private fun release() {
        session++
        main.removeCallbacksAndMessages(null)
        level = 0f
        ears?.destroy()
        ears = null
    }
}
