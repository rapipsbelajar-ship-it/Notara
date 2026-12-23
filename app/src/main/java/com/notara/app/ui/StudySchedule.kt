package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CoPresent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.ClassSlot
import com.notara.app.data.StudyMath
import com.notara.app.data.Subject
import com.notara.app.ui.kit.ColorDotChoice
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.TimeWheels
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider
import java.util.Calendar

@Composable
internal fun ScheduleSection(vm: StudyViewModel, onBoard: () -> Unit) {
    val c = Nt.colors
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val slots by vm.slots.collectAsStateWithLifecycle()
    val today = remember { StudyMath.dayOfWeek(System.currentTimeMillis()) }
    var day by rememberSaveable { mutableIntStateOf(today) }
    var editing by remember { mutableStateOf<ClassSlot?>(null) }
    var creating by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf(false) }
    val daySlots = remember(slots, day) { StudyMath.slotsOn(slots, day) }
    val nowMinute = StudyMath.minuteOfDay(System.currentTimeMillis())

    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudyMath.DayShort.forEachIndexed { i, name ->
            val d = i + 1
            val count = slots.count { it.dayOfWeek == d }
            NtChip(name, day == d, { day = d }, Modifier.semantics { if (count > 0) stateDescription = "$count pelajaran" })
        }
    }
    if (subjects.isEmpty()) {
        EmptyState(
            "Belum ada jadwal", "Tambah mata pelajaranmu dulu, lalu isi jam pelajarannya per hari.",
            action = "Tambah mata pelajaran", onAction = { managing = true }
        )
        BoardRow("Foto miring diluruskan, bayangannya dibuang, lalu masuk ke catatan baru.", onBoard)
    } else {
        PageHeader(StudyMath.DayNames[day - 1], detail = if (day == today) "hari ini" else null)
        if (daySlots.isEmpty()) Text(
            "Tidak ada pelajaran.", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 6.dp)
        )
        val states = if (day == today) StudyMath.todayStates(daySlots, nowMinute).toMap() else emptyMap()
        daySlots.forEachIndexed { i, s ->
            Box(if (i > 0) Modifier.topDivider(Nt.space.page + 68.dp) else Modifier) {
                SlotLine(s, subjects.firstOrNull { it.id == s.subjectId }, states[s]) { editing = s }
            }
        }
        BoardRow("Foto miring diluruskan, bayangannya dibuang, lalu masuk ke catatan pelajaran yang sedang berlangsung.", onBoard)
        NtSection {
            NtActionRow("Tambah jam pelajaran") { creating = true }
            SectionDivider()
            NtRow("Mata pelajaran", value = "${subjects.size}", chevron = true) { managing = true }
        }
    }
    if (creating || editing != null) {
        SlotEditorSheet(
            initial = editing,
            defaultDay = day,
            subjects = subjects,
            allSlots = slots,
            onAddSubject = { name, done -> vm.saveSubject(Subject(name = name, colorIndex = subjects.size % EventColorNames.size), done) },
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveSlot(it); creating = false; editing = null; day = it.dayOfWeek },
            onDelete = { vm.deleteSlot(it); editing = null }
        )
    }
    if (managing) {
        SubjectsSheet(vm, subjects, onDismiss = { managing = false })
    }
}

@Composable
fun SlotLine(slot: ClassSlot, subject: Subject?, state: StudyMath.SlotState?, onClick: (() -> Unit)?) {
    val c = Nt.colors
    Row(
        Modifier.fillMaxWidth().rowClick(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = Nt.space.page, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.widthIn(min = 56.dp).padding(end = 6.dp)) {
            Text(StudyMath.clock(slot.startMinute), fontSize = Nt.size.callout, color = if (state == StudyMath.SlotState.DONE) c.tertiaryLabel else c.label, fontWeight = FontWeight.Medium)
            Text(StudyMath.clock(slot.endMinute), fontSize = Nt.size.footnote, color = c.secondaryLabel)
        }
        Box(Modifier.width(3.dp).height(36.dp).clip(CircleShape).background(subjectColor(subject)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                subject?.name ?: "Pelajaran", fontSize = Nt.size.body,
                color = if (state == StudyMath.SlotState.DONE) c.secondaryLabel else c.label,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val sub = listOf(slot.room, subject?.teacher.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1)
        }
        when (state) {
            StudyMath.SlotState.NOW -> Text("Sekarang", fontSize = Nt.size.footnote, fontWeight = FontWeight.SemiBold, color = c.accent)
            StudyMath.SlotState.NEXT -> Text("Berikutnya", fontSize = Nt.size.footnote, color = c.secondaryLabel)
            else -> {}
        }
    }
}

private fun minuteMillis(minute: Int): Long = CalendarMath.startOfDay(System.currentTimeMillis()) + minute * 60_000L
private fun millisMinute(millis: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

@Composable
private fun SlotEditorSheet(
    initial: ClassSlot?,
    defaultDay: Int,
    subjects: List<Subject>,
    allSlots: List<ClassSlot>,
    onAddSubject: (String, (Long) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ClassSlot) -> Unit,
    onDelete: (ClassSlot) -> Unit
) {
    val c = Nt.colors
    val lastEnd = remember { StudyMath.slotsOn(allSlots, defaultDay).lastOrNull()?.endMinute }
    var subjectId by rememberSaveable { mutableStateOf(initial?.subjectId ?: subjects.firstOrNull()?.id) }
    var day by rememberSaveable { mutableIntStateOf(initial?.dayOfWeek ?: defaultDay) }
    var start by rememberSaveable { mutableIntStateOf(initial?.startMinute ?: (lastEnd ?: 7 * 60)) }
    var end by rememberSaveable { mutableIntStateOf(initial?.endMinute ?: ((lastEnd ?: 7 * 60) + 90)) }
    var room by rememberSaveable { mutableStateOf(initial?.room ?: "") }
    var editTime by remember { mutableIntStateOf(0) } // 0 tutup, 1 mulai, 2 selesai
    var newSubject by remember { mutableStateOf(false) }
    val draft = ClassSlot(id = initial?.id ?: 0, subjectId = subjectId ?: 0, dayOfWeek = day, startMinute = start, endMinute = end, room = room.trim())
    val valid = subjectId != null && StudyMath.validSlot(start, end)
    val clash = remember(allSlots, day, start, end) { StudyMath.clashes(allSlots, draft) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader(
                title = if (initial == null) "Jam pelajaran" else "Ubah jam",
                confirmText = if (initial == null) "Tambah" else "Simpan",
                confirmEnabled = valid,
                onCancel = onDismiss,
                onConfirm = { onSave(draft.copy(createdAt = initial?.createdAt ?: System.currentTimeMillis())) }
            )
            NtSection {
                MenuPickerRow(
                    title = "Pelajaran",
                    value = subjects.firstOrNull { it.id == subjectId }?.name ?: "Pilih",
                    options = subjects.map { it.id to it.name } + (-1L to "Mata pelajaran baru"),
                    onPick = { if (it == -1L) newSubject = true else subjectId = it }
                )
                SectionDivider()
                CellTextField(room, { room = it.take(40) }, "Ruang (opsional)")
            }
            NtSection(header = "Hari") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudyMath.DayShort.forEachIndexed { i, name -> NtChip(name, day == i + 1, { day = i + 1 }) }
                }
            }
            NtSection(
                header = "Jam",
                footer = when {
                    !StudyMath.validSlot(start, end) -> "Jam selesai harus setelah jam mulai."
                    clash.isNotEmpty() -> "Bentrok dengan jam lain di hari yang sama (" +
                        clash.joinToString { StudyMath.clock(it.startMinute) + "–" + StudyMath.clock(it.endMinute) } + ")."
                    else -> null
                }
            ) {
                NtRow("Mulai", value = StudyMath.clock(start), chevron = true) { editTime = if (editTime == 1) 0 else 1 }
                if (editTime == 1) {
                    TimeWheels(minuteMillis(start), { t ->
                        val m = millisMinute(t)
                        val dur = (end - start).coerceAtLeast(15)
                        start = m
                        end = (m + dur).coerceAtMost(24 * 60)
                    }, Modifier.padding(vertical = 8.dp))
                }
                SectionDivider()
                NtRow("Selesai", value = StudyMath.clock(end), chevron = true) { editTime = if (editTime == 2) 0 else 2 }
                if (editTime == 2) {
                    TimeWheels(minuteMillis(end.coerceAtMost(24 * 60 - 1)), { t -> end = millisMinute(t) }, Modifier.padding(vertical = 8.dp))
                }
            }
            if (initial != null) {
                NtSection { NtActionRow("Hapus jam pelajaran", color = c.red, centered = true) { onDelete(initial) } }
            }
        }
    }
    if (newSubject) {
        SubjectEditorSheet(
            initial = null,
            onDismiss = { newSubject = false },
            onSave = { s -> onAddSubject(s.name) { id -> subjectId = id }; newSubject = false },
            onDelete = {}
        )
    }
}

@Composable
private fun SubjectsSheet(vm: StudyViewModel, subjects: List<Subject>, onDismiss: () -> Unit) {
    val c = Nt.colors
    var editing by remember { mutableStateOf<Subject?>(null) }
    var creating by remember { mutableStateOf(false) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader(title = "Mata pelajaran", cancelText = "Tutup", onCancel = onDismiss, onConfirm = null)
            NtSection {
                subjects.forEachIndexed { i, s ->
                    if (i > 0) SectionDivider(48.dp)
                    Row(
                        Modifier.fillMaxWidth().rowClick { editing = s }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(subjectColor(s)))
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, fontSize = Nt.size.body, color = c.label)
                            if (s.teacher.isNotBlank()) Text(s.teacher, fontSize = Nt.size.footnote, color = c.secondaryLabel)
                        }
                    }
                }
                if (subjects.isNotEmpty()) SectionDivider(48.dp)
                NtActionRow("Tambah mata pelajaran") { creating = true }
            }
        }
    }
    if (creating || editing != null) {
        SubjectEditorSheet(
            initial = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { s ->
                vm.saveSubject(if (editing == null) s.copy(colorIndex = s.colorIndex) else s)
                creating = false; editing = null
            },
            onDelete = { vm.deleteSubject(it); editing = null }
        )
    }
}

@Composable
private fun SubjectEditorSheet(initial: Subject?, onDismiss: () -> Unit, onSave: (Subject) -> Unit, onDelete: (Subject) -> Unit) {
    val c = Nt.colors
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var teacher by rememberSaveable { mutableStateOf(initial?.teacher ?: "") }
    var color by rememberSaveable { mutableIntStateOf(initial?.colorIndex ?: 4) }
    var confirmDelete by remember { mutableStateOf(false) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader(
                title = if (initial == null) "Mapel baru" else "Mata pelajaran",
                confirmText = if (initial == null) "Tambah" else "Simpan",
                confirmEnabled = name.isNotBlank(),
                onCancel = onDismiss,
                onConfirm = { onSave((initial ?: Subject(name = "")).copy(name = name.trim(), teacher = teacher.trim(), colorIndex = color)) }
            )
            NtSection {
                CellTextField(name, { name = it.take(40) }, "Nama, mis. Matematika", big = true)
                SectionDivider()
                CellTextField(teacher, { teacher = it.take(40) }, "Guru / dosen (opsional)")
            }
            NtSection(header = "Warna") {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    EventColorNames.indices.forEach { i -> ColorDotChoice(eventColor(i), color == i) { color = i } }
                }
            }
            if (initial != null) {
                NtSection(footer = "Jam pelajaran dan nilainya ikut terhapus. Tugas dan ujiannya tetap ada tanpa mata pelajaran.") {
                    NtActionRow("Hapus mata pelajaran", color = c.red, centered = true) { confirmDelete = true }
                }
            }
        }
    }
    if (confirmDelete && initial != null) {
        NtAlert(
            title = "Hapus ${initial.name}?",
            message = "Jam pelajaran dan nilai mapel ini ikut terhapus.",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { onDelete(initial) },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun BoardRow(footer: String, onBoard: () -> Unit) = NtSection(Modifier.padding(top = 18.dp), footer = footer) {
    NtRow("Foto papan tulis", icon = Icons.Rounded.CoPresent, chevron = true, onClick = onBoard)
}
