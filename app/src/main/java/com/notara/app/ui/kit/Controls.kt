package com.notara.app.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Sakelar. Kenopnya meluncur, tidak memantul. */
@Composable
fun NtSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val track by animateColorAsState(if (checked) c.accentFill else c.fill, Nt.motion.move(), label = "track")
    val knob by animateColorAsState(if (checked) c.onAccent else c.tertiaryLabel, Nt.motion.move(), label = "knob")
    val x by animateDpAsState(if (checked) 21.dp else 3.dp, Nt.motion.move(), label = "x")
    Box(
        Modifier.size(width = 48.dp, height = 30.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f }.clip(CircleShape).background(track)
            .border(1.dp, if (checked) Color.Transparent else c.separator, CircleShape)
            .toggleable(checked, remember { MutableInteractionSource() }, null, enabled, Role.Switch) { haptics.tap(); onCheckedChange(it) }
    ) {
        Box(Modifier.offset(x = x, y = 3.dp).size(24.dp).clip(CircleShape).background(knob))
    }
}

/** Pilihan sejajar (2 sampai 4). */
@Composable
fun NtSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    BoxWithConstraints(modifier.fillMaxWidth().clip(Nt.shape.medium).background(c.fill).padding(3.dp)) {
        val segment = maxWidth / options.size.coerceAtLeast(1)
        val x by animateDpAsState(segment * selected, Nt.motion.move(), label = "segment")
        Box(Modifier.matchParentSize()) {
            Box(Modifier.offset(x = x).width(segment).fillMaxHeight().clip(Nt.shape.small).background(c.raised))
        }
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier.weight(1f).heightIn(min = 34.dp)
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { if (i != selected) { haptics.tick(); onSelect(i) } }
                        .semantics { this.selected = i == selected },
                    contentAlignment = Alignment.Center
                ) {
                    FitText(
                        label, Modifier.padding(horizontal = 4.dp, vertical = 6.dp), color = if (i == selected) c.label else c.secondaryLabel,
                        style = LocalTextStyle.current.copy(fontSize = Nt.size.small, fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium)
                    )
                }
            }
        }
    }
}

@Composable
fun NtSearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = "Cari") {
    val c = Nt.colors
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    Row(modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 44.dp).clip(Nt.shape.medium).background(c.fill)
                .clickable(remember { MutableInteractionSource() }, indication = null) { requester.requestFocus() }
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text(placeholder, color = c.secondaryLabel, fontSize = Nt.size.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicTextField(
                    value = query, onValueChange = onQueryChange, singleLine = true,
                    textStyle = TextStyle(color = c.label, fontSize = Nt.size.body, fontFamily = Nt.font.sans), cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(requester).onFocusChanged { focused = it.isFocused }
                )
            }
            if (query.isNotEmpty()) Box(
                Modifier.size(34.dp).clip(CircleShape).clickable { onQueryChange("") }, contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian", tint = c.secondaryLabel, modifier = Modifier.size(18.dp)) }
        }
        AnimatedVisibility(focused, enter = fadeIn() + expandHorizontally(Nt.motion.move()), exit = fadeOut() + shrinkHorizontally(Nt.motion.move())) {
            BarTextButton("Batal", Modifier.padding(start = 6.dp)) { onQueryChange(""); focus.clearFocus() }
        }
    }
}

/** Saringan. Yang aktif terisi warna aksen, yang lain hanya garis tepi. */
@Composable
fun NtChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val c = Nt.colors
    val bg by animateColorAsState(if (selected) c.accentFill else Color.Transparent, Nt.motion.quick(), label = "chip")
    val fg by animateColorAsState(if (selected) c.onAccent else c.secondaryLabel, Nt.motion.quick(), label = "chipText")
    val haptics = rememberHaptics()
    Row(
        modifier.clip(CircleShape).background(bg).border(1.dp, if (selected) Color.Transparent else c.separator, CircleShape)
            .bounceClick(role = Role.Checkbox) { haptics.tick(); onClick() }.semantics { this.selected = selected }
            .heightIn(min = 34.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(label, color = fg, fontSize = Nt.size.small, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Tombol utama. [quiet] = pilihan kedua: isi tipis, tulisan aksen. */
@Composable
fun NtFilledButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Nt.colors.accent,
    enabled: Boolean = true,
    compact: Boolean = false,
    quiet: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val c = Nt.colors
    // Tombol utama memakai isi aksen; tombol berpigmen (merah, hijau) tetap memakai pigmennya.
    val main = color == c.accent
    val bg = when { !enabled -> c.fill; quiet -> color.copy(alpha = if (c.dark) 0.18f else 0.12f); main -> c.accentFill; else -> color }
    val fg = when { !enabled -> c.tertiaryLabel; quiet -> color; main -> c.onAccent; else -> c.onTint }
    Row(
        modifier.heightIn(min = if (compact) 42.dp else 52.dp).clip(if (compact) CircleShape else Nt.shape.medium).background(bg)
            .bounceClick(enabled = enabled, pressedScale = 0.98f, onClick = onClick).padding(horizontal = if (compact) 14.dp else 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        FitText(text, color = fg, style = LocalTextStyle.current.copy(fontSize = if (compact) Nt.size.callout else Nt.size.body, fontWeight = FontWeight.SemiBold))
    }
}

/** Centang. Saat selesai, dua daun kecil mekar sekali dari lingkarannya. */
@Composable
fun CheckCircle(checked: Boolean, onToggle: (() -> Unit)?, modifier: Modifier = Modifier, color: Color = Nt.colors.accent, size: Dp = 24.dp, label: String? = null) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val fill by animateFloatAsState(if (checked) 1f else 0f, Nt.motion.settle(), label = "check")
    val bloom = rememberBloom(checked)
    val leafA = c.leaf
    val leafB = c.leafYoung
    Box(modifier, contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val b = bloom.value
            if (b <= 0f || b >= 1f) return@Canvas
            val r = size.toPx() / 2
            val len = r * 1.1f * kotlin.math.sin(b * Math.PI.toFloat())
            val o = r * (0.7f + 0.5f * b)
            for ((k, a) in listOf(-38f, -142f, 30f, 150f).withIndex()) {
                val rad = Math.toRadians(a.toDouble())
                leaf(center + Offset((kotlin.math.cos(rad) * o).toFloat(), (kotlin.math.sin(rad) * o).toFloat()), len, a, if (k % 2 == 0) leafA else leafB)
            }
        }
        Box(
            Modifier.size(maxOf(size + 14.dp, 40.dp)).clip(CircleShape).then(
                if (onToggle == null) Modifier else Modifier.toggleable(checked, remember { MutableInteractionSource() }, null, role = Role.Checkbox) {
                    if (it) haptics.success() else haptics.tap()
                    onToggle()
                }
            ).then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(size).clip(CircleShape).border(1.6.dp, if (checked) color else c.tertiaryLabel, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(size).graphicsLayer { scaleX = fill; scaleY = fill; alpha = fill }.clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = c.onTint, modifier = Modifier.size(size * 0.66f))
                }
            }
        }
    }
}

/** 0..1 sekali tiap [checked] berubah jadi true (tidak saat pertama tampil). */
@Composable
private fun rememberBloom(checked: Boolean): androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val anim = remember { androidx.compose.animation.core.Animatable(1f) }
    var was by remember { mutableStateOf(checked) }
    val still = !com.notara.app.ui.loopsOn()
    androidx.compose.runtime.LaunchedEffect(checked) {
        if (checked && !was && !still) { was = true; anim.snapTo(0f); anim.animateTo(1f, androidx.compose.animation.core.tween(520, easing = Nt.motion.ease)) }
        was = checked
    }
    return anim
}
