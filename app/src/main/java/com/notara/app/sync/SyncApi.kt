package com.notara.app.sync

import android.content.Context
import com.notara.app.BuildConfig
import com.notara.app.data.CalendarMath
import com.notara.app.data.Diary
import com.notara.app.data.Event
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.FinanceMath
import com.notara.app.data.FinanceTx
import com.notara.app.data.HabitMath
import com.notara.app.data.JournalStats
import com.notara.app.data.JournalTime
import com.notara.app.data.Note
import com.notara.app.data.NoteFormat
import com.notara.app.data.NotaraRepository
import com.notara.app.data.QuickParser
import com.notara.app.data.Reminder
import com.notara.app.data.RichText
import com.notara.app.data.RepeatType
import com.notara.app.data.TxType
import com.notara.app.ui.CalendarViewModel
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.0: isi API sinkron laptop. Catatan rahasia, foto, rekaman suara, dan
 * pengaturan TIDAK pernah dikirim ke laptop.
 */
class SyncApi(private val context: Context) {

    private val repo = NotaraRepository.get(context)

    fun page(): HttpLite.Response {
        val html = context.assets.open("sync/index.html").use { it.readBytes() }
        return HttpLite.Response(
            200, "text/html; charset=utf-8", html,
            mapOf(
                "Content-Security-Policy" to "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; " +
                    "connect-src 'self'; img-src 'self' data:; base-uri 'none'; form-action 'none'; frame-ancestors 'none'"
            )
        )
    }

    private fun ok(json: Any = JSONObject().put("ok", true)) = HttpLite.Response.json(200, json.toString())
    private fun fail(status: Int, message: String) = HttpLite.Response.json(status, JSONObject().put("error", message).toString())

    private fun body(request: HttpLite.Request): JSONObject =
        runCatching { JSONObject(request.bodyText) }.getOrElse { throw HttpLite.BadRequest("JSON tidak valid") }

    suspend fun handle(request: HttpLite.Request): HttpLite.Response {
        val parts = request.path.removePrefix("/api/").trim('/').split('/')
        val m = request.method
        return try {
            when {
                parts == listOf("hello") -> ok(JSONObject().put("app", "Notara").put("version", BuildConfig.VERSION_NAME))
                parts == listOf("today") && m == "GET" -> today()
                parts == listOf("notes") && m == "GET" -> notes(request.query["q"].orEmpty())
                parts == listOf("notes") && m == "POST" -> saveNote(body(request))
                parts.size == 2 && parts[0] == "notes" && m == "GET" -> note(parts[1].toLongOrNull() ?: 0L)
                parts.size == 2 && parts[0] == "notes" && m == "DELETE" -> deleteNote(parts[1].toLongOrNull() ?: 0L)
                parts == listOf("reminders") && m == "GET" -> reminders()
                parts == listOf("reminders") && m == "POST" -> saveReminder(body(request))
                parts.size == 3 && parts[0] == "reminders" && parts[2] == "done" && m == "POST" -> completeReminder(parts[1].toLongOrNull() ?: 0L)
                parts == listOf("events") && m == "GET" -> events(request.query)
                parts == listOf("events") && m == "POST" -> saveEvent(body(request))
                parts == listOf("finance") && m == "GET" -> finance(request.query["month"])
                parts == listOf("finance") && m == "POST" -> saveTx(body(request))
                parts == listOf("journal") && m == "GET" -> journal(request.query["day"]?.toIntOrNull())
                parts == listOf("journal") && m == "POST" -> saveJournal(body(request))
                parts.size == 3 && parts[0] == "habits" && parts[2] == "toggle" && m == "POST" -> toggleHabit(parts[1].toLongOrNull() ?: 0L, body(request))
                parts == listOf("quick") && m == "POST" -> quick(body(request), save = false)
                parts == listOf("quick", "save") && m == "POST" -> quick(body(request), save = true)
                else -> fail(404, "Tidak ada")
            }
        } catch (e: HttpLite.BadRequest) {
            fail(e.status, e.message ?: "Permintaan salah")
        } catch (e: IllegalArgumentException) {
            fail(400, e.message ?: "Isian tidak valid")
        }
    }

    // ---------------- Hari ini

    private suspend fun today(): HttpLite.Response {
        val now = System.currentTimeMillis()
        val dayStart = CalendarMath.startOfDay(now)
        val dayEnd = CalendarMath.addDays(dayStart, 1)
        val todayKey = CalendarMath.dayKey(now)
        val habits = repo.habits.first().filter { !it.archived }
        val checks = repo.habitChecks.first()
        val owned = habits.mapNotNull { it.reminderId }.toSet() +
            repo.savingsGoals.first().mapNotNull { it.reminderId } + repo.debts.first().mapNotNull { it.reminderId } + repo.diary.letters.first().mapNotNull { it.reminderId }
        val agenda = CalendarViewModel.agenda(repo.events.first(), repo.shownReminders.first().filter { it.id !in owned }, dayStart, dayEnd)
        val tx = repo.finance.first()
        val monthStart = FinanceMath.monthStart(now)
        val summary = FinanceMath.summary(tx, monthStart, FinanceMath.addMonths(monthStart, 1))
        val budgets = repo.budgets.first()
        // v3.1: jurnal yang dikunci di HP tidak dikirim, termasuk suasana hatinya.
        val closed = repo.diary.currentSettings().lockAll
        val mood = if (closed) 0 else JournalStats.days(repo.diary.pagesOn(todayKey).filter { !it.locked }, repo.diary.logsOn(todayKey))[todayKey]?.mood ?: 0
        val root = JSONObject()
            .put("date", dayStart)
            .put("dayKey", todayKey)
            .put("agenda", JSONArray().apply {
                agenda.forEach { a ->
                    put(
                        JSONObject().put("title", a.title).put("start", a.start).put("end", a.end ?: JSONObject.NULL)
                            .put("allDay", a.allDay).put("kind", if (a.reminder != null) "reminder" else "event")
                            .put("id", a.reminder?.id ?: a.event?.id ?: 0L)
                    )
                }
            })
            .put("habits", JSONArray().apply {
                habits.forEach { h ->
                    val days = checks.filter { it.habitId == h.id }.map { it.dayKey }.toSet()
                    put(
                        JSONObject().put("id", h.id).put("name", h.name).put("done", todayKey in days)
                            .put("streak", HabitMath.streak(days, todayKey))
                    )
                }
            })
            .put("mood", mood)
            .put("journalClosed", closed)
            .put("income", summary.income)
            .put("expense", summary.expense)
        if (budgets.isNotEmpty()) {
            val (limit, spent) = FinanceMath.budgetTotals(FinanceMath.budgetStatus(tx, budgets, monthStart))
            root.put("budgetLimit", limit).put("budgetSpent", spent)
        }
        return ok(root)
    }

    // ---------------- Catatan

    private fun noteJson(n: Note, full: Boolean) = JSONObject()
        .put("id", n.id)
        .put("title", n.title)
        .put(if (full) "content" else "snippet", if (full) n.content else n.content.take(160))
        .put("folder", n.folder)
        .put("tags", n.tags)
        .put("pinned", n.pinned)
        .put("updatedAt", n.updatedAt)

    /** v3.0: catatan terkunci tidak pernah dikirim ke laptop, bahkan judulnya. */
    private suspend fun openNotes(): List<Note> {
        val metas = repo.book.metas.first()
        return repo.notes.first().filter { metas[it.id]?.locked != true }
    }

    private suspend fun notes(q: String): HttpLite.Response {
        val all = openNotes()
        val needle = q.trim().lowercase()
        val list = if (needle.isEmpty()) all else all.filter {
            it.title.lowercase().contains(needle) || it.content.lowercase().contains(needle) || it.tags.lowercase().contains(needle)
        }
        return ok(JSONArray().apply { list.take(500).forEach { put(noteJson(it, false)) } })
    }

    private suspend fun note(id: Long): HttpLite.Response {
        val n = openNotes().firstOrNull { it.id == id } ?: return fail(404, "Catatan tidak ada")
        val drawn = repo.inkInfo.first().any { it.noteId == n.id }
        return ok(noteJson(n, true).put("drawn", drawn))
    }

    private suspend fun saveNote(o: JSONObject): HttpLite.Response {
        val id = o.optLong("id")
        val title = o.optString("title").take(500)
        val content = o.optString("content").take(500_000)
        require(title.isNotBlank() || content.isNotBlank()) { "Catatan kosong" }
        val existing = if (id != 0L) openNotes().firstOrNull { it.id == id } ?: return fail(404, "Catatan tidak ada") else null
        val now = System.currentTimeMillis()
        val saved = repo.saveNoteRemapped(
            existing?.copy(title = title.trim(), content = content.trimEnd(), updatedAt = now)
                ?: Note(title = title.trim(), content = content.trimEnd())
        )
        return ok(JSONObject().put("id", saved))
    }

    private suspend fun deleteNote(id: Long): HttpLite.Response {
        val n = openNotes().firstOrNull { it.id == id } ?: return fail(404, "Catatan tidak ada")
        // v2.8: ke Tempat sampah di HP, bisa dibalikin 30 hari.
        repo.trashNote(n.id)
        return ok()
    }

    // ---------------- Pengingat

    private suspend fun reminders(): HttpLite.Response {
        val list = repo.shownReminders.first().sortedWith(compareBy<Reminder>({ !it.enabled }, { it.triggerAt }))
        return ok(JSONArray().apply {
            list.take(500).forEach { r ->
                put(
                    JSONObject().put("id", r.id).put("title", r.title).put("description", r.description)
                        .put("triggerAt", r.triggerAt).put("repeat", r.repeat).put("enabled", r.enabled).put("alarm", r.alarm)
                )
            }
        })
    }

    private suspend fun saveReminder(o: JSONObject): HttpLite.Response {
        val title = o.optString("title").trim().take(300)
        require(title.isNotBlank()) { "Judul kosong" }
        val at = o.optLong("triggerAt")
        require(at > 0L) { "Waktu kosong" }
        val id = repo.saveReminder(
            Reminder(title = title, description = o.optString("description").take(2000), triggerAt = at, repeat = RepeatType.fromName(o.optString("repeat")).name,
                alarm = o.optBoolean("alarm", false))
        )
        return ok(JSONObject().put("id", id))
    }

    private suspend fun completeReminder(id: Long): HttpLite.Response {
        val r = repo.shownReminders.first().firstOrNull { it.id == id } ?: return fail(404, "Pengingat tidak ada")
        repo.completeReminder(r)
        return ok()
    }

    // ---------------- Kalender

    private suspend fun events(query: Map<String, String>): HttpLite.Response {
        val now = System.currentTimeMillis()
        val from = query["from"]?.toLongOrNull() ?: CalendarMath.startOfDay(now)
        val to = (query["to"]?.toLongOrNull() ?: CalendarMath.addDays(from, 31)).coerceAtMost(CalendarMath.addDays(from, 400))
        val items = CalendarViewModel.agenda(repo.events.first(), emptyList(), from, to)
        return ok(JSONArray().apply {
            items.take(1000).forEach { a ->
                put(
                    JSONObject().put("id", a.event?.id ?: 0L).put("title", a.title).put("start", a.start)
                        .put("end", a.end ?: JSONObject.NULL).put("allDay", a.allDay).put("location", a.subtitle)
                )
            }
        })
    }

    private suspend fun saveEvent(o: JSONObject): HttpLite.Response {
        val title = o.optString("title").trim().take(300)
        require(title.isNotBlank()) { "Judul kosong" }
        val start = o.optLong("startAt")
        require(start > 0L) { "Waktu mulai kosong" }
        val allDay = o.optBoolean("allDay")
        val end = o.optLong("endAt").takeIf { it > start }
        val id = repo.saveEvent(
            Event(
                title = title,
                location = o.optString("location").take(300),
                notes = o.optString("notes").take(5000),
                startAt = if (allDay) CalendarMath.startOfDay(start) else start,
                endAt = if (allDay) null else (end ?: (start + 60 * 60_000L)),
                allDay = allDay,
                alertMinutes = if (allDay) Event.NO_ALERT else 15
            )
        )
        return ok(JSONObject().put("id", id))
    }

    // ---------------- Keuangan

    private suspend fun finance(month: String?): HttpLite.Response {
        val now = System.currentTimeMillis()
        val start = month?.let { parseMonth(it) } ?: FinanceMath.monthStart(now)
        val end = FinanceMath.addMonths(start, 1)
        val tx = repo.finance.first()
        val list = tx.filter { it.occurredAt in start until end && !it.pending }.sortedByDescending { it.occurredAt }
        val summary = FinanceMath.summary(tx, start, end)
        return ok(
            JSONObject()
                .put("monthStart", start)
                .put("income", summary.income)
                .put("expense", summary.expense)
                .put("categories", JSONObject()
                    .put("EXPENSE", JSONArray(FinanceCatalog.expenseCategories))
                    .put("INCOME", JSONArray(FinanceCatalog.incomeCategories)))
                .put("items", JSONArray().apply {
                    list.take(1000).forEach { t ->
                        put(
                            JSONObject().put("id", t.id).put("type", t.type).put("amount", t.amount)
                                .put("category", t.category).put("wallet", t.wallet).put("note", t.note)
                                .put("occurredAt", t.occurredAt)
                        )
                    }
                })
        )
    }

    private fun parseMonth(text: String): Long? {
        val m = Regex("^(\\d{4})-(\\d{1,2})$").find(text.trim()) ?: return null
        val y = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        if (mo !in 1..12) return null
        return CalendarMath.startOfMonth(y, mo - 1)
    }

    private suspend fun saveTx(o: JSONObject): HttpLite.Response {
        val type = TxType.fromName(o.optString("type"))
        require(type != TxType.TRANSFER) { "Transfer dicatat di HP" }
        val amount = o.optLong("amount")
        require(amount in 1..99_999_999_999_999L) { "Nominal tidak valid" }
        val id = repo.saveFinance(
            FinanceTx(
                type = type.name,
                amount = amount,
                category = o.optString("category").trim().take(80).ifBlank { FinanceCatalog.defaultCategory(type) },
                wallet = o.optString("wallet").trim().take(80).ifBlank { "Tunai" },
                note = o.optString("note").trim().take(500),
                occurredAt = o.optLong("occurredAt").takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        )
        return ok(JSONObject().put("id", id))
    }

    // ---------------- Jurnal & kebiasaan

    private suspend fun journal(day: Int?): HttpLite.Response {
        val key = day ?: CalendarMath.dayKey(System.currentTimeMillis())
        val root = JSONObject().put("dayKey", key)
        if (repo.diary.currentSettings().lockAll) return ok(root.put("closed", true).put("pages", JSONArray()))
        val all = repo.diary.pagesOn(key)
        val open = all.filter { !it.locked }
        return ok(root.put("closed", false).put("hidden", all.size - open.size).put("pages", JSONArray().apply {
            open.forEach { put(JSONObject().put("id", it.id).put("time", JournalTime.clock(it.at, it.offsetMin)).put("title", it.title).put("text", it.text).put("mood", it.mood)) }
        }))
    }

    /** Tanpa tulisan = suasana hati saja. Curhatan terkunci tidak bisa diubah dari laptop. */
    private suspend fun saveJournal(o: JSONObject): HttpLite.Response {
        val today = CalendarMath.dayKey(System.currentTimeMillis())
        val key = o.optInt("dayKey").takeIf { it > 19000101 } ?: today
        require(key <= today) { "Tanggal di masa depan" }
        if (repo.diary.currentSettings().lockAll) return fail(403, "Jurnal dikunci di HP")
        val mood = o.optInt("mood").coerceIn(0, 5)
        val title = o.optString("title").trim().take(200)
        val text = o.optString("text").take(100_000).trimEnd()
        val id = o.optLong("id")
        if (id == 0L && title.isBlank() && text.isBlank()) return ok(JSONObject().put("id", repo.diary.logMood(key, mood, "")))
        val old = if (id == 0L) null else repo.diary.page(id)?.takeIf { !it.locked && it.deletedAt == 0L } ?: return fail(404, "Curhatan tidak ada")
        // Huruf dan kertasnya tetap; format baris yang berubah saja yang dilepas.
        val format = old?.let { p -> NoteFormat.decode(p.format, RichText.parse(text)).let { (rich, sheet) -> NoteFormat.encode(rich, sheet) } }.orEmpty()
        val saved = repo.diary.save((old ?: Diary.blank(key)).copy(title = title, text = text, format = format, mood = mood), counts = old == null)
        return ok(JSONObject().put("id", saved))
    }

    private suspend fun toggleHabit(id: Long, o: JSONObject): HttpLite.Response {
        repo.habits.first().firstOrNull { it.id == id } ?: return fail(404, "Kebiasaan tidak ada")
        val key = o.optInt("dayKey").takeIf { it > 19000101 } ?: CalendarMath.dayKey(System.currentTimeMillis())
        repo.setHabitDone(id, key, o.optBoolean("done", true))
        return ok()
    }

    // ---------------- Ketik bebas

    private suspend fun quick(o: JSONObject, save: Boolean): HttpLite.Response {
        val text = o.optString("text").trim().take(500)
        require(text.isNotBlank()) { "Teks kosong" }
        val parsed = QuickParser.parse(text)
        val kind = o.optString("kind").let { k -> QuickParser.Kind.entries.firstOrNull { it.name == k } } ?: parsed.kind
        val r = parsed.copy(kind = kind)
        if (!save) {
            return ok(
                JSONObject().put("kind", r.kind.name).put("label", r.kind.label).put("title", r.title)
                    .put("amount", r.amount ?: JSONObject.NULL).put("at", r.at ?: JSONObject.NULL)
                    .put("allDay", r.allDay).put("repeat", r.repeat.name).put("category", r.category)
            )
        }
        val now = System.currentTimeMillis()
        when (r.kind) {
            QuickParser.Kind.EXPENSE, QuickParser.Kind.INCOME -> {
                val amount = requireNotNull(r.amount) { "Nominal tidak terbaca" }
                val type = if (r.kind == QuickParser.Kind.INCOME) TxType.INCOME else TxType.EXPENSE
                repo.saveFinance(FinanceTx(type = type.name, amount = amount, category = r.category, wallet = "Tunai", note = r.title, occurredAt = r.at ?: now))
            }
            QuickParser.Kind.EVENT -> {
                val start = r.at ?: now
                repo.saveEvent(
                    if (r.allDay) Event(title = r.title, startAt = CalendarMath.startOfDay(start), allDay = true, repeat = r.repeat.name)
                    else Event(title = r.title, startAt = start, endAt = start + 60 * 60_000L, repeat = r.repeat.name, alertMinutes = 15)
                )
            }
            QuickParser.Kind.REMINDER -> repo.saveReminder(Reminder(title = r.title, triggerAt = r.at ?: (now + 3_600_000L), repeat = r.repeat.name))
            QuickParser.Kind.NOTE -> repo.saveNote(Note(title = text.take(80), content = if (text.length > 80) text else ""))
        }
        return ok(JSONObject().put("saved", r.kind.label))
    }
}
