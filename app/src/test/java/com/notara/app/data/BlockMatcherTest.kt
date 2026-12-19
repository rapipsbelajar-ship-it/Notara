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
