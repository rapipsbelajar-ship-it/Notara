package com.notara.app.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** True di dalam lembar bawah: kelompok memakai warna satu tingkat lebih terang di mode gelap. */
val LocalInSheet = compositionLocalOf { false }

@Composable
fun cellColor(): Color = if (LocalInSheet.current && Nt.colors.dark) Nt.colors.elevated else Nt.colors.cell

/** Judul bagian. Huruf biasa, tidak kapital semua; sejajar dengan tepi halaman. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = Nt.space.page, end = Nt.space.page, top = Nt.space.l, bottom = Nt.space.s).heightIn(min = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text, fontSize = Nt.size.small, fontWeight = FontWeight.SemiBold, color = Nt.colors.secondaryLabel,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() }
        )
        trailing?.invoke()
    }
}

/** Judul bagian yang lebih menonjol di halaman terbuka. */
@Composable
fun BoldSectionHeader(text: String, modifier: Modifier = Modifier, color: Color = Nt.colors.label) {
    Text(
        text, style = Nt.text.own, color = color,
        modifier = modifier.padding(start = Nt.space.page, end = Nt.space.page, top = Nt.space.l, bottom = Nt.space.s).semantics { heading() }
    )
}

@Composable
fun SectionFooter(text: String, modifier: Modifier = Modifier) {
    Text(
        text, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel,
        modifier = modifier.padding(start = Nt.space.page, end = Nt.space.page, top = 8.dp)
    )
}

/** Kelompok baris di atas satu lembar kertas yang lebih terang. Tanpa bayangan dan garis tepi. */
@Composable
fun NtSection(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    /** Penjelasan panjang, terlipat sampai tombol (i) di judul kelompok diketuk (butuh [header]). */
    info: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (header != null) SectionHeader(
            header, trailing = if (info == null) null else ({ InfoToggle(header, infoOpen) { infoOpen = !infoOpen } })
        ) else Spacer(Modifier.height(Nt.space.m))
        if (info != null) AnimatedVisibility(infoOpen, enter = expandVertically(Nt.motion.move()) + fadeIn(), exit = shrinkVertically(Nt.motion.move()) + fadeOut()) {
            Text(
                info, fontSize = Nt.size.footnote, color = Nt.colors.secondaryLabel,
                modifier = Modifier.padding(start = Nt.space.page, end = Nt.space.page, bottom = 10.dp)
            )
        }
        Column(Modifier.padding(horizontal = Nt.space.sheet).fillMaxWidth().clip(Nt.shape.large).background(cellColor()), content = content)
        if (footer != null) SectionFooter(footer)
    }
}

@Composable
private fun InfoToggle(header: String, open: Boolean, onClick: () -> Unit) {
    Icon(
        Icons.Outlined.Info,
        contentDescription = if (open) "Tutup penjelasan $header" else "Penjelasan $header",
        tint = if (open) Nt.colors.accent else Nt.colors.tertiaryLabel,
        modifier = Modifier.clip(CircleShape).bounceClick(pressedScale = 0.88f, onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp).size(18.dp)
    )
}

/** Seperti [NtSection], untuk daftar panjang di LazyColumn: tiap isi jadi potongan kelompoknya sendiri. */
fun Modifier.groupedCell(index: Int, count: Int, dividerInset: Dp = 16.dp): Modifier = composed {
    val r = Nt.shape.large
    val zero = CornerSize(0.dp)
    val shape = r.copy(
        topStart = if (index == 0) r.topStart else zero, topEnd = if (index == 0) r.topEnd else zero,
        bottomStart = if (index == count - 1) r.bottomStart else zero, bottomEnd = if (index == count - 1) r.bottomEnd else zero
    )
    padding(horizontal = Nt.space.sheet).clip(shape).background(cellColor()).then(if (index > 0) Modifier.topDivider(dividerInset) else Modifier)
}

/** Garis rambut di tepi atas, untuk baris di halaman terbuka. */
fun Modifier.topDivider(startInset: Dp = 0.dp): Modifier = composed {
    val color = Nt.colors.separator
    drawWithContent {
        drawContent()
        drawLine(color, Offset(startInset.toPx(), 0f), Offset(size.width, 0f), strokeWidth = 1f)
    }
}

/** Pemisah di dalam [NtSection]. */
@Composable
fun SectionDivider(startInset: Dp = 16.dp) = Hairline(startInset = startInset)

/** Ikon baris: polos, sewarna tintanya. Dulu tiap ikon punya kotak dan warnanya sendiri. */
@Composable
fun IconSquare(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 26.dp) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.86f))
    }
}

/** Baris standar: ikon, judul, keterangan, nilai, panah atau komponen kanan. */
@Composable
fun NtRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconColor: Color = Nt.colors.secondaryLabel,
    value: String? = null,
    titleColor: Color = Nt.colors.label,
    chevron: Boolean = false,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val c = Nt.colors
    Row(
        modifier.fillMaxWidth().rowClick(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconSquare(icon, iconColor)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = Nt.size.body, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) Text(
            value, fontSize = Nt.size.callout, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp).widthIn(max = 170.dp)
        )
        trailing?.let { Spacer(Modifier.width(10.dp)); it() }
        if (chevron) Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = c.tertiaryLabel,
            modifier = Modifier.padding(start = 2.dp).size(20.dp)
        )
    }
}

/** Baris berupa tombol teks (mis. "Hapus catatan"). */
@Composable
fun NtActionRow(text: String, modifier: Modifier = Modifier, color: Color = Nt.colors.accent, centered: Boolean = false, onClick: () -> Unit) {
    Text(
        text, color = color, fontSize = Nt.size.body, fontWeight = FontWeight.Medium,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        modifier = modifier.fillMaxWidth().rowClick(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)
    )
}

/** Isi lembar bawah: menandai [LocalInSheet]. */
@Composable
fun InSheet(content: @Composable () -> Unit) = CompositionLocalProvider(LocalInSheet provides true, content = content)

/** Judul bagian di halaman terbuka, dengan keterangan kecil dan satu tautan di kanan. */
@Composable
fun PageHeader(title: String, modifier: Modifier = Modifier, detail: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    val c = Nt.colors
    Row(
        modifier.fillMaxWidth().padding(start = Nt.space.page, end = 12.dp, top = Nt.space.section, bottom = 6.dp).heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = Nt.text.own, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).semantics { heading() })
            if (detail != null) Text(detail, fontSize = Nt.size.callout, color = c.secondaryLabel, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
        }
        if (action != null) Text(
            action, fontSize = Nt.size.callout, fontWeight = FontWeight.Medium, color = c.accent, maxLines = 1,
            modifier = Modifier.clip(CircleShape).bounceClick(onClick = onAction).padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}

/** Tautan kecil di bawah daftar yang dilipat. */
@Composable
fun MoreLink(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, fontSize = Nt.size.callout, fontWeight = FontWeight.Medium, color = Nt.colors.accent,
        modifier = modifier.clip(CircleShape).bounceClick(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp)
    )
}
