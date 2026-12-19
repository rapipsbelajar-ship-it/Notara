package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareIntakeTest {
    @Test
    fun browserLinkUsesPageTitle() {
        val d = ShareIntake.draft("Resep Rendang Padang", "https://www.example.com/resep/rendang", 0)
        assertEquals("Resep Rendang Padang", d.title)
        assertEquals("https://www.example.com/resep/rendang", d.content)
    }

    @Test
    fun bareLinkUsesDomain() {
        val d = ShareIntake.draft(null, "https://www.youtube.com/watch?v=abc", 0)
        assertEquals("Link dari youtube.com", d.title)
        assertEquals("https://www.youtube.com/watch?v=abc", d.content)
    }

    @Test
    fun chatTextUsesFirstLine() {
        val d = ShareIntake.draft(null, "Alamat rumah Budi\nJl. Melati 5, Bogor\nPatokan: masjid", 0)
        assertEquals("Alamat rumah Budi", d.title)
        assertTrue(d.content.startsWith("Alamat rumah Budi\nJl. Melati"))
    }

    @Test
    fun shortSingleLineBecomesTitleOnly() {
        val d = ShareIntake.draft(null, "Beli kopi besok", 0)
        assertEquals("Beli kopi besok", d.title)
        assertEquals("", d.content)
    }

    @Test
    fun longFirstLineIsShortened() {
        val text = "Ini adalah kalimat yang sangat panjang sekali dan terus berlanjut tanpa henti sampai melebihi batas judul"
        val d = ShareIntake.draft(null, text, 0)
        assertTrue(d.title.endsWith("…"))
        assertTrue(d.title.length <= 61)
        assertEquals(text, d.content)
    }

    @Test
    fun photosOnly() {
        assertEquals("Foto", ShareIntake.draft(null, null, 1).title)
        assertEquals("3 foto", ShareIntake.draft("", "", 3).title)
    }

    @Test
    fun singleLinkDetection() {
        assertTrue(ShareIntake.isSingleLink("  http://a.id/x  "))
        assertFalse(ShareIntake.isSingleLink("lihat http://a.id/x"))
        assertEquals("a.id", ShareIntake.domainOf("http://WWW.A.ID:8080/x"))
    }
}
