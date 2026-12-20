package com.notara.app.data

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Batas berlaku juga saat penyedia dokumen tidak memberi ukuran atau isi dikompresi. */
internal object RestoreChecks {
    const val MAX_BYTES = 200L * 1024 * 1024

    fun read(input: InputStream, limit: Long = MAX_BYTES): ByteArray {
        val buffer = ByteArray(32 * 1024)
        val out = ByteArrayOutputStream()
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(out.size().toLong() + n <= limit) { "Backup terlalu besar" }
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    // Versi 1 belum memuat kalender. Sisipkan ulang pengingat kalender dengan
    // ID baru dari Room supaya tidak menimpa pengingat dari file impor.
    suspend fun calendarRows(
        parsed: Backup.Parsed,
        existing: List<Event>,
        alarms: Map<Long, Reminder>,
        insertAlarm: suspend (Reminder) -> Long
    ): List<Event> {
        if (parsed.hasEvents) return parsed.events
        return existing.map { event ->
            val alarm = event.reminderId?.let { alarms[it] }
            val id = alarm?.let { insertAlarm(it.copy(id = 0L, noteId = null)) }
            event.copy(reminderId = id)
        }
    }

    // Import mengganti seluruh isi tabel. Jangan anggap JSON asing atau bagian
    // yang hilang sebagai perintah untuk mengosongkannya.
    fun parse(text: String): Backup.Parsed {
        val tokener = org.json.JSONTokener(text)
        val root = tokener.nextValue() as? JSONObject ?: error("Bukan backup Notara")
        require(tokener.nextClean() == 0.toChar() && root.opt("app") == "Notara")
        val version = root.opt("version")?.toString()?.toIntOrNull() ?: error("Versi tidak ada")
        require(version in 1..Backup.FORMAT_VERSION) { "Versi backup tidak didukung" }
        val sections = listOf(
            listOf("notes", "reminders"), listOf("events"), listOf("finance"),
            listOf("budgets", "recurring"), listOf("savingsGoals", "savingsDeposits", "debts", "debtPayments"),
            listOf("journal", "habits", "habitChecks", "secretNotes"),
            listOf("subjects", "classSlots", "schoolTasks", "focusSessions", "cleanEvents", "selfTexts")
        )
        sections.forEachIndexed { index, keys ->
            for (key in keys) require(root.has(key) == (index < version)) { "Bagian $key tidak sesuai versi" }
        }
        val parsed = Backup.parseRoot(root)
        val extra = parsed.extras
        val study = extra.v21
        val counts = mapOf(
            "notes" to parsed.notes.size, "reminders" to parsed.reminders.size, "events" to parsed.events.size,
            "finance" to parsed.finance.size, "budgets" to parsed.budgets.size, "recurring" to parsed.recurring.size,
            "savingsGoals" to parsed.goals.size, "savingsDeposits" to parsed.deposits.size,
            "debts" to parsed.debts.size, "debtPayments" to parsed.payments.size,
            "journal" to extra.journal.size, "habits" to extra.habits.size, "habitChecks" to extra.habitChecks.size,
            "secretNotes" to extra.secretNotes.size, "subjects" to study.subjects.size, "classSlots" to study.slots.size,
            "schoolTasks" to study.tasks.size, "focusSessions" to study.sessions.size,
            "cleanEvents" to study.cleanEvents.size, "selfTexts" to study.texts.size,
            "attachments" to parsed.attachments.size, "voiceNotes" to parsed.voices.orEmpty().size
        )
        for ((key, count) in counts) {
            if (!root.has(key)) continue
            val rows = root.getJSONArray(key)
            require(rows.length() == count) { "Ada data $key yang tidak dapat dipulihkan" }
            val ids = HashSet<Long>()
            for (i in 0 until count) {
                val row = rows.getJSONObject(i)
                if (key != "habitChecks" && key != "selfTexts") {
                    val id = row.get("id").toString().toLongOrNull()
                    require(id != null && id > 0 && ids.add(id)) { "ID $key tidak valid" }
                }
                when (key) {
                    "notes" -> require(row.opt("content") is String && row.opt("title") is String)
                    "reminders" -> require(row.opt("title") is String && row.has("triggerAt"))
                    "events" -> require(row.opt("title") is String && row.has("startAt"))
                    "attachments", "voiceNotes" -> require(row.opt("data") is String)
                }
            }
        }
        require(parsed.budgets.distinctBy { it.category }.size == parsed.budgets.size)
        require(extra.journal.distinctBy { it.dayKey }.size == extra.journal.size)
        require(study.texts.distinctBy { it.key }.size == study.texts.size)
        require(extra.secretNotes.isEmpty() || extra.hasSecret)
        if (root.has("secretVault")) {
            val vault = requireNotNull(extra.vault)
            require(vault.iterations in 1_000..10_000_000 && SecretCrypto.fromHex(vault.saltHex).size == 16)
            require(SecretCrypto.fromHex(vault.verifier).size > 28)
            require(extra.secretNotes.all { SecretCrypto.fromHex(it.payload).size > 28 })
        }
        return parsed
    }
}
