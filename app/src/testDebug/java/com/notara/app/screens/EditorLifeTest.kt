package com.notara.app.screens

import android.content.Intent
import android.os.Bundle
import android.os.Parcel
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.InkDoc
import com.notara.app.data.InkSticker
import com.notara.app.data.InkTool
import com.notara.app.data.Note
import com.notara.app.data.NoteInk
import com.notara.app.data.NotaraRepository
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.RichEditText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment

/**
 * v2.9: catatan yang sedang ditulis harus selamat saat layar diputar, aplikasi ke latar, prosesnya
 * dimatikan sistem, dan saat isinya berubah dari laptop. Ditutup dengan catatan sangat panjang.
 */
class EditorLifeTest : ScreenshotTest() {
    override val shots = listOf("02-catatan" to MainActivity.SCREEN_NOTES)
    override val prefix = "umur-"
    override val lightToo = false

    private val db get() = AppDatabase.get(app)
    private val act get() = controller.get()

    private fun box(): RichEditText {
        fun find(v: View): RichEditText? {
            if (v is RichEditText) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        return find(act.window.decorView) ?: error("halaman catatan tidak terbuka; yang tampil: ${labels(act)}")
    }

    private fun keyboard(): InputConnection = box().apply { requestFocus() }.onCreateInputConnection(EditorInfo())!!
    private fun shown() = box().text.toString().trimEnd()
    private fun vm() = androidx.lifecycle.ViewModelProvider(act)[AppViewModel::class.java]
    private fun note(id: Long): Note = runBlocking { db.noteDao().getById(id)!! }
    private fun count() = runBlocking { db.noteDao().getAll() }.size

    private fun open(id: Long) {
        openTab(MainActivity.SCREEN_TODAY)
        openTab(MainActivity.SCREEN_NOTES)
        vm().openNoteRequest.value = id
        settle(40)
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        // 1. Diputar saat baru saja mengetik: isi dan riwayat urungkan tetap ada, tidak jadi dua catatan.
        val awal = count()
        assertEquals(1, tap(act, "Catatan baru"))
        keyboard().commitText("sebelum diputar", 1)
        RuntimeEnvironment.setQualifiers("w852dp-h393dp-land-xhdpi")
        controller.configurationChange(app.resources.configuration)
        settle(40)
        assertEquals("sebelum diputar", shown())
        keyboard().commitText("!", 1)
        settle(5)
        assertEquals("sebelum diputar!", shown())
        shot("umur-01-mendatar")
        tap(act, "Urungkan"); tap(act, "Urungkan")
        assertEquals("riwayat urungkan hilang saat diputar", "", shown())
        tap(act, "Ulangi"); tap(act, "Ulangi")
        assertEquals("sebelum diputar!", shown())
        RuntimeEnvironment.setQualifiers("w393dp-h852dp-port-xhdpi")
        controller.configurationChange(app.resources.configuration)
        settle(80)
        assertEquals("sebelum diputar!", shown())
        assertEquals(awal + 1, count())
        val id = runBlocking { db.noteDao().getAll() }.maxOf { it.id }
        assertEquals("sebelum diputar!", note(id).content)

        // 2. Ke latar tepat setelah mengetik: tidak menunggu jeda simpan otomatis.
        keyboard().commitText(" lalu pulang", 1)
        controller.pause().stop()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(400)
        assertEquals("sebelum diputar! lalu pulang", note(id).content)

        // 3. Prosesnya dimatikan sistem, lalu Notara dibuka lagi dari daftar aplikasi terakhir.
        val state = Bundle()
        controller.saveInstanceState(state).destroy()
        val parcel = Parcel.obtain()
        parcel.writeBundle(state)
        println("UKUR state layar: ${parcel.dataSize()} byte")
        assertTrue("state layar terlalu besar: ${parcel.dataSize()}", parcel.dataSize() < 400_000)
        parcel.setDataPosition(0)
        val back = parcel.readBundle(MainActivity::class.java.classLoader)
        controller = Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java)).setup(back)
        settle(60)
        assertEquals("sebelum diputar! lalu pulang", shown())
        keyboard().commitText(" lagi", 1)
        settle(80)
        assertEquals("sebelum diputar! lalu pulang lagi", note(id).content)
        assertEquals("catatan jadi dua setelah proses dimatikan", awal + 1, count())

        // 4. Laptop mengubah catatan yang sedang dibuka. Di sini tidak ada yang belum tersimpan: ikut berubah.
        val repo = NotaraRepository.get(app)
        runBlocking { repo.saveNoteRemapped(note(id).copy(content = "dari laptop")) }
        settle(60)
        assertEquals("dari laptop", shown())
        // Keduanya berubah bersamaan: yang di HP dipertahankan, versi laptop jadi catatan sendiri.
        keyboard().commitText("ketikan HP ", 1)
        runBlocking { repo.saveNoteRemapped(note(id).copy(content = "laptop lagi")) }
        settle(90)
        assertTrue(note(id).content, "ketikan HP" in note(id).content)
        val copies = runBlocking { db.noteDao().getAll() }.filter { it.title.endsWith("(versi laptop)") }
        assertEquals(listOf("laptop lagi"), copies.map { it.content })

        // 5. Catatan 50.000 huruf lebih, 300 coretan, 40 stiker.
        val paragraph = "- [ ] Paragraf dengan **tulisan tebal**, *miring*, dan ~~coret~~ yang cukup panjang supaya turun ke baris berikutnya di layar HP.\n"
        val long = buildString { while (length < 50_000) append(paragraph) }.trimEnd()
        val rows = long.count { it == '\n' } + 1
        val big = runBlocking { db.noteDao().insert(Note(title = "Catatan panjang", content = long)) }
        val sticker = "00112233445566778899aabbccddeeff"
        val ink = InkDoc(
            (0 until 300).map { i ->
                InkDoc.stroke(InkTool.PEN, i % 8, 2.4f, 393, (0..60).map { 30f + it * 4f to 10f + 8f * kotlin.math.sin(it * 0.4f) }, i % rows, 0f)
            } + (0 until 40).map { i -> InkSticker(sticker, 60f + i * 6f, 20f, 90f, 0f, i * (rows / 40), 393) }
        )
        runBlocking { db.inkDao().put(NoteInk.of(big, ink)) }
        val t0 = System.nanoTime()
        openTab(MainActivity.SCREEN_NOTES)
        vm().openNoteRequest.value = big
        while (runCatching { box() }.isFailure || box().text.length < 10_000) settle(1)
        println("UKUR buka catatan ${long.length} huruf: ${(System.nanoTime() - t0) / 1_000_000} ms (termasuk jeda tes)")
        settle(20)
        shot("umur-02-panjang")
        val ic = keyboard()
        box().setSelection(box().text.length - 1)
        val times = (1..60).map { val t = System.nanoTime(); ic.commitText("x", 1); (System.nanoTime() - t) / 1e6 }.sorted()
        println("UKUR ketik di catatan panjang: tengah ${"%.1f".format(times[30])} ms, terlama ${"%.1f".format(times.last())} ms")
        assertTrue("mengetik terlalu lambat: $times", times[30] < 60)
        settle(90)
        assertTrue(note(big).content.endsWith("x".repeat(60)))
        assertEquals(340, runBlocking { repo.inkOf(big) }.items.size)
        repeat(60) { tap1("Urungkan") }
        settle(90)
        assertEquals(long, note(big).content)
        shot("umur-03-panjang-diurungkan")
    }

    /** Ketuk tanpa menunggu lama, untuk urungkan beruntun. */
    private fun tap1(label: String) { tapQuick(act, label); settle(1) }
}
