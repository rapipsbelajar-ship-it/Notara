package com.notara.app.data

/**
 * v1.8: mengubah isi yang dibagikan dari aplikasi lain (menu Bagikan Android)
 * menjadi judul dan isi catatan baru. Logika murni, diuji unit test.
 */
object ShareIntake {

    const val MAX_IMAGES = 10
    private const val MAX_TEXT = 20_000
    private const val TITLE_LENGTH = 60

    private val urlPattern = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

    data class Draft(val title: String, val content: String)

    fun isSingleLink(text: String): Boolean {
        val t = text.trim()
        return t.isNotEmpty() && !t.contains(Regex("\\s")) && urlPattern.matches(t)
    }

    /** Domain tanpa "www." dari sebuah link, mis. "youtube.com". */
    fun domainOf(url: String): String? =
        Regex("""^https?://([^/\s:?#]+)""", RegexOption.IGNORE_CASE).find(url.trim())
            ?.groupValues?.get(1)?.lowercase()?.removePrefix("www.")?.takeIf { it.isNotEmpty() }

    /**
     * [subject] dari EXTRA_SUBJECT (mis. judul halaman dari browser), [text] dari
     * EXTRA_TEXT, [imageCount] jumlah foto yang ikut.
     */
    fun draft(subject: String?, text: String?, imageCount: Int): Draft {
        val body = text.orEmpty().replace("\r\n", "\n").trim().take(MAX_TEXT)
        val subj = subject.orEmpty().replace(Regex("\\s+"), " ").trim()
        val title = when {
            subj.isNotEmpty() && !isSingleLink(subj) -> subj
            isSingleLink(body) -> domainOf(body)?.let { "Link dari $it" } ?: "Link"
            body.isNotEmpty() -> firstLine(body)
            imageCount > 1 -> "$imageCount foto"
            imageCount == 1 -> "Foto"
            else -> "Catatan baru"
        }.let { shorten(it) }
        // Judul dari baris pertama teks tidak diulang di isi bila teksnya cuma satu baris pendek.
        val content = when {
            body.isEmpty() -> ""
            subj.isEmpty() && !isSingleLink(body) && !body.contains('\n') && body.length <= TITLE_LENGTH -> ""
            subj.isNotEmpty() && body.startsWith(subj) && body.length > subj.length -> body
            else -> body
        }
        return Draft(title, content)
    }

    private fun firstLine(text: String): String =
        text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()

    private fun shorten(text: String): String {
        val t = text.trim()
        if (t.length <= TITLE_LENGTH) return t
        val cut = t.take(TITLE_LENGTH)
        val space = cut.lastIndexOf(' ')
        return (if (space > TITLE_LENGTH / 2) cut.substring(0, space) else cut).trimEnd(',', '.', ' ', '-') + "…"
    }
}
