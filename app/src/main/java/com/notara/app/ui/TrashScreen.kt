package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Note
import com.notara.app.data.NotaraRepository
import com.notara.app.ui.ios.BackButton
import com.notara.app.ui.ios.BarTextButton
import com.notara.app.ui.ios.EmptyState
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.IosContextMenu
import com.notara.app.ui.ios.LargeTitleScreen
import com.notara.app.ui.ios.MenuAction
import com.notara.app.ui.ios.SwipeAction
import com.notara.app.ui.ios.SwipeRow
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.cellColor
import com.notara.app.ui.ios.groupedCell
import com.notara.app.ui.ios.rowClick
import kotlinx.coroutines.delay

/** Sisa hari sebelum catatan di sampah dihapus permanen. */
fun trashDaysLeft(deletedAt: Long, now: Long = System.currentTimeMillis()): Int {
    val left = deletedAt + NotaraRepository.TRASH_DAYS * 86_400_000L - now
    return ((left + 86_399_999L) / 86_400_000L).toInt().coerceIn(0, NotaraRepository.TRASH_DAYS.toInt())
}

/** v2.8: Tempat sampah catatan. Ketuk untuk memulihkan atau menghapus permanen. */
@Composable
fun TrashScreen(vm: NotesViewModel, bottomPadding: Dp, onClose: () -> Unit) {
    val c = Ios.colors
    val notes by vm.trash.collectAsStateWithLifecycle()
    var purge by remember { mutableStateOf<Note?>(null) }
    var emptyAll by remember { mutableStateOf(false) }
    BackHandler { onClose() }
    LargeTitleScreen(
        title = "Tempat sampah",
        subtitle = if (notes.isEmpty()) null else "Dihapus permanen setelah ${NotaraRepository.TRASH_DAYS} hari",
        plant = SectionPlant.NOTES,
        bottomPadding = bottomPadding,
        leading = { BackButton("Catatan", onClose) },
        trailing = { if (notes.isNotEmpty()) BarTextButton("Kosongkan", color = c.red) { emptyAll = true } }
    ) {
        if (notes.isEmpty()) item(key = "empty") {
            EmptyState("Sampahnya kosong", "Catatan yang dihapus bisa dibalikin dari sini selama ${NotaraRepository.TRASH_DAYS} hari.")
        }
        itemsIndexed(notes, key = { _, n -> n.id }) { i, n ->
            TrashRow(
                title = n.title.ifBlank { "Tanpa judul" }, preview = notePreview(n), deletedAt = n.deletedAt,
                modifier = Modifier.animateItem().groupedCell(i, notes.size),
                onRestore = { vm.restore(n) }, onPurge = { purge = n }
            )
        }
    }
    purge?.let { n ->
        IosAlert(
            title = "Hapus permanen?",
            message = "\"${n.title.ifBlank { "Tanpa judul" }}\" beserta foto, rekaman, dan coretannya tidak bisa dibalikin lagi.",
            confirmText = "Hapus", destructive = true,
            onConfirm = { vm.purge(n) }, onDismiss = { purge = null }
        )
    }
    if (emptyAll) {
        IosAlert(
            title = "Kosongkan Tempat sampah?",
            message = "${notes.size} catatan dihapus permanen dan tidak bisa dibalikin lagi.",
            confirmText = "Kosongkan", destructive = true,
            onConfirm = { vm.emptyTrash() }, onDismiss = { emptyAll = false }
        )
    }
}

/** Satu catatan di sampah (juga dipakai sampah brankas). */
@Composable
fun TrashRow(title: String, preview: String, deletedAt: Long, modifier: Modifier, onRestore: () -> Unit, onPurge: () -> Unit) {
    val c = Ios.colors
    var menu by remember { mutableStateOf(false) }
    val left = trashDaysLeft(deletedAt)
    Box(modifier) {
        SwipeRow(
            startActions = listOf(SwipeAction("Pulihkan", Icons.Filled.Restore, c.green, onRestore)),
            endActions = listOf(SwipeAction("Hapus", Icons.Filled.DeleteForever, c.red, onPurge))
        ) {
            Row(
                Modifier.fillMaxWidth().background(cellColor()).rowClick(onLongClick = { menu = true }) { menu = true }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(preview, fontSize = 15.sp, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                Text(
                    if (left <= 0) "Hari ini" else "$left hari", fontSize = 13.sp,
                    color = if (left <= 3) c.orange else c.secondaryLabel, modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
        IosContextMenu(
            expanded = menu, onDismiss = { menu = false },
            actions = listOf(
                MenuAction("Pulihkan", Icons.Filled.Restore, onClick = onRestore),
                MenuAction("Hapus permanen", Icons.Filled.DeleteForever, destructive = true, onClick = onPurge)
            )
        )
    }
}

/** Pil "Dipindah ke Tempat sampah · Urungkan" di atas menu bawah, hilang sendiri. */
@Composable
fun UndoTrashPill(vm: NotesViewModel, modifier: Modifier = Modifier) {
    val c = Ios.colors
    val note by vm.justTrashed.collectAsStateWithLifecycle()
    // Isi pil dipertahankan selama animasi menghilang.
    var last by remember { mutableStateOf<Note?>(null) }
    LaunchedEffect(note) {
        val n = note ?: return@LaunchedEffect
        last = n
        delay(6_000)
        if (vm.justTrashed.value === n) vm.justTrashed.value = null
    }
    AnimatedVisibility(note != null, modifier, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
        Row(
            Modifier.shadow(10.dp, CircleShape).clip(CircleShape).background(c.elevated).padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Dipindah ke Tempat sampah", fontSize = 15.sp, color = c.label)
            Text(
                "Urungkan", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.accent,
                modifier = Modifier.clip(CircleShape).bounceClick { last?.let { vm.restore(it) } }.padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
    }
}
