package com.notara.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.notara.app.data.CalendarMath
import com.notara.app.data.Event
import com.notara.app.data.RepeatType
import com.notara.app.ui.kit.ColorDotChoice
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.withTime

private const val HOUR_MS = 60 * 60_000L

private val TimedAlertOptions = listOf(Event.NO_ALERT, 0, 5, 15, 30, 60, 120, 1440)

/** Acara sepanjang hari mulai 00.00, jadi peringatan dihitung ke jam 09.00. */
private val AllDayAlertOptions = listOf(
    Event.NO_ALERT to "Tidak ada",
    900 to "Sehari sebelumnya (09.00)",
    2340 to "2 hari sebelumnya (09.00)",
    9540 to "Seminggu sebelumnya (09.00)"
)

private fun alertText(minutes: Int, allDay: Boolean): String =
    if (allDay) AllDayAlertOptions.firstOrNull { it.first == minutes }?.second ?: Fmt.alertLabel(minutes)
    else Fmt.alertLabel(minutes)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventEditorSheet(
    initial: Event,
    onDismiss: () -> Unit,
    onSave: (Event) -> Unit,
    onDelete: (Event) -> Unit
) {
    val c = Nt.colors
    val isNew = initial.id == 0L
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var location by rememberSaveable { mutableStateOf(initial.location) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    var allDay by rememberSaveable { mutableStateOf(initial.allDay) }
    var startAt by rememberSaveable { mutableStateOf(initial.startAt) }
    var hasEnd by rememberSaveable { mutableStateOf(initial.endAt != null) }
    var endAt by rememberSaveable {
        mutableStateOf(initial.endAt ?: (initial.startAt + if (initial.allDay) CalendarMath.DAY_MS else HOUR_MS))
    }
    var repeat by rememberSaveable { mutableStateOf(initial.repeatType) }
    var alert by rememberSaveable { mutableStateOf(initial.alertMinutes) }
    var color by rememberSaveable { mutableStateOf(initial.colorIndex) }

    val endValid = !hasEnd || endAt > startAt || (!allDay && endAt == startAt)

    fun changeStart(newStart: Long) {
        val duration = endAt - startAt
        startAt = if (allDay) CalendarMath.startOfDay(newStart) else newStart
        if (hasEnd) endAt = startAt + duration.coerceAtLeast(if (allDay) CalendarMath.DAY_MS else 0L)
    }

    NtSheet(
        onDismissRequest = onDismiss
    ) {
        InSheet {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = if (isNew) "Acara baru" else "Ubah acara",
                    confirmText = "Simpan",
                    confirmEnabled = endValid,
                    onCancel = onDismiss,
                    onConfirm = {
                        onSave(
                            initial.copy(
                                title = title.trim().ifBlank { "Acara baru" },
                                location = location.trim(),
                                notes = notes.trim(),
                                allDay = allDay,
                                startAt = startAt,
                                endAt = if (hasEnd) endAt else null,
                                repeat = repeat.name,
                                alertMinutes = alert,
                                colorIndex = color
                            )
                        )
                    }
                )
                NtSection {
                    CellTextField(title, { title = it }, "Judul", big = true)
                    SectionDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp)) {
                        Icon(Icons.Rounded.LocationOn, null, tint = c.secondaryLabel, modifier = Modifier.size(18.dp))
                        CellTextField(location, { location = it }, "Lokasi", modifier = Modifier.weight(1f))
                    }
                }
                NtSection(footer = if (!endValid) "Waktu selesai harus setelah waktu mulai." else null) {
                    NtRow(
                        title = "Sepanjang hari",
                        icon = Icons.Rounded.WbSunny,
                        trailing = {
                            NtSwitch(allDay, { on ->
                                allDay = on
                                if (on) {
                                    startAt = CalendarMath.startOfDay(startAt)
                                    endAt = maxOf(CalendarMath.startOfDay(endAt), startAt) + CalendarMath.DAY_MS
                                    if (alert >= 0) alert = 900
                                } else {
                                    startAt = withTime(startAt, 9, 0)
                                    endAt = startAt + HOUR_MS
                                    if (alert >= 0) alert = 15
                                }
                            })
                        }
                    )
                    SectionDivider(56.dp)
                    DateTimeRows("Mulai", startAt, { changeStart(it) }, showTime = !allDay)
                    SectionDivider(56.dp)
                    NtRow(
                        title = "Waktu selesai",
                        icon = Icons.Rounded.Schedule,
                        trailing = { NtSwitch(hasEnd, { hasEnd = it }) }
                    )
                    if (hasEnd) {
                        SectionDivider(56.dp)
                        if (allDay) {
                            DateTimeRows(
                                "Sampai",
                                endAt - CalendarMath.DAY_MS,
                                { d -> endAt = CalendarMath.startOfDay(d) + CalendarMath.DAY_MS },
                                showTime = false,
                                icon = Icons.Rounded.EventAvailable
                            )
                        } else {
                            DateTimeRows("Selesai", endAt, { endAt = it }, icon = Icons.Rounded.EventAvailable)
                        }
                    }
                }
                NtSection(
                    footer = buildString {
                        if (alert >= 0) append("Peringatan muncul sebagai notifikasi dan bisa ditunda, sama seperti pengingat.")
                        if (!isNew && repeat != RepeatType.NONE) {
                            if (isNotEmpty()) append(" ")
                            append("Perubahan berlaku untuk semua kemunculan.")
                        }
                    }.ifBlank { null }
                ) {
                    MenuPickerRow(
                        title = "Ulangi",
                        value = repeatLabel(repeat),
                        options = RepeatOptions,
                        onPick = { repeat = it },
                        icon = Icons.Rounded.Repeat
                    )
                    SectionDivider(56.dp)
                    MenuPickerRow(
                        title = "Peringatan",
                        value = alertText(alert, allDay),
                        options = if (allDay) AllDayAlertOptions else TimedAlertOptions.map { it to Fmt.alertLabel(it) },
                        onPick = { alert = it },
                        icon = Icons.Rounded.Notifications
                    )
                }
                NtSection {
                    NtRow(title = "Warna", icon = Icons.Rounded.Palette, iconColor = eventColor(color), value = EventColorNames[color.mod(EventColorNames.size)])
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        EventColorNames.indices.forEach { i ->
                            ColorDotChoice(eventColor(i), selected = i == color) { color = i }
                        }
                    }
                }
                NtSection {
                    CellTextField(notes, { notes = it }, "Catatan", singleLine = false, minHeight = 90)
                }
                if (!isNew) {
                    NtSection {
                        NtActionRow("Hapus acara", color = c.red, centered = true) { onDelete(initial) }
                    }
                }
            }
        }
    }
}
