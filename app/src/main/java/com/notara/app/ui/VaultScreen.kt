package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.groupedCell
import com.notara.app.ui.kit.rememberHaptics
import android.widget.Toast

private const val SECRET_PIN_LENGTH = 6

/**
 * v2.0: brankas catatan rahasia. Terbuka hanya dengan PIN rahasia sendiri
 * (terpisah dari PIN aplikasi) dan otomatis tertutup saat layar ini ditinggal
 * atau aplikasi masuk latar.
 */
@Composable
fun VaultScreen(vm: VaultViewModel, onClose: () -> Unit) {
    val c = Nt.colors
    val open by vm.isOpen.collectAsStateWithLifecycle()
    val setUp by vm.setUp.collectAsStateWithLifecycle()

    // Tutup brankas saat layar ini ditinggal.
    DisposableEffect(Unit) { onDispose { vm.close() } }
    // Isi brankas tidak bisa di-screenshot/direkam (walau PIN aplikasi tidak aktif).
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        runCatching { window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
        onDispose {
            val appPin = runCatching { com.notara.app.data.Preferences(context).hasPin }.getOrDefault(false)
            if (!appPin) runCatching { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
        }
    }

    Box(Modifier.fillMaxSize().background(c.groupedBackground)) {
        when {
            !setUp -> VaultSetup(vm, onClose)
            !open -> VaultUnlock(vm, onClose)
            else -> VaultContent(vm, onClose)
        }
    }
}

@Composable
private fun VaultTopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.clip(Nt.shape.small).bounceClick { onBack() }.padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, tint = c.accent, modifier = Modifier.size(32.dp))
            Text(title, color = c.accent, fontSize = Nt.size.body)
        }
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun VaultSetup(vm: VaultViewModel, onClose: () -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    var first by rememberSaveable { mutableStateOf<String?>(null) }
    var reset by remember { mutableIntStateOf(0) }
    var shake by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val haptics = rememberHaptics()
    BackHandler { onClose() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        VaultTopBar("Kembali", onClose)
        Spacer(Modifier.weight(1f))
        PinEntryPage(
            title = if (first == null) "Buat PIN rahasia" else "Ulangi PIN rahasia",
            subtitle = if (first == null) "6 angka, BERBEDA dari PIN aplikasi. Kalau lupa, isi brankas tidak bisa dibuka lagi." else null,
            length = SECRET_PIN_LENGTH,
            resetKey = reset,
            shakeKey = shake,
            busy = busy,
            enabled = true,
            message = message,
            topIcon = Icons.Rounded.Lock,
            onComplete = { pin ->
                val f = first
                if (f == null) {
                    first = pin
                    message = null
                    reset++
                } else if (f == pin) {
                    vm.create(pin) { haptics.success() }
                } else {
                    first = null
                    message = "PIN tidak sama, ulangi dari awal"
                    shake++
                    reset++
                    haptics.error()
                }
            }
        )
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun VaultUnlock(vm: VaultViewModel, onClose: () -> Unit) {
    val c = Nt.colors
    val busy by vm.busy.collectAsStateWithLifecycle()
    var reset by remember { mutableIntStateOf(0) }
    var shake by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var forgot by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    BackHandler { onClose() }
    LaunchedEffect(Unit) {
        val until = vm.lockedUntil()
        if (until > System.currentTimeMillis()) message = "Terlalu banyak salah. Coba lagi pukul ${Fmt.time(until)}"
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        VaultTopBar("Kembali", onClose)
        Spacer(Modifier.weight(1f))
        PinEntryPage(
            title = "Catatan rahasia",
            subtitle = "Masukkan PIN rahasia",
            length = SECRET_PIN_LENGTH,
            resetKey = reset,
            shakeKey = shake,
            busy = busy,
            enabled = true,
            message = message,
            topIcon = Icons.Rounded.Lock,
            onComplete = { pin ->
                vm.unlock(pin) { ok ->
                    if (ok) {
                        haptics.success()
                    } else {
                        val until = vm.lockedUntil()
                        message = if (until > System.currentTimeMillis()) "Terlalu banyak salah. Coba lagi pukul ${Fmt.time(until)}" else "PIN salah"
                        shake++
                        reset++
                        haptics.error()
                    }
                }
            },
            footer = { BarTextButton("Lupa PIN rahasia?", color = c.secondaryLabel) { forgot = true } }
        )
        Spacer(Modifier.weight(1f))
    }
    if (forgot) {
        NtAlert(
            title = "Hapus brankas?",
            message = "PIN rahasia tidak bisa dipulihkan. Brankas bisa dibuat ulang, tapi SEMUA catatan rahasia di dalamnya dihapus permanen.",
            confirmText = "Hapus semua",
            destructive = true,
            onConfirm = { forgot = false; vm.reset { } },
            onDismiss = { forgot = false }
        )
    }
}

@Composable
private fun VaultContent(vm: VaultViewModel, onClose: () -> Unit) {
    val c = Nt.colors
    val context = LocalContext.current
    val notesOrNull by vm.notes.collectAsStateWithLifecycle()
    val shortcut by vm.shortcut.collectAsStateWithLifecycle()
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    var menu by remember { mutableStateOf(false) }
    var changePin by remember { mutableStateOf(false) }

    // v2.8: sampah brankas, terpisah dari Tempat sampah biasa karena isinya terkunci PIN rahasia.
    var trashOpen by rememberSaveable { mutableStateOf(false) }
    var purge by remember { mutableStateOf<OpenSecret?>(null) }
    val trashed = notesOrNull.orEmpty().filter { it.note.deletedAt > 0L }.sortedByDescending { it.note.deletedAt }

    val editing = editingId?.let { id -> if (id == 0L) null else notesOrNull?.firstOrNull { it.note.id == id } }
    if (editingId != null && (editingId == 0L || editing != null)) {
        androidx.compose.runtime.key(editingId) {
            val session = rememberSaveable { kotlin.random.Random.nextLong() }
            val id = editingId ?: 0L
            SecretEditor(
                existing = editing,
                onSave = { title, body -> vm.save(session, id, title, body) },
                onDone = { title, body, changed ->
                    if (title.isBlank() && body.isBlank()) vm.deleteSession(session, id, keep = id != 0L)
                    else if (changed) vm.save(session, id, title, body)
                    editingId = null
                },
                onDelete = { vm.deleteSession(session, id); editingId = null }
            )
        }
        return
    }
    if (changePin) {
        ChangeSecretPin(vm, onDone = { ok ->
            changePin = false
            Toast.makeText(context, if (ok) "PIN rahasia diganti" else "PIN rahasia gagal diganti", Toast.LENGTH_SHORT).show()
        })
        return
    }

    if (trashOpen) {
        BackHandler { trashOpen = false }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            VaultTopBar("Catatan rahasia", { trashOpen = false })
            Text(
                "Sampah brankas", fontSize = Nt.size.hero, fontWeight = FontWeight.Bold, color = c.label,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (trashed.isEmpty()) EmptyState("Sampahnya kosong", "Catatan rahasia yang dihapus bisa dibalikin dari sini selama 30 hari.")
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 32.dp)) {
                itemsIndexed(trashed, key = { _, n -> n.note.id }) { i, n ->
                    TrashRow(
                        n.title.ifBlank { "Tanpa judul" }, com.notara.app.data.RichText.plain(n.body), n.note.deletedAt,
                        Modifier.groupedCell(i, trashed.size), onRestore = { vm.restore(n.note) }, onPurge = { purge = n }
                    )
                }
            }
        }
        purge?.let { n ->
            NtAlert(
                title = "Hapus permanen?", message = "\"${n.title.ifBlank { "Tanpa judul" }}\" tidak bisa dibalikin lagi.",
                confirmText = "Hapus", destructive = true, onConfirm = { vm.delete(n.note) }, onDismiss = { purge = null }
            )
        }
        return
    }

    BackHandler { onClose() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        VaultTopBar("Tutup", onClose) {
            BarIconButton(Icons.Rounded.Add, "Catatan rahasia baru") { editingId = 0L }
            Box {
                BarIconButton(Icons.Rounded.MoreHoriz, "Lainnya") { menu = true }
                NtContextMenu(
                    expanded = menu,
                    onDismiss = { menu = false },
                    actions = listOf(
                        MenuAction(
                            if (shortcut) "Sembunyikan pintasan di Catatan" else "Tampilkan pintasan di Catatan",
                            if (shortcut) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility
                        ) { vm.setShortcut(!shortcut) },
                        MenuAction("Sampah brankas (${trashed.size})", Icons.Rounded.Delete) { trashOpen = true },
                        MenuAction("Ganti PIN rahasia", Icons.Rounded.Password) { changePin = true },
                        MenuAction("Kunci brankas", Icons.Rounded.Lock) { vm.close() }
                    )
                )
            }
        }
        Text(
            "Catatan rahasia",
            fontSize = Nt.size.hero, fontWeight = FontWeight.Bold, color = c.label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        Text(
            "Terkunci PIN rahasia dan dienkripsi lagi di HP ini. Tidak ikut pencarian, widget, atau sinkron laptop.",
            fontSize = Nt.size.footnote, color = c.secondaryLabel,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        val notes = notesOrNull?.filter { it.note.deletedAt == 0L }
        if (notes != null && notes.isEmpty()) {
            EmptyState("Brankas kosong", "Ketuk + untuk menulis catatan rahasia pertama.")
        }
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 12.dp, bottom = 32.dp)) {
            val list = notes.orEmpty()
            itemsIndexed(list, key = { _, n -> n.note.id }) { i, n ->
                Column(
                    Modifier
                        .groupedCell(i, list.size)
                        .bounceClick(pressedScale = 0.98f) { editingId = n.note.id }
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                        .fillMaxWidth()
                ) {
                    Text(n.title.ifBlank { "Tanpa judul" }, fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        Fmt.noteDate(n.note.updatedAt) + (if (n.body.isNotBlank()) "  " + com.notara.app.data.RichText.plain(n.body).trim().replace('\n', ' ') else ""),
                        fontSize = Nt.size.small, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SecretEditor(
    existing: OpenSecret?,
    onSave: (String, String) -> Unit,
    onDone: (String, String, Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val c = Nt.colors
    var title by rememberSaveable { mutableStateOf(existing?.title ?: "") }
    // v2.8: tulisannya juga langsung jadi. Isi rahasia tidak dititipkan ke papan klip format.
    val editor = rememberSaveable(saver = NoteEditorState.Saver) { NoteEditorState(existing?.body ?: "", private = true) }
    val firstRich = remember { editor.rich }
    var confirmDelete by remember { mutableStateOf(false) }
    var changed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(editor.rich) { if (editor.rich !== firstRich) changed = true }
    var finished by remember { mutableStateOf(false) }
    fun finish() {
        if (finished) return
        finished = true
        onDone(title.trim(), editor.markdown().take(100_000), changed || editor.rich !== firstRich)
    }
    BackHandler { finish() }
    // Simpan otomatis 1 detik setelah berhenti mengetik (brankas bisa tertutup paksa
    // saat aplikasi ke latar, dan kuncinya ikut dibuang).
    LaunchedEffect(title, editor.rich, changed) {
        if (!changed) return@LaunchedEffect
        kotlinx.coroutines.delay(1_000)
        if (title.isNotBlank() || !editor.isEmpty) onSave(title.trim(), editor.markdown().take(100_000))
    }
    DisposableEffect(Unit) { onDispose { finish() } }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().imePadding()) {
        VaultTopBar("Rahasia", { finish() }) {
            UndoButtons(editor, visible = editor.canUndo || editor.canRedo) { }
            if (existing != null) BarIconButton(Icons.Rounded.Delete, "Hapus", tint = c.red) { confirmDelete = true }
            BarTextButton("Selesai", bold = true) { finish() }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Box {
                if (title.isEmpty()) Text("Judul", fontSize = Nt.size.display, fontWeight = FontWeight.Bold, color = c.tertiaryLabel)
                BasicTextField(
                    value = title,
                    onValueChange = { title = it.replace("\n", "").take(200); changed = true },
                    textStyle = TextStyle(fontSize = Nt.size.display, fontWeight = FontWeight.Bold, color = c.label),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(10.dp))
            RichTextBox(editor, "Tulis rahasiamu…", 320.dp)
            Spacer(Modifier.height(40.dp))
        }
        NoteToolbar(editor, formatOnly = true, onCommand = {}, modifier = Modifier.navigationBarsPadding())
    }
    if (confirmDelete && existing != null) {
        NtAlert(
            title = "Hapus catatan rahasia?",
            message = "Masuk ke sampah brankas dan bisa dibalikin dalam 30 hari.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { confirmDelete = false; finished = true; onDelete() },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun ChangeSecretPin(vm: VaultViewModel, onDone: (Boolean) -> Unit) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    var first by remember { mutableStateOf<String?>(null) }
    var reset by remember { mutableIntStateOf(0) }
    var shake by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = !busy) { onDone(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        VaultTopBar("Batal", { if (!busy) onDone(false) })
        Spacer(Modifier.weight(1f))
        PinEntryPage(
            title = if (first == null) "PIN rahasia baru" else "Ulangi PIN baru",
            subtitle = if (first == null) "Semua catatan rahasia akan dikunci ulang dengan PIN ini." else null,
            length = SECRET_PIN_LENGTH,
            resetKey = reset,
            shakeKey = shake,
            busy = busy,
            enabled = true,
            message = message,
            topIcon = Icons.Rounded.LockReset,
            onComplete = { pin ->
                val f = first
                if (f == null) {
                    first = pin; message = null; reset++
                } else if (f == pin) {
                    vm.changePin(pin, onDone)
                } else {
                    first = null; message = "PIN tidak sama, ulangi"; shake++; reset++
                }
            }
        )
        Spacer(Modifier.weight(1f))
    }
}
