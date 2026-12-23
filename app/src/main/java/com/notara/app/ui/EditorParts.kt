package com.notara.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.MenuAction
import com.notara.app.ui.kit.MonthDatePicker
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtContextMenu
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.TimeWheels
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.withDate

/*
 * Potongan form yang dipakai lembar Pengingat dan Acara: kolom teks
 * tanpa garis, baris tanggal/jam yang membuka kalender/roda di tempat
 *, dan baris pilihan dengan menu.
 */

/** Kolom teks polos di dalam sel. */
@Composable
fun CellTextField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Int = 46,
    big: Boolean = false
) {
    val c = Nt.colors
    val size = if (big) Nt.size.heading else Nt.size.body
    Box(modifier.fillMaxWidth().heightIn(min = minHeight.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (value.isEmpty()) Text(placeholder, fontSize = size, color = c.tertiaryLabel)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            textStyle = TextStyle(fontSize = size, color = c.label, lineHeight = 24.sp, fontFamily = Nt.font.sans),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Nilai berbentuk kapsul abu (dipakai baris tanggal/jam). */
@Composable
private fun PillValue(text: String, active: Boolean) {
    val c = Nt.colors
    Text(
        text,
        fontSize = Nt.size.body,
        color = if (active) c.accent else c.label,
        modifier = Modifier
            .clip(Nt.shape.small)
            .background(c.fill)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

/**
 * Baris tanggal + baris jam. Mengetuk nilai membuka kalender/roda
 * di bawahnya (hanya satu yang terbuka).
 */
@Composable
fun DateTimeRows(
    label: String,
    millis: Long,
    onChange: (Long) -> Unit,
    showTime: Boolean = true,
    icon: ImageVector? = Icons.Rounded.CalendarMonth,
    iconColor: Color = Nt.colors.secondaryLabel
) {
    val haptics = rememberHaptics()
    var open by remember { mutableStateOf(0) } // 0 tutup, 1 tanggal, 2 jam
    NtRow(
        title = label,
        icon = icon,
        iconColor = iconColor,
        trailing = {
            val date: @Composable () -> Unit = {
                Box(Modifier.clip(Nt.shape.small).bounceClick(pressedScale = 0.92f) { haptics.tick(); open = if (open == 1) 0 else 1 }) { PillValue(Fmt.mediumDate(millis), open == 1) }
            }
            val clock: @Composable () -> Unit = {
                Box(Modifier.clip(Nt.shape.small).bounceClick(pressedScale = 0.92f) { haptics.tick(); open = if (open == 2) 0 else 2 }) { PillValue(Fmt.time(millis), open == 2) }
            }
            // HP kecil atau huruf besar: jamnya turun ke bawah tanggal, supaya nama barisnya tidak terpotong.
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            when {
                !showTime -> date()
                config.screenWidthDp / config.fontScale < 340 -> Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp), horizontalAlignment = androidx.compose.ui.Alignment.End) { date(); clock() }
                else -> androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) { date(); clock() }
            }
        }
    )
    AnimatedVisibility(open == 1, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column {
            SectionDivider()
            MonthDatePicker(selectedDay = millis, onSelect = { day -> onChange(withDate(millis, day)) })
        }
    }
    AnimatedVisibility(open == 2 && showTime, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column {
            SectionDivider()
            TimeWheels(millis = millis, onChange = onChange, modifier = Modifier.padding(vertical = 8.dp))
        }
    }
}

/** Baris pilihan dengan menu (mis. Ulangi, Peringatan, Catatan terkait). */
@Composable
fun <T> MenuPickerRow(
    title: String,
    value: String,
    options: List<Pair<T, String>>,
    onPick: (T) -> Unit,
    icon: ImageVector? = null,
    iconColor: Color = Nt.colors.secondaryLabel
) {
    var open by remember { mutableStateOf(false) }
    Box {
        NtRow(
            title = title,
            icon = icon,
            iconColor = iconColor,
            value = value,
            chevron = true,
            onClick = { open = true }
        )
        Box(Modifier.align(androidx.compose.ui.Alignment.TopEnd)) {
            NtContextMenu(
                expanded = open,
                onDismiss = { open = false },
                actions = options.map { (key, label) ->
                    MenuAction(label) { onPick(key) }
                }
            )
        }
    }
}

val RepeatOptions: List<Pair<RepeatType, String>> = listOf(
    RepeatType.NONE to "Tidak pernah",
    RepeatType.DAILY to "Setiap hari",
    RepeatType.WEEKLY to "Setiap minggu",
    RepeatType.MONTHLY to "Setiap bulan",
    RepeatType.YEARLY to "Setiap tahun"
)

fun repeatLabel(type: RepeatType): String = RepeatOptions.first { it.first == type }.second

