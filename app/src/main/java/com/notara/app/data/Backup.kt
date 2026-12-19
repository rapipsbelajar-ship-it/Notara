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
 */
object Backup {

    const val FORMAT_VERSION = 3

    /** Ubah semua data menjadi teks JSON. */
    fun toJson(
        notes: List<Note>,
        reminders: List<Reminder>,
        events: List<Event> = emptyList(),
        finance: List<FinanceTx> = emptyList()
    ): String {
        val root = JSONObject()
        root.put("app", "Notara")
        root.put("version", FORMAT_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val notesArray = JSONArray()
        notes.forEach { n ->
            notesArray.put(
                JSONObject()
                    .put("id", n.id)
                    .put("title", n.title)
                    .put("content", n.content)
                    .put("category", n.category)
                    .put("folder", n.folder)
                    .put("tags", n.tags)
                    .put("pinned", n.pinned)
                    .put("createdAt", n.createdAt)
                    .put("updatedAt", n.updatedAt)
            )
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
        return root.toString(2)
    }

    /** Hasil parse backup. */
    data class Parsed(
        val notes: List<Note>,
        val reminders: List<Reminder>,
        val events: List<Event> = emptyList(),
        val finance: List<FinanceTx> = emptyList(),
        /** False bila backup dari versi lama (tanpa bagian "finance"). */
        val hasFinance: Boolean = false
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
            notes += Note(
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
        }
        val noteIds = notes.map { it.id }.toSet()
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
                createdAt = o.optLong("createdAt", now)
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
        return Parsed(notes, reminders, events, finance, hasFinance = financeArray != null)
    }
}
