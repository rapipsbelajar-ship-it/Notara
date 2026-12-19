package com.notara.app.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import com.notara.app.CrashReporter
import com.notara.app.data.VoiceNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** v2.0: perekam suara sederhana (AAC 64 kbps, .m4a) ke file sementara di cache. */
class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    var file: File? = null
        private set
    private var startedAt = 0L

    val isRecording: Boolean get() = recorder != null

    fun start(): File {
        check(recorder == null) { "Sedang merekam" }
        val target = VoiceStore.newRecordingFile(context)
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setAudioChannels(1)
            r.setMaxDuration(VoiceStore.MAX_DURATION_MS)
            r.setOutputFile(target.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            runCatching { r.release() }
            target.delete()
            throw e
        }
        recorder = r
        file = target
        startedAt = System.currentTimeMillis()
        return target
    }

    fun elapsedMs(): Long = if (recorder == null) 0L else System.currentTimeMillis() - startedAt

    /** Kekuatan suara 0..1 untuk animasi. */
    fun level(): Float = runCatching { (recorder?.maxAmplitude ?: 0) / 32767f }.getOrDefault(0f).coerceIn(0f, 1f)

    /** Berhenti & kembalikan (file, durasi) atau null bila rekaman gagal / terlalu pendek. */
    fun stop(): Pair<File, Long>? {
        val r = recorder ?: return null
        val f = file
        val duration = elapsedMs()
        recorder = null
        file = null
        val ok = runCatching { r.stop() }
            .onFailure { CrashReporter.logError(context, "Rekaman gagal dihentikan", it) }
            .isSuccess
        runCatching { r.release() }
        if (!ok || f == null || !f.exists() || f.length() == 0L) {
            f?.delete()
            return null
        }
        return f to duration
    }

    fun cancel() {
        val r = recorder ?: return
        recorder = null
        runCatching { r.stop() }
        runCatching { r.release() }
        file?.delete()
        file = null
    }
}

/** v2.0: pemutar rekaman catatan (satu rekaman diputar sekaligus). */
object VoicePlayer {

    data class State(val voiceId: Long = 0L, val playing: Boolean = false, val positionMs: Int = 0, val durationMs: Int = 0)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var tempFile: File? = null

    fun toggle(context: Context, voice: VoiceNote) {
        val current = _state.value
        val p = player
        if (current.voiceId == voice.id && p != null) {
            runCatching {
                if (p.isPlaying) p.pause() else p.start()
                _state.value = current.copy(playing = p.isPlaying)
            }
            return
        }
        stop(context)
        runCatching {
            val f = VoiceStore.decryptForPlayback(context, voice.fileName)
            tempFile = f
            val mp = MediaPlayer()
            mp.setDataSource(f.absolutePath)
            mp.setOnCompletionListener { stop(context) }
            mp.prepare()
            mp.start()
            player = mp
            _state.value = State(voice.id, true, 0, mp.duration.coerceAtLeast(0))
        }.onFailure {
            CrashReporter.logError(context, "Rekaman gagal diputar", it)
            stop(context)
            throw it
        }
    }

    /** Dipanggil berkala dari UI untuk memperbarui posisi. */
    fun tick() {
        val p = player ?: return
        runCatching { _state.value = _state.value.copy(positionMs = p.currentPosition, playing = p.isPlaying) }
    }

    fun stop(context: Context) {
        player?.let { runCatching { it.stop() }; runCatching { it.release() } }
        player = null
        tempFile?.delete()
        tempFile = null
        VoiceStore.cleanupPlayback(context)
        _state.value = State()
    }
}
