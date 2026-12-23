package com.notara.app.reminder

import com.notara.app.ui.kit.Nt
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.ui.kit.bounceClick
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
        setContent {
            AlarmScreen(
                title = title,
                description = description,
                onDismiss = { dismiss() },
                onSnooze = { snooze(it) }
            )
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

        private val ringing = java.util.concurrent.ConcurrentHashMap<Long, Long>()

        fun intent(context: Context, id: Long, title: String, description: String): Intent =
            Intent(context, AlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_TITLE, title.take(200))
                .putExtra(EXTRA_DESC, description.take(500))

        fun markRinging(id: Long) { ringing[id] = System.currentTimeMillis() }
        fun markStopped(id: Long) { ringing.remove(id) }

        /** True bila HP sedang terkunci (untuk teks bantuan). */
        fun locked(context: Context): Boolean =
            runCatching { context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true }.getOrDefault(false)
    }
}

@Composable
private fun AlarmScreen(title: String, description: String, onDismiss: () -> Unit, onSnooze: (Int) -> Unit) {
    BackHandler { /* tombol kembali tidak mematikan alarm; pakai Matikan atau Tunda */ }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (com.notara.app.ui.Motion.infinite) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val scale = if (com.notara.app.ui.Motion.infinite) {
        val pulse = rememberInfiniteTransition(label = "alarmPulse")
        pulse.animateFloat(
            initialValue = 0.92f, targetValue = 1.08f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "alarmScale"
        ).value
    } else 1f
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF1B1F3B), Color(0xFF3A1C4A), Color(0xFF6B2B3A))))
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            Text(
                SimpleDateFormat("HH.mm", Locale("id")).format(Date(now)),
                color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.Light
            )
            Text(
                SimpleDateFormat("EEEE, d MMMM", Locale("id")).format(Date(now)),
                color = Color.White.copy(alpha = 0.75f), fontSize = Nt.size.body
            )
            Spacer(Modifier.height(40.dp))
            Box(
                Modifier.size(96.dp).scale(scale).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Alarm, null, tint = Color.White, modifier = Modifier.size(52.dp))
            }
            Spacer(Modifier.height(28.dp))
            Text(title, color = Color.White, fontSize = Nt.size.display, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(description, color = Color.White.copy(alpha = 0.8f), fontSize = Nt.size.body, textAlign = TextAlign.Center, maxLines = 4)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(5, 10, 30).forEach { m ->
                    Box(
                        Modifier.weight(1f).clip(Nt.shape.large).background(Color.White.copy(alpha = 0.16f))
                            .bounceClick { onSnooze(m) }.padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Tunda $m mnt", color = Color.White, fontSize = Nt.size.body, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().clip(Nt.shape.large).background(Color(0xFFFF453A))
                    .bounceClick { onDismiss() }.padding(vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Matikan", color = Color.White, fontSize = Nt.size.title, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
