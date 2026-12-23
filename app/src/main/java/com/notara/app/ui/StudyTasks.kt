package com.notara.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.SchoolTask
import com.notara.app.data.StudyMath
import com.notara.app.data.Subject
import com.notara.app.ui.kit.CheckCircle
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

@Composable
internal fun TasksSection(vm: StudyViewModel, newTask: Int) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<SchoolTask?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(newTask) { if (newTask > 0) creating = true }
    val now = System.currentTimeMillis()
    val shown = remember(tasks, filter) { tasks.filter { filter == null || it.subjectId == filter } }
    val groups = remember(shown, now / 60_000) { StudyMath.grouped(shown, now) }

    if (subjects.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NtChip("Semua", filter == null, { filter = null })
            subjects.forEach { s -> NtChip(s.name, filter == s.id, { filter = s.id }) }
        }
    }
    if (groups.isEmpty()) {
        EmptyState(
            "Tidak ada tugas", "Catat PR, tugas, dan ujian beserta tenggatnya. Notara bisa mengingatkan sebelum tenggat.",
            action = "Tambah tugas", onAction = { creating = true }
        )
    }
    groups.forEach { (group, list) ->
        val done = group == StudyMath.TaskGroup.DONE
        if (done) PageHeader(group.title, detail = "${list.size}", action = if (showDone) "Sembunyikan" else "Tampilkan", onAction = { showDone = !showDone })
        else PageHeader(group.title)
        if (!done || showDone) (if (done) list.take(30) else list).forEachIndexed { i, t ->
            Box(if (i > 0) Modifier.topDivider(Nt.space.page + 44.dp) else Modifier) {
                TaskLine(t, subjects.firstOrNull { it.id == t.subjectId }, now, onToggle = {
                    if (!done) haptics.success()
                    vm.setTaskDone(t, !done)
                }) { editing = t }
            }
        }
    }
    if (creating || editing != null) {
        TaskEditorSheet(
            initial = editing,
            subjects = subjects,
            defaultSubject = filter,
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveTask(it); creating = false; editing = null },
            onDelete = { vm.deleteTask(it); editing = null }
        )
    }
}

/** Label tenggat singkat: "Hari ini 21.00", "Rab, 24 Des 07.00", "Tanpa tenggat". */
fun dueLabel(task: SchoolTask): String =
    if (!task.hasDue) "Tanpa tenggat" else Fmt.capitalized(Fmt.relativeDay(task.dueAt)) + " · " + Fmt.time(task.dueAt)

@Composable
fun TaskLine(task: SchoolTask, subject: Subject?, now: Long, onToggle: () -> Unit, onOpen: (() -> Unit)?) {
    val c = Nt.colors
    val late = !task.done && task.hasDue && task.dueAt < now
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = Nt.space.page - 12.dp, end = Nt.space.page, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CheckCircle(task.done, onToggle = onToggle, color = subjectColor(subject))
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f).clip(Nt.shape.small).rowClick(enabled = onOpen != null) { onOpen?.invoke() }.padding(vertical = 5.dp)) {
            Text(
                task.title, fontSize = Nt.size.body,
                color = if (task.done) c.secondaryLabel else c.label,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(subject?.name, dueLabel(task)).joinToString(" · ") + if (task.hasReminder && !task.done) ", diingatkan" else "",
                fontSize = Nt.size.footnote, color = if (late) c.red else c.secondaryLabel, maxLines = 1
            )
        }
    }
}

private val RemindOptions = listOf(
    SchoolTask.NO_REMINDER to "Tidak ada",
    0 to "Saat tenggat",
    60 to "1 jam sebelum",
    180 to "3 jam sebelum",
    24 * 60 to "1 hari sebelum",
    2 * 24 * 60 to "2 hari sebelum"
)

@Composable
private fun TaskEditorSheet(
    initial: SchoolTask?,
    subjects: List<Subject>,
    defaultSubject: Long?,
    onDismiss: () -> Unit,
    onSave: (SchoolTask) -> Unit,
    onDelete: (SchoolTask) -> Unit
) {
    val c = Nt.colors
    var title by rememberSaveable { mutableStateOf(initial?.title ?: "") }
    var notes by rememberSaveable { mutableStateOf(initial?.notes ?: "") }
    var subjectId by rememberSaveable { mutableStateOf(initial?.subjectId ?: defaultSubject) }
    var hasDue by rememberSaveable { mutableStateOf(initial?.hasDue ?: true) }
    var due by rememberSaveable {
        mutableLongStateOf(initial?.dueAt?.takeIf { it > 0 } ?: (CalendarMath.addDays(CalendarMath.startOfDay(System.currentTimeMillis()), 1) + 7 * 60 * 60_000L))
    }
    var remind by rememberSaveable { mutableIntStateOf(initial?.remindBefore ?: 24 * 60) }
    var done by rememberSaveable { mutableStateOf(initial?.done ?: false) }
    var confirmDelete by remember { mutableStateOf(false) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader(
                title = if (initial == null) "Tugas baru" else "Tugas",
                confirmText = if (initial == null) "Tambah" else "Simpan",
                confirmEnabled = title.isNotBlank(),
                onCancel = onDismiss,
                onConfirm = {
                    val base = initial ?: SchoolTask(title = "")
                    onSave(
                        base.copy(
                            title = title.trim(), notes = notes.trim(), subjectId = subjectId,
                            dueAt = if (hasDue) due else 0,
                            remindBefore = if (hasDue) remind else SchoolTask.NO_REMINDER,
                            done = done,
                            doneAt = if (done) (base.doneAt.takeIf { it > 0 } ?: System.currentTimeMillis()) else 0
                        )
                    )
                }
            )
            NtSection {
                CellTextField(title, { title = it.take(120) }, "Judul, mis. PR hal. 45 no. 1-10", big = true)
                SectionDivider()
                CellTextField(notes, { notes = it }, "Catatan", singleLine = false, minHeight = 70)
            }
            NtSection {
                MenuPickerRow(
                    title = "Pelajaran",
                    value = subjects.firstOrNull { it.id == subjectId }?.name ?: "Tidak ada",
                    options = listOf<Pair<Long?, String>>(null to "Tidak ada") + subjects.map { it.id to it.name },
                    onPick = { subjectId = it }
                )
            }
            NtSection(footer = if (hasDue && remind >= 0 && due - remind * 60_000L < System.currentTimeMillis()) "Waktu pengingatnya sudah lewat, jadi tidak akan berbunyi." else null) {
                NtRow("Tenggat", trailing = { NtSwitch(hasDue, { hasDue = it }) })
                if (hasDue) {
                    SectionDivider()
                    DateTimeRows("Waktu", due, { due = it }, icon = null)
                    SectionDivider()
                    MenuPickerRow(
                        title = "Ingatkan",
                        value = RemindOptions.firstOrNull { it.first == remind }?.second ?: "Tidak ada",
                        options = RemindOptions,
                        onPick = { remind = it }
                    )
                }
            }
            if (initial != null) {
                NtSection {
                    NtRow("Selesai", trailing = { NtSwitch(done, { done = it }) })
                }
                NtSection { NtActionRow("Hapus tugas", color = c.red, centered = true) { confirmDelete = true } }
            }
        }
    }
    if (confirmDelete && initial != null) {
        NtAlert(
            title = "Hapus tugas ini?",
            confirmText = "Hapus",
            destructive = true,
            onConfirm = { onDelete(initial) },
            onDismiss = { confirmDelete = false }
        )
    }
}
