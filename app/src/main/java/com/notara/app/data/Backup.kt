package com.notara.app.data

import com.notara.app.backup.MediaKind
import org.json.JSONArray
import org.json.JSONObject

/**
 * Export/import backup JSON.
 * Format sederhana dan terbaca manusia; file dipilih pengguna sendiri
 * lewat Storage Access Framework (tidak ada akses internet/cloud).
 *
 * Versi format:
 * - 1 (Notara 1.0–1.3): notes + reminders.
 * - 2 (Notara 1.4): + events (acara kalender). Backup versi 1 tetap bisa
 *   diimport; backup versi 2 di aplikasi lama cukup mengabaikan "events".
 * - 3 (Notara 1.5): + finance (catatan keuangan). Backup lama tanpa
 *   "finance" tidak menghapus catatan keuangan yang sudah ada saat diimport.
 * - 4 (Notara 1.6): + budgets (anggaran), recurring (transaksi rutin), dan
 *   attachments (foto catatan, isi foto base64). Bagian yang tidak ada di file
 *   lama tidak menghapus data sejenis yang sudah ada.
 * - 5 (Notara 1.9): + savingsGoals & savingsDeposits (target tabungan), debts &
 *   debtPayments (utang piutang). Backup lama tanpa bagian ini tidak menghapusnya.
 * - 6 (Notara 2.0): + journal, habits, habitChecks, secretNotes (tetap terenkripsi
 *   PIN rahasia) + secretVault, dan voiceNotes (rekaman suara, base64). Lihat [Backup20].
 * - 7 (Notara 2.1): + subjects, classSlots, schoolTasks, focusSessions, cleanEvents, selfTexts
 *   (lihat [Backup21]) dan soundUri di pengingat.
 * - 8 (Notara 2.4): + alarm di pengingat (hanya ditulis bila true; file lama = pengingat biasa).
 * - 9 (Notara 2.8): + trash (Tempat sampah), inks (coretan), stickers (lihat [Backup28]).
 * - 10 (Notara 2.9): isi sama, tapi di file .ntbak media jadi file tersendiri (kunci "file"
 *   menggantikan "data", lihat BackupArchive). Export JSON tetap format 9 supaya terbaca Notara 2.8.
 * - 11 (Notara 3.0): lihat [Backup30].
 * - 12 (Notara 3.1): jurnal banyak halaman (journalPages, moodLogs, futureLetters, journalPhotos, journalVoices, lihat
 *   [Backup31]) menggantikan "journal". Jurnal di backup lama tetap dibaca dan diubah ke bentuk baru.
 * - 13 (Notara 3.2): + grades, gradePlans, exams, examTopics (lihat [Backup32]).
 */
object Backup {

    /** Format export JSON (media base64 di dalam teks). */
    const val FORMAT_VERSION = 9
    /** Format terbaru yang dikenal; angka lebih besar berarti file dari Notara yang lebih baru. */
    const val NEWEST_VERSION = 13

    internal fun noteJson(n: Note): JSONObject = JSONObject()
        .put("id", n.id)
        .put("title", n.title)
        .put("content", n.content)
        .put("category", n.category)
        .put("folder", n.folder)
        .put("tags", n.tags)
        .put("pinned", n.pinned)
        .put("createdAt", n.createdAt)
        .put("updatedAt", n.updatedAt)

    internal fun noteFrom(o: JSONObject, now: Long): Note = Note(
        id = o.optLong("id"),
        title = o.optString("title"),
        content = o.optString("content"),
        category = o.optString("category"),
        folder = o.optString("folder"),
        tags = o.optString("tags"),
        pinned = o.optBoolean("pinned"),
        createdAt = o.optLong("createdAt", now),
        updatedAt = o.optLong("updatedAt", now)
    )

    /** Semua baris yang masuk backup. Isi catatan boleh dibaca malas supaya tidak menumpuk di memori. */
    class Content(
        val notes: Iterable<Note> = emptyList(),
        val reminders: List<Reminder> = emptyList(),
        val events: List<Event> = emptyList(),
        val finance: List<FinanceTx> = emptyList(),
        val budgets: List<Budget> = emptyList(),
        val recurring: List<RecurringTx> = emptyList(),
        val goals: List<SavingsGoal> = emptyList(),
        val deposits: List<SavingsDeposit> = emptyList(),
        val debts: List<Debt> = emptyList(),
        val payments: List<DebtPayment> = emptyList(),
        val extras: Backup20.Extras = Backup20.Extras(),
        /** Null = Tempat sampah sengaja tidak disertakan (bagiannya tidak ditulis). */
        val trash: Iterable<Note>? = emptyList(),
        val inks: Iterable<Backup28.Ink> = emptyList(),
        /** Null = bagian itu tidak ditulis, dan saat dipulihkan data sejenis di HP dipertahankan. */
        val photos: List<NoteAttachment>? = null,
        val voices: List<VoiceNote>? = null,
        val stickers: List<Sticker>? = null,
        val v30: Backup30.Content = Backup30.Content(),
        /** Null = pengguna memilih tidak menyertakan jurnal. */
        val journal: Backup31.Content? = Backup31.Content(),
        val v32: Backup32.Content = Backup32.Content()
    )

    /** Penulis JSON bagian demi bagian: satu baris data jadi teks lalu langsung ditulis. */
    class Sections(private val out: java.io.Writer, version: Int) {
        private var first = true

        init {
            out.write("{")
            value("app", "Notara")
            value("version", version)
            value("exportedAt", System.currentTimeMillis())
        }

        private fun key(name: String) {
            out.write(if (first) "\n" else ",\n")
            first = false
            out.write(JSONObject.quote(name))
            out.write(":")
        }

        fun value(name: String, v: Any) {
            key(name)
            out.write(if (v is String) JSONObject.quote(v) else v.toString())
        }

        fun <T> array(name: String, items: Iterable<T>, map: (T) -> JSONObject) =
            rows(name, items, map) {}

        /** Baris yang [map]-nya null dilewati. [more] boleh menambah isi sebelum kurung penutup baris. */
        fun <T> rows(name: String, items: Iterable<T>, map: (T) -> JSONObject?, more: () -> Unit) {
            key(name)
            out.write("[")
            var any = false
            items.forEach { item ->
                val text = map(item)?.toString() ?: return@forEach
                out.write(if (any) ",\n" else "\n")
                any = true
                out.write(text, 0, text.length - 1)
                more()
                out.write("}")
            }
            out.write("]")
        }

        fun end() {
            out.write("\n}")
            out.flush()
        }
    }

    /** Semua bagian teks (tanpa media). */
    fun writeRows(s: Sections, c: Content) {
        s.array("notes", c.notes, ::noteJson)
        s.array("reminders", c.reminders) { r ->
            JSONObject()
            .put("id", r.id)
            .put("title", r.title)
            .put("description", r.description)
            .put("triggerAt", r.triggerAt)
            .put("repeat", r.repeat)
            .put("noteId", r.noteId ?: JSONObject.NULL)
            .put("enabled", r.enabled)
            .put("createdAt", r.createdAt)
            .apply { r.soundUri?.let { put("soundUri", it) } }
            .apply { if (r.alarm) put("alarm", true) }
            // v2.6: titik awal pengulangan (tanggal 29-31).
            .apply { if (r.anchorAt > 0L) put("anchorAt", r.anchorAt) }
        }
        s.array("events", c.events) { e ->
            JSONObject()
            .put("id", e.id)
            .put("title", e.title)
            .put("notes", e.notes)
            .put("location", e.location)
            .put("startAt", e.startAt)
            .put("endAt", e.endAt ?: JSONObject.NULL)
            .put("allDay", e.allDay)
            .put("repeat", e.repeat)
            .put("alertMinutes", e.alertMinutes)
            .put("colorIndex", e.colorIndex)
            .put("reminderId", e.reminderId ?: JSONObject.NULL)
            .put("createdAt", e.createdAt)
            .put("updatedAt", e.updatedAt)
        }
        s.array("finance", c.finance) { t ->
            JSONObject()
            .put("id", t.id)
            .put("type", t.type)
            .put("amount", t.amount)
            .put("category", t.category)
            .put("wallet", t.wallet)
            .put("toWallet", t.toWallet)
            .put("note", t.note)
            .put("occurredAt", t.occurredAt)
            .put("source", t.source)
            .put("pending", t.pending)
            .put("rawText", t.rawText)
            .put("dedupKey", t.dedupKey)
            .put("createdAt", t.createdAt)
            .put("updatedAt", t.updatedAt)
        }
        s.array("budgets", c.budgets) { b ->
            JSONObject()
            .put("id", b.id)
            .put("category", b.category)
            .put("monthlyLimit", b.monthlyLimit)
            .put("createdAt", b.createdAt)
            .put("updatedAt", b.updatedAt)
        }
        s.array("recurring", c.recurring) { r ->
            JSONObject()
            .put("id", r.id)
            .put("name", r.name)
            .put("type", r.type)
            .put("amount", r.amount)
            .put("category", r.category)
            .put("wallet", r.wallet)
            .put("toWallet", r.toWallet)
            .put("repeat", r.repeat)
            .put("anchorAt", r.anchorAt)
            .put("nextDueAt", r.nextDueAt)
            .put("remindDaysBefore", r.remindDaysBefore)
            .put("remindedForDue", r.remindedForDue)
            .put("dueNotifiedFor", r.dueNotifiedFor)
            .put("autoLog", r.autoLog)
            .put("enabled", r.enabled)
            .put("lastLoggedAt", r.lastLoggedAt)
            .put("createdAt", r.createdAt)
            .put("updatedAt", r.updatedAt)
        }
        // v1.9: target tabungan & utang piutang.
        s.array("savingsGoals", c.goals) { g ->
            JSONObject()
            .put("id", g.id)
            .put("name", g.name)
            .put("targetAmount", g.targetAmount)
            .put("deadline", g.deadline)
            .put("iconIndex", g.iconIndex)
            .put("remindRepeat", g.remindRepeat)
            .put("remindAt", g.remindAt)
            .put("remindAmount", g.remindAmount)
            .put("archived", g.archived)
            .put("createdAt", g.createdAt)
            .put("updatedAt", g.updatedAt)
        }
        s.array("savingsDeposits", c.deposits) { d ->
            JSONObject()
            .put("id", d.id)
            .put("goalId", d.goalId)
            .put("amount", d.amount)
            .put("note", d.note)
            .put("occurredAt", d.occurredAt)
            .put("createdAt", d.createdAt)
        }
        s.array("debts", c.debts) { d ->
            JSONObject()
            .put("id", d.id)
            .put("direction", d.direction)
            .put("person", d.person)
            .put("amount", d.amount)
            .put("note", d.note)
            .put("startedAt", d.startedAt)
            .put("dueAt", d.dueAt)
            .put("remindDaysBefore", d.remindDaysBefore)
            .put("settledAt", d.settledAt)
            .put("createdAt", d.createdAt)
            .put("updatedAt", d.updatedAt)
        }
        s.array("debtPayments", c.payments) { p ->
            JSONObject()
            .put("id", p.id)
            .put("debtId", p.debtId)
            .put("amount", p.amount)
            .put("note", p.note)
            .put("paidAt", p.paidAt)
            .put("createdAt", p.createdAt)
        }
        Backup20.write(s, c.extras)
        Backup28.write(s, c.trash, c.inks)
        Backup30.write(s, c.v30)
        Backup31.write(s, c.journal)
        Backup32.write(s, c.v32)
    }

    /**
     * Export JSON lengkap ke [out]: media ditulis satu per satu sebagai base64. [open] membuka isi
     * asli satu media (sudah dipastikan utuh), atau null bila tidak terbaca: baris itu dilewati.
     */
    fun writeJson(out: java.io.Writer, c: Content, open: (kind: MediaKind, id: String) -> java.io.InputStream?) {
        val s = Sections(out, FORMAT_VERSION)
        writeRows(s, c)
        writeMedia(s, c) { kind, id, meta ->
            val input = open(kind, id) ?: return@writeMedia null
            meta to {
                out.write(",\"data\":\"")
                input.use { base64(it, out) }
                out.write("\"")
            }
        }
        s.end()
    }

    /** [each] mengembalikan data baris + penulis isinya, atau null untuk melewati media itu. */
    fun writeMedia(s: Sections, c: Content, each: (MediaKind, String, JSONObject) -> Pair<JSONObject, () -> Unit>?) {
        fun <T> section(kind: MediaKind, items: List<T>?, id: (T) -> String, meta: (T) -> JSONObject) {
            if (items == null) return
            var body: () -> Unit = {}
            s.rows(kind.section, items, { each(kind, id(it), meta(it))?.also { r -> body = r.second }?.first }) { body() }
        }
        section(MediaKind.PHOTO, c.photos, { it.id.toString() }, ::attachmentMeta)
        section(MediaKind.VOICE, c.voices, { it.id.toString() }, Backup20::voiceMeta)
        section(MediaKind.STICKER, c.stickers, { it.key }, Backup28::stickerMeta)
        section(MediaKind.PDF, c.v30.docs, { it.id.toString() }, Backup30::docMeta)
        section(MediaKind.FONT, c.v30.fonts, { it.key }, Backup30::fontMeta)
        section(MediaKind.JOURNAL_PHOTO, c.journal?.photos, { it.id.toString() }, Backup31::mediaMeta)
        section(MediaKind.JOURNAL_VOICE, c.journal?.voices, { it.id.toString() }, Backup31::mediaMeta)
    }

    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    /** Base64 bertahap (java.util.Base64 baru ada di Android 8). */
    private fun base64(input: java.io.InputStream, out: java.io.Writer) {
        val raw = ByteArray(3 * 8 * 1024)
        val text = CharArray(4 * 8 * 1024)
        while (true) {
            val n = StreamGcm.readFully(input, raw, raw.size)
            if (n == 0) return
            var t = 0
            for (i in 0 until n step 3) {
                val b0 = raw[i].toInt() and 0xFF
                val b1 = if (i + 1 < n) raw[i + 1].toInt() and 0xFF else 0
                val b2 = if (i + 2 < n) raw[i + 2].toInt() and 0xFF else 0
                text[t++] = B64[b0 shr 2]
                text[t++] = B64[(b0 and 3 shl 4) or (b1 shr 4)]
                text[t++] = if (i + 1 < n) B64[(b1 and 15 shl 2) or (b2 shr 6)] else '='
                text[t++] = if (i + 2 < n) B64[b2 and 63] else '='
            }
            out.write(text, 0, t)
            if (n < raw.size) return
        }
    }

    private fun attachmentMeta(a: NoteAttachment): JSONObject = JSONObject()
        .put("id", a.id)
        .put("noteId", a.noteId)
        .put("mimeType", a.mimeType)
        .put("width", a.width)
        .put("height", a.height)
        .put("createdAt", a.createdAt)

    /** Foto catatan di dalam backup: data baris + nama isi fotonya di tempat singgah pemulihan. */
    data class BackupAttachment(val meta: NoteAttachment, val data: String)

    /** Hasil parse backup. */
    data class Parsed(
        val notes: List<Note>,
        val reminders: List<Reminder>,
        val events: List<Event> = emptyList(),
        val finance: List<FinanceTx> = emptyList(),
        /** False bila backup dari versi lama (tanpa bagian "finance"). */
        val hasFinance: Boolean = false,
        val budgets: List<Budget> = emptyList(),
        val recurring: List<RecurringTx> = emptyList(),
        val attachments: List<BackupAttachment> = emptyList(),
        val hasBudgets: Boolean = false,
        val hasRecurring: Boolean = false,
        val hasAttachments: Boolean = false,
        // v1.9
        val goals: List<SavingsGoal> = emptyList(),
        val deposits: List<SavingsDeposit> = emptyList(),
        val debts: List<Debt> = emptyList(),
        val payments: List<DebtPayment> = emptyList(),
        val hasGoals: Boolean = false,
        val hasDebts: Boolean = false,
        // v2.0
        val extras: Backup20.Extras = Backup20.Extras(),
        /** Null = backup tanpa bagian rekaman suara (rekaman yang ada dipertahankan). */
        val voices: List<Backup20.BackupVoice>? = null,
        // v2.8
        val v28: Backup28.Data = Backup28.Data(),
        val v30: Backup30.Data = Backup30.Data(),
        val v31: Backup31.Data = Backup31.Data(),
        val v32: Backup32.Data = Backup32.Data()
    )

    /** Untuk teks kecil yang sudah ada di memori. File backup dibaca lewat BackupReader. */
    fun fromJson(text: String): Parsed = parse(JSONObject(text))

    /**
     * Ubah isi backup jadi baris data. ID dipertahankan agar kaitan pengingat -> catatan dan
     * acara -> pengingat tetap nyambung.
     */
    fun parse(root: JSONObject): Parsed {
        val now = System.currentTimeMillis()
        val notes = mutableListOf<Note>()
        val notesArray = root.optJSONArray("notes") ?: JSONArray()
        for (i in 0 until notesArray.length()) {
            val o = notesArray.getJSONObject(i)
            notes += noteFrom(o, now)
        }
        val trash = Backup28.parseTrash(root, notes.map { it.id }.toSet(), now)
        // Foto, rekaman, coretan, dan pengingat milik catatan di sampah juga tetap tersambung.
        val noteIds = (notes + trash).map { it.id }.toSet()
        val reminders = mutableListOf<Reminder>()
        val remindersArray = root.optJSONArray("reminders") ?: JSONArray()
        for (i in 0 until remindersArray.length()) {
            val o = remindersArray.getJSONObject(i)
            val noteId = if (o.isNull("noteId")) null else o.optLong("noteId")
            reminders += Reminder(
                id = o.optLong("id"),
                title = o.optString("title"),
                description = o.optString("description"),
                triggerAt = o.optLong("triggerAt"),
                repeat = o.optString("repeat", RepeatType.NONE.name),
                // Buang kaitan bila catatannya tidak ada di backup.
                noteId = noteId?.takeIf { it in noteIds },
                enabled = o.optBoolean("enabled", true),
                createdAt = o.optLong("createdAt", now),
                soundUri = if (o.isNull("soundUri")) null else o.optString("soundUri").ifEmpty { null },
                alarm = o.optBoolean("alarm", false),
                anchorAt = o.optLong("anchorAt", 0L).coerceAtLeast(0L)
            )
        }
        val reminderIds = reminders.map { it.id }.toSet()
        val events = mutableListOf<Event>()
        val eventsArray = root.optJSONArray("events") ?: JSONArray()
        for (i in 0 until eventsArray.length()) {
            val o = eventsArray.getJSONObject(i)
            val endAt = if (o.isNull("endAt")) null else o.optLong("endAt")
            val reminderId = if (o.isNull("reminderId")) null else o.optLong("reminderId")
            events += Event(
                id = o.optLong("id"),
                title = o.optString("title"),
                notes = o.optString("notes"),
                location = o.optString("location"),
                startAt = o.optLong("startAt"),
                endAt = endAt,
                allDay = o.optBoolean("allDay"),
                repeat = o.optString("repeat", RepeatType.NONE.name),
                alertMinutes = o.optInt("alertMinutes", Event.NO_ALERT),
                colorIndex = o.optInt("colorIndex"),
                reminderId = reminderId?.takeIf { it in reminderIds },
                createdAt = o.optLong("createdAt", now),
                updatedAt = o.optLong("updatedAt", now)
            )
        }
        val financeArray = root.optJSONArray("finance")
        val finance = mutableListOf<FinanceTx>()
        if (financeArray != null) {
            for (i in 0 until financeArray.length()) {
                val o = financeArray.getJSONObject(i)
                val amount = o.optLong("amount")
                if (amount <= 0L) continue
                finance += FinanceTx(
                    id = o.optLong("id"),
                    type = TxType.fromName(o.optString("type")).name,
                    amount = amount,
                    category = o.optString("category"),
                    wallet = o.optString("wallet"),
                    toWallet = o.optString("toWallet"),
                    note = o.optString("note"),
                    occurredAt = o.optLong("occurredAt", now),
                    source = o.optString("source", FinanceTx.SOURCE_MANUAL),
                    pending = o.optBoolean("pending"),
                    rawText = o.optString("rawText"),
                    dedupKey = o.optString("dedupKey"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        }
        val budgetsArray = root.optJSONArray("budgets")
        val budgets = mutableListOf<Budget>()
        if (budgetsArray != null) {
            val seen = mutableSetOf<String>()
            for (i in 0 until budgetsArray.length()) {
                val o = budgetsArray.getJSONObject(i)
                val category = o.optString("category").trim()
                val limit = o.optLong("monthlyLimit")
                if (category.isEmpty() || limit <= 0L || !seen.add(category.lowercase())) continue
                budgets += Budget(
                    id = o.optLong("id"),
                    category = category,
                    monthlyLimit = limit,
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        }

        val recurringArray = root.optJSONArray("recurring")
        val recurring = mutableListOf<RecurringTx>()
        if (recurringArray != null) {
            for (i in 0 until recurringArray.length()) {
                val o = recurringArray.getJSONObject(i)
                val amount = o.optLong("amount")
                val anchor = o.optLong("anchorAt")
                if (amount <= 0L || anchor <= 0L) continue
                recurring += RecurringTx(
                    id = o.optLong("id"),
                    name = o.optString("name"),
                    type = TxType.fromName(o.optString("type")).name,
                    amount = amount,
                    category = o.optString("category"),
                    wallet = o.optString("wallet"),
                    toWallet = o.optString("toWallet"),
                    repeat = RepeatType.fromName(o.optString("repeat", RepeatType.MONTHLY.name)).name,
                    anchorAt = anchor,
                    nextDueAt = o.optLong("nextDueAt", anchor),
                    remindDaysBefore = o.optInt("remindDaysBefore", RecurringTx.NO_REMINDER),
                    remindedForDue = o.optLong("remindedForDue"),
                    dueNotifiedFor = o.optLong("dueNotifiedFor"),
                    autoLog = o.optBoolean("autoLog"),
                    enabled = o.optBoolean("enabled", true),
                    lastLoggedAt = o.optLong("lastLoggedAt"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        }

        val attachmentsArray = root.optJSONArray("attachments")
        val attachments = mutableListOf<BackupAttachment>()
        if (attachmentsArray != null) {
            for (i in 0 until attachmentsArray.length()) {
                val o = attachmentsArray.getJSONObject(i)
                val noteId = o.optLong("noteId")
                val data = o.optString("data")
                // Buang foto yang catatannya tidak ada di backup atau isinya kosong.
                if (noteId !in noteIds || data.isEmpty()) continue
                attachments += BackupAttachment(
                    NoteAttachment(
                        id = o.optLong("id"),
                        noteId = noteId,
                        fileName = "",
                        mimeType = o.optString("mimeType", "image/jpeg"),
                        width = o.optInt("width"),
                        height = o.optInt("height"),
                        createdAt = o.optLong("createdAt", now)
                    ),
                    data
                )
            }
        }

        // v1.9: target tabungan & utang piutang. Kaitan pengingat dibuat ulang saat import.
        val goalsArray = root.optJSONArray("savingsGoals")
        val goals = mutableListOf<SavingsGoal>()
        if (goalsArray != null) {
            for (i in 0 until goalsArray.length()) {
                val o = goalsArray.getJSONObject(i)
                val target = o.optLong("targetAmount")
                if (target <= 0L) continue
                goals += SavingsGoal(
                    id = o.optLong("id"),
                    name = o.optString("name"),
                    targetAmount = target,
                    deadline = o.optLong("deadline"),
                    iconIndex = o.optInt("iconIndex"),
                    remindRepeat = RepeatType.fromName(o.optString("remindRepeat", RepeatType.MONTHLY.name)).name,
                    remindAt = o.optLong("remindAt"),
                    remindAmount = o.optLong("remindAmount"),
                    archived = o.optBoolean("archived"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        }
        val goalIds = goals.map { it.id }.toSet()
        val deposits = mutableListOf<SavingsDeposit>()
        root.optJSONArray("savingsDeposits")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val goalId = o.optLong("goalId")
                val amount = o.optLong("amount")
                if (goalId !in goalIds || amount == 0L) continue
                deposits += SavingsDeposit(
                    id = o.optLong("id"),
                    goalId = goalId,
                    amount = amount,
                    note = o.optString("note"),
                    occurredAt = o.optLong("occurredAt", now),
                    createdAt = o.optLong("createdAt", now)
                )
            }
        }
        val debtsArray = root.optJSONArray("debts")
        val debts = mutableListOf<Debt>()
        if (debtsArray != null) {
            for (i in 0 until debtsArray.length()) {
                val o = debtsArray.getJSONObject(i)
                val amount = o.optLong("amount")
                if (amount <= 0L) continue
                debts += Debt(
                    id = o.optLong("id"),
                    direction = DebtDirection.fromName(o.optString("direction")).name,
                    person = o.optString("person"),
                    amount = amount,
                    note = o.optString("note"),
                    startedAt = o.optLong("startedAt", now),
                    dueAt = o.optLong("dueAt"),
                    remindDaysBefore = o.optInt("remindDaysBefore", Debt.NO_REMINDER),
                    settledAt = o.optLong("settledAt"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        }
        val debtIds = debts.map { it.id }.toSet()
        val payments = mutableListOf<DebtPayment>()
        root.optJSONArray("debtPayments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val debtId = o.optLong("debtId")
                val amount = o.optLong("amount")
                if (debtId !in debtIds || amount <= 0L) continue
                payments += DebtPayment(
                    id = o.optLong("id"),
                    debtId = debtId,
                    amount = amount,
                    note = o.optString("note"),
                    paidAt = o.optLong("paidAt", now),
                    createdAt = o.optLong("createdAt", now)
                )
            }
        }

        val extras = Backup20.parse(root, noteIds)
        return Parsed(
            notes, reminders, events, finance,
            hasFinance = financeArray != null,
            budgets = budgets,
            recurring = recurring,
            attachments = attachments,
            hasBudgets = budgetsArray != null,
            hasRecurring = recurringArray != null,
            hasAttachments = attachmentsArray != null,
            goals = goals,
            deposits = deposits,
            debts = debts,
            payments = payments,
            hasGoals = goalsArray != null,
            hasDebts = debtsArray != null,
            extras = extras,
            voices = Backup20.parseVoices(root, noteIds),
            v28 = Backup28.parse(root, trash, noteIds, now),
            v30 = Backup30.parse(root, noteIds, attachments.map { it.meta.id }.toSet(), extras.v21.subjects.map { it.id }.toSet(), extras.v21.tasks.map { it.id }.toSet(), now),
            v31 = Backup31.parse(root, reminderIds, now),
            v32 = Backup32.parse(root, now)
        )
    }
}
