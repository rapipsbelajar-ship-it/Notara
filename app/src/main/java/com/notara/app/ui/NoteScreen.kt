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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.DrawInput
import com.notara.app.data.InkDoc
import com.notara.app.data.InkObject
import com.notara.app.data.InkSticker
import com.notara.app.data.InkTool
import com.notara.app.data.Note
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteInk
import com.notara.app.data.NoteTemplate
import com.notara.app.data.ObjectKind
import com.notara.app.data.PaperTone
import com.notara.app.data.RichText
import com.notara.app.data.SaveClock
import com.notara.app.data.Sticker
import com.notara.app.data.TableData
import com.notara.app.data.UserTemplate
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

/** Yang bisa diminta halaman catatan ke luar Compose (pemilih foto, kamera, perekam, catatan lain). */
class NoteActions(
    val onPickPhoto: (Long) -> Unit = {},
    val onTakePhoto: (Long) -> Unit = {},
    val onPickPhotoSystem: (Long) -> Unit = {},
    val onSharePhoto: (NoteAttachment) -> Unit = {},
    val onRecordVoice: (Long) -> Unit = {},
    /** v3.2: foto papan tulis baru, dan meluruskan foto yang sudah ada. */
    val onBoard: (Long) -> Unit = {},
    /** Jalankan setelah izin mikrofon ada. */
    val onMic: (then: () -> Unit) -> Unit = { it() },
    val onStraighten: (NoteAttachment, Long) -> Unit = { _, _ -> },
    val onPickStickerFolder: () -> Unit = {},
    /** Buka catatan [to] dari tautan di catatan [from]. */
    val onFollow: (from: Long, to: Long) -> Unit = { _, _ -> },
    /** Buka PDF [doc] dengan catatan ini di sebelahnya. */
    val onOpenDoc: (doc: Long, note: Long) -> Unit = { _, _ -> },
    /** Pastikan kunci Notara sudah dipasang sebelum mengunci satu catatan. */
    val onNeedLock: (then: () -> Unit) -> Unit = { it() },
    /** Halaman PIN untuk catatan terkunci. */
    val gate: @Composable (title: String, onOpen: () -> Unit, onBack: () -> Unit) -> Unit = { _, _, _ -> }
)

/**
 * Halaman satu catatan: membaca, menulis, dan mencoret di tempat yang sama. Tulisan langsung tampil
 * jadi ([RichTextBox]); gambar, coretan, dan stiker di lapisannya sendiri ([NotePage]).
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
    // Coretan, format, dan kuncinya dibaca sekali di awal, sebelum halaman bisa disunting.
    val files by produceState<NoteFiles?>(null) { value = runCatching { vm.loadFiles(currentId) }.getOrNull() ?: NoteFiles() }
    val first = files
    val opened = allNotes?.firstOrNull { it.id == currentId }
    if (first == null || (live == null && currentId != 0L && opened == null && allNotes == null)) {
        Box(Modifier.fillMaxSize().background(Nt.colors.background))
        return
    }
    if (currentId != 0L && first.locked && currentId !in vm.unlocked) {
        actions.gate(opened?.title.orEmpty(), { vm.unlocked = vm.unlocked + currentId }, onBack)
        return
    }
    val session = rememberSaveable(saver = NoteSession.saver { live }) {
        live ?: NoteSession(key, opened ?: Note(title = "", content = ""), first.ink, first.format)
    }
    remember(session) { vm.openNote = session; if (live == null) session.knownInk(first.ink) }

    val stored = allNotes?.firstOrNull { it.id == session.noteId && it.id != 0L }
    // Isi berubah dari luar (laptop) dan di sini tidak ada yang belum tersimpan: tampilkan.
    LaunchedEffect(stored, session.reload) {
        if (stored != null && session.shouldLoad(stored)) {
            val now = vm.loadFiles(stored.id)
            if (session.shouldLoad(stored)) session.load(stored, now.ink, now.format)
        }
    }
    NoteEditor(session, vm, drawInput, onDrawInput, actions, onId = { currentId = it }, onBack = { vm.openNote = null; onBack() })
}

private enum class NoteMode { TYPE, DRAW, STICKER, OBJECT, READ }

/** Lembar atau dialog yang sedang terbuka di atas halaman; paling banyak satu. */
private sealed interface Open {
    data object Insert : Open
    data object Menu : Open
    data object Info : Open
    data object Stickers : Open
    data object Tools : Open
    data object Templates : Open
    data object Versions : Open
    data object Export : Open
    data object Link : Open
    data object NotePick : Open
    data object SaveTemplate : Open
    data object Cards : Open
    class Fonts(val whole: Boolean) : Open
    class Table(val item: InkObject?) : Open
    class Math(val item: InkObject?) : Open
    class Crop(val item: InkObject) : Open
    class Caption(val item: InkObject) : Open
    class PhotoText(val item: InkObject) : Open
    class Viewer(val photo: Long) : Open
}

@OptIn(ExperimentalLayoutApi::class)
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
    val scope = rememberCoroutineScope()
    val editor = session.editor
    val scroll = rememberScrollState()
    val brush = remember { InkBrush(context) }
    val live = remember { LiveStroke() }
    val page = remember(editor) { PageGeometry(editor, scroll) }
    val selection = remember { StickerSelection() }
    val objects = remember { ObjectSelection() }
    val lasso = remember { LassoSelection() }
    val ruler = remember { RulerState() }
    var titleFocused by remember { mutableStateOf(false) }
    val editing = titleFocused || editor.focused

    var open by remember { mutableStateOf<Open?>(null) }
    /** Panel huruf terbuka di tab ini; -1 = tertutup. */
    var panel by rememberSaveable { mutableIntStateOf(-1) }
    /** Sedang ngomong jadi tulisan. */
    var dictating by remember { mutableStateOf(false) }
    var finding by rememberSaveable { mutableStateOf(false) }
    var reading by rememberSaveable { mutableStateOf(false) }
    var calm by rememberSaveable { mutableStateOf(false) }
    /** Tempat foto yang sedang diambil, dan gambar yang akan digantinya (0 = tidak ada). */
    var photoPara by rememberSaveable { mutableStateOf<Int?>(null) }
    var replacing by rememberSaveable { mutableIntStateOf(0) }

    val allAttachments by vm.attachments.collectAsStateWithLifecycle()
    val photos = remember(allAttachments, session.noteId) { allAttachments.filter { it.noteId == session.noteId && it.noteId != 0L } }
    val photoById = remember(photos) { photos.associateBy { it.id } }
    val allVoices by vm.voiceNotes.collectAsStateWithLifecycle()
    val voices = remember(allVoices, session.noteId) { allVoices.filter { it.noteId == session.noteId && it.noteId != 0L } }
    val stickers by vm.stickers.collectAsStateWithLifecycle()
    val animatedKeys = remember(stickers) { stickers.filter { it.animated }.map { it.key }.toSet() }
    val starredKeys = remember(stickers) { stickers.filter { it.starred }.map { it.key }.toSet() }
    val allNotesNow by vm.allNotes.collectAsStateWithLifecycle()
    val metas by vm.metas.collectAsStateWithLifecycle()
    val meta = metas[session.noteId]
    val userFonts by vm.userFonts.collectAsStateWithLifecycle()
    val personal by vm.personal.collectAsStateWithLifecycle()
    val choices = remember(personal) { EditorChoices(personal, put = vm::setPersonal) }

    fun save(leaving: Boolean = false) = session.save(leaving, vm::saveFromEditor, onId)
    val latestSave by rememberUpdatedState<() -> Unit> { save() }
    AutoSave(session) { latestSave() }

    // Foto yang belum punya tempat di halaman: foto lama ditata rapi, foto baru di tempat kursor tadi.
    LaunchedEffect(photos, session) {
        val added = session.welcome(photos, photoPara, replacing)
        if (added.isNotEmpty()) {
            replacing = 0
            photoPara = null
            if (added.size == 1 && !editor.focused && !brush.active) objects.select(added[0].id)
        }
    }

    fun closeKeyboard() {
        editor.view?.closeKeyboard()
        focusManager.clearFocus()
    }

    fun calmDown() { selection.select(null); objects.clear(); lasso.clear() }

    fun leave() {
        closeKeyboard()
        save(leaving = true)
        vm.tidy(session)
        onBack()
    }

    fun draw(on: Boolean) {
        brush.active = on
        lasso.clear()
        if (!on) { ruler.visible = false; page.resetZoom() }
    }

    fun finish() {
        draw(false)
        calmDown()
        dictating = false
        panel = -1
        closeKeyboard()
        save()
    }

    /** Pastikan catatan sudah tersimpan (punya id) lalu jalankan [action]. */
    fun withNoteId(action: (Long) -> Unit) = session.ensure(vm::saveFromEditor) { id -> onId(id); if (id != 0L) action(id) }
    fun addPhoto(action: (Long) -> Unit) { photoPara = editor.insertPara; replacing = 0; withNoteId(action) }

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

    val column = page.bodyWidth / density.density
    /** Taruh tabel atau rumus: ganti yang lama, atau sisipkan di bawah kursor. */
    fun put(old: InkObject?, item: InkObject) {
        if (old != null) editor.putObject(item) else { closeKeyboard(); objects.select(editor.insertObject(item.copy(para = editor.insertPara)).id) }
        haptics.success()
    }

    fun seek() { scope.launch { editor.found.getOrNull(editor.foundAt)?.let { r -> editor.view?.span(r.first)?.let { (top, _) -> scroll.animateScrollTo((page.bodyTop + top - page.viewport * 0.3f).roundToInt().coerceAtLeast(0)) } } } }

    /** Bilah di tempat papan ketik; kursornya tetap di tulisan. */
    fun dictate() {
        if (!editor.focused) editor.view?.requestFocus()
        editor.view?.hideKeyboard()
        panel = -1
        dictating = true
    }

    fun showPanel(tab: Int) {
        if (panel == tab) { panel = -1; editor.view?.openKeyboard(); return }
        if (!editor.focused) editor.view?.requestFocus()
        editor.view?.hideKeyboard()
        panel = tab
    }

    val commands = remember(editor) {
        EditorCommands(
            photo = { open = Open.Insert }, voice = { withNoteId(actions.onRecordVoice) }, dictate = ::dictate, sticker = { closeKeyboard(); open = Open.Stickers }, table = { open = Open.Table(null) },
            math = { open = Open.Math(null) }, link = { open = Open.Link }, note = { open = Open.NotePick }, find = { panel = -1; finding = true }, colors = { showPanel(1) }
        )
    }

    BackHandler {
        when {
            objects.id != 0 -> objects.clear()
            selection.item != null -> selection.select(null)
            lasso.active(editor) -> lasso.clear()
            brush.active -> draw(false)
            panel >= 0 -> panel = -1
            finding -> { finding = false; editor.find("") }
            calm -> calm = false
            else -> leave()
        }
    }
    val titleFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (session.noteId == 0L && session.blank) runCatching { titleFocus.requestFocus() } }
    LaunchedEffect(brush.active) { if (brush.active) { calmDown(); panel = -1; closeKeyboard() } }
    LaunchedEffect(editing) { if (editing) { draw(false); calmDown() } }
    LaunchedEffect(titleFocused) { if (titleFocused) panel = -1 }
    LaunchedEffect(panel) { if (panel < 0) leaveFontTrial(editor, userFonts, vm::say) }
    // Papan ketik muncul lagi (halaman diketuk): panelnya memberi tempat.
    val ime = WindowInsets.isImeVisible
    var settled by remember(panel >= 0) { mutableStateOf(false) }
    LaunchedEffect(ime, panel) { if (panel >= 0) { if (!ime) settled = true else if (settled) panel = -1 } }
    var hushed by remember(dictating) { mutableStateOf(false) }
    LaunchedEffect(ime, dictating) { if (dictating) { if (!ime) hushed = true else if (hushed) dictating = false } }
    KeepCaretVisible(editor, page, scroll)
    CalmBars(calm)

    val mode = when {
        reading -> NoteMode.READ
        brush.active -> NoteMode.DRAW
        selection.item != null -> NoteMode.STICKER
        objects.id != 0 && editor.ink.obj(objects.id) != null -> NoteMode.OBJECT
        else -> NoteMode.TYPE
    }
    // Mencoret atau memilih gambar mengakhiri mendengar, supaya mikrofon tidak menyala lagi tanpa diminta.
    LaunchedEffect(mode) { if (mode != NoteMode.TYPE) dictating = false }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().imePadding()) {
        if (!calm) Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton("Kembali ke daftar catatan") { leave() }
            if (reading) Text("Mode baca", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.weight(1f).padding(start = 4.dp))
            else SaveLabel(session, Modifier.weight(1f).padding(start = 4.dp)) { latestSave() }
            UndoButtons(editor, visible = !reading && (editing || mode != NoteMode.TYPE || editor.canUndo || editor.canRedo)) { selection.select(null); lasso.clear(); haptics.tick() }
            BarIconButton(Icons.Rounded.MoreHoriz, "Pilihan catatan") { open = Open.Menu }
            AnimatedVisibility(reading || editing || mode != NoteMode.TYPE, enter = fadeIn(Nt.motion.quick()), exit = fadeOut(Nt.motion.quick())) {
                BarTextButton(if (reading) "Tulis" else "Selesai", bold = true) { if (reading) reading = false else finish(); haptics.success() }
            }
        }
        if (finding) FindBar(
            editor, onSeek = ::seek, onReplaced = { n -> vm.say(if (n == 0) "Tidak ada yang diganti" else "$n teks diganti") }, onClose = { finding = false; editor.find(""); focusManager.clearFocus() }
        )
        AnimatedVisibility(session.split, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Row(Modifier.fillMaxWidth().background(c.accentWash).padding(start = Nt.space.page, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Catatan ini juga diubah dari laptop. Versi laptop disimpan sebagai catatan terpisah.",
                    fontSize = Nt.size.footnote, color = c.label, modifier = Modifier.weight(1f).padding(vertical = 10.dp)
                )
                BarTextButton("Oke") { session.split = false }
            }
        }
        val tone = editor.sheet.paper.tone
        if (tone != PaperTone.DEFAULT) Hairline()

        val fling = ScrollableDefaults.flingBehavior()
        val currentInput by rememberUpdatedState(drawInput)
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { page.viewport = it.height; page.viewportWidth = it.width }) {
            OnPaper(tone) {
                NotePage(
                    session, page, live, brush, selection, objects, photoById, voices, animatedKeys, PageMode(reading, calm), titleFocus,
                    PageEvents(
                        onTitleFocus = { titleFocused = it }, onInfo = { open = Open.Info },
                        onSelectSticker = { if (!reading) { closeKeyboard(); objects.clear(); selection.select(it); haptics.tick() } },
                        onSelect = { closeKeyboard(); panel = -1; selection.select(null); objects.select(it.id); haptics.tick() },
                        onOpen = { o ->
                            when (o.kind) {
                                ObjectKind.IMAGE -> open = Open.Viewer(o.ref)
                                ObjectKind.TABLE -> if (!reading) open = Open.Table(o)
                                ObjectKind.MATH -> if (!reading) open = Open.Math(o)
                            }
                        },
                        onDeleteVoice = { vm.deleteVoice(it) },
                        onSticker = { uri, release -> vm.importSticker(uri, release = release) { place(it, atCaret = true) } },
                        onLink = { url ->
                            val id = NoteLinks.idOf(url)
                            if (id == null) NoteLinks.open(context, url)
                            else if (vm.allNotes.value?.any { it.id == id } != true) vm.say("Catatan yang ditautkan sudah tidak ada")
                            else if (id != session.noteId) { save(); actions.onFollow(session.noteId, id) }
                        },
                        onLinkNote = { open = Open.NotePick }, onTemplates = { open = Open.Templates }
                    )
                )
                if (brush.active) {
                    val pageColors by rememberUpdatedState(Nt.colors)
                    Box(
                        Modifier.fillMaxSize().semantics { contentDescription = "Halaman untuk dicoret" }
                            .inkInput(editor, page, live, brush, lasso, ruler, { currentInput }, { pageColors }, scope, fling)
                    )
                    LassoOverlay(editor, page, lasso, Modifier.fillMaxSize())
                    RulerOverlay(ruler, Modifier.fillMaxSize())
                }
            }
            if (calm) BarIconButton(Icons.Rounded.Close, "Keluar dari mode fokus", Modifier.align(Alignment.TopEnd).padding(6.dp), tint = c.tertiaryLabel) { calm = false }
        }

        // Satu bilah yang berganti isi; tingginya di luar halaman, jadi tulisan tidak pernah tertutup.
        AnimatedContent(mode, transitionSpec = { fadeIn(Nt.motion.quick()) togetherWith fadeOut(Nt.motion.quick()) }, label = "bar") { m ->
            when (m) {
                NoteMode.READ -> Box(Modifier.fillMaxWidth().navigationBarsPadding())
                NoteMode.DRAW -> InkToolbar(
                    brush, drawInput, onDrawInput, ruler.visible, page.zoom > 1f,
                    InkCommands(
                        onType = { draw(false); editor.view?.openKeyboard() }, onPaper = { draw(false); showPanel(3) },
                        onRuler = { ruler.toggle(page) }, onResetZoom = { page.resetZoom() }
                    ), Modifier.navigationBarsPadding()
                )
                NoteMode.STICKER -> {
                    val key = selection.item?.key
                    StickerBar(
                        editor, page, selection, starred = key in starredKeys,
                        onStar = { if (key != null) { vm.starSticker(key, key !in starredKeys); haptics.success() } }, Modifier.navigationBarsPadding()
                    )
                }
                NoteMode.OBJECT -> ObjectBar(
                    editor, page, objects,
                    ObjectActions(
                        onOpen = { open = Open.Viewer(it.ref) }, onCrop = { open = Open.Crop(it) }, onCaption = { open = Open.Caption(it) },
                        onAnnotate = { o ->
                            if (brush.tool == null || brush.lasso) brush.use(InkTool.PEN)
                            brush.active = true
                            page.zoomTo(page.box(o, density.density), density.density)
                        },
                        onReplace = { o -> replacing = o.id; withNoteId(actions.onPickPhoto) }, onText = { open = Open.PhotoText(it) },
                        onStraighten = { o -> photoById[o.ref]?.let { photo -> replacing = o.id; withNoteId { id -> actions.onStraighten(photo, id) } } },
                        onEdit = { open = if (it.kind == ObjectKind.TABLE) Open.Table(it) else Open.Math(it) },
                        onDelete = { o -> objects.clear(); editor.removeObject(o) }
                    ), Modifier.navigationBarsPadding()
                )
                NoteMode.TYPE -> if (dictating) DictationBar(
                    editor, private = false, mic = actions.onMic, onRecord = { withNoteId(actions.onRecordVoice) }, onSay = vm::say, onClose = { dictating = false }, Modifier.navigationBarsPadding()
                ) else if (!calm || editing) Column(Modifier.navigationBarsPadding()) {
                    NoteToolbar(
                        editor, choices.tools, commands, panel >= 0, onPanel = { showPanel(if (panel >= 0) panel else 0) },
                        onInsert = { open = Open.Insert }, onDraw = { haptics.tap(); brush.active = true }, onCommand = { haptics.tick() }
                    )
                    if (panel >= 0) FormatPanel(
                        editor, choices, userFonts, panel, onAllFonts = { open = Open.Fonts(it) }, onTools = { open = Open.Tools }, onSay = vm::say, onClose = { panel = -1; editor.view?.openKeyboard() }
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------ lembar dan dialog
    val close = { open = null }
    when (val o = open) {
        null -> Unit
        Open.Insert -> InsertSheet(
            PhotoSources({ addPhoto(actions.onPickPhoto) }, { addPhoto(actions.onTakePhoto) }, { addPhoto(actions.onPickPhotoSystem) }, { addPhoto(actions.onBoard) }),
            onTool = { it.use(editor, commands) }, onTemplates = { open = Open.Templates }, onDismiss = close
        )
        Open.Menu -> NoteMenuSheet(
            session, meta?.favorite == true, meta?.locked == true, reading,
            listOf(Tile(Icons.Rounded.Style, "Kartu hafalan") { closeKeyboard(); save(); open = Open.Cards }),
            NoteMenuActions(
                onRead = { finish(); reading = !reading }, onFocus = { finish(); calm = true }, onFind = { finish(); finding = true }, onInfo = { open = Open.Info },
                onVersions = { save(); open = Open.Versions }, onFavorite = { withNoteId { id -> vm.setFavorite(id, meta?.favorite != true) } },
                onLock = {
                    val on = meta?.locked != true
                    val run = { withNoteId { id -> vm.unlocked = vm.unlocked + id; vm.setLocked(id, on) } }
                    if (on) actions.onNeedLock(run) else run()
                },
                onTemplate = { open = Open.SaveTemplate }, onExport = { save(); open = Open.Export },
                onDelete = {
                    // Langsung ke Tempat sampah; bisa diurungkan dari daftar.
                    closeKeyboard()
                    vm.deleteFromEditor(session.request())
                    session.discarded = true
                    haptics.success()
                    onBack()
                }
            ), close
        )
        Open.Info -> {
            val tags by vm.allTags.collectAsStateWithLifecycle()
            val folders by vm.folders.collectAsStateWithLifecycle()
            val subjects by vm.subjects.collectAsStateWithLifecycle()
            val tasks by vm.tasks.collectAsStateWithLifecycle()
            val links by vm.links.collectAsStateWithLifecycle()
            val docs by vm.docs.collectAsStateWithLifecycle()
            val id = session.noteId
            val backlinks = remember(allNotesNow, id) { if (id == 0L) emptyList() else allNotesNow.orEmpty().filter { it.id != id && it.content.contains("(${NoteLinks.to(id)})") } }
            NoteInfoSheet(
                session, photos.size, tags,
                NoteTies(
                    folders, subjects, meta?.subjectId, { s -> withNoteId { vm.setSubject(it, s) } },
                    tasks, remember(links, id) { links.filter { it.noteId == id }.map { it.taskId }.toSet() }, { task, on -> withNoteId { vm.setTask(it, task, on) } },
                    docs.filter { it.noteId == id && id != 0L }, { doc -> leave(); actions.onOpenDoc(doc, session.noteId) },
                    backlinks, { to -> save(); actions.onFollow(session.noteId, to) }
                )
            ) { close(); save() }
        }
        Open.Cards -> {
            val picked = editor.selStart != editor.selEnd
            val found = remember(o) {
                if (picked) com.notara.app.data.CardMath.suggest(editor.rich.slice(editor.selStart, editor.selEnd))
                else com.notara.app.data.CardMath.suggest(editor.rich, editor.ink.objects.filter { it.kind == ObjectKind.TABLE }.map { TableData.decode(it.text) })
            }
            CardDraftSheet(
                androidx.lifecycle.viewmodel.compose.viewModel(), found, session.noteId, meta?.subjectId,
                empty = "Notara mengenali baris seperti \"Osmosis: perpindahan air\", pertanyaan dan jawabannya, serta kata yang distabilo. Kamu juga bisa menulis kartunya sendiri.",
                start = if (picked && found.isEmpty()) editor.rich.text.substring(editor.selStart, editor.selEnd).take(300) else "", onDismiss = close
            )
        }
        Open.Stickers -> StickerSheet(
            stickers = stickers, onDismiss = close, onPick = { close(); place(it) }, onPickFile = { uri -> close(); vm.importSticker(uri) { place(it) } },
            onStar = { key, on -> vm.starSticker(key, on) }, onStarFile = { uri -> vm.importSticker(uri, starred = true); haptics.success() }, onPickFolder = actions.onPickStickerFolder
        )
        Open.Tools -> ToolsSheet(choices, close)
        Open.Templates -> {
            val own by vm.templates.collectAsStateWithLifecycle()
            TemplateSheet(own, vm::deleteTemplate, close, onOwn = { close(); useTemplate(session, it) }) { close(); useTemplate(session, it) }
        }
        Open.Versions -> {
            val versions by remember(session.noteId) { vm.versions(session.noteId) }.collectAsStateWithLifecycle(null)
            VersionsSheet(versions, close) { v ->
                close()
                vm.restoreVersion(v) { note, files -> session.load(note, files.ink, files.format); haptics.success() }
            }
        }
        Open.Export -> {
            var busy by remember { mutableStateOf(false) }
            ExportSheet(busy, close) { kind ->
                busy = true
                vm.export(context, session, kind, photoById) { close() }
            }
        }
        Open.Link -> LinkDialog(
            editor.activeLink, needsLabel = editor.selStart == editor.selEnd && editor.activeLink.isEmpty(), close, onRemove = { close(); editor.setLink("") }
        ) { url, label -> close(); editor.setLink(url, label) }
        Open.NotePick -> {
            val notes by vm.allNotes.collectAsStateWithLifecycle()
            NotePickerSheet("Tautkan ke catatan", notes.orEmpty().filter { it.id != session.noteId }, close) { n -> close(); editor.linkNote(n.title.ifBlank { "Tanpa judul" }, n.id) }
        }
        Open.SaveTemplate -> {
            var name by rememberSaveable { mutableStateOf(session.title.text.trim()) }
            com.notara.app.ui.kit.NtDialog("Simpan sebagai template", close, confirmText = "Simpan", confirmEnabled = name.isNotBlank(), onConfirm = {
                close()
                vm.saveTemplate(name, session)
                haptics.success()
            }) {
                Text("Isi, format, tabel, dan coretannya ikut. Foto tidak ikut.", fontSize = Nt.size.callout, color = c.secondaryLabel)
                DialogField(name, { name = it }, "Nama template")
            }
        }
        is Open.Fonts -> FontSheet(
            if (!o.whole && editor.selStart != editor.selEnd) "Huruf teks terpilih" else "Huruf catatan",
            if (o.whole) editor.sheet.base.font else editor.activeLook { it.font }?.ifEmpty { editor.sheet.base.font }, choices, userFonts,
            onImport = vm::importFont, onDelete = vm::deleteFont, onDismiss = close
        ) { k ->
            close()
            if (o.whole) editor.tryFont(k, NoteEditorState.FontScope.WHOLE) else editor.tryFont(k)
        }
        is Open.Table -> TableSheet(o.item?.let { TableData.decode(it.text) }, close) { data -> close(); put(o.item, tableObject(o.item, data, editor.sheet.base.font, column)) }
        is Open.Math -> MathSheet(o.item?.text, close) { tex -> close(); put(o.item, mathObject(o.item, tex, column)) }
        is Open.Crop -> photoById[o.item.ref]?.let { photo -> CropDialog(o.item, photo, close) { crop -> close(); editor.putObject(o.item.copy(crop = crop).let { if (it.free) it else it.copy(aspect = it.natural) }) } } ?: close()
        is Open.Caption -> CaptionDialog(o.item.caption, close) { text -> close(); editor.ink.obj(o.item.id)?.let { editor.putObject(it.copy(caption = text)) } }
        is Open.PhotoText -> photoById[o.item.ref]?.let { photo ->
            val texts by vm.photoTexts.collectAsStateWithLifecycle()
            PhotoTextSheet(photo, texts[photo.id], onRead = { vm.setPhotoText(photo.id, it) }, onDismiss = close) { text -> close(); objects.clear(); editor.insertBelow(o.item.para, text) }
        } ?: close()
        is Open.Viewer -> {
            val shown = editor.ink.objects.filter { it.kind == ObjectKind.IMAGE }.mapNotNull { photoById[it.ref] }.distinctBy { it.id }
            PhotoViewerDialog(
                attachments = shown, startIndex = shown.indexOfFirst { it.id == o.photo }.coerceAtLeast(0), onDismiss = close,
                onShare = actions.onSharePhoto, onDelete = { a -> objects.clear(); editor.ink.objects.filter { it.ref == a.id }.forEach { editor.removeObject(it) } }
            )
        }
    }
}

/** Pakai kerangka: mengisi catatan kosong, atau ditambahkan di bawah kursor. */
private fun useTemplate(session: NoteSession, t: NoteTemplate) {
    if (session.title.text.isBlank()) t.title(Fmt.dayMonth(System.currentTimeMillis())).let { session.title = TextFieldValue(it, TextRange(it.length)) }
    val editor = session.editor
    if (editor.isEmpty) editor.change(RichText.parse(t.markdown), 0, 0, sheet = t.paper?.let { editor.sheet.copy(paper = it) } ?: editor.sheet) else editor.insertRich(RichText.parse(t.markdown))
}

private fun useTemplate(session: NoteSession, t: UserTemplate) {
    val editor = session.editor
    val (rich, sheet) = com.notara.app.data.NoteFormat.decode(t.format, RichText.parse(t.content))
    if (editor.isEmpty) {
        if (session.title.text.isBlank()) session.title = TextFieldValue(t.name, TextRange(t.name.length))
        editor.change(rich, 0, 0, ink = t.ink?.let { InkDoc.decode(NoteInk.unpack(it)) } ?: editor.ink, sheet = sheet)
    } else editor.insertRich(rich)
}

/** Mode fokus menyembunyikan bilah sistem; muncul lagi begitu keluar. */
@Composable
internal fun CalmBars(calm: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    val window = LocalContext.current.findFragmentActivity()?.window ?: return
    DisposableEffect(calm) {
        val bars = androidx.core.view.WindowCompat.getInsetsController(window, view)
        if (calm) {
            bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (calm) bars.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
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
            session.title.text; session.editor.rich; session.editor.ink; session.editor.sheet; session.category; session.folder; session.tags; session.pinned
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
internal fun KeepCaretVisible(editor: NoteEditorState, page: PageGeometry, scroll: ScrollState) {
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
