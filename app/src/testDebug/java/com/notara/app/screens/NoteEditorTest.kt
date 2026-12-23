package com.notara.app.screens

import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.InkSticker
import com.notara.app.data.InkStroke
import com.notara.app.data.Note
import com.notara.app.data.NotaraRepository
import com.notara.app.data.ThemeMode
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.RichEditText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

/** v2.8: halaman catatan sungguhan: mengetik lewat koneksi papan ketik, mencoret, urungkan, sampah. */
class NoteEditorTest : ScreenshotTest() {
    override val shots = listOf("02-catatan" to MainActivity.SCREEN_NOTES)
    override val prefix = "v28-"

    private lateinit var activity: MainActivity
    private val db get() = AppDatabase.get(app)

    private fun box(): RichEditText? {
        fun find(v: View): RichEditText? {
            if (v is RichEditText) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        return find(activity.window.decorView)
    }

    private fun open(vm: AppViewModel, id: Long) {
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_NOTES)
        vm.openNoteRequest.value = id
        settle(40)
    }

    private fun touch(points: List<Pair<Float, Float>>, finger: Int = 1) {
        val view = activity.window.decorView
        val t = android.os.SystemClock.uptimeMillis()
        points.forEachIndexed { i, (x, y) ->
            val action = when (i) { 0 -> MotionEvent.ACTION_DOWN; points.lastIndex -> MotionEvent.ACTION_UP; else -> MotionEvent.ACTION_MOVE }
            val e = MotionEvent.obtain(t, t + i * 16L, action, x, y, 0)
            view.dispatchTouchEvent(e)
            e.recycle()
        }
        settle(10)
    }

    /** Titik tengah stiker contoh (oranye) di gambar layar [name]; gagal bila tidak tergambar. */
    private fun stikerDi(name: String): Pair<Int, Int> {
        val bmp = android.graphics.BitmapFactory.decodeFile("build/screens/$name.png")
        var n = 0
        var sx = 0L
        var sy = 0L
        for (y in 0 until bmp.height step 2) for (x in 0 until bmp.width step 2) {
            val p = bmp.getPixel(x, y)
            if (abs(android.graphics.Color.red(p) - 0xFF) < 12 && abs(android.graphics.Color.green(p) - 0x9F) < 12 && abs(android.graphics.Color.blue(p) - 0x5A) < 12) { n++; sx += x; sy += y }
        }
        assertTrue("stiker tidak tampil di $name ($n titik)", n > 1500)
        return (sx / n).toInt() to (sy / n).toInt()
    }

    private fun assertDekat(a: Pair<Int, Int>, b: Pair<Int, Int>) =
        assertTrue("letak stiker bergeser: $a jadi $b", abs(a.first - b.first) <= 4 && abs(a.second - b.second) <= 4)

    private fun note(id: Long): Note = runBlocking { db.noteDao().getById(id)!! }
    private fun content(id: Long): String { settle(80); return note(id).content }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        this.activity = activity
        val repo = NotaraRepository.get(app)
        vm.setThemeMode(ThemeMode.DARK)
        val rich = runBlocking { db.noteDao().getAll().first { it.title == "Persiapan ujian" } }
        val untouched = rich.content

        // 1. Halaman baca: tulisan jadi + coretan + stiker.
        open(vm, rich.id)
        assertNotNull(box())
        assertTrue("simbol mentah tampil", listOf("**", "~~", "- [", "# ").none { it in box()!!.text.toString() })
        shot("v28-10-halaman"); shot("v28-10-halaman")
        val awal = stikerDi("v28-10-halaman")
        vm.setThemeMode(ThemeMode.LIGHT)
        shot("v28-11-halaman-terang")
        vm.setThemeMode(ThemeMode.DARK)
        settle()
        // Membuka catatan tanpa menyunting tidak mengubah isinya.
        assertEquals(untouched, content(rich.id))

        // 2. Mode coret: satu goresan spidol, lalu urungkan & ulangi.
        val before = runBlocking { repo.inkOf(rich.id) }.items.size
        assertEquals(1, tap(activity, "Tulis tangan"))
        val w = activity.window.decorView.width.toFloat()
        val h = activity.window.decorView.height.toFloat()
        touch((0..20).map { w * (0.3f + it * 0.02f) to h * (0.62f + 0.03f * kotlin.math.sin(it * 0.6f)) })
        shot("v28-12-coret")
        settle(80)
        val drawn = runBlocking { repo.inkOf(rich.id) }
        assertEquals(before + 1, drawn.items.size)
        assertTrue(drawn.items.last() is InkStroke)
        assertEquals(1, tap(activity, "Urungkan"))
        settle(80)
        assertEquals(before, runBlocking { repo.inkOf(rich.id) }.items.size)
        tap(activity, "Ulangi")
        // Penghapus memotong goresan itu.
        tap(activity, "Penghapus")
        touch((0..6).map { w * 0.5f to h * (0.55f + it * 0.02f) })
        settle(80)
        assertEquals("goresan terpotong dua", before + 2, runBlocking { repo.inkOf(rich.id) }.items.size)
        tap(activity, "Urungkan"); tap(activity, "Urungkan")
        tap(activity, "Selesai")
        settle(80)

        // 3. Mengetik lewat papan ketik: tebal langsung jadi, daftar berlanjut.
        val id = runBlocking { db.noteDao().insert(Note(title = "Tes ketik", content = "")) }
        open(vm, id)
        val edit = box()!!
        edit.requestFocus()
        settle(5)
        assertEquals(1, tap(activity, "Huruf dan format"))
        val ic = edit.onCreateInputConnection(EditorInfo())!!
        tap(activity, "Tebal")
        // Gboard mengirim kata utuh setiap ketukan.
        listOf("f", "fo", "for").forEach { ic.setComposingText(it, 1); settle(2) }
        ic.finishComposingText()
        shot("v28-13-tebal")
        assertEquals("**for**", content(id))
        assertEquals("for", edit.text.toString().trimEnd())
        assertEquals(1, tap(activity, "Tebal, aktif"))
        ic.commitText(" biasa", 1)
        ic.commitText("\n", 1)
        ic.commitText("-", 1); ic.commitText(" ", 1)
        ic.commitText("satu", 1); ic.commitText("\n", 1); ic.commitText("dua", 1)
        assertEquals("**for** biasa\n- satu\n- dua", content(id))
        // Backspace di awal baris daftar: jadi baris biasa dulu.
        edit.setSelection(edit.text.toString().indexOf("dua"))
        ic.deleteSurroundingText(1, 0)
        assertEquals("**for** biasa\n- satu\ndua", content(id))
        tap(activity, "Urungkan")
        assertEquals("**for** biasa\n- satu\n- dua", content(id))
        // Enter di baris daftar kosong keluar dari daftar.
        edit.setSelection(edit.text.length - 1)
        ic.commitText("\n", 1); ic.commitText("\n", 1); ic.commitText("2*3*4", 1)
        val end = content(id)
        assertEquals("2*3*4", com.notara.app.data.RichText.parse(end).text.lines().last())
        assertEquals("2*3*4", edit.text.toString().trimEnd().lines().last())
        // Kursor tidak bisa melewati akhir isi.
        edit.setSelection(edit.text.length)
        assertEquals(edit.text.length - 1, edit.selectionStart)
        // Pilih semua lalu hapus: kotak tetap bisa dipakai.
        edit.selectAll()
        ic.commitText("", 1); ic.commitText("ulang", 1)
        assertEquals("ulang", content(id))
        shot("v28-14-ketik")

        // 4. Checklist diketuk langsung, coretan ikut turun saat baris di atasnya bertambah.
        open(vm, rich.id)
        val page = box()!!
        // Robolectric baru menggambar saat difoto; foto pertama = bingkai pertama, jadi foto dua kali.
        shot("v28-14b-dibuka-lagi"); shot("v28-14b-dibuka-lagi")
        assertDekat(awal, stikerDi("v28-14b-dibuka-lagi"))
        val paras = runBlocking { repo.inkOf(rich.id) }.items.map { it.para }
        val ic2 = page.apply { requestFocus(); setSelection(0) }.onCreateInputConnection(EditorInfo())!!
        ic2.commitText("\n", 1)
        settle(80)
        assertEquals(paras.map { it + 1 }, runBlocking { repo.inkOf(rich.id) }.items.map { it.para })
        shot("v28-15-coretan-ikut-turun")
        assertTrue(stikerDi("v28-15-coretan-ikut-turun").second > awal.second + 20)
        tap(activity, "Urungkan")
        assertEquals(untouched, content(rich.id))
        assertEquals(paras, runBlocking { repo.inkOf(rich.id) }.items.map { it.para })
        assertTrue(runBlocking { repo.inkOf(rich.id) }.items.any { it is InkSticker })
        tap(activity, "Selesai")
        assertEquals(1, tap(activity, "Stiker, ketuk untuk mengatur ".trim()).coerceAtMost(1))
        shot("v28-16-stiker-dipilih")
        assertDekat(awal, stikerDi("v28-16-stiker-dipilih"))
        // Disentuh sungguhan: ketuk untuk memilih, lalu digeser. Letak barunya harus tersimpan begitu jari dilepas.
        back(activity)
        fun letak() = runBlocking { repo.inkOf(rich.id) }.items.filterIsInstance<InkSticker>().first().let { it.para to it.x }
        val asal = letak()
        bounds(activity, "Stiker, ketuk").center.let { drag(activity, (it.x to it.y) to (it.x to it.y), steps = 1) }
        settle(40)
        bounds(activity, "Stiker dipilih").center.let { drag(activity, (it.x to it.y) to (it.x - 110f to it.y)) }
        settle(40)
        back(activity)
        repeat(40) { if (letak() == asal) settle(20) }
        assertTrue("stiker yang digeser tersimpan: $asal jadi ${letak()}", letak() != asal)

        // 5. Catatan baru: kerangka siap isi.
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_NOTES)
        tap(activity, "Catatan baru")
        shot("v28-17-catatan-baru")
        assertEquals(1, tap(activity, "Pelajaran"))
        shot("v28-18-template")

        // 6. Hapus = Tempat sampah, bisa dipulihkan utuh dengan coretannya.
        runBlocking { repo.trashNote(rich.id) }
        assertTrue(runBlocking { repo.notes.first() }.none { it.id == rich.id })
        assertTrue(runBlocking { repo.inkOf(rich.id) }.items.isNotEmpty())
        runBlocking { repo.restoreNote(rich.id) }
        assertEquals(untouched, runBlocking { repo.notes.first() }.first { it.id == rich.id }.content)
        // Lewat 30 hari: dibuang; yang belum tetap ada.
        val old = runBlocking { db.noteDao().insert(Note(title = "Kedaluwarsa", content = "x", deletedAt = System.currentTimeMillis() - 31 * 86_400_000L)) }
        runBlocking { repo.purgeExpiredTrash() }
        val rows = runBlocking { db.noteDao().getAll() }
        assertTrue(rows.none { it.id == old })
        assertEquals(2, rows.count { it.deletedAt > 0 })
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_NOTES)
        scrollUp(activity, 3)
        shot("v28-19-daftar-bawah")
        tap(activity, "Tempat sampah")
        shot("v28-20-sampah")
    }
}
