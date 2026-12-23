package com.notara.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * v3.1: panggil [refresh] saat halaman dibuka lagi, saat hari berganti, dan saat jam atau zona waktu HP diubah. Tanpa ini,
 * halaman yang terbuka melewati tengah malam masih menganggap kemarin sebagai hari ini.
 */
@Composable
fun OnNewDay(refresh: () -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(refresh)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { latest() }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) = latest() }
        val filter = IntentFilter(Intent.ACTION_DATE_CHANGED).apply { addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
}

/** v3.1: true = halaman ini tertutup penuh oleh halaman lain, jadi gambar bergeraknya boleh diam. */
val LocalCovered = compositionLocalOf { false }
