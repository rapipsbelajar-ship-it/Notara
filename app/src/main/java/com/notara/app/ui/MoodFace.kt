package com.notara.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Cottage
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notara.app.data.Causes
import com.notara.app.data.Feelings
import com.notara.app.data.Keys
import com.notara.app.data.Moods
import com.notara.app.ui.kit.NotaraColors
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.scene.FaceArt
import com.notara.app.ui.scene.Ink
import com.notara.app.ui.scene.path

/** Pigmen tiap suasana hati, 1..5; 0 = belum dipilih. */
@Composable
fun moodColor(mood: Int): Color = if (mood in 1..5) moodInk(Nt.colors, mood.toFloat()) else Nt.colors.fill

/** Wajah suasana hati: benih dengan dua daun, digambar [FaceArt]. [on] 0 = belum dipilih (tanpa warna), 1 = dipilih. */
fun DrawScope.moodFace(c: NotaraColors, mood: Float, center: Offset, radius: Float, on: Float = 1f) {
    val body = lerp(c.fill, moodWash(c, mood), on).toArgb()
    val line = lerp(c.secondaryLabel, moodInk(c, mood), on).toArgb()
    val quiet = 0.5f + 0.5f * on
    withTransform({ translate(center.x, center.y); scale(radius, radius, Offset.Zero) }) {
        FaceArt.build(mood, body, line, lerp(c.groupedBackground, c.leaf, quiet).toArgb(), lerp(c.groupedBackground, c.leafYoung, quiet).toArgb()).forEach { p ->
            val color = Color((p.ink as Ink.Flat).color)
            if (p.stroke > 0f) drawPath(p.outline.path(), color, style = Stroke(p.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(p.outline.path(), color)
        }
    }
}

/** Wajah suasana hati [mood] 1..5. Bila angkanya berubah, ekspresinya ikut berubah perlahan. */
@Composable
fun MoodFace(mood: Int, modifier: Modifier = Modifier, size: Dp = 36.dp, filled: Boolean = true) {
    val c = Nt.colors
    val shown by animateFloatAsState(mood.coerceIn(1, 5).toFloat(), Nt.motion.grow(), label = "wajah")
    val on by animateFloatAsState(if (filled) 1f else 0f, Nt.motion.move(), label = "warna")
    Canvas(modifier.size(size)) { moodFace(c, shown, center, this.size.minDimension / 2, on) }
}

/**
 * Lima suasana hati untuk dipilih. Yang dipilih membesar dan berwarna; mengetuknya lagi membatalkan (0).
 * Tidak ada urutan bagus atau jelek: semuanya sama besar dan sama mudah dipilih.
 */
@Composable
fun MoodPicker(mood: Int, modifier: Modifier = Modifier, size: Dp = 46.dp, onPick: (Int) -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (value in 1..5) {
            val on = mood == value
            val grown by animateFloatAsState(if (on) 1.14f else if (mood == 0) 1f else 0.92f, Nt.motion.grow(), label = "besar")
            Column(
                Modifier.weight(1f)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { if (on) haptics.tick() else haptics.tap(); onPick(if (on) 0 else value) }
                    .clearAndSetSemantics {
                        contentDescription = Moods.Labels[value - 1]; role = Role.RadioButton; selected = on
                        onClick { onPick(if (on) 0 else value); true }
                    }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MoodFace(value, Modifier.graphicsLayer { scaleX = grown; scaleY = grown }, size = size, filled = on)
                Spacer(Modifier.height(7.dp))
                // Satu baris selama muat; dua baris bila hurufnya dibesarkan, supaya "Kurang baik" tidak pernah terpotong.
                val large = LocalDensity.current.fontScale > 1.05f
                Text(
                    Moods.Labels[value - 1], modifier = if (large) Modifier.padding(horizontal = 1.dp) else Modifier.wrapContentWidth(unbounded = true), softWrap = large, color = if (on) c.label else c.secondaryLabel, fontSize = Nt.size.caption, maxLines = 2, textAlign = TextAlign.Center,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

/** Ikon tiap penyebab. Yang dibuat sendiri memakai label. */
fun causeIcon(key: String): ImageVector = when (key) {
    "sekolah" -> Icons.Rounded.School
    "tugas" -> Icons.AutoMirrored.Rounded.Assignment
    "nilai" -> Icons.Rounded.StarBorder
    "keluarga" -> Icons.Rounded.Cottage
    "teman" -> Icons.Rounded.Groups
    "hubungan" -> Icons.Rounded.FavoriteBorder
    "pikiran" -> Icons.Rounded.Psychology
    "kesehatan" -> Icons.Rounded.Healing
    "tidur" -> Icons.Rounded.Bedtime
    "uang" -> Icons.Rounded.AccountBalanceWallet
    "depan" -> Icons.Rounded.WbTwilight
    "capaian" -> Icons.Rounded.EmojiEvents
    "hobi" -> Icons.Rounded.Brush
    "gerak" -> Icons.AutoMirrored.Rounded.DirectionsRun
    "lain" -> Icons.Rounded.MoreHoriz
    else -> Icons.Rounded.LocalOffer
}

/** Pilihan lembut untuk emosi dan penyebab: yang dipilih terisi [wash], tidak berteriak seperti tombol. */
@Composable
fun WordChip(label: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, wash: Color = Nt.colors.accentWash, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val bg by animateColorAsState(if (on) wash else Color.Transparent, Nt.motion.move(), label = "isi")
    val edge by animateColorAsState(if (on) Color.Transparent else c.separator, Nt.motion.move(), label = "tepi")
    Row(
        modifier.clip(CircleShape).background(bg).border(1.dp, edge, CircleShape).bounceClick(role = Role.Checkbox, onLongClick = onLongClick) { haptics.tick(); onClick() }
            .semantics { selected = on }.heightIn(min = 38.dp).padding(start = if (icon == null) 15.dp else 12.dp, end = 15.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = if (on) c.label else c.tertiaryLabel, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)) }
        Text(label, fontSize = Nt.size.small, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, color = if (on) c.label else c.secondaryLabel, maxLines = 1)
    }
}

/** Emosi yang lebih spesifik, sebaris dan bisa digeser. Yang paling mungkin dicari di suasana hati itu didahulukan. */
@Composable
fun FeelingRow(mood: Int, picked: String, modifier: Modifier = Modifier, edge: Dp = Nt.space.page, onChange: (String) -> Unit) {
    val keys = Keys.split(picked)
    // Urutannya hanya disusun saat suasana hati berganti, jadi pilihan tidak meloncat saat diketuk.
    val words = remember(mood) { Feelings.sortedFor(mood).sortedByDescending { it.key in keys } }
    val wash = if (mood in 1..5) moodWash(Nt.colors, mood.toFloat()) else Nt.colors.accentWash
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(PaddingValues(horizontal = edge)), Arrangement.spacedBy(7.dp)) {
        words.forEach { w -> WordChip(w.label, w.key in keys, wash = wash) { onChange(Keys.toggle(picked, w.key)) } }
    }
}

/** Penyebab: bawaan dan buatan sendiri, turun ke baris berikutnya bila penuh. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CauseChips(picked: String, own: List<String>, modifier: Modifier = Modifier, onAdd: () -> Unit, onForget: (String) -> Unit, onChange: (String) -> Unit) {
    val keys = Keys.split(picked)
    // Kategori buatan sendiri yang sudah dihapus tetap tampil selama masih dipakai di sini.
    val all = Causes.All.map { it.key }.dropLast(1) + (own + keys.filter { it.startsWith(Causes.OWN) }).distinct() + Causes.All.last().key
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { k -> WordChip(Causes.label(k), k in keys, icon = causeIcon(k), onLongClick = if (k in own) ({ onForget(k) }) else null) { onChange(Keys.toggle(picked, k)) } }
        WordChip("Tambah sendiri", false, icon = Icons.Rounded.LocalOffer, onClick = onAdd)
    }
}
