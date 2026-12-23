package com.notara.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Random
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class BackupCryptoTest {
    private val salt = BackupCrypto.newSalt()
    private val key = BackupCrypto.deriveKey("kopi-susu-123", salt, TEST_ITERATIONS)

    private fun seal(plain: ByteArray): ByteArray = ByteArrayOutputStream().also { o ->
        BackupCrypto.sealing(o, key, salt, TEST_ITERATIONS).use { it.write(plain) }
    }.toByteArray()

    private fun open(file: ByteArray, k: ByteArray? = key) =
        BackupCrypto.opening(ByteArrayInputStream(file)) { s, n -> assertArrayEquals(salt, s); assertEquals(TEST_ITERATIONS, n); k }?.readBytes()

    private fun bytes(n: Int) = ByteArray(n).also { Random(n.toLong()).nextBytes(it) }

    @Test
    fun everySizeAroundTheChunkEdgeRoundTrips() {
        for (n in listOf(0, 1, 15, 16, BackupCrypto.CHUNK - 1, BackupCrypto.CHUNK, BackupCrypto.CHUNK + 1, 2 * BackupCrypto.CHUNK, 200_001)) {
            val plain = bytes(n)
            assertArrayEquals("ukuran $n", plain, open(seal(plain)))
        }
        assertTrue(BackupCrypto.isEncryptedBackup(seal(bytes(5))))
        assertFalse(BackupCrypto.isEncryptedBackup("{\"app\":\"Notara\"}".toByteArray()))
        assertFalse(BackupCrypto.isEncryptedBackup(ByteArray(0)))
    }

    @Test
    fun wrongPasswordIsToldApartFromDamage() {
        val file = seal(bytes(150_000))
        val other = BackupCrypto.deriveKey("salah", salt, TEST_ITERATIONS)
        assertThrows(BackupCrypto.WrongPasswordException::class.java) { open(file, other) }
        assertNull(open(file, null))
        // Satu bit berubah di mana pun sesudah kepala file = rusak.
        for (at in listOf(60, 70_000, file.size - 1)) {
            val bad = file.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }
            assertThrows(BackupCrypto.DamagedException::class.java) { open(bad) }
        }
    }

    @Test
    fun truncatedOrReorderedChunksAreRejected() {
        val file = seal(bytes(3 * BackupCrypto.CHUNK))
        val head = file.size - (3 * (BackupCrypto.CHUNK + 16))
        val chunk = BackupCrypto.CHUNK + 16
        // Terpotong persis di batas potongan: tanpa penanda "terakhir" ini tidak akan ketahuan.
        assertThrows(BackupCrypto.DamagedException::class.java) { open(file.copyOf(head + 2 * chunk)) }
        assertThrows(BackupCrypto.DamagedException::class.java) { open(file.copyOf(head + chunk + 100)) }
        assertThrows(BackupCrypto.DamagedException::class.java) { open(file.copyOf(20)) }
        val swapped = file.copyOf()
        System.arraycopy(file, head, swapped, head + chunk, chunk)
        System.arraycopy(file, head + chunk, swapped, head, chunk)
        assertThrows(BackupCrypto.DamagedException::class.java) { open(swapped) }
    }

    @Test
    fun oldFilesStillOpen() {
        val json = """{"app":"Notara","notes":[{"title":"Rahasia"}]}""".repeat(9000)
        val file = oldSealed(json, "sandi-lama")
        fun openOld(f: ByteArray, pw: String) =
            BackupCrypto.opening(ByteArrayInputStream(f)) { s, n -> BackupCrypto.deriveKey(pw, s, n) }!!.readBytes()
        assertEquals(json, String(openOld(file, "sandi-lama")))
        assertThrows(BackupCrypto.WrongPasswordException::class.java) { openOld(file, "salah") }
        val bad = file.copyOf().also { it[it.size - 3] = (it[it.size - 3].toInt() xor 1).toByte() }
        assertThrows(java.io.IOException::class.java) { openOld(bad, "sandi-lama") }
    }

    @Test
    fun streamGcmMatchesTheStandard() {
        val iv = ByteArray(12) { it.toByte() }
        for (n in listOf(0, 1, 15, 16, 17, 31, 4096, 65_536, 65_537, 300_003)) for (aadSize in listOf(0, 5, 16, 41)) {
            val plain = bytes(n)
            val aad = bytes(aadSize)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            val sealed = cipher.doFinal(plain)
            assertArrayEquals("$n/$aadSize", plain, StreamGcm.decrypting(ByteArrayInputStream(sealed), key, iv, aad).readBytes())
        }
        // Arah sebaliknya: file yang ditulis bertahap terbuka dengan GCM biasa (jalur foto lama).
        val plain = bytes(200_005)
        val file = ByteArrayOutputStream().also { o -> StreamGcm.encrypting(o, key).use { s -> plain.toList().chunked(33_333).forEach { s.write(it.toByteArray()) } } }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, file, 0, 12))
        assertArrayEquals(plain, cipher.doFinal(file, 12, file.size - 12))
    }

    @Test
    fun damagedMediaFileIsNoticed() {
        val f = File.createTempFile("media", ".enc")
        try {
            f.outputStream().let { StreamGcm.encrypting(it, key) }.use { it.write(bytes(90_000)) }
            assertTrue(StreamGcm.verify(f, key))
            java.io.RandomAccessFile(f, "rw").use { it.seek(50_000); val b = it.read(); it.seek(50_000); it.write(b xor 4) }
            assertFalse(StreamGcm.verify(f, key))
            f.writeBytes(ByteArray(3))
            assertFalse(StreamGcm.verify(f, key))
        } finally {
            f.delete()
        }
    }
}
