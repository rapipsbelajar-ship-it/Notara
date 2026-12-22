package com.notara.app.data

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
 */
object Backup {

    const val FORMAT_VERSION = 9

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

    /** Ubah semua data menjadi teks JSON. */
    fun toJson(
        notes: List<Note>,
        reminders: List<Reminder>,
        events: List<Event> = emptyList(),
        finance: List<FinanceTx> = emptyList(),
        budgets: List<Budget> = emptyList(),
        recurring: List<RecurringTx> = emptyList(),
        attachments: List<BackupAttachment> = emptyList(),
        /** False = foto sengaja tidak diikutkan; bagian "attachments" tidak ditulis. */
        includeAttachments: Boolean = true,
        goals: List<SavingsGoal> = emptyList(),
        deposits: List<SavingsDeposit> = emptyList(),
        debts: List<Debt> = emptyList(),
        payments: List<DebtPayment> = emptyList(),
        extras: Backup20.Extras = Backup20.Extras(),
        v28: Backup28.Data = Backup28.Data()
    ): String {
        val root = JSONObject()
        root.put("app", "Notara")
        root.put("version", FORMAT_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val notesArray = JSONArray()
        notes.forEach { n ->
            notesArray.put(noteJson(n))
        }
        root.put("notes", notesArray)

        val remindersArray = JSONArray()
        reminders.forEach { r ->
            remindersArray.put(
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
            )
        }
        root.put("reminders", remindersArray)

        val eventsArray = JSONArray()
        events.forEach { e ->
            eventsArray.put(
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
            )
        }
        root.put("events", eventsArray)

        val financeArray = JSONArray()
        finance.forEach { t ->
            financeArray.put(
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
            )
        }
        root.put("finance", financeArray)

        val budgetsArray = JSONArray()
        budgets.forEach { b ->
            budgetsArray.put(
                JSONObject()
                    .put("id", b.id)
                    .put("category", b.category)
                    .put("monthlyLimit", b.monthlyLimit)
                    .put("createdAt", b.createdAt)
                    .put("updatedAt", b.updatedAt)
            )
        }
        root.put("budgets", budgetsArray)

        val recurringArray = JSONArray()
        recurring.forEach { r ->
            recurringArray.put(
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
            )
        }
        root.put("recurring", recurringArray)

        // v1.9: target tabungan & utang piutang.
        root.put("savingsGoals", JSONArray().apply {
            goals.forEach { g ->
                put(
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
                )
            }
        })
        root.put("savingsDeposits", JSONArray().apply {
            deposits.forEach { d ->
                put(
                    JSONObject()
                        .put("id", d.id)
                        .put("goalId", d.goalId)
                        .put("amount", d.amount)
                        .put("note", d.note)
                        .put("occurredAt", d.occurredAt)
                        .put("createdAt", d.createdAt)
                )
            }
        })
        root.put("debts", JSONArray().apply {
            debts.forEach { d ->
                put(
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
                )
            }
        })
        root.put("debtPayments", JSONArray().apply {
            payments.forEach { p ->
                put(
                    JSONObject()
                        .put("id", p.id)
                        .put("debtId", p.debtId)
                        .put("amount", p.amount)
                        .put("note", p.note)
                        .put("paidAt", p.paidAt)
                        .put("createdAt", p.createdAt)
                )
            }
        })

        // v2.0
        Backup20.put(root, extras)
        Backup28.put(root, v28)

        val attachmentsArray = JSONArray()
        attachments.forEach { a ->
            attachmentsArray.put(attachmentMeta(a.meta).put("data", a.dataBase64))
        }
        if (includeAttachments) root.put("attachments", attachmentsArray)
        // Backup berisi foto bisa besar: tanpa indentasi agar hemat memori.
        return if (attachments.isEmpty()) root.toString(2) else root.toString()
    }

    /**
     * v1.9: tulis backup langsung ke [out]. Foto ditulis satu per satu ([photoData]
     * mengembalikan base64 satu foto, atau null bila foto itu tidak terbaca), jadi
     * backup dengan banyak foto tidak lagi membuat HP kehabisan memori.
     * [photos] null = bagian foto tidak ditulis (sama seperti includeAttachments=false).
     */
    fun write(
        out: java.io.Writer,
        notes: List<Note>,
        reminders: List<Reminder>,
        events: List<Event>,
        finance: List<FinanceTx>,
        budgets: List<Budget>,
        recurring: List<RecurringTx>,
        goals: List<SavingsGoal>,
        deposits: List<SavingsDeposit>,
        debts: List<Debt>,
        payments: List<DebtPayment>,
        photos: List<NoteAttachment>?,
        extras: Backup20.Extras = Backup20.Extras(),
        voices: List<VoiceNote>? = null,
        voiceData: (VoiceNote) -> String? = { null },
        v28: Backup28.Data = Backup28.Data(),
        /** Null = gambar stiker tidak ikut. */
        stickers: List<Sticker>? = null,
        stickerData: (Sticker) -> String? = { null },
        photoData: (NoteAttachment) -> String?
    ) {
        val head = toJson(
            notes, reminders, events, finance, budgets, recurring,
            includeAttachments = false,
            goals = goals, deposits = deposits, debts = debts, payments = payments,
            extras = extras,
            v28 = v28
        ).trimEnd()
        if (photos == null && voices == null && stickers == null) {
            out.write(head)
            return
        }
        check(head.endsWith("}"))
        out.write(head, 0, head.length - 1)
        if (photos != null) {
            out.write(",\n\"attachments\":[")
            var first = true
            photos.forEach { a ->
                val data = photoData(a) ?: return@forEach
                val meta = attachmentMeta(a).toString()
                if (!first) out.write(",")
                first = false
                // Isi foto (base64, tanpa karakter khusus) disisipkan langsung tanpa disalin ke JSONObject.
                out.write(meta, 0, meta.length - 1)
                out.write(",\"data\":\"")
                out.write(data)
                out.write("\"}")
            }
            out.write("]")
        }
        // v2.0: rekaman suara, satu per satu (seperti foto).
        if (voices != null) {
            out.write(",\n\"voiceNotes\":[")
            var first = true
            voices.forEach { v ->
                val data = voiceData(v) ?: return@forEach
                val meta = Backup20.voiceMeta(v).toString()
                if (!first) out.write(",")
                first = false
                out.write(meta, 0, meta.length - 1)
                out.write(",\"data\":\"")
                out.write(data)
                out.write("\"}")
            }
            out.write("]")
        }
        // v2.8: gambar stiker, satu per satu.
        if (stickers != null) {
            out.write(",\n\"stickers\":[")
            var first = true
            stickers.forEach { s ->
                val data = stickerData(s) ?: return@forEach
                val meta = Backup28.stickerMeta(s).toString()
                if (!first) out.write(",")
                first = false
                out.write(meta, 0, meta.length - 1)
                out.write(",\"data\":\"")
                out.write(data)
                out.write("\"}")
            }
            out.write("]")
        }
        out.write("}")
    }

    private fun attachmentMeta(a: NoteAttachment): JSONObject = JSONObject()
        .put("id", a.id)
        .put("noteId", a.noteId)
        .put("mimeType", a.mimeType)
        .put("width", a.width)
        .put("height", a.height)
        .put("createdAt", a.createdAt)

    /** Foto catatan di dalam backup: data baris + isi foto (JPEG) dalam base64. */
    data class BackupAttachment(val meta: NoteAttachment, val dataBase64: String)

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
        val v28: Backup28.Data = Backup28.Data()
    )

    /**
     * Parse teks JSON backup. Melempar [org.json.JSONException] bila format salah.
     * ID dipertahankan agar kaitan pengingat -> catatan dan acara -> pengingat
     * tetap nyambung.
     */
    fun fromJson(text: String): Parsed {
        val root = JSONObject(text)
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
            extras = Backup20.parse(root, noteIds),
            voices = Backup20.parseVoices(root, noteIds),
            v28 = Backup28.parse(root, trash, noteIds, now)
        )
    }
}
