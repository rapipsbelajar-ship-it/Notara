package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.notara.app.data.NoteAttachment
import com.notara.app.media.AttachmentStore
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.bounceClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * v1.6: foto di catatan (baris gambar kecil, penampil layar penuh dengan
 * cubit untuk zoom) dan editor tag berbentuk chip.
 */

/** Gambar lampiran yang didekripsi di latar; tampil abu-abu saat memuat. */
@Composable
fun AttachmentImage(
    attachment: NoteAttachment,
    maxSidePx: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(
        initialValue = AttachmentStore.cached(attachment.fileName, maxSidePx),
        attachment.fileName,
        maxSidePx
    ) {
        // v1.9: state produceState tidak ikut diganti saat foto berganti, jadi isi
        // selalu dimuat ulang untuk foto yang sekarang (dulu foto lama tetap tampil).
        val cached = AttachmentStore.cached(attachment.fileName, maxSidePx)
        value = cached
        if (cached == null) {
            value = withContext(Dispatchers.IO) { AttachmentStore.loadBitmap(context, attachment.fileName, maxSidePx) }
        }
    }
    val b = bitmap
    if (b != null) {
        Image(b, contentDescription = "Foto", contentScale = contentScale, modifier = modifier)
    } else {
        Box(modifier.background(Nt.colors.fill), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.BrokenImage, null, tint = Nt.colors.tertiaryLabel, modifier = Modifier.size(22.dp))
        }
    }
}

/** Baris foto kecil di halaman catatan. */
@Composable
fun AttachmentStrip(
    attachments: List<NoteAttachment>,
    onOpen: (Int) -> Unit,
    onShare: (NoteAttachment) -> Unit,
    onDelete: (NoteAttachment) -> Unit,
    modifier: Modifier = Modifier,
    thumb: Dp = 96.dp
) {
    if (attachments.isEmpty()) return
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        attachments.forEachIndexed { index, a ->
            androidx.compose.runtime.key(a.id) {
            var menu by remember(a.id) { mutableStateOf(false) }
            Box {
                AttachmentImage(
                    a,
                    maxSidePx = 320,
                    modifier = Modifier
                        .size(thumb)
                        .clip(Nt.shape.small)
                        .bounceClick(pressedScale = 0.95f, onLongClick = { menu = true }) { onOpen(index) }
                )
                NtContextMenu(
                    expanded = menu,
                    onDismiss = { menu = false },
                    actions = listOf(
                        MenuAction("Bagikan", Icons.Rounded.Share) { onShare(a) },
                        MenuAction("Hapus foto", Icons.Rounded.Delete, destructive = true) { onDelete(a) }
                    )
                )
            }
            }
        }
    }
}

/** Penampil foto layar penuh: geser kiri/kanan lewat tombol, cubit untuk zoom, ketuk dua kali untuk reset. */
@Composable
fun PhotoViewerDialog(
    attachments: List<NoteAttachment>,
    startIndex: Int,
    onDismiss: () -> Unit,
    onShare: (NoteAttachment) -> Unit,
    onDelete: (NoteAttachment) -> Unit
) {
    if (attachments.isEmpty()) {
        // v1.9: tutup lewat efek, bukan langsung di tengah penyusunan layar.
        val latest by androidx.compose.runtime.rememberUpdatedState(onDismiss)
        LaunchedEffect(Unit) { latest() }
        return
    }
    var index by remember { mutableIntStateOf(startIndex.coerceIn(0, attachments.size - 1)) }
    val current = attachments[index.coerceIn(0, attachments.size - 1)]
    var scale by remember(current.id) { mutableFloatStateOf(1f) }
    var offset by remember(current.id) { mutableStateOf(Offset.Zero) }
    var confirmDelete by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val maxSide = remember {
        val dm = context.resources.displayMetrics
        maxOf(dm.widthPixels, dm.heightPixels).coerceAtMost(2048)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AttachmentImage(
                current,
                maxSidePx = maxSide,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(current.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offset = if (scale <= 1f) Offset.Zero else offset + pan
                        }
                    }
                    .pointerInput(current.id) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale > 1f) 1f else 2.5f
                            offset = Offset.Zero
                        })
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewerButton(Icons.Rounded.Close, "Tutup", onDismiss)
                Spacer(Modifier.weight(1f))
                if (attachments.size > 1) {
                    Text("${index + 1} dari ${attachments.size}", color = Color.White, fontSize = Nt.size.callout)
                    Spacer(Modifier.weight(1f))
                }
                ViewerButton(Icons.Rounded.Share, "Bagikan") { onShare(current) }
                Spacer(Modifier.width(4.dp))
                ViewerButton(Icons.Rounded.Delete, "Hapus") { confirmDelete = true }
            }

            if (attachments.size > 1) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    ViewerButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Sebelumnya") {
                        index = (index - 1 + attachments.size) % attachments.size
                    }
                    ViewerButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Berikutnya") {
                        index = (index + 1) % attachments.size
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        NtAlert(
            title = "Hapus foto ini?",
            message = "Foto dihapus permanen dari catatan.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = {
                onDelete(current)
                if (attachments.size <= 1) onDismiss() else index = index.coerceAtMost(attachments.size - 2)
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun ViewerButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .bounceClick(pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

// ------------------------------------------------------------ Editor tag

/**
 * Tag sebagai chip: ketuk × untuk menghapus, ketik lalu Enter/koma untuk
 * menambah, atau ketuk saran dari tag yang pernah dipakai.
 */
@Composable
fun TagEditor(
    tags: List<String>,
    suggestions: List<String>,
    onChange: (List<String>) -> Unit
) {
    val c = Nt.colors
    var input by remember { mutableStateOf("") }

    fun commit(text: String) {
        val parts = com.notara.app.data.NoteText.parseTags(text)
        if (parts.isNotEmpty()) onChange(com.notara.app.data.NoteText.parseTags((tags + parts).joinToString(",")))
        input = ""
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (tags.isNotEmpty()) {
            FlowChips {
                tags.forEach { tag ->
                    Row(
                        Modifier
                            .clip(Nt.shape.small)
                            .background(c.accent.copy(alpha = 0.14f))
                            .bounceClick { onChange(tags - tag) }
                            .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("#$tag", fontSize = Nt.size.callout, color = c.accent)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.Close, "Hapus tag $tag", tint = c.accent, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            if (input.isEmpty()) Text("Tambah tag…", fontSize = Nt.size.body, color = c.tertiaryLabel)
            BasicTextField(
                value = input,
                onValueChange = { v ->
                    if (v.contains(',') || v.contains('\n')) commit(v) else input = v.take(30)
                },
                singleLine = true,
                textStyle = TextStyle(fontSize = Nt.size.body, color = c.label),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit(input) }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        val lower = tags.map { it.lowercase() }.toSet()
        val shown = suggestions
            .filter { it.lowercase() !in lower }
            .filter { input.isBlank() || it.contains(input.trim().removePrefix("#"), ignoreCase = true) }
            .take(12)
        if (shown.isNotEmpty()) {
            Spacer(Modifier.size(6.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                shown.forEach { s ->
                    Text(
                        "+ #$s",
                        fontSize = Nt.size.small,
                        color = c.secondaryLabel,
                        modifier = Modifier
                            .clip(Nt.shape.small)
                            .background(c.fill)
                            .bounceClick { onChange(tags + s); input = "" }
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/** Baris chip yang turun ke baris baru bila penuh. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FlowChips(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) { content() }
}
