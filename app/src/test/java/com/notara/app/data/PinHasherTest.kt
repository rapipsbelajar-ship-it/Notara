package com.notara.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    @Test
    fun pbkdf2MatchesKnownVectors() {
        // Vektor uji PBKDF2-HMAC-SHA256 yang beredar luas (password/salt).
        val salt = "salt".toByteArray()
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            hex(PinHasher.pbkdf2("password", salt, iterations = 1, keyLengthBytes = 32))
        )
        assertEquals(
            "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
            hex(PinHasher.pbkdf2("password", salt, iterations = 2, keyLengthBytes = 32))
        )
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            hex(PinHasher.pbkdf2("password", salt, iterations = 4096, keyLengthBytes = 32))
        )
    }

    @Test
    fun pbkdf2SupportsMultipleBlocks() {
        val out = PinHasher.pbkdf2("passwordPASSWORDpassword", "saltSALTsaltSALTsaltSALTsaltSALTsalt".toByteArray(), 4096, 40)
        assertEquals(
            "348c89dbcbd32b2f32d814b8116e84cf2b17347ebc1800181c4e2a1fb8dd53e1c635518c7dac47e9",
            hex(out)
        )
    }

    @Test
    fun matchesIsExactComparison() {
        val a = PinHasher.pbkdf2("1234", byteArrayOf(1, 2, 3), 10)
        val b = PinHasher.pbkdf2("1234", byteArrayOf(1, 2, 3), 10)
        val c = PinHasher.pbkdf2("1235", byteArrayOf(1, 2, 3), 10)
        assertArrayEquals(a, b)
        assertTrue(PinHasher.matches(a, b))
        assertFalse(PinHasher.matches(a, c))
    }
}
