package com.notara.app.backup

import com.notara.app.data.Backup
import com.notara.app.data.Backup20
import org.json.JSONArray
import org.json.JSONObject

/** Jenis file media di backup. [section] = nama bagian di JSON sejak format 4. */
enum class MediaKind(val section: String, val folder: String, val label: String) {
    PHOTO("attachments", "foto", "Foto"),
    VOICE("voiceNotes", "suara", "Rekaman suara"),
    STICKER("stickers", "stiker", "Stiker"),
    PDF("pdfDocs", "pdf", "PDF"),
    FONT("fonts", "huruf", "Huruf"),
    JOURNAL_PHOTO("journalPhotos", "jurnal-foto", "Foto jurnal"),
    JOURNAL_VOICE("journalVoices", "jurnal-suara", "Rekaman jurnal");

    companion object { fun of(section: String) = entries.firstOrNull { it.section == section } }
}

/** Media yang tidak bisa disertakan. [owner] = judul catatannya, supaya bisa dicari. */
data class MissingMedia(val kind: MediaKind, val id: String, val owner: String)

/** Jumlah tiap jenis data, dengan nama yang dikenal pengguna. Yang nol tidak ditampilkan. */
data class BackupCounts(val items: List<Pair<String, Int>>) {
    val total get() = items.sumOf { it.second }
    operator fun get(label: String) = items.firstOrNull { it.first == label }?.second ?: 0
    val shown get() = items.filter { it.second > 0 }

    companion object {
        const val NOTES = "Catatan"
        const val TRASH = "Catatan di Tempat sampah"
        const val JOURNAL = "Jurnal"

        fun of(p: Backup.Parsed): BackupCounts = build(
            p.notes.size, p.v28.trash.size, p.v28.inks.size, p.attachments.size, p.voices?.size ?: 0, p.v28.stickers.size,
            p.reminders.size, p.events.size, p.finance.size, p.budgets.size + p.recurring.size, p.goals.size + p.debts.size, p.extras,
            p.v30.docs.size, p.v30.fonts.size, p.v30.cards.size, p.v30.templates.size,
            if (p.v31.present) Diary(p.v31.pages.size, p.v31.logs.size, p.v31.letters.size, p.v31.media.size) else Diary(p.extras.journal.size),
            p.v32.grades.size, p.v32.exams.size
        )

        /** Isi catatan, sampah, dan coretan dibaca malas, jadi jumlahnya diberikan pemanggil. */
        fun of(c: Backup.Content, notes: Int, trash: Int, inks: Int): BackupCounts = build(
            notes, trash, inks, c.photos.orEmpty().size, c.voices.orEmpty().size, c.stickers.orEmpty().size,
            c.reminders.size, c.events.size, c.finance.size, c.budgets.size + c.recurring.size, c.goals.size + c.debts.size, c.extras,
            c.v30.docs.size, c.v30.fonts.size, c.v30.cards.size, c.v30.templates.size,
            c.journal?.let { Diary(it.pages.size, it.logs.size, it.letters.size, it.media.size) } ?: Diary(),
            c.v32.grades.size, c.v32.exams.size
        )

        private class Diary(val pages: Int = 0, val moods: Int = 0, val letters: Int = 0, val media: Int = 0)

        private fun build(
            notes: Int, trash: Int, inks: Int, photos: Int, voices: Int, stickers: Int,
            reminders: Int, events: Int, finance: Int, plans: Int, goals: Int, extras: Backup20.Extras,
            docs: Int, fonts: Int, cards: Int, templates: Int, diary: Diary, grades: Int, exams: Int
        ) = BackupCounts(
            listOf(
                NOTES to notes, TRASH to trash, "Coretan" to inks,
                MediaKind.PHOTO.label to photos, MediaKind.VOICE.label to voices, MediaKind.STICKER.label to stickers,
                "Pengingat" to reminders, "Acara" to events,
                "Transaksi" to finance, "Anggaran & transaksi rutin" to plans, "Tabungan & utang" to goals,
                JOURNAL to diary.pages, "Catatan suasana hati" to diary.moods, "Surat untuk diri sendiri" to diary.letters, "Foto & rekaman jurnal" to diary.media,
                "Kebiasaan" to extras.habits.size, "Catatan rahasia" to extras.secretNotes.size,
                "Pelajaran & tugas" to extras.v21.subjects.size + extras.v21.tasks.size, "Sesi fokus" to extras.v21.sessions.size,
                "Nilai" to grades, "Ujian" to exams,
                MediaKind.PDF.label to docs, "Kartu hafalan" to cards, "Template" to templates, MediaKind.FONT.label to fonts
            )
        )
    }
}

/** Hasil satu kali backup. Gagal total tidak punya laporan: yang dilempar adalah galatnya. */
data class BackupReport(
    val fileName: String,
    val at: Long,
    val encrypted: Boolean,
    val trashIncluded: Boolean,
    val journalIncluded: Boolean,
    val counts: BackupCounts,
    val missing: List<MissingMedia>,
    val fileBytes: Long,
    /** File dibuka lagi setelah ditulis dan seluruh isinya cocok. */
    val verified: Boolean
) {
    val complete get() = missing.isEmpty()

    /** Satu baris untuk pesan singkat dan status backup otomatis. */
    fun headline(): String = if (complete) "Backup lengkap tersimpan" else "Backup tersimpan sebagian: ${missingText(missing)} tidak ikut"
}

/** "2 foto dan 1 rekaman suara". */
fun missingText(missing: List<MissingMedia>): String = MediaKind.entries.mapNotNull { k ->
    missing.count { it.kind == k }.takeIf { it > 0 }?.let { "$it ${k.label.lowercase()}" }
}.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " dan " + it.last() }

/** Perkiraan sebelum backup dibuat. */
data class BackupEstimate(
    val counts: BackupCounts,
    /** Isi teks (semua tabel) sebelum dikompres. */
    val textBytes: Long,
    val mediaBytes: Long,
    val trashNotes: Int,
    val trashMediaBytes: Long,
    /** Teks dan media jurnal, bagian dari dua angka di atas. */
    val journalTextBytes: Long,
    val journalMediaBytes: Long,
    /** Media yang filenya sudah tidak ada di HP. */
    val lost: List<MissingMedia>
) {
    /** Teks terkompres sekitar sepertiganya; media sudah terkompres dari asalnya. */
    fun sealedBytes(withTrash: Boolean, withJournal: Boolean = true): Long = text(withJournal) / 3 + media(withTrash, withJournal)
    /** JSON: media jadi base64 (4/3 lebih besar) dan teks tidak dikompres. */
    fun jsonBytes(withTrash: Boolean, withJournal: Boolean = true): Long = text(withJournal) + media(withTrash, withJournal) * 4 / 3
    private fun text(withJournal: Boolean) = if (withJournal) textBytes else textBytes - journalTextBytes
    private fun media(withTrash: Boolean, withJournal: Boolean) = mediaBytes - (if (withTrash) 0L else trashMediaBytes) - (if (withJournal) 0L else journalMediaBytes)
}

internal fun missingJson(list: List<MissingMedia>) = JSONArray().apply {
    list.forEach { put(JSONObject().put("kind", it.kind.name).put("id", it.id).put("owner", it.owner)) }
}

internal fun missingFrom(arr: JSONArray?): List<MissingMedia> = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
    val o = arr!!.getJSONObject(i)
    MediaKind.entries.firstOrNull { it.name == o.optString("kind") }?.let { MissingMedia(it, o.optString("id"), o.optString("owner")) }
}

fun fileSizeText(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(java.util.Locale("id"), bytes / (1L shl 30).toDouble())
    bytes >= 10L shl 20 -> "${bytes shr 20} MB"
    bytes >= 1L shl 20 -> "%.1f MB".format(java.util.Locale("id"), bytes / (1L shl 20).toDouble())
    else -> "${maxOf(1, (bytes + 1023) shr 10)} KB"
}
