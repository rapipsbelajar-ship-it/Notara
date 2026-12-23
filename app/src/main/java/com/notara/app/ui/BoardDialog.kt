package com.notara.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.notara.app.data.BoardMath
import com.notara.app.data.Subject
import com.notara.app.ui.kit.GrowIndicator
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlin.math.roundToInt

private val Night = Color(0xFF10120F)
private val Cream = Color(0xFFECE9DF)
private val Sage = Color(0xFF9CC2A0)

/** Luruskan foto papan tulis: geser empat sudutnya, pilih tampilannya, lalu simpan. */
@Composable
fun BoardDialog(vm: BoardViewModel, subjects: List<Subject>, onSaved: (Long?) -> Unit) {
    val stage = vm.stage ?: return
    val haptics = rememberHaptics()
    val result = stage == BoardViewModel.Stage.RESULT
    Dialog({ if (result) vm.back() else vm.close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Night).statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                NightButton(if (result) "Sudut" else "Batal") { if (result) vm.back() else vm.close() }
                Text(if (result) "Hasilnya" else "Foto papan tulis", fontSize = Nt.size.body, fontWeight = FontWeight.SemiBold, color = Color.White)
                NightButton(if (result) "Simpan" else "Luruskan", bold = true, enabled = !vm.busy && stage != BoardViewModel.Stage.READING && (result || BoardMath.usable(vm.quad))) {
                    if (result) { haptics.success(); vm.save(onSaved) } else { haptics.tap(); vm.straighten() }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(if (result) 14.dp else 24.dp), contentAlignment = Alignment.Center) {
                val image = if (result) vm.result else vm.photo
                if (image != null) { if (result) Fitted(image) else Corners(image, vm.quad) { vm.quad = it } }
                if (vm.busy || image == null) Box(Modifier.clip(CircleShape).background(Night.copy(alpha = 0.72f)).padding(18.dp)) { GrowIndicator(color = Sage) }
            }
            if (result) ResultBar(vm, subjects)
            else Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    when {
                        stage == BoardViewModel.Stage.READING -> "Mencari tepi papannya"
                        !BoardMath.usable(vm.quad) -> "Titiknya bersilangan. Kembalikan ke sudutnya masing-masing."
                        vm.found -> "Tepi papannya ketemu. Geser titiknya kalau kurang pas."
                        else -> "Tepi papannya tidak ketemu. Tarik keempat titik ke sudut papan."
                    },
                    fontSize = Nt.size.callout, color = Color.White.copy(alpha = 0.82f), textAlign = TextAlign.Center
                )
                NightButton("Pakai seluruh foto") { vm.quad = BoardMath.Quad.FULL }
            }
        }
    }
}

@Composable
private fun ResultBar(vm: BoardViewModel, subjects: List<Subject>) {
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            BoardMath.Look.entries.forEach { l ->
                val on = vm.look == l
                Text(
                    l.label, fontSize = Nt.size.small, color = if (on) Night else Color.White, maxLines = 1,
                    modifier = Modifier.clip(CircleShape).background(if (on) Cream else Color.White.copy(alpha = 0.14f)).bounceClick(enabled = !vm.busy) { vm.show(l) }
                        .semantics { contentDescription = l.label + if (on) ", dipilih" else "" }.padding(horizontal = 16.dp, vertical = 11.dp)
                )
            }
        }
        if (vm.noteId == 0L) Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            val name = subjects.firstOrNull { it.id == vm.subjectId }?.name
            Row(
                Modifier.fillMaxWidth().clip(Nt.shape.medium).background(Color.White.copy(alpha = 0.1f)).bounceClick(pressedScale = 0.98f) { picking = true }.padding(horizontal = 16.dp, vertical = 13.dp),
                Arrangement.SpaceBetween, Alignment.CenterVertically
            ) {
                Text("Masuk ke catatan", fontSize = Nt.size.callout, color = Color.White.copy(alpha = 0.75f))
                Text(
                    com.notara.app.data.SchoolDesk.boardTitle(name, System.currentTimeMillis()), fontSize = Nt.size.callout, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 210.dp)
                )
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                NtContextMenu(picking, { picking = false }, subjects.map { s -> MenuAction(s.name) { vm.subjectId = s.id } } + MenuAction("Tanpa pelajaran") { vm.subjectId = null })
            }
        }
    }
}

@Composable
private fun NightButton(text: String, bold: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) = Text(
    text, fontSize = Nt.size.body, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
    color = (if (bold) Sage else Color.White).copy(alpha = if (enabled) 1f else 0.4f),
    modifier = Modifier.clip(Nt.shape.small).bounceClick(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp)
)

private fun fit(size: Size, image: ImageBitmap): Rect {
    val k = minOf(size.width / image.width, size.height / image.height)
    val w = image.width * k
    val h = image.height * k
    return Rect(Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h))
}

private fun DrawScope.picture(image: ImageBitmap, f: Rect) =
    drawImage(image, dstOffset = IntOffset(f.left.roundToInt(), f.top.roundToInt()), dstSize = IntSize(f.width.roundToInt(), f.height.roundToInt()), filterQuality = FilterQuality.Medium)

@Composable
private fun Fitted(image: ImageBitmap) = Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Papan yang sudah diluruskan" }) { picture(image, fit(size, image)) }

/** Foto dengan empat titik yang bisa ditarik. Saat ditarik, sudutnya diperbesar di seberang jari. */
@Composable
private fun Corners(image: ImageBitmap, quad: BoardMath.Quad, onChange: (BoardMath.Quad) -> Unit) {
    var held by remember { mutableIntStateOf(-1) }
    val latest = androidx.compose.runtime.rememberUpdatedState(quad)
    Canvas(
        Modifier.fillMaxSize().semantics { contentDescription = "Foto papan, tarik keempat sudutnya" }.pointerInput(image) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val f = fit(Size(size.width.toFloat(), size.height.toFloat()), image)
                fun at(p: BoardMath.P) = Offset(f.left + p.x * f.width, f.top + p.y * f.height)
                val near = latest.value.points.map { (at(it) - down.position).getDistance() }
                val i = near.indices.minBy { near[it] }
                if (near[i] > 56.dp.toPx()) return@awaitEachGesture
                held = i
                // Titiknya tidak melompat ke jari: jarak awalnya dipertahankan.
                val grip = at(latest.value.points[i]) - down.position
                down.consume()
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    ch.consume()
                    val p = ch.position + grip
                    onChange(latest.value.with(i, BoardMath.P(((p.x - f.left) / f.width).coerceIn(0f, 1f), ((p.y - f.top) / f.height).coerceIn(0f, 1f))))
                }
                held = -1
            }
        }
    ) {
        val f = fit(size, image)
        picture(image, f)
        val pts = quad.points.map { Offset(f.left + it.x * f.width, f.top + it.y * f.height) }
        val shape = Path().apply { moveTo(pts[0].x, pts[0].y); for (k in 1..3) lineTo(pts[k].x, pts[k].y); close() }
        val outside = Path().apply { fillType = PathFillType.EvenOdd; addRect(f); addPath(shape) }
        drawPath(outside, Color.Black.copy(alpha = 0.55f))
        val ok = BoardMath.usable(quad)
        val line = if (ok) Sage else Color(0xFFE58A7B)
        drawPath(shape, line, style = Stroke(2.dp.toPx()))
        pts.forEachIndexed { k, p ->
            drawCircle(Color.Black.copy(alpha = 0.35f), 15.dp.toPx(), p)
            drawCircle(Color.White, if (k == held) 9.dp.toPx() else 12.dp.toPx(), p, style = Stroke(3.dp.toPx()))
            drawCircle(line, 4.dp.toPx(), p)
        }
        if (held >= 0) loupe(image, f, pts[held], line)
    }
}

private fun DrawScope.loupe(image: ImageBitmap, f: Rect, p: Offset, line: Color) {
    val r = 52.dp.toPx()
    // Di sudut atas yang jauh dari jari.
    val c = Offset(if (p.x < size.width / 2) size.width - r - 6.dp.toPx() else r + 6.dp.toPx(), r + 6.dp.toPx())
    val zoom = 2.6f
    clipPath(Path().apply { addOval(Rect(c, r)) }) {
        drawRect(Night, c - Offset(r, r), Size(r * 2, r * 2))
        picture(image, Rect(Offset(c.x - (p.x - f.left) * zoom, c.y - (p.y - f.top) * zoom), Size(f.width * zoom, f.height * zoom)))
    }
    drawCircle(Color.White, r, c, style = Stroke(2.dp.toPx()))
    val arm = 11.dp.toPx()
    drawLine(line, c - Offset(arm, 0f), c + Offset(arm, 0f), 2.dp.toPx())
    drawLine(line, c - Offset(0f, arm), c + Offset(0f, arm), 2.dp.toPx())
}

/** Dari mana foto papannya diambil. */
@Composable
fun BoardSourceSheet(onPick: (ReceiptSource) -> Unit, onDismiss: () -> Unit) {
    val c = Nt.colors
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
            SheetHeader(title = "Foto papan tulis", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
            NtSection(footer = "Tidak perlu tepat di depan. Notara mencari tepi papannya, meluruskannya, dan membuang bayangannya di HP ini, tanpa internet.") {
                NtRow("Ambil foto", subtitle = "Usahakan keempat sudut papannya kelihatan", icon = Icons.Rounded.CameraAlt, iconColor = c.accent, chevron = true) { onPick(ReceiptSource.CAMERA) }
                SectionDivider(56.dp)
                NtRow("Pilih dari Galeri HP", icon = Icons.Rounded.PhotoLibrary, chevron = true) { onPick(ReceiptSource.GALLERY) }
                SectionDivider(56.dp)
                NtRow("Pemilih foto sistem", icon = Icons.Rounded.Collections, chevron = true) { onPick(ReceiptSource.SYSTEM_PICKER) }
            }
        }
    }
}
