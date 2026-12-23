package com.notara.app.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.BoardMath
import com.notara.app.data.CalendarMath
import com.notara.app.data.Exam
import com.notara.app.data.Flashcard
import com.notara.app.data.Grade
import com.notara.app.data.GradeKind
import com.notara.app.data.GradePlan
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Note
import com.notara.app.data.ObjectKind
import com.notara.app.data.Subject
import com.notara.app.data.ThemeMode
import com.notara.app.data.UnlockWay
import com.notara.app.guard.GuardActivity
import com.notara.app.guard.GuardPrefs
import com.notara.app.speech.DictationPrefs
import com.notara.app.speech.Ears
import com.notara.app.speech.HearListener
import com.notara.app.speech.HearProblem
import com.notara.app.speech.VoiceRoute
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.BoardRequest
import com.notara.app.ui.BoardViewModel
import com.notara.app.ui.CalmViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** v3.2: isi contoh sekolah: empat mapel, satu semester nilai, dan dua ujian. */
abstract class SchoolKit : ScreenshotTest() {
    override val shots = emptyList<Pair<String, Int>>()
    override val lightToo = false
    protected val db get() = AppDatabase.get(app)
    protected val repo get() = NotaraRepository.get(app)
    protected val act get() = controller.get()
    protected var math = 0L
    protected var bio = 0L
    protected val day get() = CalendarMath.startOfDay(System.currentTimeMillis())
    protected val DAY = 86_400_000L

    override suspend fun seedAll(db: AppDatabase) {
        com.notara.app.features.Extras.setStudy(app, true)
        val d = db.studyDao()
        math = d.insertSubject(Subject(name = "Matematika", colorIndex = 1))
        bio = d.insertSubject(Subject(name = "Biologi", colorIndex = 4))
        d.insertSubject(Subject(name = "Bahasa Inggris", colorIndex = 2))
        d.insertSubject(Subject(name = "Sejarah Indonesia", colorIndex = 6))
    }

    protected suspend fun fill() {
        val now = System.currentTimeMillis()
        listOf(78.0 to GradeKind.TASK, 84.0 to GradeKind.TASK, 71.5 to GradeKind.QUIZ, 80.0 to GradeKind.MID).forEachIndexed { i, (v, k) ->
            repo.school.saveGrade(Grade(subjectId = math, title = listOf("Bab 1", "Bab 2", "", "")[i], kind = k.key, score = v, at = now - i * 3_600_000L))
        }
        repo.school.savePlan(GradePlan(math, target = 85.0, weights = com.notara.app.data.GradeMath.encode(mapOf(GradeKind.TASK to 30, GradeKind.QUIZ to 10, GradeKind.MID to 25, GradeKind.FINAL to 35))))
        listOf(92.0, 88.0, 95.0).forEachIndexed { i, v -> repo.school.saveGrade(Grade(subjectId = bio, title = "Praktikum ${i + 1}", kind = GradeKind.PRACTICE.key, score = v, at = now - i * 7_200_000L)) }
        db.learnDao().addCard(Flashcard(subjectId = bio, front = "Osmosis", back = "Perpindahan air"))
        repo.school.saveExam(Exam(subjectId = bio, title = "UAS Biologi", at = day + 6 * DAY + 27_000_000L), listOf("Sel dan jaringan", "Sistem peredaran darah", "Pencernaan", "Pernapasan", "Ekskresi", "Koordinasi", "Reproduksi"))
        repo.school.saveExam(Exam(subjectId = math, title = "UAS Matematika", at = day + 9 * DAY + 27_000_000L), listOf("Trigonometri", "Vektor", "Limit fungsi"))
    }

    /** Layar sekolah yang padat, untuk huruf besar dan HP kecil. */
    protected fun tour(p: String, shot: (String) -> Unit) {
        runBlocking { fill() }
        openTab(MainActivity.SCREEN_STUDY); settle(30)
        tap(act, "Nilai"); shot("$p-01-nilai"); tap(act, "Matematika"); shot("$p-02-mapel"); tapTop(act, "Bobot per jenis"); shot("$p-03-bobot"); tapTop(act, "Batal"); sheetBack(act)
        tap(act, "Nilai baru"); shot("$p-04-nilai-baru"); tapTop(act, "Batal")
        tap(act, "Ujian"); shot("$p-05-ujian"); tap(act, "UAS Biologi"); shot("$p-06-isi-ujian"); tapTop(act, "Ubah ujian"); shot("$p-07-ubah-ujian"); tapTop(act, "Batal")
        val g = Robolectric.buildActivity(GuardActivity::class.java, GuardActivity.intent(app, GuardActivity.MODE_UNLOCK, GuardActivity.ACTION_BLOCKER_OFF)).setup(); settle(20)
        shot("$p-08-meditasi"); g.pause().stop().destroy(); settle(5)
    }

    protected fun shows(text: String) = labels(act).any { text in it }
    protected fun mustShow(text: String) = assertTrue("'$text' tidak tampil: ${labels(act)}", shows(text))
}

/** Nilai per mapel dan rencana ujian, dari kosong sampai terisi. */
class SchoolTest : SchoolKit() {
    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        vm.setThemeMode(ThemeMode.LIGHT)
        openTab(MainActivity.SCREEN_STUDY); settle(20)

        // 1. Nilai pertama dicatat dari layar kosong.
        assertEquals(1, tap(act, "Nilai")); shot("sk-01-nilai-kosong")
        assertEquals(1, tap(act, "Catat nilai"))
        tapTop(act, "Simpan")
        assertEquals("belum ada nilai, Simpan tidak boleh jalan", 0, runBlocking { db.schoolDao().grades() }.size)
        type(0, "17"); type(1, "20"); type(2, "Bab 1")
        mustShow("Sama dengan 85 dari 100")
        assertEquals(1, tapTop(act, "Pelajaran")); shot("sk-02-pilih-mapel"); assertEquals(1, tapTop(act, "Matematika")); shot("sk-03-nilai-baru")
        assertEquals(1, tapTop(act, "Simpan")); settle(20)
        val first = runBlocking { db.schoolDao().grades() }.single()
        assertEquals(math, first.subjectId); assertEquals(17.0, first.score, 0.0); assertEquals(20.0, first.maxScore, 0.0); assertEquals("Bab 1", first.title)
        shot("sk-04-satu-nilai"); mustShow("Rata-rata 1 mapel")

        // 2. Ujian pertama: materi ditempel, dibagi, muncul di Tugas, Jadwal, dan Hari ini.
        assertEquals(1, tap(act, "Ujian")); shot("sk-05-ujian-kosong")
        assertEquals(1, tap(act, "Tambah ujian"))
        type(0, "UTS"); type(1, "1. Trigonometri\n2. Vektor\n- Limit fungsi\n"); settle(10)
        shot("sk-06-ujian-baru"); mustShow("materi per hari")
        assertEquals(1, tapTop(act, "Simpan")); settle(30)
        val exam = runBlocking { db.schoolDao().exams() }.single()
        val topics = runBlocking { db.schoolDao().topics() }.filter { it.examId == exam.id }
        assertEquals("tiga materi dan satu hari mengulang", 4, topics.size)
        assertNotNull("ada acaranya di Jadwal", exam.eventId?.let { id -> runBlocking { db.eventDao().getAll() }.firstOrNull { it.id == id } })
        shot("sk-07-satu-ujian"); mustShow("0 dari 4 materi selesai")
        runBlocking { repo.school.deleteExam(exam.id); fill() }; settle(30)
        assertEquals("ujian yang dihapus membawa materinya", 0, runBlocking { db.schoolDao().topics() }.count { it.examId == exam.id })
        shot("sk-08-ujian")

        // 3. Isi satu ujian: centang materi, fokus, kartu.
        assertEquals(1, tap(act, "UAS Biologi")); shot("sk-09-isi-ujian"); mustShow("6 hari lagi")
        val task = runBlocking { db.studyDao().getTasks() }.first { it.title == "Sel dan jaringan" }
        assertEquals(1, tapTop(act, "Sel dan jaringan")); settle(10)
        assertTrue("tercentang", runBlocking { db.studyDao().getTasks() }.first { it.id == task.id }.done)
        mustShow("1 dari 8 materi selesai"); shot("sk-10-dicentang")
        assertEquals(1, tapTop(act, "Mulai fokus")); shot("sk-11-fokus"); mustShow("Biologi")

        // 4. Nilai yang sudah terisi: yang dibutuhkan, coba-coba, target, bobot.
        assertEquals(1, tap(act, "Nilai")); settle(20); shot("sk-12-nilai")
        assertEquals(1, tap(act, "Matematika")); settle(20); shot("sk-13-mapel")
        mustShow("untuk mencapai 85"); mustShow("Kalau dapat")
        assertEquals(1, tapTop(act, "Tambah target")); settle(10)
        assertEquals(86.0, runBlocking { db.schoolDao().plans() }.first { it.subjectId == math }.target, 0.0); mustShow("untuk mencapai 86")
        assertEquals(1, tapTop(act, "Bobot per jenis")); shot("sk-14-bobot"); mustShow("Jumlahnya pas 100."); assertEquals(1, tapTop(act, "Batal"))
        assertEquals(1, tapTop(act, "Bab 2")); shot("sk-15-ubah-nilai"); assertEquals(1, tapTop(act, "Hapus nilai")); shot("sk-16-hapus-nilai"); assertEquals(1, tapTop(act, "Hapus")); settle(20)
        assertFalse(runBlocking { db.schoolDao().grades() }.any { it.title == "Bab 2" })
        sheetBack(act)

        // 5. Hari ini, dan versi gelapnya.
        openTab(MainActivity.SCREEN_TODAY); settle(20); shot("sk-20-hari-ini"); mustShow("UAS Biologi")
        vm.setThemeMode(ThemeMode.DARK)
        openTab(MainActivity.SCREEN_STUDY); settle(20)
        tap(act, "Nilai"); shot("sk-21-nilai-gelap"); tap(act, "Matematika"); shot("sk-22-mapel-gelap"); sheetBack(act)
        tap(act, "Ujian"); shot("sk-23-ujian-gelap"); tap(act, "UAS Matematika"); shot("sk-24-isi-ujian-gelap"); sheetBack(act)
    }
}

/** Huruf HP 1,5 kali. */
class SchoolBigTextTest : SchoolKit() {
    @Before
    override fun setUp() { RuntimeEnvironment.setFontScale(1.5f); super.setUp() }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) = tour("sb", shot)
}

/** HP kecil. */
@Config(sdk = [34], qualifiers = "w320dp-h568dp-xhdpi")
class SchoolSmallTest : SchoolKit() {
    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) = tour("ss", shot)
}

/** Meditasi (mulai, tengah, selesai) beserta pilihan membuka pemblokir. */
class CalmTest : SchoolKit() {
    private fun guard(mode: String, action: String? = null) = Robolectric.buildActivity(GuardActivity::class.java, GuardActivity.intent(app, mode, action)).setup().also { settle(20) }
    private fun calm(a: GuardActivity) = androidx.lifecycle.ViewModelProvider(a)[CalmViewModel::class.java]

    /** Mundurkan waktu mulainya, lalu biarkan layarnya menghitung sebentar. */
    private fun pass(a: GuardActivity, ms: Long) {
        val vm = calm(a)
        CalmViewModel::class.java.getDeclaredMethod("setStartedAt", Long::class.javaPrimitiveType).apply { isAccessible = true }.invoke(vm, vm.startedAt - ms)
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        // Pengaturan 3.1 yang memakai push up: sesudah naik versi jadi meditasi, dan tidak ada yang terkunci.
        val raw = app.getSharedPreferences("notara_guard", android.content.Context.MODE_PRIVATE)
        raw.edit().putString("unlock_method", "PUSHUP").putInt("pushup_target", 25).commit()
        assertEquals(UnlockWay.CALM, GuardPrefs.unlockWay(app))
        GuardPrefs.setBlockerOn(app, true)

        val blocked = guard(GuardActivity.MODE_BLOCKED_PAGE); shot("md-01-diblokir")
        assertFalse("push up masih disebut: ${labels(act)}", shows("ush up"))
        blocked.pause().stop().destroy(); settle(5)

        com.notara.app.ui.Motion.infinite = true
        val g = guard(GuardActivity.MODE_UNLOCK, GuardActivity.ACTION_BLOCKER_OFF)
        settle(3); pass(g.get(), 2 * 60_000L + 8_500L); settle(3)
        com.notara.app.ui.Motion.infinite = false; settle(20)
        shot("md-02-setengah"); mustShow("Meditasi, sisa 2 menit")
        assertTrue("belum boleh mati", GuardPrefs.blockerOn(app))
        assertEquals("belum ada tombol mematikan", 0, tapTop(act, "Matikan pemblokir"))
        // Layarnya ditinggal: mulai lagi dari awal.
        g.pause().stop(); settle(3); g.start().resume(); settle(10)
        assertEquals(1, calm(g.get()).restarts); shot("md-03-mulai-lagi"); mustShow("Meditasi, sisa 5 menit"); mustShow("Tadi kamu keluar")
        calm(g.get()).finish(); settle(10); shot("md-04-selesai"); mustShow("Udah lebih tenang?")
        assertTrue("selesai pun belum mati sendiri", GuardPrefs.blockerOn(app))
        assertEquals(1, tapTop(act, "Matikan pemblokir")); settle(10)
        assertFalse("dimatikan sesudah memilih", GuardPrefs.blockerOn(app))
        g.pause().stop().destroy(); settle(5)

        // PIN tetap bisa dipakai di sebelah meditasi.
        GuardPrefs.setControlPin(app, "482915"); GuardPrefs.setUnlockWay(app, UnlockWay.EITHER); GuardPrefs.setBlockerOn(app, true)
        val both = guard(GuardActivity.MODE_UNLOCK, GuardActivity.ACTION_BLOCKER_OFF); shot("md-05-pilihan"); assertEquals(1, tapTop(act, "PIN kontrol")); shot("md-06-pin")
        both.pause().stop().destroy(); settle(5)
        openTab(MainActivity.SCREEN_GUARD); settle(20); scrollUp(act, 1); shot("md-07-jaga-diri"); scrollUp(act, 1); shot("md-08-jaga-diri"); scrollUp(act, 2); shot("md-09-jaga-diri")
        assertFalse("push up masih disebut: ${labels(act)}", shows("ush up"))
    }
}

/** Foto papan tulis: ditemukan, diluruskan, dijelaskan, masuk catatan mapelnya. */
class BoardTest : SchoolKit() {
    override suspend fun seedAll(db: AppDatabase) {
        com.notara.app.data.LocalKeys::class.java.getDeclaredField("attachmentKeyCache").apply { isAccessible = true }.set(com.notara.app.data.LocalKeys, ByteArray(32) { 7 })
        super.seedAll(db)
    }

    /** Papan putih dilihat dari samping, dengan bayangan dan pantulan lampu. */
    private fun photo(): File {
        val board = Bitmap.createBitmap(1400, 900, Bitmap.Config.ARGB_8888)
        val c = Canvas(board); c.drawColor(0xFFF4F5F2.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFF1F3F8F.toInt(); p.textSize = 92f; p.isFakeBoldText = true; c.drawText("Turunan fungsi", 90f, 150f, p)
        p.isFakeBoldText = false; p.textSize = 66f; p.color = 0xFF222222.toInt()
        listOf("f(x) = 3x² + 2x", "f'(x) = 6x + 2", "Contoh: x = 4, hasilnya 26").forEachIndexed { i, t -> c.drawText(t, 90f, 290f + i * 105f, p) }
        p.color = 0xFFB3261E.toInt(); c.drawText("PR hal. 42 no. 1 sampai 5", 90f, 720f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 6f; c.drawLine(90f, 742f, 860f, 742f, p); c.drawCircle(1150f, 420f, 150f, p); p.style = Paint.Style.FILL
        val out = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        val o = Canvas(out); o.drawColor(0xFF8C7B66.toInt())
        p.color = 0xFF6E5F4D.toInt(); o.drawRect(0f, 980f, 1600f, 1200f, p)
        val m = Matrix().apply { setPolyToPoly(floatArrayOf(0f, 0f, 1400f, 0f, 1400f, 900f, 0f, 900f), 0, floatArrayOf(210f, 260f, 1390f, 130f, 1450f, 1010f, 260f, 890f), 0, 4) }
        o.drawBitmap(board, m, Paint(Paint.FILTER_BITMAP_FLAG))
        p.shader = RadialGradient(1500f, 1100f, 1500f, 0x66000000, 0x00000000, Shader.TileMode.CLAMP); o.drawRect(0f, 0f, 1600f, 1200f, p); p.shader = null
        return File(app.cacheDir, "papan.jpg").apply { outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        vm.setThemeMode(ThemeMode.LIGHT)
        val board = androidx.lifecycle.ViewModelProvider(act)[BoardViewModel::class.java]
        fun until(what: String, ok: () -> Boolean) { repeat(100) { if (ok()) return; settle(3) }; throw AssertionError("$what: ${labels(act)}") }

        openTab(MainActivity.SCREEN_STUDY); settle(20); tap(act, "Jadwal"); shot("pt-01-jadwal")
        assertEquals(1, tap(act, "Foto papan tulis")); shot("pt-02-sumber"); sheetBack(act)

        vm.boardRequest.value = BoardRequest(0, file = photo())
        until("sudut") { board.stage == BoardViewModel.Stage.CORNERS }
        settle(10); shot("pt-03-sudut")
        assertTrue("tepinya ketemu", board.found)
        val want = listOf(210f / 1600 to 260f / 1200, 1390f / 1600 to 130f / 1200, 1450f / 1600 to 1010f / 1200, 260f / 1600 to 890f / 1200)
        board.quad.points.zip(want).forEach { (got, w) -> assertTrue("sudut $got harusnya $w", kotlin.math.abs(got.x - w.first) < 0.03f && kotlin.math.abs(got.y - w.second) < 0.03f) }
        assertEquals(1, tapTop(act, "Luruskan")); until("hasil") { board.stage == BoardViewModel.Stage.RESULT && !board.busy }
        settle(10); shot("pt-04-jelas")
        BoardMath.Look.entries.forEach { l -> if (board.look != l) { tapTop(act, l.label); until(l.label) { board.look == l && !board.busy }; settle(10); shot("pt-05-${l.name.lowercase()}") } }
        tapTop(act, BoardMath.Look.CLEAR.label); until("jelas lagi") { board.look == BoardMath.Look.CLEAR && !board.busy }
        assertEquals(1, tapTop(act, "Masuk ke catatan")); shot("pt-06-mapel"); assertEquals(1, tapTop(act, "Matematika"))
        assertEquals(1, tapTop(act, "Simpan")); until("tersimpan") { board.stage == null }
        settle(60); shot("pt-07-catatan"); shot("pt-07-catatan")
        val note = runBlocking { db.noteDao().getAll() }.single { it.title.startsWith("Matematika, ") }
        assertTrue(note.content, note.content.startsWith("Papan tulis, "))
        assertEquals(math, runBlocking { repo.book.meta(note.id) }?.subjectId)
        assertEquals("fotonya terpasang di halaman", 1, runBlocking { repo.inkOf(note.id) }.items.count { (it as? com.notara.app.data.InkObject)?.kind == ObjectKind.IMAGE })

        // Papan kedua di hari yang sama masuk ke catatan yang sama; membatalkan tidak menyimpan apa-apa.
        vm.boardRequest.value = BoardRequest(0, file = photo()); until("sudut 2") { board.stage == BoardViewModel.Stage.CORNERS }
        assertEquals(1, tapTop(act, "Pakai seluruh foto")); assertEquals(BoardMath.Quad.FULL, board.quad)
        assertEquals(1, tapTop(act, "Batal")); assertNull(board.stage)
        assertEquals(1, runBlocking { db.attachmentDao().getAll() }.size)
        assertEquals(1, runBlocking { db.noteDao().getAll() }.count { it.title.startsWith("Matematika, ") })
    }
}

/** Ngomong jadi tulisan dengan pengenal suara tiruan. */
class DictationTest : JournalKit() {
    private class Fake : Ears {
        var listener: HearListener? = null
        var starts = 0
        var language = ""
        override fun start(language: String, listener: HearListener) { starts++; this.language = language; this.listener = listener }
        override fun stop() = Unit
        override fun destroy() { listener = null }
    }

    private val ears = Fake()
    private var has = setOf(VoiceRoute.DEVICE)
    private fun ear() = ears.listener ?: error("tidak sedang mendengar: ${labels(act)}")

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        vm.setThemeMode(ThemeMode.LIGHT)
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        Ears.forTests = { r -> if (r in has) ears else null }
        try { run(vm, shot) } finally { Ears.forTests = null }
    }

    private fun run(vm: AppViewModel, shot: (String) -> Unit) {
        // 1. Catatan, pengenal di HP: langsung mendengar tanpa bertanya.
        val id = runBlocking { db.noteDao().insert(Note(title = "Rapat", content = "Hasil rapat.", updatedAt = System.currentTimeMillis())) }
        openTab(MainActivity.SCREEN_NOTES); vm.openNoteRequest.value = id; settle(40)
        val box = box(); box.requestFocus(); box.setSelection(box.text!!.length)
        assertEquals(1, tapFront("Ngomong jadi tulisan")); assertEquals("id-ID", ears.language)
        ear().level(0.8f); ear().partial("ketua kelasnya"); settle(5); shot("ng-01-mendengar"); assertTrue(seen("Diproses di HP ini"))
        assertEquals("yang belum pasti belum ditulis", "Hasil rapat.", shown())
        ear().final("ketua kelasnya Rani tanda koma wakilnya Bagus tanda titik"); settle(10)
        assertEquals("Hasil rapat. Ketua kelasnya Rani, wakilnya Bagus.", shown())
        ear().final("baris baru iuran sepuluh ribu"); settle(10)
        assertEquals("Hasil rapat. Ketua kelasnya Rani, wakilnya Bagus.\nIuran sepuluh ribu", shown()); shot("ng-02-tertulis")
        // Hening tiga kali: berhenti sendiri dan bilang kenapa. Yang sudah tertulis utuh.
        repeat(3) { ear().problem(HearProblem.SILENCE); settle(5) }
        assertNull(ears.listener); assertTrue(seen("Berhenti karena tidak ada suara")); shot("ng-03-berhenti")
        assertEquals(1, tapFront("Lanjut mendengar")); assertNotNull(ears.listener)
        assertEquals(1, tapFront("Selesai")); assertNull("mikrofon dilepas", ears.listener); settle(40)
        back(act); settle(20)
        assertEquals("Hasil rapat. Ketua kelasnya Rani, wakilnya Bagus.\nIuran sepuluh ribu", runBlocking { db.noteDao().getById(id)!!.content }.trimEnd())

        // 2. Curhatan, HP yang hanya punya pengenal lewat internet: ditanya dulu, tiap kali, dan tidak bisa "selalu".
        has = setOf(VoiceRoute.ONLINE); val before = ears.starts
        openJournal(); write()
        assertEquals(1, tapFront("Ngomong jadi tulisan")); settle(10); shot("ng-04-izin-internet")
        assertEquals("belum boleh mendengar", before, ears.starts); assertTrue(seen("Suaramu dikirim lewat internet")); assertFalse(seen("Selalu boleh"))
        assertEquals(1, tapTop(act, "Setuju, kali ini saja")); settle(10); assertEquals(before + 1, ears.starts)
        ear().final("hari ini aku capek"); settle(10); assertEquals("Hari ini aku capek", shown()); shot("ng-05-curhatan")
        ear().problem(HearProblem.NETWORK); settle(10); assertTrue(seen("butuh internet")); assertNull(ears.listener)
        tapFront("Selesai"); settle(10)
        assertEquals(1, tapFront("Ngomong jadi tulisan")); settle(10); assertEquals("ditanya lagi", before + 1, ears.starts); assertTrue(seen("Suaramu dikirim lewat internet"))
        sheetBack(act); settle(10); assertEquals(before + 1, ears.starts); back(act)

        // 3. Catatan lewat internet: "selalu boleh" diingat, dan curhatan tetap ditanya.
        openTab(MainActivity.SCREEN_NOTES); vm.openNoteRequest.value = id; settle(40)
        assertEquals(1, tapFront("Ngomong jadi tulisan")); settle(10); shot("ng-06-izin-catatan"); assertEquals(1, tapTop(act, "Selalu boleh untuk catatan")); settle(10)
        assertEquals(before + 2, ears.starts); assertTrue(DictationPrefs.onlineNotes(app)); assertTrue(seen("Lewat internet"))
        // Bahasa yang belum terpasang.
        ear().problem(HearProblem.LANGUAGE); settle(10); shot("ng-07-bahasa"); assertTrue(seen("Bahasa Indonesia belum terpasang")); assertEquals(1, tapTop(act, "Bicara bahasa Inggris")); settle(10); assertEquals("en-US", ears.language)
        // Notara ditinggal: mikrofon dilepas.
        controller.pause().stop(); settle(5); assertNull("mikrofon dilepas saat ditinggal", ears.listener); controller.start().resume(); settle(10)
        tapFront("Selesai"); back(act); settle(20)

        // 4. HP tanpa pengenal suara: dijelaskan, dan masih bisa merekam.
        has = emptySet()
        openTab(MainActivity.SCREEN_NOTES); vm.openNoteRequest.value = id; settle(40)
        assertEquals(1, tapFront("Ngomong jadi tulisan")); settle(10); shot("ng-08-tanpa-pengenal"); assertTrue(seen("HP ini belum punya pengenal suara")); assertTrue(seen("Rekam suara saja"))
        sheetBack(act)
    }
}
