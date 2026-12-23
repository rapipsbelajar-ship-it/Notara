package com.notara.app.ui

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import com.notara.app.data.InkDoc
import com.notara.app.data.LineAttr
import com.notara.app.data.LineKind
import com.notara.app.data.ParaLook
import com.notara.app.data.RichStyle
import com.notara.app.data.RichText
import com.notara.app.media.StickerStore

/**
 * v2.8: kotak tulis "langsung jadi". Memakai EditText asli Android supaya papan ketik, pilih
 * teks, dan stiker dari papan ketik bekerja penuh; formatnya dipasang sebagai span dari
 * [NoteEditorState.rich]. Teks di kotak ini selalu = isi catatan + satu ganti baris penutup
 * yang tidak pernah bisa dicapai kursor, supaya baris daftar kosong di paling bawah tetap
 * punya titik/lingkarannya.
 */
@SuppressLint("AppCompatCustomView", "ViewConstructor")
class RichEditText(context: Context) : EditText(context) {

    private var ready = false
    private var internal = false
    private var changing = false
    private var editor: NoteEditorState? = null
    private var look: RichLook? = null

    /** Stiker dikirim dari papan ketik (null = tidak diterima, mis. catatan rahasia). */
    var onSticker: ((Uri, release: () -> Unit) -> Unit)? = null
    var onCheckTap: () -> Unit = {}
    /** Catatan sudah sepanjang yang bisa disimpan. */
    var onFull: () -> Unit = {}
    /** Tautan diketuk saat membaca. */
    var onLink: (String) -> Unit = {}
    /** "[[" diketik: pilih catatan untuk ditautkan. */
    var onLinkNote: (() -> Unit)? = null
    /** Ketukan di titik (px kotak ini) yang mengenai gambar di belakang tulisan. */
    var onBehindTap: ((Float, Float) -> Boolean)? = null

    private var before: NoteEditorState.Snapshot? = null
    private var drops: FloatArray = FloatArray(0)
    private var inserted = ""
    private var changeStart = 0
    private var edit: RichText.Edit? = null

    init {
        background = null
        setPadding(0, 0, 0, 0)
        gravity = Gravity.TOP or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        setHorizontallyScrolling(false)
        isVerticalScrollBarEnabled = false
        filters = arrayOf(InputFilter { source, start, end, dest, from, to ->
            // Satu baris database Android punya batas; catatan berhenti bertambah sebelum mencapainya.
            val room = MAX_CHARS - (dest.length - (to - from))
            if (internal || end - start <= room) null else { onFull(); if (room <= 0) "" else source.subSequence(start, start + room) }
        })
        contentDescription = null
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) = onBefore(s, start, count)
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = onChanged(s, start, before, count)
            override fun afterTextChanged(s: Editable) = onAfter(s)
        })
        ready = true
    }

    /** Periksa ejaan sistem dimatikan (garis merah di kata Indonesia); saran papan ketik tetap jalan. */
    override fun isSuggestionsEnabled(): Boolean = false

    /** Tinggi kotak selalu mengikuti isi, jadi tidak pernah menggulir sendiri. */
    override fun scrollTo(x: Int, y: Int) = super.scrollTo(0, 0)

    private val textBackground = TextBackground()
    private val clip = Rect()

    override fun onDraw(canvas: Canvas) {
        val l = layout
        val k = look
        val t = text
        if (l != null && k != null && t != null && canvas.getClipBounds(clip)) {
            val e = editor
            textBackground.draw(canvas, l, t, k, clip.top, clip.bottom, e?.found.orEmpty(), e?.foundAt ?: 0)
        }
        super.onDraw(canvas)
    }

    fun bind(state: NoteEditorState, look: RichLook) {
        val fresh = editor !== state
        if (!fresh && this.look == look) return
        val lookChanged = this.look != look
        editor = state
        reserved = null
        this.look = look
        state.view = this
        if (lookChanged) {
            setTextColor(look.text)
            highlightColor = (look.accent and 0x00FFFFFF) or 0x55000000
            setTextSize(TypedValue.COMPLEX_UNIT_PX, look.textPx)
            typeface = look.body
            letterSpacing = look.base.spacing / 100f
            setLineSpacing(if (look.snapPx > 0f) 0f else look.leadingPx, 1f)
            if (Build.VERSION.SDK_INT >= 26) justificationMode = if (look.base.justify) android.text.Layout.JUSTIFICATION_MODE_INTER_WORD else android.text.Layout.JUSTIFICATION_MODE_NONE
            if (Build.VERSION.SDK_INT >= 29) {
                textCursorDrawable = Caret().apply { setColor(look.accent); setSize((2 * look.unit).toInt().coerceAtLeast(2), 1); cornerRadius = look.unit }
                listOf(textSelectHandle, textSelectHandleLeft, textSelectHandleRight).forEach { it?.mutate()?.setTint(look.accent) }
            }
        }
        render()
    }

    /** Mode baca: papan ketik tidak muncul, tautan dan centang tetap bisa diketuk. */
    fun setReading(on: Boolean) {
        if (isFocusable == !on) return
        if (on) closeKeyboard()
        isFocusable = !on
        isFocusableInTouchMode = !on
        isLongClickable = !on
        isCursorVisible = !on
    }

    /** Kursor setinggi hurufnya saja, walau di bawah barisnya ada ruang gambar. */
    private inner class Caret : GradientDrawable() {
        override fun setBounds(left: Int, top: Int, right: Int, bottom: Int) {
            val l = layout
            val k = look
            if (l == null || k == null) { super.setBounds(left, top, right, bottom); return }
            val line = l.getLineForOffset(selectionEnd.coerceIn(0, l.text.length))
            val shift = bottom - l.getLineBottom(line)
            val base = l.getLineBaseline(line) + if (kotlin.math.abs(bottom - top - (l.getLineBottom(line) - l.getLineTop(line))) < 40 * k.unit) shift else 0
            val e = editor
            val at = (selectionEnd - 1).coerceAtLeast(0)
            val size = e?.rich?.let { r -> if (at < r.styles.size) com.notara.app.data.RichStyle.look(r.styles[at]).size else 0 }?.takeIf { it > 0 }?.times(k.sizeUnit)
                ?: (k.textPx * when (e?.activeKind) { LineKind.H1 -> 1.5f; LineKind.H2 -> 1.26f; LineKind.H3 -> 1.12f; else -> 1f })
            super.setBounds(left, maxOf(top, (base - size * 1.02f).toInt()), right, minOf(bottom, (base + size * 0.3f).toInt()).coerceAtLeast(top + 1))
        }
    }

    // ------------------------------------------------------------ ruang gambar

    /** Tinggi yang sudah disisihkan per baris (px). */
    private var reserved: Map<Int, Int>? = null

    fun reservedFor(para: Int): Int = reserved?.get(para) ?: 0

    private fun wanted(e: NoteEditorState, k: RichLook): Map<Int, Int> {
        val column = (width - paddingLeft - paddingRight).toFloat()
        if (column <= 0 || e.ink.items.isEmpty()) return emptyMap()
        val d = resources.displayMetrics.density
        return e.ink.reserves(column / d, k.unit / d).mapValues { (_, dp) ->
            val px = dp * d
            // Di kertas bergaris, ruangnya juga kelipatan jarak garis supaya tulisan di bawahnya tetap di garis.
            if (k.snapPx > 0f) (kotlin.math.ceil(px / k.snapPx) * k.snapPx).toInt() else px.toInt()
        }
    }

    /** Samakan ruang kosong dengan letak gambar sekarang; hanya baris yang berubah yang ditata ulang. */
    fun syncObjects(force: Boolean = false) {
        val e = editor ?: return
        val k = look ?: return
        val s = text ?: return
        val want = wanted(e, k)
        if (want == reserved && !force) return
        val last = e.rich.lines.size - 1
        if (!force) {
            // Baris bergeser bersama teksnya: yang masih benar dibiarkan.
            val kept = HashMap<Int, Int>()
            s.getSpans(0, s.length, ReserveSpan::class.java).forEach { span ->
                val para = if (span.above) -1 else e.rich.lineAt(s.getSpanStart(span).coerceAtMost(e.rich.text.length))
                if (want[para] == span.px && para !in kept) kept[para] = span.px else s.removeSpan(span)
            }
            want.forEach { (para, px) -> if (para !in kept) reserve(s, e, para.coerceAtMost(last), px) }
        } else {
            s.getSpans(0, s.length, ReserveSpan::class.java).forEach { s.removeSpan(it) }
            want.forEach { (para, px) -> reserve(s, e, para.coerceAtMost(last), px) }
        }
        reserved = want
        requestLayout()
        invalidate()
        e.layoutTick++
    }

    private fun reserve(s: Editable, e: NoteEditorState, para: Int, px: Int) {
        val starts = e.starts()
        val p = para.coerceAtLeast(0)
        val b = if (p + 1 < starts.size) starts[p + 1] - 1 else e.rich.text.length
        if (b + 1 <= s.length) s.setSpan(ReserveSpan(px, above = para < 0), starts[p], b + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Lebar kolom berubah: tinggi gambar ikut berubah. Ditunda supaya tidak menata ulang di tengah penataan.
        if (w != oldw) post { syncObjects() }
    }

    // ------------------------------------------------------------ tampilkan

    /** Samakan tampilan dengan [NoteEditorState.rich] dan kursornya. */
    fun render() {
        val e = editor ?: return
        val target = e.rich.text + "\n"
        internal = true
        try {
            if (text?.toString() == target) {
                spans(text, 0, e.rich.lines.size - 1)
                syncObjects()
            } else {
                val sb = SpannableStringBuilder(target)
                spans(sb, 0, e.rich.lines.size - 1)
                val spaces = look?.let { wanted(e, it) }.orEmpty()
                reserved = spaces
                spaces.forEach { (para, px) -> reserve(sb, e, para.coerceAtMost(e.rich.lines.size - 1), px) }
                setText(sb, BufferType.EDITABLE)
            }
            val max = e.rich.text.length
            setSelection(e.selStart.coerceIn(0, max), e.selEnd.coerceIn(0, max))
        } finally {
            internal = false
        }
        requestLayout()
        invalidate()
        e.layoutTick++
    }

    /** Pasang ulang span untuk baris [from]..[to]. */
    private fun spans(s: Editable, from: Int, to: Int) {
        val e = editor ?: return
        val look = look ?: return
        val rich = e.shown
        val starts = e.starts()
        val begin = starts[from]
        val finish = if (to + 1 < starts.size) starts[to + 1] else rich.text.length + 1
        if (finish > s.length) return
        s.getSpans(begin, finish, RunSpan::class.java).forEach { s.removeSpan(it) }
        s.getSpans(begin, finish, BlockSpan::class.java).forEach { s.removeSpan(it) }
        // Ruang gambar harus dihitung sesudah tinggi barisnya, jadi dipasang ulang paling akhir.
        val spaces = s.getSpans(begin, finish, ReserveSpan::class.java).map { Triple(it, s.getSpanStart(it), s.getSpanEnd(it)) }
        spaces.forEach { s.removeSpan(it.first) }
        val all = look.snapPx > 0f || look.base.lineGap > 0 || look.base.space > 0
        val numbers = rich.numbers
        for (l in from..to) {
            val a = starts[l]
            val b = if (l + 1 < starts.size) starts[l + 1] - 1 else rich.text.length
            val attr = rich.lines[l]
            if (all || attr.kind != LineKind.TEXT || attr.para != ParaLook.NONE) s.setSpan(BlockSpan(attr, look, numbers[l]), a, b + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (attr.kind == LineKind.CODE) continue
            var i = a
            while (i < b) {
                val st = rich.styles[i]
                var j = i + 1
                while (j < b && rich.styles[j] == st) j++
                if (st != 0) s.setSpan(RunSpan(st, look, attr.kind.isHeading), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                i = j
            }
        }
        spaces.forEach { (span, a, b) -> if (b > a) s.setSpan(span, a, b, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    /** Nomor daftar di bawah baris yang baru berubah ikut menyesuaikan. */
    private fun renumber(s: Editable) {
        val e = editor ?: return
        if (e.rich.lines.none { it.kind == LineKind.NUMBER }) return
        val numbers = e.rich.numbers
        s.getSpans(0, s.length, BlockSpan::class.java).forEach {
            if (it.attr.kind == LineKind.NUMBER) it.number = numbers[e.rich.lineAt(s.getSpanStart(it).coerceIn(0, e.rich.text.length))]
        }
        invalidate()
    }

    fun offsetBottom(offset: Int): Float {
        val l = layout ?: return 0f
        return totalPaddingTop + l.getLineBottom(l.getLineForOffset(offset.coerceIn(0, l.text.length))).toFloat() - if (look?.snapPx == 0f) look?.leadingPx ?: 0f else 0f
    }

    fun offsetTop(offset: Int): Float {
        val l = layout ?: return 0f
        return totalPaddingTop + l.getLineTop(l.getLineForOffset(offset.coerceIn(0, l.text.length))).toFloat()
    }

    fun offsetAt(y: Float): Int {
        val l = layout ?: return 0
        val max = editor?.rich?.text?.length ?: 0
        return l.getLineStart(l.getLineForVertical((y - totalPaddingTop).toInt().coerceAtLeast(0))).coerceIn(0, max)
    }

    /** Atas & bawah kursor (px dari atas kotak), tanpa ruang gambar di bawah barisnya. */
    fun caretSpan(): Pair<Float, Float>? = span(selectionEnd)

    fun span(offset: Int): Pair<Float, Float>? {
        val l = layout ?: return null
        val line = l.getLineForOffset(offset.coerceIn(0, l.text.length))
        val base = l.getLineBaseline(line).toFloat()
        val size = look?.textPx ?: return null
        return maxOf(l.getLineTop(line).toFloat(), base - size * 2.4f) to minOf(l.getLineBottom(line).toFloat(), base + size)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        editor?.let { it.layoutTick++ }
    }

    // ------------------------------------------------------------ ketikan

    private fun onBefore(s: CharSequence, start: Int, count: Int) {
        if (!ready || internal) return
        val e = editor ?: return
        changing = true
        before = e.snapshot()
        // Coretan di baris yang akan digabung perlu tahu jaraknya sekarang.
        val lines = (start until (start + count).coerceAtMost(s.length)).count { s[it] == '\n' }
        drops = if (lines == 0 || e.ink.isEmpty) FloatArray(0) else {
            val first = e.rich.lineAt(start)
            val d = resources.displayMetrics.density
            FloatArray(lines + 1) { (e.paraTop(first + it) - e.paraTop(first)) / d }
        }
    }

    private fun onChanged(s: CharSequence, start: Int, removed: Int, added: Int) {
        if (!ready || internal) return
        val e = editor ?: return
        val old = before?.rich ?: e.rich
        // Teks catatan = isi kotak tanpa ganti baris penutup.
        val target = s.toString().removeSuffix("\n")
        val from = start.coerceAtMost(minOf(old.text.length, target.length))
        val tail = (old.text.length - from - removed).coerceIn(0, target.length - from)
        val count = old.text.length - tail - from
        inserted = target.substring(from, target.length - tail)
        changeStart = from
        val result = old.replace(from, count, inserted, e.pending.takeIf { inserted.isNotEmpty() })
        edit = if (result.text.text == target) result else old.replace(0, old.text.length, target)
    }

    private fun onAfter(s: Editable) {
        if (!ready || internal) return
        val e = editor ?: return
        val was = before
        val done = edit
        before = null
        edit = null
        if (was == null || done == null) { changing = false; return }
        internal = true
        try {
            if (!s.endsWith("\n")) s.append("\n")
            val old = was.rich
            val line = done.line
            // Enter di baris daftar/kutipan yang kosong: keluar dari daftar.
            val oldLine = old.lineAt(changeStart)
            val enter = inserted == "\n" && done.removedLines == 0 && done.insertedLines == 1
            val typed = if (enter && old.lines[oldLine].kind == LineKind.TEXT) old.text.substring(old.lineStart(changeStart), old.lineEnd(changeStart)) else ""
            if (enter && old.lines[oldLine].kind != LineKind.TEXT && old.lines[oldLine].kind != LineKind.DIVIDER &&
                old.lineStart(changeStart) == old.lineEnd(changeStart) &&
                // Baris kosong di tengah blok kode itu wajar; keluar hanya dari baris terakhirnya.
                (old.lines[oldLine].kind != LineKind.CODE || old.lines.getOrNull(oldLine + 1)?.kind != LineKind.CODE)
            ) {
                s.delete(changeStart, changeStart + 1)
                e.commit(was, old.withLines(oldLine..oldLine) { if (it.indent > 1) it.copy(indent = it.indent - 2) else it.plain() }, was.ink, null)
                spans(s, oldLine, oldLine)
                renumber(s)
            } else if (!e.private && (typed == "---" || typed.startsWith("```") && typed.indexOf('`', 3) < 0) && changeStart == old.lineEnd(changeStart)) {
                // "---" lalu Enter jadi garis pemisah, "```" lalu Enter jadi blok kode.
                val from = old.lineStart(changeStart)
                val divider = typed == "---"
                val bare = old.replace(from, typed.length, "").text
                val next = if (divider) bare.replace(from, 0, "\n").text.withLines(oldLine..oldLine) { LineAttr(LineKind.DIVIDER) }.withLines(oldLine + 1..oldLine + 1) { LineAttr() }
                else bare.withLines(oldLine..oldLine) { LineAttr(LineKind.CODE, tag = typed.drop(3).trim()) }
                val ink = if (divider) was.ink.spliced(oldLine, 0, 1, false) else was.ink
                s.delete(from, from + typed.length + if (divider) 0 else 1)
                e.commit(was, next, ink, null)
                spans(s, oldLine, if (divider) oldLine + 1 else oldLine)
                e.view?.syncObjects()
            } else if (done.text == old) {
                // Papan ketik menulis ulang kata yang sama: bukan perubahan.
                spans(s, line, line)
            } else {
                val d = drops
                val ink = was.ink.spliced(line, done.removedLines, done.insertedLines, done.atLineStart) { p -> d.getOrElse(p - line) { 0f } }
                val group = when {
                    inserted.isEmpty() -> "hapus"
                    inserted.any { it == '\n' } || inserted.endsWith(" ") -> null
                    else -> "ketik"
                }
                if (inserted.isNotEmpty()) e.usePending()
                e.commit(was, done.text, ink, group)
                spans(s, line, line + done.insertedLines)
                if (done.insertedLines != done.removedLines || done.insertedLines > 0) { renumber(s); syncObjects() }
                autoPrefix(e, s)
                if (inserted.endsWith("[") && changeStart + inserted.length >= 2 && e.rich.text.startsWith("[[", changeStart + inserted.length - 2)) {
                    val open = onLinkNote
                    if (open != null) post { open() }
                }
            }
        } finally {
            internal = false
            changing = false
        }
        clampSelection()
        e.selection(selectionStart, selectionEnd, false)
        requestLayout()
    }

    /** "- ", "[] ", "# ", "> " di awal baris langsung jadi daftar, centang, judul, kutipan. */
    private fun autoPrefix(e: NoteEditorState, s: Editable) {
        if (!inserted.endsWith(" ")) return
        val caret = changeStart + inserted.length
        val rich = e.rich
        if (caret > rich.text.length) return
        val begin = rich.lineStart(caret)
        if (caret - begin > 4) return
        val l = rich.lineAt(caret)
        val kind = RichText.typedPrefix(rich.lines[l].kind, rich.text.substring(begin, caret)) ?: return
        val next = rich.replace(begin, caret - begin, "").text.withLines(l..l) { it.of(kind) }
        // Langkah sendiri: sekali urungkan mengembalikan huruf yang diketik apa adanya.
        e.commit(e.snapshot().copy(start = caret, end = caret), next, e.ink, null)
        s.delete(begin, caret)
        spans(s, l, l)
        renumber(s)
        post { ime()?.restartInput(this) }
    }

    private fun clampSelection() {
        val max = (text?.length ?: 1) - 1
        if (max >= 0 && (selectionStart > max || selectionEnd > max)) {
            setSelection(selectionStart.coerceIn(0, max), selectionEnd.coerceIn(0, max))
        }
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (!ready || internal || changing) return
        val e = editor ?: return
        val max = (text?.length ?: 1) - 1
        if (max >= 0 && (selStart > max || selEnd > max)) {
            setSelection(selStart.coerceIn(0, max), selEnd.coerceIn(0, max))
            return
        }
        if (selStart != e.selStart || selEnd != e.selEnd) e.selection(selStart, selEnd, true)
    }

    /** Backspace di awal baris daftar/judul: jadi baris biasa dulu, belum menyatu dengan baris atas. */
    private fun plainAtCaret(): Boolean {
        val e = editor ?: return false
        val at = selectionStart
        if (at != selectionEnd || at < 0 || at > e.rich.text.length || e.rich.lineStart(at) != at) return false
        val l = e.rich.lineAt(at)
        if (e.rich.lines[l].kind == LineKind.TEXT) return false
        e.change(e.rich.withLines(l..l) { if (it.indent > 1 && !it.kind.isHeading) it.copy(indent = it.indent - 2) else it.plain() }, at, at)
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DEL && plainAtCaret()) return true
        // Papan ketik fisik.
        val e = editor
        if (e != null && event != null) {
            if (keyCode == KeyEvent.KEYCODE_TAB && (e.activeKind.isList || e.activeKind == LineKind.QUOTE)) { e.indent(if (event.isShiftPressed) -2 else 2); return true }
            if (event.isCtrlPressed) when (keyCode) {
                KeyEvent.KEYCODE_B -> { e.toggleStyle(RichStyle.BOLD); return true }
                KeyEvent.KEYCODE_I -> { e.toggleStyle(RichStyle.ITALIC); return true }
                KeyEvent.KEYCODE_U -> { if (!e.private) e.toggleStyle(RichStyle.UNDERLINE); return true }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        var ic = super.onCreateInputConnection(outAttrs) ?: return null
        if (onSticker != null) {
            EditorInfoCompat.setContentMimeTypes(outAttrs, StickerStore.MIME_TYPES)
            @Suppress("DEPRECATION")
            ic = InputConnectionCompat.createWrapper(ic, outAttrs) { info, flags, _ ->
                val take = onSticker ?: return@createWrapper false
                val needs = Build.VERSION.SDK_INT >= 25 && flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION != 0
                if (needs && runCatching { info.requestPermission() }.isFailure) return@createWrapper false
                take(info.contentUri) { if (needs) runCatching { info.releasePermission() } }
                true
            }
        }
        return object : InputConnectionWrapper(ic, true) {
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean =
                if (beforeLength > 0 && afterLength == 0 && plainAtCaret()) true else super.deleteSurroundingText(beforeLength, afterLength)

            override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
                if (beforeLength > 0 && afterLength == 0 && plainAtCaret()) true else super.deleteSurroundingTextInCodePoints(beforeLength, afterLength)
        }
    }

    // ------------------------------------------------------------ salin & tempel

    override fun onTextContextMenuItem(id: Int): Boolean {
        val e = editor ?: return super.onTextContextMenuItem(id)
        when (id) {
            android.R.id.undo -> { e.undo(); return true }
            android.R.id.redo -> { e.redo(); return true }
            android.R.id.copy, android.R.id.cut -> {
                val a = minOf(selectionStart, selectionEnd).coerceIn(0, e.rich.text.length)
                val b = maxOf(selectionStart, selectionEnd).coerceIn(0, e.rich.text.length)
                copied = if (e.private || a == b) null else e.rich.slice(a, b)
            }
            android.R.id.paste -> if (paste(e)) return true
        }
        return super.onTextContextMenuItem(id)
    }

    /** Tempel: teks yang disalin dari Notara membawa formatnya, markdown dari luar langsung jadi. */
    private fun paste(e: NoteEditorState): Boolean {
        val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip ?: return false
        if (clip.itemCount == 0) return false
        val item = clip.getItemAt(0)
        val image = item.uri != null && item.text == null && clip.description?.hasMimeType("image/*") == true
        if (image) {
            val take = onSticker ?: return false
            take(item.uri) { }
            return true
        }
        val raw = item.coerceToText(context)?.toString()?.replace("\r\n", "\n")?.replace('\r', '\n') ?: return false
        if (raw.isEmpty()) return false
        val rich = copied?.takeIf { it.text == raw } ?: RichText.parse(raw)
        if (e.rich.text.length + rich.text.length > MAX_CHARS) {
            // Saringan di atas yang memotong dan memberi tahu.
            text?.replace(minOf(selectionStart, selectionEnd).coerceAtLeast(0), maxOf(selectionStart, selectionEnd).coerceAtLeast(0), raw)
            return true
        }
        val formatted = rich.styles.any { it != 0 } || rich.lines.any { it.kind != LineKind.TEXT }
        val a = minOf(selectionStart, selectionEnd).coerceIn(0, e.rich.text.length)
        val b = maxOf(selectionStart, selectionEnd).coerceIn(0, e.rich.text.length)
        if (!formatted) {
            text?.replace(a, b, raw)
            return true
        }
        val done = e.rich.insert(a, b - a, rich)
        val ink: InkDoc = e.ink.spliced(done.line, done.removedLines, done.insertedLines, done.atLineStart)
        e.change(done.text, a + rich.text.length, a + rich.text.length, ink)
        return true
    }

    // ------------------------------------------------------------ sentuhan

    private var checkLine = -1
    private var downX = 0f
    private var downY = 0f
    private var downAt = 0L

    /** Tautan tepat di bawah jari, atau kosong. */
    private fun linkAt(x: Float, y: Float): String {
        val e = editor ?: return ""
        val l = layout ?: return ""
        val row = l.getLineForVertical((y - totalPaddingTop).toInt())
        val px = x - totalPaddingLeft
        if (px < l.getLineLeft(row) || px > l.getLineRight(row) || y > l.getLineBaseline(row) + totalPaddingTop + (look?.textPx ?: 0f)) return ""
        return e.rich.linkAt(l.getOffsetForHorizontal(row, px))?.second.orEmpty()
    }

    /** Ketukan singkat: buka tautan saat membaca, atau pilih gambar di belakang tulisan. */
    private fun tapped(event: MotionEvent): Boolean {
        val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        if (kotlin.math.abs(event.x - downX) > slop || kotlin.math.abs(event.y - downY) > slop || event.eventTime - downAt > 350) return false
        if (!isFocused) {
            val url = linkAt(event.x, event.y)
            if (url.isNotEmpty()) { onLink(url); return true }
        }
        return onBehindTap?.invoke(event.x, event.y) == true
    }

    /** Titik ini ada di atas tulisan (bukan ruang kosong di kanan atau bawahnya). */
    fun hitsText(x: Float, y: Float): Boolean {
        val l = layout ?: return false
        val row = l.getLineForVertical((y - totalPaddingTop).toInt())
        val base = l.getLineBaseline(row) + totalPaddingTop
        val size = look?.textPx ?: 0f
        return x - totalPaddingLeft in l.getLineLeft(row)..l.getLineRight(row) && y in base - size * 1.2f..base + size * 0.5f
    }

    /** Baris centang yang lingkarannya disentuh, atau -1. */
    private fun checkAt(x: Float, y: Float): Int {
        val e = editor ?: return -1
        val l = layout ?: return -1
        val row = l.getLineForVertical((y - totalPaddingTop).toInt())
        if (y > l.getLineBottom(row) + totalPaddingTop) return -1
        val offset = l.getLineStart(row)
        if (offset > e.rich.text.length) return -1
        val line = e.rich.lineAt(offset)
        if (!e.rich.lines[line].kind.isCheck || e.starts()[line] != offset) return -1
        return if (x <= l.getParagraphLeft(row) + totalPaddingLeft) line else -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x; downY = event.y; downAt = event.eventTime
                checkLine = checkAt(event.x, event.y)
                if (checkLine >= 0) return true
            }
            MotionEvent.ACTION_UP -> if (checkLine >= 0) {
                val l = checkLine
                checkLine = -1
                if (checkAt(event.x, event.y) == l) { onCheckTap(); editor?.toggleCheck(l) }
                return true
            } else if (tapped(event)) {
                // Selesaikan sentuhannya tanpa memunculkan papan ketik.
                val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                super.onTouchEvent(cancel)
                cancel.recycle()
                return true
            }
            MotionEvent.ACTION_CANCEL -> if (checkLine >= 0) { checkLine = -1; return true }
            else -> if (checkLine >= 0) return true
        }
        return super.onTouchEvent(event)
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        if (ready) editor?.focused = focused
    }

    private fun ime() = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

    fun openKeyboard() {
        requestFocus()
        post { ime()?.showSoftInput(this, 0) }
    }

    /** Papan ketik ditutup tetapi kursor dan pilihannya tetap (panel huruf memakai tempatnya). */
    fun hideKeyboard() { ime()?.hideSoftInputFromWindow(windowToken, 0) }

    fun closeKeyboard() {
        ime()?.hideSoftInputFromWindow(windowToken, 0)
        clearFocus()
    }

    companion object {
        /** Sekitar 80 halaman A4 dikali tiga; di atas ini barisnya bisa tidak terbaca lagi oleh Android. */
        const val MAX_CHARS = 500_000

        /** Potongan terakhir yang disalin dari catatan biasa, lengkap dengan formatnya. */
        private var copied: RichText? = null
    }
}

