package com.notara.app.cloud

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import kotlin.random.Random

/** v3.0: backup ke Drive diuji lewat HTTP sungguhan ke server tiruan, termasuk saat jaringannya bermasalah. */
class DriveApiTest {
    private val drive = FakeDrive()
    private val waits = mutableListOf<Long>()
    private var token = "baik"
    private val api = DriveApi(drive.base, chunk = DriveApi.GRAIN, pause = { waits += it }) { token }
    private val temp = File.createTempFile("backup", ".notara")
    private val out = File.createTempFile("unduh", ".notara")
    private fun fill(size: Int) = Random(7).nextBytes(size).also { temp.writeBytes(it) }

    @After fun done() { drive.close(); temp.delete(); out.delete() }

    @Test
    fun uploadsInChunksAndComesBackIdentical() {
        val bytes = fill(DriveApi.GRAIN * 3 + 1234)
        val steps = mutableListOf<Float>()
        val f = api.upload(temp, "Notara-1", mapOf("counts" to "12 catatan", "device" to "HP uji")) { steps += it }
        assertEquals(bytes.size.toLong(), f.size); assertEquals("12 catatan", f.counts); assertEquals("HP uji", f.device)
        assertTrue(f.createdAt > 0)
        assertEquals(4, drive.log.count { it.startsWith("PUT") }); assertEquals(1f, steps.last()); assertEquals(steps.sorted(), steps)
        api.download(f, out)
        assertArrayEquals(bytes, out.readBytes())
        assertEquals(listOf(f), api.list())
        assertEquals(CloudQuota(1000, 5000), api.quota())
    }

    @Test
    fun resumesAfterTheConnectionDrops() {
        val bytes = fill(DriveApi.GRAIN * 4)
        var dropped = 0
        drive.trouble = { m, _, _ -> if (m == "PUT" && dropped < 3 && drive.log.count { it.startsWith("PUT") } in 2..6 step 2) { dropped++; -1 } else 0 }
        val f = api.upload(temp, "Notara-2", emptyMap())
        assertTrue("sempat putus $dropped kali", dropped >= 2)
        assertArrayEquals(bytes, drive.files.single().bytes); assertEquals(bytes.size.toLong(), f.size)
        assertEquals("tidak mulai dari awal lagi", 1, drive.log.count { it.startsWith("POST") })
    }

    @Test
    fun believesTheServerAboutWhatArrived() {
        val bytes = fill(DriveApi.GRAIN * 2)
        drive.acceptOnly = 1000
        api.upload(temp, "Notara-3", emptyMap())
        assertArrayEquals(bytes, drive.files.single().bytes)
    }

    @Test
    fun busyServerIsRetriedWithLongerPauses() {
        fill(100)
        drive.trouble = { _, _, n -> if (n <= 2) 503 else 0 }
        api.upload(temp, "Notara-4", emptyMap())
        assertEquals(listOf(1000L, 2000L), waits)
    }

    @Test
    fun fullStorageAndExpiredLoginStopAtOnce() {
        fill(100)
        drive.trouble = { _, _, _ -> 403 }
        try { api.upload(temp, "x", emptyMap()); fail() } catch (e: DriveException) { assertEquals("storageQuotaExceeded", e.reason); assertFalse(e.temporary) }
        drive.trouble = { _, _, _ -> 0 }; token = "basi"
        try { api.list(); fail() } catch (e: DriveException) { assertTrue(e.expired) }
        assertEquals("tidak dicoba berulang", 0, waits.size)
    }

    @Test
    fun damagedUploadNeverReplacesTheGoodOnes() {
        fill(5000)
        drive.seed(6)
        drive.corrupt = true
        try { CloudFlow.run(api, temp, "Notara-rusak", emptyMap(), keep = 3); fail() } catch (e: IOException) { }
        assertEquals("yang rusak dibuang, enam yang lama utuh", (1..6).map { "lama$it" }, drive.files.map { it.id })
        drive.corrupt = false
        val f = CloudFlow.run(api, temp, "Notara-baik", emptyMap(), keep = 3)
        assertEquals("tiga versi terbaru", setOf(f.id, "lama6", "lama5"), drive.files.map { it.id }.toSet())
    }

    @Test
    fun offlineLeavesEverythingAlone() {
        fill(5000); drive.seed(2)
        drive.trouble = { _, _, _ -> -1 }
        try { CloudFlow.run(api, temp, "x", emptyMap(), keep = 1); fail() } catch (e: IOException) { }
        assertEquals(2, drive.files.size)
        // Sekecil apa pun batasnya, versi sebelumnya selalu disisakan satu.
        drive.trouble = { _, _, _ -> 0 }
        CloudFlow.run(api, temp, "y", emptyMap(), keep = 1)
        assertEquals(2, drive.files.size)
    }

    @Test
    fun brokenDownloadIsContinuedAndChecked() {
        val bytes = fill(DriveApi.GRAIN)
        val f = api.upload(temp, "Notara-5", emptyMap())
        out.writeBytes(ByteArray(0))
        api.download(f, out)
        assertArrayEquals(bytes, out.readBytes())
        try { api.download(f.copy(md5 = "00"), out); fail() } catch (e: IOException) { }
        assertFalse("unduhan yang tidak cocok tidak ditinggalkan", out.exists())
    }
}
