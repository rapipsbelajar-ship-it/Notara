package com.notara.app.data

import com.notara.app.sync.HttpLite
import com.notara.app.sync.SyncAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncAuthTest {

    @Test
    fun correctCodeGivesTokenAndCodeIsSingleUse() {
        val auth = SyncAuth()
        val code = auth.code
        val result = auth.pair(code)
        assertTrue(result is SyncAuth.PairResult.Ok)
        assertTrue(auth.isValid((result as SyncAuth.PairResult.Ok).token))
        assertNotEquals(code, auth.code)
        assertFalse(auth.isValid("salah"))
        assertFalse(auth.isValid(null))
    }

    @Test
    fun fiveWrongAttemptsBlockAndRotate() {
        var now = 1_000L
        val auth = SyncAuth { now }
        val code = auth.code
        val wrong = if (code == "000000") "111111" else "000000"
        repeat(4) { assertEquals(SyncAuth.PairResult.Wrong, auth.pair(wrong)) }
        assertTrue(auth.pair(wrong) is SyncAuth.PairResult.Blocked)
        assertNotEquals(code, auth.code)
        assertTrue(auth.pair(auth.code) is SyncAuth.PairResult.Blocked)
        now += SyncAuth.BLOCK_MS + 1
        assertTrue(auth.pair(auth.code) is SyncAuth.PairResult.Ok)
    }

    @Test
    fun revokeClearsTokens() {
        val auth = SyncAuth()
        val token = (auth.pair(auth.code) as SyncAuth.PairResult.Ok).token
        auth.revokeAll()
        assertFalse(auth.isValid(token))
        assertEquals(0, auth.pairedCount())
    }

    @Test
    fun parsesHttpRequest() {
        val raw = "POST /api/notes?x=1&y=a%20b HTTP/1.1\r\nHost: 192.168.1.5:8686\r\nContent-Length: 5\r\n\r\nhalo!"
        val req = HttpLite.read(raw.byteInputStream())
        assertEquals("POST", req.method)
        assertEquals("/api/notes", req.path)
        assertEquals("a b", req.query["y"])
        assertEquals("192.168.1.5:8686", req.header("Host"))
        assertEquals("halo!", req.bodyText)
    }

    @Test(expected = HttpLite.BadRequest::class)
    fun rejectsPathTraversal() {
        HttpLite.read("GET /../etc HTTP/1.1\r\n\r\n".byteInputStream())
    }
}
