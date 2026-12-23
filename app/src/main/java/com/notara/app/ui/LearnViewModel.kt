package com.notara.app.ui

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notara.app.CrashReporter
import com.notara.app.MainActivity
import com.notara.app.data.CardMath
import com.notara.app.data.Flashcard
import com.notara.app.data.InkDoc
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.data.Note
import com.notara.app.data.NotaraRepository
import com.notara.app.data.PaperTone
import com.notara.app.data.PdfDoc
import com.notara.app.data.Subject
import com.notara.app.features.Extras
import com.notara.app.media.JpegPdf
import com.notara.app.media.PdfStore
import com.notara.app.media.PhotoReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/** v3.0: kartu hafalan dan dokumen PDF. */
class LearnViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = NotaraRepository.get(app)
    private val book = repo.book

    private fun <T> state(flow: Flow<T>, initial: T): StateFlow<T> = flow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
    /** Null = belum terbaca. */
    val cards: StateFlow<List<Flashcard>?> = state(book.cards, null)
    val docs: StateFlow<List<PdfDoc>?> = state(book.docs, null)
    val subjects: StateFlow<List<Subject>> = state(repo.subjects, emptyList())

    fun say(text: String) { repo.messages.tryEmit(text) }
    private fun safe(message: String, block: suspend () -> Unit) = viewModelScope.launch(NonCancellable) {
        runCatching { block() }.onFailure { CrashReporter.logError(getApplication(), message, it); say(it.message?.takeIf { _ -> it is IllegalStateException } ?: message) }
    }

    // ------------------------------------------------------------ kartu

    fun saveCard(card: Flashcard) = safe("Kartu gagal disimpan") { book.saveCard(card) }
    fun saveCards(cards: List<Flashcard>) = safe("Kartu gagal disimpan") {
        book.saveCards(cards)
        say((if (cards.size == 1) "Kartu disimpan" else "${cards.size} kartu disimpan") + " di Belajar")
        showStudy()
    }
    /** Bagian Belajar dinyalakan begitu ada isinya, supaya kartu dan PDF-nya bisa ditemukan lagi. */
    private fun showStudy() { val app = getApplication<Application>(); if (!Extras.study(app)) Extras.setStudy(app, true) }
    fun deleteCard(card: Flashcard) = safe("Kartu gagal dihapus") { book.deleteCard(card.id) }

    /** Sesi ulangan yang sedang berjalan. Kartu yang lupa ditanyakan sekali lagi di akhir. */
    class Review(val total: Int, val practice: Boolean, start: List<Flashcard>) {
        var queue by mutableStateOf(start)
        var remembered by mutableStateOf(0)
        var forgotten by mutableStateOf(emptySet<Long>())
        val card: Flashcard? get() = queue.firstOrNull()
    }

    var review by mutableStateOf<Review?>(null)
        private set

    fun startReview(all: List<Flashcard>, now: Long = System.currentTimeMillis()) {
        val due = CardMath.due(all, now)
        // Tidak ada yang jatuh tempo: latihan bebas, jadwalnya tidak ikut mundur.
        val list = due.ifEmpty { all.shuffled() }.take(MAX_REVIEW)
        if (list.isNotEmpty()) review = Review(list.size, due.isEmpty(), list)
    }

    fun answer(remembered: Boolean) {
        val r = review ?: return
        val card = r.card ?: return
        val first = card.id !in r.forgotten
        val next = CardMath.answer(card, remembered, System.currentTimeMillis())
        if (!r.practice || !remembered) saveCard(next)
        r.queue = r.queue.drop(1) + if (remembered) emptyList() else listOf(next)
        if (remembered) { if (first) r.remembered++ } else r.forgotten = r.forgotten + card.id
    }

    fun closeReview() { review = null }

    // ------------------------------------------------------------ PDF

    /** Dokumen yang sedang dibaca; tetap ada saat layar diputar. */
    class Reading(val doc: PdfDoc, val pages: PdfPageState, internal val file: File)

    var reading by mutableStateOf<Reading?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    /** Berapa bagian PDF yang sudah diekspor; null = tidak sedang mengekspor. */
    var exporting by mutableStateOf<Float?>(null)
        private set
    var importing by mutableStateOf(false)
        private set

    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inkLock = Mutex()
    private val waiting = LinkedHashMap<Pair<Long, Int>, InkDoc>()

    fun open(id: Long) {
        if (reading?.doc?.id == id) return
        close()
        problem = null
        viewModelScope.launch {
            runCatching {
                val doc = book.doc(id) ?: error("PDF ini sudah tidak ada")
                val ink = book.pdfInk(id)
                val file = withContext(Dispatchers.IO) { PdfStore.open(getApplication(), doc) }
                try {
                    val images = PdfImages(withContext(Dispatchers.IO) { PdfStore.pages(file) })
                    val (w, h) = images.size(0)
                    reading = Reading(doc, PdfPageState(images, doc.lastPage, ink, h.toFloat() / w) { page, d -> keepInk(id, page, d) }, file)
                } catch (e: Throwable) { file.delete(); throw e }
                book.updateDoc(doc.copy(openedAt = System.currentTimeMillis()))
            }.onFailure {
                CrashReporter.logError(getApplication(), "PDF gagal dibuka", it)
                problem = (it as? IllegalStateException)?.message ?: "PDF ini tidak bisa dibuka"
            }
        }
    }

    /** Coretan halaman disimpan berurutan; yang lebih baru menggantikan yang masih antre. */
    private fun keepInk(doc: Long, page: Int, ink: InkDoc) {
        synchronized(waiting) { waiting[doc to page] = ink }
        io.launch { drainInk() }
    }

    private suspend fun drainInk() = inkLock.withLock {
        while (true) {
            val (key, ink) = synchronized(waiting) { waiting.entries.firstOrNull()?.toPair()?.also { waiting.remove(it.first) } } ?: return@withLock
            runCatching { book.savePdfInk(key.first, key.second, ink) }.onFailure { CrashReporter.logError(getApplication(), "Coretan PDF gagal disimpan", it); say("Coretan di PDF gagal disimpan") }
        }
    }

    fun keepPage() {
        val r = reading ?: return
        val page = r.pages.page
        io.launch { runCatching { book.doc(r.doc.id)?.let { if (it.lastPage != page) book.updateDoc(it.copy(lastPage = page)) } } }
    }

    fun close() {
        val r = reading ?: return
        keepPage()
        reading = null
        io.launch { drainInk(); r.pages.images.close(); r.file.delete() }
    }

    override fun onCleared() = close()

    fun import(uri: Uri, onDone: (Long) -> Unit) {
        if (importing) return
        importing = true
        viewModelScope.launch {
            runCatching { book.importPdf(uri).also { showStudy() } }.onSuccess(onDone).onFailure {
                CrashReporter.logError(getApplication(), "PDF gagal ditambahkan", it)
                say((it as? IllegalStateException)?.message ?: "PDF gagal ditambahkan")
            }
            importing = false
        }
    }

    fun update(id: Long, change: (PdfDoc) -> PdfDoc) = safe("PDF gagal diperbarui") {
        val next = book.doc(id)?.let(change) ?: return@safe
        book.updateDoc(next)
    }
    fun delete(doc: PdfDoc) { if (reading?.doc?.id == doc.id) close(); safe("PDF gagal dihapus") { book.deleteDoc(doc) } }

    /** Catatan baru untuk dibuka berdampingan dengan dokumen ini. */
    fun pairNew(doc: PdfDoc, onReady: (Long) -> Unit) = viewModelScope.launch {
        runCatching {
            val id = repo.saveNote(Note(title = doc.title, content = ""))
            book.doc(doc.id)?.let { book.updateDoc(it.copy(noteId = id)) }
            id
        }.onSuccess(onReady).onFailure { CrashReporter.logError(getApplication(), "Catatan pasangan gagal dibuat", it); say("Catatannya gagal dibuat") }
    }

    suspend fun readPage(index: Int): String {
        val images = reading?.pages?.images ?: return ""
        val bitmap = images.once(index, 1600)
        return try { PhotoReader.read(bitmap) } finally { bitmap.recycle() }
    }

    /** Bagikan PDF aslinya, atau salinan yang coretannya sudah menyatu dengan halamannya. */
    fun share(context: Context, inked: Boolean) {
        val r = reading ?: return
        if (exporting != null) return
        exporting = 0f
        viewModelScope.launch {
            runCatching {
                val name = NoteExport.fileName(r.doc.title)
                val file = withContext(Dispatchers.IO) {
                    if (!inked) PdfStore.shareCopy(getApplication(), r.doc, name)
                    else File(File(context.cacheDir, "shared/${System.currentTimeMillis()}").apply { mkdirs() }, "$name (dengan coretan).pdf").also { f ->
                        writeInked(r.pages, f) { exporting = it }
                    }
                }
                val uri = FileProvider.getUriForFile(context, MainActivity.FILE_AUTHORITY, file)
                val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, r.doc.title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(null, uri)
                context.startActivity(Intent.createChooser(send, "Bagikan PDF"))
            }.onFailure { CrashReporter.logError(getApplication(), "PDF gagal dibagikan", it); say("PDF gagal dibagikan") }
            exporting = null
        }
    }

    companion object {
        const val MAX_REVIEW = 60

        /** Setiap halaman digambar ulang bersama coretannya, satu per satu, langsung ke [to]. */
        internal suspend fun writeInked(pages: PdfPageState, to: File, onProgress: (Float) -> Unit) {
            val colors = paperColors(PaperTone.WHITE, notaraColors(false, 0), 0)
            JpegPdf(to.outputStream()).use { pdf ->
                for (i in 0 until pages.count) {
                    val (w, h) = pages.images.size(i)
                    val bitmap = pages.images.once(i, JpegPdf.exportWidth(w))
                    val ink = pages.ink(i)
                    if (!ink.isEmpty) stamp(bitmap, ink, colors)
                    val jpeg = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 86, it) }.toByteArray()
                    pdf.page(jpeg, bitmap.width, bitmap.height, w, h)
                    bitmap.recycle()
                    onProgress((i + 1f) / pages.count)
                }
            }
        }

        private fun stamp(bitmap: Bitmap, ink: InkDoc, c: com.notara.app.ui.kit.NotaraColors) {
            val canvas = androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap())
            val k = bitmap.width.toFloat() / PDF_UNITS
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(bitmap.width.toFloat(), bitmap.height.toFloat())) {
                val strokes = ink.items.filterIsInstance<InkStroke>()
                (strokes.filter { it.tool == InkTool.HIGHLIGHT } + strokes.filter { it.tool != InkTool.HIGHLIGHT }).forEach { inkStroke(it, InkPaths.build(it, k), k, c) }
            }
        }
    }
}
