package com.notara.app.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Benda berisi di halaman catatan: gambar, tabel, dan rumus. */
enum class ObjectKind(val code: String) { IMAGE("i"), TABLE("t"), MATH("m") }

/** Letaknya terhadap tulisan. */
enum class ObjectPlace(val code: String, val label: String) {
    INLINE("n", "Di antara paragraf"), FRONT("f", "Di depan tulisan"), BEHIND("b", "Di belakang tulisan")
}

/** Bagian gambar yang ditampilkan, 0..1 dari gambar aslinya. Berkas aslinya tidak pernah dipotong. */
data class Crop(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val isFull: Boolean get() = this == FULL

    companion object {
        val FULL = Crop()
        const val MIN = 0.08f
    }
}

/**
 * v3.0: satu benda di halaman. Ikut [InkDoc], jadi urungkan, simpan otomatis, backup, dan riwayat versi
 * berlaku untuknya tanpa jalur tersendiri.
 *
 * INLINE: menempati ruang di bawah baris [para]; [size] = bagian lebar kolom tulisan (0..1).
 * FRONT/BEHIND: melayang; [x], [y] = titik tengah (dp, dari atas baris [para]) dan [size] = lebar (dp).
 */
data class InkObject(
    /** Unik di satu halaman; coretan di atas gambar menunjuk nomor ini. */
    val id: Int,
    val kind: ObjectKind,
    val place: ObjectPlace = ObjectPlace.INLINE,
    val align: TextAlign = TextAlign.CENTER,
    val size: Float = 1f,
    /** Lebar dibagi tinggi kotak yang tampil. */
    val aspect: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val rotation: Float = 0f,
    /** Id lampiran foto. */
    val ref: Long = 0,
    /** Lebar dibagi tinggi gambar aslinya. */
    val native: Float = 1f,
    val crop: Crop = Crop.FULL,
    /** Perbandingan sisi dilepas: kotaknya bebas, gambarnya mengisi kotak tanpa menjadi gepeng. */
    val free: Boolean = false,
    val caption: String = "",
    /** Isi tabel ([TableData]) atau rumus LaTeX. */
    val text: String = "",
    override val para: Int = 0,
    override val page: Int = 0
) : InkItem() {
    val inline: Boolean get() = place == ObjectPlace.INLINE

    override fun moved(para: Int, dy: Float) = if (inline) copy(para = para) else copy(para = para, y = y + dy)

    /** Perbandingan sisi alami setelah dipotong. */
    val natural: Float get() = if (kind == ObjectKind.IMAGE) (native * crop.width / crop.height).coerceIn(0.05f, 20f) else aspect

    /**
     * Bagian gambar asli yang benar-benar tampil: potongan [crop], dirapatkan lagi di tengah bila kotaknya
     * berbeda bentuk. Jadi gambar tidak pernah ditarik.
     */
    fun shown(): Crop {
        val n = natural
        return when {
            abs(n - aspect) < 0.005f * n -> crop
            n > aspect -> {
                val w = crop.width * aspect / n
                val c = (crop.left + crop.right) / 2
                Crop(c - w / 2, crop.top, c + w / 2, crop.bottom)
            }
            else -> {
                val h = crop.height * n / aspect
                val c = (crop.top + crop.bottom) / 2
                Crop(crop.left, c - h / 2, crop.right, c + h / 2)
            }
        }
    }

    /** Ukuran di kolom selebar [column] dp. [unit] = skala halaman (1 = asli). */
    fun measure(column: Float, unit: Float): ObjectSize {
        val w0 = (if (inline) column * size.coerceIn(MIN_SHARE, 1f) else size * unit).coerceAtLeast(8f)
        val h0 = w0 / aspect.coerceIn(0.05f, 20f)
        val a = Math.toRadians(rotation.toDouble())
        val c = abs(cos(a)).toFloat()
        val s = abs(sin(a)).toFloat()
        val bw = w0 * c + h0 * s
        // Gambar yang diputar tetap muat di kolomnya.
        val k = if (inline && bw > column) column / bw else 1f
        return ObjectSize(w0 * k, h0 * k, bw * k, (w0 * s + h0 * c) * k, if (caption.isBlank()) 0f else CAPTION * unit)
    }

    companion object {
        const val MIN_SHARE = 0.12f
        const val MIN_FLOAT = 48f
        /** Tinggi baris keterangan dan sela atas-bawah gambar di antara paragraf (dp). */
        const val CAPTION = 24f
        const val GAP = 10f
        /** Satuan coretan di atas gambar: lebar gambar asli = segini. */
        const val UNITS = 1000f
        val PRESETS = listOf(0.25f to "Kecil", 0.5f to "Sedang", 0.75f to "Besar", 1f to "Lebar penuh")
    }
}

/** [w] x [h] = kotaknya; [boundW] x [boundH] = ruang yang ditempati setelah diputar (dp). */
class ObjectSize(val w: Float, val h: Float, val boundW: Float, val boundH: Float, val caption: Float) {
    /** Tinggi yang disisihkan di antara paragraf. */
    fun reserve(unit: Float): Float = boundH + caption + InkObject.GAP * 2 * unit
}

/** Letak satu benda di halaman sekarang (dp dari kiri-atas halaman). */
class ObjectBox(val item: InkObject, val cx: Float, val cy: Float, val w: Float, val h: Float) {
    private val a = Math.toRadians(item.rotation.toDouble())
    private val cos = cos(a).toFloat()
    private val sin = sin(a).toFloat()
    private val shown = item.shown()

    /** Satuan gambar per dp layar. */
    val perDp: Float = shown.width * InkObject.UNITS / w

    /** Titik halaman ke satuan gambar asli. */
    fun toImage(x: Float, y: Float): Pair<Float, Float> {
        val dx = x - cx
        val dy = y - cy
        val lx = dx * cos + dy * sin + w / 2
        val ly = -dx * sin + dy * cos + h / 2
        return shown.left * InkObject.UNITS + lx * perDp to shown.top * InkObject.UNITS / item.native + ly * perDp
    }

    /** Satuan gambar asli ke titik halaman. */
    fun toPage(ix: Float, iy: Float): Pair<Float, Float> {
        val lx = (ix - shown.left * InkObject.UNITS) / perDp - w / 2
        val ly = (iy - shown.top * InkObject.UNITS / item.native) / perDp - h / 2
        return cx + lx * cos - ly * sin to cy + lx * sin + ly * cos
    }

    fun contains(x: Float, y: Float, slack: Float = 0f): Boolean {
        val dx = x - cx
        val dy = y - cy
        return abs(dx * cos + dy * sin) <= w / 2 + slack && abs(-dx * sin + dy * cos) <= h / 2 + slack
    }
}

/** Isi tabel sederhana. */
data class TableData(val rows: List<List<String>>, val header: Boolean = true) {
    val columns: Int get() = rows.maxOfOrNull { it.size } ?: 0

    fun encode(): String = (if (header) "h" else "-") + rows.joinToString("") { r -> "\u001E" + r.joinToString("\u001F") { it.replace(Regex("[\u001E\u001F]"), " ") } }

    fun with(row: Int, col: Int, text: String) = copy(rows = rows.mapIndexed { r, cells -> if (r != row) cells else cells.mapIndexed { c, t -> if (c == col) text else t } })
    fun addRow(at: Int) = copy(rows = rows.toMutableList().apply { add(at.coerceIn(0, size), List(columns) { "" }) })
    fun addColumn(at: Int) = copy(rows = rows.map { it.toMutableList().apply { add(at.coerceIn(0, size), "") } })
    fun removeRow(at: Int) = if (rows.size <= 1) this else copy(rows = rows.filterIndexed { i, _ -> i != at })
    fun removeColumn(at: Int) = if (columns <= 1) this else copy(rows = rows.map { it.filterIndexed { i, _ -> i != at } })

    fun toMarkdown(): String {
        fun row(cells: List<String>) = cells.joinToString(" | ", "| ", " |") { it.replace("|", "\\|").replace("\n", " ") }
        val head = if (header) rows.first() else List(columns) { "" }
        val body = if (header) rows.drop(1) else rows
        return (listOf(row(head), List(columns) { "---" }.joinToString(" | ", "| ", " |")) + body.map(::row)).joinToString("\n")
    }

    fun plain(): String = rows.joinToString("\n") { it.joinToString("\t") }

    companion object {
        const val MAX_ROWS = 60
        const val MAX_COLUMNS = 8
        fun empty(rows: Int = 3, columns: Int = 3) = TableData(List(rows) { List(columns) { "" } })

        fun decode(text: String): TableData {
            val rows = text.drop(1).split('\u001E').drop(1).map { it.split('\u001F') }
            if (rows.isEmpty()) return empty()
            val n = rows.maxOf { it.size }
            return TableData(rows.map { r -> r + List(n - r.size) { "" } }, text.startsWith("h"))
        }
    }
}
