package com.notara.app.screens

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.geometry.Rect
import android.view.ViewGroup
import android.view.View
import android.view.MotionEvent
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.room.Room
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import com.github.takahirom.roborazzi.captureRoboImage
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.Budget
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.FinanceTx
import com.notara.app.data.Habit
import com.notara.app.data.HabitCheck
import com.notara.app.data.JournalPage
import com.notara.app.data.Note
import com.notara.app.data.Preferences
import com.notara.app.data.RecurringTx
import com.notara.app.data.Reminder
import com.notara.app.data.SavingsGoal
import com.notara.app.data.ThemeMode
import com.notara.app.data.TxType
import com.notara.app.finance.FinanceNotifications
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * v2.3: gambar layar Notara tanpa HP (Robolectric, grafis asli). Hanya untuk melihat
 * tampilan di CI; hasilnya di folder app/build/screens. Data contoh di database memori.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
open class ScreenshotTest {

    protected val app get() = RuntimeEnvironment.getApplication()

    /** Layar yang digambar (kelas turunan bisa memilih sendiri). */
    protected open val shots: List<Pair<String, Int>> = listOf(
        "01-hari-ini" to MainActivity.SCREEN_TODAY,
        "02-catatan" to MainActivity.SCREEN_NOTES,
        "03-pengingat" to MainActivity.SCREEN_REMINDERS,
        "04-kalender" to MainActivity.SCREEN_CALENDAR,
        "05-keuangan" to MainActivity.SCREEN_FINANCE,
        "06-diri" to MainActivity.SCREEN_SELF,
        "07-pengaturan" to MainActivity.SCREEN_SETTINGS
    )
    protected open val prefix = ""
    protected open val lightToo = true
    /** v3.3: gaya yang digambar. [gaya:daun] di pesan commit menggambar gaya 3.2, untuk memastikan ia tidak berubah. */
    protected open val look = if (System.getenv("NOTARA_GAYA") == "daun") com.notara.app.data.Look.BOTANI else com.notara.app.data.Look.AURORA
    /** v3.0: perkenalan dilewati kecuali tes yang memang mengujinya. */
    protected open val setupState: com.notara.app.data.Setup? = com.notara.app.data.Setup.DONE

    /** v2.9: isi database contoh; kelas turunan bisa mengosongkan atau membanjirinya. */
    protected open suspend fun seedAll(db: AppDatabase) = seed(db)

    protected lateinit var controller: org.robolectric.android.controller.ActivityController<MainActivity>

    /**
     * v3.0: menu tarik-turun bawaan Compose memeriksa letaknya di tiap bingkai tanpa henti. Di HP itu wajar, tetapi
     * Robolectric menunggu semua bingkai habis, jadi tesnya macet. Gerak tanpa ujung dihentikan khusus di tes.
     */
    private object NoEndless : androidx.compose.ui.platform.InfiniteAnimationPolicy {
        override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = throw kotlinx.coroutines.CancellationException("tidak ada gerak tanpa ujung di tes")
    }

    @OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
    @Before
    open fun setUp() {
        androidx.compose.ui.platform.WindowRecomposerPolicy.setFactory { root -> root.createLifecycleAwareWindowRecomposer(NoEndless) }
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        AppDatabase.useForTests(db)
        runBlocking { seedAll(db) }
        Preferences(app).glassBlur = false
        Preferences(app).look = look
        com.notara.app.ui.Motion.infinite = false
    }

    /**
     * Satu Activity untuk semua gambar: Compose di Robolectric hanya hidup penuh di tes
     * pertama dalam satu JVM, jadi layar diganti lewat intent "buka tab" seperti notifikasi.
     */
    @Test
    open fun screens() {
        Preferences(app).themeMode = ThemeMode.DARK
        Preferences(app).setup = setupState
        controller = Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java)).setup()
        val activity = controller.get()
        val appVm = androidx.lifecycle.ViewModelProvider(activity)[com.notara.app.ui.AppViewModel::class.java]
        settle(60)
        fun shot(name: String, tab: Int) {
            controller.newIntent(Intent(app, MainActivity::class.java).putExtra(FinanceNotifications.EXTRA_OPEN_TAB, tab))
            settle()
            photo(name)
        }
        // Gaya Cahaya selalu gelap.
        for (dark in if (lightToo && look == com.notara.app.data.Look.BOTANI) listOf(true, false) else listOf(true)) {
            appVm.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
            val p = prefix + if (dark) "" else "terang-"
            shots.forEach { (name, tab) -> shot(p + name, tab) }
        }
        openTab = { tab ->
            controller.newIntent(Intent(app, MainActivity::class.java).putExtra(FinanceNotifications.EXTRA_OPEN_TAB, tab))
            settle()
        }
        extra(activity, appVm) { name ->
            settle()
            photo(name)
        }
        runCatching { controller.pause().stop().destroy() }
    }

    /** v2.6: gambar tambahan setelah semua layar (kelas turunan). */
    protected open fun extra(activity: MainActivity, vm: com.notara.app.ui.AppViewModel, shot: (String) -> Unit) = Unit

    /** v2.7: buka layar lain dari [extra]. */
    protected lateinit var openTab: (Int) -> Unit

    /** v2.7: geser isi layar ke atas [times] kali. */
    protected fun scrollUp(activity: MainActivity, times: Int, distance: Float = 0.5f) {
        val view = activity.window.decorView
        repeat(times) {
            val t = android.os.SystemClock.uptimeMillis()
            fun touch(action: Int, y: Float, dt: Long) {
                val e = android.view.MotionEvent.obtain(t, t + dt, action, view.width / 2f, y, 0)
                view.dispatchTouchEvent(e)
                e.recycle()
            }
            touch(android.view.MotionEvent.ACTION_DOWN, view.height * 0.7f, 0)
            for (k in 1..10) touch(android.view.MotionEvent.ACTION_MOVE, view.height * (0.7f - distance / 10 * k), k * 16L)
            touch(android.view.MotionEvent.ACTION_UP, view.height * (0.7f - distance), 176)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))
        }
    }

    /** v2.9: kembali satu langkah seperti tombol Kembali HP. */
    protected fun back(activity: MainActivity) {
        activity.onBackPressedDispatcher.onBackPressed()
        settle()
    }

    /** v3.0: tombol kembali untuk lembar paling atas, seperti di HP. Bilah di bawahnya tidak ikut tersentuh. */
    protected fun sheetBack(activity: MainActivity) {
        check(windows().size > 1) { "tidak ada lembar yang terbuka: ${labels(activity)}" }
        val before = windows().size
        val top = windows().last()
        for (a in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) top.dispatchKeyEvent(android.view.KeyEvent(a, android.view.KeyEvent.KEYCODE_BACK))
        settle()
        check(windows().size < before) { "lembar tidak tertutup: ${labels(activity)}" }
    }

    /** v2.9: jumlah komponen yang bisa diketuk dengan teks/deskripsi [label], tanpa mengetuknya. */
    protected fun count(activity: MainActivity, label: String): Int = nodes(activity, label)
        .count { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick) != null }

    /** v2.7: ketuk semua komponen yang teks/deskripsinya sama dengan [label] (diawali, bila [label] berakhir spasi); hasilnya jumlah yang diketuk. */
    protected fun tap(activity: MainActivity, label: String): Int {
        val tapped = tapQuick(activity, label)
        settle()
        println("KETUK '$label': $tapped")
        return tapped
    }

    /** v2.9: semua teks/deskripsi yang tampil, untuk pesan kegagalan. */
    protected fun labels(activity: MainActivity): List<String> = nodes(activity, " ").flatMap { n ->
        val props = androidx.compose.ui.semantics.SemanticsProperties
        n.config.getOrNull(props.Text).orEmpty().map { it.text } + n.config.getOrNull(props.ContentDescription).orEmpty()
    }.takeLast(70)

    /** v2.9: semua jendela yang tampil: layar, lembar, dialog, menu. */
    @Suppress("UNCHECKED_CAST")
    private fun allWindows(): List<android.view.View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        return (global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>).toList()
    }

    private fun windows(): List<android.view.View> {
        val all = allWindows()
        val main = controller.get().window.decorView
        return listOf(main) + all.filter { it !== main && it.isAttachedToWindow && it.isShown && it.width > 0 }
    }

    /** v3.3: jam bingkainya dipegang tes, jadi layarnya digambar langsung. Cara biasa menunggu bingkai yang tidak akan datang. */
    protected open val still = false

    /** v2.9: gambar layar beserta lembar atau dialog di atasnya. */
    protected fun photo(name: String) {
        val path = "build/screens/$name.png"
        runCatching {
            val all = windows()
            // Selama menu tarik-turun terbuka, Espresso hanya mau melihat jendela menunya. Layarnya lalu digambar langsung.
            runCatching { check(!still) { "digambar langsung" }; all.first().captureRoboImage(path) }.onFailure {
                val v = all.first()
                val plain = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(plain))
                java.io.File(path).apply { parentFile?.mkdirs() }.outputStream().use { o -> plain.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o) }
            }
            if (all.size > 1) {
                val base = android.graphics.BitmapFactory.decodeFile(path).copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                val canvas = android.graphics.Canvas(base)
                all.drop(1).forEach { w ->
                    val at = IntArray(2).also { w.getLocationOnScreen(it) }
                    canvas.save()
                    canvas.translate(at[0].toFloat(), at[1].toFloat())
                    // Bayangan di belakang lembar digambar sistem di HP; di sini lembar digambar langsung.
                    w.draw(canvas)
                    canvas.restore()
                }
                java.io.File(path).outputStream().use { base.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            }
        }.onFailure { println("GAGAL gambar $name: $it") }
    }

    /** v2.9: tutup lembar yang terbuka lewat tombolnya sendiri. */
    protected fun closeSheet(activity: MainActivity) {
        val label = listOf("Batal", "Tutup", "Selesai").firstOrNull { count(activity, it) > 0 }
        if (label != null) { tap(activity, label); return }
        val top = windows().last()
        for (a in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP)) top.dispatchKeyEvent(android.view.KeyEvent(a, android.view.KeyEvent.KEYCODE_BACK))
        settle()
        check(windows().size == 1) { "lembar tidak tertutup: ${labels(activity)}" }
    }

    /** v2.9: tekan lama komponen berlabel [label]; hasilnya jumlah yang ditekan. */
    protected fun hold(activity: MainActivity, label: String): Int {
        val n = nodes(activity, label).count { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnLongClick)?.action?.invoke() == true }
        settle()
        return n
    }

    /** v2.9: [tap] tanpa menunggu layar tenang. */
    protected fun tapQuick(activity: MainActivity, label: String): Int {
        var tapped = 0
        nodes(activity, label).forEach { n -> if (n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke() == true) tapped++ }
        return tapped
    }

    /** v3.0: ketuk hanya di jendela paling atas (lembar, dialog, atau halaman penuh), bukan yang di belakangnya. */
    protected fun tapTop(activity: MainActivity, label: String): Int {
        val top = composeRoots().lastOrNull() ?: return 0
        val props = androidx.compose.ui.semantics.SemanticsProperties
        val n = top.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).filter { n ->
            (n.config.getOrNull(props.Text).orEmpty().map { it.text } + n.config.getOrNull(props.ContentDescription).orEmpty()).any { it == label }
        }.count { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke() == true }
        settle()
        return n
    }

    /** v3.0: isi kolom teks ke-[index] (dari atas) di jendela teratas. */
    protected fun type(index: Int, text: String) {
        val top = composeRoots().last()
        val fields = top.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).filter { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.SetText) != null }.sortedBy { it.boundsInWindow.top }
        fields[index].config[androidx.compose.ui.semantics.SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString(text))
        settle(8)
    }

    private fun composeRoots(): Set<androidx.compose.ui.node.RootForTest> {
        val roots = LinkedHashSet<androidx.compose.ui.node.RootForTest>()
        fun walk(v: android.view.View) {
            if (v is androidx.compose.ui.node.RootForTest) roots += v
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        windows().forEach(::walk)
        return roots
    }

    protected fun nodes(activity: MainActivity, label: String): List<androidx.compose.ui.semantics.SemanticsNode> {
        val roots = composeRoots()
        val props = androidx.compose.ui.semantics.SemanticsProperties
        return roots.flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }.filter { n ->
            val texts = n.config.getOrNull(props.Text).orEmpty().map { it.text } + n.config.getOrNull(props.ContentDescription).orEmpty()
            texts.any { it == label || label == " " || (label.endsWith(" ") && it.startsWith(label)) }
        }
    }

    @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
    protected fun settle(rounds: Int = 30) {
        repeat(rounds) { i ->
            Thread.sleep(40)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            // Di HP tiap bingkai digambar, dan Compose mengukur ulang daftar saat itu. Di sini tidak ada
            // yang menggambar, jadi pengukurannya diminta sendiri supaya isi baru ikut disusun.
            if (runCatching { controller.get() }.getOrNull() != null) composeRoots().forEach { it.measureAndLayoutForTest() }
        }
    }

    /** Stiker contoh buatan sendiri: bintang laut tersenyum. */
    protected fun demoSticker(): androidx.compose.ui.graphics.ImageBitmap {
        val bmp = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val star = android.graphics.Path()
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) 112f else 58f
            val a = Math.PI * i / 5 - Math.PI / 2
            val x = 128 + r * Math.cos(a).toFloat()
            val y = 134 + r * Math.sin(a).toFloat()
            if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        p.pathEffect = android.graphics.CornerPathEffect(34f)
        p.style = android.graphics.Paint.Style.FILL_AND_STROKE
        p.strokeWidth = 20f; p.color = android.graphics.Color.WHITE; canvas.drawPath(star, p)
        p.style = android.graphics.Paint.Style.FILL; p.color = 0xFFFF9F5A.toInt(); canvas.drawPath(star, p)
        p.pathEffect = null; p.color = 0xFF4A2C1A.toInt()
        canvas.drawCircle(106f, 126f, 8f, p); canvas.drawCircle(150f, 126f, 8f, p)
        p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 6f
        canvas.drawArc(110f, 128f, 146f, 158f, 20f, 140f, false, p)
        return bmp.asImageBitmap()
    }

    protected suspend fun seed(db: AppDatabase) {
        val now = System.currentTimeMillis()
        val day = CalendarMath.startOfDay(now)
        val hour = 60 * 60_000L
        val notes = db.noteDao()
        notes.insert(Note(title = "Ide tugas akhir", content = "Aplikasi pencatat keuangan pelajar.\n- riset pengguna\n- bikin desain", folder = "Sekolah", tags = "ide,tugas", pinned = true, updatedAt = now - hour))
        notes.insert(Note(title = "Belanja bulanan", content = "- [x] Beras 5 kg\n- [ ] Minyak goreng\n- [ ] Sabun", folder = "Rumah", updatedAt = now - 3 * hour))
        notes.insert(Note(title = "Rangkuman Biologi bab 3", content = "Sel adalah unit terkecil kehidupan. Organel penting: nukleus, mitokondria, ribosom.", folder = "Sekolah", tags = "biologi", updatedAt = now - 26 * hour))
        notes.insert(Note(title = "Kutipan", content = "Disiplin adalah jembatan antara tujuan dan pencapaian.", updatedAt = now - 50 * hour))

        // v2.8: catatan dengan tulisan jadi, coretan, stiker, dan satu di Tempat sampah.
        val sticker = "00112233445566778899aabbccddeeff"
        com.notara.app.media.StickerStore.prime(sticker, demoSticker())
        db.stickerDao().put(com.notara.app.data.Sticker(sticker, "image/webp", 256, 256, 1000, animated = false, starred = true))
        val rich = notes.insert(
            Note(
                title = "Persiapan ujian", folder = "Sekolah", updatedAt = now - 5 * 60_000L,
                content = "# Fisika\nRumus gaya **F = m × a**, jangan ketuker sama *energi*.\n- hukum Newton 1 sampai 3\n- satuan ~~joule~~ newton\n\n" +
                    "## Yang belum\n- [x] Rangkum bab 4\n- [ ] Latihan soal `hal 88`\n- [ ] Tanya Pak Budi soal gaya gesek yang ada di bidang miring\n> Pelan-pelan asal paham"
            )
        )
        fun dots(vararg p: Pair<Float, Float>) = p.toList()
        fun wave(x0: Float, x1: Float, y: Float, a: Float) = (0..40).map { x0 + (x1 - x0) * it / 40 to y + a * kotlin.math.sin(it * 0.5f) }
        fun loop(cx: Float, cy: Float, rx: Float, ry: Float) = (0..44).map { cx + rx * kotlin.math.cos(it * 0.15f - 1.6f) to cy + ry * kotlin.math.sin(it * 0.15f - 1.6f) }
        db.inkDao().put(
            com.notara.app.data.NoteInk.of(
                rich,
                com.notara.app.data.InkDoc(
                    listOf(
                        com.notara.app.data.InkDoc.stroke(com.notara.app.data.InkTool.HIGHLIGHT, 3, 20f, 393, wave(118f, 196f, 12f, 0.4f), 1, 0f),
                        com.notara.app.data.InkDoc.stroke(com.notara.app.data.InkTool.MARKER, 1, 4f, 393, loop(92f, 12f, 62f, 17f), 2, 0f),
                        com.notara.app.data.InkDoc.stroke(com.notara.app.data.InkTool.PEN, 5, 2.4f, 393, wave(22f, 170f, 30f, 3f), 5, 0f),
                        com.notara.app.data.InkDoc.stroke(com.notara.app.data.InkTool.MARKER, 4, 7f, 393, dots(60f to 70f, 80f to 92f, 128f to 46f), 9, 0f),
                        com.notara.app.data.InkSticker(sticker, 300f, 100f, 110f, 8f, 9, 393)
                    )
                )
            )
        )
        notes.insert(Note(title = "Draf lama", content = "Coba-coba", updatedAt = now - 90 * hour, deletedAt = now - 4 * 24 * hour))
        notes.insert(Note(title = "Daftar kado", content = "- [ ] buku", updatedAt = now - 90 * hour, deletedAt = now - 28 * 24 * hour))

        val reminders = db.reminderDao()
        reminders.insert(Reminder(title = "Bayar listrik", triggerAt = day + 19 * hour))
        reminders.insert(Reminder(title = "Kerjakan PR Matematika", description = "Hal. 42 no. 1-10", triggerAt = day + 16 * hour))
        reminders.insert(Reminder(title = "Telepon ibu", triggerAt = day + 30 * hour))
        reminders.insert(Reminder(title = "Minum vitamin", triggerAt = day + 7 * hour, repeat = "DAILY"))

        val events = db.eventDao()
        events.insert(Event(title = "Rapat OSIS", location = "Ruang 12", startAt = day + 14 * hour, endAt = day + 15 * hour, colorIndex = 4))
        events.insert(Event(title = "Futsal", startAt = day + 2 * 24 * hour + 16 * hour, endAt = day + 2 * 24 * hour + 18 * hour, colorIndex = 3))
        events.insert(Event(title = "Ulang tahun Rina", startAt = day + 5 * 24 * hour, allDay = true, colorIndex = 0))

        val fin = db.financeDao()
        fin.insert(FinanceTx(type = TxType.INCOME.name, amount = 2_500_000, category = "Gaji", wallet = "Bank", note = "Gaji paruh waktu", occurredAt = day - 3 * 24 * hour))
        fin.insert(FinanceTx(amount = 25_000, category = "Makan & minum", wallet = "GoPay", note = "Nasi goreng", occurredAt = day + 12 * hour))
        fin.insert(FinanceTx(amount = 150_000, category = "Pulsa & data", wallet = "DANA", note = "Paket data", occurredAt = day - 24 * hour))
        fin.insert(FinanceTx(amount = 85_000, category = "Transportasi", wallet = "Tunai", note = "Bensin", occurredAt = day - 2 * 24 * hour))
        fin.insert(FinanceTx(type = TxType.TRANSFER.name, amount = 200_000, category = "Top up", wallet = "Bank", toWallet = "GoPay", occurredAt = day - 2 * 24 * hour))
        fin.insert(FinanceTx(amount = 42_000, category = "Belanja", wallet = "GoPay", note = "Indomaret", occurredAt = day - 4 * 24 * hour, source = FinanceTx.SOURCE_AUTO, pending = true))
        db.budgetDao().upsert(Budget(category = "Makan & minum", monthlyLimit = 800_000))
        db.recurringDao().insert(RecurringTx(name = "Internet rumah", amount = 300_000, category = "Tagihan", wallet = "Bank", anchorAt = day + 4 * 24 * hour, nextDueAt = day + 4 * 24 * hour))
        db.savingsDao().insertGoal(SavingsGoal(name = "Laptop baru", targetAmount = 8_000_000))

        val habits = db.habitDao()
        val water = habits.insertHabit(Habit(name = "Minum air 8 gelas", iconIndex = 0))
        habits.insertHabit(Habit(name = "Baca buku 15 menit", iconIndex = 3))
        listOf("Olahraga 20 menit", "Hafalan 1 halaman", "Tidur sebelum jam 11", "Rapikan kamar").forEachIndexed { i, n ->
            habits.insertHabit(Habit(name = n, iconIndex = i + 4))
        }
        habits.insertCheck(HabitCheck(habitId = water, dayKey = CalendarMath.dayKey(now)))
        habits.insertCheck(HabitCheck(habitId = water, dayKey = CalendarMath.dayKey(now - 24 * hour)))
        db.diaryDao().addPage(JournalPage(dayKey = CalendarMath.dayKey(now - 24 * hour), at = now - 24 * hour, offsetMin = 420, mood = 4, text = "Hari yang produktif.", createdAt = now - 24 * hour, updatedAt = now - 24 * hour))
        // v2.4: hari bersih (untuk tanaman) dan pengingat mode alarm.
        val clean = db.cleanDao()
        clean.insertEvent(com.notara.app.data.CleanEvent(at = now - 40 * 24 * hour, kind = com.notara.app.data.CleanEvent.START))
        clean.insertEvent(com.notara.app.data.CleanEvent(at = now - 18 * 24 * hour, kind = com.notara.app.data.CleanEvent.RESET))
        clean.insertEvent(com.notara.app.data.CleanEvent(at = now - 2 * 24 * hour, kind = com.notara.app.data.CleanEvent.URGE, note = "napas"))
        clean.insertEvent(com.notara.app.data.CleanEvent(at = now - hour, kind = com.notara.app.data.CleanEvent.URGE, note = "pushup"))
        reminders.insert(Reminder(title = "Bangun subuh", triggerAt = day + 28 * hour, repeat = "DAILY", alarm = true))
    }

    /** Letak komponen berlabel [label] di layar (px). */
    protected fun bounds(activity: MainActivity, label: String): Rect {
        fun roots(v: View): List<androidx.compose.ui.node.RootForTest> =
            (if (v is androidx.compose.ui.node.RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
        return roots(activity.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }
            .first { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(label) } }.boundsInWindow
    }

    /** Satu atau dua jari bergerak dari [from] ke [to]. */
    protected fun drag(activity: MainActivity, vararg fingers: Pair<Pair<Float, Float>, Pair<Float, Float>>, steps: Int = 12) {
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
}
