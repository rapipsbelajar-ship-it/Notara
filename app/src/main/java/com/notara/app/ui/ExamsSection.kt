package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.data.Exam
import com.notara.app.data.ExamMath
import com.notara.app.data.ExamTopic
import com.notara.app.data.Grade
import com.notara.app.data.GradeMath
import com.notara.app.data.SchoolTask
import com.notara.app.data.StudyMath
import com.notara.app.data.Subject
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtActionRow
import com.notara.app.ui.kit.NtAlert
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider

@Composable
internal fun ExamsSection(vm: StudyViewModel, learn: LearnViewModel, newExam: Int) {
    val haptics = rememberHaptics()
    val loaded by vm.exams.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val topics by vm.examTopics.collectAsStateWithLifecycle()
    val grades by vm.grades.collectAsStateWithLifecycle()
    val cards by learn.cards.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    var grading by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(newExam) { if (newExam > 0) creating = true }
    val exams = loaded ?: return
    val now = System.currentTimeMillis()
    val byId = remember(tasks) { tasks.associateBy { it.id } }
    val plan = remember(topics, byId) { topics.groupBy { it.examId }.mapValues { (_, l) -> l.mapNotNull { t -> byId[t.taskId]?.let { t to it } } } }
    fun of(e: Exam) = plan[e.id].orEmpty()
    fun subjectOf(e: Exam) = subjects.firstOrNull { it.id == e.subjectId }
    val (coming, past) = exams.partition { it.at >= now || CalendarMath.dayKey(it.at) == CalendarMath.dayKey(now) }

    if (exams.isEmpty()) EmptyState(
        "Belum ada ujian", "Isi tanggal ujian dan materinya. Notara membaginya per hari, mengingatkan, dan menghitung mundur.", action = "Tambah ujian", onAction = { creating = true }
    )
    if (coming.isNotEmpty()) {
        // Yang dikerjakan hari ini, dari semua ujian, termasuk yang tertinggal.
        val end = CalendarMath.addDays(CalendarMath.startOfDay(now), 1)
        val today = coming.flatMap { e -> of(e).map { it.second } }.filter { t -> t.dueAt < end && (!t.done || Fmt.isSameDay(t.doneAt, now)) }.sortedWith(compareBy({ it.done }, { it.dueAt }))
        if (today.isNotEmpty()) {
            PageHeader("Belajar hari ini")
            today.forEachIndexed { i, t ->
                Box(if (i > 0) Modifier.topDivider(Nt.space.page + 44.dp) else Modifier) {
                    TaskLine(t, subjects.firstOrNull { it.id == t.subjectId }, now, onToggle = { if (!t.done) haptics.success(); vm.setTaskDone(t, !t.done) }, onOpen = null)
                }
            }
        }
        PageHeader("Ujian mendatang")
        coming.forEachIndexed { i, e -> ExamLine(e, subjectOf(e), of(e).map { it.second }, now, i > 0) { opened = e.id } }
    } else if (exams.isNotEmpty()) EmptyState("Tidak ada ujian mendatang", "Ujian berikutnya sudah ada tanggalnya?", action = "Tambah ujian", onAction = { creating = true })
    if (past.isNotEmpty()) {
        PageHeader("Sudah lewat")
        past.sortedByDescending { it.at }.take(20).forEachIndexed { i, e ->
            val grade = grades.orEmpty().firstOrNull { it.examId == e.id }
            Box(if (i > 0) Modifier.topDivider(Nt.space.page) else Modifier) {
                NtRow(
                    e.title, Modifier.padding(horizontal = Nt.space.page - 16.dp), subtitle = listOfNotNull(subjectOf(e)?.name, Fmt.mediumDate(e.at)).joinToString(", "),
                    value = grade?.let { "Nilai " + GradeMath.text(GradeMath.percent(it)) } ?: "Catat nilai", chevron = grade == null
                ) { if (grade == null) grading = e.id else opened = e.id }
            }
        }
    }

    exams.firstOrNull { it.id == opened }?.let { e ->
        val deck = cards.orEmpty().filter { it.subjectId != null && it.subjectId == e.subjectId }
        ExamSheet(
            e, subjectOf(e), of(e), deck.size, grades.orEmpty().firstOrNull { it.examId == e.id }, now, onDismiss = { opened = null },
            onToggle = { t -> if (!t.done) haptics.success(); vm.setTaskDone(t, !t.done) },
            onFocus = { opened = null; vm.focusSubject.value = e.subjectId; vm.section.value = StudyTab.FOCUS.id }, onCards = { opened = null; learn.startReview(deck) },
            onReplan = { vm.replanExam(e.id) }, onGrade = { opened = null; grading = e.id }, onEdit = { opened = null; editing = e.id }
        )
    }
    val edited = exams.firstOrNull { it.id == editing }
    if (creating || edited != null) ExamEditorSheet(vm, edited, edited?.let { e -> of(e).filter { !it.first.review }.map { it.second } }.orEmpty(), subjects, onDismiss = { creating = false; editing = null })
    exams.firstOrNull { it.id == grading }?.let { e -> GradeEditorSheet(vm, grades.orEmpty().firstOrNull { it.examId == e.id }, subjects, e.subjectId, e, onDismiss = { grading = null }) }
}

/** Satu ujian: nama, hitung mundur, dan berapa materi yang sudah selesai. Juga dipakai di Hari ini. */
@Composable
internal fun ExamLine(exam: Exam, subject: Subject?, topics: List<SchoolTask>, now: Long, divided: Boolean, onOpen: () -> Unit) {
    val c = Nt.colors
    val left = ExamMath.daysLeft(exam.at, now)
    val done = topics.count { it.done }
    val behind = ExamMath.behind(topics, now).size
    Column(Modifier.fillMaxWidth().rowClick(onClick = onOpen).then(if (divided) Modifier.topDivider(Nt.space.page) else Modifier).padding(horizontal = Nt.space.page, vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(subjectColor(subject)))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(exam.title, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(subject?.name, Fmt.mediumDate(exam.at) + ", " + Fmt.time(exam.at)).joinToString(" · "), fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(Fmt.capitalized(ExamMath.countdown(exam.at, now)), fontSize = Nt.size.callout, color = if (left <= 3) c.red else c.accent, maxLines = 1)
        }
        if (topics.isNotEmpty()) {
            StemProgress(done.toFloat() / topics.size, Modifier.fillMaxWidth().padding(start = 19.dp, top = 8.dp), color = subjectColor(subject), description = "$done dari ${topics.size} materi selesai")
            Text(
                "$done dari ${topics.size} materi selesai" + if (behind > 0) ", $behind tertinggal" else "", fontSize = Nt.size.caption, color = if (behind > 0) c.red else c.secondaryLabel,
                modifier = Modifier.padding(start = 19.dp, top = 4.dp)
            )
        }
    }
}

@Composable
private fun ExamSheet(
    exam: Exam, subject: Subject?, topics: List<Pair<ExamTopic, SchoolTask>>, cards: Int, grade: Grade?, now: Long, onDismiss: () -> Unit, onToggle: (SchoolTask) -> Unit,
    onFocus: () -> Unit, onCards: () -> Unit, onReplan: () -> Unit, onGrade: () -> Unit, onEdit: () -> Unit
) {
    val c = Nt.colors
    val tasks = topics.map { it.second }
    val behind = ExamMath.behind(tasks, now).size
    val over = exam.at < now
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetTitle(exam.title, listOfNotNull(subject?.name, Fmt.fullDate(exam.at) + " pukul " + Fmt.time(exam.at)).joinToString(", "))
            Column(Modifier.padding(horizontal = Nt.space.sheet).padding(top = 8.dp).fillMaxWidth().clip(Nt.shape.large).background(c.accentWash).padding(horizontal = 18.dp, vertical = 16.dp)) {
                val left = ExamMath.daysLeft(exam.at, now)
                Text(if (left > 1) "$left hari lagi" else Fmt.capitalized(ExamMath.countdown(exam.at, now)), style = Nt.text.page, fontSize = Nt.size.display, color = c.label)
                if (tasks.isNotEmpty()) {
                    StemProgress(tasks.count { it.done }.toFloat() / tasks.size, Modifier.fillMaxWidth().padding(top = 10.dp), description = "${tasks.count { it.done }} dari ${tasks.size} materi selesai")
                    Text("${tasks.count { it.done }} dari ${tasks.size} materi selesai", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (behind > 0 && !over) NtSection(footer = "Yang sudah dicentang tidak berubah.") {
                NtActionRow("Bagi ulang $behind materi yang tertinggal", centered = true, onClick = onReplan)
            }
            NtSection {
                if (over) NtRow("Nilai ujian", value = grade?.let { GradeMath.text(GradeMath.percent(it)) } ?: "Catat", chevron = true, onClick = onGrade)
                else {
                    NtRow("Mulai fokus", subtitle = subject?.let { "Timer belajar untuk ${it.name}" }, chevron = true, onClick = onFocus)
                    if (cards > 0) { SectionDivider(); NtRow("Ulangi kartu hafalan", value = "$cards kartu", chevron = true, onClick = onCards) }
                }
                SectionDivider()
                NtRow("Ubah ujian", chevron = true, onClick = onEdit)
            }
            if (tasks.isEmpty()) Text(
                "Belum ada materi. Tambahkan lewat Ubah ujian supaya Notara bisa membaginya per hari.", fontSize = Nt.size.callout, color = c.secondaryLabel,
                modifier = Modifier.padding(horizontal = Nt.space.page, vertical = 18.dp)
            )
            topics.sortedWith(compareBy({ CalendarMath.dayKey(it.second.dueAt) }, { it.first.position })).groupBy { CalendarMath.startOfDay(it.second.dueAt) }.forEach { (day, list) ->
                PageHeader(Fmt.capitalized(Fmt.relativeDay(day)), detail = if (list.any { it.first.review }) null else "${list.size} materi")
                list.forEachIndexed { i, (_, t) ->
                    Box(if (i > 0) Modifier.topDivider(Nt.space.page + 44.dp) else Modifier) { TopicLine(t, subject, now) { onToggle(t) } }
                }
            }
        }
    }
}

@Composable
private fun TopicLine(t: SchoolTask, subject: Subject?, now: Long, onToggle: () -> Unit) {
    val c = Nt.colors
    val late = !t.done && t.dueAt < now
    Row(Modifier.fillMaxWidth().padding(start = Nt.space.page - 12.dp, end = Nt.space.page, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        com.notara.app.ui.kit.CheckCircle(t.done, onToggle = onToggle, color = subjectColor(subject), label = t.title)
        Text(
            t.title, fontSize = Nt.size.body, color = if (t.done) c.secondaryLabel else if (late) c.red else c.label, modifier = Modifier.weight(1f).padding(start = 4.dp),
            textDecoration = if (t.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExamEditorSheet(vm: StudyViewModel, initial: Exam?, topics: List<SchoolTask>, subjects: List<Subject>, onDismiss: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val now = remember { System.currentTimeMillis() }
    var title by rememberSaveable { mutableStateOf(initial?.title.orEmpty()) }
    var subjectId by rememberSaveable { mutableLongStateOf(initial?.subjectId ?: NO_SUBJECT) }
    var name by rememberSaveable { mutableStateOf("") }
    // Seminggu lagi jam 07.30, jam masuk sekolah.
    var at by rememberSaveable { mutableLongStateOf(initial?.at ?: (CalendarMath.addDays(CalendarMath.startOfDay(now), 7) + (7 * 60 + 30) * 60_000L)) }
    var text by rememberSaveable { mutableStateOf(topics.joinToString("\n") { it.title }) }
    var days by rememberSaveable { mutableIntStateOf(initial?.days ?: Exam.ALL_DAYS) }
    var remind by rememberSaveable { mutableStateOf(initial?.remind ?: true) }
    var confirm by remember { mutableStateOf(false) }
    val list = remember(text) { ExamMath.topics(text) }
    val doneTitles = remember(topics) { topics.filter { it.done }.map { it.title.lowercase() }.toSet() }
    val open = list.filter { it.lowercase() !in doneTitles }
    val split = remember(open, at, days, list.size) { ExamMath.split(open.size, now, at, days, wantReview = list.size >= 2) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader(
                if (initial == null) "Ujian baru" else "Ubah ujian", confirmEnabled = title.isNotBlank() && subjectReady(subjectId, name, required = false), onCancel = onDismiss,
                onConfirm = {
                    haptics.success()
                    vm.withSubject(subjects, subjectId, name) { id ->
                        vm.saveExam((initial ?: Exam(title = "", at = at)).copy(title = title.trim(), subjectId = id, at = at, days = days, remind = remind), list)
                    }
                    onDismiss()
                }
            )
            NtSection {
                CellTextField(title, { title = it.take(80) }, "Nama ujian, mis. UTS", big = true)
                SectionDivider()
                SubjectField(subjects, subjectId, name, required = false, { subjectId = it }, { name = it })
            }
            NtSection { DateTimeRows("Waktu", at, { at = it }, icon = null) }
            NtSection(footer = "Satu materi per baris. Bisa ditempel langsung dari kisi-kisi gurumu.") {
                CellTextField(text, { text = it }, "Materi, mis.\nTrigonometri\nVektor\nLimit fungsi", singleLine = false, minHeight = 110)
            }
            if (list.isNotEmpty()) {
                Text("Hari belajar", fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(start = Nt.space.page, top = 18.dp, bottom = 8.dp))
                ChipFlow(Modifier.padding(horizontal = Nt.space.page)) {
                    StudyMath.DayShort.forEachIndexed { i, d ->
                        val on = days and (1 shl i) != 0
                        // Minimal satu hari tetap terpilih.
                        NtChip(d, on, { val next = days xor (1 shl i); if (next != 0) days = next })
                    }
                }
                NtSection(footer = splitText(open.size, split, at, now)) {
                    NtRow("Ingatkan tiap hari belajar", subtitle = "Jam 19.00", trailing = { NtSwitch(remind, { remind = it }) })
                }
            }
            if (initial != null) NtSection { NtActionRow("Hapus ujian", color = c.red, centered = true) { confirm = true } }
        }
    }
    if (confirm && initial != null) NtAlert(
        "Hapus ${initial.title}?", "Materi dan acaranya di Jadwal ikut terhapus. Nilai yang sudah dicatat tetap ada.", confirmText = "Hapus", destructive = true,
        onConfirm = { vm.deleteExam(initial.id); onDismiss() }, onDismiss = { confirm = false }
    )
}

/** "2 materi per hari selama 5 hari, lalu hari terakhir mengulang semuanya." */
internal fun splitText(count: Int, split: ExamMath.Split, at: Long, now: Long): String {
    if (at < now) return "Tanggalnya sudah lewat, jadi materinya tidak dibagi."
    if (count == 0) return "Semua materi sudah selesai."
    val load = split.days.groupingBy { it }.eachCount().values
    val each = if (load.min() == load.max()) "${load.max()}" else "${load.min()} sampai ${load.max()}"
    return "$each materi per hari selama ${load.size} hari" + (split.review?.let { ", lalu ${Fmt.weekdayLong(it)} mengulang semuanya." } ?: ".")
}
