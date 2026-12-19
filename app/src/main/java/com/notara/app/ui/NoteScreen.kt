package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteText
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import com.notara.app.ui.ios.BarIconButton
import com.notara.app.ui.ios.BarTextButton
import com.notara.app.ui.ios.Hairline
import com.notara.app.ui.ios.InSheet
import com.notara.app.ui.ios.IosAlert
import com.notara.app.ui.ios.IosContextMenu
import com.notara.app.ui.ios.IosRow
import com.notara.app.ui.ios.IosSection
import com.notara.app.ui.ios.IosSwitch
import com.notara.app.ui.ios.MenuAction
import com.notara.app.ui.ios.SectionDivider
import com.notara.app.ui.ios.SheetHeader
import com.notara.app.ui.ios.bounceClick
import com.notara.app.ui.ios.rememberHaptics
import kotlin.random.Random

/**
 * Halaman satu catatan (v1.4), meniru Catatan iOS:
 * - Mode baca: markdown dirender, checklist bisa diketuk langsung.
 * - Ketuk isi = langsung menyunting di tempat; "Selesai" menyimpan.
 * - Bar format di atas keyboard (checklist, daftar, judul, tebal, dll).
 * - Lembar Info: kategori, folder, tag, sematkan, tanggal.
 * Simpan otomatis saat keluar; catatan kosong dibuang.
 */
@Composable
fun NoteScreen(
    noteId: Long,
    vm: NotesViewModel,
    onBack: () -> Unit,
    onPickPhoto: (Long) -> Unit = {},
    onTakePhoto: (Long) -> Unit = {},
    onSharePhoto: (NoteAttachment) -> Unit = {},
    onPickPhotoSystem: (Long) -> Unit = {},
    onRecordVoice: (Long) -> Unit = {}
) {
    val allNotes by vm.allNotes.collectAsStateWithLifecycle()
    val session = rememberSaveable { Random.nextLong() }
    var currentId by rememberSaveable { mutableLongStateOf(noteId) }
    val stored = allNotes?.firstOrNull { it.id == currentId }

    // Catatan lama yang belum termuat: tunggu sebentar.
    if (currentId != 0L && stored == null && allNotes == null) {
        Box(Modifier.fillMaxSize().background(Ios.colors.background))
        return
    }
    NoteEditorContent(
        initial = stored ?: Note(title = "", content = ""),
        isNew = currentId == 0L,
        noteId = currentId,
        vm = vm,
        session = session,
        onIdAssigned = { if (it != 0L) currentId = it },
        onBack = onBack,
        onPickPhoto = onPickPhoto,
        onTakePhoto = onTakePhoto,
        onSharePhoto = onSharePhoto,
        onPickPhotoSystem = onPickPhotoSystem,
        onRecordVoice = onRecordVoice
    )
}

/**
 * v1.9: teks editor disimpan di state layar hanya bila tidak terlalu panjang.
 * Catatan sangat panjang (mis. teks tempelan ratusan ribu huruf) dulu membuat
 * Android menolak menyimpan state saat aplikasi ke latar (crash). Isinya tetap
 * aman karena catatan disimpan ke database saat aplikasi masuk latar.
 */
private val EditorTextSaver = androidx.compose.runtime.saveable.Saver<TextFieldValue, Any>(
    save = { v -> if (v.text.length > 50_000) null else arrayListOf<Any>(v.text, v.selection.start, v.selection.end) },
    restore = { saved ->
        val l = saved as List<*>
        val text = l[0] as String
        TextFieldValue(text, TextRange((l[1] as Int).coerceIn(0, text.length), (l[2] as Int).coerceIn(0, text.length)))
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorContent(
    initial: Note,
    isNew: Boolean,
    noteId: Long,
    vm: NotesViewModel,
    session: Long,
    onIdAssigned: (Long) -> Unit,
    onBack: () -> Unit,
    onPickPhoto: (Long) -> Unit,
    onTakePhoto: (Long) -> Unit,
    onSharePhoto: (NoteAttachment) -> Unit,
    onPickPhotoSystem: (Long) -> Unit,
    onRecordVoice: (Long) -> Unit
) {
    val c = Ios.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current

    var editing by rememberSaveable { mutableStateOf(isNew) }
    var title by rememberSaveable(stateSaver = EditorTextSaver) { mutableStateOf(TextFieldValue(initial.title)) }
    var body by rememberSaveable(stateSaver = EditorTextSaver) { mutableStateOf(TextFieldValue(initial.content)) }
    var category by rememberSaveable { mutableStateOf(initial.category) }
    var folder by rememberSaveable { mutableStateOf(initial.folder) }
    var tags by rememberSaveable { mutableStateOf(initial.tags) }
    var pinned by rememberSaveable { mutableStateOf(initial.pinned) }
    var bodyFocused by remember { mutableStateOf(false) }

    var menu by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // v1.6: foto & tag
    var photoMenu by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var pendingPhotoDelete by remember { mutableStateOf<NoteAttachment?>(null) }
    val allAttachments by vm.attachments.collectAsStateWithLifecycle()
    val photos = remember(allAttachments, noteId) { if (noteId == 0L) emptyList() else allAttachments.filter { it.noteId == noteId } }
    val tagSuggestions by vm.allTags.collectAsStateWithLifecycle()
    // v2.0: rekaman suara.
    val allVoices by vm.voiceNotes.collectAsStateWithLifecycle()
    val voices = remember(allVoices, noteId) { if (noteId == 0L) emptyList() else allVoices.filter { it.noteId == noteId } }

    // Saat tidak menyunting, tampilan mengikuti data terbaru (mis. checklist diketuk).
    // v1.9: hanya bereaksi pada data baru, bukan saat "Selesai" diketuk; dulu isi
    // sempat kembali ke versi lama selama simpan belum selesai.
    LaunchedEffect(initial) {
        if (!editing && initial.id != 0L) {
            if (title.text != initial.title) title = TextFieldValue(initial.title)
            if (body.text != initial.content) body = TextFieldValue(initial.content)
            pinned = initial.pinned
        }
    }

    fun draft(): Note = initial.copy(
        title = title.text.trim(),
        content = body.text.trimEnd(),
        category = category.trim(),
        folder = folder.trim(),
        tags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(","),
        pinned = pinned
    )

    fun changed(): Boolean {
        val d = draft()
        return d.title != initial.title || d.content != initial.content ||
            d.category != initial.category || d.folder != initial.folder ||
            d.tags != initial.tags || d.pinned != initial.pinned || (initial.id == 0L && (d.title.isNotEmpty() || d.content.isNotEmpty()))
    }

    fun save() {
        if (changed()) vm.saveFromEditor(session, draft(), onIdAssigned)
    }

    fun finishEditing() {
        save()
        editing = false
        focusManager.clearFocus()
        haptics.success()
    }

    val latestSave by rememberUpdatedState(::save)
    // Simpan juga bila halaman ditutup dengan cara lain (mis. ganti tab).
    DisposableEffect(Unit) { onDispose { latestSave() } }
    // v1.9: simpan juga saat aplikasi masuk latar (tombol Home, ganti aplikasi),
    // agar tulisan tidak hilang bila HP menutup Notara dari latar.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { latestSave() }
    // v1.9: simpan otomatis 2 detik setelah berhenti mengetik. Catatan yang sedang
    // kosong tidak disimpan di sini (supaya tidak terhapus di tengah menulis).
    LaunchedEffect(title.text, body.text, editing) {
        if (!editing) return@LaunchedEffect
        kotlinx.coroutines.delay(2_000)
        val d = draft()
        if (d.title.isNotEmpty() || d.content.isNotEmpty()) latestSave()
    }

    fun leave() {
        save()
        onBack()
    }

    /** Pastikan catatan sudah tersimpan (punya id) lalu jalankan [action]. */
    fun withNoteId(action: (Long) -> Unit) {
        if (noteId != 0L) {
            save()
            action(noteId)
        } else {
            vm.ensureSaved(session, draft()) { id ->
                onIdAssigned(id)
                action(id)
            }
        }
    }

    /** Ubah isi checklist (mode baca) lalu simpan. */
    fun rewriteBody(transform: (String) -> String) {
        val next = transform(body.text)
        if (next != body.text) {
            body = TextFieldValue(next)
            if (!editing) save()
            haptics.tap()
        }
    }
    val progress = remember(body.text) { NoteText.checklistProgress(body.text) }
    BackHandler { leave() }

    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (isNew) runCatching { titleFocus.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        // Bar atas: kembali | bagikan, lainnya, Selesai.
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .bounceClick { leave() }
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = c.accent, modifier = Modifier.size(32.dp))
                Text("Catatan", color = c.accent, fontSize = 17.sp)
            }
            Spacer(Modifier.weight(1f))
            BarIconButton(Icons.Filled.Mic, "Rekam suara") { withNoteId(onRecordVoice) }
            Box {
                BarIconButton(Icons.Filled.AddPhotoAlternate, "Tambah foto") { photoMenu = true }
                IosContextMenu(
                    expanded = photoMenu,
                    onDismiss = { photoMenu = false },
                    actions = listOf(
                        MenuAction("Galeri HP", Icons.Filled.PhotoLibrary) { withNoteId(onPickPhoto) },
                        MenuAction("Ambil foto", Icons.Filled.PhotoCamera) { withNoteId(onTakePhoto) },
                        MenuAction("Pemilih foto sistem", Icons.Filled.Image) { withNoteId(onPickPhotoSystem) }
                    )
                )
            }
            BarIconButton(Icons.Filled.Share, "Bagikan") { shareNote(context, draft()) }
            Box {
                BarIconButton(Icons.Filled.MoreHoriz, "Lainnya") { menu = true }
                IosContextMenu(
                    expanded = menu,
                    onDismiss = { menu = false },
                    actions = listOf(
                        MenuAction("Info catatan", Icons.Filled.Info) { showInfo = true },
                        MenuAction(
                            if (pinned) "Lepas sematan" else "Sematkan",
                            if (pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin
                        ) {
                            pinned = !pinned
                            haptics.tap()
                            if (!editing) save()
                        },
                    ) + (if (progress.second > 0) listOf(
                        MenuAction("Hapus semua centang", Icons.Filled.CheckCircleOutline) {
                            rewriteBody { NoteText.uncheckAll(it) }
                        },
                        MenuAction("Pindah yang selesai ke bawah", Icons.Filled.Checklist) {
                            rewriteBody { NoteText.moveCheckedToBottom(it) }
                        }
                    ) else emptyList()) + listOf(
                        MenuAction("Hapus", Icons.Filled.Delete, destructive = true) { confirmDelete = true }
                    )
                )
            }
            AnimatedVisibility(editing, enter = fadeIn(), exit = fadeOut()) {
                BarTextButton("Selesai", bold = true) { finishEditing() }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Text(
                Fmt.capitalized(Fmt.fullDate(initial.updatedAt)) + " pukul " + Fmt.time(initial.updatedAt),
                fontSize = 13.sp,
                color = c.secondaryLabel,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            AnimatedContent(
                targetState = editing,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "noteMode"
            ) { isEditing ->
                if (isEditing) {
                    Column {
                        Box {
                            if (title.text.isEmpty()) {
                                Text("Judul", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.tertiaryLabel)
                            }
                            BasicTextField(
                                value = title,
                                onValueChange = { title = it.copy(text = it.text.replace("\n", "")) },
                                textStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, color = c.label),
                                cursorBrush = SolidColor(c.accent),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier.fillMaxWidth().focusRequester(titleFocus)
                            )
                        }
                        if (photos.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            AttachmentStrip(
                                photos,
                                onOpen = { viewerIndex = it },
                                onShare = onSharePhoto,
                                onDelete = { pendingPhotoDelete = it }
                            )
                        }
                        if (voices.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            VoiceStrip(voices, onDelete = { vm.deleteVoice(it) })
                        }
                        Spacer(Modifier.height(10.dp))
                        Box {
                            if (body.text.isEmpty()) {
                                Text(
                                    "Tulis sesuatu… (markdown: # judul, **tebal**, - [ ] checklist)",
                                    fontSize = 17.sp,
                                    color = c.tertiaryLabel
                                )
                            }
                            BasicTextField(
                                value = body,
                                onValueChange = { body = continueList(body, it) },
                                textStyle = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, color = c.label),
                                cursorBrush = SolidColor(c.accent),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 320.dp)
                                    .focusRequester(bodyFocus)
                                    .onFocusChanged { bodyFocused = it.isFocused }
                            )
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 400.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                editing = true
                                body = body.copy(selection = TextRange(body.text.length))
                            }
                    ) {
                        Text(
                            title.text.ifBlank { "Tanpa judul" },
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (title.text.isBlank()) c.tertiaryLabel else c.label
                        )
                        if (progress.second > 0) {
                            ChecklistProgress(progress.first, progress.second, Modifier.padding(top = 6.dp))
                        }
                        if (photos.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            AttachmentStrip(
                                photos,
                                onOpen = { viewerIndex = it },
                                onShare = onSharePhoto,
                                onDelete = { pendingPhotoDelete = it },
                                thumb = 110.dp
                            )
                        }
                        if (voices.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            VoiceStrip(voices, onDelete = { vm.deleteVoice(it) })
                        }
                        Spacer(Modifier.height(10.dp))
                        if (body.text.isBlank() && photos.isEmpty() && voices.isEmpty()) {
                            Text("Ketuk untuk menulis.", fontSize = 17.sp, color = c.tertiaryLabel)
                        } else if (body.text.isNotBlank()) {
                            MarkdownText(
                                markdown = body.text,
                                onToggleChecklist = { line, checked ->
                                    val stored = initial.copy(content = body.text)
                                    if (stored.id != 0L) {
                                        vm.toggleChecklist(stored, line, checked)
                                    }
                                    body = TextFieldValue(toggleChecklistLine(body.text, line, checked))
                                }
                            )
                        }
                        NoteMetaChips(category, folder, tags)
                        Spacer(Modifier.height(80.dp))
                    }
                }
            }
        }

        // Bar format di atas keyboard.
        AnimatedVisibility(
            visible = editing && bodyFocused,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            FormatBar(
                onAction = { action ->
                    haptics.tick()
                    body = applyFormat(body, action)
                }
            )
        }
        if (!editing) Spacer(Modifier.navigationBarsPadding())
    }

    if (showInfo) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showInfo = false; if (!editing) save() },
            sheetState = sheetState,
            containerColor = if (c.dark) c.cell else c.groupedBackground
        ) {
            InSheet {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(bottom = 24.dp)
                ) {
                    SheetHeader(
                        title = "Info catatan",
                        confirmText = "Selesai",
                        onCancel = { showInfo = false },
                        onConfirm = {
                            showInfo = false
                            if (!editing) save()
                        }
                    )
                    IosSection(header = "Pengelompokan") {
                        SheetTextRow("Kategori", category, "mis. Pribadi") { category = it }
                        SectionDivider()
                        SheetTextRow("Folder", folder, "mis. Kerja") { folder = it }
                    }
                    IosSection(
                        header = "Tag",
                        footer = "Ketik lalu tekan Enter atau koma. Ketuk tag untuk menghapus. Tag bisa dipakai sebagai filter di daftar catatan."
                    ) {
                        TagEditor(
                            tags = NoteText.parseTags(tags),
                            suggestions = tagSuggestions,
                            onChange = { tags = NoteText.joinTags(it) }
                        )
                    }
                    IosSection {
                        IosRow(
                            title = "Sematkan di atas",
                            icon = Icons.Filled.PushPin,
                            iconColor = c.orange,
                            trailing = { IosSwitch(pinned, { pinned = it }) }
                        )
                    }
                    IosSection(header = "Detail") {
                        IosRow("Dibuat", value = Fmt.mediumDate(initial.createdAt) + " " + Fmt.time(initial.createdAt))
                        SectionDivider()
                        IosRow("Diubah", value = Fmt.mediumDate(initial.updatedAt) + " " + Fmt.time(initial.updatedAt))
                        SectionDivider()
                        IosRow("Jumlah kata", value = wordCount(body.text).toString())
                        if (photos.isNotEmpty()) {
                            SectionDivider()
                            IosRow("Foto", value = photos.size.toString())
                        }
                        if (progress.second > 0) {
                            SectionDivider()
                            IosRow("Checklist", value = "${progress.first} dari ${progress.second} selesai")
                        }
                    }
                }
            }
        }
    }

    viewerIndex?.let { start ->
        PhotoViewerDialog(
            attachments = photos,
            startIndex = start,
            onDismiss = { viewerIndex = null },
            onShare = onSharePhoto,
            onDelete = { vm.deleteAttachment(it) }
        )
    }

    pendingPhotoDelete?.let { a ->
        IosAlert(
            title = "Hapus foto ini?",
            message = "Foto dihapus permanen dari catatan.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { vm.deleteAttachment(a) },
            onDismiss = { pendingPhotoDelete = null }
        )
    }

    if (confirmDelete) {
        IosAlert(
            title = "Hapus catatan ini?",
            message = "Catatan akan dihapus permanen.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = {
                // Kosongkan agar simpan-otomatis saat keluar tidak menulis ulang.
                val target = initial
                title = TextFieldValue("")
                body = TextFieldValue("")
                if (target.id != 0L) vm.delete(target)
                haptics.success()
                onBack()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

/** Progres checklist: "3 dari 5 selesai" + batang kecil. */
@Composable
private fun ChecklistProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val c = Ios.colors
    val fraction = if (total == 0) 0f else done.toFloat() / total
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.CheckCircleOutline,
            null,
            tint = if (done == total) c.green else c.secondaryLabel,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (done == total) "Semua selesai ($total)" else "$done dari $total selesai",
            fontSize = 14.sp,
            color = if (done == total) c.green else c.secondaryLabel
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .width(80.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(c.fill)
        ) {
            if (fraction > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0.05f, 1f))
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (done == total) c.green else c.accent)
                )
            }
        }
    }
}

private fun wordCount(text: String): Int =
    text.split(Regex("\\s+")).count { it.isNotBlank() && it != "-" && it != "[" && it != "]" }

@Composable
private fun NoteMetaChips(category: String, folder: String, tags: String) {
    val c = Ios.colors
    val chips = listOfNotNull(
        category.takeIf { it.isNotBlank() }?.let { "Kategori: $it" },
        folder.takeIf { it.isNotBlank() }?.let { "Folder: $it" }
    ) + tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { "#$it" }
    if (chips.isEmpty()) return
    Row(
        Modifier.padding(top = 20.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        chips.forEach {
            Text(
                it,
                fontSize = 13.sp,
                color = c.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.accent.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun SheetTextRow(label: String, value: String, placeholder: String, onChange: (String) -> Unit) {
    val c = Ios.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 17.sp, color = c.label, modifier = Modifier.width(96.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, fontSize = 17.sp, color = c.tertiaryLabel)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 17.sp, color = c.label),
                cursorBrush = SolidColor(c.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ------------------------------------------------------------ Bar format

enum class FormatAction(val icon: ImageVector, val label: String) {
    CHECKLIST(Icons.Filled.CheckCircleOutline, "Checklist"),
    BULLET(Icons.AutoMirrored.Filled.FormatListBulleted, "Daftar"),
    HEADING(Icons.Filled.Title, "Judul"),
    BOLD(Icons.Filled.FormatBold, "Tebal"),
    ITALIC(Icons.Filled.FormatItalic, "Miring"),
    STRIKE(Icons.Filled.FormatStrikethrough, "Coret"),
    QUOTE(Icons.Filled.FormatQuote, "Kutipan"),
    CODE(Icons.Filled.Code, "Kode")
}

@Composable
private fun FormatBar(onAction: (FormatAction) -> Unit) {
    val c = Ios.colors
    Column(Modifier.fillMaxWidth().background(c.bar)) {
        Hairline()
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FormatAction.entries.forEach { action ->
                BarIconButton(action.icon, action.label, tint = c.label) { onAction(action) }
            }
        }
    }
}

/** Terapkan format markdown ke teks/seleksi saat ini. */
fun applyFormat(value: TextFieldValue, action: FormatAction): TextFieldValue = when (action) {
    FormatAction.CHECKLIST -> toggleLinePrefix(value, "- [ ] ")
    FormatAction.BULLET -> toggleLinePrefix(value, "- ")
    FormatAction.HEADING -> toggleLinePrefix(value, "# ")
    FormatAction.QUOTE -> toggleLinePrefix(value, "> ")
    FormatAction.BOLD -> wrapSelection(value, "**")
    FormatAction.ITALIC -> wrapSelection(value, "*")
    FormatAction.STRIKE -> wrapSelection(value, "~~")
    FormatAction.CODE -> wrapSelection(value, "`")
}

private fun toggleLinePrefix(value: TextFieldValue, prefix: String): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0)).let {
        if (cursor == 0) 0 else if (it < 0) 0 else it + 1
    }
    val rest = text.substring(lineStart)
    // Hapus awalan daftar lain dulu agar tidak menumpuk.
    val known = listOf("- [ ] ", "- [x] ", "- [X] ", "- ", "# ", "## ", "### ", "> ")
    val existing = known.firstOrNull { rest.startsWith(it) }
    return if (existing == prefix || (prefix == "- [ ] " && existing != null && existing.startsWith("- ["))) {
        val newText = text.removeRange(lineStart, lineStart + existing.length)
        val shift = existing.length
        value.copy(text = newText, selection = TextRange((cursor - shift).coerceAtLeast(lineStart)))
    } else {
        val removed = existing?.length ?: 0
        val newText = text.substring(0, lineStart) + prefix + text.substring(lineStart + removed)
        // v1.9: kursor di awal baris yang sudah berawalan lebih panjang dulu menghasilkan
        // posisi negatif (crash). Kursor dijaga tetap di baris yang sama.
        val pos = ((cursor - removed).coerceAtLeast(lineStart) + prefix.length).coerceIn(0, newText.length)
        value.copy(text = newText, selection = TextRange(pos))
    }
}

private fun wrapSelection(value: TextFieldValue, mark: String): TextFieldValue {
    val text = value.text
    val start = value.selection.min.coerceIn(0, text.length)
    val end = value.selection.max.coerceIn(0, text.length)
    val newText = text.substring(0, start) + mark + text.substring(start, end) + mark + text.substring(end)
    return if (start == end) {
        value.copy(text = newText, selection = TextRange(start + mark.length))
    } else {
        value.copy(text = newText, selection = TextRange(start + mark.length, end + mark.length))
    }
}

/**
 * Enter di baris daftar/checklist otomatis melanjutkan daftar (ala iOS);
 * Enter di baris daftar kosong mengakhiri daftar.
 */
fun continueList(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val oldText = old.text
    val newText = new.text
    if (newText.length != oldText.length + 1) return new
    val cursor = new.selection.start
    if (cursor <= 0 || cursor > newText.length || newText[cursor - 1] != '\n') return new
    val lineEnd = cursor - 1
    val lineStart = newText.lastIndexOf('\n', lineEnd - 1).let { if (it < 0) 0 else it + 1 }
    if (lineStart > lineEnd) return new
    val line = newText.substring(lineStart, lineEnd)
    val prefix = when {
        line.startsWith("- [ ] ") || line.startsWith("- [x] ") || line.startsWith("- [X] ") -> "- [ ] "
        line.startsWith("- ") -> "- "
        line.startsWith("* ") -> "* "
        else -> return new
    }
    val content = line.removePrefix(line.take(if (prefix == "- [ ] ") 6 else prefix.length))
    return if (content.isBlank()) {
        // Baris daftar kosong + Enter: hapus awalan, keluar dari daftar.
        val t = newText.substring(0, lineStart) + newText.substring(cursor)
        TextFieldValue(t, TextRange(lineStart))
    } else {
        val t = newText.substring(0, cursor) + prefix + newText.substring(cursor)
        TextFieldValue(t, TextRange(cursor + prefix.length))
    }
}
