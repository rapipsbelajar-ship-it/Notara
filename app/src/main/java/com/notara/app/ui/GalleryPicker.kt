package com.notara.app.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.notara.app.media.DeviceGallery
import com.notara.app.ui.ios.BarTextButton
import com.notara.app.ui.ios.EmptyState
import com.notara.app.ui.ios.Hairline
import com.notara.app.ui.ios.bounceClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_SELECTION = 10

/**
 * v1.6.2: galeri di dalam Notara. Membaca foto dari penyimpanan internal HP
 * (butuh izin foto). Ketuk untuk memilih (maks 10), lalu Tambah.
 */
@Composable
fun DeviceGalleryDialog(
    partialAccess: Boolean,
    onDismiss: () -> Unit,
    onPicked: (List<Uri>) -> Unit,
    onRequestMore: () -> Unit,
    onUseSystemPicker: () -> Unit,
    // v1.8: scan struk memakai galeri yang sama dengan satu foto saja.
    maxSelection: Int = MAX_SELECTION,
    title: String = "Galeri HP",
    confirmText: String = "Tambah"
) {
    val c = Ios.colors
    val context = LocalContext.current
    val photos by produceState<List<DeviceGallery.Photo>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { DeviceGallery.query(context) }.getOrDefault(emptyList()) }
    }
    val selected = remember { mutableStateListOf<Long>() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(Modifier.fillMaxSize().background(c.background)) {
            Column(Modifier.background(c.bar).statusBarsPadding()) {
                Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp)) {
                    BarTextButton("Batal", Modifier.align(Alignment.CenterStart), onClick = onDismiss)
                    Text(
                        if (selected.isEmpty() || maxSelection == 1) title else "${selected.size} dipilih",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    BarTextButton(
                        confirmText,
                        Modifier.align(Alignment.CenterEnd),
                        bold = true,
                        enabled = selected.isNotEmpty()
                    ) {
                        val list = photos.orEmpty()
                        onPicked(selected.mapNotNull { id -> list.firstOrNull { it.id == id }?.uri })
                    }
                }
                Hairline()
            }

            if (partialAccess) {
                Text(
                    "Notara hanya diizinkan melihat foto tertentu. Ketuk di sini untuk memilih foto lain.",
                    fontSize = 13.sp,
                    color = c.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bounceClick(onClick = onRequestMore)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            val list = photos
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    list == null -> Text(
                        "Memuat foto…",
                        color = c.secondaryLabel,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    list.isEmpty() -> EmptyState(
                        Icons.Filled.PhotoLibrary,
                        "Tidak ada foto",
                        "Notara tidak menemukan foto di penyimpanan HP. Coba pemilih foto sistem di bawah.",
                        Modifier.align(Alignment.Center)
                    )
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(104.dp),
                        contentPadding = PaddingValues(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(list, key = { it.id }) { photo ->
                            val index = selected.indexOf(photo.id)
                            GalleryCell(
                                photo = photo,
                                selectedNumber = if (index >= 0) index + 1 else 0,
                                onClick = {
                                    if (index >= 0) selected.remove(photo.id)
                                    else if (selected.size < maxSelection) selected.add(photo.id)
                                    else if (maxSelection == 1) { selected.clear(); selected.add(photo.id) }
                                }
                            )
                        }
                    }
                }
            }

            Column(Modifier.background(c.bar).navigationBarsPadding()) {
                Hairline()
                Text(
                    "Pakai pemilih foto sistem",
                    color = c.accent,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .bounceClick(onClick = onUseSystemPicker)
                        .padding(vertical = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun GalleryCell(photo: DeviceGallery.Photo, selectedNumber: Int, onClick: () -> Unit) {
    val c = Ios.colors
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(DeviceGallery.cachedThumb(photo.id), photo.id) {
        if (value == null) value = withContext(Dispatchers.IO) { DeviceGallery.thumbnail(context, photo) }
    }
    Box(
        Modifier
            .aspectRatio(1f)
            .background(c.fill)
            .bounceClick(pressedScale = 0.96f, onClick = onClick)
    ) {
        bitmap?.let {
            Image(it, contentDescription = "Foto", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (selectedNumber > 0) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selectedNumber > 0) c.accent else Color.Black.copy(alpha = 0.2f))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selectedNumber > 0) {
                Text("$selectedNumber", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

