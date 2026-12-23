package com.notara.app.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.InkDoc
import com.notara.app.data.InkObject
import com.notara.app.data.InkStroke
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteFormat
import com.notara.app.data.NoteInk
import com.notara.app.data.NoteMeta
import com.notara.app.data.NoteSheet
import com.notara.app.data.NotaraRepository
import com.notara.app.data.ObjectKind
import com.notara.app.data.Paper
import com.notara.app.data.PaperKind
import com.notara.app.data.PaperTone
import com.notara.app.data.ParaLook
import com.notara.app.data.RichStyle
import com.notara.app.data.RichText
import com.notara.app.data.TableData
import com.notara.app.data.TextAlign
import com.notara.app.data.ThemeMode
import com.notara.app.media.AttachmentStore
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.NoteExport
import com.notara.app.ui.NotePdf
import com.notara.app.ui.RichEditText
import com.notara.app.ui.mathObject
import com.notara.app.ui.tableObject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import java.io.File
import kotlin.math.abs

/** v3.0: gambar yang bisa diatur, huruf, kertas, tabel, rumus, alat tulis, dan lembar-lembarnya. */
class Editor30Test : ScreenshotTest() {
    override val shots = listOf("02-catatan" to MainActivity.SCREEN_NOTES)
    override val prefix = "e30-"
    override val lightToo = false

    private lateinit var activity: MainActivity
    private val db get() = AppDatabase.get(app)
    private var photoNote = 0L
    private var fontNote = 0L

    /** Gambar pelajaran buatan sendiri: daur air sederhana. */
    private fun picture(w: Int, h: Int): File {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(0xFFDCEBF2.toInt())
        p.color = 0xFF7FB0C9.toInt(); c.drawRect(0f, h * 0.72f, w.toFloat(), h.toFloat(), p)
        p.color = 0xFF8AA66B.toInt(); c.drawOval(-w * 0.2f, h * 0.55f, w * 0.55f, h * 1.1f, p)
        p.color = 0xFFF4C95D.toInt(); c.drawCircle(w * 0.84f, h * 0.18f, h * 0.09f, p)
        p.color = 0xFFFFFFFF.toInt()
        listOf(0.36f, 0.44f, 0.53f).forEachIndexed { i, x -> c.drawCircle(w * x, h * (0.2f - (i % 2) * 0.03f), h * 0.08f, p) }
        p.color = 0xFF35566B.toInt(); p.textSize = h * 0.06f
        c.drawText("Penguapan", w * 0.62f, h * 0.55f, p); c.drawText("Hujan", w * 0.4f, h * 0.42f, p); c.drawText("Laut", w * 0.72f, h * 0.88f, p)
        val f = File(app.cacheDir, "contoh-$w.jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return f
    }

    override suspend fun seedAll(db: AppDatabase) {
        com.notara.app.data.LocalKeys::class.java.getDeclaredField("attachmentKeyCache").apply { isAccessible = true }.set(com.notara.app.data.LocalKeys, ByteArray(32) { 7 })
        seed(db)
        val now = System.currentTimeMillis()
        photoNote = db.noteDao().insert(
            Note(
                title = "Daur air", folder = "Sekolah/IPA", updatedAt = now - 60_000,
                content = "Air di bumi terus berputar. Matahari memanaskan laut, lalu uapnya naik.\n## Tahapannya\n1. Penguapan\n2. Pengembunan\n3. Hujan\n\nAir hujan kembali ke laut lewat sungai."
            )
        )
        val saved = AttachmentStore.importFromFile(app, picture(1600, 1000))
        db.attachmentDao().insert(NoteAttachment(noteId = photoNote, fileName = saved.fileName, width = saved.width, height = saved.height, sizeBytes = saved.sizeBytes, createdAt = now - 86_400_000))

        // Banyak huruf dalam satu catatan, Arab, tabel, dan rumus di kertas bergaris.
        val md = "Rumus kuadrat dipakai saat faktornya sulit ditebak.\n\nCatatan tangan rapi\nKode warna dan stabilo\nبِسْمِ اللَّهِ الرَّحْمٰنِ الرَّحِيمِ\nDi tengah halaman"
        var rich = RichText.parse(md)
        fun look(line: Int, change: (com.notara.app.data.CharLook) -> com.notara.app.data.CharLook) { val s = rich.starts(); rich = rich.setLook(s[line], if (line + 1 < s.size) s[line + 1] - 1 else rich.text.length, change) }
        look(2) { it.copy(font = "caveat", size = 24) }
        look(3) { it.copy(font = "poppins", weight = 500, color = 5, mark = 3) }
        look(4) { it.copy(font = "naskh", size = 24) }
        look(5) { it.copy(font = "playfair", size = 20) }
        rich = rich.withLines(5..5) { it.copy(para = ParaLook(align = TextAlign.CENTER)) }
        val table = tableObject(null, TableData(listOf(listOf("Bentuk", "Akar"), listOf("x² − 4", "2 dan −2"), listOf("x² − 5x + 6", "2 dan 3"))), "", 345f).copy(id = 1, para = 5, caption = "Contoh faktor")
        val math = mathObject(null, "x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}", 345f).copy(id = 2, para = 0)
        fontNote = db.noteDao().insert(Note(title = "Persamaan kuadrat", content = rich.toMarkdown(), folder = "Sekolah/Matematika", updatedAt = now - 30_000))
        db.inkDao().put(NoteInk.of(fontNote, InkDoc(listOf(table, math))))
        db.metaDao().put(NoteMeta(fontNote, NoteFormat.encode(rich, NoteSheet(paper = Paper(PaperKind.LINED, PaperTone.CREAM)))))
    }

    private fun box(): RichEditText {
        fun find(v: View): RichEditText? {
            if (v is RichEditText) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        return find(activity.window.decorView)!!
    }

    private fun open(vm: AppViewModel, id: Long) {
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_NOTES)
        vm.openNoteRequest.value = id
        settle(40)
    }

    private fun ink(id: Long): InkDoc { settle(80); return runBlocking { NotaraRepository.get(app).inkOf(id) } }
    private fun image(id: Long): InkObject = ink(id).objects.first { it.kind == ObjectKind.IMAGE }

    /** Letak komponen berlabel [label] di layar (px). */
    private fun bounds(label: String): Rect {
        fun roots(v: View): List<androidx.compose.ui.node.RootForTest> =
            (if (v is androidx.compose.ui.node.RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
        return roots(activity.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }
            .first { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(label) } }.boundsInWindow
    }

    /** Satu atau dua jari bergerak dari [from] ke [to]. */
    private fun drag(vararg fingers: Pair<Pair<Float, Float>, Pair<Float, Float>>, steps: Int = 12) {
        val view = activity.window.decorView
        val t = android.os.SystemClock.uptimeMillis()
        val props = Array(fingers.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        fun send(action: Int, n: Int, k: Float, dt: Long) {
            val co = Array(n) { i -> MotionEvent.PointerCoords().apply { val (a, b) = fingers[i]; x = a.first + (b.first - a.first) * k; y = a.second + (b.second - a.second) * k; pressure = 1f; size = 1f } }
            val e = MotionEvent.obtain(t, t + dt, action, n, props, co, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
            view.dispatchTouchEvent(e); e.recycle()
        }
        send(MotionEvent.ACTION_DOWN, 1, 0f, 0)
        for (i in 1 until fingers.size) send(MotionEvent.ACTION_POINTER_DOWN or (i shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), i + 1, 0f, 4L * i)
        for (s in 1..steps) send(MotionEvent.ACTION_MOVE, fingers.size, s / steps.toFloat(), 16L * s + 8)
        for (i in fingers.size - 1 downTo 1) send(MotionEvent.ACTION_POINTER_UP or (i shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), i + 1, 1f, 16L * steps + 20)
        send(MotionEvent.ACTION_UP, 1, 1f, 16L * steps + 30)
        settle(12)
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        this.activity = activity
        vm.setThemeMode(ThemeMode.LIGHT)

        // 1. Foto lama dari 2.9 langsung tampil di halaman, tanpa mengubah catatannya.
        val before = runBlocking { db.noteDao().getById(photoNote)!! }
        open(vm, photoNote)
        shot("e30-10-foto-lama"); shot("e30-10-foto-lama")
        assertTrue("catatan tidak berubah hanya karena dibuka", ink(photoNote).items.isEmpty())
        assertEquals(before, runBlocking { db.noteDao().getById(photoNote) })

        // 2. Dipilih: bingkai, ukuran siap pakai, lalu tarik sudutnya.
        assertEquals(1, tap(activity, "Gambar, ketuk untuk mengatur"))
        shot("e30-11-gambar-dipilih")
        tap(activity, "Lebar penuh 100%")
        assertEquals(1f, image(photoNote).size, 0.001f)
        shot("e30-12-lebar-penuh")
        val r = bounds("Gambar, ketuk")
        drag((r.right to r.bottom) to (r.right - 160f to r.bottom - 100f))
        val small = image(photoNote)
        assertTrue("sudut ditarik ke dalam: ${small.size}", small.size < 0.9f && small.size > 0.3f)
        assertEquals("tidak gepeng", 1.6f, small.aspect, 0.01f)
        assertEquals(1, tap(activity, "Urungkan"))
        assertEquals(1f, image(photoNote).size, 0.001f)
        // Dua jari: membesar dan berputar sekaligus.
        tap(activity, "Sedang 50%")
        val m = bounds("Gambar, ketuk").center
        drag((m.x - 60f to m.y) to (m.x - 120f to m.y - 50f), (m.x + 60f to m.y) to (m.x + 120f to m.y + 50f))
        val turned = image(photoNote)
        assertTrue("dua jari membesarkan (${turned.size}) dan memutar (${turned.rotation})", turned.size > 0.6f && abs(turned.rotation) > 10f)
        shot("e30-13-diputar")
        tap(activity, "Urungkan")

        // 3. Coretan di atas gambar menempel ke gambarnya.
        assertEquals(1, tap(activity, "Coret di atas gambar"))
        shot("e30-14-coret-gambar")
        val area = bounds("Halaman untuk dicoret").center
        drag((area.x - 120f to area.y - 40f) to (area.x + 100f to area.y + 60f))
        shot("e30-15-tercoret")
        val hosted = ink(photoNote).items.last()
        assertTrue("coretan menempel di gambar", hosted is InkStroke && hosted.host == image(photoNote).id)
        tap(activity, "Selesai")
        tap(activity, "Gambar, ketuk untuk mengatur")
        tap(activity, "Rata kanan")
        assertEquals(TextAlign.END, image(photoNote).align)
        assertEquals("coretannya tidak diubah, hanya ikut gambarnya", hosted, ink(photoNote).items.last())
        shot("e30-16-rata-kanan")
        tap(activity, "Potong gambar"); tapTop(activity, "1:1"); shot("e30-17-potong"); assertEquals(1, tapTop(activity, "Selesai"))
        assertEquals("dipotong persegi", 1f, image(photoNote).aspect, 0.02f)
        tap(activity, "Urungkan")
        assertEquals(1.6f, image(photoNote).aspect, 0.01f)
        fun pick() { if (count(activity, "Hapus dari halaman") == 0) tap(activity, "Gambar, ketuk untuk mengatur") }
        pick(); tap(activity, "Keterangan"); shot("e30-18-keterangan"); tapTop(activity, "Batal")
        pick(); tap(activity, "Pilihan lain"); shot("e30-19-pilihan-gambar"); tapTop(activity, "Gandakan")
        assertEquals("digandakan", 2, ink(photoNote).objects.size)
        tap(activity, "Urungkan")
        // Dihapus dari halaman lalu diurungkan: kembali bersama coretannya.
        pick(); tap(activity, "Hapus dari halaman")
        assertTrue(ink(photoNote).objects.isEmpty())
        tap(activity, "Urungkan")
        assertEquals(2, ink(photoNote).items.size)
        tap(activity, "Selesai")

        // 4. Banyak huruf, Arab, tabel, dan rumus di kertas bergaris.
        open(vm, fontNote)
        shot("e30-20-huruf"); shot("e30-20-huruf")
        scrollUp(activity, 1); shot("e30-21-tabel")
        assertEquals(1, tap(activity, "Tabel: Contoh faktor, ketuk untuk mengatur")); shot("e30-22-tabel-dipilih")
        tap(activity, "Edit tabel"); shot("e30-23-edit-tabel"); tapTop(activity, "Batal")
        tap(activity, "Rumus, ketuk untuk mengatur"); tap(activity, "Edit rumus"); shot("e30-24-edit-rumus"); tapTop(activity, "Batal")
        tap(activity, "Selesai")

        // 5. Panel huruf: hasilnya langsung di teks terpilih.
        val edit = box()
        edit.requestFocus(); settle(5)
        edit.setSelection(0, 14); settle(5)
        assertEquals(1, tap(activity, "Huruf dan format")); shot("e30-30-panel-huruf")
        tap(activity, "Huruf Lora"); tap(activity, "Tambah ukuran"); tap(activity, "Tambah ukuran")
        settle(80)
        val format = runBlocking { db.metaDao().get(fontNote)!!.format }
        val now = NoteFormat.decode(format, RichText.parse(runBlocking { db.noteDao().getById(fontNote)!! }.content)).first
        assertEquals("lora", RichStyle.look(now.styles[0]).font); assertEquals(18, RichStyle.look(now.styles[13]).size); assertEquals("", RichStyle.look(now.styles[14]).font)
        shot("e30-31-huruf-diganti")
        tap(activity, "Warna"); shot("e30-32-panel-warna")
        tap(activity, "Warna sendiri"); shot("e30-33-warna-sendiri"); tapTop(activity, "Batal")
        tap(activity, "Paragraf"); shot("e30-34-panel-paragraf")
        tap(activity, "Halaman"); shot("e30-35-panel-halaman")
        listOf("Kotak", "Titik", "Cornell").forEach { tap(activity, it); shot("e30-36-kertas-${it.lowercase()}") }
        tap(activity, "Warna kertas Gelap"); shot("e30-37-kertas-gelap")
        tap(activity, "Jenis huruf"); shot("e30-38-semua-huruf"); back(activity)
        tap(activity, "Tutup panel"); tap(activity, "Selesai")

        // 6. Lembar-lembarnya.
        tap(activity, "Sisipkan"); shot("e30-40-sisipkan"); back(activity)
        tap(activity, "Pilihan catatan"); shot("e30-41-menu-catatan")
        tap(activity, "Cari dan ganti"); shot("e30-42-cari"); tap(activity, "Tutup pencarian")
        tap(activity, "Pilihan catatan"); tap(activity, "Riwayat versi"); shot("e30-43-versi"); back(activity)
        tap(activity, "Pilihan catatan"); tap(activity, "Bagikan atau ekspor"); shot("e30-44-ekspor"); back(activity)
        tap(activity, "Pilihan catatan"); tap(activity, "Mode baca"); shot("e30-45-mode-baca"); tap(activity, "Tulis")
        tap(activity, "Pilihan catatan"); tap(activity, "Mode fokus"); shot("e30-46-mode-fokus"); tap(activity, "Keluar dari mode fokus")

        // 7. Alat tulis.
        tap(activity, "Tulis tangan"); shot("e30-50-alat-tulis")
        val page = bounds("Halaman untuk dicoret").center
        listOf("Pena tinta", "Pensil", "Stabilo").forEachIndexed { i, t ->
            if (count(activity, t) == 0) println("ALAT tidak ada: $t; ${labels(activity)}")
            tap(activity, t)
            drag((page.x - 200f to page.y + 60f * i) to (page.x + 200f to page.y + 60f * i + 20f))
        }
        shot("e30-51-goresan")
        tap(activity, "Tebal goresan"); shot("e30-52-tebal"); tap(activity, "Kembali ke warna")
        tap(activity, "Laso, pilih coretan")
        drag((page.x - 240f to page.y - 60f) to (page.x + 260f to page.y + 200f)); shot("e30-53-laso")
        tap(activity, "Pengaturan coret"); shot("e30-54-pengaturan-coret"); tap(activity, "Penggaris"); shot("e30-55-penggaris")
        tap(activity, "Selesai")

        // 8. Gelap, dan halaman cetaknya.
        vm.setThemeMode(ThemeMode.DARK)
        open(vm, photoNote); shot("e30-60-gelap-foto"); shot("e30-60-gelap-foto")
        open(vm, fontNote); shot("e30-61-gelap-huruf"); shot("e30-61-gelap-huruf")
        tap(activity, "Huruf dan format"); shot("e30-62-gelap-panel"); tap(activity, "Tutup panel")
        val photos = runBlocking { db.attachmentDao().getAll() }.associateBy { it.id }
        for ((name, id) in listOf("foto" to photoNote, "huruf" to fontNote)) {
            val note = runBlocking { db.noteDao().getById(id)!! }
            val (rich, sheet) = NoteFormat.decode(runBlocking { db.metaDao().get(id) }?.format.orEmpty(), RichText.parse(note.content))
            val pdf = NotePdf(app, NoteExport.Job(note, rich, sheet, ink(id), photos))
            val cuts = pdf.cuts(760 * 1.4142f - 60)
            assertTrue(cuts.zipWithNext().all { (a, b) -> b > a })
            val bmp = Bitmap.createBitmap(1520, 2150, Bitmap.Config.ARGB_8888)
            pdf.draw(Canvas(bmp), cuts[0], cuts[1], 30f, 760 * 1.4142f)
            File("build/screens/e30-70-pdf-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertNotNull(box().onCreateInputConnection(EditorInfo()))
    }
}
