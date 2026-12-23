package com.notara.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.notara.app.ui.kit.NtChip

/** Warna mata pelajaran (pakai warna acara kalender). */
@Composable
fun subjectColor(subject: Subject?) = if (subject == null) Nt.colors.gray else eventColor(subject.colorIndex)

/** Bagian Belajar. [id] dipakai pembuka dari luar, jadi tidak berubah walau urutannya di layar diatur ulang. */
enum class StudyTab(val id: Int, val label: String, val add: String?) {
    FOCUS(0, "Fokus", null), SCHEDULE(1, "Jadwal", null), TASKS(2, "Tugas", "Tugas baru"), EXAMS(5, "Ujian", "Ujian baru"), GRADES(6, "Nilai", "Nilai baru"),
    CARDS(3, "Kartu", "Kartu baru"), DOCS(4, "PDF", "Tambah PDF");

    companion object { fun of(id: Int) = entries.firstOrNull { it.id == id } ?: FOCUS }
}

/**
 * Belajar: timer fokus (StudyFocus), jadwal pelajaran mingguan (StudySchedule), tugas per
 * mata pelajaran (StudyTasks), rencana ujian (ExamsSection), nilai (GradesSection), kartu hafalan
 * (CardsUi), dan PDF (DocsSection). Dibuka dari Hari ini.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudyScreen(vm: StudyViewModel, learn: LearnViewModel, bottomPadding: Dp, onOpenDoc: (Long) -> Unit, onBoard: () -> Unit, onClose: () -> Unit) {
    val c = Nt.colors
    val section by vm.section.collectAsStateWithLifecycle()
    val part = StudyTab.of(section)
    /** Naik setiap tombol tambah ditekan; tiap bagian mulai dari nol saat dibuka. */
    var add by remember(part) { mutableIntStateOf(0) }
    if (learn.review != null) { ReviewPage(learn); return }
    BackHandler { onClose() }
    LargeTitleScreen(
        title = "Belajar",
        modifier = Modifier.imePadding(),
        bottomPadding = bottomPadding + 24.dp,
        leading = { BackButton(onClick = onClose) },
        trailing = {
            if (part.add != null) BarIconButton(Icons.Rounded.Add, part.add) { add++ }
        }
    ) {
        item(key = "segment") {
            // Tujuh bagian tidak muat berjajar, jadi digeser; yang terpilih selalu terlihat.
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudyTab.entries.forEach { p ->
                    val seen = remember { BringIntoViewRequester() }
                    if (p == part) LaunchedEffect(Unit) { runCatching { seen.bringIntoView() } }
                    NtChip(p.label, p == part, { vm.section.value = p.id }, Modifier.bringIntoViewRequester(seen))
                }
            }
        }
        item(key = part.name) {
            when (part) {
                StudyTab.FOCUS -> FocusSection(vm)
                StudyTab.SCHEDULE -> ScheduleSection(vm, onBoard)
                StudyTab.TASKS -> TasksSection(vm, add)
                StudyTab.EXAMS -> ExamsSection(vm, learn, add)
                StudyTab.GRADES -> GradesSection(vm, add)
                StudyTab.CARDS -> CardsSection(learn, add)
                StudyTab.DOCS -> DocsSection(learn, add, onOpenDoc)
            }
        }
    }
}
