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
import androidx.compose.runtime.mutableFloatStateOf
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
import com.notara.app.data.Exam
import com.notara.app.data.Grade
import com.notara.app.data.GradeKind
import com.notara.app.data.GradeMath
import com.notara.app.data.GradePlan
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
import com.notara.app.ui.kit.NtSlider
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.PageHeader
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.StemProgress
import com.notara.app.ui.kit.rememberHaptics
import com.notara.app.ui.kit.rowClick
import com.notara.app.ui.kit.topDivider
import kotlin.math.roundToInt

/** "Butuh 85 di 2 penilaian lagi untuk mencapai 80." */
fun needText(need: GradeMath.Need, target: Double): String {
    val goal = GradeMath.text(target)
    return when (need) {
        is GradeMath.Need.Score -> if (need.upcoming == 1) "Butuh ${GradeMath.text(need.value)} di penilaian berikutnya untuk mencapai $goal" else "Butuh rata-rata ${GradeMath.text(need.value)} di ${need.upcoming} penilaian lagi untuk mencapai $goal"
        GradeMath.Need.Safe -> "Target $goal sudah aman, berapa pun nilai berikutnya"
        is GradeMath.Need.OutOfReach -> "Target $goal belum terkejar. Dengan nilai sempurna, rata-ratanya ${GradeMath.text(need.best)}"
        is GradeMath.Need.Final -> if (need.reached) "Target $goal tercapai" else "Target $goal belum tercapai"
    }
}

/** Hitungan satu mapel di satu semester. */
class SubjectGrades(val subject: Subject, val grades: List<Grade>, val plan: GradePlan) {
    val weights = GradeMath.decode(plan.weights)
    /** Sisa penilaian yang diisi pengguna, atau perkiraan Notara. */
    val upcoming: Map<GradeKind, Int> = if (plan.upcoming.isEmpty()) GradeMath.guessUpcoming(grades, weights) else GradeMath.decode(plan.upcoming)
    val average: Double? = GradeMath.average(grades, weights)
    val outlook = GradeMath.outlook(grades, weights, upcoming)
    val need = GradeMath.need(outlook, plan.target)
}

@Composable
internal fun GradesSection(vm: StudyViewModel, newGrade: Int) {
    val c = Nt.colors
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val all by vm.grades.collectAsStateWithLifecycle()
    val plans by vm.gradePlans.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Grade?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(newGrade) { if (newGrade > 0) creating = true }
    val grades = all ?: return
    val now = GradeMath.semester(System.currentTimeMillis())
    val terms = remember(grades, now) { (grades.map { GradeMath.semester(it.at) } + now).distinct().sortedDescending() }
    val term = terms.firstOrNull { it.label == picked } ?: now
    val rows = remember(grades, subjects, plans, term) {
        subjects.map { s -> SubjectGrades(s, grades.filter { it.subjectId == s.id && GradeMath.semester(it.at) == term }, plans[s.id] ?: GradePlan(s.id)) }
    }
    val filled = rows.filter { it.grades.isNotEmpty() }

    if (grades.isEmpty()) {
        EmptyState(
            "Belum ada nilai", "Catat nilai tugas dan ujianmu. Notara menghitung rata-ratanya, dan berapa nilai yang kamu butuhkan supaya target tercapai.",
            action = "Catat nilai", onAction = { creating = true }
        )
    } else {
        if (terms.size > 1) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Nt.space.page, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) { terms.forEach { t -> NtChip(t.label, t == term, { picked = t.label }) } }
        val overall = filled.mapNotNull { it.average }.takeIf { it.isNotEmpty() }?.average()
        if (overall != null) Column(Modifier.padding(horizontal = Nt.space.page).padding(top = 14.dp).fillMaxWidth().clip(Nt.shape.large).background(c.accentWash).padding(20.dp)) {
            Text(GradeMath.text(overall), style = Nt.text.amount, fontSize = Nt.size.hero, color = c.label)
            Text("Rata-rata ${filled.size} mapel, semester ${term.label.lowercase()}", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
        } else EmptyState("Semester ini masih kosong", "Nilai yang kamu catat untuk ${term.label.lowercase()} muncul di sini.", action = "Catat nilai", onAction = { creating = true })
        if (filled.isNotEmpty()) PageHeader("Per mapel")
        filled.forEachIndexed { i, r -> GradeLine(r, i > 0) { opened = r.subject.id } }
        val empty = rows.filter { it.grades.isEmpty() }
        if (empty.isNotEmpty() && filled.isNotEmpty()) {
            PageHeader("Belum ada nilai")
            empty.forEachIndexed { i, r ->
                Text(
                    r.subject.name, fontSize = Nt.size.body, color = c.secondaryLabel,
                    modifier = Modifier.fillMaxWidth().rowClick { opened = r.subject.id }.then(if (i > 0) Modifier.topDivider(Nt.space.page) else Modifier).padding(horizontal = Nt.space.page, vertical = 13.dp)
                )
            }
        }
    }
    val current = rows.firstOrNull { it.subject.id == opened }
    if (current != null) SubjectGradesSheet(current, term.label, onDismiss = { opened = null }, onPlan = vm::savePlan, onEdit = { editing = it }, onAdd = { creating = true })
    if (creating || editing != null) GradeEditorSheet(
        vm, editing, subjects, opened ?: editing?.subjectId, exam = null, onDismiss = { creating = false; editing = null }
    )
}

@Composable
private fun GradeLine(r: SubjectGrades, divided: Boolean, onOpen: () -> Unit) {
    val c = Nt.colors
    val average = r.average
    Column(Modifier.fillMaxWidth().rowClick(onClick = onOpen).then(if (divided) Modifier.topDivider(Nt.space.page) else Modifier).padding(horizontal = Nt.space.page, vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(subjectColor(r.subject)))
            Text(r.subject.name, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
            Text(average?.let(GradeMath::text) ?: "Tanpa bobot", style = Nt.text.amount, fontSize = if (average == null) Nt.size.footnote else Nt.size.title, color = c.label)
        }
        if (average != null) StemProgress((average / 100).toFloat(), Modifier.fillMaxWidth().padding(start = 19.dp, top = 6.dp), color = subjectColor(r.subject), description = "Rata-rata ${GradeMath.text(average)} dari 100")
        Text(needText(r.need, r.plan.target), fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(start = 19.dp, top = 6.dp))
    }
}

/** Satu mapel: nilai yang dibutuhkan, coba-coba nilai berikutnya, bobot, dan semua nilainya. */
@Composable
private fun SubjectGradesSheet(r: SubjectGrades, term: String, onDismiss: () -> Unit, onPlan: (GradePlan) -> Unit, onEdit: (Grade) -> Unit, onAdd: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var weighing by rememberSaveable { mutableStateOf(false) }
    // Coba-coba dimulai dari nilai yang dibutuhkan, supaya langsung kelihatan artinya.
    var trial by rememberSaveable(r.subject.id, r.plan.target) { mutableFloatStateOf(((r.need as? GradeMath.Need.Score)?.value ?: r.average ?: 80.0).toFloat() / 100f) }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetTitle(r.subject.name, "Semester ${term.lowercase()}")
            Row(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(r.average?.let(GradeMath::text) ?: "0", style = Nt.text.amount, fontSize = Nt.size.hero, color = if (r.average == null) c.tertiaryLabel else c.label)
                    Text(if (r.average == null) "Belum ada nilai yang dihitung" else "Rata-rata dari ${r.grades.size} nilai", fontSize = Nt.size.footnote, color = c.secondaryLabel)
                }
            }
            Column(Modifier.padding(horizontal = Nt.space.sheet).padding(top = 6.dp).fillMaxWidth().clip(Nt.shape.large).background(c.accentWash).padding(horizontal = 18.dp, vertical = 16.dp)) {
                Text(needText(r.need, r.plan.target), style = Nt.text.own, color = c.label)
                if (r.outlook.slope > 0) {
                    val score = (trial * 100).roundToInt().toDouble()
                    Text(
                        "Kalau dapat ${GradeMath.text(score)}, rata-ratanya jadi ${GradeMath.text(r.outlook.at(score))}", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(top = 10.dp)
                    )
                    NtSlider(trial, "Coba nilai berikutnya, ${GradeMath.text(score)}", onChange = { trial = (it * 100).roundToInt() / 100f })
                }
            }
            NtSection {
                Stepper("Target", GradeMath.text(r.plan.target), onLess = { onPlan(r.plan.copy(target = (r.plan.target - 1).coerceAtLeast(1.0))) }, onMore = { onPlan(r.plan.copy(target = (r.plan.target + 1).coerceAtMost(100.0))) })
                // Tanpa bobot, jenisnya tidak memengaruhi hitungan, jadi cukup satu angka.
                val kinds = if (r.weights.isEmpty()) listOf(GradeKind.TASK) else GradeKind.entries.filter { it in r.weights }
                kinds.forEach { k ->
                    SectionDivider()
                    val n = if (r.weights.isEmpty()) r.upcoming.values.sum() else r.upcoming[k] ?: 0
                    fun set(to: Int) {
                        val next = if (r.weights.isEmpty()) mapOf(k to to) else r.upcoming + (k to to)
                        // Semua nol disimpan sebagai "tidak ada lagi", bukan dikembalikan ke perkiraan.
                        onPlan(r.plan.copy(upcoming = GradeMath.encode(next).ifEmpty { GradePlan.NONE_LEFT }))
                    }
                    Stepper(if (r.weights.isEmpty()) "Sisa penilaian" else "Sisa ${k.label}", "$n", onLess = { set((n - 1).coerceAtLeast(0)) }, onMore = { set((n + 1).coerceAtMost(50)) })
                }
            }
            NtSection(footer = GradeMath.ignored(r.grades, r.weights).takeIf { it.isNotEmpty() }?.let { l -> l.joinToString(" dan ") { it.label } + " belum diberi bobot, jadi nilainya belum dihitung." }) {
                NtRow("Bobot per jenis", value = if (r.weights.isEmpty()) "Sama rata" else r.weights.entries.joinToString(" : ") { "${it.value}" }, chevron = true) { weighing = true }
            }
            PageHeader("Nilai", action = "Tambah", onAction = onAdd)
            if (r.grades.isEmpty()) Text("Nilai yang kamu catat muncul di sini.", fontSize = Nt.size.callout, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = Nt.space.page))
            r.grades.forEachIndexed { i, g ->
                Row(
                    Modifier.fillMaxWidth().rowClick { onEdit(g) }.then(if (i > 0) Modifier.topDivider(Nt.space.page) else Modifier).padding(horizontal = Nt.space.page, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        val kind = GradeKind.of(g.kind).label
                        Text(g.title.ifEmpty { kind }, fontSize = Nt.size.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (g.title.isEmpty()) "" else "$kind, ") + Fmt.mediumDate(g.at), fontSize = Nt.size.footnote, color = c.secondaryLabel, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(GradeMath.text(GradeMath.percent(g)), style = Nt.text.amount, fontSize = Nt.size.heading, color = c.label)
                        if (g.maxScore != 100.0) Text("${GradeMath.text(g.score)} dari ${GradeMath.text(g.maxScore)}", fontSize = Nt.size.caption, color = c.secondaryLabel)
                    }
                }
            }
        }
    }
    if (weighing) WeightsSheet(r, { weighing = false }) { haptics.success(); weighing = false; onPlan(r.plan.copy(weights = it, upcoming = "")) }
}

@Composable
private fun WeightsSheet(r: SubjectGrades, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val c = Nt.colors
    var on by rememberSaveable { mutableStateOf(r.weights.isNotEmpty()) }
    // Pembagian yang umum dipakai sekolah sebagai titik mulai.
    val start = r.weights.ifEmpty { mapOf(GradeKind.TASK to 40, GradeKind.MID to 30, GradeKind.FINAL to 30) }
    val values = GradeKind.entries.associateWith { k -> rememberSaveable(k.key) { mutableStateOf(start[k]?.toString().orEmpty()) } }
    val total = values.values.sumOf { it.value.toIntOrNull() ?: 0 }
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader("Bobot nilai", confirmEnabled = !on || total > 0, onCancel = onDismiss, onConfirm = {
                onSave(if (on) GradeMath.encode(values.mapValues { it.value.value.toIntOrNull() ?: 0 }) else "")
            })
            NtSection(footer = if (on) null else "Semua nilai dihitung sama. Nyalakan kalau gurumu memakai bobot, misalnya tugas 40 dan UAS 60.") {
                NtRow("Pakai bobot", trailing = { NtSwitch(on, { on = it }) })
            }
            if (on) NtSection(footer = if (total == 100) "Jumlahnya pas 100." else "Jumlahnya $total. Tidak harus 100, Notara menyesuaikan perbandingannya.") {
                values.entries.forEachIndexed { i, (k, v) ->
                    if (i > 0) SectionDivider()
                    NumberRow(k.label, v.value, { v.value = it.take(3) }, decimal = false, suffix = "%")
                }
            }
        }
    }
}

/** Catat atau ubah satu nilai. [exam] = nilai untuk ujian itu. */
@Composable
internal fun GradeEditorSheet(vm: StudyViewModel, initial: Grade?, subjects: List<Subject>, subject: Long?, exam: Exam?, onDismiss: () -> Unit) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var subjectId by rememberSaveable { mutableLongStateOf(initial?.subjectId ?: subject ?: exam?.subjectId ?: if (subjects.isEmpty()) NEW_SUBJECT else NO_SUBJECT) }
    var name by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf(initial?.title ?: exam?.title.orEmpty()) }
    var kind by rememberSaveable { mutableStateOf(initial?.kind ?: exam?.let { kindOfExam(it.title).key } ?: GradeKind.TASK.key) }
    var score by rememberSaveable { mutableStateOf(initial?.score?.let(GradeMath::text).orEmpty()) }
    var max by rememberSaveable { mutableStateOf(initial?.maxScore?.let(GradeMath::text) ?: "100") }
    var at by rememberSaveable { mutableLongStateOf(initial?.at ?: exam?.at?.coerceAtMost(System.currentTimeMillis()) ?: System.currentTimeMillis()) }
    var confirm by remember { mutableStateOf(false) }
    val given = GradeMath.parse(score)
    val full = GradeMath.parse(max)
    val valid = GradeMath.valid(given, full)
    NtSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)) {
            SheetHeader(
                if (initial == null) "Nilai baru" else "Nilai", confirmEnabled = valid && subjectReady(subjectId, name, required = true), onCancel = onDismiss,
                onConfirm = {
                    haptics.success()
                    vm.withSubject(subjects, subjectId, name) { id ->
                        if (id != null) vm.saveGrade((initial ?: Grade(subjectId = id, score = 0.0, at = at, examId = exam?.id)).copy(subjectId = id, title = title.trim(), kind = kind, score = given!!, maxScore = full!!, at = at))
                    }
                    onDismiss()
                }
            )
            NtSection(footer = if (score.isNotEmpty() && max.isNotEmpty() && !valid) "Nilainya tidak boleh jauh di atas nilai penuhnya." else if (valid && full != 100.0) "Sama dengan ${GradeMath.text(given!! / full!! * 100)} dari 100." else null) {
                NumberRow("Nilai", score, { score = it })
                SectionDivider()
                NumberRow("Nilai penuh", max, { max = it }, placeholder = "100")
            }
            NtSection {
                SubjectField(subjects, subjectId, name, required = true, { subjectId = it }, { name = it })
                SectionDivider()
                CellTextField(title, { title = it.take(80) }, "Keterangan, mis. Bab 3 (boleh kosong)")
            }
            ChipFlow(Modifier.padding(horizontal = Nt.space.page, vertical = 16.dp)) { GradeKind.entries.forEach { k -> NtChip(k.label, kind == k.key, { kind = k.key }) } }
            NtSection { DateTimeRows("Tanggal", at, { at = it }, showTime = false, icon = null) }
            if (initial != null) NtSection { NtActionRow("Hapus nilai", color = c.red, centered = true) { confirm = true } }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (confirm && initial != null) NtAlert("Hapus nilai ini?", confirmText = "Hapus", destructive = true, onConfirm = { vm.deleteGrade(initial.id); onDismiss() }, onDismiss = { confirm = false })
}

/** Jenis nilai dari nama ujiannya. */
internal fun kindOfExam(title: String): GradeKind {
    val t = title.lowercase()
    return when {
        listOf("uas", "pas", "pat", "akhir").any { it in t.split(' ', ':', ',') } -> GradeKind.FINAL
        listOf("uts", "pts", "tengah").any { it in t.split(' ', ':', ',') } -> GradeKind.MID
        "praktik" in t || "praktek" in t -> GradeKind.PRACTICE
        else -> GradeKind.QUIZ
    }
}
