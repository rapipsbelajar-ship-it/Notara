package com.notara.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * v1.6: file backup terenkripsi (.ntbak) untuk backup otomatis.
 *
 * Isinya backup JSON biasa yang dikompres GZIP lalu dienkripsi AES-256-GCM.
 * Kuncinya diturunkan dari kata sandi backup dengan PBKDF2-HMAC-SHA256
 * ([ITERATIONS] putaran, salt acak), BUKAN dari kunci Keystore HP, jadi file
 * bisa dipulihkan di HP lain asal kata sandinya benar.
 *
 * Susunan file:
 *   "NTRBAK01" (8 byte) | putaran (int, 4 byte) | panjang salt (1 byte) | salt |
 *   IV (12 byte) | ciphertext + tag GCM 16 byte
 * Header (sampai IV) ikut diautentikasi sebagai AAD, jadi tidak bisa diubah diam-diam.
 */
object BackupCrypto {

    private val MAGIC = "NTRBAK01".toByteArray(Charsets.US_ASCII)
    const val ITERATIONS = 150_000
    const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    const val FILE_EXTENSION = "ntbak"

    class WrongPasswordException : Exception("Kata sandi backup salah atau file rusak")

    data class Header(val iterations: Int, val salt: ByteArray, val iv: ByteArray, val headerLength: Int)

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    /** Kunci 256-bit dari kata sandi (berat, ratusan ms: panggil dari thread latar). */
    fun deriveKey(password: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray =
        PinHasher.pbkdf2(password, salt, iterations, 32)

    fun isEncryptedBackup(bytes: ByteArray): Boolean =
        bytes.size > MAGIC.size && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    fun readHeader(bytes: ByteArray): Header {
        if (!isEncryptedBackup(bytes)) throw IllegalArgumentException("Bukan file backup terenkripsi Notara")
        val buf = ByteBuffer.wrap(bytes)
        buf.position(MAGIC.size)
        val iterations = buf.int
        val saltLen = buf.get().toInt() and 0xFF
        require(iterations in 1_000..10_000_000 && saltLen in 8..64) { "Header backup rusak" }
        val salt = ByteArray(saltLen).also { buf.get(it) }
        val iv = ByteArray(IV_BYTES).also { buf.get(it) }
        return Header(iterations, salt, iv, buf.position())
    }

    /** Enkripsi [plain] dengan kunci yang sudah diturunkan dari kata sandi + [salt]. */
    fun encrypt(plain: ByteArray, key: ByteArray, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val header = ByteBuffer.allocate(MAGIC.size + 4 + 1 + salt.size + IV_BYTES)
            .put(MAGIC).putInt(iterations).put(salt.size.toByte()).put(salt).put(iv).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val body = cipher.doFinal(gzip(plain))
        return header + body
    }

    /**
     * v1.9: versi aliran dari [encrypt] (hasilnya sama persis): header ditulis ke [out],
     * lalu yang ditulis ke aliran hasil dikompres GZIP dan dienkripsi. Menutup aliran
     * hasil menuntaskan enkripsi (tag GCM) dan ikut menutup [out].
     */
    fun encryptingStream(
        out: java.io.OutputStream,
        key: ByteArray,
        salt: ByteArray,
        iterations: Int = ITERATIONS
    ): java.io.OutputStream {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val header = ByteBuffer.allocate(MAGIC.size + 4 + 1 + salt.size + IV_BYTES)
            .put(MAGIC).putInt(iterations).put(salt.size.toByte()).put(salt).put(iv).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        out.write(header)
        return GZIPOutputStream(javax.crypto.CipherOutputStream(out, cipher), 64 * 1024)
    }

    /** Buka file dengan kunci yang sudah diturunkan (kata sandi & salt yang sama). */
    fun decryptWithKey(bytes: ByteArray, key: ByteArray): ByteArray {
        val h = readHeader(bytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, h.iv))
        cipher.updateAAD(bytes, 0, h.headerLength)
        val plain = try {
            cipher.doFinal(bytes, h.headerLength, bytes.size - h.headerLength)
        } catch (e: AEADBadTagException) {
            throw WrongPasswordException()
        } catch (e: javax.crypto.BadPaddingException) {
            throw WrongPasswordException()
        }
        return gunzip(plain)
    }

    /** Buka file dengan kata sandi (berat: panggil dari thread latar). */
    fun decrypt(bytes: ByteArray, password: String): ByteArray {
        val h = readHeader(bytes)
        return decryptWithKey(bytes, deriveKey(password, h.salt, h.iterations))
    }

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size / 3 + 64)
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }

    private fun gunzip(data: ByteArray): ByteArray =
        GZIPInputStream(ByteArrayInputStream(data)).use { RestoreChecks.read(it) }
}
