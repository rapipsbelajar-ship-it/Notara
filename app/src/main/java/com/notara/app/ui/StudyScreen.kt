package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Subject
import com.notara.app.ui.kit.BackButton
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtSegmented

/** Warna mata pelajaran (pakai warna acara kalender). */
@Composable
fun subjectColor(subject: Subject?) = if (subject == null) Nt.colors.gray else eventColor(subject.colorIndex)

/**
 * Belajar: timer fokus (StudyFocus), jadwal pelajaran mingguan (StudySchedule), dan tugas per
 * mata pelajaran (StudyTasks). Dibuka dari Hari ini (menutupi tab).
 */
@Composable
fun StudyScreen(vm: StudyViewModel, bottomPadding: Dp, onClose: () -> Unit) {
    val c = Nt.colors
    val section by vm.section.collectAsStateWithLifecycle()
    var newTask by remember { mutableIntStateOf(0) }
    BackHandler { onClose() }
    LargeTitleScreen(
        title = "Belajar",
        modifier = Modifier.imePadding(),
        bottomPadding = bottomPadding + 24.dp,
        leading = { BackButton(onClick = onClose) },
        trailing = {
            if (section == 2) BarIconButton(Icons.Rounded.Add, "Tugas baru") { newTask++ }
        }
    ) {
        item(key = "segment") {
            NtSegmented(
                options = listOf("Fokus", "Jadwal", "Tugas"),
                selected = section,
                onSelect = { vm.section.value = it },
                modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 6.dp)
            )
        }
        when (section) {
            0 -> item(key = "focus") { FocusSection(vm) }
            1 -> item(key = "schedule") { ScheduleSection(vm) }
            else -> item(key = "tasks") { TasksSection(vm, newTask) }
        }
    }
}
