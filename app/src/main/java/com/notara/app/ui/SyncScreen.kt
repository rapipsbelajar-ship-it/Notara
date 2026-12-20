package com.notara.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.sync.LanSyncServer
import com.notara.app.ui.ios.IosRow
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.IosSwitch
import com.notara.app.ui.ios.SectionDivider
import com.notara.app.ui.ios.SectionFooter
import com.notara.app.ui.ios.bounceClick
import kotlinx.coroutines.delay

/**
 * v2.0: layar "Sinkron ke laptop". Server lokal hanya menyala selama layar
 * ini terbuka dan saklarnya dinyalakan; meninggalkan layar mematikannya.
 */
@Composable
fun SyncScreen(onClose: () -> Unit) {
    val c = Ios.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by LanSyncServer.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    var verified by remember(state.url, state.fingerprint) { mutableStateOf(false) }
    BackHandler { onClose() }

    // Layar tetap menyala selama sinkron jalan; berhenti saat layar ditinggal.
    DisposableEffect(state.running) {
        view.keepScreenOn = state.running
        onDispose { view.keepScreenOn = false }
    }
    DisposableEffect(Unit) { onDispose { LanSyncServer.stop() } }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.running) {
        while (state.running) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }

    Column(Modifier.fillMaxSize().background(c.groupedBackground).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(8.dp)).bounceClick { onClose() }.padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = c.accent, modifier = Modifier.size(32.dp))
                Text("Kembali", color = c.accent, fontSize = 17.sp)
            }
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 32.dp)) {
            Text(
                "Sinkron ke laptop",
                fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.label,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Text(
                "Buka dan ubah catatan, pengingat, kalender, keuangan, dan jurnal dari browser laptop. Datanya tetap di HP ini dan tidak lewat server mana pun.",
                fontSize = 15.sp, color = c.secondaryLabel,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            IosSection {
                IosRow(
                    title = "Nyalakan sinkron",
                    subtitle = if (state.running) "Menyala · berhenti sendiri setelah 10 menit tanpa aktivitas" else "Mati",
                    icon = Icons.Filled.Laptop,
                    iconColor = c.teal,
                    trailing = {
                        IosSwitch(state.running, { on ->
                            if (on) LanSyncServer.start(context) else LanSyncServer.stop()
                        })
                    }
                )
            }
            state.error?.let { SectionFooter(it) }
            if (!state.running) state.stoppedReason?.let { SectionFooter(it) }

            val url = state.url
            if (state.running && url != null) {
                IosSection(header = "1. Di laptop, buka alamat ini") {
                    Row(
                        Modifier.fillMaxWidth().bounceClick(pressedScale = 0.98f) {
                            clipboard.setText(AnnotatedString(url))
                            Toast.makeText(context, "Alamat disalin", Toast.LENGTH_SHORT).show()
                        }.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(url, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = c.accent, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.ContentCopy, "Salin", tint = c.secondaryLabel)
                    }
                }
                SectionFooter("Laptop harus tersambung ke Wi-Fi yang sama dengan HP.")
                IosSection(header = "2. Periksa sertifikat laptop") {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Cocokkan sidik jari SHA-256 sertifikat di browser dengan angka di bawah. Jika berbeda atau tidak bisa diperiksa, matikan sinkron.", color = c.label, fontSize = 15.sp)
                        Spacer(Modifier.height(12.dp))
                        androidx.compose.foundation.text.selection.SelectionContainer {
                            Text(state.fingerprint.split(":").chunked(8).joinToString("\n") { it.joinToString(":") },
                                fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = c.label)
                        }
                    }
                    SectionDivider()
                    IosRow(title = "Sidik jari cocok", trailing = { IosSwitch(verified, { verified = it }) })
                }
                SectionFooter("Sertifikat dibuat di HP sehingga browser bisa menampilkan peringatan. Jangan pasang sertifikat ini sebagai otoritas tepercaya.")
                if (verified) {
                IosSection(header = "3. Masukkan kode ini") {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 18.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        state.code.forEach { d ->
                            Text(
                                d.toString(),
                                fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.label,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .padding(horizontal = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.fill)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                SectionFooter("Kode berganti setelah dipakai. Salah 5 kali = kode baru.")
                }
                IosSection {
                    IosRow(
                        title = if (state.paired == 0) "Belum ada laptop tersambung" else "${state.paired} laptop tersambung",
                        icon = Icons.Filled.Wifi,
                        iconColor = if (state.paired > 0) c.green else c.gray
                    )
                    SectionDivider(56.dp)
                    val idleLeft = ((LanSyncServer.IDLE_LIMIT_MS - (now - state.lastActivity) + 59_999L) / 60_000L).coerceIn(0L, 10L)
                    IosRow(
                        title = "Berhenti sendiri ±$idleLeft menit lagi bila tidak dipakai",
                        icon = Icons.Filled.Shield,
                        iconColor = c.indigo
                    )
                }
            }
            SectionFooter(
                "Keamanan: hanya perangkat di jaringan lokal yang bisa menghubungi HP, dan hanya setelah memasukkan kode. " +
                    "Sinkron mati saat kamu meninggalkan layar ini, menutup Notara, atau HP terkunci. Catatan rahasia, foto, dan rekaman suara tidak ikut. " +
                    "Pakai di Wi-Fi rumah, jangan di Wi-Fi umum."
            )
        }
    }
}
