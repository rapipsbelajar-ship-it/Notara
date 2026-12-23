package com.notara.app.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import com.notara.app.data.EditHistory
import com.notara.app.data.InkDoc
import com.notara.app.data.InkItem
import com.notara.app.data.LineAttr
import com.notara.app.data.LineKind
import com.notara.app.data.RichStyle
import com.notara.app.data.RichText

/**
 * v2.8: keadaan halaman catatan yang sedang dibuka: tulisan ([rich]), coretan & stiker
 * ([ink]), pilihan teks, dan riwayat urungkan/ulangi. Tampilan teksnya ada di
 * [RichEditText]; semua perubahan (ketikan, tombol format, coretan) lewat sini.
 */
@Stable
class NoteEditorState(markdown: String, ink: InkDoc = InkDoc.EMPTY, val private: Boolean = false) {

    data class Snapshot(val rich: RichText, val ink: InkDoc, val start: Int, val end: Int)

    var rich by mutableStateOf(RichText.parse(markdown))
        private set
    var ink by mutableStateOf(ink)
        private set
    /** Isi saat dibuka: selama belum disunting, yang disimpan persis teks aslinya. */
    @Volatile private var opened: Pair<String, RichText> = markdown to rich

    var selStart by mutableIntStateOf(rich.text.length)
        private set
    var selEnd by mutableIntStateOf(rich.text.length)
        private set

    /** Gaya untuk huruf berikutnya bila tombol format ditekan tanpa memilih teks. */
    var pending by mutableStateOf<Int?>(null)
        private set
    var focused by mutableStateOf(false)
        internal set

    /** Naik setiap tata letak teks berubah (coretan & stiker digambar ulang). */
    var layoutTick by mutableIntStateOf(0)
        internal set

    private val history = EditHistory<Snapshot>(
        limit = 300, weight = { it.rich.text.length * 2 + it.rich.lines.size * 4 + it.ink.items.size * 8 + 256 }, maxWeight = 12_000_000
    )
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    internal var view: RichEditText? = null

    /** Perubahan di luar mode ketik (mis. centang diketuk saat membaca) yang perlu segera disimpan. */
    var onTouchChange: () -> Unit = {}

    fun snapshot() = Snapshot(rich, ink, selStart, selEnd)

    /** Isi untuk disimpan. Selama belum disunting, persis teks aslinya. */
    fun markdown(): String = markdownOf(rich)

    /** Seperti [markdown], untuk isi yang ditangkap sebelumnya; aman dijalankan di luar thread layar. */
    fun markdownOf(rich: RichText): String {
        val (source, parsed) = opened
        if (rich === parsed || rich == parsed) return source
        // Baris kosong polos di akhir dibuang; baris daftar kosong dipertahankan.
        var text = rich
        while (text.lines.size > 1 && text.lines.last().kind == LineKind.TEXT && text.text.substring(text.text.lastIndexOf('\n') + 1).isBlank()) {
            text = text.replace(text.text.lastIndexOf('\n'), text.text.length - text.text.lastIndexOf('\n'), "").text
        }
        return text.toMarkdown()
    }

    val isEmpty: Boolean get() = rich.isBlank && ink.isEmpty

    /** Ganti seluruh isi (data baru dari luar editor). Riwayat dimulai lagi. */
    fun load(markdown: String, ink: InkDoc) {
        val caret = selStart
        val first = rich.isBlank
        rich = RichText.parse(markdown)
        opened = markdown to rich
        this.ink = ink
        pending = null
        history.clear()
        refreshHistory()
        selStart = if (first) rich.text.length else caret.coerceIn(0, rich.text.length)
        selEnd = selStart
        view?.render()
    }

    // ------------------------------------------------------------ perubahan

    /** Terapkan perubahan sebagai satu langkah urungkan ([group] sama & beruntun = digabung). */
    internal fun commit(before: Snapshot, rich: RichText, ink: InkDoc, group: String?) {
        if (rich === before.rich && ink === before.ink) return
        history.record(before, group, android.os.SystemClock.uptimeMillis())
        this.rich = rich
        this.ink = ink
        refreshHistory()
    }

    private fun refreshHistory() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    internal fun selection(start: Int, end: Int, jumped: Boolean) {
        selStart = start.coerceIn(0, rich.text.length)
        selEnd = end.coerceIn(0, rich.text.length)
        if (jumped) {
            pending = null
            history.breakGroup()
        }
    }

    internal fun usePending(): Int? = pending.also { pending = null }

    fun undo() = history.undo(snapshot())?.let(::restore)
    fun redo() = history.redo(snapshot())?.let(::restore)

    private fun restore(s: Snapshot) {
        rich = s.rich
        ink = s.ink
        selStart = s.start.coerceIn(0, rich.text.length)
        selEnd = s.end.coerceIn(0, rich.text.length)
        pending = null
        refreshHistory()
        view?.render()
    }

    /** Ubah isi dari tombol/menu lalu tampilkan. */
    fun change(next: RichText, start: Int = selStart, end: Int = selEnd, ink: InkDoc = this.ink) {
        if (next == rich && ink === this.ink) return
        commit(snapshot(), next, ink, null)
        selStart = start.coerceIn(0, next.text.length)
        selEnd = end.coerceIn(0, next.text.length)
        view?.render()
    }

    fun changeInk(next: InkDoc) {
        if (next !== ink) commit(snapshot(), rich, next, null)
    }

    /** Tambah goresan atau stiker; ukuran huruf halaman ikut dicatat supaya letaknya tetap pas. */
    fun addInk(item: InkItem) = changeInk(ink.plus(item, textScale))

    /** Ukuran huruf di layar ini (persen dari ukuran dasar). */
    internal var textScale: Int = 100

    /** Selama menghapus coretan: hasil sementara tanpa langkah baru (langkahnya dicatat di awal). */
    internal fun previewInk(next: InkDoc) { ink = next }

    // ------------------------------------------------------------ format

    private val lineRange: IntRange get() = rich.lineAt(minOf(selStart, selEnd))..rich.lineAt(maxOf(selStart, selEnd))

    /** Gaya yang sedang aktif di kursor/pilihan (menyalakan tombolnya). */
    val activeStyle: Int
        get() {
            val a = minOf(selStart, selEnd)
            val b = maxOf(selStart, selEnd)
            if (a == b) return pending ?: rich.styleBefore(a)
            return listOf(RichStyle.BOLD, RichStyle.ITALIC, RichStyle.STRIKE, RichStyle.CODE).filter { rich.hasStyle(a, b, it) }.sum()
        }

    val activeKind: LineKind get() = rich.lines[rich.lineAt(minOf(selStart, selEnd))].kind

    fun toggleStyle(bit: Int) {
        val a = minOf(selStart, selEnd)
        val b = maxOf(selStart, selEnd)
        if (a == b) pending = (pending ?: rich.styleBefore(a)) xor bit
        else change(rich.setStyle(a, b, bit, !rich.hasStyle(a, b, bit)))
    }

    fun toggleKind(kind: LineKind) {
        val range = lineRange
        val same = range.all { i -> rich.lines[i].kind.let { it == kind || (kind.isCheck && it.isCheck) } }
        change(rich.withLines(range) { if (same) LineAttr() else LineAttr(kind, if (kind.isHeading || it.kind.isHeading) 0 else it.indent) })
    }

    /** Jadikan baris terpilih [kind]; bila sudah begitu, kembali jadi teks biasa. */
    fun setKind(kind: LineKind) = change(rich.withLines(lineRange) { LineAttr(if (activeKind == kind) LineKind.TEXT else kind) })

    /** Geser baris daftar ke dalam ([by] > 0) atau ke luar. */
    fun indent(by: Int) = change(rich.withLines(lineRange) {
        if (it.kind == LineKind.TEXT || it.kind.isHeading) it else it.copy(indent = (it.indent + by).coerceIn(0, 8))
    })

    /** Tombol judul: besar, sedang, lalu kembali biasa. */
    fun cycleHeading() {
        val next = when (activeKind) {
            LineKind.H1 -> LineKind.H2
            LineKind.H2, LineKind.H3 -> LineKind.TEXT
            else -> LineKind.H1
        }
        change(rich.withLines(lineRange) { LineAttr(next) })
    }

    fun toggleCheck(line: Int) {
        val kind = rich.lines.getOrNull(line)?.kind ?: return
        if (!kind.isCheck) return
        change(rich.withLines(line..line) { it.copy(kind = if (kind == LineKind.DONE) LineKind.CHECK else LineKind.DONE) })
        onTouchChange()
    }

    /** (selesai, jumlah) baris centang. */
    val progress: Pair<Int, Int> get() = rich.lines.count { it.kind == LineKind.DONE } to rich.lines.count { it.kind.isCheck }

    fun uncheckAll() {
        change(rich.withLines(rich.lines.indices) { if (it.kind == LineKind.DONE) it.copy(kind = LineKind.CHECK) else it })
        onTouchChange()
    }

    /** Yang sudah dicentang turun ke akhir kelompoknya; coretannya ikut barisnya. */
    fun checkedToBottom() {
        val order = ArrayList<Int>()
        var i = 0
        while (i < rich.lines.size) {
            if (!rich.lines[i].kind.isCheck) { order += i++; continue }
            val from = i
            while (i < rich.lines.size && rich.lines[i].kind.isCheck) i++
            order += (from until i).filter { rich.lines[it].kind == LineKind.CHECK }
            order += (from until i).filter { rich.lines[it].kind == LineKind.DONE }
        }
        if (order == rich.lines.indices.toList()) return
        val starts = rich.starts()
        fun end(l: Int) = if (l + 1 < starts.size) starts[l + 1] - 1 else rich.text.length
        val text = StringBuilder()
        val styles = java.io.ByteArrayOutputStream()
        order.forEachIndexed { n, l ->
            if (n > 0) { text.append('\n'); styles.write(0) }
            text.append(rich.text, starts[l], end(l))
            styles.write(rich.styles, starts[l], end(l) - starts[l])
        }
        change(RichText(text.toString(), styles.toByteArray(), order.map { rich.lines[it] }), 0, 0, ink.reordered(order))
        onTouchChange()
    }

    // ------------------------------------------------------------ letak baris

    private var startsFor: RichText? = null
    private var startsCache = IntArray(1)
    internal fun starts(): IntArray {
        if (startsFor !== rich) { startsCache = rich.starts(); startsFor = rich }
        return startsCache
    }

    /** Atas baris [para] (px dari atas kotak teks). */
    fun paraTop(para: Int): Float {
        val s = starts()
        return view?.offsetTop(s[para.coerceIn(0, s.size - 1)]) ?: 0f
    }

    /** Baris catatan pada ketinggian [y] (px dari atas kotak teks). */
    fun paraAt(y: Float): Int = view?.offsetAt(y)?.let { rich.lineAt(it) } ?: 0

    companion object {
        /** Isi sangat panjang tidak dititipkan ke state layar (dibaca lagi dari database). */
        val Saver: Saver<NoteEditorState, Any> = Saver(
            save = { s ->
                val md = s.markdown()
                val ink = s.ink.encode()
                if (md.length + ink.length > 60_000) null else arrayListOf(md, ink, s.private.toString())
            },
            restore = { v ->
                val l = v as List<*>
                NoteEditorState(l[0] as String, InkDoc.decode(l[1] as String), l[2] == "true")
            }
        )
    }
}
