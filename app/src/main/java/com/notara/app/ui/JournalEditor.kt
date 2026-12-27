package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.TextFormat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Diary
import com.notara.app.data.Guides
import com.notara.app.data.JournalMedia
import com.notara.app.data.JournalTime
import com.notara.app.data.JournalVoice
import com.notara.app.data.Keys
import com.notara.app.data.NoteFormat
import com.notara.app.data.PaperTone
import com.notara.app.data.RichText
import com.notara.app.data.HabitMath
import com.notara.app.data.SaveClock
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.MoreLink
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Lembar yang sedang terbuka di atas halaman curhatan; paling banyak satu. */
internal sealed interface DiaryOpen {
    data object When : DiaryOpen
    data object Guide : DiaryOpen
    data object Finish : DiaryOpen
    data object Menu : DiaryOpen
    data object Cause : DiaryOpen
    data object Delete : DiaryOpen
    class Forget(val key: String) : DiaryOpen
    class Fonts(val whole: Boolean) : DiaryOpen
    class Photo(val at: Int) : DiaryOpen
}

/**
 * v3.1: halaman menulis curhatan. [pageId] 0 = curhatan baru di hari [dayKey], dibuka dari tombol + di Jurnal tanpa menu
 * perantara. Tulisannya disimpan sendiri sesaat setelah berhenti mengetik, dan paling lama lima detik sekali.
 */
@Composable
fun JournalEditor(pageId: Long, dayKey: Int, template: String, mood: Int, emotions: String, vm: JournalViewModel, notes: NotesViewModel, actions: NoteActions, onBack: () -> Unit) {
    val key = rememberSaveable { Random.nextLong() }
    var currentId by rememberSaveable { mutableLongStateOf(pageId) }
    var ready by remember { mutableStateOf(false) }
    // Masih ada di memori saat layar diputar atau setelah kuncinya diminta lagi: lanjutkan yang itu, bukan salinan lamanya.
    fun live() = vm.session?.takeIf { it.key == key }
    // Halaman, kunci, dan huruf bawaannya dibaca sekali sebelum bisa ditulisi.
    val first by produceState<com.notara.app.data.JournalPage?>(null) {
        value = runCatching { if (currentId != 0L) vm.load(currentId) else null }.getOrNull()
            // Jurnal dari versi lama dan dari laptop belum punya pilihan huruf: tampil seperti buku harian, bukan seperti catatan.
            ?.let { if (it.format.isEmpty()) it.copy(format = NoteFormat.encode(RichText.EMPTY, JournalViewModel.START)) else it }
            ?: Diary.blank(dayKey).copy(template = template, mood = mood, emotions = emotions, format = NoteFormat.encode(RichText.EMPTY, runCatching { vm.newSheet() }.getOrDefault(JournalViewModel.START)))
        ready = true
    }
    val page = first
    if (!ready || page == null) { Box(Modifier.fillMaxSize().background(Nt.colors.background)); return }
    val all by vm.pages.collectAsStateWithLifecycle()
    val locked = remember(all, currentId) { currentId != 0L && all?.firstOrNull { it.id == currentId }?.locked ?: page.locked }
    if (locked && currentId !in vm.unlocked) {
        actions.gate("Curhatan terkunci", { vm.unlocked = vm.unlocked + currentId }, onBack)
        return
    }
    val session = rememberSaveable(saver = DiarySession.saver(::live)) { live() ?: DiarySession(key, page) }
    remember(session) { vm.session = session }
    LaunchedEffect(session.id) { if (session.id != 0L) currentId = session.id }
    DiaryPage(session, locked, vm, notes, actions, onBack)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiaryPage(session: DiarySession, wasLocked: Boolean, vm: JournalViewModel, notes: NotesViewModel, actions: NoteActions, onBack: () -> Unit) {
    val c = Nt.colors
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    val editor = session.editor
    val scroll = rememberScrollState()
    val page = remember(editor) { PageGeometry(editor, scroll) }
    var open by remember { mutableStateOf<DiaryOpen?>(null) }
    /** Panel huruf terbuka di tab ini; -1 = tertutup. */
    var panel by rememberSaveable { mutableIntStateOf(-1) }
    /** Sedang ngomong jadi tulisan. */
    var dictating by remember { mutableStateOf(false) }
    var calm by rememberSaveable { mutableStateOf(false) }
    var titleFocused by remember { mutableStateOf(false) }
    var causesOpen by rememberSaveable { mutableStateOf(false) }
    val editing = titleFocused || editor.focused

    val allMedia by vm.media.collectAsStateWithLifecycle()
    val media = if (session.id == 0L) emptyList() else allMedia[session.id].orEmpty()
    val photos = remember(media) { media.filter { !it.voice } }
    val voices = remember(media) { media.filter { it.voice } }
    val name by vm.name.collectAsStateWithLifecycle()
    val own by vm.ownCauses.collectAsStateWithLifecycle()
    val pages by vm.pages.collectAsStateWithLifecycle()
    val stored = remember(pages, session.id) { pages?.firstOrNull { it.id == session.id } }
    val personal by vm.choicesFlow.collectAsStateWithLifecycle()
    val choices = remember(personal) { vm.choices(personal) }
    val userFonts by notes.userFonts.collectAsStateWithLifecycle()
    val guide = remember(session.template) { Guides.of(session.template) }
    val hasMedia by rememberUpdatedState(media.isNotEmpty())

    fun save() = vm.save(session)
    AutoSaveDiary(session, ::save)

    fun closeKeyboard() { editor.view?.closeKeyboard(); focus.clearFocus() }
    fun leave() { closeKeyboard(); vm.leave(session, hasMedia); onBack() }
    fun finish() {
        closeKeyboard()
        panel = -1
        haptics.success()
        // Curhatan lama cukup disimpan. Yang baru ditawari menambah sesuatu, semuanya boleh dilewati.
        if (session.fresh && (!session.blank || hasMedia)) { save(); open = DiaryOpen.Finish } else leave()
    }
    /** Foto dan rekaman butuh curhatan yang sudah punya nomor, walau masih kosong. */
    fun attach(use: (Long) -> Unit) = vm.save(session, force = true) { id -> if (id != 0L) use(Diary.ownerOf(id)) else vm.say("Belum bisa ditambahkan, coba sekali lagi") }
    fun showPanel(tab: Int) {
        if (panel == tab) { panel = -1; editor.view?.openKeyboard(); return }
        if (!editor.focused) editor.view?.requestFocus()
        editor.view?.hideKeyboard()
        panel = tab
    }
    /** Pertanyaan ditulis tebal di akhir, dan kursor siap di bawahnya. */
    fun ask(question: String) { editor.append("**$question**\n"); editor.view?.openKeyboard() }

    LaunchedEffect(session) {
        if (session.fresh && session.blank && editor.isEmpty) {
            // Pertanyaan pertama langsung tersedia; selebihnya muncul satu per satu di atas papan ketik.
            if (guide.questions.isNotEmpty()) ask(guide.questions.first()) else { delay(180); editor.view?.openKeyboard() }
        }
    }
    LaunchedEffect(titleFocused) { if (titleFocused) panel = -1 }
    val ime = WindowInsets.isImeVisible
    var settled by remember(panel >= 0) { mutableStateOf(false) }
    LaunchedEffect(ime, panel) { if (panel >= 0) { if (!ime) settled = true else if (settled) panel = -1 } }
    var hushed by remember(dictating) { mutableStateOf(false) }
    LaunchedEffect(ime, dictating) { if (dictating) { if (!ime) hushed = true else if (hushed) dictating = false } }
    KeepCaretVisible(editor, page, scroll)
    CalmBars(calm)
    LaunchedEffect(panel) { if (panel < 0) leaveFontTrial(editor, userFonts, vm::say) }
    BackHandler { if (panel >= 0) panel = -1 else if (calm) calm = false else leave() }

    val tone = editor.sheet.paper.tone
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding().imePadding()) {
        if (!calm) Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton("Kembali ke Jurnal") { leave() }
            DiarySaveLabel(session, Modifier.weight(1f).padding(start = 4.dp)) { save() }
            UndoButtons(editor, visible = editing || editor.canUndo || editor.canRedo) { haptics.tick() }
            BarIconButton(Icons.Rounded.MoreHoriz, "Pilihan curhatan") { closeKeyboard(); open = DiaryOpen.Menu }
            BarTextButton("Selesai", bold = true) { finish() }
        }
        if (tone != PaperTone.DEFAULT) Hairline()
        Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { page.viewport = it.height; page.viewportWidth = it.width }) {
            OnPaper(tone) {
                val p = Nt.colors
                var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                Box(Modifier.fillMaxSize().background(p.background).clipToBounds()) {
                    Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().onGloballyPositioned { coords = it; page.width = it.size.width }) {
                            PaperLayer(editor.sheet.paper, page, Modifier.fillMaxWidth().height(with(density) { page.viewport.toDp() }))
                            Column(Modifier.fillMaxWidth()) {
                                AnimatedVisibility(!calm, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                    DiaryHead(session, name, onWhen = { closeKeyboard(); open = DiaryOpen.When })
                                }
                                DiaryTitle(session, calm, Modifier.padding(horizontal = Nt.space.page)) { titleFocused = it }
                                RichTextBox(
                                    state = editor, placeholder = if (guide.questions.isEmpty()) Guides.PLACEHOLDER else guide.placeholder, minHeight = if (photos.isEmpty() && voices.isEmpty()) with(density) { (page.viewport * 0.36f).toDp() }.coerceAtLeast(160.dp) else 96.dp,
                                    modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 6.dp).onGloballyPositioned { me ->
                                        coords?.takeIf { it.isAttached && me.isAttached }?.let {
                                            val at = it.localPositionOf(me, Offset.Zero)
                                            page.bodyTop = at.y; page.bodyLeft = at.x; page.bodyWidth = me.size.width.toFloat()
                                        }
                                    }.semantics { contentDescription = "Isi curhatan" },
                                    events = TextBoxEvents(onCheckTap = { haptics.tap() }, onFull = { vm.say("Halaman ini sudah sangat panjang. Lanjutkan di curhatan baru.") })
                                )
                                if (photos.isNotEmpty()) AttachmentStrip(
                                    photos.map { it.asPhoto() }, onOpen = { closeKeyboard(); open = DiaryOpen.Photo(it) }, onShare = actions.onSharePhoto,
                                    onDelete = { a -> photos.firstOrNull { it.id == a.id }?.let(vm::deleteMedia) }, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 10.dp), thumb = 116.dp
                                )
                                if (voices.isNotEmpty()) VoiceStrip(
                                    remember(voices) { voices.map { it.asVoice() } }, onDelete = { v -> voices.firstOrNull { -it.id == v.id }?.let(vm::deleteMedia) },
                                    modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 6.dp)
                                )
                                if (session.selfNote.isNotBlank()) SelfNote(session.selfNote) { closeKeyboard(); open = DiaryOpen.Finish }
                                AnimatedVisibility(!calm, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                                    CausePart(session, own, causesOpen || session.causes.isNotEmpty(), { causesOpen = true }, { closeKeyboard(); open = DiaryOpen.Cause }, { open = DiaryOpen.Forget(it) })
                                }
                                Spacer(Modifier.height(28.dp))
                            }
                        }
                    }
                }
            }
            if (calm) BarIconButton(Icons.Rounded.Close, "Keluar dari mode fokus", Modifier.align(Alignment.TopEnd).padding(6.dp), tint = c.tertiaryLabel) { calm = false }
        }
        if (dictating) DictationBar(
            editor, private = true, mic = actions.onMic, onRecord = { attach(actions.onRecordVoice) }, onSay = vm::say, onClose = { dictating = false }, Modifier.navigationBarsPadding()
        ) else if (!calm || editing) Column(Modifier.background(c.bar).navigationBarsPadding()) {
            val left = remember(editor.rich, guide) { guide.questions.filter { !editor.rich.text.contains(it) } }
            if (guide.questions.isNotEmpty() && left.isNotEmpty() && panel < 0) NextQuestion(left.first(), onSkip = { session.template = "" }) { haptics.tap(); ask(left.first()) }
            DiaryBar(
                editor, panel >= 0, onPanel = { haptics.tick(); showPanel(if (panel >= 0) panel else 0) }, onGallery = { closeKeyboard(); attach(actions.onPickPhoto) }, onCamera = { closeKeyboard(); attach(actions.onTakePhoto) },
                onVoice = { closeKeyboard(); attach(actions.onRecordVoice) },
                onDictate = { haptics.tick(); if (!editor.focused) editor.view?.requestFocus(); editor.view?.hideKeyboard(); panel = -1; dictating = true }, onGuide = { closeKeyboard(); open = DiaryOpen.Guide }, onFocus = { panel = -1; calm = !calm; haptics.tick() }, calm = calm
            )
            if (panel >= 0) FormatPanel(editor, choices, userFonts, panel, onAllFonts = { open = DiaryOpen.Fonts(it) }, onTools = null, onSay = vm::say, onClose = { panel = -1; editor.view?.openKeyboard() })
        }
    }

    val close = { open = null }
    when (val o = open) {
        null -> Unit
        DiaryOpen.When -> WhenSheet(session.at, close) { session.moveTo(it) }
        DiaryOpen.Guide -> GuideSheet(session.template, close) { g ->
            close()
            session.template = g.key
            if (g.questions.isNotEmpty()) ask(g.questions.first()) else editor.view?.openKeyboard()
        }
        DiaryOpen.Finish -> FinishSheet(
            session, vm, locked = stored?.locked ?: wasLocked,
            onLock = { on ->
                val run = { attach { vm.unlocked = vm.unlocked + session.id; vm.change(session.id) { it.copy(locked = on) } } }
                if (on) actions.onNeedLock(run) else run()
            },
            onAnswers = { answers ->
                val part = Guides.withReflection("", answers)
                if (part.isNotEmpty()) { editor.append(part); save() }
            },
            onDismiss = close, onClose = { open = null; leave() }
        )
        DiaryOpen.Menu -> DiaryMenuSheet(
            stored, session.fresh && session.id == 0L, onDismiss = close,
            onFavorite = { attach { vm.change(session.id) { p -> p.copy(favorite = !p.favorite) } } },
            onLock = {
                val on = stored?.locked != true
                val run = { attach { vm.unlocked = vm.unlocked + session.id; vm.change(session.id) { it.copy(locked = on) } } }
                if (on) actions.onNeedLock(run) else run()
            },
            onRecall = { attach { vm.change(session.id) { p -> p.copy(recall = !p.recall) } } },
            onWhen = { open = DiaryOpen.When }, onGuide = { open = DiaryOpen.Guide }, onFocus = { open = null; calm = true }, onSelfNote = { open = DiaryOpen.Finish }, onDelete = { open = DiaryOpen.Delete }
        )
        DiaryOpen.Cause -> CauseDialog(close) { label -> close(); vm.addCause(label) { k -> if (k !in Keys.split(session.causes)) session.causes = Keys.toggle(session.causes, k) } }
        is DiaryOpen.Forget -> com.notara.app.ui.kit.NtAlert(
            "Hapus kategori ini?", "\"${com.notara.app.data.Causes.label(o.key)}\" hilang dari pilihan. Curhatan yang sudah memakainya tetap seperti semula.", "Hapus", destructive = true,
            onConfirm = { vm.removeCause(o.key) }, onDismiss = close
        )
        DiaryOpen.Delete -> com.notara.app.ui.kit.NtAlert(
            "Hapus curhatan ini?", "Dipindah ke Baru dihapus, dan bisa dikembalikan selama 30 hari.", "Hapus", destructive = true,
            onConfirm = { closeKeyboard(); vm.delete(session); onBack() }, onDismiss = close
        )
        is DiaryOpen.Fonts -> FontSheet(
            if (!o.whole && editor.selStart != editor.selEnd) "Huruf teks terpilih" else "Huruf curhatan",
            if (o.whole) editor.sheet.base.font else editor.activeLook { it.font }?.ifEmpty { editor.sheet.base.font }, choices, userFonts, onImport = notes::importFont, onDelete = notes::deleteFont, onDismiss = close
        ) { k ->
            close()
            if (o.whole) editor.tryFont(k, NoteEditorState.FontScope.WHOLE) else editor.tryFont(k)
        }
        is DiaryOpen.Photo -> PhotoViewerDialog(photos.map { it.asPhoto() }, o.at, close, onShare = actions.onSharePhoto, onDelete = { a -> photos.firstOrNull { it.id == a.id }?.let(vm::deleteMedia) })
    }
}

/** Simpan sendiri: setelah berhenti menulis, paling lama lima detik sekali, saat Notara ditinggal, dan saat halaman ditutup. */
@Composable
private fun AutoSaveDiary(session: DiarySession, save: () -> Unit) {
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
            session.title.text; session.editor.rich; session.editor.sheet; session.mood; session.emotions; session.causes; session.selfNote; session.template; session.at
            Any()
        }.collectLatest {
            if ((session.id == 0L && session.blank) || !session.dirty()) { clock.saved(); return@collectLatest }
            session.status = DiaryStatus.WRITING
            delay(clock.touched(android.os.SystemClock.uptimeMillis()))
            clock.saved()
            latest()
        }
    }
}

/** Status penyimpanan, selalu terlihat tetapi tenang. */
@Composable
private fun DiarySaveLabel(session: DiarySession, modifier: Modifier, onRetry: () -> Unit) {
    val c = Nt.colors
    AnimatedContent(session.status, modifier, transitionSpec = { fadeIn(Nt.motion.move()) togetherWith fadeOut(Nt.motion.move()) }, label = "simpan", contentAlignment = Alignment.CenterStart) { s ->
        val bad = s == DiaryStatus.FAILED
        Text(
            when (s) { DiaryStatus.IDLE -> ""; DiaryStatus.WRITING -> "Menyimpan"; DiaryStatus.SAVED -> "Tersimpan"; DiaryStatus.FAILED -> "Belum tersimpan, ketuk untuk coba lagi" },
            fontSize = Nt.size.footnote, color = if (bad) c.red else c.tertiaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = if (bad) Modifier.bounceClick(onClick = onRetry) else Modifier
        )
    }
}

/** Kapan, pertanyaan pembuka, suasana hati, dan emosinya. */
@Composable
private fun DiaryHead(session: DiarySession, name: String, onWhen: () -> Unit) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = Nt.space.page - 8.dp, top = 4.dp).clip(CircleShape).bounceClick(onClick = onWhen).padding(horizontal = 8.dp, vertical = 7.dp)
                .semantics { contentDescription = "Ubah tanggal dan jam" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                Fmt.capitalized(Fmt.fullDate(HabitMath.startOfDayKey(session.dayKey))) + ", " + JournalTime.clock(session.at, session.offsetMin), fontSize = Nt.size.footnote, color = c.secondaryLabel,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
            )
            Icon(Icons.Rounded.Edit, null, tint = c.tertiaryLabel, modifier = Modifier.padding(start = 6.dp).size(13.dp))
        }
        if (session.fresh) Text(
            JournalVoice.heading(name), style = Nt.classic.page, fontSize = Nt.size.display, color = c.label,
            modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 6.dp, bottom = 10.dp).semantics { heading() }
        )
        MoodPicker(session.mood, Modifier.padding(horizontal = 12.dp), size = 40.dp) { session.mood = it }
        AnimatedVisibility(session.mood != 0 || session.emotions.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            FeelingRow(session.mood, session.emotions, Modifier.padding(top = 8.dp)) { session.emotions = it }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun DiaryTitle(session: DiarySession, calm: Boolean, modifier: Modifier, onFocus: (Boolean) -> Unit) {
    val c = Nt.colors
    val style = Nt.classic.own.copy(fontSize = Nt.size.title, color = c.label)
    Box(modifier.padding(top = if (calm) 22.dp else 0.dp, bottom = 4.dp)) {
        if (session.title.text.isEmpty()) Text("Judul, kalau mau", style = style.copy(fontWeight = FontWeight.Normal), color = c.tertiaryLabel)
        BasicTextField(
            value = session.title,
            onValueChange = {
                if (it.text.contains('\n')) { session.title = it.copy(text = it.text.replace("\n", "")); session.editor.view?.openKeyboard() } else session.title = it.copy(text = it.text.take(200))
            },
            textStyle = style, cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
            modifier = Modifier.fillMaxWidth().onFocusChanged { onFocus(it.isFocused) }.semantics { contentDescription = "Judul curhatan" }
        )
    }
}

@Composable
private fun SelfNote(text: String, onClick: () -> Unit) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 10.dp).clip(Nt.shape.medium).background(c.accentWash).bounceClick(pressedScale = 0.99f, onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp)) {
        Text("Pesan untuk diri sendiri", fontSize = Nt.size.caption, color = c.secondaryLabel)
        Text(text, style = Nt.classic.own.copy(fontWeight = FontWeight.Normal), fontSize = Nt.size.body, color = c.label, modifier = Modifier.padding(top = 3.dp))
    }
}

/** Penyebab, terlipat sampai diminta. Boleh dilewati. */
@Composable
private fun CausePart(session: DiarySession, own: List<String>, open: Boolean, onOpen: () -> Unit, onAdd: () -> Unit, onForget: (String) -> Unit) {
    val c = Nt.colors
    Column(Modifier.fillMaxWidth()) {
        Hairline(Modifier.padding(horizontal = Nt.space.page, vertical = 10.dp))
        if (!open) { MoreLink("Ada kaitannya dengan sesuatu?", Modifier.padding(start = 12.dp), onClick = onOpen); return@Column }
        Text("Ada kaitannya dengan", fontSize = Nt.size.small, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 4.dp, bottom = 10.dp))
        CauseChips(session.causes, own, Modifier.padding(horizontal = Nt.space.page), onAdd, onForget) { session.causes = it }
    }
}

/** Pertanyaan berikutnya dari panduan yang dipilih; diketuk = masuk ke halaman. */
@Composable
private fun NextQuestion(question: String, onSkip: () -> Unit, onUse: () -> Unit) {
    val c = Nt.colors
    Hairline()
    Row(Modifier.fillMaxWidth().padding(start = Nt.space.page, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(question, Modifier.weight(1f), transitionSpec = { fadeIn(Nt.motion.move()) togetherWith fadeOut(Nt.motion.quick()) }, label = "tanya") { q ->
            Column(Modifier.fillMaxWidth().bounceClick(pressedScale = 0.99f, onClick = onUse).padding(vertical = 9.dp)) {
                Text("Pertanyaan berikutnya", fontSize = Nt.size.caption, color = c.secondaryLabel)
                Text(q, fontSize = Nt.size.callout, color = c.accent, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        BarIconButton(Icons.Rounded.Close, "Lanjut tanpa pertanyaan", tint = c.tertiaryLabel, onClick = onSkip)
    }
}

/** Bilah menulis: huruf dan kertas, foto, suara, format ringan, bantuan menulis, dan mode fokus. */
@Composable
private fun DiaryBar(
    editor: NoteEditorState, panelOpen: Boolean, onPanel: () -> Unit, onGallery: () -> Unit, onCamera: () -> Unit, onVoice: () -> Unit, onDictate: () -> Unit, onGuide: () -> Unit, onFocus: () -> Unit, calm: Boolean
) {
    val none = remember { EditorCommands() }
    val haptics = rememberHaptics()
    var pick by remember { mutableStateOf(false) }
    Hairline()
    Row(Modifier.fillMaxWidth().height(54.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ToolIcon(Icons.Rounded.TextFormat, "Huruf dan kertas", on = panelOpen, onClick = onPanel)
        Box {
            ToolIcon(Icons.Rounded.Image, "Tambah foto") { haptics.tick(); pick = true }
            NtContextMenu(pick, { pick = false }, listOf(MenuAction("Pilih dari galeri", Icons.Rounded.Image, onClick = onGallery), MenuAction("Ambil foto", Icons.Rounded.PhotoCamera, onClick = onCamera)))
        }
        ToolIcon(Icons.Rounded.Mic, "Rekam suara", onClick = onVoice)
        ToolIcon(Icons.Rounded.RecordVoiceOver, "Ngomong jadi tulisan", onClick = onDictate)
        ToolIcon(Icons.Rounded.AutoStories, "Bantu menulis", onClick = onGuide)
        ToolIcon(Icons.Rounded.CenterFocusWeak, if (calm) "Keluar dari mode fokus" else "Mode fokus", on = calm, onClick = onFocus)
        ToolDivider()
        LightTools.forEach { t ->
            ToolIcon(t.icon, t.label, on = editor.focused && t.isOn(editor)) { haptics.tick(); t.use(editor, none); if (!editor.focused) editor.view?.openKeyboard() }
        }
    }
}

private val LightTools = listOf(EditorTool.BOLD, EditorTool.ITALIC, EditorTool.UNDERLINE, EditorTool.MARK, EditorTool.BULLET, EditorTool.CHECK, EditorTool.QUOTE)
