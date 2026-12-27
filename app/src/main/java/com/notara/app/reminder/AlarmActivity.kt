package com.notara.app.reminder

import com.notara.app.ui.aurora.PageBox
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.notara.app.data.ThemeMode
import com.notara.app.ui.NotaraTheme
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtFilledButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * v2.4: layar penuh saat pengingat mode alarm berbunyi (juga di atas layar kunci).
 * Suara alarm berasal dari notifikasinya (diulang terus); Matikan / Tunda di sini
 * menutup notifikasi itu, jadi suaranya ikut berhenti. Layar ini hanya menampilkan
 * judul pengingat, jadi tidak butuh kunci PIN aplikasi.
 */
class AlarmActivity : ComponentActivity() {

    private var reminderId = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        reminderId = intent.getLongExtra(EXTRA_ID, -1L)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Alarm" }
        val description = intent.getStringExtra(EXTRA_DESC).orEmpty()
        val canFinish = intent.getBooleanExtra(EXTRA_FINISH, false)
        setContent {
            val prefs = com.notara.app.data.Preferences(this)
            NotaraTheme(themeMode = ThemeMode.DARK, accentIndex = prefs.accentIndex, look = prefs.look, glowIndex = prefs.glowIndex, movingLight = prefs.movingLight) {
                AlarmScreen(
                    title = title, description = description, snoozes = alarmSnoozes(ReminderPrefs.snoozes(this)),
                    onDone = if (canFinish) ({ done() }) else null, onDismiss = { dismiss() }, onSnooze = { snooze(it) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Alarm lain berbunyi saat layar ini masih terbuka: tampilkan yang baru.
        setIntent(intent)
        recreate()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun dismiss() {
        if (reminderId >= 0) sendBroadcast(
            Intent(this, ReminderReceiver::class.java)
                .setAction(ReminderScheduler.ACTION_DISMISS)
                .putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
        )
        finishAndRemoveTask()
    }

    private fun done() {
        if (reminderId >= 0) runCatching { Notifications.donePendingIntent(this, reminderId).send() }
        finishAndRemoveTask()
    }

    private fun snooze(minutes: Int) {
        if (reminderId >= 0) sendBroadcast(
            Intent(this, ReminderReceiver::class.java)
                .setAction(ReminderScheduler.ACTION_SNOOZE)
                .putExtra(ReminderScheduler.EXTRA_REMINDER_ID, reminderId)
                .putExtra(ReminderScheduler.EXTRA_SNOOZE_MINUTES, minutes)
        )
        finishAndRemoveTask()
    }

    companion object {
        private const val EXTRA_ID = "alarm_id"
        private const val EXTRA_TITLE = "alarm_title"
        private const val EXTRA_DESC = "alarm_desc"
        private const val EXTRA_FINISH = "alarm_finish"

        private val ringing = java.util.concurrent.ConcurrentHashMap<Long, Long>()

        /** Tiga pilihan tunda di layar alarm: dua milik pengguna, ditambah satu yang belum ada. */
        internal fun alarmSnoozes(own: List<Int>): List<Int> = (own + listOf(5, 15, 30).first { it !in own }).sorted()

        fun intent(context: Context, id: Long, title: String, description: String, canFinish: Boolean = false): Intent =
            Intent(context, AlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_TITLE, title.take(200))
                .putExtra(EXTRA_DESC, description.take(500))
                .putExtra(EXTRA_FINISH, canFinish)

        fun markRinging(id: Long) { ringing[id] = System.currentTimeMillis() }
        fun markStopped(id: Long) { ringing.remove(id) }

        /** True bila HP sedang terkunci (untuk teks bantuan). */
        fun locked(context: Context): Boolean =
            runCatching { context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)
    }
}

/**
 * v2.9: satu matahari (atau bulan) di atas garis tanah, jamnya, dan apa yang diingatkan. Warnanya
 * ikut waktu, selalu gelap supaya tidak menyilaukan saat bangun.
 */
@Composable
private fun AlarmScreen(title: String, description: String, snoozes: List<Int>, onDone: (() -> Unit)?, onDismiss: () -> Unit, onSnooze: (Int) -> Unit) {
    BackHandler { /* tombol kembali tidak mematikan alarm; pakai Matikan atau Tunda */ }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (com.notara.app.ui.Motion.infinite) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val breath = if (com.notara.app.ui.Motion.infinite) {
        rememberInfiniteTransition(label = "alarm").animateFloat(
            initialValue = 0f, targetValue = 1f, animationSpec = infiniteRepeatable(tween(1_600), RepeatMode.Reverse), label = "breath"
        )
    } else remember { mutableFloatStateOf(0.5f) }
    val c = Nt.colors
    val hour = java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.HOUR_OF_DAY)
    val disc = when (hour) {
        in 4..7 -> Color(0xFFC77B52)
        in 8..15 -> Color(0xFFC9A45C)
        in 16..18 -> Color(0xFFB56A4A)
        else -> if (c.aurora) Color(0xFFB9A8FF) else Color(0xFF8E9A86)
    }
    PageBox { Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth().weight(1f).drawBehind {
                // Matahari terbit dari garis tanah; lingkarannya bernapas pelan selama alarm berbunyi.
                val ground = size.height - 1.dp.toPx()
                val r = minOf(size.width * 0.36f, size.height * 0.42f)
                clipRect(bottom = ground) {
                    val center = Offset(size.width / 2, ground - r * 0.42f)
                    drawCircle(disc, r * (1.12f + 0.06f * breath.value), center, alpha = 0.16f)
                    drawCircle(disc, r, center, alpha = 0.92f)
                }
                drawLine(c.separator, Offset(0f, ground), Offset(size.width, ground), 1.5.dp.toPx())
            },
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.padding(top = 44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(SimpleDateFormat("EEEE, d MMMM", Locale("id")).format(Date(now)), color = c.secondaryLabel, fontSize = Nt.size.body)
                Text(
                    SimpleDateFormat("HH.mm", Locale("id")).format(Date(now)), color = c.label, fontSize = 84.sp, lineHeight = 96.sp, maxLines = 1,
                    style = Nt.text.number, fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(30.dp))
            Text(title, style = Nt.text.page, color = c.label, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (description.isNotBlank()) Text(
                description, color = c.secondaryLabel, fontSize = Nt.size.body, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp)
            )
            Spacer(Modifier.height(36.dp))
            Text("Tunda", color = c.secondaryLabel, fontSize = Nt.size.callout)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                snoozes.forEach { m ->
                    NtFilledButton(com.notara.app.data.SnoozeChoices.longLabel(m), Modifier.weight(1f), quiet = true) { onSnooze(m) }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (onDone != null) {
                NtFilledButton("Sudah selesai", Modifier.fillMaxWidth().heightIn(min = 64.dp), onClick = onDone)
                Spacer(Modifier.height(10.dp))
            }
            NtFilledButton("Matikan", Modifier.fillMaxWidth().heightIn(min = if (onDone != null) 52.dp else 64.dp), quiet = onDone != null, onClick = onDismiss)
            Spacer(Modifier.height(20.dp))
        }
    } }
}
