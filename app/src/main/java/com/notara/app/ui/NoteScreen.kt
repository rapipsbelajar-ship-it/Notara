package com.notara.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.DrawInput
import com.notara.app.data.InkDoc
import com.notara.app.data.InkSticker
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteTemplate
import com.notara.app.data.PageSpec
import com.notara.app.data.SaveClock
import com.notara.app.data.Sticker
import com.notara.app.data.VoiceNote
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import kotlin.random.Random

/** Yang bisa diminta halaman catatan ke luar Compose (pemilih foto, kamera, perekam). */
class NoteActions(
    val onPickPhoto: (Long) -> Unit = {},
    val onTakePhoto: (Long) -> Unit = {},
    val onPickPhotoSystem: (Long) -> Unit = {},
    val onSharePhoto: (NoteAttachment) -> Unit = {},
    val onRecordVoice: (Long) -> Unit = {},
    val onPickStickerFolder: () -> Unit = {}
)

/**
 * Halaman satu catatan: membaca, menulis, dan mencoret di tempat yang sama. Tulisan langsung tampil
 * jadi ([RichTextBox]); coretan dan stiker di lapisannya sendiri ([InkLayer], [StickerLayer]).
 * v2.9: isi dan penyimpanannya di [NoteSession], jadi halaman ini hanya menampilkan.
 */
@Composable
fun NoteScreen(
    noteId: Long, vm: NotesViewModel, drawInput: DrawInput, onDrawInput: (DrawInput) -> Unit, actions: NoteActions, onBack: () -> Unit
) {
    val key = rememberSaveable { Random.nextLong() }
    var currentId by rememberSaveable { mutableLongStateOf(noteId) }
    // Layar diputar: lanjutkan objek yang sama. Aplikasi ditutup sistem: lanjutkan catatan yang sama.
    val live = remember {
        if (currentId == 0L) currentId = vm.sessionNote(key)
        vm.openNote?.takeIf { it.key == key }
    }
    val allNotes by vm.allNotes.collectAsStateWithLifecycle()
    // Coretan dibaca sekali di awal, sebelum halaman bisa disunting.
    val firstInk by produceState<InkDoc?>(if (live != null || currentId == 0L) InkDoc.EMPTY else null) {
        if (value == null) value = runCatching { vm.loadInk(currentId) }.getOrNull() ?: InkDoc.EMPTY
    }
    val ink = firstInk
    val opened = allNotes?.firstOrNull { it.id == currentId }
    if (live == null && (ink == null || (currentId != 0L && opened == null && allNotes == null))) {
        Box(Modifier.fillMaxSize().background(Nt.colors.background))
        return
    }
    val session = rememberSaveable(saver = NoteSession.saver { live }) {
        live ?: NoteSession(key, opened ?: Note(title = "", content = ""), ink ?: InkDoc.EMPTY)
    }
    remember(session) { vm.openNote = session; if (live == null) session.knownInk(ink ?: InkDoc.EMPTY) }

    val stored = allNotes?.firstOrNull { it.id == session.noteId && it.id != 0L }
    // Isi berubah dari luar (laptop) dan di sini tidak ada yang belum tersimpan: tampilkan.
    LaunchedEffect(stored, session.reload) {
        if (stored != null && session.shouldLoad(stored)) {
            val doc = vm.loadInk(stored.id)
            if (session.shouldLoad(stored)) session.load(stored, doc)
        }
    }
    NoteEditor(session, vm, drawInput, onDrawInput, actions, onId = { currentId = it }, onBack = { vm.openNote = null; onBack() })
}

private enum class NoteMode { TYPE, DRAW, STICKER }

@Composable
private fun NoteEditor(
    session: NoteSession, vm: NotesViewModel, drawInput: DrawInput, onDrawInput: (DrawInput) -> Unit, actions: NoteActions,
    onId: (Long) -> Unit, onBack: () -> Unit
) {
    val c = Nt.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current
    val editor = session.editor
    val scroll = rememberScrollState()
    val brush = remember { InkBrush(context) }
    val live = remember { LiveStroke() }
    val page = remember(editor) { PageGeometry(editor, scroll) }
    val selection = remember { StickerSelection() }
    var titleFocused by remember { mutableStateOf(false) }
    val editing = titleFocused || editor.focused

    var stickerSheet by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var pendingPhotoDelete by remember { mutableStateOf<NoteAttachment?>(null) }
    val allAttachments by vm.attachments.collectAsStateWithLifecycle()
    val photos = remember(allAttachments, session.noteId) { allAttachments.filter { it.noteId == session.noteId && it.noteId != 0L } }
    val allVoices by vm.voiceNotes.collectAsStateWithLifecycle()
    val voices = remember(allVoices, session.noteId) { allVoices.filter { it.noteId == session.noteId && it.noteId != 0L } }
    val tagSuggestions by vm.allTags.collectAsStateWithLifecycle()
    val stickers by vm.stickers.collectAsStateWithLifecycle()
    val animatedKeys = remember(stickers) { stickers.filter { it.animated }.map { it.key }.toSet() }
    val starredKeys = remember(stickers) { stickers.filter { it.starred }.map { it.key }.toSet() }

    fun save(leaving: Boolean = false) = session.save(leaving, vm::saveFromEditor, onId)
    val latestSave by rememberUpdatedState<() -> Unit> { save() }
    AutoSave(session) { latestSave() }

    fun closeKeyboard() {
        editor.view?.closeKeyboard()
        focusManager.clearFocus()
    }

    fun leave() {
        closeKeyboard()
        save(leaving = true)
        onBack()
    }

    fun finish() {
        brush.active = false
        selection.select(null)
        closeKeyboard()
        save()
    }

    /** Pastikan catatan sudah tersimpan (punya id) lalu jalankan [action]. */
    fun withNoteId(action: (Long) -> Unit) = session.ensure(vm::saveFromEditor) { id -> onId(id); if (id != 0L) action(id) }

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
        editor.addInk(item)
        if (!atCaret) selection.select(item)
        haptics.success()
    }

    BackHandler {
        when {
            selection.item != null -> selection.select(null)
            brush.active -> brush.active = false
            else -> leave()
        }
    }
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (session.noteId == 0L && session.blank) runCatching { titleFocus.requestFocus() } }
    LaunchedEffect(brush.active) { if (brush.active) { selection.select(null); closeKeyboard() } }
    LaunchedEffect(editing) { if (editing) { brush.active = false; selection.select(null) } }
    KeepCaretVisible(editor, page, scroll)

    val mode = when { brush.active -> NoteMode.DRAW; selection.item != null -> NoteMode.STICKER; else -> NoteMode.TYPE }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton("Kembali ke daftar catatan") { leave() }
            SaveLabel(session, Modifier.weight(1f).padding(start = 4.dp)) { latestSave() }
            UndoButtons(editor, visible = editing || mode != NoteMode.TYPE || editor.canUndo || editor.canRedo) { selection.select(null); haptics.tick() }
            NoteMenu(
                session,
                onShare = { shareNote(context, session.note()) },
                onInfo = { showInfo = true },
                onDelete = {
                    // Langsung ke Tempat sampah; bisa diurungkan dari daftar.
                    closeKeyboard()
                    vm.deleteFromEditor(session.request())
                    session.discarded = true
                    haptics.success()
                    onBack()
                }
            )
            AnimatedVisibility(editing || mode != NoteMode.TYPE, enter = fadeIn(Nt.motion.quick()), exit = fadeOut(Nt.motion.quick())) {
                BarTextButton("Selesai", bold = true) { finish(); haptics.success() }
            }
        }
        AnimatedVisibility(session.split) {
            Row(Modifier.fillMaxWidth().background(c.accentWash).padding(start = Nt.space.page, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Catatan ini juga diubah dari laptop. Versi laptop disimpan sebagai catatan terpisah.",
                    fontSize = Nt.size.footnote, color = c.label, modifier = Modifier.weight(1f).padding(vertical = 10.dp)
                )
                BarTextButton("Oke") { session.split = false }
            }
        }

        val fling = ScrollableDefaults.flingBehavior()
        val scope = rememberCoroutineScope()
        val currentInput by rememberUpdatedState(drawInput)
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { page.viewport = it.height; page.viewportWidth = it.width }) {
            NotePage(
                session, page, live, brush, selection, photos, voices, animatedKeys, titleFocus,
                onTitleFocus = { titleFocused = it },
                onSelectSticker = { if (selection.item == null) closeKeyboard(); selection.select(it); haptics.tick() },
                onInfo = { showInfo = true },
                onOpenPhoto = { viewerIndex = it }, onSharePhoto = actions.onSharePhoto, onDeletePhoto = { pendingPhotoDelete = it },
                onDeleteVoice = { vm.deleteVoice(it) },
                onSticker = { uri, release -> vm.importSticker(uri, release = release) { place(it, atCaret = true) } }
            )
            if (brush.active) Box(
                Modifier.fillMaxSize().semantics { contentDescription = "Halaman untuk dicoret" }
                    .inkInput(editor, page, live, brush, { currentInput }, scope, fling)
            )
        }

        // Satu bilah yang berganti isi; tingginya di luar halaman, jadi tulisan tidak pernah tertutup.
        AnimatedContent(mode, transitionSpec = { fadeIn(Nt.motion.quick()) togetherWith fadeOut(Nt.motion.quick()) }, label = "bar") { m ->
            when (m) {
                NoteMode.DRAW -> InkToolbar(brush, drawInput, onDrawInput, onType = { brush.active = false; editor.view?.openKeyboard() }, Modifier.navigationBarsPadding())
                NoteMode.STICKER -> {
                    val key = selection.item?.key
                    StickerBar(
                        editor, page, selection, starred = key in starredKeys,
                        onStar = { if (key != null) { vm.starSticker(key, key !in starredKeys); haptics.success() } }, Modifier.navigationBarsPadding()
                    )
                }
                NoteMode.TYPE -> NoteToolbar(editor, formatOnly = false, onCommand = { haptics.tick() }, Modifier.navigationBarsPadding()) {
                    PhotoTool(
                        onGallery = { withNoteId(actions.onPickPhoto) }, onCamera = { withNoteId(actions.onTakePhoto) }, onSystem = { withNoteId(actions.onPickPhotoSystem) }
                    )
                    ToolIcon(Icons.Rounded.Mic, "Rekam suara") { withNoteId(actions.onRecordVoice) }
                    ToolIcon(Icons.Rounded.EmojiEmotions, "Stiker") { closeKeyboard(); stickerSheet = true }
                    ToolIcon(Icons.Rounded.Draw, "Coret dengan spidol", accent = true) { haptics.tap(); brush.active = true }
                }
            }
        }
    }

    if (stickerSheet) StickerSheet(
        stickers = stickers,
        onDismiss = { stickerSheet = false },
        onPick = { stickerSheet = false; place(it) },
        onPickFile = { uri -> stickerSheet = false; vm.importSticker(uri) { place(it) } },
        onStar = { key, on -> vm.starSticker(key, on) },
        onStarFile = { uri -> vm.importSticker(uri, starred = true); haptics.success() },
        onPickFolder = actions.onPickStickerFolder
    )
    if (showInfo) NoteInfoSheet(session, photos.size, tagSuggestions) { showInfo = false; save() }
    viewerIndex?.let { start ->
        PhotoViewerDialog(
            attachments = photos, startIndex = start, onDismiss = { viewerIndex = null },
            onShare = actions.onSharePhoto, onDelete = { vm.deleteAttachment(it) }
        )
    }
    pendingPhotoDelete?.let { a ->
        NtAlert(
            title = "Hapus foto ini?", message = "Foto dihapus permanen dari catatan.", confirmText = "Hapus foto", destructive = true,
            onConfirm = { vm.deleteAttachment(a) }, onDismiss = { pendingPhotoDelete = null }
        )
    }
}

/** Isi halaman yang bergulir: stabilo, judul, tulisan, stiker, lalu pena dan spidol. */
@Composable
private fun NotePage(
    session: NoteSession, page: PageGeometry, live: LiveStroke, brush: InkBrush, selection: StickerSelection,
    photos: List<NoteAttachment>, voices: List<VoiceNote>, animatedKeys: Set<String>, titleFocus: FocusRequester,
    onTitleFocus: (Boolean) -> Unit, onSelectSticker: (InkSticker) -> Unit, onInfo: () -> Unit,
    onOpenPhoto: (Int) -> Unit, onSharePhoto: (NoteAttachment) -> Unit, onDeletePhoto: (NoteAttachment) -> Unit, onDeleteVoice: (VoiceNote) -> Unit,
    onSticker: (Uri, () -> Unit) -> Unit
) {
    val c = Nt.colors
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val editor = session.editor
    val inkWidth by remember(editor) { derivedStateOf { editor.ink.pageWidth } }
    val spec = PageSpec.of(inkWidth, brush.active, config.screenWidthDp, config.smallestScreenWidthDp)
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Tinggi minimal kotak tulisan: isi layar, atau sampai coretan terbawah ditambah ruang lega.
    val minBody by remember(page, density) {
        derivedStateOf {
            editor.layoutTick
            with(density) {
                val room = if (brush.active) page.viewport * 0.7f else 80.dp.toPx()
                maxOf(page.viewport - page.bodyTop - 24.dp.toPx(), page.inkBottom(this.density) - page.bodyTop + room, 200.dp.toPx()).toDp()
            }
        }
    }
    val viewport = with(density) { page.viewport.toDp() }
    val layer = Modifier.fillMaxWidth().height(viewport)
    Box(Modifier.fillMaxSize().verticalScroll(page.scroll, enabled = !brush.active), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.width(spec.width.dp).onGloballyPositioned {
            coords = it
            page.width = it.size.width
        }) {
            InkLayer(editor, page, highlight = true, layer)
            LiveInk(live, brush, highlight = true, layer)
            Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page * spec.zoom)) {
                NoteHead(session, spec.zoom, titleFocus, onTitleFocus, onInfo)
                if (photos.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    AttachmentStrip(photos, onOpen = onOpenPhoto, onShare = onSharePhoto, onDelete = onDeletePhoto)
                }
                if (voices.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    VoiceStrip(voices, onDelete = onDeleteVoice)
                }
                AnimatedVisibility(session.blank && !brush.active, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                    TemplateChips { t ->
                        val text = t.title(Fmt.dayMonth(System.currentTimeMillis()))
                        session.title = TextFieldValue(text, TextRange(text.length))
                        editor.change(com.notara.app.data.RichText.parse(t.markdown), 0, 0)
                        haptics.tap()
                    }
                }
                Spacer(Modifier.height(10.dp))
                RichTextBox(
                    state = editor, placeholder = "Tulis sesuatu…", minHeight = minBody, zoom = spec.zoom,
                    modifier = Modifier.onGloballyPositioned { me ->
                        coords?.takeIf { it.isAttached && me.isAttached }?.let { page.bodyTop = it.localPositionOf(me, Offset.Zero).y }
                    },
                    onSticker = onSticker, onCheckTap = { haptics.tap() },
                    onFull = {
                        android.widget.Toast.makeText(context, "Catatan ini sudah sangat panjang. Lanjutkan di catatan baru.", android.widget.Toast.LENGTH_LONG).show()
                    }
                )
                Spacer(Modifier.height(24.dp))
            }
            StickerLayer(editor, page, selection, onSelectSticker, animatedKeys)
            InkLayer(editor, page, highlight = false, layer)
            LiveInk(live, brush, highlight = false, layer)
        }
    }
}

/** Tanggal, judul, lalu folder dan tag. */
@Composable
private fun NoteHead(session: NoteSession, zoom: Float, titleFocus: FocusRequester, onTitleFocus: (Boolean) -> Unit, onInfo: () -> Unit) {
    val c = Nt.colors
    val inter by remember(session) { derivedStateOf { session.editor.ink.look.inter } }
    val style = TextStyle(
        fontFamily = if (inter) Nt.font.serif else androidx.compose.ui.text.font.FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = Nt.size.display * zoom, lineHeight = 34.sp * zoom, color = c.label
    )
    Text(
        Fmt.capitalized(Fmt.fullDate(session.updatedAt)) + ", " + Fmt.time(session.updatedAt),
        fontSize = Nt.size.footnote * zoom, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)
    )
    Box {
        if (session.title.text.isEmpty()) Text("Judul", style = style, color = c.tertiaryLabel)
        BasicTextField(
            value = session.title,
            onValueChange = {
                // Enter di judul: lanjut menulis isi.
                if (it.text.contains('\n')) {
                    session.title = it.copy(text = it.text.replace("\n", ""))
                    session.editor.view?.openKeyboard()
                } else session.title = it
            },
            textStyle = style, cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
            modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).onFocusChanged { onTitleFocus(it.isFocused) }
        )
    }
    val parts = listOf(session.folder, session.category).map { it.trim() }.filter { it.isNotEmpty() } +
        session.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { "#$it" }
    if (parts.isNotEmpty()) Text(
        parts.joinToString("   "), fontSize = Nt.size.small * zoom, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(Nt.shape.small).bounceClick(onClick = onInfo).padding(vertical = 4.dp)
    )
    val (done, total) = session.progress
    if (total > 0) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        StemProgress(done.toFloat() / total, Modifier.width(96.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            if (done == total) "Semua selesai" else "$done dari $total selesai", fontSize = Nt.size.footnote * zoom,
            color = if (done == total) c.accent else c.secondaryLabel
        )
    }
}

/** Keterangan simpan otomatis: muncul sebentar setelah tersimpan, menetap bila gagal. */
@Composable
private fun SaveLabel(session: NoteSession, modifier: Modifier, onRetry: () -> Unit) {
    val c = Nt.colors
    val status = session.status
    LaunchedEffect(status, session.updatedAt) {
        if (status == SaveStatus.SAVED) { delay(1_800); if (session.status == SaveStatus.SAVED) session.status = SaveStatus.IDLE }
    }
    // Selama masih mengetik, keterangannya diam saja.
    val quiet by remember(session) { derivedStateOf { session.status == SaveStatus.SAVED && session.dirty } }
    val shown = if (quiet) SaveStatus.IDLE else status
    AnimatedContent(shown, modifier, transitionSpec = { fadeIn(Nt.motion.move()) togetherWith fadeOut(Nt.motion.move()) }, label = "save", contentAlignment = Alignment.CenterStart) { s ->
        val bad = s == SaveStatus.FAILED || s == SaveStatus.INK_FULL
        val text = when (s) {
            SaveStatus.IDLE -> ""
            SaveStatus.SAVED -> "Tersimpan"
            SaveStatus.FAILED -> "Belum tersimpan, ketuk untuk coba lagi"
            SaveStatus.INK_FULL -> "Coretan penuh, hapus sebagian"
        }
        Text(
            text, fontSize = Nt.size.footnote, lineHeight = 16.sp, color = if (bad) c.red else c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.then(if (bad) Modifier.bounceClick(onClick = onRetry) else Modifier)
        )
    }
}

@Composable
private fun NoteMenu(session: NoteSession, onShare: () -> Unit, onInfo: () -> Unit, onDelete: () -> Unit) {
    val haptics = rememberHaptics()
    var open by remember { mutableStateOf(false) }
    Box {
        BarIconButton(Icons.Rounded.MoreHoriz, "Pilihan catatan") { open = true }
        val checks = if (session.progress.second == 0) emptyList() else listOf(
            MenuAction("Hapus semua centang", Icons.Rounded.CheckCircleOutline) { session.editor.uncheckAll(); haptics.tap() },
            MenuAction("Pindah yang selesai ke bawah", Icons.Rounded.Checklist) { session.editor.checkedToBottom(); haptics.tap() }
        )
        NtContextMenu(
            expanded = open, onDismiss = { open = false },
            actions = listOf(
                MenuAction("Info catatan", Icons.Rounded.Info, onClick = onInfo),
                MenuAction(if (session.pinned) "Lepas sematan" else "Sematkan", if (session.pinned) Icons.Outlined.PushPin else Icons.Rounded.PushPin) {
                    session.pinned = !session.pinned
                    haptics.tap()
                },
                MenuAction("Bagikan sebagai teks", Icons.Rounded.Share, onClick = onShare)
            ) + checks + MenuAction("Hapus catatan", Icons.Rounded.Delete, destructive = true, onClick = onDelete)
        )
    }
}

@Composable
private fun PhotoTool(onGallery: () -> Unit, onCamera: () -> Unit, onSystem: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ToolIcon(Icons.Rounded.AddPhotoAlternate, "Tambah foto") { open = true }
        NtContextMenu(
            expanded = open, onDismiss = { open = false },
            actions = listOf(
                MenuAction("Galeri HP", Icons.Rounded.PhotoLibrary, onClick = onGallery),
                MenuAction("Ambil foto", Icons.Rounded.PhotoCamera, onClick = onCamera),
                MenuAction("Pemilih foto sistem", Icons.Rounded.Image, onClick = onSystem)
            )
        )
    }
}

/** Kerangka siap isi, hanya tampil selama catatan baru masih kosong. */
@Composable
private fun TemplateChips(onPick: (NoteTemplate) -> Unit) {
    Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NoteTemplate.entries.forEach { t -> NtChip(t.label, selected = false, onClick = { onPick(t) }) }
    }
}

/**
 * Simpan otomatis: sesaat setelah berhenti menulis atau mencoret, dan paling lama lima detik sekali
 * selama terus menulis. Juga saat aplikasi masuk latar dan saat halaman ditutup dengan cara lain.
 */
@Composable
private fun AutoSave(session: NoteSession, save: () -> Unit) {
    val latest by rememberUpdatedState(save)
    DisposableEffect(session) {
        session.editor.onTouchChange = { latest() }
        onDispose { session.editor.onTouchChange = {}; latest() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { latest() }
    LaunchedEffect(session) {
        val clock = SaveClock()
        snapshotFlow {
            // Yang dibaca di sini yang memicu simpan.
            session.title.text; session.editor.rich; session.editor.ink; session.category; session.folder; session.tags; session.pinned
            Any()
        }.collectLatest {
            // Catatan yang sedang dikosongkan tidak disimpan di tengah menulis (nanti saat ditutup).
            if (session.blank || !session.dirty) { clock.saved(); return@collectLatest }
            delay(clock.touched(android.os.SystemClock.uptimeMillis()))
            clock.saved()
            latest()
        }
    }
}

/** Kursor selalu terlihat di atas papan ketik. */
@Composable
private fun KeepCaretVisible(editor: NoteEditorState, page: PageGeometry, scroll: ScrollState) {
    val margin = with(LocalDensity.current) { 28.dp.toPx() }
    LaunchedEffect(editor, page) {
        snapshotFlow { editor.rich; editor.selStart; Triple(editor.focused, editor.selEnd, page.viewport) to editor.layoutTick }.collectLatest { (now, _) ->
            if (!now.first || now.third == 0) return@collectLatest
            androidx.compose.runtime.withFrameNanos { }
            val (top, bottom) = editor.view?.caretSpan() ?: return@collectLatest
            val a = page.bodyTop + top - margin
            val b = page.bodyTop + bottom + margin
            when {
                b > scroll.value + page.viewport -> scroll.animateScrollTo((b - page.viewport).roundToInt())
                a < scroll.value -> scroll.animateScrollTo(a.roundToInt().coerceAtLeast(0))
            }
        }
    }
}
