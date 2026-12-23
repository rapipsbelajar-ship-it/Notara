package com.notara.app.screens

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.notara.app.MainActivity
import com.notara.app.R
import com.notara.app.data.AppDatabase
import com.notara.app.data.GlobalSearch
import com.notara.app.data.Note
import com.notara.app.data.NoteMeta
import com.notara.app.data.NoteExtras
import com.notara.app.data.NoteSort
import com.notara.app.data.ShelfView
import com.notara.app.data.ThemeMode
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.NotesViewModel
import com.notara.app.widget.NotesWidget
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import java.io.File

/** v3.0: folder bertingkat, kisi, urutan, saringan, catatan terkunci, dan widget catatan. */
class ShelfTest : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()
    private var secret = 0L

    override suspend fun seedAll(db: AppDatabase) {
        seed(db)
        val now = System.currentTimeMillis()
        val dao = db.noteDao()
        dao.insert(Note(title = "Limit fungsi", content = "Pendekatan nilai x ke a. Contoh soal ada di halaman 12.", folder = "Sekolah/Matematika", tags = "ujian", updatedAt = now - 1_000))
        dao.insert(Note(title = "Turunan", content = "- [x] Aturan pangkat\n- [ ] Aturan rantai", folder = "Sekolah/Matematika/Kalkulus", updatedAt = now - 2_000))
        dao.insert(Note(title = "Perang Diponegoro", content = "1825 sampai 1830 di Jawa Tengah.", folder = "Sekolah/Sejarah", tags = "ujian", updatedAt = now - 3_000))
        secret = dao.insert(Note(title = "Surat untuk nanti", content = "Rahasia besar tentang kejutan ulang tahun.", folder = "Pribadi", updatedAt = now))
        db.metaDao().put(NoteMeta(secret, locked = true))
        val fav = dao.insert(Note(title = "Resep nasi goreng", content = "Bawang putih, kecap, telur.", folder = "Pribadi", updatedAt = now - 90_000_000))
        db.metaDao().put(NoteMeta(fav, favorite = true))
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        val notes = androidx.lifecycle.ViewModelProvider(activity)[NotesViewModel::class.java]
        val db = AppDatabase.get(app)
        for (dark in listOf(false, true)) {
            vm.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
            val p = if (dark) "ra-gelap-" else "ra-"
            openTab(MainActivity.SCREEN_NOTES); notes.folder.value = null; notes.setShelf(ShelfView()); settle(20)
            shot(p + "01-daftar")
            assertFalse("isi terkunci tidak tampil", labels(activity).any { "kejutan" in it })
            notes.folder.value = "Sekolah"; settle(10); shot(p + "02-folder")
            notes.setShelf(ShelfView(grid = true, sort = NoteSort.TITLE)); notes.folder.value = null; settle(20); shot(p + "03-kisi")
        }
        vm.setThemeMode(ThemeMode.LIGHT); notes.setShelf(ShelfView()); settle(10)
        tap(activity, "Tampilan dan saringan"); shot("ra-04-tampilan"); sheetBack(activity)
        assertTrue("menu catatan terbuka", hold(activity, "Limit fungsi") > 0); shot("ra-05-menu-catatan"); sheetBack(activity)

        // Catatan terkunci tidak bocor lewat pencarian.
        val all = runBlocking { db.noteDao().getAll() }
        val extras = mapOf(secret to NoteExtras(runBlocking { db.metaDao().get(secret) }, 0, 0, 0, ""))
        assertEquals(1, GlobalSearch.search("kejutan", all, emptyList(), emptyList(), emptyList()).total)
        assertEquals(0, GlobalSearch.search("kejutan", all, emptyList(), emptyList(), emptyList(), extras = extras).total)

        // Widget: favorit dan yang terbaru, tanpa yang terkunci.
        val shadow = shadowOf(AppWidgetManager.getInstance(app))
        val id = shadow.createWidget(NotesWidget::class.java, R.layout.widget_notes)
        repeat(20) { settle(3); Thread.sleep(30) }
        val view = shadow.getViewFor(id)
        fun texts(v: View): List<String> = (if (v is TextView && v.visibility == View.VISIBLE) listOf(v.text.toString()) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) } else emptyList()
        val shown = texts(view)
        assertTrue(shown.toString(), "Limit fungsi" in shown && shown.none { "Surat" in it })
        val d = app.resources.displayMetrics.density
        view.measure(View.MeasureSpec.makeMeasureSpec((320 * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((190 * d).toInt(), View.MeasureSpec.EXACTLY))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screens/ra-10-widget.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
