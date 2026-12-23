package com.notara.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Lewat mana suara diubah jadi tulisan. */
enum class VoiceRoute {
    /** Diproses di HP ini, suaranya tidak keluar. */
    DEVICE,
    /** Pengenal suara bawaan HP yang bisa mengirim suaranya ke internet. */
    ONLINE
}

enum class HearProblem { SILENCE, NETWORK, LANGUAGE, PERMISSION, BUSY, OTHER }

interface HearListener {
    fun level(value: Float)
    fun partial(text: String)
    fun final(text: String)
    fun problem(kind: HearProblem)
}

/** Pengenal suara. Dipisah dari layarnya supaya bisa diganti di tes. Semua fungsi dipanggil di thread layar. */
interface Ears {
    fun start(language: String, listener: HearListener)
    /** Selesai bicara: kalimat terakhir tetap dikirim. */
    fun stop()
    fun destroy()

    companion object {
        /** Hanya untuk tes. */
        @androidx.annotation.VisibleForTesting
        var forTests: ((VoiceRoute) -> Ears?)? = null

        /** Jalur yang tersedia di HP ini, yang paling tertutup lebih dulu. Kosong = tidak ada pengenal suara. */
        fun routes(context: Context): List<VoiceRoute> {
            forTests?.let { make -> return VoiceRoute.entries.filter { make(it) != null } }
            return buildList {
                if (Build.VERSION.SDK_INT >= 31 && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)) add(VoiceRoute.DEVICE)
                if (runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) add(VoiceRoute.ONLINE)
            }
        }

        fun open(context: Context, route: VoiceRoute): Ears = forTests?.invoke(route) ?: AndroidEars(context, route)

        /** Minta HP mengunduh bahasa untuk pengenal di HP. Yang diunduh datanya saja; tidak ada suara yang dikirim. */
        fun download(context: Context, language: String): Boolean {
            if (Build.VERSION.SDK_INT < 33) return false
            return runCatching {
                val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                val intent = intent(language, VoiceRoute.DEVICE)
                if (Build.VERSION.SDK_INT >= 34) r.triggerModelDownload(intent, context.mainExecutor, object : ModelDownloadListener {
                    override fun onProgress(completedPercent: Int) = Unit
                    override fun onSuccess() { runCatching { r.destroy() } }
                    override fun onScheduled() { runCatching { r.destroy() } }
                    override fun onError(error: Int) { runCatching { r.destroy() } }
                }) else { r.triggerModelDownload(intent); r.destroy() }
            }.isSuccess
        }

        internal fun intent(language: String, route: VoiceRoute): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Di jalur internet pun dicoba tanpa internet dulu; HP yang menentukan.
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_500L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2_000L)
    }
}

private class AndroidEars(private val context: Context, private val route: VoiceRoute) : Ears {
    private var recognizer: SpeechRecognizer? = null

    private fun create(): SpeechRecognizer =
        if (route == VoiceRoute.DEVICE && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)

    override fun start(language: String, listener: HearListener) {
        val r = recognizer ?: runCatching { create() }.getOrNull()?.also { recognizer = it } ?: return listener.problem(HearProblem.OTHER)
        r.setRecognitionListener(object : RecognitionListener {
            private var done = false
            private fun text(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) { if (!done) listener.level(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) { if (!done) text(partialResults).takeIf { it.isNotBlank() }?.let(listener::partial) }
            override fun onResults(results: Bundle?) { if (!done) { done = true; text(results).let { if (it.isBlank()) listener.problem(HearProblem.SILENCE) else listener.final(it) } } }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onError(error: Int) {
                if (done) return
                done = true
                // Setelah galat, sebagian HP tidak mau mendengar lagi dengan pengenal yang sama.
                destroy()
                listener.problem(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> HearProblem.SILENCE
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, 11 -> HearProblem.NETWORK
                        12, 13 -> HearProblem.LANGUAGE
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> HearProblem.PERMISSION
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> HearProblem.BUSY
                        else -> HearProblem.OTHER
                    }
                )
            }
        })
        runCatching { r.startListening(Ears.intent(language, route)) }.onFailure { destroy(); listener.problem(HearProblem.OTHER) }
    }

    override fun stop() { runCatching { recognizer?.stopListening() } }

    override fun destroy() {
        val r = recognizer ?: return
        recognizer = null
        runCatching { r.setRecognitionListener(null) }
        runCatching { r.cancel() }
        runCatching { r.destroy() }
    }
}
