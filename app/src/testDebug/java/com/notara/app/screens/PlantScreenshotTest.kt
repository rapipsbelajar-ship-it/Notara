package com.notara.app.screens

import android.content.Intent
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import com.github.takahirom.roborazzi.captureRoboImage
import com.notara.app.ui.kit.Nt
import com.notara.app.MainActivity
import com.notara.app.data.AppDatabase
import com.notara.app.data.PlantMath
import com.notara.app.data.Preferences
import com.notara.app.guard.GuardActivity
import com.notara.app.reminder.AlarmActivity
import com.notara.app.ui.PlantCanvas
import com.notara.app.ui.drawPlantLayer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** v2.4: gambar semua jenis & tahap tanaman, layar alarm, dan layar blokir dengan alasan. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class PlantScreenshotTest {

    private fun settle(rounds: Int = 30) {
        repeat(rounds) {
            Thread.sleep(40)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        }
    }

    @Test
    fun plantsAlarmAndBlocked() {
        val app = RuntimeEnvironment.getApplication()
        AppDatabase.useForTests(Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build())
        Preferences(app).glassBlur = false
        if (System.getenv("NOTARA_GAYA") == "daun") Preferences(app).look = com.notara.app.data.Look.BOTANI
        com.notara.app.ui.Motion.infinite = false
        val main = Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java)).setup()
        settle(40)
        main.get().setContent { com.notara.app.ui.NotaraTheme(com.notara.app.data.ThemeMode.LIGHT) {
            Column(Modifier.fillMaxSize().background(Nt.colors.groupedBackground).padding(4.dp)) {
                PlantMath.SpeciesNames.forEachIndexed { sp, name ->
                    Text(name, fontSize = Nt.size.tiny)
                    Row {
                        listOf(1 to 0.08f, 3 to 0.2f, 4 to 0.35f, 5 to 0.6f, 6 to 0.95f).forEach { (stage, growth) ->
                            PlantCanvas(sp, growth, stage, 0, Modifier.size(62.dp), animated = false)
                        }
                        PlantCanvas(sp, 0.5f, 4, 3, Modifier.size(62.dp), animated = false)
                    }
                }
            }
        } }
        settle()
        runCatching { main.get().window.decorView.captureRoboImage("build/screens/20-tanaman.png") }.onFailure { println("GAGAL tanaman: $it") }

        // v2.5: tanaman dengan pemandangan di berbagai jam (pagi, siang, senja, malam) + satu layu.
        val sceneCases = listOf(
            Triple(0, 6, 6), Triple(1, 10, 6), Triple(2, 17, 6),
            Triple(3, 21, 6), Triple(4, 12, 5), Triple(5, 7, 6),
            Triple(2, 14, 4), Triple(3, 23, 3)
        )
        main.get().setContent { com.notara.app.ui.NotaraTheme(com.notara.app.data.ThemeMode.DARK) {
            Column(Modifier.fillMaxSize().background(Nt.colors.groupedBackground).padding(4.dp)) {
                sceneCases.chunked(2).forEachIndexed { row, pair ->
                    Row {
                        pair.forEachIndexed { col, (sp, hour, stage) ->
                            val wilted = row == 3 && col == 1
                            PlantCanvas(sp, if (stage >= 6) 0.95f else 0.5f + stage * 0.05f, stage, if (wilted) 3 else 0,
                                Modifier.padding(3.dp).size(186.dp, 200.dp), animated = false, scene = true, hour = hour)
                        }
                    }
                }
            }
        } }
        settle()
        runCatching { main.get().window.decorView.captureRoboImage("build/screens/24-pemandangan.png") }.onFailure { println("GAGAL pemandangan: $it") }

        // v2.6: gerakan berikutnya memakai ulang bentuk yang sudah dibuat (hemat baterai).
        checkShapesReused()

        // Kartu "Tanamanku" dengan riwayat: sempat kambuh, lalu bersih lagi, satu tanaman di kebun.
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val events = listOf(
            com.notara.app.data.CleanEvent(1, now - 100 * day, com.notara.app.data.CleanEvent.START),
            com.notara.app.data.CleanEvent(2, now - 30 * day, com.notara.app.data.CleanEvent.RESET),
            com.notara.app.data.CleanEvent(3, now - 2 * 3_600_000L, com.notara.app.data.CleanEvent.URGE)
        )
        main.get().setContent {
            com.notara.app.ui.NotaraTheme(themeMode = com.notara.app.data.ThemeMode.DARK, accentIndex = 7) {
                Column(Modifier.fillMaxSize().background(com.notara.app.ui.kit.Nt.colors.groupedBackground)) {
                    com.notara.app.ui.PlantCard(PlantMath.garden(events, now), hour = 10)
                }
            }
        }
        settle()
        runCatching { main.get().window.decorView.captureRoboImage("build/screens/23-tanamanku.png") }.onFailure { println("GAGAL tanamanku: $it") }
        main.get().setContent {
            com.notara.app.ui.NotaraTheme(themeMode = com.notara.app.data.ThemeMode.LIGHT, accentIndex = 7) {
                Column(Modifier.fillMaxSize().background(com.notara.app.ui.kit.Nt.colors.groupedBackground)) {
                    com.notara.app.ui.PlantCard(PlantMath.garden(events, now), hour = 21)
                }
            }
        }
        settle()
        runCatching { main.get().window.decorView.captureRoboImage("build/screens/25-tanamanku-malam.png") }.onFailure { println("GAGAL tanamanku malam: $it") }

        val alarm = Robolectric.buildActivity(
            AlarmActivity::class.java,
            AlarmActivity.intent(app, 5, "Bangun subuh", "Sholat lalu olahraga ringan")
        ).setup()
        settle()
        runCatching { alarm.get().window.decorView.captureRoboImage("build/screens/21-alarm.png") }.onFailure { println("GAGAL alarm: $it") }

        val guard = Robolectric.buildActivity(
            GuardActivity::class.java,
            Intent(app, GuardActivity::class.java)
                .putExtra(GuardActivity.EXTRA_MODE, GuardActivity.MODE_BLOCKED_PAGE)
                .putExtra(GuardActivity.EXTRA_LABEL, "Telegram")
                .putExtra(GuardActivity.EXTRA_REASON, "isi layar: bokep (2x)")
        ).setup()
        settle()
        runCatching { guard.get().window.decorView.captureRoboImage("build/screens/22-blokir.png") }.onFailure { println("GAGAL blokir: $it") }
    }

    private fun checkShapesReused() {
        val scope = androidx.compose.ui.graphics.drawscope.CanvasDrawScope()
        val bitmap = androidx.compose.ui.graphics.ImageBitmap(600, 600)
        val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
        fun draw(species: Int, clock: Long) = scope.draw(
            androidx.compose.ui.unit.Density(2f), androidx.compose.ui.unit.LayoutDirection.Ltr, canvas,
            androidx.compose.ui.geometry.Size(600f, 600f)
        ) {
            val phase = com.notara.app.ui.loopPhase(clock, 12_000)
            val frame = com.notara.app.ui.PlantFrame(
                species = species, growth = 0.95f, stage = 6, wilt = 0f,
                wind = kotlin.math.sin(phase * 18f), phase = phase, bloom = 1f, wobble = 0f,
                water = 1f, celebrate = 1f, loops = true, scene = true, hour = 21, dark = false
            )
            com.notara.app.ui.PlantLayer.entries.forEach { drawPlantLayer(frame, it) }
        }
        for (species in com.notara.app.ui.PlantLooks.indices) {
            repeat(12) { draw(species, it * 1_000L) }
            val before = com.notara.app.ui.PlantShapes.created
            val t0 = System.nanoTime()
            repeat(60) { draw(species, it * 33L) }
            println("TANAMAN $species: 60 gambar ${(System.nanoTime() - t0) / 1_000_000} ms, bentuk baru ${com.notara.app.ui.PlantShapes.created - before}")
            org.junit.Assert.assertEquals("jenis $species membuat bentuk baru tiap gerakan", before, com.notara.app.ui.PlantShapes.created)
        }
    }
}
