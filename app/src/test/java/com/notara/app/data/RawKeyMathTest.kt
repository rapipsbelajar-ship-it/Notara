package com.notara.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Kunci jadi harus persis sama dengan PBKDF2-HMAC-SHA512 yang dipakai SQLCipher 4. */
class RawKeyMathTest {
    private val phrase = "0123456789abcdef".repeat(4)

    private fun reference(salt: ByteArray, rounds: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512").generateSecret(PBEKeySpec(phrase.toCharArray(), salt, rounds, 256)).encoded

    @Test
    fun samaDenganHitunganBakuDiJava() {
        for (seed in 0..4) {
            val salt = ByteArray(16) { (it * 37 + seed * 91).toByte() }
            for (rounds in listOf(1, 2, 1000)) assertArrayEquals(reference(salt, rounds), RawKeyMath.derive(phrase.toByteArray(), salt, rounds))
        }
        val salt = ByteArray(16) { (200 - it).toByte() }
        assertArrayEquals(reference(salt, RawKeyMath.ROUNDS), RawKeyMath.derive(phrase.toByteArray(), salt))
    }

    @Test
    fun ditulisSebagaiKunciJadi() {
        val key = ByteArray(32) { (it * 8).toByte() }
        val text = String(RawKeyMath.literal(key), Charsets.US_ASCII)
        assertEquals(67, text.length)
        assertEquals("x'0008101820283038404850586068707880889098a0a8b0b8c0c8d0d8e0e8f0f8'", text)
    }
}
