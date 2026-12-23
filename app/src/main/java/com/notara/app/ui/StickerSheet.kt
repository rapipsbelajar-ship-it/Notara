package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Sticker
import com.notara.app.media.StickerFolder
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtSegmented
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** v2.8: pilih stiker: koleksi Notara (berbintang & terakhir dipakai) atau folder WhatsApp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerSheet(
    stickers: List<Sticker>,
    onDismiss: () -> Unit,
    onPick: (Sticker) -> Unit,
    onPickFile: (Uri) -> Unit,
    onStar: (String, Boolean) -> Unit,
    onStarFile: (Uri) -> Unit,
    onPickFolder: () -> Unit
) {
    val c = Nt.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = if (c.dark) c.cell else c.groupedBackground) {
        InSheet { StickerSheetContent(stickers, onDismiss, onPick, onPickFile, onStar, onStarFile, onPickFolder) }
    }
}

@Composable
fun StickerSheetContent(
    stickers: List<Sticker>,
    onDismiss: () -> Unit,
    onPick: (Sticker) -> Unit,
    onPickFile: (Uri) -> Unit,
    onStar: (String, Boolean) -> Unit,
    onStarFile: (Uri) -> Unit,
    onPickFolder: () -> Unit
) {
    var tab by rememberSaveable { mutableIntStateOf(if (stickers.isEmpty()) 1 else 0) }
    Column(Modifier.fillMaxWidth().height(520.dp)) {
        SheetHeader(title = "Stiker", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
        NtSegmented(listOf("Punyaku", "WhatsApp"), tab, { tab = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp))
        if (tab == 0) OwnStickers(stickers, onPick, onStar) else WhatsAppStickers(onPickFile, onStarFile, onPickFolder)
    }
}

private val GridPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp)

@Composable
private fun OwnStickers(stickers: List<Sticker>, onPick: (Sticker) -> Unit, onStar: (String, Boolean) -> Unit) {
    if (stickers.isEmpty()) {
        SheetMessage("Belum ada stiker", "Ambil dari tab WhatsApp, atau kirim dari menu stiker di papan ketik saat menulis catatan.")
        return
    }
    val sorted = stickers.sortedWith(compareByDescending<Sticker> { it.starred }.thenByDescending { it.usedAt })
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxSize(), contentPadding = GridPadding) {
        items(sorted, key = { it.key }) { s ->
            StickerCell(onClick = { onPick(s) }, starred = s.starred, onStar = { onStar(s.key, !s.starred) }) {
                StickerImage(s.key, animated = false, Modifier.fillMaxSize(), play = false)
            }
        }
    }
}

@Composable
private fun WhatsAppStickers(onPick: (Uri) -> Unit, onStar: (Uri) -> Unit, onPickFolder: () -> Unit) {
    val context = LocalContext.current
    val version by StickerFolder.version.collectAsStateWithLifecycle()
    val chosen = remember(version) { StickerFolder.current(context) }
    // Null = sedang membaca folder.
    val list by produceState<Result<List<StickerFolder.Item>>?>(null, version) {
        value = null
        value = withContext(Dispatchers.IO) { StickerFolder.list(context) }
    }
    val found = list?.getOrNull()
    when {
        chosen == null -> SheetMessage(
            "Ambil stiker WhatsApp",
            "Cukup sekali. Setelah pemilih folder terbuka, tekan \"Gunakan folder ini\" di folder WhatsApp Stickers.\n\n" +
                "Kalau yang terbuka folder lain, masuk ke Android › media › com.whatsapp › WhatsApp › Media › WhatsApp Stickers.",
            "Pilih folder", onPickFolder
        )
        list == null -> SheetMessage("Membaca stiker…", "")
        found == null -> SheetMessage("Folder tidak bisa dibaca", "Pilih ulang folder stikernya.", "Pilih folder", onPickFolder)
        found.isEmpty() -> SheetMessage("Tidak ada stiker di folder ini", "Pilih folder WhatsApp Stickers yang ada di dalam Media.", "Ganti folder", onPickFolder)
        else -> {
            // Bintang langsung menyala walau stikernya baru sedang disalin.
            var marked by remember { mutableStateOf(emptySet<Uri>()) }
            Column {
                LazyVerticalGrid(GridCells.Fixed(4), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(found, key = { it.uri.toString() }) { item ->
                        StickerCell(onClick = { onPick(item.uri) }, starred = item.uri in marked, onStar = {
                            if (item.uri !in marked) { marked = marked + item.uri; onStar(item.uri) }
                        }) { FolderThumb(item.uri) }
                    }
                }
                BarTextButton("Ganti folder", Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp), color = Nt.colors.secondaryLabel, onClick = onPickFolder)
            }
        }
    }
}

@Composable
private fun FolderThumb(uri: Uri) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(StickerFolder.cachedThumb(uri), uri) {
        value = StickerFolder.cachedThumb(uri) ?: withContext(Dispatchers.IO) { StickerFolder.thumb(context, uri) }
    }
    val b = bitmap
    if (b != null) Image(b, "Stiker WhatsApp", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    else Box(Modifier.fillMaxSize().clip(Nt.shape.medium).background(Nt.colors.fill))
}

@Composable
private fun StickerCell(onClick: () -> Unit, starred: Boolean, onStar: () -> Unit, image: @Composable () -> Unit) {
    val c = Nt.colors
    Box(Modifier.aspectRatio(1f).bounceClick(pressedScale = 0.9f, onLongClick = onStar, onClick = onClick)) {
        Box(Modifier.fillMaxSize().padding(10.dp)) { image() }
        Box(Modifier.align(Alignment.TopEnd).size(30.dp).bounceClick(pressedScale = 0.8f, onClick = onStar), contentAlignment = Alignment.Center) {
            Icon(
                if (starred) Icons.Filled.Star else Icons.Outlined.StarOutline,
                if (starred) "Berbintang" else "Beri bintang",
                tint = if (starred) c.yellow else c.tertiaryLabel, modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun SheetMessage(title: String, message: String, button: String? = null, onClick: () -> Unit = {}) {
    val c = Nt.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, fontSize = Nt.size.heading, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center)
        if (message.isNotEmpty()) Text(message, fontSize = Nt.size.callout, lineHeight = 21.sp, color = c.secondaryLabel, textAlign = TextAlign.Center)
        if (button != null) NtFilledButton(button, onClick = onClick, modifier = Modifier.padding(top = 8.dp))
    }
}
