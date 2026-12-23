package com.notara.app.data

import java.text.Normalizer

/**
 * v1.8: pencarian global di catatan, pengingat, acara kalender, dan transaksi. v3.1: jurnal ikut hanya bila diizinkan.
 * Semua kata yang diketik harus ada (urutan bebas, tanpa peduli huruf besar/kecil
 * dan tanda aksen). Nominal bisa dicari dengan atau tanpa titik ("25000" / "25.000").
 * Logika murni, diuji unit test.
 */
object GlobalSearch {

    enum class Kind { NOTE, REMINDER, EVENT, TRANSACTION, JOURNAL }

    data class Hit(
        val kind: Kind,
        val id: Long,
        val title: String,
        /** Potongan teks di sekitar kata yang cocok (boleh kosong). */
        val snippet: String,
        /** Waktu untuk ditampilkan: diubah (catatan), bunyi (pengingat), mulai (acara), transaksi. */
        val time: Long,
        val tx: FinanceTx? = null,
        val event: Event? = null
    )

    data class Results(
        val notes: List<Hit>,
        val reminders: List<Hit>,
        val events: List<Hit>,
        val transactions: List<Hit>,
        val journal: List<Hit> = emptyList()
    ) {
        val total: Int get() = notes.size + reminders.size + events.size + transactions.size + journal.size
        val isEmpty: Boolean get() = total == 0
    }

    val EMPTY = Results(emptyList(), emptyList(), emptyList(), emptyList())

    /** Huruf kecil, tanpa aksen, spasi dirapikan. */
    // v1.9: pola dibuat sekali, bukan setiap teks dinormalkan.
    private val MARKS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase()
            .replace(SPACES, " ")
            .trim()

    fun terms(query: String): List<String> =
        normalize(query).split(' ').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    /** Kata kunci "25.000" juga cocok dengan nominal 25000, begitu pula sebaliknya. */
    private fun matchesAll(haystack: String, terms: List<String>): Boolean =
        terms.all { term ->
            haystack.contains(term) || run {
                val digits = term.filter { it.isDigit() }
                digits.length >= 3 && term.all { it.isDigit() || it == '.' || it == ',' } &&
                    haystack.contains(digits)
            }
        }

    private val checkbox = Regex("""^\s*- \[[ xX]\]\s*""", RegexOption.MULTILINE)
    private val markdown = Regex("""[*_#>`]+""")

    /** Teks isi catatan yang enak dibaca di hasil: tanpa tanda checklist & markdown. */
    fun plain(text: String): String = text.replace(RichText.GUARD.toString(), "").replace(checkbox, "").replace(markdown, "").replace(Regex("\\s+"), " ").trim()

    /** Potongan sekitar kata pertama yang cocok di [text] (maks ~90 huruf). */
    fun snippet(text: String, terms: List<String>, width: Int = 90): String {
        val clean = plain(text)
        if (clean.isEmpty()) return ""
        val lower = normalize(clean)
        // Normalisasi bisa mengubah panjang teks (aksen); posisi dipakai sebagai perkiraan saja.
        val index = terms.mapNotNull { t -> lower.indexOf(t).takeIf { it >= 0 } }.minOrNull() ?: 0
        val start = (index - width / 3).coerceIn(0, maxOf(0, clean.length - 1))
        val end = (start + width).coerceAtMost(clean.length)
        var cut = clean.substring(start, end).trim()
        if (start > 0) cut = "…$cut"
        if (end < clean.length) cut = "$cut…"
        return cut
    }

    fun search(
        query: String,
        notes: List<Note>,
        reminders: List<Reminder>,
        events: List<Event>,
        transactions: List<FinanceTx>,
        now: Long = System.currentTimeMillis(),
        limit: Int = 50,
        /** v3.0: kunci, teks foto, dan isi tabel per catatan. Isi catatan terkunci tidak dicari maupun dipotong ke hasil. */
        extras: Map<Long, NoteExtras> = emptyMap(),
        /** v3.1: curhatan yang boleh dicari; kosong bila pengguna tidak menyalakannya. Yang terkunci tidak pernah ikut. */
        pages: List<JournalPage> = emptyList()
    ): Results {
        val terms = terms(query)
        if (terms.isEmpty()) return EMPTY

        val noteHits = notes.filter { n ->
            val x = extras[n.id] ?: NoteExtras.NONE
            matchesAll(normalize(listOf(n.title, if (x.locked) "" else n.content.replace(RichText.GUARD.toString(), "") + "\n" + x.meta?.searchText.orEmpty() + "\n" + x.photoText, n.category, n.folder, n.tags).joinToString("\n")), terms)
        }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })
            .take(limit)
            .map { n ->
                val x = extras[n.id] ?: NoteExtras.NONE
                if (x.locked) return@map Hit(Kind.NOTE, n.id, n.title.ifBlank { "Catatan tanpa judul" }, "Terkunci", n.updatedAt)
                // Kalau katanya hanya ada di foto atau tabel, tunjukkan potongan dari sana.
                val inside = normalize(plain(n.content))
                val source = if (terms.any { it in inside }) n.content else listOf(x.photoText, x.meta?.searchText.orEmpty()).firstOrNull { t -> normalize(t).let { l -> terms.any { it in l } } } ?: n.content
                Hit(Kind.NOTE, n.id, n.title.ifBlank { plain(n.content).take(40).ifBlank { "Catatan tanpa judul" } }, snippet(source, terms), n.updatedAt)
            }

        // Pengingat milik acara kalender sudah terwakili oleh acaranya.
        val eventReminderIds = events.mapNotNull { it.reminderId }.toSet()
        val reminderHits = reminders.filter { r ->
            r.id !in eventReminderIds && matchesAll(normalize(r.title + "\n" + r.description), terms)
        }.sortedWith(upcomingFirst(now) { it.triggerAt }, { it.enabled })
            .take(limit)
            .map { r -> Hit(Kind.REMINDER, r.id, r.title.ifBlank { "Pengingat" }, snippet(r.description, terms), r.triggerAt) }

        val eventHits = events.filter { e ->
            matchesAll(normalize(listOf(e.title, e.notes, e.location).joinToString("\n")), terms)
        }.sortedWith(upcomingFirst(now) { it.startAt }, { true })
            .take(limit)
            .map { e ->
                Hit(
                    Kind.EVENT, e.id, e.title.ifBlank { "Acara" },
                    listOf(e.location.trim(), plain(e.notes)).filter { it.isNotEmpty() }.joinToString(" · ").take(90),
                    e.startAt, event = e
                )
            }

        val txHits = transactions.filter { t ->
            val hay = listOf(
                t.note, t.category, t.wallet, t.toWallet, t.txType.label, t.rawText,
                t.amount.toString(), Money.group(t.amount)
            ).joinToString("\n")
            matchesAll(normalize(hay), terms)
        }.sortedByDescending { it.occurredAt }
            .take(limit)
            .map { t ->
                Hit(Kind.TRANSACTION, t.id, t.note.ifBlank { t.category.ifBlank { t.txType.label } }, t.category, t.occurredAt, tx = t)
            }

        val pageHits = pages.filter { p -> !p.locked && p.deletedAt == 0L && matchesAll(normalize(listOf(p.title, p.text.replace(RichText.GUARD.toString(), ""), p.selfNote).joinToString("\n")), terms) }
            .sortedByDescending { it.at }.take(limit)
            .map { p -> Hit(Kind.JOURNAL, p.id, p.title.ifBlank { plain(p.text).take(40).ifBlank { "Curhatan" } }, snippet(p.text.ifBlank { p.selfNote }, terms), p.at) }

        return Results(noteHits, reminderHits, eventHits, txHits, pageHits)
    }

    /** Yang akan datang dulu (paling dekat), lalu yang sudah lewat (paling baru); [active] false di akhir. */
    private fun <T> upcomingFirst(now: Long, time: (T) -> Long): Comparator<T> =
        compareBy<T> { if (time(it) >= now) 0 else 1 }
            .thenBy { if (time(it) >= now) time(it) else Long.MAX_VALUE - time(it) }

    private fun <T> List<T>.sortedWith(order: Comparator<T>, active: (T) -> Boolean): List<T> =
        sortedWith(compareBy<T> { if (active(it)) 0 else 1 }.then(order))
}
