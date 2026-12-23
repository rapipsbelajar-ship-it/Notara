package com.notara.app.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import com.notara.app.data.CharLook
import com.notara.app.data.EditHistory
import com.notara.app.data.InkDoc
import com.notara.app.data.InkItem
import com.notara.app.data.LineAttr
import com.notara.app.data.LineKind
import com.notara.app.data.InkObject
import com.notara.app.data.NoteFormat
import com.notara.app.data.NoteSheet
import com.notara.app.data.ParaLook
import com.notara.app.data.RichStyle
import com.notara.app.data.RichText

/**
 * v2.8: keadaan halaman catatan yang sedang dibuka: tulisan ([rich]), coretan & stiker
 * ([ink]), pilihan teks, dan riwayat urungkan/ulangi. Tampilan teksnya ada di
 * [RichEditText]; semua perubahan (ketikan, tombol format, coretan) lewat sini.
 */
@Stable
class NoteEditorState(markdown: String, ink: InkDoc = InkDoc.EMPTY, val private: Boolean = false, format: String = "") {

    data class Snapshot(val rich: RichText, val ink: InkDoc, val sheet: NoteSheet, val start: Int, val end: Int)

    private class Opened(val markdown: String, val format: String, val rich: RichText, val sheet: NoteSheet)

    /** Isi saat dibuka: selama belum disunting, yang disimpan persis teks aslinya. */
    @Volatile private var opened: Opened = open(markdown, format)

    var rich by mutableStateOf(opened.rich)
        private set
    var ink by mutableStateOf(ink)
        private set
    /** Huruf dasar dan kertas halaman ini. */
    var sheet by mutableStateOf(opened.sheet)
        private set

    private fun open(markdown: String, format: String): Opened {
        val (rich, sheet) = NoteFormat.decode(format, RichText.parse(markdown))
        return Opened(markdown, format, rich, sheet)
    }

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
        limit = 300, weight = { it.rich.text.length * 6 + it.rich.lines.size * 4 + it.ink.items.size * 8 + 256 }, maxWeight = 12_000_000
    )
    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    internal var view: RichEditText? = null

    /** Perubahan di luar mode ketik (mis. centang diketuk saat membaca) yang perlu segera disimpan. */
    var onTouchChange: () -> Unit = {}

    fun snapshot() = Snapshot(rich, ink, sheet, selStart, selEnd)

    // ------------------------------------------------------------ mencoba huruf

    /** Yang terkena huruf pilihan. */
    enum class FontScope { SELECTION, WHOLE, NEXT }
    data class FontTrial(val key: String, val scope: FontScope)

    /**
     * v3.2: huruf yang sedang dicoba. Hanya tampilan: tidak ikut disimpan dan tidak masuk riwayat
     * urungkan sampai [applyFont]. Mengetik atau mengurungkan sesuatu mengakhiri percobaannya.
     */
    var trial by mutableStateOf<FontTrial?>(null)
        private set
    /** Huruf yang baru saja diterapkan, untuk tandanya di panel huruf. */
    var applied by mutableStateOf<FontTrial?>(null)
        private set
    private var preview: RichText? = null

    /** Isi dengan huruf yang sedang dicoba; teks dan barisnya selalu sama dengan [rich]. */
    internal val shown: RichText get() = preview ?: rich
    val shownSheet: NoteSheet get() = trial?.takeIf { it.scope == FontScope.WHOLE }?.let { sheet.copy(base = sheet.base.copy(font = it.key)) } ?: sheet

    /** Tanpa teks terpilih, huruf untuk "teks terpilih" berlaku mulai ketikan berikutnya. */
    fun tryFont(key: String, scope: FontScope = if (selStart != selEnd) FontScope.SELECTION else FontScope.WHOLE) {
        val real = if (scope == FontScope.SELECTION && selStart == selEnd) FontScope.NEXT else scope
        trial = FontTrial(key, real)
        applied = null
        preview = when (real) {
            FontScope.SELECTION -> rich.setLook(minOf(selStart, selEnd), maxOf(selStart, selEnd)) { it.copy(font = if (key == sheet.base.font) "" else key) }
            FontScope.WHOLE -> rich.setLook(0, rich.text.length) { it.copy(font = "") }
            FontScope.NEXT -> null
        }
        view?.render()
    }

    /** Jadikan huruf yang dicoba isi catatan, sebagai satu langkah urungkan. */
    fun applyFont(): FontTrial? {
        val t = trial ?: return null
        val next = preview ?: rich
        trial = null
        preview = null
        when (t.scope) {
            FontScope.SELECTION -> change(next)
            FontScope.WHOLE -> { pending = null; change(next, sheet = sheet.copy(base = sheet.base.copy(font = t.key))) }
            FontScope.NEXT -> setLook { it.copy(font = if (t.key == sheet.base.font) "" else t.key) }
        }
        applied = t
        return t
    }

    /** Kembali ke huruf semula. Benar bila memang ada yang sedang dicoba. */
    fun dropFont(): Boolean {
        applied = null
        if (trial == null) return false
        trial = null
        preview = null
        view?.render()
        return true
    }

    /** Isinya berubah dari arah lain: percobaan huruf selesai, tampilannya menyusul. */
    private fun endTrial() {
        applied = null
        if (trial == null) return
        trial = null
        preview = null
        view?.let { v -> v.post { v.render() } }
    }

    /** Isi untuk disimpan. Selama belum disunting, persis teks aslinya. */
    fun markdown(): String = markdownOf(rich)

    /** Seperti [markdown], untuk isi yang ditangkap sebelumnya; aman dijalankan di luar thread layar. */
    fun markdownOf(rich: RichText): String {
        opened.let { if (rich === it.rich || rich == it.rich) return it.markdown }
        // Baris kosong polos di akhir dibuang; baris daftar kosong dipertahankan.
        var text = rich
        while (text.lines.size > 1 && text.lines.last().kind == LineKind.TEXT && text.text.substring(text.text.lastIndexOf('\n') + 1).isBlank()) {
            text = text.replace(text.text.lastIndexOf('\n'), text.text.length - text.text.lastIndexOf('\n'), "").text
        }
        return text.toMarkdown()
    }

    /** Format di luar markdown untuk isi yang ditangkap sebelumnya. */
    fun formatOf(rich: RichText, sheet: NoteSheet): String {
        opened.let { if (sheet == it.sheet && (rich === it.rich || rich == it.rich)) return it.format }
        return NoteFormat.encode(rich, sheet)
    }

    val isEmpty: Boolean get() = rich.isBlank && ink.items.isEmpty()

    /** Ganti seluruh isi (data baru dari luar editor). Riwayat dimulai lagi. */
    fun load(markdown: String, ink: InkDoc, format: String = "") {
        val caret = selStart
        val first = rich.isBlank
        opened = open(markdown, format)
        endTrial()
        rich = opened.rich
        sheet = opened.sheet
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
    internal fun commit(before: Snapshot, rich: RichText, ink: InkDoc, group: String?, sheet: NoteSheet = this.sheet) {
        if (rich === before.rich && ink === before.ink && sheet == before.sheet) return
        endTrial()
        history.record(before, group, android.os.SystemClock.uptimeMillis())
        this.rich = rich
        this.ink = ink
        this.sheet = sheet
        refreshHistory()
    }

    private fun refreshHistory() {
        canUndo = history.canUndo
        canRedo = history.canRedo
    }

    internal fun selection(start: Int, end: Int, jumped: Boolean) {
        val moved = start != selStart || end != selEnd
        selStart = start.coerceIn(0, rich.text.length)
        selEnd = end.coerceIn(0, rich.text.length)
        if (jumped) {
            pending = null
            history.breakGroup()
        }
        // Pilihannya digeser sambil mencoba huruf: yang dicoba ikut pindah.
        val t = trial
        if (moved && t != null && t.scope != FontScope.WHOLE) view?.let { v -> v.post { if (trial === t) tryFont(t.key, FontScope.SELECTION) } }
    }

    internal fun usePending(): Int? = pending.also { pending = null }

    fun undo() = history.undo(snapshot())?.let(::restore)
    fun redo() = history.redo(snapshot())?.let(::restore)

    private fun restore(s: Snapshot) {
        endTrial()
        rich = s.rich
        ink = s.ink
        sheet = s.sheet
        selStart = s.start.coerceIn(0, rich.text.length)
        selEnd = s.end.coerceIn(0, rich.text.length)
        pending = null
        refreshHistory()
        view?.render()
    }

    /** Ubah isi dari tombol/menu lalu tampilkan. */
    fun change(next: RichText, start: Int = selStart, end: Int = selEnd, ink: InkDoc = this.ink, sheet: NoteSheet = this.sheet, group: String? = null) {
        if (next == rich && ink === this.ink && sheet == this.sheet) return
        commit(snapshot(), next, ink, group, sheet)
        selStart = start.coerceIn(0, next.text.length)
        selEnd = end.coerceIn(0, next.text.length)
        view?.render()
    }

    fun changeInk(next: InkDoc, group: String? = null) {
        if (next === ink) return
        commit(snapshot(), rich, next, group)
        view?.syncObjects()
    }

    fun changeSheet(next: NoteSheet, group: String? = null) { if (next != sheet) commit(snapshot(), rich, ink, group, next) }

    /** Foto lama yang belum punya tempat ditata tanpa dihitung sebagai suntingan. */
    internal fun settleInk(next: InkDoc) {
        ink = next
        view?.syncObjects()
    }

    /** Tambah goresan atau stiker; ukuran huruf halaman ikut dicatat supaya letaknya tetap pas. */
    fun addInk(item: InkItem) = changeInk(ink.plus(item, textScale))

    /** Ukuran huruf di layar ini (persen dari ukuran dasar). */
    internal var textScale: Int = 100

    /** Selama menghapus coretan: hasil sementara tanpa langkah baru (langkahnya dicatat di awal). */
    internal fun previewInk(next: InkDoc) {
        ink = next
        view?.syncObjects()
    }

    // ------------------------------------------------------------ gambar, tabel, rumus

    fun insertObject(item: InkObject): InkObject {
        val made = item.copy(id = ink.nextId)
        // Selalu ada baris untuk melanjutkan menulis di bawahnya.
        if (made.inline && made.para == rich.lines.size - 1) {
            val at = rich.text.length
            val more = rich.replace(at, 0, "\n")
            val text = more.text.withLines(rich.lines.size..rich.lines.size) { LineAttr() }
            change(text, at + 1, at + 1, ink.plus(made, textScale))
        } else changeInk(ink.plus(made, textScale))
        return made
    }

    /** Baris tempat benda baru disisipkan: di bawah baris kursor, atau di tempat baris kosongnya. */
    val insertPara: Int
        get() {
            val l = rich.lineAt(selEnd.coerceIn(0, rich.text.length))
            val blank = rich.lines[l].kind == LineKind.TEXT && rich.lineStart(selEnd) == rich.lineEnd(selEnd)
            return if (blank) l - 1 else l
        }

    /** Keluarkan benda dari halaman. Fotonya baru dibuang saat catatan ditutup, jadi masih bisa diurungkan. */
    fun removeObject(item: InkObject) {
        val next = ink.remove(item.id)
        changeInk(if (item.ref != 0L && item.ref !in next.photos) next.without(setOf(item.ref)) else next)
    }

    /** Sisipkan tulisan jadi di baris baru di bawah kursor. */
    fun insertRich(piece: RichText) = insertAt(rich.lineEnd(maxOf(selStart, selEnd)), piece)

    /** v3.2: sisipkan yang diucapkan di kursor (menggantikan teks terpilih), dengan gaya huruf di situ. */
    fun dictate(heard: String) {
        val a = minOf(selStart, selEnd)
        val b = maxOf(selStart, selEnd)
        val text = com.notara.app.speech.SpeechText.next(rich.text.substring(0, a), heard)
        if (text.isEmpty()) return
        val done = rich.replace(a, b - a, text, pending ?: rich.styleBefore(a))
        val keep = pending
        change(done.text, a + text.length, a + text.length, ink.spliced(done.line, done.removedLines, done.insertedLines, done.atLineStart))
        pending = keep
    }

    /** Tambahkan tulisan di akhir halaman, dipisah satu baris kosong dari yang sudah ada. */
    fun append(markdown: String) {
        val now = rich.text
        insertAt(now.length, RichText.parse((if (now.isBlank() || now.endsWith("\n\n")) "" else "\n") + markdown))
    }

    /** Tulis [text] di baris baru di bawah baris [para]. */
    fun insertBelow(para: Int, text: String) {
        val l = para.coerceIn(0, rich.lines.size - 1)
        val starts = rich.starts()
        insertAt(if (l + 1 < starts.size) starts[l + 1] - 1 else rich.text.length, RichText.parse(text))
    }

    private fun insertAt(at: Int, piece: RichText) {
        val empty = rich.lineStart(at) == at && rich.lines[rich.lineAt(at)].kind == LineKind.TEXT
        val first = if (empty) null else rich.replace(at, 0, "\n")
        val base = first?.text?.withLines(first.text.lineAt(at + 1)..first.text.lineAt(at + 1)) { LineAttr() } ?: rich
        val ink1 = if (first == null) ink else ink.spliced(first.line, first.removedLines, first.insertedLines, first.atLineStart)
        val from = if (empty) at else at + 1
        val done = base.insert(from, 0, piece)
        val end = from + piece.text.length
        change(done.text, end, end, ink1.spliced(done.line, done.removedLines, done.insertedLines, done.atLineStart))
    }

    /** Tautkan teks terpilih ke catatan lain; tanpa pilihan, judulnya ditulis di kursor (menggantikan "[["). */
    fun linkNote(title: String, id: Long) {
        val a = minOf(selStart, selEnd)
        if (selStart == selEnd && rich.text.startsWith("[[", a - 2)) {
            val bare = rich.replace(a - 2, 2, "").text
            change(bare, a - 2, a - 2)
        }
        setLink(NoteLinks.to(id), title)
    }

    fun putObject(item: InkObject, group: String? = null) = changeInk(ink.put(item), group)

    // ------------------------------------------------------------ format

    private val lineRange: IntRange get() = rich.lineAt(minOf(selStart, selEnd))..rich.lineAt(maxOf(selStart, selEnd))

    /** Gaya yang sedang aktif di kursor/pilihan (menyalakan tombolnya). */
    val activeStyle: Int
        get() {
            val a = minOf(selStart, selEnd)
            val b = maxOf(selStart, selEnd)
            if (a == b) return pending ?: rich.styleBefore(a)
            return listOf(RichStyle.BOLD, RichStyle.ITALIC, RichStyle.STRIKE, RichStyle.CODE, RichStyle.UNDERLINE).filter { rich.hasStyle(a, b, it) }.sum()
        }

    /** Penampilan huruf di kursor, atau di pilihan bila seragam (null = campur). */
    fun <T> activeLook(pick: (CharLook) -> T): T? {
        val a = minOf(selStart, selEnd)
        val b = maxOf(selStart, selEnd)
        return if (a == b) pick(RichStyle.look(pending ?: rich.styleBefore(a))) else rich.common(a, b, pick) ?: if (rich.text.substring(a, b).isBlank()) pick(CharLook.NONE) else null
    }

    /** Ubah penampilan huruf terpilih, atau huruf yang akan diketik berikutnya. */
    fun setLook(group: String? = null, change: (CharLook) -> CharLook) {
        val a = minOf(selStart, selEnd)
        val b = maxOf(selStart, selEnd)
        if (a == b) {
            val now = pending ?: rich.styleBefore(a)
            pending = RichStyle.withLook(now, change(RichStyle.look(now)))
        } else change(rich.setLook(a, b, change), group = group)
    }

    val activePara: ParaLook get() = rich.lines[rich.lineAt(minOf(selStart, selEnd))].para
    fun setPara(group: String? = null, change: (ParaLook) -> ParaLook) = change(rich.withLines(lineRange) { it.copy(para = change(it.para)) }, group = group)

    /** Kembalikan huruf terpilih (atau seluruh paragraf di kursor) ke huruf dasar. */
    fun clearFormat() {
        var a = minOf(selStart, selEnd)
        var b = maxOf(selStart, selEnd)
        if (a == b) { a = rich.lineStart(a); b = rich.lineEnd(b) }
        val plain = rich.setLook(a, b) { CharLook(link = it.link) }.setStyle(a, b, 0xFF, false)
        pending = null
        change(plain.withLines(rich.lineAt(a)..rich.lineAt(b)) { it.copy(para = ParaLook.NONE) })
    }

    /** Beri alamat pada teks terpilih; tanpa pilihan, [label] disisipkan sebagai tautan. Kosong = lepas tautannya. */
    fun setLink(url: String, label: String = "") {
        var a = minOf(selStart, selEnd)
        var b = maxOf(selStart, selEnd)
        if (a == b) {
            val here = rich.linkAt(a) ?: rich.linkAt((a - 1).coerceAtLeast(0))
            if (here != null) { a = here.first.first; b = here.first.last + 1 }
            else if (url.isNotEmpty()) {
                val text = label.ifBlank { url }.replace('\n', ' ').replace("[", "(").replace("]", ")")
                val style = RichStyle.withLook(rich.styleBefore(a), RichStyle.look(rich.styleBefore(a)).copy(link = url))
                change(rich.replace(a, 0, text, style).text, a + text.length, a + text.length)
                return
            }
        }
        if (a < b) change(rich.setLook(a, b) { it.copy(link = url) }, b, b)
    }

    /** Tautan di kursor. */
    val activeLink: String get() = if (selStart != selEnd) rich.common(minOf(selStart, selEnd), maxOf(selStart, selEnd)) { it.link }.orEmpty()
        else (rich.linkAt(selStart) ?: rich.linkAt((selStart - 1).coerceAtLeast(0)))?.second.orEmpty()

    fun insertDivider() {
        val at = rich.lineEnd(maxOf(selStart, selEnd))
        val empty = rich.lineStart(at) == at
        val l = rich.lineAt(at)
        val edit = rich.replace(at, 0, if (empty) "\n" else "\n\n")
        val line = if (empty) l else l + 1
        val next = edit.text.withLines(line..line) { LineAttr(LineKind.DIVIDER) }.withLines(line + 1..line + 1) { LineAttr() }
        val caret = next.starts()[line + 1]
        change(next, caret, caret, ink.spliced(edit.line, edit.removedLines, edit.insertedLines, edit.atLineStart))
    }

    // ------------------------------------------------------------ cari & ganti

    var found by mutableStateOf<List<IntRange>>(emptyList())
        private set
    var foundAt by mutableIntStateOf(0)
        private set
    private var query = ""
    private var exact = false

    fun find(query: String, exact: Boolean = false) {
        this.query = query
        this.exact = exact
        refind(selStart)
    }

    private fun refind(near: Int) {
        val out = ArrayList<IntRange>()
        if (query.isNotEmpty()) {
            var i = rich.text.indexOf(query, 0, !exact)
            while (i >= 0 && out.size < 2_000) {
                out += i until i + query.length
                i = rich.text.indexOf(query, i + query.length, !exact)
            }
        }
        found = out
        foundAt = out.indexOfFirst { it.first >= near }.coerceAtLeast(0)
        view?.invalidate()
    }

    fun findNext(by: Int) {
        if (found.isEmpty()) return
        foundAt = (foundAt + by).mod(found.size)
        view?.invalidate()
    }

    fun replaceFound(with: String) {
        val r = found.getOrNull(foundAt) ?: return
        change(rich.replace(r.first, r.last + 1 - r.first, with).text, r.first + with.length, r.first + with.length)
        refind(r.first + with.length)
    }

    /** Hasilnya berapa yang diganti; satu langkah urungkan untuk semuanya. */
    fun replaceAll(with: String): Int {
        val all = found
        if (all.isEmpty()) return 0
        var next = rich
        all.asReversed().forEach { next = next.replace(it.first, it.last + 1 - it.first, with).text }
        change(next, 0, 0)
        refind(0)
        return all.size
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
        change(rich.withLines(range) { if (same) it.plain() else it.of(kind, if (kind.isHeading || it.kind.isHeading || kind == LineKind.CODE) 0 else it.indent) }.uncoded(range))
    }

    /** Jadikan baris terpilih [kind]; bila sudah begitu, kembali jadi teks biasa. */
    fun setKind(kind: LineKind) {
        val next = if (activeKind == kind) LineKind.TEXT else kind
        change(rich.withLines(lineRange) { it.of(next) }.uncoded(lineRange))
    }

    /** Di blok kode tidak ada tebal, miring, atau huruf lain. */
    private fun RichText.uncoded(range: IntRange): RichText {
        if (range.none { lines[it].kind == LineKind.CODE }) return this
        val s = starts()
        val next = styles.copyOf()
        range.filter { lines[it].kind == LineKind.CODE }.forEach { l -> next.fill(0, s[l], if (l + 1 < s.size) s[l + 1] - 1 else text.length) }
        return RichText(text, next, lines)
    }

    /** Geser baris daftar ke dalam ([by] > 0) atau ke luar. */
    fun indent(by: Int) = change(rich.withLines(lineRange) {
        if (it.kind.isList || it.kind == LineKind.QUOTE) it.copy(indent = (it.indent + by).coerceIn(0, 10)) else it
    })

    /** Tombol judul: besar, sedang, lalu kembali biasa. */
    fun cycleHeading() {
        val next = when (activeKind) {
            LineKind.H1 -> LineKind.H2
            LineKind.H2, LineKind.H3 -> LineKind.TEXT
            else -> LineKind.H1
        }
        change(rich.withLines(lineRange) { it.of(next) })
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
        val styles = com.notara.app.data.Ints(rich.styles.size)
        order.forEachIndexed { n, l ->
            if (n > 0) { text.append('\n'); styles.add(0) }
            text.append(rich.text, starts[l], end(l))
            styles.add(rich.styles, starts[l], end(l) - starts[l])
        }
        change(RichText(text.toString(), styles.toArray(), order.map { rich.lines[it] }), 0, 0, ink.reordered(order))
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
        // Ruang gambar paling atas berada di dalam baris pertama.
        val head = if (para <= 0) view?.reservedFor(com.notara.app.data.InkItem.HEADER) ?: 0 else 0
        return (view?.offsetTop(s[para.coerceIn(0, s.size - 1)]) ?: 0f) + head
    }

    /** Bawah baris [para] termasuk ruang gambarnya (px dari atas kotak teks). */
    fun paraBottom(para: Int): Float {
        val s = starts()
        val p = para.coerceIn(0, s.size - 1)
        return view?.offsetBottom(if (p + 1 < s.size) s[p + 1] - 1 else rich.text.length) ?: 0f
    }

    /** Baris catatan pada ketinggian [y] (px dari atas kotak teks). */
    fun paraAt(y: Float): Int = view?.offsetAt(y)?.let { rich.lineAt(it) } ?: 0

    companion object {
        /** Isi sangat panjang tidak dititipkan ke state layar (dibaca lagi dari database). */
        val Saver: Saver<NoteEditorState, Any> = Saver(
            save = { s ->
                val md = s.markdown()
                val ink = s.ink.encode()
                val format = s.formatOf(s.rich, s.sheet)
                if (md.length + ink.length + format.length > 60_000) null else arrayListOf(md, ink, s.private.toString(), format)
            },
            restore = { v ->
                val l = v as List<*>
                NoteEditorState(l[0] as String, InkDoc.decode(l[1] as String), l[2] == "true", l.getOrNull(3) as? String ?: "")
            }
        )
    }
}
