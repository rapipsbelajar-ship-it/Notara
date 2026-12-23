package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.BlockMatcher
import com.notara.app.guard.BlockList
import com.notara.app.guard.GuardPrefs
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** v2.4: alamat DNS pribadi yang disarankan (penyaring dewasa + SafeSearch, dari CleanBrowsing). */
const val SuggestedPrivateDns = "adult-filter-dns.cleanbrowsing.org"

fun copyText(context: Context, text: String) {
    runCatching {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Notara", text))
        Toast.makeText(context, "Disalin", Toast.LENGTH_SHORT).show()
    }
}

/** v2.4: riwayat 30 blokir terakhir (hanya tersimpan di HP ini). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedLogSheet(onDismiss: () -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val log = remember(version) { GuardPrefs.blockedLog(context) }
    val fmt = remember { SimpleDateFormat("d MMM HH.mm", Locale("id")) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                SheetHeader(title = "Riwayat blokir", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                NtSection(footer = "Hanya tersimpan di HP ini. Dipakai untuk melihat apa yang ditutup dan kenapa.") {
                    if (log.isEmpty()) NtRow("Belum ada yang diblokir", titleColor = c.secondaryLabel)
                    log.forEachIndexed { i, e ->
                        if (i > 0) SectionDivider()
                        NtRow(
                            title = e.reason.replaceFirstChar { it.uppercase() },
                            subtitle = fmt.format(Date(e.at)) + (if (e.app.isNotBlank()) " · ${e.app}" else "")
                        )
                    }
                }
                if (log.isNotEmpty()) {
                    NtSection {
                        NtActionRow("Hapus riwayat", color = c.red, centered = true) {
                            GuardPrefs.clearBlockedLog(context); version++
                        }
                    }
                }
            }
        }
    }
}

/** v2.4: coba apakah sebuah situs/kata sudah diblokir, lalu tambahkan bila belum. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockTesterSheet(onDismiss: () -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var canAdd by remember { mutableStateOf(false) }

    fun test() {
        val t = text.trim()
        if (t.isEmpty()) return
        val m = BlockList.matcher(context)
        val hit = m.textHit(t)
        result = if (hit != null) "Diblokir: ${hit.describe()}." else "Belum diblokir."
        canAdd = hit == null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (c.dark) c.cell else c.groupedBackground
    ) {
        InSheet {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
                SheetHeader(title = "Cek situs atau kata", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
                NtSection(footer = "Ketik alamat situs atau kata pencarian yang kamu temukan lolos. Dicek di HP ini saja.") {
                    Column(Modifier.padding(16.dp)) {
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it.take(300); result = null },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = Nt.size.body, color = c.label),
                            cursorBrush = SolidColor(c.accent),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (text.isEmpty()) Text("contoh.com atau kata", fontSize = Nt.size.body, color = c.tertiaryLabel)
                                inner()
                            }
                        )
                    }
                }
                NtFilledButton("Cek", Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), enabled = text.isNotBlank()) { test() }
                result?.let { r ->
                    Text(r, fontSize = Nt.size.body, color = if (canAdd) c.orange else c.green, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                if (canAdd && result != null) {
                    val host = BlockMatcher.normalizeHost(text)?.takeIf { it.contains('.') && !it.contains(' ') }
                    Row(Modifier.padding(horizontal = 16.dp)) {
                        if (host != null) {
                            NtFilledButton("Blokir situs $host", Modifier.weight(1f), color = c.red) {
                                GuardPrefs.setExtraSites(context, GuardPrefs.extraSites(context) + host)
                                Toast.makeText(context, "$host ditambahkan ke daftar blokir", Toast.LENGTH_SHORT).show()
                                test()
                            }
                        } else {
                            NtFilledButton("Blokir kata ini", Modifier.weight(1f), color = c.red) {
                                GuardPrefs.setExtraWords(context, GuardPrefs.extraWords(context) + text.trim().lowercase())
                                Toast.makeText(context, "Kata ditambahkan ke daftar blokir", Toast.LENGTH_SHORT).show()
                                test()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
