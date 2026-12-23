package com.notara.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.notara.app.data.Note
import com.notara.app.data.QuickParser
import com.notara.app.data.QuickTimes
import com.notara.app.data.Reminder
import com.notara.app.data.ReminderRepeat
import com.notara.app.data.RepeatType
import com.notara.app.sound.SoundStore
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.SheetHeader

/** Waktu awal pengingat baru: jam bulat berikutnya. */
private fun defaultTrigger(): Long {
    val hour = 60 * 60_000L
    return (System.currentTimeMillis() / hour + 1) * hour
}

/** Waktu yang disebut di judul ("bayar kos besok jam 7"), atau null. */
private fun timeInTitle(title: String): QuickParser.Result? {
    if (title.length < 6) return null
    val r = QuickParser.parse("ingetin $title")
    return r.takeIf { it.at != null && (it.hasTime || it.hasDate) && it.title.isNotBlank() }
}

/**
 * v2.9: membuat pengingat cukup judul dan satu ketukan waktu. Waktu yang ditulis di judul ikut
 * dikenali. Sisanya (keterangan, alarm, suara, catatan terkait) dilipat sampai dibutuhkan.
 */
@Composable
internal fun ReminderEditorSheet(
    initial: Reminder?, notes: List<Note>, onDismiss: () -> Unit, onSave: (Reminder) -> Unit, onDelete: (Reminder) -> Unit
) {
    val c = Nt.colors
    val context = LocalContext.current
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var description by rememberSaveable { mutableStateOf(initial?.description ?: "") }
    var triggerAt by rememberSaveable { mutableLongStateOf(initial?.triggerAt ?: defaultTrigger()) }
    var repeat by rememberSaveable { mutableStateOf(initial?.repeatType ?: RepeatType.NONE) }
    var noteId by rememberSaveable { mutableStateOf(initial?.noteId) }
    var enabled by rememberSaveable { mutableStateOf(initial?.enabled ?: true) }
    // v2.1: suara sendiri untuk pengingat ini (null = suara pengingat bawaan).
    var soundUri by rememberSaveable { mutableStateOf(initial?.soundUri) }
    // v2.4: mode alarm (layar penuh, nada dering terus sampai dimatikan).
    var alarm by rememberSaveable { mutableStateOf(initial?.alarm ?: false) }
    var pickSound by remember { mutableStateOf(false) }
    var more by rememberSaveable {
        mutableStateOf(initial != null && (initial.description.isNotBlank() || initial.noteId != null || initial.soundUri != null || !initial.enabled))
    }
    // v2.6: tanggal asli pengulangan (tanggal 31 tetap 31 walau bunyi berikutnya 28 Februari).
    val anchorAt = remember(initial, triggerAt, repeat) { ReminderRepeat.anchorAfterEdit(initial, triggerAt, repeat) }
    val past = repeat == RepeatType.NONE && triggerAt < System.currentTimeMillis()
    val times = remember { QuickTimes.choices(System.currentTimeMillis()) }
    val heard = remember(title) { if (initial == null) timeInTitle(title) else null }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (initial == null) { kotlinx.coroutines.delay(260); runCatching { focus.requestFocus() } } }

    fun save() {
        val base = initial ?: Reminder(title = "", triggerAt = triggerAt)
        onSave(
            base.copy(
                title = title.trim(), description = description.trim(), triggerAt = triggerAt, repeat = repeat.name, noteId = noteId,
                enabled = enabled, soundUri = soundUri, alarm = alarm, anchorAt = anchorAt
            )
        )
    }

    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader(
                title = if (initial == null) "Pengingat baru" else "Ubah pengingat", confirmText = "Simpan", confirmEnabled = title.isNotBlank(),
                onCancel = onDismiss, onConfirm = ::save
            )
            Box(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 14.dp, bottom = 4.dp)) {
                val style = Nt.text.own.copy(fontSize = Nt.size.title, color = c.label)
                if (title.isEmpty()) Text("Ingatkan apa?", style = style, color = c.tertiaryLabel)
                BasicTextField(
                    value = title, onValueChange = { title = it }, textStyle = style, cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
            }
            AnimatedVisibility(heard != null, enter = expandVertically(Nt.motion.move()) + fadeIn(), exit = shrinkVertically(Nt.motion.move()) + fadeOut()) {
                heard?.let { r ->
                    val at = r.at ?: return@let
                    val word = Fmt.relativeDay(at) + " " + Fmt.time(at) + if (r.repeat != RepeatType.NONE) ", " + r.repeat.label.lowercase() else ""
                    NtFilledButton(
                        "Pakai $word", Modifier.padding(horizontal = Nt.space.page).padding(top = 8.dp), compact = true, quiet = true, icon = Icons.Rounded.Schedule
                    ) {
                        triggerAt = at
                        repeat = r.repeat
                        title = Fmt.capitalized(r.title)
                    }
                }
            }

            SectionHeader("Kapan")
            if (initial == null) ChipFlow {
                times.forEach { t -> NtChip(t.label, selected = triggerAt == t.at, onClick = { triggerAt = t.at }) }
            }
            NtSection(
                footer = if (past) "Waktunya sudah lewat, jadi tidak akan berbunyi. Pilih waktu yang akan datang." else ReminderRepeat.shortMonthNote(anchorAt, repeat)
            ) { DateTimeRows("Waktu", triggerAt, { triggerAt = it }) }

            SectionHeader("Ulangi")
            ChipFlow { RepeatType.entries.forEach { r -> NtChip(r.label, selected = repeat == r, onClick = { repeat = r }) } }

            NtSection {
                NtRow(
                    title = "Bunyi seperti alarm", subtitle = if (alarm) "Layar penuh, berdering sampai dimatikan" else null, icon = Icons.Rounded.Alarm,
                    trailing = { NtSwitch(alarm, { alarm = it }) }
                )
                if (!more) {
                    SectionDivider(58.dp)
                    NtRow(title = "Keterangan, suara, catatan terkait", icon = Icons.Rounded.ExpandMore, onClick = { more = true })
                }
            }
            AnimatedVisibility(more, enter = expandVertically(Nt.motion.move()) + fadeIn(), exit = fadeOut()) {
                Column {
                    NtSection { CellTextField(description, { description = it }, "Keterangan", singleLine = false, minHeight = 70) }
                    NtSection {
                        NtRow(
                            title = "Suara", icon = Icons.Rounded.MusicNote, chevron = true, onClick = { pickSound = true },
                            value = if (soundUri == null) (if (alarm) "Nada alarm HP" else "Bawaan") else SoundStore.label(context, soundUri)
                        )
                        SectionDivider(58.dp)
                        MenuPickerRow(
                            title = "Catatan terkait",
                            value = noteId?.let { id -> notes.firstOrNull { it.id == id }?.title?.ifBlank { "Tanpa judul" } } ?: "Tidak ada",
                            options = listOf<Pair<Long?, String>>(null to "Tidak ada") + notes.map { it.id to it.title.ifBlank { "Tanpa judul" } },
                            onPick = { noteId = it }, icon = Icons.Rounded.NoteAlt
                        )
                        if (initial != null) {
                            SectionDivider(58.dp)
                            NtRow(title = "Aktif", icon = Icons.Rounded.Notifications, trailing = { NtSwitch(enabled, { enabled = it }) })
                        }
                    }
                }
            }
            if (initial != null) NtSection { NtActionRow("Hapus pengingat", color = c.red, centered = true) { onDelete(initial) } }
        }
    }
    if (pickSound) SoundPickerSheet(
        title = "Suara pengingat ini", target = "reminder_edit", current = soundUri, kindLabel = "suara pengingat ini",
        onDismiss = { pickSound = false }, onPick = { soundUri = it; pickSound = false }
    )
}
