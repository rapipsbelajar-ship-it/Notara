package com.notara.app.data

import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * v1.8: laporan keuangan satu bulan (dipakai untuk ekspor PDF dan Excel).
 * Hanya transaksi yang sudah dicek yang dihitung, sama seperti ringkasan di tab Keuangan.
 * Logika murni, diuji unit test.
 */
object FinanceReport {

    data class BudgetLine(val category: String, val limit: Long, val spent: Long) {
        val remaining: Long get() = limit - spent
    }

    data class Report(
        val monthStart: Long,
        val monthEnd: Long,
        val income: Long,
        val expense: Long,
        val transfers: Long,
        val pendingCount: Int,
        val balanceAtEnd: Long,
        val expenseByCategory: List<Pair<String, Long>>,
        val incomeByCategory: List<Pair<String, Long>>,
        val budgets: List<BudgetLine>,
        /** Transaksi bulan itu, urut dari yang paling awal. */
        val transactions: List<FinanceTx>
    ) {
        val net: Long get() = income - expense
    }

    fun build(all: List<FinanceTx>, budgets: List<Budget>, monthStart: Long): Report {
        val start = FinanceMath.monthStart(monthStart)
        val end = FinanceMath.addMonths(start, 1)
        val confirmed = all.filter { !it.pending }
        val inMonth = confirmed.filter { it.occurredAt in start until end && it.amount > 0 }
        val summary = FinanceMath.summary(confirmed, start, end)
        return Report(
            monthStart = start,
            monthEnd = end,
            income = summary.income,
            expense = summary.expense,
            transfers = inMonth.filter { it.txType == TxType.TRANSFER }.sumOf { it.amount },
            pendingCount = all.count { it.pending && it.occurredAt in start until end },
            balanceAtEnd = FinanceMath.balance(confirmed.filter { it.occurredAt < end }),
            expenseByCategory = FinanceMath.categoryTotals(confirmed, TxType.EXPENSE, start, end),
            incomeByCategory = FinanceMath.categoryTotals(confirmed, TxType.INCOME, start, end),
            budgets = FinanceMath.budgetStatus(confirmed, budgets, start)
                .map { BudgetLine(it.budget.category, it.budget.monthlyLimit, it.spent) },
            transactions = inMonth.sortedWith(compareBy<FinanceTx> { it.occurredAt }.thenBy { it.id })
        )
    }

    private val locale = Locale("id", "ID")

    fun monthLabel(monthStart: Long): String =
        SimpleDateFormat("MMMM yyyy", locale).format(Date(monthStart)).replaceFirstChar { it.titlecase(locale) }

    /** Nama file: Notara-laporan-2026-12.pdf */
    fun fileName(monthStart: Long, extension: String): String =
        "Notara-laporan-" + SimpleDateFormat("yyyy-MM", Locale.US).format(Date(monthStart)) + "." + extension

    fun dateLabel(millis: Long): String = SimpleDateFormat("dd/MM/yyyy HH.mm", locale).format(Date(millis))

    fun typeLabel(tx: FinanceTx): String = tx.txType.label

    fun description(tx: FinanceTx): String = buildString {
        append(tx.note.trim())
        if (tx.pending) append(if (isEmpty()) "(perlu dicek)" else " (perlu dicek)")
    }

    fun walletLabel(tx: FinanceTx): String =
        if (tx.txType == TxType.TRANSFER && tx.toWallet.isNotBlank()) "${tx.wallet} → ${tx.toWallet}" else tx.wallet

    // ------------------------------------------------------------ Excel

    /** Tulis laporan sebagai file Excel (.xlsx) dengan dua lembar: Ringkasan dan Transaksi. */
    fun writeXlsx(report: Report, out: OutputStream) {
        val month = monthLabel(report.monthStart)
        val summary = mutableListOf<List<Xlsx.Cell>>()
        summary.add(listOf(Xlsx.Cell.Text("Laporan keuangan $month", Xlsx.STYLE_TITLE)))
        summary.add(listOf(Xlsx.Cell.Text("Dibuat oleh Notara, ${dateLabel(System.currentTimeMillis())}")))
        summary.add(emptyList())
        summary.add(listOf(Xlsx.Cell.Text("Ringkasan", Xlsx.STYLE_BOLD)))
        summary.add(listOf(Xlsx.Cell.Text("Pemasukan"), Xlsx.Cell.Number(report.income, Xlsx.STYLE_MONEY)))
        summary.add(listOf(Xlsx.Cell.Text("Pengeluaran"), Xlsx.Cell.Number(report.expense, Xlsx.STYLE_MONEY)))
        summary.add(listOf(Xlsx.Cell.Text("Selisih", Xlsx.STYLE_BOLD), Xlsx.Cell.Number(report.net, Xlsx.STYLE_MONEY_BOLD)))
        summary.add(listOf(Xlsx.Cell.Text("Transfer antar-dompet"), Xlsx.Cell.Number(report.transfers, Xlsx.STYLE_MONEY)))
        summary.add(listOf(Xlsx.Cell.Text("Saldo di akhir bulan"), Xlsx.Cell.Number(report.balanceAtEnd, Xlsx.STYLE_MONEY)))
        summary.add(listOf(Xlsx.Cell.Text("Jumlah transaksi"), Xlsx.Cell.Number(report.transactions.size.toLong())))
        if (report.pendingCount > 0) {
            summary.add(listOf(Xlsx.Cell.Text("${report.pendingCount} transaksi otomatis belum dicek dan tidak dihitung.")))
        }
        fun categorySection(title: String, items: List<Pair<String, Long>>, total: Long) {
            if (items.isEmpty()) return
            summary.add(emptyList())
            summary.add(listOf(Xlsx.Cell.Text(title, Xlsx.STYLE_BOLD), Xlsx.Cell.Text("Nominal", Xlsx.STYLE_BOLD), Xlsx.Cell.Text("Porsi", Xlsx.STYLE_BOLD)))
            items.forEach { (name, sum) ->
                summary.add(listOf(
                    Xlsx.Cell.Text(name.ifBlank { "Tanpa kategori" }),
                    Xlsx.Cell.Number(sum, Xlsx.STYLE_MONEY),
                    Xlsx.Cell.Decimal(if (total > 0) sum.toDouble() / total else 0.0, Xlsx.STYLE_PERCENT)
                ))
            }
        }
        categorySection("Pengeluaran per kategori", report.expenseByCategory, report.expense)
        categorySection("Pemasukan per kategori", report.incomeByCategory, report.income)
        if (report.budgets.isNotEmpty()) {
            summary.add(emptyList())
            summary.add(listOf("Anggaran", "Batas", "Terpakai", "Sisa").map { Xlsx.Cell.Text(it, Xlsx.STYLE_BOLD) })
            report.budgets.forEach { b ->
                summary.add(listOf(
                    Xlsx.Cell.Text(b.category),
                    Xlsx.Cell.Number(b.limit, Xlsx.STYLE_MONEY),
                    Xlsx.Cell.Number(b.spent, Xlsx.STYLE_MONEY),
                    Xlsx.Cell.Number(b.remaining, Xlsx.STYLE_MONEY)
                ))
            }
        }

        val header = listOf("Tanggal", "Jenis", "Kategori", "Dompet", "Keterangan", "Pemasukan", "Pengeluaran", "Transfer")
        val txRows = mutableListOf<List<Xlsx.Cell>>()
        txRows.add(header.map { Xlsx.Cell.Text(it, Xlsx.STYLE_HEADER) })
        report.transactions.forEach { tx ->
            fun money(type: TxType): Xlsx.Cell = if (tx.txType == type) Xlsx.Cell.Number(tx.amount, Xlsx.STYLE_MONEY) else Xlsx.Cell.Empty
            txRows.add(listOf(
                Xlsx.Cell.Date(tx.occurredAt, Xlsx.STYLE_DATE),
                Xlsx.Cell.Text(typeLabel(tx)),
                Xlsx.Cell.Text(tx.category),
                Xlsx.Cell.Text(walletLabel(tx)),
                Xlsx.Cell.Text(description(tx)),
                money(TxType.INCOME),
                money(TxType.EXPENSE),
                money(TxType.TRANSFER)
            ))
        }
        txRows.add(listOf(
            Xlsx.Cell.Text("Total", Xlsx.STYLE_BOLD), Xlsx.Cell.Empty, Xlsx.Cell.Empty, Xlsx.Cell.Empty, Xlsx.Cell.Empty,
            Xlsx.Cell.Number(report.income, Xlsx.STYLE_MONEY_BOLD),
            Xlsx.Cell.Number(report.expense, Xlsx.STYLE_MONEY_BOLD),
            Xlsx.Cell.Number(report.transfers, Xlsx.STYLE_MONEY_BOLD)
        ))

        Xlsx.write(
            out,
            listOf(
                Xlsx.Sheet("Ringkasan", summary, listOf(32.0, 18.0, 16.0, 16.0)),
                Xlsx.Sheet("Transaksi", txRows, listOf(17.0, 13.0, 18.0, 18.0, 34.0, 15.0, 15.0, 15.0), freezeHeader = true)
            )
        )
    }
}

/**
 * Penulis file .xlsx minimal (SpreadsheetML) tanpa pustaka tambahan:
 * teks sebaris (inline string), angka, tanggal, dan beberapa gaya tetap.
 */
object Xlsx {
    const val STYLE_DEFAULT = 0
    const val STYLE_MONEY = 1
    const val STYLE_DATE = 2
    const val STYLE_BOLD = 3
    const val STYLE_TITLE = 4
    const val STYLE_HEADER = 5
    const val STYLE_MONEY_BOLD = 6
    const val STYLE_PERCENT = 7

    sealed class Cell {
        data class Text(val value: String, val style: Int = STYLE_DEFAULT) : Cell()
        data class Number(val value: Long, val style: Int = STYLE_DEFAULT) : Cell()
        data class Decimal(val value: Double, val style: Int = STYLE_DEFAULT) : Cell()
        /** Waktu (epoch millis), ditulis sebagai tanggal Excel di zona waktu HP. */
        data class Date(val millis: Long, val style: Int = STYLE_DATE) : Cell()
        object Empty : Cell()
    }

    class Sheet(
        val name: String,
        val rows: List<List<Cell>>,
        val columnWidths: List<Double> = emptyList(),
        val freezeHeader: Boolean = false
    )

    fun write(out: OutputStream, sheets: List<Sheet>) {
        require(sheets.isNotEmpty())
        val zip = ZipOutputStream(out)
        fun entry(name: String, content: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val head = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + "\n"
        entry(
            "[Content_Types].xml",
            head + """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                """<Default Extension="xml" ContentType="application/xml"/>""" +
                """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                sheets.indices.joinToString("") {
                    """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
                } +
                """<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""" +
                "</Types>"
        )
        entry(
            "_rels/.rels",
            head + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
                """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>""" +
                "</Relationships>"
        )
        entry(
            "docProps/core.xml",
            head + """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/">""" +
                "<dc:title>${escape(sheets.first().name)}</dc:title><dc:creator>Notara</dc:creator></cp:coreProperties>"
        )
        entry(
            "xl/workbook.xml",
            head + """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                sheets.mapIndexed { i, s ->
                    """<sheet name="${escape(sheetName(s.name))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
                }.joinToString("") +
                "</sheets></workbook>"
        )
        entry(
            "xl/_rels/workbook.xml.rels",
            head + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                sheets.indices.joinToString("") {
                    """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>"""
                } +
                """<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""" +
                "</Relationships>"
        )
        entry("xl/styles.xml", head + STYLES)
        sheets.forEachIndexed { i, sheet -> entry("xl/worksheets/sheet${i + 1}.xml", head + sheetXml(sheet)) }
        zip.finish()
        zip.flush()
    }

    // 0 biasa, 1 rupiah, 2 tanggal, 3 tebal, 4 judul, 5 kepala tabel, 6 rupiah tebal, 7 persen
    private const val STYLES =
        """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<numFmts count="2"><numFmt numFmtId="164" formatCode="#,##0"/><numFmt numFmtId="165" formatCode="dd/mm/yyyy hh:mm"/></numFmts>""" +
            """<fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="14"/><name val="Calibri"/></font></fonts>""" +
            """<fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FFE8EEF7"/><bgColor indexed="64"/></patternFill></fill></fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="8">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
            """<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>""" +
            """<xf numFmtId="164" fontId="1" fillId="0" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1"/>""" +
            """<xf numFmtId="10" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """</cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""

    private fun sheetXml(sheet: Sheet): String = buildString {
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (sheet.freezeHeader && sheet.rows.size > 1) {
            append("""<sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews>""")
        }
        if (sheet.columnWidths.isNotEmpty()) {
            append("<cols>")
            sheet.columnWidths.forEachIndexed { i, w ->
                append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""")
            }
            append("</cols>")
        }
        append("<sheetData>")
        sheet.rows.forEachIndexed { r, cells ->
            val rowNumber = r + 1
            append("""<row r="$rowNumber">""")
            cells.forEachIndexed { c, cell ->
                val ref = columnName(c) + rowNumber
                when (cell) {
                    is Cell.Text -> append("""<c r="$ref" t="inlineStr" s="${cell.style}"><is><t xml:space="preserve">${escape(cell.value)}</t></is></c>""")
                    is Cell.Number -> append("""<c r="$ref" s="${cell.style}"><v>${cell.value}</v></c>""")
                    is Cell.Decimal -> append("""<c r="$ref" s="${cell.style}"><v>${cell.value}</v></c>""")
                    is Cell.Date -> append("""<c r="$ref" s="${cell.style}"><v>${excelSerial(cell.millis)}</v></c>""")
                    Cell.Empty -> Unit
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    /** 0 -> A, 25 -> Z, 26 -> AA. */
    fun columnName(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append('A' + rem)
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    /** Tanggal Excel: hari sejak 30 Desember 1899, dengan jam sebagai pecahan, di zona waktu HP. */
    fun excelSerial(millis: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val local = millis + zone.getOffset(millis)
        val days = local / 86_400_000.0 + 25_569.0
        return String.format(Locale.US, "%.6f", days)
    }

    /** Nama lembar Excel: maks 31 huruf, tanpa : \ / ? * [ ]. */
    private fun sheetName(name: String): String =
        name.replace(Regex("""[:\\/?*\[\]]"""), " ").take(31).ifBlank { "Lembar" }

    /** Escape XML dan buang karakter kontrol yang tidak sah di XML. */
    fun escape(text: String): String = buildString(text.length) {
        for (ch in text) {
            when {
                ch == '&' -> append("&amp;")
                ch == '<' -> append("&lt;")
                ch == '>' -> append("&gt;")
                ch == '"' -> append("&quot;")
                ch == '\t' || ch == '\n' || ch == '\r' -> append(ch)
                ch < ' ' || ch == '\uFFFE' || ch == '\uFFFF' -> Unit
                else -> append(ch)
            }
        }
    }
}
