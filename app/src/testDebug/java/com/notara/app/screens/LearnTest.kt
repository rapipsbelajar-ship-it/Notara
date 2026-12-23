package com.notara.app.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.Flashcard
import com.notara.app.data.InkStroke
import com.notara.app.data.InkTool
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Note
import com.notara.app.data.Subject
import com.notara.app.data.ThemeMode
import com.notara.app.media.PageSource
import com.notara.app.media.PdfStore
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.LearnViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.io.File

/** Halaman buku tiruan: pembaca PDF Android tidak ada di komputer penguji, jadi halamannya digambar di sini. */
class BookPages(override val count: Int) : PageSource {
    var drawn = 0
    override fun size(index: Int) = 420 to 595
    override fun render(index: Int, width: Int): Bitmap {
        drawn++
        val b = Bitmap.createBitmap(width, width * 595 / 420, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val k = width / 420f
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF222222.toInt(); textSize = 19 * k; isFakeBoldText = true }
        c.drawText("Bab ${index + 1}. Sel dan jaringan", 40 * k, 62 * k, p)
        p.isFakeBoldText = false; p.textSize = 11.5f * k
        val lines = listOf(
            "Sel adalah unit terkecil penyusun makhluk hidup. Setiap sel", "memiliki membran yang mengatur keluar masuknya zat.", "",
            "Osmosis: perpindahan air melewati membran semipermeabel.", "Difusi: perpindahan zat dari konsentrasi tinggi ke rendah.", "",
            "Mitokondria menghasilkan energi lewat respirasi sel, sedangkan", "ribosom membuat protein sesuai perintah dari inti sel."
        )
        lines.forEachIndexed { i, t -> c.drawText(t, 40 * k, (96 + i * 19) * k, p) }
        p.color = 0xFFCADBC2.toInt(); c.drawOval(90 * k, 290 * k, 330 * k, 470 * k, p)
        p.color = 0xFF7E9B6E.toInt(); c.drawCircle(210 * k, 380 * k, 34 * k, p)
        p.color = 0xFF555555.toInt(); c.drawText("Gambar ${index + 1}. Sel hewan", 150 * k, 492 * k, p)
        c.drawText("${index + 1}", 207 * k, 575 * k, p)
        return b
    }
    override fun close() = Unit
}

/** v3.0: kartu hafalan, pembaca PDF dengan coretan, dan layar belah. */
class LearnTest : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()
    private val db get() = AppDatabase.get(app)
    private val book get() = NotaraRepository.get(app).book
    private var note = 0L
    private var bio = 0L

    override suspend fun seedAll(db: AppDatabase) {
        com.notara.app.data.LocalKeys::class.java.getDeclaredField("attachmentKeyCache").apply { isAccessible = true }.set(com.notara.app.data.LocalKeys, ByteArray(32) { 7 })
        seed(db)
        com.notara.app.features.Extras.setStudy(app, true)
        PdfStore.pages = { BookPages(24) }
        val now = System.currentTimeMillis()
        bio = db.studyDao().insertSubject(Subject(name = "Biologi", colorIndex = 4))
        val cards = db.learnDao()
        listOf("Osmosis" to "Perpindahan air melewati membran semipermeabel", "Apa itu mitokondria?" to "Tempat sel menghasilkan energi", "Fungsi ribosom?" to "Membuat protein").forEachIndexed { i, (f, b) ->
            cards.addCard(Flashcard(subjectId = bio, front = f, back = b, dueAt = now - 60_000L * (10 - i), box = i))
        }
        cards.addCard(Flashcard(front = "Ibu kota Australia", back = "Canberra", box = 4, dueAt = now + 9 * 86_400_000L))
        note = db.noteDao().insert(
            Note(title = "Sistem peredaran darah", folder = "Sekolah/Biologi", content = "Arteri: pembuluh yang membawa darah dari jantung\nVena: pembuluh yang membawa darah ke jantung\n\nBerapa ruang jantung manusia?\nEmpat\n\nHemoglobin adalah protein pembawa oksigen", updatedAt = now)
        )
    }

    private fun waitFor(what: String, activity: MainActivity, ready: () -> Boolean) {
        repeat(80) { if (ready()) return; settle(4); Thread.sleep(40) }
        throw AssertionError("$what: ${labels(activity)}")
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        val learn = androidx.lifecycle.ViewModelProvider(activity)[LearnViewModel::class.java]
        vm.setThemeMode(ThemeMode.LIGHT)

        // 1. Kartu: daftar, ulangan sampai selesai, dan yang lupa ditanya sekali lagi.
        openTab(MainActivity.SCREEN_STUDY); settle(20)
        assertEquals("tab Kartu: ${labels(activity)}", 1, tap(activity, "Kartu"))
        shot("be-01-kartu"); shot("be-01-kartu")
        assertTrue(labels(activity).toString(), labels(activity).any { it == "3 kartu menunggu diulang" })
        tap(activity, "Mulai"); shot("be-02-depan")
        tap(activity, "Lihat jawaban"); shot("be-03-belakang")
        tap(activity, "Lupa"); settle(20)
        listOf(1, 2, 3).forEach { _ -> tap(activity, "Lihat jawaban"); tap(activity, "Ingat"); settle(20) }
        shot("be-04-selesai")
        assertTrue(labels(activity).toString(), labels(activity).any { it == "2 dari 3 langsung ingat" })
        tap(activity, "Selesai")
        val after = runBlocking { book.cards.first() }.associateBy { it.front }
        assertEquals("lupa lalu ingat: besok", 1, after.getValue("Osmosis").box); assertEquals(1, after.getValue("Osmosis").lapses)
        assertEquals(2, after.getValue("Apa itu mitokondria?").box)
        shot("be-05-semua-diulang")
        tap(activity, "Biologi"); shot("be-06-kumpulan"); back(activity)

        // 2. Kartu dari catatan: hanya calon, baru disimpan setelah dipilih.
        vm.openNoteRequest.value = note; settle(40)
        tap(activity, "Pilihan catatan"); shot("be-10-menu"); tap(activity, "Kartu hafalan"); settle(10)
        shot("be-11-calon")
        val found = labels(activity)
        assertTrue(found.toString(), listOf("Arteri", "Vena", "Berapa ruang jantung manusia?", "Apa itu Hemoglobin?").all { q -> found.any { it == q } })
        assertEquals(4, runBlocking { book.cards.first() }.size)
        tapTop(activity, "Simpan 4 kartu"); settle(20)
        assertEquals(8, runBlocking { book.cards.first() }.size)
        tap(activity, "Pilihan catatan"); tap(activity, "Info, folder, dan tag"); shot("be-12-info"); tapTop(activity, "Folder"); shot("be-13-folder"); back(activity); back(activity)

        // 3. PDF: disimpan, dibaca, dicoret, diurungkan.
        val src = File(app.cacheDir, "modul.pdf").apply { writeBytes("%PDF-1.4 tiruan".toByteArray()) }
        val id = runBlocking { book.importPdf(Uri.fromFile(src)).also { d -> book.updateDoc(book.doc(d)!!.copy(title = "Modul Biologi kelas 11", subjectId = bio)) } }
        openTab(MainActivity.SCREEN_STUDY); settle(20); tap(activity, "PDF"); settle(10)
        shot("be-20-daftar-pdf")
        tap(activity, "Modul Biologi "); waitFor("buka", activity) { learn.reading != null }
        settle(20); shot("be-21-pdf"); shot("be-21-pdf")
        val pages = learn.reading!!.pages
        assertEquals(24, pages.count)
        // Digulir dengan jari dulu: penangkap sentuhan membaca sudah jalan saat mencoret dinyalakan, seperti di HP.
        val sheet = bounds(activity, "Halaman 1").center
        fun swipe(by: Float) = drag(activity, (sheet.x to sheet.y) to (sheet.x to sheet.y + by))
        fun place() = pages.list.firstVisibleItemIndex * 100_000 + pages.list.firstVisibleItemScrollOffset
        swipe(-260f); settle(90)
        assertTrue("membaca: jari menggulir", place() > 0)
        pages.list.dispatchRawDelta(-100_000f); settle(10)
        assertEquals(0, place())
        tap(activity, "Coret dan stabilo"); tap(activity, "Stabilo")
        val at = bounds(activity, "Halaman PDF untuk dicoret")
        val k = at.width / 420f
        drag(activity, (at.left + 40 * k to at.top + 150 * k) to (at.left + 350 * k to at.top + 151 * k))
        tap(activity, "Pulpen")
        drag(activity, (at.left + 120 * k to at.top + 330 * k) to (at.left + 300 * k to at.top + 420 * k))
        shot("be-22-coret")
        assertEquals("dua goresan: ${pages.ink(0).items}", 2, pages.ink(0).strokes)
        val mark = pages.ink(0).items.first { (it as InkStroke).tool == InkTool.HIGHLIGHT } as InkStroke
        assertEquals("letaknya dalam seperseribu lebar halaman", 40f / 420 * 1000, mark.xs.min() / 10f, 6f)
        tap(activity, "Urungkan"); assertEquals(1, pages.ink(0).strokes)
        tap(activity, "Ulangi"); assertEquals(2, pages.ink(0).strokes)
        tap(activity, "Selesai")
        swipe(-260f); settle(90)
        assertEquals("sesudah Selesai jari tidak lagi mencoret", 2, pages.allInk.values.sumOf { it.strokes })
        assertTrue("sesudah Selesai jari menggulir", place() > 0)
        pages.list.dispatchRawDelta(-100_000f); settle(10)
        // Cubit untuk membesarkan, lalu ketuk dua kali untuk kembali.
        val m = at.center
        drag(activity, (m.x - 60 to m.y) to (m.x - 170 to m.y - 40), (m.x + 60 to m.y) to (m.x + 170 to m.y + 40))
        assertTrue("dibesarkan: ${pages.zoom}", pages.zoom > 1.8f)
        shot("be-23-besar"); pages.resetZoom(); settle(10)
        waitFor("tersimpan", activity) { runBlocking { book.pdfInk(id) }[0]?.strokes == 2 }

        // 4. Halaman, menu, dan layar belah dengan catatan baru.
        tap(activity, "Pilihan PDF"); shot("be-24-menu-pdf"); tap(activity, "Lihat semua halaman"); settle(20); shot("be-25-halaman")
        tapTop(activity, "Buka halaman 7"); settle(20)
        assertEquals(6, pages.page)
        tap(activity, "Buka catatan di sebelah"); shot("be-26-pasangan"); tapTop(activity, "Catatan baru")
        waitFor("catatan pasangan", activity) { runBlocking { book.doc(id) }?.noteId != null }
        settle(40); shot("be-27-belah"); shot("be-27-belah")
        val pair = runBlocking { book.doc(id)!!.noteId!! }
        assertEquals("Modul Biologi kelas 11", runBlocking { db.noteDao().getById(pair)!!.title })

        // 5. Ekspor: halaman lengkap, coretan menyatu, dan daftar isinya sah.
        val out = File(app.cacheDir, "ekspor.pdf")
        runBlocking { LearnViewModel.writeInked(pages, out) { } }
        val raw = out.readBytes().toString(Charsets.ISO_8859_1)
        assertTrue(raw.startsWith("%PDF-1.4")); assertTrue("/Count 24" in raw)
        val xref = raw.substringAfterLast("startxref\n").substringBefore('\n').toInt()
        assertTrue(raw.startsWith("xref\n", xref))
        raw.substring(xref).lines().drop(3).takeWhile { it.endsWith("n ") }.forEachIndexed { i, l -> assertTrue("objek ${i + 1}", raw.startsWith("${i + 1} 0 obj", l.take(10).toInt())) }
        println("UKUR ekspor 24 halaman: ${out.length() / 1024} KB")

        // 6. Ditutup dan dibuka lagi: coretan dan halaman terakhirnya kembali.
        back(activity); back(activity); settle(40); Thread.sleep(300); settle(20)
        waitFor("tutup", activity) { learn.reading == null }
        assertNull(learn.reading)
        learn.open(id); waitFor("buka lagi", activity) { learn.reading != null }
        assertEquals(2, learn.reading!!.pages.ink(0).strokes)
        assertNotNull(learn.reading!!.pages.list)
        learn.close()

        // Buku 600 halaman: hanya halaman di sekitar layar yang digambar, juga setelah melompat jauh.
        val thick = BookPages(600)
        PdfStore.pages = { thick }
        val big = runBlocking { book.importPdf(Uri.fromFile(src)) }
        learn.open(big); waitFor("buku tebal", activity) { learn.reading?.doc?.id == big }
        openTab(MainActivity.SCREEN_STUDY); settle(10); tap(activity, "PDF"); settle(10); tap(activity, "Dokumen"); settle(20)
        val start = thick.drawn
        val at450 = System.nanoTime()
        runBlocking { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { learn.reading!!.pages.list.requestScrollToItem(449) } }
        settle(20)
        println("UKUR buku 600 halaman: digambar $start saat dibuka, ${thick.drawn} setelah lompat ke halaman 450 (${(System.nanoTime() - at450) / 1_000_000} ms)")
        assertTrue("digambar saat dibuka: $start", start <= 6); assertTrue("setelah lompat: ${thick.drawn}", thick.drawn <= 14)
        shot("be-28-buku-tebal")
        back(activity); settle(30)
        PdfStore.pages = { BookPages(24) }

        // 7. Gelap.
        vm.setThemeMode(ThemeMode.DARK)
        openTab(MainActivity.SCREEN_STUDY); settle(20); tap(activity, "Kartu"); shot("be-30-gelap-kartu"); shot("be-30-gelap-kartu")
        tap(activity, "PDF"); shot("be-31-gelap-pdf")
        tap(activity, "Modul Biologi "); waitFor("buka", activity) { learn.reading != null }; settle(20); shot("be-32-gelap-baca")
    }
}
