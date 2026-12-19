package com.notara.app.finance

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.notara.app.data.FinanceReport
import com.notara.app.data.FinanceTx
import com.notara.app.data.Money
import com.notara.app.data.TxType
import java.io.OutputStream

/**
 * v1.8: laporan keuangan bulanan sebagai PDF (A4), digambar dengan PdfDocument
 * bawaan Android, tanpa pustaka tambahan. Halaman bertambah otomatis bila
 * daftar transaksinya panjang.
 */
object ReportPdf {

    private const val PAGE_W = 595 // A4 dalam poin (1/72 inci)
    private const val PAGE_H = 842
    private const val MARGIN = 40f
    private const val BOTTOM = PAGE_H - 48f

    private val accent = Color.rgb(0, 122, 255)
    private val green = Color.rgb(36, 138, 61)
    private val red = Color.rgb(215, 0, 21)
    private val gray = Color.rgb(110, 110, 115)
    private val line = Color.rgb(220, 220, 225)
    private val band = Color.rgb(242, 242, 247)

    private fun paint(size: Float, bold: Boolean = false, color: Int = Color.BLACK, align: Paint.Align = Paint.Align.LEFT) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            this.color = color
            textAlign = align
        }

    fun write(report: FinanceReport.Report, out: OutputStream) {
        val doc = PdfDocument()
        try {
            Writer(doc, report).render()
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }

    private class Writer(val doc: PdfDocument, val report: FinanceReport.Report) {
        private var pageNumber = 0
        private var page: PdfDocument.Page? = null
        private lateinit var canvas: Canvas
        private var y = 0f
        private val month = FinanceReport.monthLabel(report.monthStart)

        private val body = paint(10f)
        private val bodyGray = paint(9f, color = gray)
        private val bodyRight = paint(10f, align = Paint.Align.RIGHT)
        private val bold = paint(10f, bold = true)
        private val boldRight = paint(10f, bold = true, align = Paint.Align.RIGHT)
        private val section = paint(13f, bold = true)
        private val linePaint = Paint().apply { color = line; strokeWidth = 0.6f }
        private val bandPaint = Paint().apply { color = band; style = Paint.Style.FILL }

        fun render() {
            newPage()
            title()
            summary()
            categories("Pengeluaran per kategori", report.expenseByCategory, report.expense, red)
            categories("Pemasukan per kategori", report.incomeByCategory, report.income, green)
            budgets()
            transactions()
            finishPage()
        }

        private fun newPage() {
            finishPage()
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
            val p = doc.startPage(info)
            page = p
            canvas = p.canvas
            y = MARGIN
            if (pageNumber > 1) {
                canvas.drawText("Laporan keuangan $month (lanjutan)", MARGIN, y + 10f, bodyGray)
                y += 26f
            }
        }

        private fun finishPage() {
            val p = page ?: return
            canvas.drawText("Notara · $month · halaman $pageNumber", PAGE_W / 2f, PAGE_H - 24f, paint(8f, color = gray, align = Paint.Align.CENTER))
            doc.finishPage(p)
            page = null
        }

        private fun ensure(space: Float) {
            if (y + space > BOTTOM) newPage()
        }

        private fun title() {
            canvas.drawText("Laporan Keuangan", MARGIN, y + 20f, paint(22f, bold = true))
            y += 40f
            canvas.drawText(month, MARGIN, y, paint(13f, color = accent))
            y += 16f
            canvas.drawText(
                "Dibuat ${FinanceReport.dateLabel(System.currentTimeMillis())} · hanya transaksi yang sudah dicek",
                MARGIN, y, bodyGray
            )
            y += 22f
        }

        private fun summary() {
            val boxW = (PAGE_W - 2 * MARGIN - 20f) / 3f
            val items = listOf(
                Triple("Pemasukan", report.income, green),
                Triple("Pengeluaran", report.expense, red),
                Triple("Selisih", report.net, if (report.net < 0) red else Color.BLACK)
            )
            items.forEachIndexed { i, (label, value, color) ->
                val left = MARGIN + i * (boxW + 10f)
                canvas.drawRoundRect(left, y, left + boxW, y + 54f, 8f, 8f, bandPaint)
                canvas.drawText(label, left + 10f, y + 18f, bodyGray)
                canvas.drawText(Money.format(value), left + 10f, y + 40f, paint(14f, bold = true, color = color))
            }
            y += 70f
            row("Saldo di akhir bulan", Money.format(report.balanceAtEnd))
            row("Transfer antar-dompet", Money.format(report.transfers))
            row("Jumlah transaksi", report.transactions.size.toString())
            if (report.pendingCount > 0) {
                ensure(16f)
                canvas.drawText("${report.pendingCount} transaksi otomatis belum dicek dan tidak dihitung.", MARGIN, y + 10f, bodyGray)
                y += 16f
            }
        }

        private fun row(label: String, value: String) {
            ensure(18f)
            canvas.drawText(label, MARGIN, y + 11f, body)
            canvas.drawText(value, PAGE_W - MARGIN, y + 11f, bodyRight)
            y += 16f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
            y += 2f
        }

        private fun heading(text: String) {
            ensure(46f)
            y += 18f
            canvas.drawText(text, MARGIN, y + 12f, section)
            y += 20f
        }

        private fun categories(title: String, items: List<Pair<String, Long>>, total: Long, color: Int) {
            if (items.isEmpty()) return
            heading(title)
            val barPaint = Paint().apply { this.color = color; alpha = 170 }
            items.forEach { (name, sum) ->
                ensure(20f)
                val fraction = if (total > 0) sum.toFloat() / total else 0f
                canvas.drawText(fit(name.ifBlank { "Lainnya" }, body, 170f), MARGIN, y + 11f, body)
                val barLeft = MARGIN + 180f
                val barMax = 200f
                canvas.drawRoundRect(barLeft, y + 3f, barLeft + barMax, y + 11f, 4f, 4f, bandPaint)
                canvas.drawRoundRect(barLeft, y + 3f, barLeft + (barMax * fraction).coerceAtLeast(2f), y + 11f, 4f, 4f, barPaint)
                canvas.drawText("${Math.round(fraction * 100)}%", barLeft + barMax + 28f, y + 11f, paint(9f, color = gray, align = Paint.Align.RIGHT))
                canvas.drawText(Money.format(sum), PAGE_W - MARGIN, y + 11f, bodyRight)
                y += 18f
            }
        }

        private fun budgets() {
            if (report.budgets.isEmpty()) return
            heading("Anggaran")
            tableHeader(listOf(Col("Kategori", MARGIN), Col("Batas", 330f, true), Col("Terpakai", 440f, true), Col("Sisa", PAGE_W - MARGIN, true)))
            report.budgets.forEach { b ->
                ensure(18f)
                canvas.drawText(fit(b.category, body, 200f), MARGIN, y + 11f, body)
                canvas.drawText(Money.format(b.limit), 330f, y + 11f, bodyRight)
                canvas.drawText(Money.format(b.spent), 440f, y + 11f, bodyRight)
                canvas.drawText(
                    Money.format(b.remaining), PAGE_W - MARGIN, y + 11f,
                    paint(10f, color = if (b.remaining < 0) red else Color.BLACK, align = Paint.Align.RIGHT)
                )
                y += 16f
                canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
                y += 2f
            }
        }

        private inner class Col(val label: String, val x: Float, val right: Boolean = false)

        private fun tableHeader(columns: List<Col>) {
            ensure(22f)
            canvas.drawRect(MARGIN - 4f, y, PAGE_W - MARGIN + 4f, y + 18f, bandPaint)
            columns.forEach { col ->
                canvas.drawText(col.label, col.x, y + 13f, if (col.right) boldRight else bold)
            }
            y += 22f
        }

        private val txColumns by lazy {
            listOf(Col("Tanggal", MARGIN), Col("Keterangan", 112f), Col("Kategori", 300f), Col("Dompet", 400f), Col("Nominal", PAGE_W - MARGIN, true))
        }

        private fun transactions() {
            heading("Daftar transaksi")
            if (report.transactions.isEmpty()) {
                canvas.drawText("Tidak ada transaksi bulan ini.", MARGIN, y + 11f, bodyGray)
                y += 18f
                return
            }
            tableHeader(txColumns)
            report.transactions.forEach { tx ->
                if (y + 18f > BOTTOM) {
                    newPage()
                    tableHeader(txColumns)
                }
                canvas.drawText(FinanceReport.dateLabel(tx.occurredAt), MARGIN, y + 11f, paint(9f))
                val desc = FinanceReport.description(tx).ifBlank { tx.txType.label }
                canvas.drawText(fit(desc, body, 182f), 112f, y + 11f, body)
                canvas.drawText(fit(tx.category, body, 94f), 300f, y + 11f, body)
                canvas.drawText(fit(FinanceReport.walletLabel(tx), body, 90f), 400f, y + 11f, body)
                canvas.drawText(signed(tx), PAGE_W - MARGIN, y + 11f, amountPaint(tx))
                y += 16f
                canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
                y += 2f
            }
            ensure(40f)
            y += 6f
            canvas.drawText("Total pemasukan", 300f, y + 11f, bold)
            canvas.drawText(Money.format(report.income), PAGE_W - MARGIN, y + 11f, boldRight)
            y += 16f
            canvas.drawText("Total pengeluaran", 300f, y + 11f, bold)
            canvas.drawText(Money.format(report.expense), PAGE_W - MARGIN, y + 11f, boldRight)
            y += 16f
        }

        private fun signed(tx: FinanceTx): String = when (tx.txType) {
            TxType.INCOME -> "+" + Money.format(tx.amount)
            TxType.EXPENSE -> "-" + Money.format(tx.amount)
            TxType.TRANSFER -> Money.format(tx.amount)
        }

        private fun amountPaint(tx: FinanceTx): Paint = when (tx.txType) {
            TxType.INCOME -> paint(10f, color = green, align = Paint.Align.RIGHT)
            TxType.EXPENSE -> bodyRight
            TxType.TRANSFER -> paint(10f, color = gray, align = Paint.Align.RIGHT)
        }

        /** Potong teks dengan "…" agar muat di lebar kolom. */
        private fun fit(text: String, p: Paint, width: Float): String {
            val clean = text.replace('\n', ' ').trim()
            if (p.measureText(clean) <= width) return clean
            var end = clean.length
            while (end > 0 && p.measureText(clean.substring(0, end) + "…") > width) end--
            return clean.substring(0, end).trimEnd() + "…"
        }
    }
}
