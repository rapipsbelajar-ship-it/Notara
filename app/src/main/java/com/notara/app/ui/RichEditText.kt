package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Layout
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.text.TextPaint
import android.text.TextWatcher
import android.text.style.LeadingMarginSpan
import android.text.style.LineHeightSpan
import android.text.style.MetricAffectingSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import com.notara.app.data.InkDoc
import com.notara.app.data.LineAttr
import com.notara.app.data.LineKind
import com.notara.app.data.RichStyle
import com.notara.app.data.RichText
import com.notara.app.media.StickerStore

/** Warna & ukuran yang dipakai [RichEditText] (px). */
data class RichLook(
    val text: Int, val muted: Int, val faint: Int, val accent: Int, val green: Int, val codeFill: Int, val density: Float
)

/** Gaya huruf (tebal, miring, coret, kode) untuk satu potongan teks. */
private class RunSpan(private val bits: Int, private val look: RichLook) : MetricAffectingSpan() {
    private fun font(p: Paint) {
        val old = p.typeface?.style ?: Typeface.NORMAL
        var style = old
        if (bits and RichStyle.BOLD != 0) style = style or Typeface.BOLD
        if (bits and RichStyle.ITALIC != 0) style = style or Typeface.ITALIC
        val base = if (bits and RichStyle.CODE != 0) Typeface.MONOSPACE else p.typeface
        p.typeface = Typeface.create(base, style)
    }

    override fun updateMeasureState(p: TextPaint) = font(p)
    override fun updateDrawState(p: TextPaint) {
        font(p)
        if (bits and RichStyle.STRIKE != 0) p.isStrikeThruText = true
        if (bits and RichStyle.CODE != 0) p.bgColor = look.codeFill
    }
}

/** Jenis baris: ukuran judul, titik daftar, lingkaran centang, dan garis kutipan. */
private class BlockSpan(val attr: LineAttr, private val look: RichLook) : MetricAffectingSpan(), LeadingMarginSpan, LineHeightSpan {
    private fun dp(v: Float) = v * look.density

    private fun size(p: TextPaint) {
        val k = when (attr.kind) {
            LineKind.H1 -> 1.5f
            LineKind.H2 -> 1.26f
            LineKind.H3 -> 1.12f
            else -> return
        }
        p.textSize *= k
        p.typeface = Typeface.create(p.typeface, Typeface.BOLD)
    }

    override fun updateMeasureState(p: TextPaint) = size(p)
    override fun updateDrawState(p: TextPaint) {
        size(p)
        when (attr.kind) {
            LineKind.DONE -> { p.color = look.muted; p.isStrikeThruText = true }
            LineKind.QUOTE -> p.color = look.muted
            else -> Unit
        }
    }

    /** Sela kecil: judul terpisah dari paragraf di atasnya, isi daftar tidak berdempetan. */
    override fun chooseHeight(text: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: Paint.FontMetricsInt) {
        val s = text as? Spanned ?: return
        val first = start <= s.getSpanStart(this)
        val last = end >= s.getSpanEnd(this)
        if (attr.kind.isHeading && first && start > 0) {
            val up = dp(8f).toInt()
            fm.ascent -= up
            fm.top -= up
        }
        if (last) {
            val down = dp(if (attr.kind == LineKind.QUOTE) 2f else 4f).toInt()
            fm.descent += down
            fm.bottom += down
        }
    }

    private val inset get() = dp((attr.indent.coerceAtMost(12)) * 9f)

    override fun getLeadingMargin(first: Boolean): Int = when (attr.kind) {
        LineKind.BULLET -> (inset + dp(20f)).toInt()
        LineKind.CHECK, LineKind.DONE -> (inset + dp(CHECK_GUTTER)).toInt()
        LineKind.QUOTE -> (inset + dp(16f)).toInt()
        else -> 0
    }

    override fun drawLeadingMargin(
        c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int,
        text: CharSequence, start: Int, end: Int, first: Boolean, layout: Layout?
    ) {
        val color = p.color
        val style = p.style
        val stroke = p.strokeWidth
        val left = x + inset
        // Tengah huruf kecil di baris itu, supaya tanda sejajar dengan tulisannya.
        val mid = baseline - p.textSize * 0.34f
        when (attr.kind) {
            LineKind.QUOTE -> {
                p.style = Paint.Style.FILL
                p.color = look.green
                c.drawRoundRect(RectF(left + dp(1f), top.toFloat(), left + dp(4f), bottom.toFloat()), dp(1.5f), dp(1.5f), p)
            }
            LineKind.BULLET -> if (first) {
                p.style = Paint.Style.FILL
                p.color = look.accent
                c.drawCircle(left + dp(7f), mid, dp(3f), p)
            }
            LineKind.CHECK, LineKind.DONE -> if (first) {
                val r = dp(10f)
                val cx = left + r + dp(1f)
                if (attr.kind == LineKind.DONE) {
                    p.style = Paint.Style.FILL
                    p.color = look.accent
                    c.drawCircle(cx, mid, r, p)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = dp(2f)
                    p.color = android.graphics.Color.WHITE
                    c.drawPath(Path().apply {
                        moveTo(cx - r * 0.42f, mid + r * 0.03f)
                        lineTo(cx - r * 0.1f, mid + r * 0.36f)
                        lineTo(cx + r * 0.45f, mid - r * 0.32f)
                    }, p)
                } else {
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = dp(1.6f)
                    p.color = look.faint
                    c.drawCircle(cx, mid, r - dp(0.8f), p)
                }
            }
            else -> Unit
        }
        p.color = color
        p.style = style
        p.strokeWidth = stroke
    }

    companion object { const val CHECK_GUTTER = 32f }
}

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
        textSize = 17f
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

    fun bind(state: NoteEditorState, look: RichLook) {
        val fresh = editor !== state
        if (!fresh && this.look == look) return
        val lookChanged = this.look != look
        editor = state
        this.look = look
        state.view = this
        if (lookChanged) {
            setTextColor(look.text)
            highlightColor = (look.accent and 0x00FFFFFF) or 0x55000000
            setLineSpacing(4 * look.density, 1f)
            if (Build.VERSION.SDK_INT >= 29) {
                textCursorDrawable = GradientDrawable().apply { setColor(look.accent); setSize((2 * look.density).toInt(), 1); cornerRadius = look.density }
                listOf(textSelectHandle, textSelectHandleLeft, textSelectHandleRight).forEach { it?.mutate()?.setTint(look.accent) }
            }
        }
        render()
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
            } else {
                val sb = SpannableStringBuilder(target)
                spans(sb, 0, e.rich.lines.size - 1)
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
        val rich = e.rich
        val starts = e.starts()
        val begin = starts[from]
        val finish = if (to + 1 < starts.size) starts[to + 1] else rich.text.length + 1
        if (finish > s.length) return
        s.getSpans(begin, finish, RunSpan::class.java).forEach { s.removeSpan(it) }
        s.getSpans(begin, finish, BlockSpan::class.java).forEach { s.removeSpan(it) }
        for (l in from..to) {
            val a = starts[l]
            val b = if (l + 1 < starts.size) starts[l + 1] - 1 else rich.text.length
            if (rich.lines[l].kind != LineKind.TEXT) s.setSpan(BlockSpan(rich.lines[l], look), a, b + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            var i = a
            while (i < b) {
                val st = rich.styles[i]
                var j = i + 1
                while (j < b && rich.styles[j] == st) j++
                if (st.toInt() != 0) s.setSpan(RunSpan(st.toInt(), look), i, j, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                i = j
            }
        }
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

    /** Atas & bawah kursor (px dari atas kotak). */
    fun caretSpan(): Pair<Float, Float>? {
        val l = layout ?: return null
        val line = l.getLineForOffset(selectionEnd.coerceIn(0, l.text.length))
        return l.getLineTop(line).toFloat() to l.getLineBottom(line).toFloat()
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
            val d = look?.density ?: 1f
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
            if (inserted == "\n" && done.removedLines == 0 && done.insertedLines == 1 && old.lines[oldLine].kind != LineKind.TEXT &&
                old.lineStart(changeStart) == old.lineEnd(changeStart)
            ) {
                s.delete(changeStart, changeStart + 1)
                e.commit(was, old.withLines(oldLine..oldLine) { if (it.indent > 1) it.copy(indent = it.indent - 2) else LineAttr() }, was.ink, null)
                spans(s, oldLine, oldLine)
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
                autoPrefix(e, s)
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
        val next = rich.replace(begin, caret - begin, "").text.withLines(l..l) { LineAttr(kind) }
        // Langkah sendiri: sekali urungkan mengembalikan huruf yang diketik apa adanya.
        e.commit(e.snapshot().copy(start = caret, end = caret), next, e.ink, null)
        s.delete(begin, caret)
        spans(s, l, l)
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
        e.change(e.rich.withLines(l..l) { if (it.indent > 1 && !it.kind.isHeading) it.copy(indent = it.indent - 2) else LineAttr() }, at, at)
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DEL && plainAtCaret()) return true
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
        val formatted = rich.styles.any { it.toInt() != 0 } || rich.lines.any { it.kind != LineKind.TEXT }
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
                checkLine = checkAt(event.x, event.y)
                if (checkLine >= 0) return true
            }
            MotionEvent.ACTION_UP -> if (checkLine >= 0) {
                val l = checkLine
                checkLine = -1
                if (checkAt(event.x, event.y) == l) { onCheckTap(); editor?.toggleCheck(l) }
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

    fun closeKeyboard() {
        ime()?.hideSoftInputFromWindow(windowToken, 0)
        clearFocus()
    }

    private companion object {
        /** Potongan terakhir yang disalin dari catatan biasa, lengkap dengan formatnya. */
        var copied: RichText? = null
    }
}

/** Kotak tulis catatan di dalam Compose. Tingginya mengikuti isi (minimal [minHeight]). */
@Composable
fun RichTextBox(
    state: NoteEditorState,
    placeholder: String,
    minHeight: Dp,
    modifier: Modifier = Modifier,
    onSticker: ((Uri, () -> Unit) -> Unit)? = null,
    onCheckTap: () -> Unit = {}
) {
    val c = Nt.colors
    val density = LocalDensity.current
    val look = RichLook(
        text = c.label.toArgb(), muted = c.secondaryLabel.toArgb(), faint = c.tertiaryLabel.toArgb(),
        accent = c.accent.toArgb(), green = c.green.copy(alpha = 0.7f).toArgb(), codeFill = c.fill.toArgb(), density = density.density
    )
    val minPx = with(density) { minHeight.roundToPx() }
    Box(modifier.fillMaxWidth()) {
        if (state.rich.text.isEmpty() && state.rich.lines[0].kind == LineKind.TEXT) {
            Text(placeholder, fontSize = Nt.size.body, color = c.tertiaryLabel)
        }
        AndroidView(
            factory = { RichEditText(it) },
            update = { v ->
                v.onSticker = onSticker
                v.onCheckTap = onCheckTap
                if (v.minHeight != minPx) v.minHeight = minPx
                v.bind(state, look)
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
    DisposableEffect(state) { onDispose { state.view = null } }
}
