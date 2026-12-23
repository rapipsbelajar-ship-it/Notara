package com.notara.app.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * v3.1: jurnal di backup (arsip versi 12): curhatan, suasana hati, surat, foto, dan rekamannya. Bila pengguna memilih
 * tidak menyertakan jurnal, bagiannya tidak ditulis sama sekali, dan saat dipulihkan jurnal di HP tidak disentuh.
 */
object Backup31 {
    class Content(
        val pages: List<JournalPage> = emptyList(),
        val logs: List<MoodLog> = emptyList(),
        val letters: List<FutureLetter> = emptyList(),
        val media: List<JournalMedia> = emptyList()
    ) {
        val photos get() = media.filter { !it.voice }
        val voices get() = media.filter { it.voice }
    }

    class Data(
        /** False = backup tanpa jurnal bentuk baru (jurnal lama ada di [Backup20.Extras.journal]). */
        val present: Boolean = false,
        val pages: List<JournalPage> = emptyList(),
        val logs: List<MoodLog> = emptyList(),
        val letters: List<FutureLetter> = emptyList(),
        val media: List<Backup30.Staged<JournalMedia>> = emptyList()
    )

    /** Pilihan dan kategori jurnal ikut disertakan atau ditinggal bersama isinya. */
    val PersonalJournal = setOf(PersonalKeys.JOURNAL, PersonalKeys.JOURNAL_CAUSES, PersonalKeys.PLANT_JOURNAL)

    fun write(s: Backup.Sections, c: Content?) {
        if (c == null) return
        s.array("journalPages", c.pages) {
            JSONObject().put("id", it.id).put("dayKey", it.dayKey).put("at", it.at).put("offsetMin", it.offsetMin).put("title", it.title).put("text", it.text).put("format", it.format)
                .put("mood", it.mood).put("emotions", it.emotions).put("causes", it.causes).put("selfNote", it.selfNote).put("template", it.template).put("favorite", it.favorite)
                .put("locked", it.locked).put("recall", it.recall).put("deletedAt", it.deletedAt).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
        }
        s.array("moodLogs", c.logs) {
            JSONObject().put("id", it.id).put("dayKey", it.dayKey).put("at", it.at).put("offsetMin", it.offsetMin).put("mood", it.mood).put("emotions", it.emotions)
        }
        s.array("futureLetters", c.letters) {
            JSONObject().put("id", it.id).put("title", it.title).put("text", it.text).put("openDay", it.openDay).put("openedAt", it.openedAt)
                .put("reminderId", it.reminderId ?: JSONObject.NULL).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt)
        }
    }

    fun mediaMeta(m: JournalMedia): JSONObject = JSONObject().put("id", m.id).put("pageId", m.pageId).put("width", m.width).put("height", m.height).put("durationMs", m.durationMs).put("createdAt", m.createdAt)

    private inline fun <T : Any> rows(arr: JSONArray?, map: (JSONObject) -> T?): List<T> =
        if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { i -> runCatching { map(arr.getJSONObject(i)) }.getOrNull() }

    private fun day(key: Int) = key.takeIf { it in 19000101..29991231 && it / 100 % 100 in 1..12 && it % 100 in 1..31 }

    fun parse(root: JSONObject, reminderIds: Set<Long>, now: Long): Data {
        val list = root.optJSONArray("journalPages") ?: return Data()
        val pages = rows(list) { o ->
            val day = day(o.optInt("dayKey")) ?: return@rows null
            JournalPage(
                id = o.optLong("id"), dayKey = day, at = o.optLong("at", now), offsetMin = o.optInt("offsetMin"), title = o.optString("title"), text = o.optString("text"), format = o.optString("format"),
                mood = o.optInt("mood").coerceIn(0, 5), emotions = o.optString("emotions"), causes = o.optString("causes"), selfNote = o.optString("selfNote"), template = o.optString("template"),
                favorite = o.optBoolean("favorite"), locked = o.optBoolean("locked"), recall = o.optBoolean("recall", true), deletedAt = o.optLong("deletedAt").coerceAtLeast(0L),
                createdAt = o.optLong("createdAt", now), updatedAt = o.optLong("updatedAt", now)
            )
        }.distinctBy { it.id }
        val ids = pages.map { it.id }.toSet()
        fun media(name: String, voice: Boolean) = rows(root.optJSONArray(name)) { o ->
            val data = o.optString("data")
            if (o.optLong("pageId") !in ids || data.isEmpty()) return@rows null
            Backup30.Staged(
                JournalMedia(
                    id = o.optLong("id"), pageId = o.optLong("pageId"), voice = voice, fileName = "", width = o.optInt("width"), height = o.optInt("height"),
                    durationMs = o.optLong("durationMs"), createdAt = o.optLong("createdAt", now)
                ), data
            )
        }
        return Data(
            present = true, pages = pages,
            logs = rows(root.optJSONArray("moodLogs")) { o ->
                val mood = o.optInt("mood")
                val day = day(o.optInt("dayKey"))
                if (day == null || mood !in 1..5) null else MoodLog(o.optLong("id"), day, o.optLong("at", now), o.optInt("offsetMin"), mood, o.optString("emotions"))
            },
            letters = rows(root.optJSONArray("futureLetters")) { o ->
                val day = day(o.optInt("openDay")) ?: return@rows null
                FutureLetter(
                    id = o.optLong("id"), title = o.optString("title"), text = o.optString("text"), openDay = day, openedAt = o.optLong("openedAt").coerceAtLeast(0L),
                    reminderId = if (o.isNull("reminderId")) null else o.optLong("reminderId").takeIf { it in reminderIds }, createdAt = o.optLong("createdAt", now), updatedAt = o.optLong("updatedAt", now)
                )
            },
            media = media("journalPhotos", false) + media("journalVoices", true)
        )
    }
}
