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
    private val hostKeywords: List<String> = DefaultHostKeywords,
    /**
     * v2.4: daftar domain besar dalam bentuk hash 64-bit (FNV-1a, terurut), dibuat saat
     * build dari beberapa daftar publik. Hemat memori dibanding ratusan ribu String.
     */
    private val hashedDomains: LongArray = LongArray(0)
) {

    /** v2.4: alasan sesuatu diblokir (ditampilkan di layar blokir dan riwayat). */
    data class Hit(val kind: String, val term: String) {
        fun describe(): String = when (kind) {
            KIND_DOMAIN -> "situs $term ada di daftar blokir"
            KIND_HOST_WORD -> "alamat situs mengandung \"$term\""
            KIND_WORD -> "kata \"$term\""
            KIND_SCREEN -> "isi layar: $term"
            KIND_APP -> "aplikasi dewasa ($term)"
            else -> term
        }
    }

    /** True bila [host] (atau domain induknya) diblokir. */
    fun isBlockedHost(host: String?): Boolean = hostHit(host) != null

    /** Alasan [host] diblokir, atau null. */
    fun hostHit(host: String?): Hit? {
        val h = normalizeHost(host) ?: return null
        // Situs umum tidak pernah diblokir lewat daftar (mis. bila daftar unduhan keliru).
        if (isSafe(h)) return null
        var current = h
        while (true) {
            if (current in domains || inHashed(current)) return Hit(KIND_DOMAIN, current)
            val dot = current.indexOf('.')
            if (dot < 0 || dot == current.length - 1) break
            current = current.substring(dot + 1)
        }
        val labels = h.split('.')
        labels.firstOrNull { it in HostLabelWords }?.let { return Hit(KIND_HOST_WORD, it) }
        // Pelesetan angka di nama domain (p0rnhub, b0kep): cek juga versi yang dinormalkan.
        val plain = deobfuscate(h)
        return (hostKeywords.firstOrNull { h.contains(it) } ?: hostKeywords.firstOrNull { plain.contains(it) })
            ?.let { Hit(KIND_HOST_WORD, it) }
    }

    private fun inHashed(host: String): Boolean =
        hashedDomains.isNotEmpty() && java.util.Arrays.binarySearch(hashedDomains, fnv64(host)) >= 0

    /**
     * True bila [text] (isi kolom alamat atau kolom cari) mengarah ke konten dewasa:
     * berisi alamat situs yang diblokir, atau kata pencarian yang diblokir.
     */
    fun isBlockedText(text: CharSequence?): Boolean = textHit(text) != null

    /**
     * Alasan [text] (kolom alamat / kolom cari) diblokir, atau null.
     * v2.4: juga mengenali pelesetan (b0kep, p.o.r.n, pooorn, x n x x) dan isi kueri
     * pencarian di alamat (q=, query=, search=, p=, text=).
     */
    fun textHit(text: CharSequence?): Hit? {
        if (text.isNullOrBlank()) return null
        val raw = text.toString().take(2_000)
        val lower = raw.lowercase()
        // Alamat di kolom URL ("pornhub.com/...", "https://m.xvideos.com").
        hostOf(lower)?.let { h -> hostHit(h)?.let { return it } }
        // Alamat situs yang tertulis di tengah kalimat.
        UrlLike.findAll(lower).forEach { m -> hostHit(m.value)?.let { return it } }
        // Kueri pencarian di alamat ("q=video+b%6Fkep") ikut dibaca.
        val decoded = runCatching { java.net.URLDecoder.decode(lower, "UTF-8") }.getOrDefault(lower)
        return wordHit(decoded)
    }

    /** Kata/frasa terlarang di teks bebas (setelah pelesetan dinormalkan). */
    private fun wordHit(lower: String): Hit? {
        for (variant in listOf(lower, deobfuscate(lower)).distinct()) {
            val tokens = mergeSpelled(variant.split(NonWord).filter { it.isNotEmpty() })
            tokens.firstOrNull { it in words }?.let { return Hit(KIND_WORD, it) }
            tokens.firstNotNullOfOrNull { t ->
                val squeezed = squeeze(t)
                StrongStems.firstOrNull { stem -> t.contains(stem) || squeezed.contains(squeeze(stem)) }
            }?.let { return Hit(KIND_WORD, it) }
            val joined = tokens.joinToString(" ")
            words.firstOrNull { it.contains(' ') && joined.contains(it) }?.let { return Hit(KIND_WORD, it) }
        }
        return null
    }

    /**
     * v2.4: cek isi layar (judul halaman, teks di aplikasi). Lebih longgar dari kolom cari
     * supaya artikel kesehatan/berita tidak ikut terblokir: butuh skor >= [SCREEN_THRESHOLD]
     * (kata kuat = 2, kata biasa = 1), atau alamat situs terlarang yang tertulis di layar.
     */
    fun screenHit(texts: List<CharSequence>): Hit? {
        var score = 0
        val seen = LinkedHashMap<String, Int>()
        for (t in texts) {
            if (t.isBlank()) continue
            val lower = t.toString().lowercase().take(400)
            UrlLike.findAll(lower).forEach { m ->
                if (m.value.length > 4) hostHit(m.value)?.takeIf { it.kind == KIND_DOMAIN }?.let { return Hit(KIND_SCREEN, "alamat ${it.term}") }
            }
            val tokens = mergeSpelled(deobfuscate(lower).split(NonWord).filter { it.isNotEmpty() })
            for (tok in tokens) {
                if (tok in ScreenNeutral) continue
                val strong = StrongStems.firstOrNull { tok.contains(it) }
                val points = when {
                    strong != null -> 2
                    tok in ScreenWords -> 1
                    else -> 0
                }
                if (points > 0) {
                    val key = strong ?: tok
                    val n = (seen[key] ?: 0) + 1
                    seen[key] = n
                    // Satu kata dihitung paling banyak 2 kali (artikel yang menyebut "seks" 5 kali tidak diblokir).
                    if (n <= 2) score += points
                }
            }
            if (score >= SCREEN_THRESHOLD) break
        }
        if (score < SCREEN_THRESHOLD) return null
        return Hit(KIND_SCREEN, seen.entries.sortedByDescending { it.value }.take(3).joinToString(", ") { "${it.key} (${it.value}x)" })
    }

    /** v2.4: aplikasi yang jelas aplikasi dewasa dari nama paket / namanya. */
    fun appHit(packageName: String, label: String?): Hit? {
        val pkg = packageName.lowercase()
        val name = label.orEmpty().lowercase()
        AppKeywords.firstOrNull { pkg.contains(it) }?.let { return Hit(KIND_APP, it) }
        val tokens = mergeSpelled(deobfuscate(name).split(NonWord).filter { it.isNotEmpty() })
        tokens.firstOrNull { t -> AppKeywords.any { t.contains(it) } }?.let { return Hit(KIND_APP, it) }
        if (name.contains("18+") || name.contains("21+")) return Hit(KIND_APP, "18+")
        return null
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
        const val KIND_DOMAIN = "domain"
        const val KIND_HOST_WORD = "host"
        const val KIND_WORD = "word"
        const val KIND_SCREEN = "screen"
        const val KIND_APP = "app"
        const val SCREEN_THRESHOLD = 4

        /** FNV-1a 64-bit dari teks UTF-8 (sama dengan skrip pembuat daftar di CI). */
        fun fnv64(text: String): Long {
            var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
            for (b in text.toByteArray(Charsets.UTF_8)) {
                hash = hash xor (b.toLong() and 0xff)
                hash *= 0x100000001b3L
            }
            return hash
        }

        /** Baca berkas hash domain (format "NTB1" + jumlah + hash big-endian terurut). */
        fun readHashed(input: java.io.InputStream): LongArray {
            val data = java.io.DataInputStream(java.io.BufferedInputStream(input, 64 * 1024))
            val magic = ByteArray(4)
            data.readFully(magic)
            require(String(magic, Charsets.US_ASCII) == "NTB1") { "Format daftar blokir tidak dikenal" }
            val count = data.readInt()
            require(count in 0..5_000_000) { "Jumlah daftar blokir tidak wajar" }
            val out = LongArray(count)
            for (i in 0 until count) out[i] = data.readLong()
            // Jaga-jaga: binarySearch butuh urutan naik.
            for (i in 1 until count) if (out[i - 1] > out[i]) { java.util.Arrays.sort(out); break }
            return out
        }

        /**
         * Normalkan pelesetan umum: angka/simbol jadi huruf (b0k3p -> bokep, pr0n, $ex),
         * huruf beraksen jadi biasa, karakter tak terlihat dibuang.
         */
        fun deobfuscate(text: String): String {
            val sb = StringBuilder(text.length)
            for (ch in java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFKD)) {
                when (ch) {
                    '0' -> sb.append('o'); '1', '!', '|' -> sb.append('i'); '3' -> sb.append('e')
                    '4', '@' -> sb.append('a'); '5', '$' -> sb.append('s'); '7' -> sb.append('t')
                    '\u200b', '\u200c', '\u200d', '\u2060', '\ufeff', '\u00ad' -> Unit
                    else -> if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) sb.append(ch)
                }
            }
            return sb.toString()
        }

        /** Gabungkan huruf yang dieja terpisah: "p o r n" / "b.o.k.e.p" -> "porn" / "bokep". */
        fun mergeSpelled(tokens: List<String>): List<String> {
            if (tokens.none { it.length == 1 }) return tokens
            val out = ArrayList<String>(tokens.size)
            val run = StringBuilder()
            for (t in tokens) {
                if (t.length == 1) run.append(t) else {
                    if (run.length >= 3) out += run.toString() else run.forEach { out += it.toString() }
                    run.setLength(0)
                    out += t
                }
            }
            if (run.length >= 3) out += run.toString() else run.forEach { out += it.toString() }
            return out
        }

        /** Huruf berulang dirapatkan: "pooornnn" -> "porn". */
        fun squeeze(token: String): String {
            val sb = StringBuilder(token.length)
            for (ch in token) if (sb.isEmpty() || sb[sb.length - 1] != ch) sb.append(ch)
            return sb.toString()
        }

        /** Potongan kata yang hampir pasti konten dewasa (dicek di dalam kata, termasuk pelesetan). */
        val StrongStems = listOf(
            "porn", "bokep", "xvideo", "xnxx", "xhamster", "hentai", "ngentot", "ngentod", "kontol", "memek",
            "colmek", "jilmek", "brazzers", "onlyfans", "pornhub", "redtube", "youporn", "spankbang", "chaturbate",
            "stripchat", "nhentai", "rule34", "javhd", "missav", "simontok", "jilboobs", "tobrut", "toket", "pepek",
            "ngewe", "ewean", "sepong", "nyepong", "ngecrot", "blowjob", "cumshot", "gangbang", "creampie", "camgirl"
        )

        /** Kata di layar yang hanya dihitung 1 poin (ambigu sendirian). */
        private val ScreenWords = setOf(
            "sex", "seks", "sexy", "seksi", "xxx", "nude", "nudes", "naked", "nsfw", "bugil", "telanjang", "mesum",
            "cabul", "syur", "sange", "horny", "milf", "boobs", "tits", "pussy", "erotic", "erotis", "ecchi",
            "lendir", "binal", "vcs", "crot", "ngocok"
        )

        /** Kata yang mirip tapi wajar di layar (berita/edukasi) dan tidak dihitung. */
        private val ScreenNeutral = setOf("pornografi", "pornography", "antipornografi", "pornographic")

        /** Potongan nama paket / nama aplikasi yang jelas aplikasi dewasa. */
        val AppKeywords = listOf(
            "porn", "xnxx", "xvideo", "xhamster", "hentai", "bokep", "simontok", "nsfw", "brazzers", "onlyfans",
            "chaturbate", "stripchat", "bongacams", "nhentai", "rule34", "javhd", "missav", "jilboobs"
        )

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
            "chaturbate", "stripchat", "livejasmin", "bongacams", "javhd", "missav", "rule34",
            // v2.4
            "nhentai", "fapello", "sxyprn", "tnaflix", "jilboobs", "bokepindo", "simontok", "ngentot", "colmek",
            "spankwire", "sexvid", "xxxindo", "indoxxx", "javlibrary", "supjav", "hentaihaven", "fansly", "manyvids",
            "camsoda"
        )

        /** Kata pencarian yang diblokir (dicocokkan per kata utuh). */
        val DefaultWords = setOf(
            "porn", "porno", "pornografi", "pornhub", "xvideos", "xvideo", "xnxx", "xhamster", "redtube",
            "youporn", "spankbang", "xxx", "nsfw", "hentai", "rule34", "nude", "nudes", "naked",
            "bokep", "bokepindo", "bugil", "telanjang", "ngentot", "ngewe", "memek", "kontol", "colmek",
            "sange", "jav", "onlyfans", "chaturbate", "stripchat", "camgirl", "sex", "seks",
            "sexy video", "video dewasa", "film dewasa", "video bokep", "cewek bugil", "foto bugil",
            // v2.4: pelesetan & bahasa gaul yang sering lolos
            "toket", "tobrut", "pepek", "ngocok", "crot", "ngecrot", "mesum", "cabul", "syur", "entot", "ngentod",
            "ewean", "sepong", "nyepong", "jilboobs", "jilmek", "jilbob", "simontok", "bokepsin", "bokeh full",
            "boobs", "tits", "pussy", "blowjob", "cumshot", "milf", "gangbang", "creampie", "fap",
            "erotic", "erotis", "ecchi", "r34", "nhentai", "hanime", "javhd", "missav", "fansly", "camgirls",
            "sexcam", "nsfw reddit", "onlyfans leak", "leaked nudes", "nude pics", "naked girls", "hot girls nude",
            "link bokep", "grup bokep", "grup telegram bokep", "video syur", "video mesum", "video panas",
            "abg mesum", "tante girang", "open bo", "open vcs", "jasa vcs", "vcs bayar", "video viral 18",
            "viral 18", "18 plus", "bokep viral", "bokep indo", "bokep jepang", "bokep barat", "doodstream",
            "videy", "dood bokep", "colmek viral", "ngewe viral"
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
            "xxxindo.com", "videobokep.com", "bokep.com", "doujins.com", "multporn.net", "yandere.re",
            // v2.4: tambahan (situs video & gambar dewasa, situs penyimpan video bokep yang sering dibagikan)
            "hanime1.me", "hentaigasm.com", "nhentai.to", "nhentai.xxx", "pururin.to", "hitomi.la", "imhentai.xxx",
            "hentaifox.com", "hentaiera.com", "asmhentai.com", "rule34video.com", "rule34.us", "realbooru.com",
            "danbooru.donmai.us", "sankakucomplex.com", "chan.sankakucomplex.com", "xbooru.com", "paheal.net",
            "thisvid.com", "pornoxo.com", "pornhd.com", "porndoe.com", "xozilla.com", "fuxnxx.com", "xnxx.health",
            "xvideos.red", "xvideos-ar.com", "xnxx2.com", "xnxx3.com", "xhamster.one", "xhamster18.desi",
            "xhaccess.com", "xhopen.com", "pornhub.net", "pornhubselect.com", "youjizz.sex", "tube8.es",
            "ixxx.ws", "porntop.com", "porngem.com", "porn4days.biz", "porntrex.to", "pornobae.com", "sexu.com",
            "sex3.com", "sexvid.pro", "anyporn.com", "pornwhite.com", "fullporner.com", "letsjerk.tv", "noodlemagazine.com",
            "spankbang.party", "camwhores.tv", "camwhoresbay.com", "recurbate.com", "stripchat.global",
            "cam4.co.id", "livejasmin.tv", "jerkmate.com", "bongacams.org", "flirt4free.com", "imlive.com",
            "javtiful.com", "javct.net", "javhub.net", "javfree.me", "javbangers.com", "javplayer.org",
            "javynow.com", "javseen.tv", "njav.tv", "missav.ai", "missav123.com", "123av.com", "fc2ppv.stream",
            "dood.la", "dood.wf", "dood.so", "dood.pm", "dood.re", "dood.yt", "dood.to", "dood.watch", "dood.cx",
            "doodstream.com", "doodstream.co", "ds2play.com", "ds2video.com", "d0o0d.com", "d000d.com", "dooood.com",
            "do0od.com", "videy.co", "videy.net", "bokepindo.net", "bokepindo.top", "bokepviral.com", "bokep.wiki",
            "bokepsin.net", "bokepsin.co", "bokepjepang.com", "bokepterbaru.com", "bokep.me", "bokepdo.com",
            "bokep17.com", "colmek.com", "indoxxi.porn", "nontonbokep.com", "simontok.cc", "simontok.app",
            "jilboobs.com", "gudangbokep.com", "bokepcrot.com", "xxxid.org", "indo18.net", "ometv.porn"
        )
    }
}
