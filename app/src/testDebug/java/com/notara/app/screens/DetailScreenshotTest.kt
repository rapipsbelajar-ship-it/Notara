package com.notara.app.screens

import androidx.lifecycle.ViewModelProvider
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.CalendarMath
import com.notara.app.data.ClassSlot
import com.notara.app.data.Debt
import com.notara.app.data.DebtDirection
import com.notara.app.data.DebtPayment
import com.notara.app.data.FinanceTx
import com.notara.app.data.FocusSession
import com.notara.app.data.SavingsDeposit
import com.notara.app.data.SavingsGoal
import com.notara.app.data.SchoolTask
import com.notara.app.data.StudyMath
import com.notara.app.data.Subject
import com.notara.app.data.ThemeMode
import com.notara.app.ui.AppViewModel
import com.notara.app.ui.StudyViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** v2.9: halaman lapis kedua dan lembar isian yang tidak terlihat dari menu bawah. */
class DetailScreenshotTest : ScreenshotTest() {
    override val shots = listOf("01-hari-ini" to MainActivity.SCREEN_TODAY)
    override val prefix = "rinci-"
    override val lightToo = false

    override suspend fun seedAll(db: AppDatabase) {
        seed(db)
        val now = System.currentTimeMillis()
        val day = CalendarMath.startOfDay(now)
        val hour = 60 * 60_000L
        val goal = db.savingsDao().insertGoal(SavingsGoal(name = "Liburan ke Malang", targetAmount = 3_000_000, iconIndex = 6, deadline = day + 90 * 24 * hour))
        listOf(500_000L, 350_000L, 400_000L).forEachIndexed { i, v -> db.savingsDao().insertDeposit(SavingsDeposit(goalId = goal, amount = v, occurredAt = day - (i + 1) * 9 * 24 * hour)) }
        val debt = db.debtDao().insertDebt(Debt(person = "Raka", amount = 300_000, note = "Patungan kado", startedAt = day - 20 * 24 * hour, dueAt = day + 6 * 24 * hour))
        db.debtDao().insertPayment(DebtPayment(debtId = debt, amount = 100_000, paidAt = day - 5 * 24 * hour))
        db.debtDao().insertDebt(Debt(direction = DebtDirection.LEND.name, person = "Dinda", amount = 75_000, startedAt = day - 4 * 24 * hour))
        val fin = db.financeDao()
        for (m in 1..5) {
            val at = day - m * 30 * 24 * hour
            fin.insert(FinanceTx(type = "INCOME", amount = 2_300_000L + m * 40_000, category = "Gaji", wallet = "Bank", occurredAt = at))
            fin.insert(FinanceTx(amount = 900_000L + m * 130_000, category = "Belanja", wallet = "Bank", occurredAt = at + 2 * hour))
            fin.insert(FinanceTx(amount = 420_000, category = "Makan & minum", wallet = "Tunai", occurredAt = at + 3 * hour))
        }
        val study = db.studyDao()
        val mtk = study.insertSubject(Subject(name = "Matematika", colorIndex = 4, teacher = "Bu Sari"))
        val bio = study.insertSubject(Subject(name = "Biologi", colorIndex = 3, teacher = "Pak Budi"))
        for (d in 1..7) {
            study.insertSlot(ClassSlot(subjectId = mtk, dayOfWeek = d, startMinute = 7 * 60, endMinute = 8 * 60 + 30, room = "X-2"))
            study.insertSlot(ClassSlot(subjectId = bio, dayOfWeek = d, startMinute = 9 * 60, endMinute = 10 * 60 + 30, room = "Lab"))
        }
        study.insertTask(SchoolTask(subjectId = mtk, title = "PR hal. 45 nomor 1 sampai 10", dueAt = day + 31 * hour, remindBefore = 60))
        study.insertTask(SchoolTask(subjectId = bio, title = "Laporan praktikum sel", dueAt = day + 4 * 24 * hour))
        study.insertTask(SchoolTask(title = "Kumpulkan formulir", dueAt = day - 6 * hour))
        study.insertTask(SchoolTask(subjectId = bio, title = "Baca bab 3", done = true, doneAt = now))
        db.focusDao().insert(FocusSession(subjectId = mtk, startedAt = day + 1000, plannedMinutes = 25, endedAt = day + 25 * 60_000, actualMinutes = 25, completed = true))
        db.focusDao().insert(FocusSession(subjectId = bio, startedAt = day - 20 * hour, plannedMinutes = 45, endedAt = day - 19 * hour, actualMinutes = 30, completed = false))
        com.notara.app.features.Extras.setStudy(app, true)
    }

    override fun extra(activity: MainActivity, vm: AppViewModel, shot: (String) -> Unit) {
        fun must(label: String) = assertTrue("tidak ada \"$label\"; yang tampil: ${labels(activity)}", tap(activity, label) >= 1)
        /** Buka sesuatu, foto terang dan gelap, lalu kembali. */
        fun both(name: String) {
            vm.setThemeMode(ThemeMode.LIGHT); shot("terang-$name")
            vm.setThemeMode(ThemeMode.DARK); shot(name)
        }
        // Tekan lama tombol + = menu cepat.
        openTab(MainActivity.SCREEN_NOTES)
        assertEquals(1, hold(activity, "Catatan baru"))
        both("30-menu-cepat")
        back(activity)

        openTab(MainActivity.SCREEN_FINANCE)
        must("Transaksi baru"); both("31-transaksi-baru"); closeSheet(activity)
        must("Rencana"); both("32-rencana")
        scrollUp(activity, 2); shot("33-rencana-bawah")
        scrollUp(activity, 4, -0.5f)
        must("Analisis"); both("34-analisis")
        scrollUp(activity, 2); shot("35-analisis-bawah")

        openTab(MainActivity.SCREEN_REMINDERS)
        must("Pengingat baru"); both("36-pengingat-baru"); closeSheet(activity)
        openTab(MainActivity.SCREEN_CALENDAR)
        must("Acara baru"); both("37-acara-baru"); closeSheet(activity)
        must("Minggu"); shot("38-minggu")

        openTab(MainActivity.SCREEN_STUDY)
        val study = ViewModelProvider(activity)[StudyViewModel::class.java]
        study.section.value = 0; both("40-fokus")
        study.section.value = 1; both("41-jadwal")
        study.section.value = 2; both("42-tugas")
        study.section.value = 0
        study.startFocus(25, null, emptySet(), false)
        settle(); both("43-fokus-jalan")
        study.stopFocus(); settle(); back(activity)

        openTab(MainActivity.SCREEN_SELF)
        val self = ViewModelProvider(activity)[com.notara.app.ui.SelfViewModel::class.java]
        self.section.value = 1; both("44-kebiasaan")
        self.section.value = 2; vm.setThemeMode(ThemeMode.LIGHT); shot("terang-45-jaga-diri"); vm.setThemeMode(ThemeMode.DARK)
        self.section.value = 0

        openTab(MainActivity.SCREEN_TODAY)
        must("Cari di semua data"); settle(); shot("46-cari"); back(activity)
        openTab(MainActivity.SCREEN_TODAY)
        scrollUp(activity, 6); must("Atur halaman ini"); both("47-atur-hari-ini"); closeSheet(activity)

        // Widget, ikon, dan tanda layar pembuka, terang di atas dan gelap di bawah.
        val root = android.widget.LinearLayout(activity).apply { orientation = android.widget.LinearLayout.VERTICAL; setBackgroundColor(0xFF7F8A93.toInt()) }
        val d = activity.resources.displayMetrics.density
        for (night in listOf(false, true)) {
            val conf = android.content.res.Configuration(app.resources.configuration).apply {
                uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (night) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO
            }
            val ctx = android.view.ContextThemeWrapper(app.createConfigurationContext(conf), android.R.style.Theme_DeviceDefault)
            fun add(row: android.widget.LinearLayout, layout: Int, w: Int, h: Int) = row.addView(
                android.view.LayoutInflater.from(ctx).inflate(layout, row, false),
                android.widget.LinearLayout.LayoutParams((w * d).toInt(), (h * d).toInt()).apply { setMargins((8 * d).toInt(), (8 * d).toInt(), 0, 0) }
            )
            fun row() = android.widget.LinearLayout(activity).also { root.addView(it) }
            row().let { r -> add(r, com.notara.app.R.layout.widget_small, 80, 80); add(r, com.notara.app.R.layout.widget_large, 250, 110) }
            row().let { r -> add(r, com.notara.app.R.layout.widget_finance, 230, 210); listOf(com.notara.app.R.mipmap.ic_launcher, com.notara.app.R.drawable.splash_mark).forEach { icon ->
                r.addView(android.widget.ImageView(ctx).apply { setImageDrawable(ctx.getDrawable(icon)); if (icon == com.notara.app.R.drawable.splash_mark) setBackgroundColor(ctx.getColor(com.notara.app.R.color.notara_window_background)) },
                    android.widget.LinearLayout.LayoutParams((62 * d).toInt(), (62 * d).toInt()).apply { setMargins((8 * d).toInt(), (8 * d).toInt(), 0, 0) })
            } }
            row().let { r -> add(r, com.notara.app.R.layout.widget_quick_add, 340, 62) }
            if (night) {
                row().let { r -> add(r, com.notara.app.R.layout.widget_small_cahaya, 80, 80); add(r, com.notara.app.R.layout.widget_large_cahaya, 250, 80) }
                row().let { r -> add(r, com.notara.app.R.layout.widget_finance_cahaya, 230, 210) }
                row().let { r -> add(r, com.notara.app.R.layout.widget_quick_add_cahaya, 340, 62) }
            }
        }
        activity.setContentView(root)
        shot("48-widget-dan-ikon")
    }
}
