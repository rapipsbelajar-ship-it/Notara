package com.notara.app.ui

import android.app.Application
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notara.app.data.CalmMath
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.leaf
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay

/**
 * v3.2: waktu meditasi yang sedang berjalan. Memakai jam sejak HP menyala, jadi mengubah jam HP tidak mempercepatnya.
 * Bertahan saat layar diputar, tetapi tidak saat layarnya ditinggalkan.
 */
class CalmViewModel(app: Application) : AndroidViewModel(app) {
    var startedAt by mutableLongStateOf(0L)
        private set
    var done by mutableStateOf(false)
        private set
    /** Berapa kali mulai lagi karena layarnya ditinggal. */
    var restarts by mutableIntStateOf(0)
        private set

    fun begin() { if (startedAt == 0L && !done) startedAt = SystemClock.elapsedRealtime() }
    fun finish() { if (startedAt != 0L) done = true }
    fun leave() {
        if (startedAt != 0L && !done && SystemClock.elapsedRealtime() - startedAt > GRACE) restarts++
        startedAt = 0L
        done = false
    }

    private companion object { const val GRACE = 3_000L }
}

/**
 * Meditasi napas [minutes] menit: enam helai daun membuka saat menarik napas dan menguncup saat membuangnya, dan garis di
 * luarnya menunjukkan sisa waktu. [strict]: keluar dari layarnya berarti mulai lagi dari awal.
 */
@Composable
fun CalmPanel(minutes: Int, lines: List<String>, strict: Boolean, modifier: Modifier = Modifier, vm: CalmViewModel = viewModel(), onDone: () -> Unit = {}) {
    val c = Nt.colors
    val activity = LocalContext.current as? ComponentActivity
    val view = LocalView.current
    val haptics = rememberHaptics()
    val total = minutes * 60_000L
    val finished by rememberUpdatedState(onDone)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var split by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.begin(); now = SystemClock.elapsedRealtime() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (strict && activity?.isChangingConfigurations != true) vm.leave() }
    DisposableEffect(view) {
        // Layarnya tidak boleh mati sendiri di tengah meditasi.
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false; if (activity?.isChangingConfigurations != true) vm.leave() }
    }
    LaunchedEffect(total) {
        do {
            if (Motion.infinite) withFrameMillis { }
            now = SystemClock.elapsedRealtime()
            // Layar belah: aplikasi lain tetap terlihat, jadi waktunya tidak dihitung.
            val divided = strict && activity?.isInMultiWindowMode == true
            if (divided != split) { split = divided; if (divided) vm.leave() else vm.begin() }
            if (!split && !vm.done && vm.startedAt != 0L && now - vm.startedAt >= total) { haptics.success(); vm.finish(); finished() }
            if (Motion.infinite) delay(20)
        } while (Motion.infinite)
    }
    val elapsed = if (vm.done) total else if (vm.startedAt == 0L) 0L else (now - vm.startedAt).coerceIn(0L, total)
    val phase = CalmMath.breath(elapsed).first
    LaunchedEffect(phase) { if (elapsed > 0L && !vm.done) haptics.tick() }

    val spin by rememberLoop(60_000)
    val left = ((total - elapsed + 999) / 1000).toInt()
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(270.dp).semantics { contentDescription = "Meditasi, sisa ${left / 60} menit ${left % 60} detik" }) {
            val r = size.minDimension / 2
            val ring = r - 3.dp.toPx()
            drawCircle(c.fill, ring, style = Stroke(3.dp.toPx()))
            drawArc(
                c.accent, -90f, 360f * elapsed / total, false, Offset(center.x - ring, center.y - ring), Size(ring * 2, ring * 2),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
            )
            val k = if (vm.done) 1f else CalmMath.bloom(elapsed)
            for (i in 0 until 6) leaf(center, r * 0.86f * k, spin * 360f + i * 60f, (if (i % 2 == 0) c.leaf else c.leafYoung).copy(alpha = 0.72f), vein = c.stem)
        }
        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = if (split) "Tutup layar belah dulu" else if (vm.done) "Selesai" else phase.label,
            transitionSpec = { (fadeIn(tween(400)) + slideInVertically(tween(400)) { it / 3 }) togetherWith fadeOut(tween(250)) }, label = "napas"
        ) { text -> Text(text, style = Nt.text.own, fontSize = Nt.size.display, color = c.label, textAlign = TextAlign.Center) }
        Text(
            if (vm.done) "" else "%d.%02d lagi".format(left / 60, left % 60), style = Nt.text.number, fontSize = Nt.size.callout, color = c.secondaryLabel,
            modifier = Modifier.padding(top = 2.dp)
        )
        val line = when {
            split -> "Meditasi ini butuh satu layar penuh. Waktunya mulai dari awal setelah layar belah ditutup."
            vm.done -> ""
            vm.restarts > 0 && elapsed < 9_000 -> "Tadi kamu keluar, jadi mulai lagi dari awal. Nggak apa-apa."
            else -> CalmMath.line(lines, elapsed, total)
        }
        AnimatedContent(line, transitionSpec = { fadeIn(tween(700)) togetherWith fadeOut(tween(400)) }, label = "kalimat", modifier = Modifier.padding(horizontal = 32.dp).padding(top = 14.dp).heightIn(min = 48.dp).widthIn(max = 420.dp)) { text ->
            Text(text, fontSize = Nt.size.body, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}
