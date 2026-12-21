package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockMatcherTest {

    private val m = BlockMatcher(BlockMatcher.DefaultDomains + setOf("contohdewasa.net"))

    @Test
    fun blocksListedDomainsAndSubdomains() {
        assertTrue(m.isBlockedHost("pornhub.com"))
        assertTrue(m.isBlockedHost("www.xvideos.com"))
        assertTrue(m.isBlockedHost("id.m.contohdewasa.net"))
        assertTrue(m.isBlockedHost("https://xhamster.com/videos/abc"))
        assertTrue(m.isBlockedHost("situs-hentai-baru.org")) // potongan nama
        assertTrue(m.isBlockedHost("xxx.example.com")) // label utuh
    }

    @Test
    fun allowsNormalSites() {
        listOf("google.com", "youtube.com", "wikipedia.org", "essex.ac.uk", "sussex.ac.uk", "brainly.co.id", "ruangguru.com", "java.com")
            .forEach { assertFalse(it, m.isBlockedHost(it)) }
    }

    @Test
    fun urlBarAndSearchText() {
        assertTrue(m.isBlockedText("m.pornhub.com/view_video.php?x=1"))
        assertTrue(m.isBlockedText("https://www.google.com/search?q=video+bokep+indo"))
        assertTrue(m.isBlockedText("cari BOKEP terbaru"))
        assertTrue(m.isBlockedText("video dewasa"))
        assertTrue(m.isBlockedText("buka xnxx.com sekarang"))
        assertFalse(m.isBlockedText("rumus luas lingkaran"))
        assertFalse(m.isBlockedText("bakteri e coli"))
        assertFalse(m.isBlockedText("https://www.google.com/search?q=sejarah+essex"))
        assertFalse(m.isBlockedText(""))
    }

    @Test
    fun safeDomainsNeverBlockedByList() {
        val bad = BlockMatcher(setOf("reddit.com", "x.com", "contohdewasa.net"))
        assertFalse(bad.isBlockedHost("www.reddit.com"))
        assertFalse(bad.isBlockedHost("x.com"))
        assertTrue(bad.isBlockedHost("contohdewasa.net"))
    }

    @Test
    fun parsesHostsAndPlainLists() {
        val set = mutableSetOf<String>()
        BlockMatcher.parseList(
            """
            # komentar
            0.0.0.0 satu.example
            127.0.0.1 www.dua.example # di belakang
            tiga.example
            0.0.0.0 localhost
            bukan-domain
            """.trimIndent(),
            set
        )
        assertEquals(setOf("satu.example", "dua.example", "tiga.example"), set)
    }
}

/** v2.4: pelesetan, isi layar, aplikasi dewasa, dan daftar hash. */
class BlockMatcher24Test {

    private val m = BlockMatcher(BlockMatcher.DefaultDomains)

    @Test
    fun obfuscatedSearches() {
        listOf("b0k3p indo", "p o r n", "b.o.k.e.p", "pooorrrn", "x n x x", "https://www.google.com/search?q=b%6Fkep",
            "tobrut viral", "p0rnhub.com", "dood.la/e/abc", "ngent0t").forEach { assertTrue(it, m.isBlockedText(it)) }
        listOf("top ornament", "jadwal kereta 4 5 6", "kontrol diri", "jeruk 3 kg", "jerome.com", "bakteri e coli")
            .forEach { assertFalse(it, m.isBlockedText(it)) }
    }

    @Test
    fun screenNeedsMoreThanOneMention() {
        assertTrue(m.screenHit(listOf("Free Porn Videos - XXX Sex Movies")) != null)
        assertTrue(m.screenHit(listOf("BOKEP INDO VIRAL", "bokep terbaru")) != null)
        assertTrue(m.screenHit(listOf("lihat di xvideos.com")) != null)
        assertTrue(m.screenHit(listOf("Pendidikan seks untuk remaja", "seks aman", "seks", "seks")) == null)
        assertTrue(m.screenHit(listOf("UU Pornografi disahkan", "pornografi dilarang")) == null)
        assertTrue(m.screenHit(listOf("Cewek viral hot panas")) == null)
    }

    @Test
    fun adultApps() {
        assertTrue(m.appHit("com.xnxx.videos", "Video") != null)
        assertTrue(m.appHit("com.example.player", "Simontok VPN") != null)
        assertTrue(m.appHit("com.whatsapp", "WhatsApp") == null)
        assertTrue(m.appHit("com.example.notes", "Notara") == null)
    }

    @Test
    fun hashedListMatchesBuildScript() {
        // Nilai sama dengan fnv64() di .github/scripts/blocklist.py.
        assertEquals(-5518577871501868968L, BlockMatcher.fnv64("pornhub.com"))
        val hashes = listOf("situs-rahasia.example", "lain.example").map(BlockMatcher::fnv64).sorted().toLongArray()
        val bytes = java.io.ByteArrayOutputStream().also { bos ->
            java.io.DataOutputStream(bos).use { out ->
                out.write("NTB1".toByteArray()); out.writeInt(hashes.size); hashes.forEach(out::writeLong)
            }
        }.toByteArray()
        val loaded = BlockMatcher.readHashed(bytes.inputStream())
        val hm = BlockMatcher(emptySet(), hashedDomains = loaded)
        assertTrue(hm.isBlockedHost("www.situs-rahasia.example"))
        assertTrue(hm.isBlockedHost("video.situs-rahasia.example"))
        assertFalse(hm.isBlockedHost("situs-biasa.example"))
    }
}
