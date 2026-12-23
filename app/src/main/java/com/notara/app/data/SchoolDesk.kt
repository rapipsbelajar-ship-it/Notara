package com.notara.app.data

import android.content.Context
import androidx.room.withTransaction
import com.notara.app.CrashReporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** v3.2: nilai per mapel dan rencana ujian. */
class SchoolDesk internal constructor(private val app: Context, private val repo: NotaraRepository) {
    private fun db() = AppDatabase.get(app)
    /** Menyusun ulang materi menyentuh banyak tugas; dua penyusunan tidak boleh berjalan bersamaan. */
    private val planning = Mutex()

    private fun <T> watch(default: T, block: (AppDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(block(db())) }.catch { CrashReporter.logError(app, "Gagal membaca nilai dan ujian", it); emit(default) }.flowOn(Dispatchers.IO)

    val grades: Flow<List<Grade>> = watch(emptyList()) { it.schoolDao().observeGrades() }
    val plans: Flow<Map<Long, GradePlan>> = watch(emptyList()) { it.schoolDao().observePlans() }.map { l -> l.associateBy { it.subjectId } }
    val exams: Flow<List<Exam>> = watch(emptyList()) { it.schoolDao().observeExams() }
    val topics: Flow<List<ExamTopic>> = watch(emptyList()) { it.schoolDao().observeTopics() }

    // ------------------------------------------------------------ nilai

    suspend fun saveGrade(grade: Grade): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        db().schoolDao().addGrade(grade.copy(createdAt = grade.createdAt.takeIf { it > 0 } ?: now, updatedAt = now))
    }

    suspend fun deleteGrade(id: Long) = withContext(Dispatchers.IO) { db().schoolDao().deleteGrade(id) }
    suspend fun savePlan(plan: GradePlan) = withContext(Dispatchers.IO) { db().schoolDao().putPlan(plan.copy(updatedAt = System.currentTimeMillis())) }

    // ------------------------------------------------------------ ujian

    /**
     * Simpan ujian beserta materinya. [topics] = nama materi berurutan; yang sudah ada tetap tugas yang sama (centangnya
     * tidak hilang), yang baru dibuatkan tugas, yang dibuang dihapus. Materi yang belum selesai dibagi rata lagi.
     */
    suspend fun saveExam(exam: Exam, topics: List<String>): Long = planning.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val dao = db().schoolDao()
            val old = if (exam.id == 0L) null else dao.exam(exam.id)
            val subject = exam.subjectId?.let { id -> db().studyDao().getSubjects().firstOrNull { it.id == id } }
            val saved = exam.copy(eventId = old?.eventId, createdAt = old?.createdAt ?: now, updatedAt = now)
            val id = if (old == null) dao.addExam(saved.copy(id = 0)) else { dao.updateExam(saved); saved.id }
            place(saved.copy(id = id), topics, now)
            // Acara di Jadwal dibuat sekali. Bila dihapus pengguna dari Jadwal, tidak dimunculkan lagi.
            val event = old?.eventId?.let { db().eventDao().getById(it) }
            if (old == null || event != null) {
                val eventId = repo.saveEvent(
                    (event ?: Event(title = "", startAt = saved.at, alertMinutes = 24 * 60))
                        .copy(title = eventTitle(saved, subject), startAt = saved.at, endAt = null, allDay = false, colorIndex = subject?.colorIndex ?: 0)
                )
                if (eventId != saved.eventId) dao.exam(id)?.let { dao.updateExam(it.copy(eventId = eventId)) }
            }
            id
        }
    }

    private fun eventTitle(exam: Exam, subject: Subject?) = if (subject == null || exam.title.contains(subject.name, ignoreCase = true)) exam.title else "${exam.title} ${subject.name}"

    private suspend fun place(exam: Exam, names: List<String>, now: Long) {
        val dao = db().schoolDao()
        val study = db().studyDao()
        val linked = dao.topicsOf(exam.id).mapNotNull { t -> study.getTask(t.taskId)?.let { t to it } }
        val mine = linked.filter { !it.first.review }.toMutableList()
        // Nama yang sama = tugas yang sama. Nama yang diperbaiki memakai tugas lamanya, asal belum dicentang.
        val matched = arrayOfNulls<SchoolTask>(names.size)
        names.forEachIndexed { i, n -> mine.firstOrNull { it.second.title.equals(n, true) }?.let { matched[i] = it.second; mine.remove(it) } }
        names.indices.filter { matched[it] == null }.forEach { i -> mine.firstOrNull { !it.second.done }?.let { matched[i] = it.second; mine.remove(it) } }
        mine.forEach { repo.deleteTask(it.second) }

        val open = names.indices.filter { matched[it]?.done != true }
        // Mengulang semua hanya berguna bila materinya lebih dari satu.
        val split = ExamMath.split(open.size, now, exam.at, exam.days, wantReview = names.size >= 2)
        val remind = if (exam.remind) ExamMath.REMIND_BEFORE else SchoolTask.NO_REMINDER
        names.forEachIndexed { i, name ->
            val base = matched[i] ?: SchoolTask(title = name)
            val due = if (base.done) base.dueAt else ExamMath.dueAt(split.days[open.indexOf(i)])
            val id = repo.saveTask(base.copy(title = name, subjectId = exam.subjectId, dueAt = due, remindBefore = if (base.done) base.remindBefore else remind))
            dao.putTopic(ExamTopic(id, exam.id, i))
        }
        val review = linked.firstOrNull { it.first.review }?.second
        if (split.review != null) {
            val base = review ?: SchoolTask(title = ExamMath.REVIEW_TITLE)
            val id = repo.saveTask(base.copy(subjectId = exam.subjectId, dueAt = ExamMath.dueAt(split.review), remindBefore = remind, done = base.done && open.isEmpty(), doneAt = if (open.isEmpty()) base.doneAt else 0))
            dao.putTopic(ExamTopic(id, exam.id, names.size, review = true))
        } else if (review != null && !review.done) repo.deleteTask(review)
    }

    /** Bagi rata lagi materi yang belum selesai ke hari yang tersisa. */
    suspend fun replan(examId: Long) {
        val exam = withContext(Dispatchers.IO) { db().schoolDao().exam(examId) } ?: return
        val names = withContext(Dispatchers.IO) { db().schoolDao().topicsOf(examId).filter { !it.review }.mapNotNull { db().studyDao().getTask(it.taskId)?.title } }
        saveExam(exam, names)
    }

    /** Hapus ujian, materinya, dan acaranya. Nilai yang sudah dicatat tetap ada. */
    suspend fun deleteExam(examId: Long) = planning.withLock {
        withContext(Dispatchers.IO) {
            val dao = db().schoolDao()
            val exam = dao.exam(examId) ?: return@withContext
            dao.topicsOf(examId).mapNotNull { db().studyDao().getTask(it.taskId) }.forEach { repo.deleteTask(it) }
            exam.eventId?.let { db().eventDao().getById(it) }?.let { repo.deleteEvent(it) }
            dao.deleteExam(examId)
        }
    }

    /** Acara ujian digeser dari Jadwal: tanggal ujiannya ikut. Materinya baru dibagi ulang bila diminta. */
    internal suspend fun follow(event: Event) {
        val dao = db().schoolDao()
        val exam = dao.examByEvent(event.id) ?: return
        if (exam.at != event.startAt) dao.updateExam(exam.copy(at = event.startAt, updatedAt = System.currentTimeMillis()))
    }

    // ------------------------------------------------------------ foto papan tulis

    /**
     * Masukkan foto papan ke catatan pelajaran hari ini: catatan yang sama dipakai seharian, tiap foto di bawah
     * yang sebelumnya dengan jamnya. Hasilnya id catatannya.
     */
    suspend fun addBoard(subjectId: Long?, file: java.io.File): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val subject = subjectId?.let { id -> db().studyDao().getSubjects().firstOrNull { it.id == id } }
        val title = boardTitle(subject?.name, now)
        val old = db().noteDao().getAll().firstOrNull { it.title == title && CalendarMath.dayKey(it.createdAt) == CalendarMath.dayKey(now) }
        val noteId = old?.id ?: repo.saveNote(Note(title = title, content = "", createdAt = now, updatedAt = now))
        if (old == null && subject != null) repo.book.changeMeta(noteId) { it.copy(subjectId = subject.id) }
        val photoId = try { repo.addAttachmentFromFile(noteId, file) } catch (e: Throwable) {
            if (old == null) db().noteDao().getById(noteId)?.let { db().noteDao().delete(it) }
            throw e
        }
        val photo = db().attachmentDao().getAll().first { it.id == photoId }
        val note = db().noteDao().getById(noteId) ?: return@withContext noteId
        val content = (if (note.content.isBlank()) "" else note.content.trimEnd() + "\n\n") + "Papan tulis, " + java.text.SimpleDateFormat("HH.mm", java.util.Locale("id", "ID")).format(java.util.Date(now))
        val shape = if (photo.width > 0 && photo.height > 0) (photo.width.toFloat() / photo.height).coerceIn(0.05f, 20f) else 1f
        val ink = repo.inkOf(noteId)
        val drawn = NoteInk.of(noteId, ink + InkObject(ink.nextId, ObjectKind.IMAGE, aspect = shape, native = shape, ref = photoId, para = RichText.parse(content).lines.size - 1))
        // Catatan yang coretannya sudah penuh: fotonya tetap masuk, dan ditata saat catatannya dibuka.
        if (drawn.data.size > NoteInk.MAX_BYTES) return@withContext noteId
        db().withTransaction {
            db().noteDao().update(note.copy(content = content, updatedAt = now))
            db().inkDao().put(drawn)
        }
        noteId
    }

    // ------------------------------------------------------------ pemulihan backup

    /** Yang ada di HP sebelum pemulihan, dipasang lagi bila backupnya dibuat sebelum 3.2. */
    internal class Kept(
        val subjects: List<Subject>, val tasks: Map<Long, SchoolTask>, val grades: List<Grade>, val plans: List<GradePlan>, val exams: List<Exam>, val topics: List<ExamTopic>
    )

    companion object {
        /** "Matematika, 23 Des". */
        fun boardTitle(subject: String?, at: Long): String = (subject ?: "Papan tulis") + ", " + java.text.SimpleDateFormat("d MMM", java.util.Locale("id", "ID")).format(java.util.Date(at))

        internal suspend fun keep(db: AppDatabase): Kept {
            val dao = db.schoolDao()
            val topics = dao.topics()
            val ids = topics.map { it.taskId }.toSet()
            return Kept(db.studyDao().getSubjects(), db.studyDao().getTasks().filter { it.id in ids }.associateBy { it.id }, dao.grades(), dao.plans(), dao.exams(), topics)
        }

        /** Dijalankan di dalam transaksi pemulihan, setelah mata pelajaran, tugas, dan acara dari backup terpasang. */
        internal suspend fun replace(db: AppDatabase, given: Backup32.Data, kept: Kept) {
            val dao = db.schoolDao()
            val study = db.studyDao()
            dao.deleteTopics(); dao.deleteGrades(); dao.deletePlans(); dao.deleteExams()
            val events = db.eventDao().getAll().map { it.id }.toSet()
            if (given.present) {
                val subjects = study.getSubjects().map { it.id }.toSet()
                val tasks = study.getTasks().map { it.id }.toSet()
                val exams = given.exams.map { it.id }.toSet()
                given.exams.forEach { e -> dao.addExam(e.copy(subjectId = e.subjectId?.takeIf { it in subjects }, eventId = e.eventId?.takeIf { it in events })) }
                given.topics.filter { it.taskId in tasks && it.examId in exams }.forEach { dao.putTopic(it) }
                given.grades.filter { it.subjectId in subjects }.forEach { g -> dao.addGrade(g.copy(examId = g.examId?.takeIf { it in exams })) }
                given.plans.filter { it.subjectId in subjects }.forEach { dao.putPlan(it) }
                return
            }
            // Backup lama mengganti mata pelajaran; nilai dan ujian di HP ikut ke pelajaran yang sama namanya.
            val now = study.getSubjects().toMutableList()
            val used = kept.grades.map { it.subjectId } + kept.plans.map { it.subjectId } + kept.exams.mapNotNull { it.subjectId }
            val subjectOf = HashMap<Long, Long>()
            for (s in kept.subjects.filter { it.id in used }) {
                val twin = now.firstOrNull { it.id == s.id && it.name.equals(s.name, true) } ?: now.firstOrNull { it.name.equals(s.name, true) }
                subjectOf[s.id] = twin?.id ?: study.insertSubject(s.copy(id = if (now.any { it.id == s.id }) 0 else s.id)).also { now += s.copy(id = it) }
            }
            kept.exams.forEach { e -> dao.addExam(e.copy(subjectId = subjectOf[e.subjectId], eventId = null)) }
            val tasks = study.getTasks().associateBy { it.id }
            for (t in kept.topics) {
                val mine = kept.tasks[t.taskId] ?: continue
                val same = tasks[t.taskId]?.takeIf { it.title == mine.title }
                val id = same?.id ?: study.insertTask(mine.copy(id = if (t.taskId in tasks) 0 else t.taskId, subjectId = subjectOf[mine.subjectId], reminderId = null))
                dao.putTopic(t.copy(taskId = id))
            }
            kept.grades.forEach { g -> subjectOf[g.subjectId]?.let { dao.addGrade(g.copy(subjectId = it)) } }
            kept.plans.forEach { p -> subjectOf[p.subjectId]?.let { dao.putPlan(p.copy(subjectId = it)) } }
        }
    }
}
