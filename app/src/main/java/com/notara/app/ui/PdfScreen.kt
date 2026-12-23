package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.notara.app.data.CardMath
import com.notara.app.data.DrawInput
import com.notara.app.data.Note
import com.notara.app.data.RichText
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.GrowIndicator
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.launch

private enum class PdfOpen { MENU, PAGES, TEXT, PAIR, NOTES, CARDS }

/**
 * Membaca, menstabilo, dan mencoret PDF, dengan catatan di sebelahnya bila diminta: atas-bawah saat HP tegak,
 * kiri-kanan saat dimiringkan. [notePane] menampilkan catatan bernomor itu.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfScreen(
    vm: LearnViewModel, docId: Long, notes: List<Note>?, beside: Long, onBeside: (Long) -> Unit, drawInput: DrawInput, onDrawInput: (DrawInput) -> Unit,
    onClose: () -> Unit, notePane: @Composable (id: Long) -> Unit
) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val brush = remember { InkBrush(context) }
    LaunchedEffect(docId) { vm.open(docId) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.keepPage() }
    BackHandler { if (brush.active) brush.active = false else onClose() }

    val reading = vm.reading?.takeIf { it.doc.id == docId }
    if (reading == null) {
        Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
            BackButton { onClose() }
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                val problem = vm.problem
                if (problem == null) GrowIndicator() else Text(problem, fontSize = Nt.size.body, color = c.secondaryLabel, modifier = Modifier.padding(40.dp))
            }
        }
        return
    }
    val pages = reading.pages
    var open by remember { mutableStateOf<PdfOpen?>(null) }
    var pageText by remember { mutableStateOf("") }
    // Catatan yang sudah dibuang dari daftar tidak dibuka di sebelah.
    val pane = beside.takeIf { id -> id != 0L && notes?.any { it.id == id } != false } ?: 0L
    fun split() {
        haptics.tap()
        when {
            pane != 0L -> onBeside(0L)
            reading.doc.noteId != null && notes?.any { it.id == reading.doc.noteId } == true -> onBeside(reading.doc.noteId)
            else -> open = PdfOpen.PAIR
        }
    }
    fun pair(id: Long) { vm.update(reading.doc.id) { it.copy(noteId = id) }; onBeside(id) }

    val reader: @Composable (Modifier, Boolean) -> Unit = { modifier, bottomFree ->
        Column(modifier.background(c.background).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton("Tutup PDF") { onClose() }
                Column(Modifier.weight(1f).clip(Nt.shape.small).bounceClick { open = PdfOpen.PAGES }.padding(horizontal = 6.dp, vertical = 3.dp)) {
                    Text(reading.doc.title, fontSize = Nt.size.callout, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Halaman ${pages.page + 1} dari ${pages.count}", style = Nt.text.number, fontSize = Nt.size.caption, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (brush.active) {
                    val scope = rememberCoroutineScope()
                    fun show(page: Int?) { haptics.tick(); if (page != null && pages.list.layoutInfo.visibleItemsInfo.none { it.index == page }) scope.launch { pages.list.animateScrollToItem(page) } }
                    BarIconButton(Icons.AutoMirrored.Rounded.Undo, "Urungkan", tint = if (pages.canUndo) c.label else c.tertiaryLabel) { show(pages.undo()) }
                    BarIconButton(Icons.AutoMirrored.Rounded.Redo, "Ulangi", tint = if (pages.canRedo) c.label else c.tertiaryLabel) { show(pages.redo()) }
                }
                if (brush.active) BarTextButton("Selesai", bold = true) { brush.active = false; haptics.success() }
                else {
                    BarIconButton(Icons.Rounded.Draw, "Coret dan stabilo") { haptics.tap(); brush.active = true }
                    BarIconButton(Icons.Rounded.VerticalSplit, if (pane != 0L) "Tutup catatan di sebelah" else "Buka catatan di sebelah", tint = if (pane != 0L) c.accent else c.label) { split() }
                    BarIconButton(Icons.Rounded.MoreHoriz, "Pilihan PDF") { open = PdfOpen.MENU }
                }
            }
            Hairline()
            val live = remember(reading) { LiveStroke() }
            PdfPages(pages, brush, live, drawInput, {}, Modifier.weight(1f).fillMaxWidth())
            AnimatedVisibility(brush.active, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                InkToolbar(
                    brush, drawInput, onDrawInput, ruler = false, zoomed = pages.zoom > 1f,
                    InkCommands(onType = { brush.active = false }, onResetZoom = pages::resetZoom, lasso = false, typeIcon = Icons.Rounded.AutoStories, typeLabel = "Kembali membaca"),
                    if (bottomFree) Modifier.navigationBarsPadding() else Modifier
                )
            }
        }
    }

    // Perbandingan luasnya digeser dengan pegangan di tengah.
    var share by rememberSaveable { mutableFloatStateOf(0.5f) }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.background).imePadding()) {
        val wide = maxWidth
        val high = maxHeight
        val sideways = maxWidth > maxHeight && maxWidth >= 600.dp
        if (pane == 0L) reader(Modifier.fillMaxSize(), true)
        else if (sideways) Row(Modifier.fillMaxSize()) {
            reader(Modifier.weight(share).fillMaxHeight(), true)
            SplitHandle(wide, vertical = true) { share = (share + it).coerceIn(0.28f, 0.72f) }
            Box(Modifier.weight(1 - share).fillMaxHeight()) { key(pane) { notePane(pane) } }
        } else Column(Modifier.fillMaxSize()) {
            reader(Modifier.weight(share).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars), false)
            SplitHandle(high, vertical = false) { share = (share + it).coerceIn(0.22f, 0.75f) }
            Box(Modifier.weight(1 - share).fillMaxWidth().consumeWindowInsets(WindowInsets.statusBars)) { key(pane) { notePane(pane) } }
        }
        vm.exporting?.let { ExportProgress(it) }
    }

    val close = { open = null }
    when (open) {
        null -> Unit
        PdfOpen.MENU -> PdfMenu(
            marked = pages.marked.isNotEmpty(), paired = pane != 0L || reading.doc.noteId != null, onDismiss = close, onPages = { open = PdfOpen.PAGES }, onText = { open = PdfOpen.TEXT },
            onPair = { open = PdfOpen.PAIR }, onShare = { inked -> close(); vm.share(context, inked) }
        )
        PdfOpen.PAGES -> PageGrid(pages, close)
        PdfOpen.TEXT -> PageTextSheet(vm, pages.page, close) { pageText = it; open = PdfOpen.CARDS }
        PdfOpen.CARDS -> CardDraftSheet(
            vm, remember(pageText) { CardMath.suggest(RichText.parse(pageText)) }, noteId = reading.doc.noteId, subjectId = reading.doc.subjectId,
            empty = "Tidak ditemukan pasangan istilah dan penjelasan di halaman ini. Kamu tetap bisa menulis kartunya sendiri.", onDismiss = close
        )
        PdfOpen.PAIR -> NtSheet(onDismissRequest = close) {
            SheetTitle("Catatan di sebelah PDF", "Baca sambil menulis. Catatan pasangannya diingat untuk PDF ini.")
            NtSection(Modifier.padding(bottom = 26.dp)) {
                NtRow("Catatan baru", subtitle = "Diberi judul sama dengan PDF-nya", onClick = { close(); vm.pairNew(reading.doc, onBeside) })
                SectionDivider()
                NtRow("Pilih catatan yang ada", chevron = true, onClick = { open = PdfOpen.NOTES })
            }
        }
        PdfOpen.NOTES -> NotePickerSheet("Pilih catatan", notes.orEmpty(), close) { n -> close(); pair(n.id) }
    }
}

/** Pegangan di antara dua bagian layar belah. [onMove] menerima bagian layar yang digeser (0..1). */
@Composable
private fun SplitHandle(room: Dp, vertical: Boolean, onMove: (Float) -> Unit) {
    val c = Nt.colors
    val whole = with(androidx.compose.ui.platform.LocalDensity.current) { room.toPx() }.coerceAtLeast(1f)
    val drag = rememberDraggableState { px -> onMove(px / whole) }
    val modifier = if (vertical) Modifier.fillMaxHeight().width(20.dp) else Modifier.fillMaxWidth().height(20.dp)
    Box(
        modifier.background(c.bar).draggable(drag, if (vertical) Orientation.Horizontal else Orientation.Vertical).semantics { contentDescription = "Geser untuk mengatur luas PDF dan catatan" },
        Alignment.Center
    ) { Box((if (vertical) Modifier.width(4.dp).height(40.dp) else Modifier.width(40.dp).height(4.dp)).clip(CircleShape).background(c.tertiaryLabel)) }
}

@Composable
private fun ExportProgress(done: Float) {
    val c = Nt.colors
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).bounceClick(pressedScale = 1f) { }, Alignment.Center) {
        Column(Modifier.padding(40.dp).clip(Nt.shape.large).background(c.elevated).padding(24.dp).width(220.dp)) {
            Text("Menyiapkan PDF…", fontSize = Nt.size.body, color = c.label)
            StemProgress(done, Modifier.fillMaxWidth().padding(top = 14.dp), description = "${(done * 100).toInt()} persen")
        }
    }
}

@Composable
private fun PdfMenu(marked: Boolean, paired: Boolean, onDismiss: () -> Unit, onPages: () -> Unit, onText: () -> Unit, onPair: () -> Unit, onShare: (Boolean) -> Unit) {
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle("PDF")
        NtSection {
            NtRow("Lihat semua halaman", chevron = true, onClick = onPages)
            SectionDivider()
            NtRow("Ambil teks halaman ini", subtitle = "Untuk disalin atau dijadikan kartu hafalan", chevron = true, onClick = onText)
            SectionDivider()
            NtRow(if (paired) "Ganti catatan pasangan" else "Pasangkan dengan catatan", chevron = true, onClick = onPair)
        }
        NtSection(Modifier.padding(bottom = 26.dp), footer = if (marked) "Salinan dengan coretan menyimpan tiap halaman sebagai gambar, jadi teksnya tidak bisa dipilih lagi." else null) {
            if (marked) { NtRow("Bagikan dengan coretan", onClick = { onShare(true) }); SectionDivider() }
            NtRow(if (marked) "Bagikan PDF aslinya" else "Bagikan PDF", onClick = { onShare(false) })
        }
    }
}

/** Semua halaman kecil-kecil; yang bercoret ditandai. */
@Composable
private fun PageGrid(pages: PdfPageState, onDismiss: () -> Unit) {
    val c = Nt.colors
    val scope = rememberCoroutineScope()
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle("Halaman", if (pages.marked.isEmpty()) null else "${pages.marked.size} halaman berisi coretan, bertanda titik.")
        LazyVerticalGrid(
            GridCells.Adaptive(96.dp), Modifier.fillMaxWidth().heightIn(max = 540.dp).padding(horizontal = Nt.space.sheet), rememberLazyGridState((pages.page - 3).coerceAtLeast(0)),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items((0 until pages.count).toList(), key = { it }) { i ->
                val image by produceState(pages.images.any(i), i) { if (value == null) value = pages.images.load(i, THUMB) }
                Column(Modifier.bounceClick { onDismiss(); scope.launch { pages.list.scrollToItem(i) } }.semantics { contentDescription = "Buka halaman ${i + 1}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio((1 / pages.ratio(i)).coerceIn(0.4f, 2.5f)).clip(RoundedCornerShape(6.dp)).background(Color.White)
                            .border(if (i == pages.page) 2.dp else 1.dp, if (i == pages.page) c.accent else c.separator, RoundedCornerShape(6.dp))
                    ) { image?.let { Image(it, null, Modifier.fillMaxSize()) } }
                    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = Nt.text.number, fontSize = Nt.size.footnote, color = if (i == pages.page) c.accent else c.secondaryLabel)
                        if (i in pages.marked) Box(Modifier.padding(start = 5.dp).size(6.dp).clip(CircleShape).background(c.accent))
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private const val THUMB = 240

/** Teks satu halaman, dibaca di HP saat diminta. */
@Composable
private fun PageTextSheet(vm: LearnViewModel, page: Int, onDismiss: () -> Unit, onCards: (String) -> Unit) {
    val c = Nt.colors
    val clipboard = LocalClipboardManager.current
    val read by produceState<Result<String>?>(null, page) { value = runCatching { vm.readPage(page) } }
    NtSheet(onDismissRequest = onDismiss) {
        SheetTitle("Teks halaman ${page + 1}", "Dibaca di HP ini, tanpa internet.")
        val text = read?.getOrNull()
        when {
            read == null -> Row(Modifier.fillMaxWidth().padding(36.dp), Arrangement.Center, Alignment.CenterVertically) {
                GrowIndicator()
                Text("Membaca halaman…", fontSize = Nt.size.body, color = c.secondaryLabel, modifier = Modifier.padding(start = 12.dp))
            }
            text.isNullOrBlank() -> Text(
                if (text == null) "Halaman ini gagal dibaca. Coba sekali lagi." else "Tidak ada teks cetak yang terbaca di halaman ini.", fontSize = Nt.size.body, color = c.label, modifier = Modifier.padding(Nt.space.page)
            )
            else -> {
                SelectionContainer(Modifier.padding(horizontal = Nt.space.sheet, vertical = 8.dp).fillMaxWidth().heightIn(max = 340.dp).clip(Nt.shape.medium).background(c.fill).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text(text, fontSize = Nt.size.body, color = c.label)
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
                    NtFilledButton("Salin", Modifier.weight(1f), quiet = true, icon = null) { clipboard.setText(AnnotatedString(text)); vm.say("Teks disalin") }
                    NtFilledButton("Jadikan kartu", Modifier.weight(1f)) { onCards(text) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
