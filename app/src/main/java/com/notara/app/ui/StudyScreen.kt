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
 * mata pelajaran (StudyTasks), kartu hafalan (CardsUi), dan PDF (DocsSection). Dibuka dari Hari ini.
 */
@Composable
fun StudyScreen(vm: StudyViewModel, learn: LearnViewModel, bottomPadding: Dp, onOpenDoc: (Long) -> Unit, onClose: () -> Unit) {
    val c = Nt.colors
    val section by vm.section.collectAsStateWithLifecycle()
    var newTask by remember { mutableIntStateOf(0) }
    var newCard by remember { mutableIntStateOf(0) }
    var newDoc by remember { mutableIntStateOf(0) }
    if (learn.review != null) { ReviewPage(learn); return }
    BackHandler { onClose() }
    LargeTitleScreen(
        title = "Belajar",
        modifier = Modifier.imePadding(),
        bottomPadding = bottomPadding + 24.dp,
        leading = { BackButton(onClick = onClose) },
        trailing = {
            when (section) {
                2 -> BarIconButton(Icons.Rounded.Add, "Tugas baru") { newTask++ }
                3 -> BarIconButton(Icons.Rounded.Add, "Kartu baru") { newCard++ }
                4 -> BarIconButton(Icons.Rounded.Add, "Tambah PDF") { newDoc++ }
            }
        }
    ) {
        item(key = "segment") {
            NtSegmented(
                options = listOf("Fokus", "Jadwal", "Tugas", "Kartu", "PDF"),
                selected = section,
                onSelect = { vm.section.value = it },
                modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 6.dp)
            )
        }
        when (section) {
            0 -> item(key = "focus") { FocusSection(vm) }
            1 -> item(key = "schedule") { ScheduleSection(vm) }
            2 -> item(key = "tasks") { TasksSection(vm, newTask) }
            3 -> item(key = "cards") { CardsSection(learn, newCard) }
            else -> item(key = "docs") { DocsSection(learn, newDoc, onOpenDoc) }
        }
    }
}
