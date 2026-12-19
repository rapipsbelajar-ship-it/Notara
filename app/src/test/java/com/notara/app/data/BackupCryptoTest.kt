package com.notara.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {

    private val iterations = 2_000 // cepat untuk tes; aplikasi memakai ITERATIONS

    @Test
    fun roundTripWithPasswordAndSavedKey() {
        val plain = """{"app":"Notara","notes":[{"title":"Rahasia"}]}""".repeat(50).toByteArray()
        val salt = BackupCrypto.newSalt()
        val key = BackupCrypto.deriveKey("kopi-susu-123", salt, iterations)
        val file = BackupCrypto.encrypt(plain, key, salt, iterations)

        assertTrue(BackupCrypto.isEncryptedBackup(file))
        assertFalse(String(file, Charsets.ISO_8859_1).contains("Rahasia"))
        assertArrayEquals(plain, BackupCrypto.decrypt(file, "kopi-susu-123"))
        assertArrayEquals(plain, BackupCrypto.decryptWithKey(file, key))
        assertEquals(iterations, BackupCrypto.readHeader(file).iterations)
        assertArrayEquals(salt, BackupCrypto.readHeader(file).salt)
    }

    @Test
    fun wrongPasswordIsDetected() {
        val salt = BackupCrypto.newSalt()
        val file = BackupCrypto.encrypt("isi".toByteArray(), BackupCrypto.deriveKey("benar", salt, iterations), salt, iterations)
        try {
            BackupCrypto.decrypt(file, "salah")
            fail("harus gagal")
        } catch (e: BackupCrypto.WrongPasswordException) {
        }
    }

    @Test
    fun tamperedFileIsRejected() {
        val salt = BackupCrypto.newSalt()
        val key = BackupCrypto.deriveKey("pw-123456", salt, iterations)
        val file = BackupCrypto.encrypt("isi penting".toByteArray(), key, salt, iterations)
        file[file.size - 5] = (file[file.size - 5].toInt() xor 1).toByte()
        try {
            BackupCrypto.decryptWithKey(file, key)
            fail("harus gagal")
        } catch (e: BackupCrypto.WrongPasswordException) {
        }
    }

    @Test
    fun plainJsonIsNotEncrypted() {
        assertFalse(BackupCrypto.isEncryptedBackup("{\"app\":\"Notara\"}".toByteArray()))
        assertFalse(BackupCrypto.isEncryptedBackup(ByteArray(0)))
    }
}
