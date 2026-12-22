package com.notara.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFormat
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
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.InkDoc
import com.notara.app.data.InkSticker
import com.notara.app.data.LineKind
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteTemplate
import com.notara.app.data.NoteText
import com.notara.app.data.RichStyle
import com.notara.app.data.Sticker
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
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Halaman satu catatan.
 * v2.8: satu halaman untuk membaca dan menulis. Tulisan langsung tampil jadi ([RichEditText]),
 * bisa dicoret spidol dan ditempeli stiker di tempat yang sama ([InkLayer], [StickerLayer]),
 * dengan urungkan/ulangi untuk semuanya. Ketuk isi = menulis di situ; "Selesai" menutup
 * papan ketik. Simpan otomatis; catatan yang dikosongkan masuk Tempat sampah.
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
    onRecordVoice: (Long) -> Unit = {},
    onPickStickerFolder: () -> Unit = {}
) {
    val allNotes by vm.allNotes.collectAsStateWithLifecycle()
    val session = rememberSaveable { Random.nextLong() }
    var currentId by rememberSaveable { mutableLongStateOf(noteId) }
    val stored = allNotes?.firstOrNull { it.id == currentId }
    // Coretan dibaca sekali di awal, sebelum halaman bisa disunting.
    val firstInk by produceState<InkDoc?>(if (currentId == 0L) InkDoc.EMPTY else null) {
        if (value == null) value = runCatching { vm.loadInk(currentId) }.getOrNull() ?: InkDoc.EMPTY
    }
    val ink = firstInk

    // Catatan lama yang belum termuat: tunggu sebentar.
    if (ink == null || (currentId != 0L && stored == null && allNotes == null)) {
        Box(Modifier.fillMaxSize().background(Ios.colors.background))
        return
    }
    NoteEditorContent(
        initial = stored ?: Note(title = "", content = ""),
        firstInk = ink,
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
        onRecordVoice = onRecordVoice,
        onPickStickerFolder = onPickStickerFolder
    )
}

/** v1.9: judul yang terlalu panjang tidak dititipkan ke state layar. */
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
    firstInk: InkDoc,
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
    onRecordVoice: (Long) -> Unit,
    onPickStickerFolder: () -> Unit
) {
    val c = Ios.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current

    // Catatan yang lahir di sesi ini: bila dikosongkan lagi, tidak perlu masuk Tempat sampah.
    val fresh by rememberSaveable { mutableStateOf(isNew) }
    var title by rememberSaveable(stateSaver = EditorTextSaver) { mutableStateOf(TextFieldValue(initial.title)) }
    val editor = rememberSaveable(saver = NoteEditorState.Saver) { NoteEditorState(initial.content, firstInk) }
    // Coretan yang terakhir disimpan; sama = tidak perlu ditulis ulang.
    var savedInk by remember { mutableStateOf(firstInk) }
    // Isi yang kita simpan sendiri dan belum terbaca balik dari database.
    val mine = remember { ArrayList<String>() }
    var category by rememberSaveable { mutableStateOf(initial.category) }
    var folder by rememberSaveable { mutableStateOf(initial.folder) }
    var tags by rememberSaveable { mutableStateOf(initial.tags) }
    var pinned by rememberSaveable { mutableStateOf(initial.pinned) }
    var titleFocused by remember { mutableStateOf(false) }
    var discarded by remember { mutableStateOf(false) }
    val editing = titleFocused || editor.focused

    val brush = remember { InkBrush() }
    val live = remember { LiveStroke() }
    val page = remember(editor) { PageGeometry(editor) }
    var selected by remember { mutableStateOf<InkSticker?>(null) }
    var stickerSheet by remember { mutableStateOf(false) }

    var menu by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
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
    // v2.8: koleksi stiker.
    val stickers by vm.stickers.collectAsStateWithLifecycle()
    val animatedKeys = remember(stickers) { stickers.filter { it.animated }.map { it.key }.toSet() }
    val starredKeys = remember(stickers) { stickers.filter { it.starred }.map { it.key }.toSet() }

    // Data berubah dari luar editor (mis. sinkron laptop) saat tidak sedang disunting.
    // v1.9: hanya bereaksi pada data baru, bukan saat "Selesai" diketuk.
    LaunchedEffect(initial) {
        val own = mine.lastIndexOf(initial.content)
        if (own >= 0) {
            repeat(own + 1) { mine.removeAt(0) }
        } else if (!editing && !brush.active && initial.id != 0L) {
            if (title.text != initial.title) title = TextFieldValue(initial.title)
            if (editor.markdown() != initial.content) {
                val ink = vm.loadInk(initial.id)
                savedInk = ink
                selected = null
                editor.load(initial.content, ink)
            }
            pinned = initial.pinned
        }
    }

    fun draft(): Note = initial.copy(
        title = title.text.trim(),
        content = editor.markdown(),
        category = category.trim(),
        folder = folder.trim(),
        tags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(","),
        pinned = pinned
    )

    fun save() {
        if (discarded) return
        val d = draft()
        val blank = d.title.isEmpty() && editor.isEmpty
        val ink = editor.ink.takeIf { it != savedInk }
        val changed = d.title != initial.title || d.content != initial.content || ink != null ||
            d.category != initial.category || d.folder != initial.folder ||
            d.tags != initial.tags || d.pinned != initial.pinned
        if (!changed || (blank && noteId == 0L)) return
        savedInk = editor.ink
        if (d.content != initial.content && mine.lastOrNull() != d.content) mine += d.content
        vm.saveFromEditor(session, d, ink, blank, fresh, onIdAssigned)
    }

    fun closeKeyboard() {
        editor.view?.closeKeyboard()
        focusManager.clearFocus()
    }

    val latestSave by rememberUpdatedState(::save)
    // Simpan juga bila halaman ditutup dengan cara lain (mis. ganti tab).
    DisposableEffect(Unit) { onDispose { latestSave() } }
    // v1.9: simpan juga saat aplikasi masuk latar (tombol Home, ganti aplikasi),
    // agar tulisan tidak hilang bila HP menutup Notara dari latar.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { latestSave() }
    // v1.9: simpan otomatis 2 detik setelah berhenti menulis/mencoret. Catatan yang sedang
    // kosong tidak disimpan di sini (supaya tidak terhapus di tengah menulis).
    LaunchedEffect(title.text, editor.rich, editor.ink) {
        kotlinx.coroutines.delay(2_000)
        if (title.text.isNotBlank() || !editor.isEmpty) latestSave()
    }
    DisposableEffect(editor) {
        editor.onTouchChange = { latestSave() }
        onDispose { editor.onTouchChange = {} }
    }

    fun leave() {
        closeKeyboard()
        save()
        onBack()
    }

    /** Pastikan catatan sudah tersimpan (punya id) lalu jalankan [action]. */
    fun withNoteId(action: (Long) -> Unit) {
        if (noteId != 0L) {
            save()
            action(noteId)
        } else {
            savedInk = editor.ink
            vm.ensureSaved(session, draft(), editor.ink) { id ->
                onIdAssigned(id)
                action(id)
            }
        }
    }

    val scroll = rememberScrollState()

    /** Tempel stiker di tengah bagian halaman yang terlihat (atau di kursor bila sedang menulis). */
    fun place(sticker: Sticker, atCaret: Boolean = false) {
        vm.touchSticker(sticker.key)
        val d = density.density
        val width = page.width / d
        val caret = if (atCaret) editor.view?.caretSpan() else null
        val y = if (caret != null) page.bodyTop + (caret.first + caret.second) / 2 else scroll.value + page.viewport * 0.4f
        val para = page.paraAt(y)
        val x = if (caret != null) width * 0.72f else width / 2
        val item = InkSticker(sticker.key, x, y / d - page.frame(d).topOf(para), 128f, 0f, para, width.roundToInt())
        editor.changeInk(editor.ink + item)
        if (!atCaret) selected = item
        haptics.success()
    }

    val progress = editor.progress
    BackHandler {
        when {
            selected != null -> selected = null
            brush.active -> brush.active = false
            else -> leave()
        }
    }

    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (isNew) runCatching { titleFocus.requestFocus() }
    }
    LaunchedEffect(brush.active) { if (brush.active) { selected = null; closeKeyboard() } }
    LaunchedEffect(editing) { if (editing) { brush.active = false; selected = null } }
    // Kursor selalu terlihat di atas papan ketik.
    LaunchedEffect(editor.selEnd, editor.rich, page.viewport, editor.focused) {
        if (!editor.focused || page.viewport == 0) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        val (top, bottom) = editor.view?.caretSpan() ?: return@LaunchedEffect
        val margin = with(density) { 24.dp.toPx() }
        val a = page.bodyTop + top - margin
        val b = page.bodyTop + bottom + margin
        when {
            b > scroll.value + page.viewport -> scroll.animateScrollTo((b - page.viewport).roundToInt())
            a < scroll.value -> scroll.animateScrollTo(a.roundToInt().coerceAtLeast(0))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .imePadding()
    ) {
        // Bar atas: kembali | urungkan, ulangi, lainnya, Selesai.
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
            UndoButtons(editor, visible = editing || brush.active || editor.canUndo || editor.canRedo) { selected = null; haptics.tick() }
            Box {
                BarIconButton(Icons.Filled.MoreHoriz, "Lainnya") { menu = true }
                IosContextMenu(
                    expanded = menu,
                    onDismiss = { menu = false },
                    actions = listOf(
                        MenuAction("Bagikan", Icons.Filled.Share) { shareNote(context, draft()) },
                        MenuAction("Info catatan", Icons.Filled.Info) { showInfo = true },
                        MenuAction(
                            if (pinned) "Lepas sematan" else "Sematkan",
                            if (pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin
                        ) {
                            pinned = !pinned
                            haptics.tap()
                            if (!editing) latestSave()
                        },
                    ) + (if (progress.second > 0) listOf(
                        MenuAction("Hapus semua centang", Icons.Filled.CheckCircleOutline) { editor.uncheckAll(); haptics.tap() },
                        MenuAction("Pindah yang selesai ke bawah", Icons.Filled.Checklist) { editor.checkedToBottom(); haptics.tap() }
                    ) else emptyList()) + listOf(
                        MenuAction("Hapus", Icons.Filled.Delete, destructive = true) {
                            // Langsung ke Tempat sampah; bisa diurungkan dari daftar.
                            closeKeyboard()
                            if (noteId != 0L) {
                                save()
                                vm.delete(draft().copy(id = noteId))
                            }
                            discarded = true
                            haptics.success()
                            onBack()
                        }
                    )
                )
            }
            AnimatedVisibility(editing || brush.active, enter = fadeIn(), exit = fadeOut()) {
                BarTextButton("Selesai", bold = true) {
                    brush.active = false
                    save()
                    closeKeyboard()
                    haptics.success()
                }
            }
        }

        // Halaman: stabilo di belakang tulisan, lalu tulisan, stiker, dan pena/spidol di depan.
        var pageCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val inkBottomPx by remember(page, density) { androidx.compose.runtime.derivedStateOf { editor.layoutTick; page.inkBottom(density.density) } }
        val inkBottom = with(density) { inkBottomPx.toDp() }
        val viewportDp = with(density) { page.viewport.toDp() }
        val bodyTopDp = with(density) { page.bodyTop.toDp() }
        val room = if (brush.active) viewportDp * 0.7f else 80.dp
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { page.viewport = it.height }
                .verticalScroll(scroll, enabled = !brush.active)
        ) {
            Box(Modifier.fillMaxWidth().onGloballyPositioned { pageCoords = it; page.width = it.size.width }) {
                InkLayer(editor, page, live, brush, highlight = true, scroll)
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text(
                        Fmt.capitalized(Fmt.fullDate(initial.updatedAt)) + " pukul " + Fmt.time(initial.updatedAt),
                        fontSize = 13.sp,
                        color = c.secondaryLabel,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Box {
                        if (title.text.isEmpty()) {
                            Text("Judul", fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = c.tertiaryLabel)
                        }
                        BasicTextField(
                            value = title,
                            onValueChange = {
                                // Enter di judul: lanjut menulis isi.
                                if (it.text.contains('\n')) {
                                    title = it.copy(text = it.text.replace("\n", ""))
                                    editor.view?.openKeyboard()
                                } else title = it
                            },
                            textStyle = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, color = c.label),
                            cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
                            modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).onFocusChanged { titleFocused = it.isFocused }
                        )
                    }
                    if (progress.second > 0) ChecklistProgress(progress.first, progress.second, Modifier.padding(top = 6.dp))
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
                    AnimatedVisibility(
                        title.text.isEmpty() && editor.isEmpty && !brush.active,
                        enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()
                    ) {
                        TemplateChips { t ->
                            val text = t.title(Fmt.dayMonth(System.currentTimeMillis()))
                            title = TextFieldValue(text, TextRange(text.length))
                            editor.change(com.notara.app.data.RichText.parse(t.markdown), 0, 0)
                            haptics.tap()
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    RichTextBox(
                        state = editor,
                        placeholder = "Tulis sesuatu…",
                        minHeight = maxOf(viewportDp - bodyTopDp - 24.dp, inkBottom - bodyTopDp + room, 200.dp),
                        modifier = Modifier.onGloballyPositioned { me ->
                            pageCoords?.takeIf { it.isAttached && me.isAttached }?.let { page.bodyTop = it.localPositionOf(me, Offset.Zero).y }
                        },
                        onSticker = { uri: Uri, release -> vm.importSticker(uri, release = release) { place(it, atCaret = true) } },
                        onCheckTap = { haptics.tap() }
                    )
                    NoteMetaChips(category, folder, tags)
                    Spacer(Modifier.height(24.dp))
                }
                Box(Modifier.matchParentSize()) {
                    StickerLayer(
                        editor, page, selected,
                        onSelect = { if (it != null && selected == null) closeKeyboard(); selected = it; haptics.tick() },
                        animatedKeys, starredKeys, onStar = { key, on -> vm.starSticker(key, on); haptics.success() }
                    )
                }
                InkLayer(editor, page, live, brush, highlight = false, scroll)
                if (brush.active) {
                    Box(
                        Modifier.matchParentSize()
                            .semantics { contentDescription = "Halaman untuk dicoret" }
                            .inkInput(editor, page, live, brush, scroll) { InkHint.done(context) }
                    )
                }
            }
        }

        // Bilah bawah: alat catatan, format, atau alat coret. Satu baris yang berganti isi.
        AnimatedContent(brush.active, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "bar") { drawing ->
            if (drawing) InkToolbar(brush, hint = InkHint.show(context), Modifier.navigationBarsPadding())
            else NoteToolbar(
                editor,
                formatOnly = false,
                onCommand = { haptics.tick() },
                extras = {
                    Box {
                        ToolIcon(Icons.Filled.AddPhotoAlternate, "Tambah foto") { photoMenu = true }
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
                    ToolIcon(Icons.Filled.Mic, "Rekam suara") { withNoteId(onRecordVoice) }
                    ToolIcon(Icons.Filled.EmojiEmotions, "Stiker") { closeKeyboard(); stickerSheet = true }
                    ToolIcon(Icons.Filled.Draw, "Coret dengan spidol", accent = true) { haptics.tap(); brush.active = true }
                },
                modifier = Modifier.navigationBarsPadding()
            )
        }
    }

    if (stickerSheet) {
        StickerSheet(
            stickers = stickers,
            onDismiss = { stickerSheet = false },
            onPick = { stickerSheet = false; place(it) },
            onPickFile = { uri -> stickerSheet = false; vm.importSticker(uri) { place(it) } },
            onStar = { key, on -> vm.starSticker(key, on) },
            onStarFile = { uri -> vm.importSticker(uri, starred = true); haptics.success() },
            onPickFolder = onPickStickerFolder
        )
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
                        IosRow("Jumlah kata", value = editor.rich.text.split(Regex("\\s+")).count { it.isNotBlank() }.toString())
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
}

/** Petunjuk "dua jari menggulir" hanya sampai goresan pertama yang pernah dibuat. */
private object InkHint {
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("notara_ink", android.content.Context.MODE_PRIVATE)
    fun show(context: android.content.Context) = !prefs(context).getBoolean("known", false)
    fun done(context: android.content.Context) { if (show(context)) prefs(context).edit().putBoolean("known", true).apply() }
}

/** Kerangka siap isi, hanya tampil selama catatan baru masih kosong. */
@Composable
private fun TemplateChips(onPick: (NoteTemplate) -> Unit) {
    val c = Ios.colors
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NoteTemplate.entries.forEach { t ->
            Text(
                t.label, fontSize = 15.sp, color = c.accent,
                modifier = Modifier.clip(CircleShape).background(c.accent.copy(alpha = 0.12f)).bounceClick { onPick(t) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
fun UndoButtons(editor: NoteEditorState, visible: Boolean, onUse: () -> Unit) {
    val c = Ios.colors
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        Row {
            BarIconButton(Icons.AutoMirrored.Filled.Undo, "Urungkan", tint = if (editor.canUndo) c.accent else c.tertiaryLabel) { onUse(); editor.undo() }
            BarIconButton(Icons.AutoMirrored.Filled.Redo, "Ulangi", tint = if (editor.canRedo) c.accent else c.tertiaryLabel) { onUse(); editor.redo() }
        }
    }
}

// ------------------------------------------------------------ Bilah alat

@Composable
fun ToolIcon(icon: ImageVector, label: String, on: Boolean = false, accent: Boolean = false, onClick: () -> Unit) {
    val c = Ios.colors
    Box(
        Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (on) c.accent.copy(alpha = 0.2f) else if (accent) c.accent.copy(alpha = 0.13f) else Color.Transparent)
            .bounceClick(pressedScale = 0.85f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = if (on) "$label, aktif" else label, tint = if (on || accent) c.accent else c.label, modifier = Modifier.size(24.dp)) }
}

/**
 * Bilah di bawah halaman catatan: satu baris saja. "Aa" menukar isinya dengan tombol format;
 * memilih teks juga langsung memunculkan format. Tombol menyala bila formatnya aktif di kursor.
 */
@Composable
fun NoteToolbar(
    editor: NoteEditorState, formatOnly: Boolean, onCommand: () -> Unit, modifier: Modifier = Modifier,
    extras: @Composable () -> Unit = {}
) {
    val c = Ios.colors
    var open by rememberSaveable { mutableStateOf(formatOnly) }
    val selecting = editor.selStart != editor.selEnd
    LaunchedEffect(selecting) { if (selecting) open = true }
    val format = open || formatOnly
    val kind = editor.activeKind
    val style = editor.activeStyle
    // Tombol jenis baris hanya menyala saat menulis, supaya halaman baca tetap tenang.
    val lit = editor.focused
    Column(Modifier.fillMaxWidth().background(c.bar).then(modifier)) {
        Hairline()
        AnimatedContent(format, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tools") { formatting ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                if (formatting) {
                    if (!formatOnly) ToolIcon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Tutup format") { onCommand(); open = false }
                    ToolIcon(Icons.Filled.FormatBold, "Tebal", style and RichStyle.BOLD != 0) { onCommand(); editor.toggleStyle(RichStyle.BOLD) }
                    ToolIcon(Icons.Filled.FormatItalic, "Miring", style and RichStyle.ITALIC != 0) { onCommand(); editor.toggleStyle(RichStyle.ITALIC) }
                    ToolIcon(Icons.Filled.FormatStrikethrough, "Coret teks", style and RichStyle.STRIKE != 0) { onCommand(); editor.toggleStyle(RichStyle.STRIKE) }
                    ToolIcon(Icons.Filled.Title, "Judul", lit && kind.isHeading) { onCommand(); editor.cycleHeading() }
                    ToolIcon(Icons.AutoMirrored.Filled.FormatListBulleted, "Daftar", lit && kind == LineKind.BULLET) { onCommand(); editor.toggleKind(LineKind.BULLET) }
                    if (formatOnly) ToolIcon(Icons.Filled.CheckCircleOutline, "Checklist", lit && kind.isCheck) { onCommand(); editor.toggleKind(LineKind.CHECK) }
                    ToolIcon(Icons.Filled.FormatQuote, "Kutipan", lit && kind == LineKind.QUOTE) { onCommand(); editor.toggleKind(LineKind.QUOTE) }
                    ToolIcon(Icons.Filled.Code, "Kode", style and RichStyle.CODE != 0) { onCommand(); editor.toggleStyle(RichStyle.CODE) }
                } else {
                    ToolIcon(Icons.Filled.TextFormat, "Format teks") { onCommand(); open = true }
                    ToolIcon(Icons.Filled.CheckCircleOutline, "Checklist", lit && kind.isCheck) {
                        onCommand()
                        editor.toggleKind(LineKind.CHECK)
                        if (!editor.focused) editor.view?.openKeyboard()
                    }
                    extras()
                }
            }
        }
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
