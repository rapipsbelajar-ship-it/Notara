package com.notara.app.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Bundle
import android.os.Parcel
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.semantics.getOrNull
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import com.notara.app.data.FutureLetter
import com.notara.app.data.HabitMath
import com.notara.app.data.JournalMedia
import com.notara.app.data.JournalPage
import com.notara.app.data.JournalRecall
import com.notara.app.data.JournalSettings
import com.notara.app.data.MoodLog
import com.notara.app.data.NotaraRepository
import com.notara.app.data.PersonalKeys
import com.notara.app.data.Preferences
import com.notara.app.data.Profile
import com.notara.app.data.Setup
import com.notara.app.data.ThemeMode
import com.notara.app.media.AttachmentStore
import com.notara.app.media.VoiceStore
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.JournalViewModel
import com.notara.app.ui.RichEditText
import com.notara.app.ui.SelfViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.TimeZone

/** v3.1: alat bantu dan isi contoh untuk tes jurnal. */
abstract class JournalKit : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()
    override val lightToo = false

    protected val db get() = AppDatabase.get(app)
    protected val repo get() = NotaraRepository.get(app)
    protected val act get() = controller.get()
    protected val journal get() = androidx.lifecycle.ViewModelProvider(act)[JournalViewModel::class.java]
    protected fun pages() = runBlocking { db.diaryDao().pages() }
    protected fun logs() = runBlocking { db.diaryDao().logs() }
    protected fun seen(text: String) = labels(act).any { text in it }

    protected fun openJournal() {
        androidx.lifecycle.ViewModelProvider(act)[SelfViewModel::class.java].section.value = 0
        openTab(MainActivity.SCREEN_SELF)
    }

    protected fun box(): RichEditText {
        fun find(v: View): RichEditText? {
            if (v is RichEditText) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        return find(act.window.decorView) ?: error("halaman curhatan tidak terbuka; yang tampil: ${labels(act)}")
    }
    /** Ketuk yang paling depan: halaman curhatan menutupi halaman Jurnal yang juga punya pilihan suasana hati. */
    protected fun tapFront(label: String): Int {
        val hit = nodes(act, label).lastOrNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick) != null } ?: return 0
        hit.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!.invoke()
        settle()
        return 1
    }
    protected fun write() { assertEquals("tombol menulis: ${labels(act)}", 1, tapFront("Tulis curhatan")) }
    protected fun keyboard(): InputConnection = box().apply { requestFocus() }.onCreateInputConnection(EditorInfo())!!
    protected fun shown() = box().text.toString().trimEnd()

    @Before
    override fun setUp() {
        com.notara.app.data.LocalKeys::class.java.getDeclaredField("attachmentKeyCache").apply { isAccessible = true }.set(com.notara.app.data.LocalKeys, ByteArray(32) { 7 })
        super.setUp()
    }

    override suspend fun seedAll(db: AppDatabase) {
        repo.book.put(PersonalKeys.PROFILE, Profile(name = "Dera Putri").encode())
        seedJournal(db)
    }

    private fun picture(kind: Int): File {
        val w = 1200; val h = 900
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val (top, low) = listOf(0xFFF3C98B.toInt() to 0xFFE58E73.toInt(), 0xFFBFD9E2.toInt() to 0xFFEAF1E4.toInt(), 0xFF35435C.toInt() to 0xFFB8838B.toInt())[kind % 3]
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), top, low, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.color = 0xCCFFF4DA.toInt(); c.drawCircle(w * 0.68f, h * 0.42f, 74f, p)
        p.color = 0xFF5C7A5E.toInt(); c.drawOval(-300f, h * 0.62f, w * 0.8f, h * 1.6f, p)
        p.color = 0xFF3E5744.toInt(); c.drawOval(w * 0.3f, h * 0.7f, w * 1.4f, h * 1.7f, p)
        return File(app.cacheDir, "contoh-$kind.jpg").apply { outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    }

    protected suspend fun addPhoto(db: AppDatabase, page: Long, kind: Int) {
        val s = AttachmentStore.importFromFile(app, picture(kind))
        db.diaryDao().addMedia(JournalMedia(pageId = page, voice = false, fileName = s.fileName, width = s.width, height = s.height, sizeBytes = s.sizeBytes))
    }

    /** Sekitar sebelas pekan jurnal: beberapa ditulis tangan, sisanya pola sederhana. */
    protected suspend fun seedJournal(db: AppDatabase) {
        val dao = db.diaryDao()
        val now = System.currentTimeMillis()
        val today = CalendarMath.dayKey(now)
        val tz = TimeZone.getDefault()
        suspend fun page(day: Int, minute: Int, mood: Int, emotions: String, causes: String, title: String, text: String, favorite: Boolean = false, locked: Boolean = false, selfNote: String = ""): Long {
            val at = (HabitMath.startOfDayKey(day) + minute * 60_000L).coerceAtMost(now - 60_000L).coerceAtLeast(HabitMath.startOfDayKey(day))
            return dao.addPage(JournalPage(dayKey = day, at = at, offsetMin = tz.getOffset(at) / 60_000, title = title, text = text, mood = mood, emotions = emotions, causes = causes, selfNote = selfNote, favorite = favorite, locked = locked, createdAt = at + mood, updatedAt = at))
        }
        fun ago(n: Int) = HabitMath.addDays(today, -n)
        dao.addLog(MoodLog(dayKey = today, at = HabitMath.startOfDayKey(today) + 60_000L, offsetMin = tz.getOffset(now) / 60_000, mood = 3, emotions = "bingung"))
        val a = page(today, 5, 4, "lega,bangga", "tugas,capaian", "Presentasinya selesai juga", "Dari semalam aku deg-degan, tapi begitu mulai bicara ternyata lancar. Bu Ratna bilang datanya rapi. Pulangnya jalan kaki sambil lihat langit.")
        addPhoto(db, a, 0)
        val b = page(ago(1), 21 * 60 + 40, 2, "lelah,cemas", "tugas,tidur", "", "Tidur cuma empat jam dan masih ada dua bab yang belum disentuh. Rasanya semua orang lebih siap dari aku.", selfNote = "Pelan-pelan, satu bab dulu.")
        VoiceStore.file(app, "suara.enc").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(40)) }
        dao.addMedia(JournalMedia(pageId = b, voice = true, fileName = "suara.enc", durationMs = 42_000, sizeBytes = 40))
        page(ago(2), 22 * 60 + 5, 1, "kecewa,kesepian", "teman", "Yang nggak kuceritakan ke siapa-siapa", "Isi yang tidak boleh bocor ke mana pun.", locked = true)
        page(ago(3), 19 * 60 + 12, 3, "tenang", "keluarga", "", "Masak bareng Ibu. Sayurnya keasinan, kami tetap habiskan.")
        val e = page(ago(5), 17 * 60 + 25, 5, "bahagia,bersyukur", "teman,hobi", "Sore di bukit belakang", "Naik berempat, bawa termos teh. Mataharinya turun pelan dan nggak ada yang buka HP.", favorite = true)
        addPhoto(db, e, 2); addPhoto(db, e, 1)
        page(ago(7), 20 * 60, 4, "tenang", "keluarga", "Telepon dari Kakak", "Ngobrol satu jam, kebanyakan ketawa.")
        page(JournalRecall.monthsBack(today, 1), 18 * 60, 4, "bangga", "capaian", "Lari lima kilo tanpa berhenti", "Pertama kalinya. Kakinya gemetar tapi senyum terus.")
        page(JournalRecall.monthsBack(today, 12), 16 * 60, 5, "semangat", "depan", "Hari pertama di kos baru", "Kamarnya kecil, jendelanya besar. Aku taruh tanaman di sana.", favorite = true)
        val feel = listOf("lelah", "tenang", "cemas", "bersyukur", "lega", "bingung")
        val why = listOf("sekolah", "tugas", "tidur", "keluarga", "gerak", "u:Organisasi")
        for (n in 8..80) {
            if (n % 5 == 0 || n % 7 == 3) continue
            val mood = (3 + 1.6 * kotlin.math.sin(n * 0.55) + (n % 3 - 1) * 0.6).let { Math.round(it).toInt().coerceIn(1, 5) }
            if (n % 4 == 0) dao.addLog(MoodLog(dayKey = ago(n), at = HabitMath.startOfDayKey(ago(n)) + 20 * 3_600_000L, offsetMin = 0, mood = mood, emotions = feel[n % 6]))
            else page(ago(n), 20 * 60 + n % 50, mood, feel[n % 6], why[n % 6], "", listOf("Hari yang biasa, tapi sempat baca dua bab buku.", "Hujan dari siang. Aku di kamar saja, dengar lagu lama.", "Rapat lama sekali. Untung pulangnya ditraktir bakso.")[n % 3])
        }
        dao.addLetter(FutureLetter(title = "Untuk aku yang selesai ujian", text = "Kamu ingat malam-malam itu? Apa pun hasilnya, kamu sudah datang dan mencoba. Traktir dirimu es kopi, ya.", openDay = ago(1), createdAt = now - 40L * 86_400_000, updatedAt = now))
        dao.addLetter(FutureLetter(title = "Ulang tahun ke-20", text = "RAHASIA SURAT TERSEGEL", openDay = HabitMath.addDays(today, 120), createdAt = now - 3L * 86_400_000, updatedAt = now))
        repo.book.put(PersonalKeys.JOURNAL_CAUSES, "u:Organisasi")
    }

    /** Aplikasi ke latar lalu prosesnya dimatikan sistem; dibuka lagi dari daftar aplikasi terakhir. */
    protected fun killAndReturn() {
        controller.pause().stop()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(400)
        val state = Bundle()
        controller.saveInstanceState(state).destroy()
        val parcel = Parcel.obtain()
        parcel.writeBundle(state)
        assertTrue("state layar terlalu besar: ${parcel.dataSize()}", parcel.dataSize() < 400_000)
        parcel.setDataPosition(0)
        controller = Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java)).setup(parcel.readBundle(MainActivity::class.java.classLoader))
        settle(60)
    }
}

/** v3.1: menulis curhatan dari tombol +, simpan otomatis, proses dimatikan, beberapa curhatan sehari, dan sampah. */
class JournalWriteTest : JournalKit() {
    override suspend fun seedAll(db: AppDatabase) = repo.book.put(PersonalKeys.PROFILE, Profile(name = "Dera Putri").encode())

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        val today = CalendarMath.dayKey(System.currentTimeMillis())
        openJournal()
        shot("jt-01-kosong")

        // 1. Tombol + di Jurnal langsung membuka halaman curhatan: bukan menu, bukan editor catatan.
        write()
        assertTrue("judul halaman: ${labels(act)}", seen("Dera") && seen("kamu rasakan"))
        assertEquals("belum ada yang disimpan sebelum menulis", 0, pages().size)
        shot("jt-02-halaman")
        val ic = keyboard()
        ic.commitText("Hari ini akhirnya presentasi.", 1)
        assertEquals(1, tapFront("Baik")); assertEquals(1, tapFront("Lega"))
        settle(60)
        assertTrue("status simpan: ${labels(act)}", seen("Tersimpan"))
        var p = pages().single()
        assertEquals("Hari ini akhirnya presentasi.", p.text); assertEquals(4, p.mood); assertEquals("lega", p.emotions); assertEquals(today, p.dayKey)
        shot("jt-03-menulis")

        // Urungkan dan ulangi.
        keyboard().commitText(" Lancar!", 1); settle(5)
        tap(act, "Urungkan"); assertEquals("Hari ini akhirnya presentasi.", shown())
        tap(act, "Ulangi"); assertEquals("Hari ini akhirnya presentasi. Lancar!", shown())

        // Penyebab, termasuk buatan sendiri; tidak wajib.
        tap(act, "Ada kaitannya dengan sesuatu?"); tap(act, "Tugas"); tap(act, "Pencapaian")
        tap(act, "Tambah sendiri"); type(0, "Organisasi"); shot("jt-04-kategori"); assertEquals(1, tapTop(act, "Tambah"))
        settle(30)
        assertEquals(setOf("tugas", "capaian", "u:Organisasi"), pages().single().causes.split(',').toSet())
        scrollUp(act, 1); shot("jt-05-penyebab")

        // 2. Diputar: isi dan pilihan tetap, tetap satu curhatan.
        RuntimeEnvironment.setQualifiers("w852dp-h393dp-land-xhdpi"); controller.configurationChange(app.resources.configuration); settle(40)
        assertEquals("Hari ini akhirnya presentasi. Lancar!", shown())
        shot("jt-06-mendatar")
        RuntimeEnvironment.setQualifiers("w393dp-h852dp-port-xhdpi"); controller.configurationChange(app.resources.configuration); settle(60)
        assertEquals(1, pages().size)

        // 3. Prosesnya dimatikan tepat setelah mengetik.
        keyboard().commitText(" Pulangnya jalan kaki.", 1)
        killAndReturn()
        assertEquals("Hari ini akhirnya presentasi. Lancar! Pulangnya jalan kaki.", shown())
        keyboard().commitText(" Senang.", 1); settle(80)
        p = pages().single()
        assertEquals("Hari ini akhirnya presentasi. Lancar! Pulangnya jalan kaki. Senang.", p.text)
        assertEquals(4, p.mood); assertEquals("lega", p.emotions)

        // 4. Selesai: tiga pilihan, semuanya opsional.
        assertEquals(1, tap(act, "Selesai")); shot("jt-07-selesai")
        assertTrue(seen("Simpan curhatan") && seen("Refleksi diri") && seen("Tulis pesan untuk diri sendiri"))
        tapTop(act, "Refleksi diri"); shot("jt-08-refleksi"); type(0, "Temanku yang menunggu di luar."); tapTop(act, "Tambahkan ke curhatan")
        tapTop(act, "Tulis pesan untuk diri sendiri"); type(0, "Kamu bisa, ternyata."); shot("jt-09-pesan"); tapTop(act, "Simpan pesan")
        tapQuick(act, "Simpan curhatan"); settle(8); photo("jt-10-tersimpan")
        settle(40)
        p = pages().single()
        assertTrue(p.text, "Temanku yang menunggu di luar." in p.text); assertEquals("Kamu bisa, ternyata.", p.selfNote)
        assertEquals("tanaman disiram sekali", 1, runBlocking { repo.book.value(PersonalKeys.PLANT_JOURNAL) }.orEmpty().split(',').count { it == "$today" })
        shot("jt-11-setelah-simpan")

        // 5. Curhatan kedua di hari yang sama punya isi, jam, dan suasana hatinya sendiri.
        write()
        keyboard().commitText("Malamnya kok sepi, ya.", 1)
        tapFront("Kurang baik"); settle(60)
        back(act)
        assertEquals(2, pages().size)
        assertEquals(listOf(4, 2), pages().map { it.mood }); assertEquals(2, pages().map { it.createdAt }.toSet().size)
        shot("jt-12-dua-curhatan")
        assertEquals(1, runBlocking { repo.book.value(PersonalKeys.PLANT_JOURNAL) }.orEmpty().split(',').size)

        // 6. Hanya suasana hati, tanpa tulisan: jadi catatan suasana hati, bukan curhatan kosong.
        val before = logs().size
        write()
        tapFront("Bahagia"); settle(20); back(act); settle(20)
        assertEquals(2, pages().size); assertEquals(before + 1, logs().size)
        // Halaman yang dibuka lalu ditutup tidak meninggalkan apa pun.
        write(); settle(10); back(act); settle(20)
        assertEquals(2, pages().size); assertEquals(before + 1, logs().size)

        // 7. Curhatan lama diubah, dihapus, dan dikembalikan.
        val second = pages().last()
        runBlocking { repo.diary.trash(second.id) }; settle(20)
        assertFalse("yang dihapus masih tampil", seen("Malamnya kok sepi"))
        journal.restore(second.id); settle(20)
        assertTrue(seen("Malamnya kok sepi"))

        // 8. Pindah zona waktu: hari dan jam curhatan lama tidak bergeser, dan yang baru ikut zona baru.
        val zone = TimeZone.getDefault()
        val old = pages().first()
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
        try {
            settle(10)
            assertEquals(old, pages().first())
            assertEquals(com.notara.app.data.JournalTime.clock(old.at, old.offsetMin), com.notara.app.data.JournalTime.clock(pages().first().at, pages().first().offsetMin))
            openTab(MainActivity.SCREEN_TODAY); openJournal(); write()
            keyboard().commitText("Dari pulau jauh.", 1); settle(60); back(act)
            val far = pages().first { it.text == "Dari pulau jauh." }
            assertEquals(14 * 60, far.offsetMin); assertEquals(CalendarMath.dayKey(System.currentTimeMillis()), far.dayKey)
        } finally { TimeZone.setDefault(zone) }

        // 9. Panduan menulis: pertanyaannya masuk satu per satu.
        openJournal(); val count = pages().size; write()
        tap(act, "Bantu menulis"); shot("jt-13-panduan"); assertEquals(1, tapTop(act, "Jurnal rasa syukur")); settle(20)
        shot("jt-14-panduan-isi")
        assertTrue("pertanyaan panduan masuk: '${shown()}'", shown().contains("?") || shown().isNotBlank())
        tap(act, "Mode fokus"); shot("jt-15-fokus")
        back(act)
        tap(act, "Huruf dan kertas"); shot("jt-16-huruf"); back(act)
        tap(act, "Pilihan curhatan"); shot("jt-17-pilihan"); sheetBack(act)
        back(act)
        assertEquals("pertanyaan yang belum dijawab tidak jadi curhatan", count, pages().size)
        openJournal(); write(); tap(act, "Bantu menulis"); assertEquals(1, tapTop(act, "Jurnal rasa syukur")); settle(20)
        keyboard().commitText("Teh hangat.", 1); settle(60); back(act)
        assertTrue("jawaban tersimpan bersama pertanyaannya", pages().size == count + 1 && pages().any { "Teh hangat." in it.text && "?" in it.text })

        // 10. Tombol + mengikuti bagian yang sedang dibuka.
        androidx.lifecycle.ViewModelProvider(act)[SelfViewModel::class.java].section.value = 1; settle(20)
        assertEquals(1, tap(act, "Kebiasaan baru")); shot("jt-18-tambah-kebiasaan"); closeSheet(act)
        androidx.lifecycle.ViewModelProvider(act)[SelfViewModel::class.java].section.value = 2; settle(20)
        assertEquals(1, tap(act, "Tambah target atau aturan")); shot("jt-19-tambah-aturan")
        assertEquals(1, tapTop(act, "Blokir satu situs")); shot("jt-20-situs"); closeSheet(act)
    }
}

/** v3.1: tampilan jurnal berisi, gelap dan terang, tiap suasana hati, riwayat, perjalanan emosi, surat, dan pilihan. */
open class JournalLookTest : JournalKit() {
    protected open val p = "jl-"
    protected open val all = true

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        openJournal()
        for (dark in if (all) listOf(false, true) else listOf(true)) {
            val s = p + if (dark) "gelap-" else "terang-"
            vm.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT); settle(20)
            openTab(MainActivity.SCREEN_TODAY); openJournal(); top()
            shot(s + "01-jurnal")
            scrollUp(act, 1, 0.28f); shot(s + "02-jurnal"); scrollUp(act, 1, 0.28f); shot(s + "03-jurnal"); scrollUp(act, 2); shot(s + "04-jurnal")
            tap(act, "Buka"); shot(s + "05-kalender"); tap(act, "Tutup")
            tap(act, "Semua curhatan"); shot(s + "10-riwayat"); scrollUp(act, 1); shot(s + "11-riwayat")
            tap(act, "Tampilkan sebagai kalender"); shot(s + "12-kalender"); tap(act, "Tampilkan sebagai linimasa")
            tap(act, "Perjalanan"); top(); shot(s + "13-perjalanan"); scrollUp(act, 1); shot(s + "14-perjalanan"); scrollUp(act, 1); shot(s + "15-perjalanan")
            top(); tap(act, "30 hari"); settle(20); shot(s + "16-sebulan"); scrollUp(act, 1); shot(s + "17-sebulan"); scrollUp(act, 1); shot(s + "17b-sebulan")
            top(); tap(act, "3 bulan"); settle(20); shot(s + "18-tiga-bulan")
            top(); tap(act, "1 tahun"); settle(20); shot(s + "19-setahun")
            back(act)
            openTab(MainActivity.SCREEN_LETTERS); shot(s + "20-surat")
            assertFalse("isi surat tersegel bocor", seen("RAHASIA SURAT"))
            tap(act, "Ulang tahun ke-20"); shot(s + "21-tersegel"); assertFalse("isi surat tersegel bocor", seen("RAHASIA SURAT")); closeOr(); 
            tap(act, "Tulis surat"); type(0, "Untuk nanti"); type(1, "Semoga kamu masih suka jalan sore."); shot(s + "22-tulis-surat"); back(act); tapTop(act, "Buang")
            back(act)
            openJournal(); scrollUp(act, 4); tap(act, "Privasi dan pilihan jurnal"); shot(s + "23-privasi"); scrollUp(act, 1); shot(s + "24-privasi"); back(act); back(act)
            val first = pages().first { it.title.startsWith("Presentasinya") }
            openTab(MainActivity.SCREEN_TODAY); openJournal(); tap(act, first.title); openPage(first.title); shot(s + "30-curhatan"); scrollUp(act, 1); shot(s + "31-curhatan"); back(act)
        }
        if (!all) return
        // Tiap suasana hati di halaman depan, dengan pemandangan dan tanggapannya.
        vm.setThemeMode(ThemeMode.LIGHT)
        val today = CalendarMath.dayKey(System.currentTimeMillis())
        listOf("Sedih", "Kurang baik", "Biasa", "Baik", "Bahagia").forEachIndexed { i, label ->
            runBlocking { db.diaryDao().deletePages(); db.diaryDao().deleteLogs(); db.diaryDao().addLog(MoodLog(dayKey = today, at = System.currentTimeMillis() - 30 * 60_000L, offsetMin = 0, mood = i + 1)) }
            openTab(MainActivity.SCREEN_TODAY); openJournal(); settle(30); top()
            shot("${p}suasana-${i + 1}-${label.lowercase().replace(' ', '-')}")
        }
        // Pilihan diubah berkali-kali dalam sehari: semuanya tercatat, dan tombolnya bekerja.
        assertEquals(1, tapFront("Biasa")); settle(20)
        assertEquals(listOf(5, 3), logs().sortedBy { it.at }.map { it.mood })
        top(); shot("${p}suasana-berubah")
        openTab(MainActivity.SCREEN_TODAY); scrollUp(act, 2); shot("${p}hari-ini")
    }

    private fun top() { scrollUp(act, 5, -0.28f); settle(10) }

    /** Baris curhatan memuat jam, judul, dan isinya dalam satu komponen. */
    private fun openPage(title: String) {
        if (runCatching { box() }.isSuccess) return
        journalOpen(pages().first { it.title == title }.id)
    }
    private fun journalOpen(id: Long) { println("BUKA lewat riwayat $id"); tapStarting(id) }
    private fun tapStarting(id: Long) {
        val page = pages().first { it.id == id }
        val time = com.notara.app.data.JournalTime.clock(page.at, page.offsetMin)
        tap(act, "$time ")
        if (runCatching { box() }.isFailure) error("curhatan tidak terbuka: ${labels(act)}")
    }
    private fun closeOr() { tap(act, "Biarkan") }
}

/** v3.1: huruf HP 1,5 kali. */
class JournalBigTextTest : JournalLookTest() {
    override val p = "jb-"
    override val all = false
    @Before override fun setUp() { RuntimeEnvironment.setFontScale(1.5f); super.setUp() }
}

/** v3.1: HP kecil. */
@Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi")
class JournalSmallTest : JournalLookTest() {
    override val p = "jk-"
    override val all = false
}

/** v3.1: jurnal terkunci, satu curhatan terkunci, pencarian, dan yang tidak boleh bocor. */
class JournalLockTest : JournalKit() {
    override suspend fun seedAll(db: AppDatabase) { super.seedAll(db); repo.book.put(PersonalKeys.JOURNAL, JournalSettings(lockAll = true, inSearch = true).encode()) }

    @Before
    override fun setUp() {
        super.setUp()
        Preferences(app).setPin("2580")
        Preferences(app).setup = Setup.DONE
    }

    private fun pin() { "2580".forEach { tapQuick(act, it.toString()); settle(2) }; settle(60) }
    /** Seperti laptop yang sudah dipasangkan membuka halaman Jurnal atau Hari ini. */
    private fun laptop(path: String, day: Int = 0, body: String? = null): Pair<Int, String> = runBlocking {
        val query = if (day == 0) emptyMap() else mapOf("day" to "$day")
        val r = com.notara.app.sync.SyncApi(app).handle(com.notara.app.sync.HttpLite.Request(if (body == null) "GET" else "POST", "/api/$path", query, emptyMap(), body.orEmpty().toByteArray()))
        r.status to String(r.body, Charsets.UTF_8)
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        val secrets = listOf("Presentasinya", "Masak bareng", "Tidur cuma empat jam", "tidak boleh bocor", "Yang nggak kuceritakan", "Lega", "Sore di bukit")
        fun leak(where: String) = secrets.forEach { s -> assertFalse("$s bocor di $where: ${labels(act)}", seen(s)) }
        pin()
        openTab(MainActivity.SCREEN_TODAY); scrollUp(act, 3); leak("Hari ini"); shot("jg-01-hari-ini")
        openJournal(); leak("Jurnal terkunci"); assertTrue(labels(act).toString(), seen("Jurnalmu terkunci")); shot("jg-02-terkunci")
        assertTrue("pratinjau aplikasi terakhir disembunyikan", act.privatePage)

        // Laptop yang terhubung juga tidak melihat apa pun, dan tidak bisa menulis ke sana.
        pages().map { it.dayKey }.distinct().forEach { d -> val (code, text) = laptop("journal", d); assertEquals(200, code); assertTrue(text, "\"closed\":true" in text); secrets.forEach { assertFalse("$it bocor ke laptop", it in text) } }
        assertEquals(200, laptop("today").first); secrets.forEach { assertFalse("$it bocor ke laptop", it in laptop("today").second) }
        assertEquals(403, laptop("journal", body = "{\"text\":\"dari laptop\"}").first)

        // Menulis tanpa membuka: hanya halaman kosong yang terlihat, dan yang lama tetap tertutup sesudahnya.
        tap(act, "Tulis curhatan tanpa membuka"); leak("halaman baru")
        keyboard().commitText("Ditulis selagi terkunci.", 1); settle(60); back(act)
        assertTrue(pages().any { it.text == "Ditulis selagi terkunci." }); leak("setelah menulis"); assertFalse(seen("Ditulis selagi terkunci"))

        // Pencarian semua data tidak menampilkan apa pun selama jurnal dikunci, walau dulu diizinkan.
        openTab(MainActivity.SCREEN_TODAY); tap(act, "Cari di semua data"); tap(act, "Cari"); type(0, "presentasinya"); settle(20)
        assertFalse("jurnal terkunci ikut dicari", seen("Dari semalam")); shot("jg-03-cari"); back(act)

        // Riwayat, surat, dan pilihannya juga minta PIN.
        openTab(MainActivity.SCREEN_LETTERS); assertTrue(seen("Jurnal terkunci")); leak("surat"); shot("jg-04-surat-terkunci"); back(act)
        openJournal(); tap(act, "Buka jurnal"); shot("jg-05-pin"); leak("halaman PIN")
        "1111".forEach { tapQuick(act, it.toString()); settle(2) }; settle(30); leak("PIN salah")
        pin(); assertTrue("terbuka setelah PIN benar", seen("Presentasinya")); shot("jg-06-terbuka")

        // Satu curhatan yang dikunci tetap tertutup walau jurnalnya sudah dibuka.
        assertFalse(seen("Yang nggak kuceritakan")); assertTrue(seen("Curhatan terkunci"))
        val locked = pages().first { it.locked }
        val time = com.notara.app.data.JournalTime.clock(locked.at, locked.offsetMin)
        println("TERKUNCI ${labels(act).filter { "terkunci" in it.lowercase() || time in it }}")
        journal.relock(); settle(20); leak("setelah ditinggal"); assertTrue(seen("Jurnalmu terkunci"))
        journal.opened = true; settle(20)

        // Dimatikan kuncinya: pencarian hanya memuat yang tidak dikunci sendiri.
        journal.saveSettings { it.copy(lockAll = false, inSearch = true) }; settle(20)
        openTab(MainActivity.SCREEN_TODAY); tap(act, "Cari di semua data"); tap(act, "Cari"); type(0, "presentasinya"); settle(30)
        assertTrue("jurnal yang diizinkan ikut dicari: ${labels(act)}", seen("Presentasinya selesai juga")); shot("jg-07-cari-diizinkan")
        type(0, "bocor"); settle(30); assertFalse("curhatan terkunci ikut dicari", seen("tidak boleh bocor")); back(act)
        laptop("journal", locked.dayKey).second.let { assertTrue(it, "\"hidden\":1" in it); assertFalse("curhatan terkunci bocor ke laptop", "tidak boleh bocor" in it || "Yang nggak kuceritakan" in it) }
        assertEquals("curhatan terkunci tidak bisa ditimpa dari laptop", 404, laptop("journal", body = "{\"id\":${locked.id},\"text\":\"timpa\"}").first)
        assertEquals(locked, pages().first { it.id == locked.id })

        // Pilihan lain tersimpan, dan hapus permanen minta diketik.
        journal.saveSettings { it.copy(hideRecents = false) }; openJournal(); settle(10); assertFalse(act.privatePage)
        scrollUp(act, 5); tap(act, "Privasi dan pilihan jurnal"); scrollUp(act, 3); tap(act, "Hapus semua jurnal"); shot("jg-08-hapus")
        tapTop(act, "Hapus selamanya"); settle(20); assertTrue("terhapus tanpa mengetik kata pengaman", pages().isNotEmpty())
        type(0, "hapus"); assertEquals(1, tapTop(act, "Hapus selamanya")); settle(40)
        assertEquals(0, pages().size); assertEquals(0, logs().size); assertEquals(0, runBlocking { db.diaryDao().letters() }.size)
        assertEquals(0, runBlocking { db.diaryDao().media() }.size)
    }
}
