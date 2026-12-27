package com.notara.app.ui

import com.notara.app.ui.kit.rowPaper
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
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Restore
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.NotaraRepository
import com.notara.app.data.Note
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.SwipeAction
import com.notara.app.ui.kit.SwipeRow
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider
import kotlinx.coroutines.delay

/** Sisa hari sebelum catatan di sampah dihapus permanen. */
fun trashDaysLeft(deletedAt: Long, now: Long = System.currentTimeMillis()): Int {
    val left = deletedAt + NotaraRepository.TRASH_DAYS * 86_400_000L - now
    return ((left + 86_399_999L) / 86_400_000L).toInt().coerceIn(0, NotaraRepository.TRASH_DAYS.toInt())
}

/** v2.8: Tempat sampah catatan. Ketuk untuk memulihkan atau menghapus permanen. */
@Composable
fun TrashScreen(vm: NotesViewModel, bottomPadding: Dp, onClose: () -> Unit) {
    val c = Nt.colors
    val notes by vm.trash.collectAsStateWithLifecycle()
    val extras by vm.extras.collectAsStateWithLifecycle()
    var purge by remember { mutableStateOf<Note?>(null) }
    var emptyAll by remember { mutableStateOf(false) }
    BackHandler { onClose() }
    LargeTitleScreen(
        title = "Tempat sampah",
        subtitle = if (notes.isEmpty()) null else "Dihapus permanen setelah ${NotaraRepository.TRASH_DAYS} hari",
                bottomPadding = bottomPadding,
        leading = { BackButton("Catatan", onClose) },
        trailing = { if (notes.isNotEmpty()) BarTextButton("Kosongkan", color = c.red) { emptyAll = true } }
    ) {
        if (notes.isEmpty()) item(key = "empty") {
            EmptyState("Sampahnya kosong", "Catatan yang dihapus bisa dipulihkan dari sini selama ${NotaraRepository.TRASH_DAYS} hari.")
        }
        itemsIndexed(notes, key = { _, n -> n.id }) { i, n ->
            TrashRow(
                title = n.title.ifBlank { "Tanpa judul" }, preview = if (extras === com.notara.app.data.EXTRAS_LOADING) "" else if (extras[n.id]?.locked == true) "Terkunci" else notePreview(n), deletedAt = n.deletedAt,
                modifier = Modifier.animateItem().then(if (i > 0) Modifier.topDivider(Nt.space.page) else Modifier),
                onRestore = { vm.restore(n) }, onPurge = { purge = n }
            )
        }
    }
    purge?.let { n ->
        NtAlert(
            title = "Hapus permanen?",
            message = "\"${n.title.ifBlank { "Tanpa judul" }}\" beserta foto, rekaman, dan coretannya tidak bisa dipulihkan lagi.",
            confirmText = "Hapus permanen", destructive = true,
            onConfirm = { vm.purge(n) }, onDismiss = { purge = null }
        )
    }
    if (emptyAll) {
        NtAlert(
            title = "Kosongkan Tempat sampah?",
            message = "${notes.size} catatan dihapus permanen dan tidak bisa dipulihkan lagi.",
            confirmText = "Kosongkan", destructive = true,
            onConfirm = { vm.emptyTrash() }, onDismiss = { emptyAll = false }
        )
    }
}

/** Satu catatan di sampah (juga dipakai sampah brankas). */
@Composable
fun TrashRow(title: String, preview: String, deletedAt: Long, modifier: Modifier, onRestore: () -> Unit, onPurge: () -> Unit) {
    val c = Nt.colors
    var menu by remember { mutableStateOf(false) }
    val left = trashDaysLeft(deletedAt)
    Box(modifier) {
        SwipeRow(
            startActions = listOf(SwipeAction("Pulihkan", Icons.Rounded.Restore, c.green, onRestore)),
            endActions = listOf(SwipeAction("Hapus", Icons.Rounded.DeleteForever, c.red, onPurge))
        ) {
            Row(
                Modifier.fillMaxWidth().background(rowPaper()).rowClick(onLongClick = { menu = true }) { menu = true }
                    .padding(horizontal = Nt.space.page, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = Nt.text.own, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(preview, fontSize = Nt.size.callout, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                Text(
                    if (left <= 0) "Hari ini" else "$left hari", fontSize = Nt.size.footnote,
                    color = if (left <= 3) c.orange else c.secondaryLabel, modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
        NtContextMenu(
            expanded = menu, onDismiss = { menu = false },
            actions = listOf(
                MenuAction("Pulihkan", Icons.Rounded.Restore, onClick = onRestore),
                MenuAction("Hapus permanen", Icons.Rounded.DeleteForever, destructive = true, onClick = onPurge)
            )
        )
    }
}

/** Pil "Dipindah ke Tempat sampah · Urungkan" di atas menu bawah, hilang sendiri. */
@Composable
fun UndoTrashPill(vm: NotesViewModel, modifier: Modifier = Modifier) {
    val c = Nt.colors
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
            Text("Dipindah ke Tempat sampah", fontSize = Nt.size.callout, color = c.label)
            Text(
                "Urungkan", fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = c.accent,
                modifier = Modifier.clip(CircleShape).bounceClick { last?.let { vm.restore(it) } }.padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
    }
}
