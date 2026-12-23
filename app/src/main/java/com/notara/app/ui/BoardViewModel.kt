package com.notara.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.data.BoardMath
import com.notara.app.data.NotaraRepository
import com.notara.app.data.NoteAttachment
import com.notara.app.data.StudyMath
import com.notara.app.media.AttachmentStore
import com.notara.app.media.BoardScanner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Foto papan tulis dari kamera ([file]), galeri ([uri]), atau foto yang sudah ada di catatan ([photo]). */
class BoardRequest(val noteId: Long, val file: File? = null, val uri: Uri? = null, val photo: NoteAttachment? = null)

/** v3.2: satu foto papan tulis yang sedang diluruskan. Bertahan saat layar diputar. */
class BoardViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)

    enum class Stage { READING, CORNERS, RESULT }

    /** Null = tidak ada foto yang dibuka. */
    var stage by mutableStateOf<Stage?>(null)
        private set
    /** 0 = catatannya dipilih di layar hasil, menurut pelajarannya. */
    var noteId = 0L
        private set
    var photo by mutableStateOf<ImageBitmap?>(null)
        private set
    var quad by mutableStateOf(BoardMath.Quad.inset(0.08f))
    /** Sudutnya ditemukan sendiri oleh Notara. */
    var found by mutableStateOf(false)
        private set
    var look by mutableStateOf(BoardMath.Look.CLEAR)
        private set
    var result by mutableStateOf<ImageBitmap?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var subjectId by mutableStateOf<Long?>(null)

    private var source: Bitmap? = null
    private var straight: Bitmap? = null
    private var shown: Bitmap? = null
    private var work: Job? = null

    fun open(r: BoardRequest) = start(r.noteId) {
        r.file ?: r.uri?.let { AttachmentStore.copyToInternal(getApplication(), it) } ?: AttachmentStore.exportForShare(getApplication(), r.photo!!.fileName)
    }

    private fun start(note: Long, read: () -> File) {
        close()
        noteId = note
        stage = Stage.READING
        work = viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val file = read()
                    try { BoardScanner.load(file) } finally { file.delete() }
                }
            }.onSuccess { b ->
                source = b
                photo = b.asImageBitmap()
                val guess = withContext(Dispatchers.Default) { runCatching { BoardScanner.detect(b) }.getOrNull() }
                found = guess != null
                quad = guess ?: BoardMath.Quad.inset(0.08f)
                if (note == 0L) subjectId = currentSubject()
                stage = Stage.CORNERS
            }.onFailure {
                if (it is CancellationException) throw it
                CrashReporter.logError(getApplication(), "Foto papan tulis gagal dibuka", it)
                repo.messages.tryEmit("Foto papan gagal dibuka: " + AttachmentStore.friendlyError(it))
                close()
            }
        }
    }

    /** Pelajaran yang sedang berlangsung, atau yang selesai kurang dari sejam lalu. */
    private suspend fun currentSubject(): Long? {
        val now = System.currentTimeMillis()
        val minute = StudyMath.minuteOfDay(now)
        val today = StudyMath.slotsOn(withContext(Dispatchers.IO) { repo.classSlots.first() }, StudyMath.dayOfWeek(now))
        return (today.lastOrNull { minute in it.startMinute until it.endMinute } ?: today.lastOrNull { minute - it.endMinute in 0..60 })?.subjectId
    }

    fun straighten() = process("Foto papan gagal diluruskan") {
        val b = source ?: return@process
        val next = BoardScanner.straighten(b, quad)
        straight = next
        render(next)
        stage = Stage.RESULT
    }

    fun show(next: BoardMath.Look) {
        if (next == look) return
        look = next
        process("Tampilan papan gagal diubah") { straight?.let { render(it) } }
    }

    private suspend fun render(board: Bitmap) {
        val next = withContext(Dispatchers.Default) { BoardScanner.clean(board, look) }
        shown = next
        withContext(Dispatchers.Main) { result = next.asImageBitmap() }
    }

    fun back() { stage = Stage.CORNERS; result = null }

    private fun process(failure: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        work = viewModelScope.launch {
            runCatching { withContext(Dispatchers.Default) { block() } }.onFailure {
                if (it is CancellationException) throw it
                CrashReporter.logError(getApplication(), failure, it)
                repo.messages.tryEmit(if (it is OutOfMemoryError) "Fotonya terlalu besar untuk memori HP" else failure)
            }
            busy = false
        }
    }

    /** Simpan ke catatan. [onSaved] menerima catatan yang perlu dibuka, atau null bila catatannya memang sedang terbuka. */
    fun save(onSaved: (Long?) -> Unit) {
        val board = shown ?: return
        if (busy) return
        busy = true
        val target = noteId
        viewModelScope.launch(NonCancellable) {
            runCatching {
                val file = withContext(Dispatchers.IO) { BoardScanner.write(getApplication(), board) }
                try { if (target != 0L) { repo.addAttachmentFromFile(target, file); null } else repo.school.addBoard(subjectId, file) } finally { file.delete() }
            }.onSuccess { id -> busy = false; close(); onSaved(id) }.onFailure {
                CrashReporter.logError(getApplication(), "Foto papan gagal disimpan", it)
                repo.messages.tryEmit("Foto papan gagal disimpan, coba lagi")
                busy = false
            }
        }
    }

    fun close() {
        work?.cancel()
        stage = null
        photo = null
        result = null
        busy = false
        // Gambarnya mungkin masih digambar satu bingkai lagi, jadi dilepas saja, tidak di-recycle.
        source = null
        straight = null
        shown = null
        look = BoardMath.Look.CLEAR
    }
}
