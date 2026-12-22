package com.notara.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.0: bagian backup baru (format 6): jurnal, kebiasaan, catatan rahasia
 * (tetap terenkripsi PIN rahasia), dan data brankas. Rekaman suara ditulis
 * bertahap di [Backup.write] seperti foto.
 * Backup lama tanpa bagian ini tidak menghapus data sejenis saat diimport.
 */
object Backup20 {

    /** Data brankas rahasia: salt + penanda cek kunci (bukan PIN-nya). */
    data class VaultMeta(val saltHex: String, val verifier: String, val iterations: Int)

    data class Extras(
        val journal: List<JournalEntry> = emptyList(),
        val habits: List<Habit> = emptyList(),
        val habitChecks: List<HabitCheck> = emptyList(),
        val secretNotes: List<SecretNote> = emptyList(),
        val vault: VaultMeta? = null,
        val hasJournal: Boolean = false,
        val hasHabits: Boolean = false,
        val hasSecret: Boolean = false,
        /** v2.1: pelajaran, tugas, fokus, hari bersih. */
        val v21: Backup21.Data = Backup21.Data()
    )

    /** Rekaman suara di backup: data baris + isi audio (base64). */
    data class BackupVoice(val meta: VoiceNote, val dataBase64: String)

    fun put(root: JSONObject, extras: Extras) {
        root.put("journal", JSONArray().apply {
            extras.journal.forEach { e ->
                put(
                    JSONObject()
                        .put("id", e.id)
                        .put("dayKey", e.dayKey)
                        .put("mood", e.mood)
                        .put("text", e.text)
                        .put("createdAt", e.createdAt)
                        .put("updatedAt", e.updatedAt)
                )
            }
        })
        root.put("habits", JSONArray().apply {
            extras.habits.forEach { h ->
                put(
                    JSONObject()
                        .put("id", h.id)
                        .put("name", h.name)
                        .put("iconIndex", h.iconIndex)
                        .put("remindMinutes", h.remindMinutes)
                        .put("archived", h.archived)
                        .put("sortOrder", h.sortOrder)
                        .put("createdAt", h.createdAt)
                        .put("updatedAt", h.updatedAt)
                )
            }
        })
        root.put("habitChecks", JSONArray().apply {
            extras.habitChecks.forEach { c ->
                put(JSONObject().put("habitId", c.habitId).put("dayKey", c.dayKey).put("createdAt", c.createdAt))
            }
        })
        root.put("secretNotes", JSONArray().apply {
            extras.secretNotes.forEach { n ->
                put(JSONObject().put("id", n.id).put("payload", n.payload).put("createdAt", n.createdAt).put("updatedAt", n.updatedAt)
                    .apply { if (n.deletedAt > 0L) put("deletedAt", n.deletedAt) })
            }
        })
        extras.vault?.let { v ->
            root.put("secretVault", JSONObject().put("salt", v.saltHex).put("verifier", v.verifier).put("iterations", v.iterations))
        }
        Backup21.put(root, extras.v21)
    }

    fun voiceMeta(v: VoiceNote): JSONObject = JSONObject()
        .put("id", v.id)
        .put("noteId", v.noteId)
        .put("durationMs", v.durationMs)
        .put("createdAt", v.createdAt)

    fun parse(root: JSONObject, noteIds: Set<Long>): Extras {
        val now = System.currentTimeMillis()
        val journalArray = root.optJSONArray("journal")
        val journal = mutableListOf<JournalEntry>()
        val seenDays = HashSet<Int>()
        journalArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val day = o.optInt("dayKey")
                if (day < 19000101 || !seenDays.add(day)) continue
                journal += JournalEntry(
                    id = o.optLong("id"),
                    dayKey = day,
                    mood = o.optInt("mood").coerceIn(0, 5),
                    text = o.optString("text"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        }
        val habitsArray = root.optJSONArray("habits")
        val habits = mutableListOf<Habit>()
        habitsArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                habits += Habit(
                    id = o.optLong("id"),
                    name = name,
                    iconIndex = o.optInt("iconIndex"),
                    remindMinutes = o.optInt("remindMinutes", Habit.NO_REMINDER).let { if (it in 0 until 24 * 60) it else Habit.NO_REMINDER },
                    archived = o.optBoolean("archived"),
                    sortOrder = o.optInt("sortOrder"),
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now)
                )
            }
        }
        val habitIds = habits.map { it.id }.toSet()
        val checks = mutableListOf<HabitCheck>()
        val seenChecks = HashSet<Pair<Long, Int>>()
        root.optJSONArray("habitChecks")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val habitId = o.optLong("habitId")
                val day = o.optInt("dayKey")
                if (habitId !in habitIds || day < 19000101 || !seenChecks.add(habitId to day)) continue
                checks += HabitCheck(habitId = habitId, dayKey = day, createdAt = o.optLong("createdAt", now))
            }
        }
        val secretArray = root.optJSONArray("secretNotes")
        val secrets = mutableListOf<SecretNote>()
        secretArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val payload = o.optString("payload")
                if (payload.isEmpty()) continue
                secrets += SecretNote(
                    id = o.optLong("id"),
                    payload = payload,
                    createdAt = o.optLong("createdAt", now),
                    updatedAt = o.optLong("updatedAt", now),
                    deletedAt = o.optLong("deletedAt", 0L).coerceAtLeast(0L)
                )
            }
        }
        val vault = root.optJSONObject("secretVault")?.let { v ->
            val salt = v.optString("salt")
            val verifier = v.optString("verifier")
            if (salt.isEmpty() || verifier.isEmpty()) null
            else VaultMeta(salt, verifier, v.optInt("iterations", SecretCrypto.ITERATIONS))
        }
        return Extras(
            journal = journal,
            habits = habits,
            habitChecks = checks,
            secretNotes = secrets,
            vault = vault,
            hasJournal = journalArray != null,
            hasHabits = habitsArray != null,
            // Catatan rahasia tanpa data brankas tidak bisa dibuka, jadi tidak dipulihkan.
            hasSecret = secretArray != null && vault != null,
            v21 = Backup21.parse(root)
        )
    }

    fun parseVoices(root: JSONObject, noteIds: Set<Long>): List<BackupVoice>? {
        val arr = root.optJSONArray("voiceNotes") ?: return null
        val now = System.currentTimeMillis()
        val out = mutableListOf<BackupVoice>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val noteId = o.optLong("noteId")
            val data = o.optString("data")
            if (noteId !in noteIds || data.isEmpty()) continue
            out += BackupVoice(
                VoiceNote(
                    id = o.optLong("id"),
                    noteId = noteId,
                    fileName = "",
                    durationMs = o.optLong("durationMs"),
                    createdAt = o.optLong("createdAt", now)
                ),
                data
            )
        }
        return out
    }
}
