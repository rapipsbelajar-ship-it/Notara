package com.notara.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.notara.app.data.InkDoc
import com.notara.app.data.InkFrame
import com.notara.app.data.InkItem
import com.notara.app.data.InkObject
import com.notara.app.data.InkSticker
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteSheet
import com.notara.app.data.ObjectBox
import com.notara.app.data.ObjectKind
import com.notara.app.data.ObjectPlace
import com.notara.app.data.PaperKind
import com.notara.app.data.PaperTone
import com.notara.app.data.RichText
import com.notara.app.data.TableData
import com.notara.app.media.AttachmentStore
import com.notara.app.media.StickerStore
import com.notara.app.ui.kit.NotaraColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import kotlin.math.hypot
import kotlin.math.roundToInt

/** v3.0: catatan jadi teks, Markdown, TXT, atau PDF. Semuanya dirangkai di HP. */
object NoteExport {
    class Job(val note: Note, val rich: RichText, val sheet: NoteSheet, val ink: InkDoc, val photos: Map<Long, NoteAttachment>)

    suspend fun share(context: Context, job: Job, kind: ExportKind) {
        if (kind == ExportKind.TEXT) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, job.note.title).putExtra(Intent.EXTRA_TEXT, text(job, markdown = false))
            context.startActivity(Intent.createChooser(send, "Bagikan catatan"))
            return
        }
        val (ending, mime) = when (kind) { ExportKind.PDF -> "pdf" to "application/pdf"; ExportKind.MARKDOWN -> "md" to "text/markdown"; else -> "txt" to "text/plain" }
        val file = withContext(Dispatchers.Default) {
            // Setiap ekspor punya foldernya sendiri supaya nama filenya tetap enak dibaca.
            val dir = File(context.cacheDir, "shared/${System.currentTimeMillis()}").apply { mkdirs() }
            File(dir, "${fileName(job.note.title)}.$ending").also { f ->
                if (kind == ExportKind.PDF) f.outputStream().buffered().use { NotePdf(context, job).write(it) } else f.writeText(text(job, markdown = kind == ExportKind.MARKDOWN))
            }
        }
        val uri: Uri = androidx.core.content.FileProvider.getUriForFile(context, com.notara.app.MainActivity.FILE_AUTHORITY, file)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, job.note.title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, "Bagikan ${ending.uppercase()}"))
    }

    fun fileName(title: String): String = title.trim().replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s+"), " ").trim(' ', '.').take(60).ifEmpty { "Catatan Notara" }

    /** Judul, isi, lalu tabel dan rumus di tempatnya masing-masing. */
    fun text(job: Job, markdown: Boolean): String {
        val out = StringBuilder()
        if (job.note.title.isNotBlank()) out.append(if (markdown) "# " else "").append(job.note.title).append("\n\n")
        val rows = if (markdown) RichText.rows(job.rich.toMarkdown()) else RichText.rows(job.rich.toMarkdown()).map { RichText.plain(it) }
        val things = job.ink.objects.groupBy { it.para }
        fun put(o: InkObject) {
            val caption = o.caption.trim()
            when (o.kind) {
                ObjectKind.TABLE -> TableData.decode(o.text).let { out.append('\n').append(if (markdown) it.toMarkdown() else it.plain()).append('\n') }
                ObjectKind.MATH -> out.append('\n').append(if (markdown) "$$" + o.text + "$$" else o.text).append('\n')
                ObjectKind.IMAGE -> out.append('\n').append(if (caption.isEmpty()) "[Gambar]" else "[Gambar: $caption]").append('\n')
            }
            if (caption.isNotEmpty() && o.kind != ObjectKind.IMAGE) out.append(caption).append('\n')
        }
        things[InkItem.HEADER]?.forEach(::put)
        rows.forEachIndexed { i, r ->
            out.append(r).append('\n')
            things[i]?.forEach(::put)
        }
        return out.toString().trimEnd() + "\n"
    }
}

/**
 * Halaman catatan jadi PDF. Ditata ulang dengan huruf, lebar, dan jarak yang sama seperti di layar, jadi
 * coretan tetap menempel di kata yang sama. Dipotong per halaman di sela baris.
 */
class NotePdf(private val context: Context, private val job: NoteExport.Job) {
    /** Kerapatan penataan: dua titik per dp cukup halus untuk letak huruf. */
    private val d = 2f
    private val tone = if (job.sheet.paper.tone == PaperTone.DEFAULT) PaperTone.WHITE else job.sheet.paper.tone
    private val colors: NotaraColors = paperColors(tone, notaraColors(false, 0), 0)
    private val wide = (if (job.ink.pageWidth > 0) job.ink.pageWidth else PLAIN_WIDTH).toFloat()
    private val side = 24f
    private val left = if (job.sheet.paper.kind == PaperKind.CORNELL) CORNELL_CUE + 10f else side
    private val column = wide - left - side

    private val look: RichLook
    private val head: StaticLayout
    private val about: StaticLayout
    private val body: StaticLayout
    private val spannable: android.text.Spanned
    private val bodyTop: Float
    private val reserved: Map<Int, Int>
    private val starts = job.rich.starts()
    private val frame: InkFrame
    private val height: Float

    init {
        NoteFonts.init(context)
        val base = job.sheet.base
        val ink = job.ink.look
        val sizeUnit = d * (if (ink.scale > 0) ink.scale else 100) / 100f
        look = RichLook(
            text = if (base.color != 0) inkColor(colors, base.color).toArgb() else colors.label.toArgb(), muted = colors.secondaryLabel.toArgb(), faint = colors.tertiaryLabel.toArgb(),
            accent = colors.accent.toArgb(), onAccent = colors.onTint.toArgb(), rule = colors.accent.copy(alpha = 0.55f).toArgb(), codeFill = colors.fill.toArgb(), unit = d,
            textPx = (if (base.size > 0) base.size.toFloat() else if (ink.inter) 16.5f else 17f) * sizeUnit, leadingPx = (if (ink.inter) 5f else 4f) * d, sizeUnit = sizeUnit, base = base,
            legacy = !ink.inter, palette = InkColorNames.indices.map { inkColor(colors, it).toArgb() }, marks = InkColorNames.indices.map { markColor(colors, it).toArgb() }, snapPx = if (job.sheet.paper.sits) paperGapPx(job.sheet.paper, d).toFloat() else 0f
        )
        val inner = ((wide - side * 2) * d).roundToInt()
        about = plain(Fmt.fullDate(job.note.updatedAt).replaceFirstChar { it.uppercase() }, 13f, colors.secondaryLabel, inner, NoteFonts.get("", 400, false))
        head = plain(job.note.title, 26f, colors.label, inner, NoteFonts.get(NoteFonts.HEADING, 700, false))
        reserved = job.ink.reserves(column, 1f).mapValues { (_, dp) ->
            val px = dp * d
            if (look.snapPx > 0f) (kotlin.math.ceil(px / look.snapPx) * look.snapPx).toInt() else px.toInt()
        }
        spannable = richSpannable(job.rich, look, reserved)
        val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = look.textPx; color = look.text; typeface = look.body; letterSpacing = base.spacing / 100f }
        body = StaticLayout.Builder.obtain(spannable, 0, spannable.length, paint, (column * d).roundToInt())
            .setLineSpacing(if (look.snapPx > 0f) 0f else look.leadingPx, 1f).setIncludePad(true)
            .apply { if (Build.VERSION.SDK_INT >= 26 && base.justify) setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD) }.build()
        bodyTop = (6f + about.height / d + 6f + (if (job.note.title.isBlank()) 0f else head.height / d) + 12f)
        val metrics = BodyMetrics(wide, bodyTop, left, column, 1f, ::paraTop, ::paraBottom) { (reserved[it] ?: 0) / d }
        val boxes = HashMap<Int, ObjectBox?>()
        frame = InkFrame(wide.roundToInt(), { id -> boxes.getOrPut(id) { job.ink.obj(id)?.let { metrics.box(it, job.ink.items) } } }) { p -> if (p == InkItem.HEADER) 0f else bodyTop + paraTop(p) }
        val low = job.ink.items.maxOfOrNull { item ->
            when (item) {
                is InkStroke -> if (item.host != 0) 0f else frame.topOf(item.para) + frame.scale(item) * (item.bottom + item.width)
                is InkSticker -> frame.topOf(item.para) + frame.scale(item) * (item.y + item.size / 2)
                is InkObject -> frame.boxOf(item.id)?.let { it.cy + hypot(it.w, it.h) / 2 + InkObject.CAPTION }?.takeIf { !item.inline } ?: 0f
            }
        } ?: 0f
        height = maxOf(bodyTop + body.height / d, low + 8f)
    }

    private fun plain(text: String, size: Float, color: Color, width: Int, face: android.graphics.Typeface): StaticLayout {
        val p = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = size * d; this.color = color.toArgb(); typeface = face }
        return StaticLayout.Builder.obtain(text, 0, text.length, p, width).setIncludePad(false).build()
    }

    private fun paraTop(p: Int): Float {
        val l = p.coerceIn(0, starts.size - 1)
        return (body.getLineTop(body.getLineForOffset(starts[l])) + if (l == 0) reserved[InkItem.HEADER] ?: 0 else 0) / d
    }
    private fun paraBottom(p: Int): Float {
        val l = p.coerceIn(0, starts.size - 1)
        val end = if (l + 1 < starts.size) starts[l + 1] - 1 else job.rich.text.length
        return (body.getLineBottom(body.getLineForOffset(end)) - if (look.snapPx == 0f) look.leadingPx else 0f) / d
    }

    /** Batas tiap halaman (dp dari atas), dipotong di sela baris selama masuk akal. */
    fun cuts(room: Float): List<Float> {
        val out = arrayListOf(0f)
        while (height - out.last() > room) {
            val from = out.last()
            val limit = from + room
            var line = body.getLineForVertical(((limit - bodyTop) * d).toInt().coerceAtLeast(0))
            while (line >= 0 && bodyTop + body.getLineBottom(line) / d > limit) line--
            val at = if (line < 0) limit else bodyTop + body.getLineBottom(line) / d
            // Satu gambar yang lebih tinggi dari halaman terpaksa terpotong.
            out += if (at - from < room * 0.35f) limit else at
        }
        out += height
        return out
    }

    fun write(to: OutputStream) {
        val w = (wide * POINTS).roundToInt()
        val h = (wide * RATIO * POINTS).roundToInt()
        val margin = 30f
        val pages = cuts(wide * RATIO - margin * 2)
        val pdf = PdfDocument()
        try {
            for (i in 0 until pages.size - 1) {
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                page.canvas.scale(POINTS / d, POINTS / d)
                draw(page.canvas, pages[i], pages[i + 1], margin, wide * RATIO)
                pdf.finishPage(page)
            }
            pdf.writeTo(to)
        } finally { pdf.close() }
    }

    /** Gambar bagian [from]..[to] dp ke [canvas] (satuan px penataan). */
    fun draw(canvas: android.graphics.Canvas, from: Float, to: Float, margin: Float, tall: Float) {
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, Canvas(canvas), Size(wide * d, tall * d)) {
            drawRect(colors.background)
            translate(0f, (margin - from) * d) {
                // Garis kertas mengisi halaman penuh, tulisannya hanya bagiannya sendiri.
                paperLines(job.sheet.paper, 1f, maxOf(0f, from - margin) * d, (from - margin + tall) * d, wide * d, bodyTop * d, colors)
                clipRect(0f, (from - if (from == 0f) margin else 0f) * d, wide * d, (to + if (to >= height) margin else 0f) * d) { content(from, to) }
            }
        }
    }

    private fun DrawScope.content(from: Float, to: Float) {
        val items = job.ink.items
        items.forEach { if (it is InkObject && it.place == ObjectPlace.BEHIND) thing(it, from, to) }
        items.forEach { if (it is InkStroke && it.host == 0 && it.tool == InkTool.HIGHLIGHT) stroke(it, from, to) }
        if (from == 0f) drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save(); n.translate(side * d, 6 * d); about.draw(n); n.translate(0f, about.height + 6 * d); if (job.note.title.isNotBlank()) head.draw(n); n.restore()
        }
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.save()
            n.translate(left * d, bodyTop * d)
            TextBackground().draw(n, body, spannable, look, ((from - bodyTop) * d).toInt().coerceAtLeast(0), ((to - bodyTop) * d).toInt().coerceAtLeast(0), emptyList(), 0)
            body.draw(n)
            n.restore()
        }
        items.forEach { if (it is InkObject && it.place != ObjectPlace.BEHIND) thing(it, from, to) }
        items.forEach { if (it is InkSticker) sticker(it, from, to) }
        items.forEach { if (it is InkStroke && it.host == 0 && it.tool != InkTool.HIGHLIGHT) stroke(it, from, to) }
    }

    private fun DrawScope.stroke(s: InkStroke, from: Float, to: Float) {
        val k = frame.scale(s)
        val top = frame.topOf(s.para)
        if (top + (s.bottom + s.width) * k < from || top + (s.top - s.width) * k > to) return
        translate(0f, top * d) { inkStroke(s, InkPaths.build(s, k * d), k * d, colors) }
    }

    private fun DrawScope.sticker(s: InkSticker, from: Float, to: Float) {
        val k = frame.scale(s)
        val y = frame.topOf(s.para) + s.y * k
        val r = s.size * k / 2
        if (y + r * 1.5f < from || y - r * 1.5f > to) return
        val bitmap = StickerStore.bitmap(context, s.key) ?: return
        val fit = minOf(s.size * k * d / bitmap.width, s.size * k * d / bitmap.height)
        val size = IntSize((bitmap.width * fit).roundToInt(), (bitmap.height * fit).roundToInt())
        rotate(s.rotation, Offset(s.x * k * d, y * d)) {
            drawImage(bitmap, IntOffset.Zero, IntSize(bitmap.width, bitmap.height), IntOffset((s.x * k * d - size.width / 2f).roundToInt(), (y * d - size.height / 2f).roundToInt()), size)
        }
    }

    private fun DrawScope.thing(o: InkObject, from: Float, to: Float) {
        val b = frame.boxOf(o.id) ?: return
        val r = hypot(b.w, b.h) / 2
        if (b.cy + r + InkObject.CAPTION < from || b.cy - r > to) return
        val w = b.w * d
        val h = b.h * d
        rotate(o.rotation, Offset(b.cx * d, b.cy * d)) {
            translate(b.cx * d - w / 2, b.cy * d - h / 2) {
                when (o.kind) {
                    ObjectKind.IMAGE -> {
                        val bitmap: ImageBitmap = job.photos[o.ref]?.let { AttachmentStore.loadBitmap(context, it.fileName, 1600) } ?: return@translate
                        val round = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(8 * d))) }
                        clipPath(round) {
                            sized(this, Size(w, h)) { drawPhoto(bitmap, o); drawHosted(job.ink.items, o, InkPaths(), colors) }
                        }
                    }
                    ObjectKind.TABLE -> {
                        val ref = o.native * 100
                        val p = TablePainter(TableData.decode(o.text), ref * d, d, job.sheet.base.font, colors.label.toArgb(), colors.separator.toArgb(), colors.accentWash.toArgb())
                        val k = minOf(w / (ref * d), h / p.height)
                        scale(k, Offset.Zero) { drawIntoCanvas { p.draw(it.nativeCanvas) } }
                    }
                    ObjectKind.MATH -> {
                        val m = MathPainter(colors.label.toArgb()).layout(o.text, MATH_SIZE * d)
                        val k = minOf(w / (m.width + 16 * d), h / (m.height + 12 * d))
                        translate(w / 2 - m.width * k / 2, h / 2 - m.height * k / 2) { scale(k, Offset.Zero) { drawIntoCanvas { m.draw(it.nativeCanvas, 0f, m.ascent) } } }
                    }
                }
            }
        }
        if (o.caption.isNotBlank()) {
            val bound = o.measure(column, 1f).boundH
            val t = plain(o.caption, 13f, colors.secondaryLabel, (column * d).roundToInt(), NoteFonts.get("", 400, false))
            val tw = t.getLineWidth(0)
            drawIntoCanvas { c -> val n = c.nativeCanvas; n.save(); n.translate(b.cx * d - tw / 2, (b.cy + bound / 2 + 4) * d); t.draw(n); n.restore() }
        }
    }

    /** Jalankan [block] dengan ukuran [size], karena gambar mengisi seluruh bidangnya. */
    private inline fun sized(scope: DrawScope, size: Size, block: DrawScope.() -> Unit) {
        val old = scope.drawContext.size
        scope.drawContext.size = size
        try { scope.block() } finally { scope.drawContext.size = old }
    }

    companion object {
        /** Lebar halaman tanpa coretan (dp): hurufnya jadi sekitar 12 poin di kertas A4. */
        const val PLAIN_WIDTH = 760
        const val POINTS = 595f / PLAIN_WIDTH
        const val RATIO = 1.4142f
    }
}
