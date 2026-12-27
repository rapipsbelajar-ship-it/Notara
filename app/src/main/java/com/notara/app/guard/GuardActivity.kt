package com.notara.app.guard

import com.notara.app.ui.aurora.PageBox
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notara.app.MainActivity
import com.notara.app.data.CalmMath
import com.notara.app.data.CleanEvent
import com.notara.app.data.CleanMath
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Preferences
import com.notara.app.data.UnlockWay
import com.notara.app.finance.FinanceNotifications
import com.notara.app.ui.CalmPanel
import com.notara.app.ui.CalmViewModel
import com.notara.app.ui.ControlPinEntry
import com.notara.app.ui.NotaraTheme
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.StemProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * v2.1: layar penjaga Notara. Muncul saat halaman/aplikasi diblokir atau aplikasi
 * dibuka selama fokus, dan dipakai untuk "buka kunci" (meditasi / PIN kontrol)
 * sebelum pemblokir dimatikan atau fokus diakhiri lebih cepat.
 * Layar ini tidak menampilkan isi catatan, jadi tidak butuh kunci PIN aplikasi.
 */
class GuardActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        if (runCatching { Preferences(this).look }.getOrNull() == com.notara.app.data.Look.BOTANI) setTheme(com.notara.app.R.style.Theme_Notara_Daun)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_BLOCKED_PAGE
        val action = intent.getStringExtra(EXTRA_ACTION)
        val label = intent.getStringExtra(EXTRA_LABEL)
        val reason = intent.getStringExtra(EXTRA_REASON)
        val prefs = Preferences(this)
        setContent {
            NotaraTheme(themeMode = prefs.themeMode, accentIndex = prefs.accentIndex, look = prefs.look, glowIndex = prefs.glowIndex, movingLight = prefs.movingLight) {
                PageBox {
                    GuardContent(mode, action, label, reason)
                }
            }
        }
    }

    @Composable
    private fun GuardContent(startMode: String, action: String?, label: String?, reason: String?) {
        var mode by rememberSaveable { mutableStateOf(startMode) }
        val minutes = remember { GuardPrefs.calmMinutes(this) }
        BackHandler { finish() }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (mode) {
                MODE_FOCUS -> FocusBlocked(label, onUnlock = { mode = MODE_UNLOCK_FOCUS })
                MODE_UNLOCK, MODE_UNLOCK_FOCUS -> Unlock(
                    action = if (mode == MODE_UNLOCK_FOCUS) ACTION_STOP_FOCUS else action ?: ACTION_BLOCKER_OFF
                )
                MODE_CALM -> {
                    val calm: CalmViewModel = viewModel()
                    if (calm.done) Title("Udah lebih tenang?", "$minutes menit selesai. Rasa kepengennya biasanya sudah turun jauh.")
                    else Title("Meditasi dulu", "Ikuti daunnya $minutes menit. Kamu cuma perlu bernapas.")
                    Spacer(Modifier.height(12.dp))
                    CalmPanel(minutes, CalmMath.URGE, strict = false, vm = calm)
                    Spacer(Modifier.height(18.dp))
                    if (calm.done) NtFilledButton("Selesai", modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth()) { finish() }
                    else TextLink("Sudahan dulu") { finish() }
                }
                MODE_BREATH -> {
                    val calm: CalmViewModel = viewModel()
                    Title(if (calm.done) "Lebih tenang?" else "Tarik napas", if (calm.done) "Satu menit selesai." else "Ikuti daunnya selama satu menit.")
                    Spacer(Modifier.height(12.dp))
                    CalmPanel(1, emptyList(), strict = false, vm = calm)
                    Spacer(Modifier.height(18.dp))
                    TextLink("Selesai") { finish() }
                }
                else -> Blocked(
                    app = if (mode == MODE_BLOCKED_APP) label else null,
                    source = label,
                    reason = reason,
                    minutes = minutes,
                    onCalm = { logUrge("meditasi"); mode = MODE_CALM },
                    onBreath = { logUrge("napas"); mode = MODE_BREATH },
                    onWalk = {
                        logUrge("jalan")
                        FocusController.startWalk(this@GuardActivity, 10)
                        finishWith("Taruh HP, jalan dulu 10 menit. Nanti Notara kabari.")
                    }
                )
            }
        }
    }

    // ------------------------------------------------------------ Diblokir

    @Composable
    private fun Blocked(app: String?, source: String?, reason: String?, minutes: Int, onCalm: () -> Unit, onBreath: () -> Unit, onWalk: () -> Unit) {
        val c = Nt.colors
        val events by NotaraRepository.get(this).cleanEvents.collectAsStateWithLifecycle(initialValue = emptyList<CleanEvent>())
        val status = remember(events) { CleanMath.status(events, System.currentTimeMillis()) }
        Spacer(Modifier.height(36.dp))
        Title(
            if (app != null) "$app dikunci" else "Halaman ini diblokir",
            if (app != null) (if (reason?.startsWith("aplikasi dewasa") == true) "Notara menutup aplikasi dewasa selama pemblokir menyala."
            else "Aplikasi ini kamu kunci selama pemblokir Notara menyala.")
            else "Notara menutupnya karena masuk daftar blokir."
        )
        // v2.4: alasan diblokir (kata/situs/isi layar yang terdeteksi).
        if (!reason.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Alasan: $reason" + (if (app == null && !source.isNullOrBlank()) ", di $source" else ""),
                fontSize = Nt.size.small, color = c.secondaryLabel, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
        if (status.started) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Kamu sudah ${status.days} hari bersih. Sayang kalau putus sekarang.",
                fontSize = Nt.size.body, fontWeight = FontWeight.Medium, color = c.green, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
        }
        NtSection(header = "Lagi kepengen? Alihkan dulu") {
            NtRow("Meditasi $minutes menit", subtitle = "Ikuti napasnya sampai rasanya lewat", icon = Icons.Rounded.SelfImprovement, chevron = true, onClick = onCalm)
            SectionDivider(56.dp)
            NtRow("Tarik napas 1 menit", icon = Icons.Rounded.Spa, chevron = true, onClick = onBreath)
            SectionDivider(56.dp)
            NtRow("Jalan kaki 10 menit", subtitle = "Notara kabari saat waktunya habis", icon = Icons.AutoMirrored.Rounded.DirectionsWalk, chevron = true, onClick = onWalk)
            SectionDivider(56.dp)
            NtRow("Baca alasanku", subtitle = "Buka bagian Jaga diri di Notara", icon = Icons.AutoMirrored.Rounded.MenuBook, chevron = true) {
                openMain(MainActivity.SCREEN_GUARD)
            }
        }
        Spacer(Modifier.height(24.dp))
        NtFilledButton("Tutup", modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth()) { finish() }
    }

    // ------------------------------------------------------------ Fokus

    @Composable
    private fun FocusBlocked(app: String?, onUnlock: () -> Unit) {
        val c = Nt.colors
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        val end = GuardPrefs.focusEndAt(this)
        LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                if (GuardPrefs.focusEndAt(this@GuardActivity) <= now) {
                    finish()
                    break
                }
                delay(1_000)
            }
        }
        val left = ((end - now) / 1000L).coerceAtLeast(0)
        Spacer(Modifier.height(56.dp))
        Title("Lagi fokus belajar", if (app != null) "$app dikunci sampai fokus selesai." else "Aplikasi ini dikunci sampai fokus selesai.")
        Spacer(Modifier.height(12.dp))
        Text(
            "%02d.%02d".format(left / 60, left % 60), style = Nt.text.number, fontSize = 88.sp, lineHeight = 100.sp,
            fontWeight = FontWeight.Medium, color = c.label, maxLines = 1
        )
        val total = remember { GuardPrefs.focusMinutes(this).coerceAtLeast(1) * 60L }
        StemProgress(1f - left / total.toFloat(), Modifier.padding(horizontal = 40.dp), steps = 4)
        Spacer(Modifier.height(28.dp))
        NtFilledButton("Kembali belajar", modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth()) {
            openMain(MainActivity.SCREEN_STUDY)
        }
        Spacer(Modifier.height(14.dp))
        if (GuardPrefs.focusStrict(this)) {
            TextLink("Buka lebih cepat") { onUnlock() }
        } else {
            val scope = rememberCoroutineScope()
            TextLink("Akhiri fokus") {
                scope.launch {
                    withContext(Dispatchers.IO) { FocusController.finish(this@GuardActivity, "STOP", completed = false) }
                    finishWith("Fokus diakhiri")
                }
            }
        }
    }

    // ------------------------------------------------------------ Buka kunci

    @Composable
    private fun Unlock(action: String) {
        val scope = rememberCoroutineScope()
        val stopFocus = action == ACTION_STOP_FOCUS
        val options = remember { GuardPrefs.unlockWay(this).offers(GuardPrefs.hasControlPin(this)) }
        var chosen by rememberSaveable { mutableStateOf(options.first()) }
        val minutes = remember { GuardPrefs.calmMinutes(this) }
        val calm: CalmViewModel = viewModel()
        fun done(by: String) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    if (stopFocus) FocusController.finish(this@GuardActivity, by, completed = false) else GuardPrefs.setBlockerOn(this@GuardActivity, false)
                }
                finishWith(if (stopFocus) "Fokus diakhiri" else "Pemblokir dimatikan")
            }
        }
        if (options.size > 1) {
            NtSegmented(
                options = options.map { if (it == UnlockWay.PIN) "PIN kontrol" else "Meditasi" },
                selected = options.indexOf(chosen),
                onSelect = { chosen = options[it] },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            Spacer(Modifier.height(16.dp))
        }
        if (chosen == UnlockWay.PIN) {
            Spacer(Modifier.height(12.dp))
            ControlPinEntry(if (stopFocus) "Buka lebih cepat" else "Matikan pemblokir", onResult = { ok -> if (ok) done("PIN") })
            Spacer(Modifier.height(18.dp))
            TextLink("Batal") { finish() }
            return
        }
        // Setelah tenang, keputusannya tetap di tangan pengguna: tidak ada yang mati sendiri.
        if (calm.done) Title("Udah lebih tenang?", if (stopFocus) "Sekarang kamu yang memutuskan, lanjut belajar atau berhenti." else "Sekarang kamu yang memutuskan. Pemblokirnya masih menyala.")
        else Title(if (stopFocus) "Buka lebih cepat" else "Matikan pemblokir", "Meditasi $minutes menit dulu. Kalau keluar dari layar ini, mulai lagi dari awal.")
        Spacer(Modifier.height(8.dp))
        CalmPanel(minutes, if (stopFocus) CalmMath.FOCUS else CalmMath.URGE, strict = true, vm = calm)
        Spacer(Modifier.height(18.dp))
        if (calm.done) {
            NtFilledButton(if (stopFocus) "Lanjut belajar" else "Biarkan menyala", modifier = Modifier.padding(horizontal = 24.dp).fillMaxWidth()) { finish() }
            Spacer(Modifier.height(8.dp))
            TextLink(if (stopFocus) "Akhiri fokus" else "Matikan pemblokir") { done("CALM") }
        } else TextLink("Batal") { finish() }
    }

    // ------------------------------------------------------------ Bagian kecil

    @Composable
    private fun Title(title: String, sub: String) {
        val c = Nt.colors
        Text(title, style = Nt.text.page, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
        Spacer(Modifier.height(6.dp))
        Text(sub, fontSize = Nt.size.body, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp))
        Spacer(Modifier.height(12.dp))
    }

    @Composable
    private fun TextLink(text: String, onClick: () -> Unit) = BarTextButton(text, onClick = onClick)

    private fun logUrge(note: String) {
        val app = applicationContext
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            runCatching { NotaraRepository.get(app).addCleanEvent(CleanEvent.URGE, note) }
        }
    }

    private fun finishWith(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun openMain(screen: Int) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(FinanceNotifications.EXTRA_OPEN_TAB, screen)
        )
        finish()
    }

    companion object {
        const val EXTRA_MODE = "guard_mode"
        const val EXTRA_ACTION = "guard_action"
        const val EXTRA_LABEL = "guard_label"
        const val EXTRA_REASON = "guard_reason"

        const val MODE_BLOCKED_PAGE = "BLOCKED_PAGE"
        const val MODE_BLOCKED_APP = "BLOCKED_APP"
        const val MODE_FOCUS = "FOCUS"
        const val MODE_UNLOCK = "UNLOCK"
        private const val MODE_UNLOCK_FOCUS = "UNLOCK_FOCUS"
        const val MODE_CALM = "CALM"
        const val MODE_BREATH = "BREATH"

        const val ACTION_BLOCKER_OFF = "BLOCKER_OFF"
        const val ACTION_STOP_FOCUS = "STOP_FOCUS"

        /** Dari layanan Aksesibilitas (di luar aplikasi): tugas baru. */
        fun launch(context: Context, mode: String, appLabel: String? = null, reason: String? = null) {
            runCatching {
                context.startActivity(
                    Intent(context, GuardActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra(EXTRA_MODE, mode)
                        .putExtra(EXTRA_LABEL, appLabel)
                        .putExtra(EXTRA_REASON, reason)
                )
            }
        }

        /** Dari dalam Notara: buka kunci / latihan, kembali ke Notara setelahnya. */
        fun intent(context: Context, mode: String, action: String? = null): Intent =
            Intent(context, GuardActivity::class.java)
                .putExtra(EXTRA_MODE, mode)
                .putExtra(EXTRA_ACTION, action)
    }
}
