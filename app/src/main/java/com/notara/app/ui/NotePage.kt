package com.notara.app.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.InkObject
import com.notara.app.data.InkSticker
import com.notara.app.data.NoteAttachment
import com.notara.app.data.NoteTemplate
import com.notara.app.data.ObjectPlace
import com.notara.app.data.PageSpec
import com.notara.app.data.PaperKind
import com.notara.app.data.RichText
import com.notara.app.data.VoiceNote
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics

/** Yang terjadi di halaman catatan dan ditangani layarnya. */
class PageEvents(
    val onTitleFocus: (Boolean) -> Unit, val onInfo: () -> Unit, val onSelectSticker: (InkSticker) -> Unit, val onSelect: (InkObject) -> Unit, val onOpen: (InkObject) -> Unit,
    val onDeleteVoice: (VoiceNote) -> Unit, val onSticker: (Uri, () -> Unit) -> Unit, val onLink: (String) -> Unit, val onLinkNote: () -> Unit, val onTemplates: () -> Unit
)

/** Cara halaman ditampilkan: [reading] = hanya dibaca, [calm] = tanpa keterangan yang mengalihkan. */
class PageMode(val reading: Boolean, val calm: Boolean)

/**
 * Isi halaman yang bergulir. Urutan lapisannya dari belakang: kertas, gambar di belakang tulisan, stabilo,
 * tulisan, gambar dan tabel, stiker, tinta, lalu bingkai pilihan. Saat mencoret, semuanya bisa dibesarkan.
 */
@Composable
fun NotePage(
    session: NoteSession, page: PageGeometry, live: LiveStroke, brush: InkBrush, stickers: StickerSelection, objects: ObjectSelection,
    photos: Map<Long, NoteAttachment>, voices: List<VoiceNote>, animatedKeys: Set<String>, mode: PageMode, titleFocus: FocusRequester, events: PageEvents
) {
    val c = Nt.colors
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val editor = session.editor
    val paper = editor.sheet.paper
    val inkWidth by remember(editor) { derivedStateOf { editor.ink.pageWidth } }
    val spec = PageSpec.of(inkWidth, brush.active, config.screenWidthDp, config.smallestScreenWidthDp)
    SideEffect { page.unit = spec.zoom }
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
    val side = Nt.space.page * spec.zoom
    Box(Modifier.fillMaxSize().background(c.background).clipToBounds()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = page.zoom; scaleY = page.zoom
                translationX = page.pan.x; translationY = page.pan.y
            }.verticalScroll(page.scroll, enabled = !brush.active),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.width(spec.width.dp).onGloballyPositioned {
                coords = it
                page.width = it.size.width
            }) {
                PaperLayer(paper, page, layer)
                ObjectLayer(editor, page, photos, behind = true, active = false, events.onSelect, events.onOpen)
                InkLayer(editor, page, highlight = true, layer)
                LiveInk(live, brush, highlight = true, layer)
                Column(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = side)) {
                        NoteHead(session, spec.zoom, mode, titleFocus, events)
                        if (voices.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            VoiceStrip(voices, onDelete = events.onDeleteVoice)
                        }
                        AnimatedVisibility(session.blank && !brush.active && !mode.reading, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                            TemplateChips(events.onTemplates) { t ->
                                val text = t.title(Fmt.dayMonth(System.currentTimeMillis()))
                                session.title = TextFieldValue(text, TextRange(text.length))
                                editor.change(RichText.parse(t.markdown), 0, 0, sheet = t.paper?.let { editor.sheet.copy(paper = it) } ?: editor.sheet)
                                haptics.tap()
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    RichTextBox(
                        state = editor, placeholder = "Tulis sesuatu…", minHeight = minBody, zoom = spec.zoom, readOnly = mode.reading,
                        modifier = Modifier.padding(start = if (paper.kind == PaperKind.CORNELL) (CORNELL_CUE * spec.zoom).dp + 10.dp else side, end = side)
                            .onGloballyPositioned { me ->
                                coords?.takeIf { it.isAttached && me.isAttached }?.let {
                                    val at = it.localPositionOf(me, Offset.Zero)
                                    page.bodyTop = at.y
                                    page.bodyLeft = at.x
                                    page.bodyWidth = me.size.width.toFloat()
                                }
                            },
                        events = TextBoxEvents(
                            onSticker = events.onSticker, onCheckTap = { haptics.tap() }, onLink = events.onLink, onLinkNote = events.onLinkNote,
                            onFull = {
                                android.widget.Toast.makeText(context, "Catatan ini sudah sangat panjang. Lanjutkan di catatan baru.", android.widget.Toast.LENGTH_LONG).show()
                            },
                            onBehindTap = { x, y ->
                                val d = density.density
                                val hit = editor.ink.objects.lastOrNull { it.place == ObjectPlace.BEHIND && page.box(it, d).contains((x + page.bodyLeft) / d, (y + page.bodyTop) / d) }
                                if (hit != null && !mode.reading) events.onSelect(hit)
                                hit != null
                            }
                        )
                    )
                    Spacer(Modifier.height(24.dp))
                }
                ObjectLayer(
                    editor, page, photos, behind = false, active = !brush.active,
                    onSelect = { if (mode.reading) events.onOpen(it) else events.onSelect(it) }, onOpen = events.onOpen
                )
                StickerLayer(editor, page, stickers, events.onSelectSticker, animatedKeys)
                InkLayer(editor, page, highlight = false, layer)
                LiveInk(live, brush, highlight = false, layer)
                if (!brush.active && !mode.reading) ObjectFrame(editor, page, objects, events.onOpen)
            }
        }
    }
}

/** Tanggal, judul, lalu folder dan tag. */
@Composable
private fun NoteHead(session: NoteSession, zoom: Float, mode: PageMode, titleFocus: FocusRequester, events: PageEvents) {
    val c = Nt.colors
    val inter by remember(session) { derivedStateOf { session.editor.ink.look.inter } }
    val style = TextStyle(
        fontFamily = if (inter) Nt.font.serif else androidx.compose.ui.text.font.FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = Nt.size.display * zoom, lineHeight = 34.sp * zoom, color = c.label
    )
    if (mode.calm) Spacer(Modifier.height(18.dp))
    else Text(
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
            readOnly = mode.reading,
            textStyle = style, cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
            modifier = Modifier.fillMaxWidth().focusRequester(titleFocus).onFocusChanged { events.onTitleFocus(it.isFocused) }
        )
    }
    if (mode.calm) return
    val parts = listOf(session.folder, session.category).map { it.trim() }.filter { it.isNotEmpty() } +
        session.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { "#$it" }
    if (parts.isNotEmpty()) Text(
        parts.joinToString("   "), fontSize = Nt.size.small * zoom, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(Nt.shape.small).bounceClick(onClick = events.onInfo).padding(vertical = 4.dp)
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

/** Kerangka siap isi, hanya tampil selama catatan baru masih kosong. */
@Composable
private fun TemplateChips(onAll: () -> Unit, onPick: (NoteTemplate) -> Unit) {
    Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NoteTemplate.QUICK.forEach { t -> NtChip(t.label, selected = false, onClick = { onPick(t) }) }
        NtChip("Template lain", selected = false, onClick = onAll)
    }
}
