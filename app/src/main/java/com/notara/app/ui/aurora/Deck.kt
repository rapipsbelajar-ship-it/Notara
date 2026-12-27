package com.notara.app.ui.aurora

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.notara.app.ui.LocalCovered
import com.notara.app.ui.Motion
import com.notara.app.ui.WalletCard
import com.notara.app.ui.compactAmount
import com.notara.app.ui.fmtMoney
import com.notara.app.ui.kit.FitText
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.loopsOn
import com.notara.app.ui.maskOr
import com.notara.app.ui.walletIcon
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val CardShape = RoundedCornerShape(20.dp)

/**
 * Dompet sebagai kartu bertumpuk (gaya Cahaya). [order] = nama dompet dari yang paling belakang sampai yang di
 * depan. Kartu belakang diketuk = diangkat lalu mendarat di depan. Kartu depan diketuk = berbalik; di baliknya ada
 * rinciannya. Digeser ke samping = kartu paling belakang maju.
 */
@Composable
internal fun WalletDeck(
    cards: List<WalletCard>, order: List<String>, onFront: (String) -> Unit, frost: Frost, lastOf: (String) -> String?, onOpen: (String) -> Unit, modifier: Modifier = Modifier
) {
    if (cards.isEmpty()) return
    val n = cards.size
    val haptics = rememberHaptics()
    val moving = loopsOn()
    val tilt = rememberTilt(moving && !LocalCovered.current)
    val bring by rememberUpdatedState(onFront)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.45f)
        val tall = (maxWidth * 0.56f).coerceIn(172.dp, 226.dp) * scale
        val peek = (if (n <= 4) 40.dp else (150f / (n - 1)).coerceAtLeast(31f).dp) * scale
        val front = order.last()
        val lit = finishOf(front)
        Box(
            Modifier.fillMaxWidth().height(peek * (n - 1) + tall).drawBehind {
                // Kartu depan memantulkan warnanya ke bawah.
                val base = Offset(size.width / 2, size.height - tall.toPx() * 0.10f)
                val r = size.width * 0.60f
                scale(1f, 0.40f, base) { drawCircle(Brush.radialGradient(0f to lit.corner.copy(alpha = 0.62f), 1f to lit.corner.copy(alpha = 0f), center = base, radius = r), r, base) }
            }
        ) {
            cards.forEach { card ->
                key(card.name) {
                    DeckCard(
                        card, slot = order.indexOf(card.name).coerceAtLeast(0), n = n, tall = tall, peek = peek, frost = frost, tilt = { tilt.floatValue }, last = lastOf(card.name),
                        onFront = { haptics.tick(); bring(card.name) }, onNext = { haptics.tick(); bring(order.first()) }, onOpen = { onOpen(card.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DeckCard(
    card: WalletCard, slot: Int, n: Int, tall: Dp, peek: Dp, frost: Frost, tilt: () -> Float, last: String?, onFront: () -> Unit, onNext: () -> Unit, onOpen: () -> Unit
) {
    val haptics = rememberHaptics()
    val still = !Motion.infinite
    val isFront = slot == n - 1
    // Saat layar dibuka semua kartu keluar dari balik kartu depan.
    val place = remember { Animatable(if (still) slot.toFloat() else (n - 1).toFloat()) }
    val lift = remember { Animatable(0f) }
    val flip = remember { Animatable(0f) }
    val sweep = remember { Animatable(1f) }
    var turned by remember { mutableStateOf(false) }
    var seen by remember { mutableIntStateOf(slot) }
    var from by remember { mutableIntStateOf(slot) }
    var landed by remember { mutableStateOf(true) }
    LaunchedEffect(slot, n) {
        val before = seen
        seen = slot
        if (still) { place.snapTo(slot.toFloat()); lift.snapTo(0f); landed = true; return@LaunchedEffect }
        if (before != slot && slot == n - 1) {
            from = before
            landed = false
            lift.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
            landed = true
            launch { lift.animateTo(0f, spring(0.74f, 300f)) }
            launch { place.animateTo(slot.toFloat(), spring(0.80f, 300f)) }
            sweep.snapTo(0f)
            sweep.animateTo(1f, tween(950, delayMillis = 120, easing = FastOutSlowInEasing))
        } else {
            landed = true
            launch { lift.animateTo(0f, spring(0.8f, 300f)) }
            place.animateTo(slot.toFloat(), spring(0.78f, Spring.StiffnessMediumLow))
        }
    }
    // Kilau pertama: sekali, setelah tumpukannya selesai membuka.
    LaunchedEffect(Unit) { if (!still && isFront) { sweep.snapTo(0f); sweep.animateTo(1f, tween(1050, delayMillis = 700, easing = FastOutSlowInEasing)) } }
    LaunchedEffect(turned, isFront) {
        if (!isFront) turned = false
        val goal = if (turned && isFront) 1f else 0f
        if (still) flip.snapTo(goal) else if (flip.value != goal) flip.animateTo(goal, spring(0.82f, 130f))
    }

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val shift by animateFloatAsState(dragX, if (dragging) snap() else spring(0.6f, Spring.StiffnessMediumLow), label = "geser")
    val level = if (seen != slot) seen else if (landed) slot else from
    val finish = remember(card.name) { finishOf(card.name) }
    val back by remember { derivedStateOf { flip.value > 0.5f } }
    val said = if (com.notara.app.ui.LocalHideAmounts.current) "Saldo disembunyikan" else "Saldo ${fmtMoney(card.balance)}"
    Box(
        Modifier.fillMaxWidth().height(tall).zIndex(level.toFloat())
            .graphicsLayer {
                val depth = (n - 1 - place.value).coerceAtLeast(0f)
                val s = (1f - 0.036f * depth).coerceAtLeast(0.80f)
                scaleX = s; scaleY = s
                transformOrigin = TransformOrigin(0.5f, 0f)
                translationY = peek.toPx() * place.value - lift.value * 86.dp.toPx()
                translationX = if (isFront) shift else 0f
                rotationZ = if (isFront) shift / (26f * density) else 0f
                rotationY = 180f * flip.value
                cameraDistance = 13f * density
            }
            .then(
                if (isFront && n > 1) Modifier.pointerInput(n) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = { dragging = false; if (abs(dragX) > size.width * 0.22f) onNext(); dragX = 0f },
                        onDragCancel = { dragging = false; dragX = 0f }
                    ) { change, amount -> change.consume(); dragX += amount }
                } else Modifier
            )
            .bounceClick(pressedScale = if (isFront) 0.985f else 0.995f) { if (isFront) { haptics.tap(); turned = !turned } else onFront() }
            .semantics { stateDescription = said; contentDescription = if (!isFront) "Bawa ${card.name} ke depan" else if (turned) "Balik lagi kartu ${card.name}" else "Balik kartu ${card.name}" }
            .clip(CardShape)
            .drawWithContent {
                drawContent()
                cardEdge(finish, 20.dp.toPx())
            }
    ) {
        // Bahan kartunya disimpan sebagai gambar dan dipakai ulang selama tidak berubah. Jadi waktu cahaya di latar bergerak,
        // semua gradasinya tidak ikut dihitung lagi.
        Spacer(
            Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawBehind { cardFace(finish, if (isFront) tilt() * (if (back) -1f else 1f) else 0f, if (back) 1f else sweep.value) }
        )
        // Es datang dari kiri bawah dan perginya terakhir dari sana. Waktu mencair tintanya berganti lebih awal, supaya tidak
        // sempat gelap di atas kartu yang sudah gelap.
        val hidden = com.notara.app.ui.LocalHideAmounts.current
        val iced by remember(frost, hidden) { derivedStateOf { frost.value > if (hidden) 0.45f else 0.58f } }
        val ink by animateColorAsState(if (iced) Frost.Ink else finish.ink, tween(if (still) 0 else 170), label = "tinta")
        val soft by animateColorAsState(if (iced) Frost.Ink.copy(alpha = 0.86f) else finish.soft, tween(if (still) 0 else 170), label = "tintaLembut")
        // Esnya di antara bahan kartu dan tulisannya, jadi nama dompet tetap terbaca saat beku.
        Spacer(Modifier.fillMaxSize().graphicsLayer { if (back) scaleX = -1f }.drawBehind { frost.draw(this) })
        if (!back) Front(card, finish, ink, soft, near = { (place.value - (n - 2)).coerceIn(0f, 1f) }, single = n == 1)
        else Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { Back(card, finish, ink, soft, last, onOpen) }
    }
}

/** Satu kartu yang diam, misalnya di atas riwayat dompetnya. */
@Composable
internal fun StillCard(card: WalletCard, modifier: Modifier = Modifier) {
    val finish = remember(card.name) { finishOf(card.name) }
    val frost = rememberFrost(com.notara.app.ui.LocalHideAmounts.current)
    val iced = frost.value > 0.45f
    val tall = 196.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.45f)
    Box(modifier.fillMaxWidth().height(tall).clip(CardShape).drawWithContent { cardFace(finish, 0f, 1f); frost.draw(this); drawContent(); cardEdge(finish, 20.dp.toPx()) }) {
        Front(card, finish, if (iced) Frost.Ink else finish.ink, if (iced) Frost.Ink.copy(alpha = 0.86f) else finish.soft, near = { 0f }, single = true)
    }
}

private fun kindOf(name: String) = when (name.trim().lowercase()) {
    "tunai" -> "Uang tunai"
    "bank" -> "Rekening"
    "gopay", "ovo", "dana", "shopeepay", "linkaja" -> "E-wallet"
    else -> "Dompet"
}

/** Muka depan. [near] 1 = sudah di depan: nominal kecil di baris atas memudar, karena nominal besarnya terlihat. */
@Composable
private fun Front(card: WalletCard, f: CardFinish, ink: Color, soft: Color, near: () -> Float, single: Boolean) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 10.dp, bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Icon(walletIcon(card.name).first, null, tint = ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Text(card.name, style = Nt.light.page, color = ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                // Dengan huruf besar tempatnya untuk nama dompet dulu.
                if (LocalDensity.current.fontScale <= 1.2f) Text(kindOf(card.name), color = soft, fontSize = Nt.size.caption, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp))
            }
            Box(contentAlignment = Alignment.CenterEnd) {
                if (!single) Text(
                    fmtMoney(card.balance), style = Nt.text.number, color = ink, fontSize = Nt.size.callout, fontWeight = FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.graphicsLayer { alpha = 1f - near() }
                )
                Icon(Icons.Rounded.Cached, null, tint = soft, modifier = Modifier.size(19.dp).graphicsLayer { alpha = near() })
            }
        }
        Spacer(Modifier.weight(0.9f))
        Canvas(Modifier.size(width = 42.dp, height = 31.dp)) { leafPlate(f) }
        Spacer(Modifier.weight(1f))
        FitText(fmtMoney(card.balance), style = Nt.light.amount.copy(fontSize = 25.sp), color = ink, minScale = 0.6f)
        Text(
            if (card.count == 0) "Belum ada transaksi bulan ini" else "Bulan ini masuk ${maskOr(compactAmount(card.monthIn))}, keluar ${maskOr(compactAmount(card.monthOut))}",
            color = soft, fontSize = Nt.size.footnote, maxLines = if (LocalDensity.current.fontScale <= 1.2f) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)
        )
    }
}

/** Baliknya: pita gelap seperti kartu sungguhan, lalu rincian bulan ini dan pintu ke riwayatnya. */
@Composable
private fun Back(card: WalletCard, f: CardFinish, ink: Color, soft: Color, last: String?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 12.dp)) {
        Box(Modifier.fillMaxWidth().height(28.dp).background(Color(0xFF100C20).copy(alpha = if (f.light) 0.84f else 0.62f)))
        Spacer(Modifier.weight(0.6f))
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Fact("Masuk bulan ini", fmtMoney(card.monthIn), ink, soft, Modifier.weight(1f))
            Fact("Keluar bulan ini", fmtMoney(card.monthOut), ink, soft, Modifier.weight(1f))
        }
        Spacer(Modifier.weight(0.5f))
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Fact(if (card.count == 0) "Belum ada bulan ini" else "${card.count} transaksi bulan ini", last?.let { "Terakhir $it" } ?: card.name, ink, soft, Modifier.weight(1f), small = true)
            Text(
                "Riwayat", color = ink, fontSize = Nt.size.small, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(CircleShape).background(ink.copy(alpha = 0.16f)).bounceClick(onClick = onOpen).padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun Fact(label: String, value: String, ink: Color, soft: Color, modifier: Modifier, small: Boolean = false) {
    Column(modifier) {
        Text(label, color = soft, fontSize = Nt.size.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (small) Text(value, color = ink, fontSize = Nt.size.small, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else FitText(value, style = Nt.light.amount.copy(fontSize = 16.sp), color = ink, minScale = 0.6f)
    }
}
