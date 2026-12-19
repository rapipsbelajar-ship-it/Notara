package com.notara.app.data

/**
 * v2.1: pencocok alamat situs & kata pencarian untuk pemblokir konten dewasa.
 * Semuanya jalan di HP; tidak ada daftar yang dikirim/diambil dari server.
 * Logika murni (tanpa Android) supaya bisa diuji unit test.
 */
class BlockMatcher(
    /** Domain yang diblokir (huruf kecil, tanpa "www."). Subdomainnya ikut terblokir. */
    private val domains: Set<String>,
    /** Kata/frasa pencarian yang diblokir (huruf kecil). */
    private val words: Set<String> = DefaultWords,
    /** Potongan yang bila muncul di nama domain langsung diblokir. */
    private val hostKeywords: List<String> = DefaultHostKeywords
) {

    /** True bila [host] (atau domain induknya) diblokir. */
    fun isBlockedHost(host: String?): Boolean {
        val h = normalizeHost(host) ?: return false
        // Situs umum tidak pernah diblokir lewat daftar (mis. bila daftar unduhan keliru).
        if (isSafe(h)) return false
        var current = h
        while (true) {
            if (current in domains) return true
            val dot = current.indexOf('.')
            if (dot < 0 || dot == current.length - 1) break
            current = current.substring(dot + 1)
        }
        val labels = h.split('.')
        if (labels.any { it in HostLabelWords }) return true
        return hostKeywords.any { h.contains(it) }
    }

    /**
     * True bila [text] (isi kolom alamat atau kolom cari) mengarah ke konten dewasa:
     * berisi alamat situs yang diblokir, atau kata pencarian yang diblokir.
     */
    fun isBlockedText(text: CharSequence?): Boolean {
        if (text.isNullOrBlank()) return false
        val lower = text.toString().lowercase().take(2_000)
        // Alamat di kolom URL ("pornhub.com/...", "https://m.xvideos.com").
        hostOf(lower)?.let { if (isBlockedHost(it)) return true }
        // Alamat situs yang tertulis di tengah kalimat.
        UrlLike.findAll(lower).forEach { if (isBlockedHost(it.value)) return true }
        // Kata pencarian: dicocokkan per kata utuh, dan frasa sebagai potongan.
        val tokens = lower.split(NonWord).filter { it.isNotEmpty() }
        if (tokens.any { it in words }) return true
        val joined = tokens.joinToString(" ")
        return words.any { it.contains(' ') && joined.contains(it) }
    }

    private fun isSafe(host: String): Boolean {
        var current = host
        while (true) {
            if (current in SafeDomains) return true
            val dot = current.indexOf('.')
            if (dot < 0 || dot == current.length - 1) return false
            current = current.substring(dot + 1)
        }
    }

    companion object {
        /** Situs umum yang tidak boleh ikut terblokir karena daftar domain. */
        val SafeDomains = setOf(
            "google.com", "google.co.id", "googleapis.com", "gstatic.com", "youtube.com", "googlevideo.com",
            "wikipedia.org", "wikimedia.org", "reddit.com", "redd.it", "x.com", "twitter.com", "instagram.com",
            "facebook.com", "fbcdn.net", "tiktok.com", "whatsapp.com", "whatsapp.net", "telegram.org", "t.me",
            "discord.com", "github.com", "microsoft.com", "bing.com", "apple.com", "amazon.com", "cloudflare.com",
            "brainly.co.id", "ruangguru.com", "zenius.net", "quipper.com", "kompas.com", "detik.com",
            "tokopedia.com", "shopee.co.id", "gojek.com", "grab.com", "duckduckgo.com", "yahoo.com", "spotify.com"
        )

        private val NonWord = Regex("[^\\p{L}\\p{N}]+")
        private val UrlLike = Regex("[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}")

        /** Ambil host dari teks kolom alamat bila bentuknya seperti alamat situs. */
        fun hostOf(text: String): String? {
            var t = text.trim().lowercase()
            if (t.isEmpty() || t.contains(' ')) return null
            t = t.substringAfter("://")
            t = t.substringBefore('/').substringBefore('?').substringBefore('#')
            t = t.substringAfterLast('@').substringBefore(':')
            return if (t.contains('.') && UrlLike.matches(t)) t else null
        }

        fun normalizeHost(host: String?): String? {
            if (host.isNullOrBlank()) return null
            val h = (hostOf(host) ?: host.trim().lowercase()).trimEnd('.')
            val noWww = h.removePrefix("www.").removePrefix("m.")
            return noWww.ifEmpty { null }
        }

        /** Baca daftar domain dari teks: satu domain per baris, atau format hosts ("0.0.0.0 domain"). */
        fun parseList(text: String, into: MutableSet<String>) {
            text.lineSequence().forEach { raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEach
                val parts = line.split(Regex("\\s+"))
                val candidate = if (parts.size >= 2 && (parts[0] == "0.0.0.0" || parts[0] == "127.0.0.1")) parts[1] else parts[0]
                val host = normalizeHost(candidate) ?: return@forEach
                if (host == "localhost" || !host.contains('.')) return@forEach
                if (host.length > 253) return@forEach
                into += host
            }
        }

        /** Label domain utuh yang langsung diblokir (mis. "sex.com", "xxx.domain"). */
        val HostLabelWords = setOf("sex", "porn", "porno", "xxx", "bokep", "hentai", "nsfw", "jav", "18plus")

        /** Potongan nama domain yang hampir pasti situs dewasa. */
        val DefaultHostKeywords = listOf(
            "porn", "xvideo", "xnxx", "xhamster", "hentai", "bokep", "redtube", "youjizz",
            "spankbang", "sexcam", "camgirl", "xxxvideo", "nudevista", "brazzers", "onlyfans",
            "chaturbate", "stripchat", "livejasmin", "bongacams", "javhd", "missav", "rule34"
        )

        /** Kata pencarian yang diblokir (dicocokkan per kata utuh). */
        val DefaultWords = setOf(
            "porn", "porno", "pornografi", "pornhub", "xvideos", "xvideo", "xnxx", "xhamster", "redtube",
            "youporn", "spankbang", "xxx", "nsfw", "hentai", "rule34", "nude", "nudes", "naked",
            "bokep", "bokepindo", "bugil", "telanjang", "ngentot", "ngewe", "memek", "kontol", "colmek",
            "sange", "jav", "onlyfans", "chaturbate", "stripchat", "camgirl", "sex", "seks",
            "sexy video", "video dewasa", "film dewasa", "video bokep", "cewek bugil", "foto bugil"
        )

        /** Daftar situs dewasa besar bawaan (dilengkapi daftar di aset bila ada). */
        val DefaultDomains = setOf(
            "pornhub.com", "pornhub.org", "pornhubpremium.com", "xvideos.com", "xvideos2.com", "xvideos.es",
            "xnxx.com", "xnxx.tv", "xhamster.com", "xhamster.desi", "xhamster2.com", "xhamsterlive.com",
            "redtube.com", "youporn.com", "tube8.com", "spankbang.com", "eporner.com", "txxx.com",
            "hclips.com", "porntrex.com", "youjizz.com", "tnaflix.com", "empflix.com", "drtuber.com",
            "sunporno.com", "4tube.com", "porntube.com", "fuq.com", "beeg.com", "motherless.com",
            "efukt.com", "hqporner.com", "daftsex.com", "porn.com", "porn300.com", "pornone.com",
            "pornhat.com", "xxxbunker.com", "thumbzilla.com", "nuvid.com", "vporn.com", "alohatube.com",
            "anysex.com", "ixxx.com", "pornmd.com", "upornia.com", "hdzog.com", "vjav.com", "javhd.com",
            "javlibrary.com", "javmost.com", "missav.com", "missav.ws", "jable.tv", "supjav.com",
            "91porn.com", "chaturbate.com", "stripchat.com", "bongacams.com", "livejasmin.com", "cam4.com",
            "myfreecams.com", "camsoda.com", "onlyfans.com", "fansly.com", "manyvids.com", "clips4sale.com",
            "brazzers.com", "realitykings.com", "bangbros.com", "naughtyamerica.com", "mofos.com",
            "digitalplayground.com", "kink.com", "nhentai.net", "hanime.tv", "e-hentai.org", "exhentai.org",
            "rule34.xxx", "rule34.paheal.net", "gelbooru.com", "hentai2read.com", "simply-hentai.com",
            "tsumino.com", "8muses.com", "luscious.net", "fapello.com", "erome.com", "sxyprn.com",
            "porndig.com", "pornerbros.com", "gotporn.com", "xtube.com", "keezmovies.com",
            "extremetube.com", "spankwire.com", "sex.com", "imagefap.com", "heavy-r.com", "pornpics.com",
            "pornzog.com", "porngo.com", "pornky.com", "fapster.xxx", "xmoviesforyou.com", "perfectgirls.net",
            "ok.xxx", "porn00.org", "watchmygf.me", "sexvid.xxx", "tube.xxx", "nudevista.com", "pornzone.com",
            "hentaihaven.xxx", "hentaimama.io", "hentaistream.com", "javfinder.la", "javguru.com",
            "jav.guru", "javdoe.to", "bokepindo.com", "bokepsin.com", "indo18.com", "simontok.com",
            "xxxindo.com", "videobokep.com", "bokep.com", "doujins.com", "multporn.net", "yandere.re"
        )
    }
}
