package com.notara.app.data

import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * v2.0: enkripsi catatan rahasia. Kunci 256-bit diturunkan dari PIN rahasia
 * (PBKDF2-HMAC-SHA256) dan HANYA ada di memori selama brankas terbuka.
 * Judul + isi dienkripsi AES-256-GCM, jadi di database maupun file backup
 * hanya ada teks acak. PIN rahasia lupa = isi tidak bisa dibuka lagi.
 */
object SecretCrypto {

    const val ITERATIONS = 120_000
    private const val IV_BYTES = 12
    private const val VERIFIER_TEXT = "notara-vault-v1"

    data class Content(val title: String, val body: String)

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun deriveKey(pin: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray =
        PinHasher.pbkdf2(pin, salt, iterations, 32)

    fun encryptText(key: ByteArray, plain: String): String {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return toHex(iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8)))
    }

    /** Melempar galat bila kunci salah atau data rusak. */
    fun decryptText(key: ByteArray, payload: String): String {
        val data = fromHex(payload)
        require(data.size > IV_BYTES) { "Data rahasia rusak" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, data, 0, IV_BYTES))
        return String(cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES), Charsets.UTF_8)
    }

    fun encryptContent(key: ByteArray, content: Content): String =
        encryptText(key, JSONObject().put("t", content.title).put("b", content.body).toString())

    fun decryptContent(key: ByteArray, payload: String): Content {
        val o = JSONObject(decryptText(key, payload))
        return Content(o.optString("t"), o.optString("b"))
    }

    fun makeVerifier(key: ByteArray): String = encryptText(key, VERIFIER_TEXT)

    fun checkKey(key: ByteArray, verifier: String): Boolean =
        runCatching { decryptText(key, verifier) == VERIFIER_TEXT }.getOrDefault(false)

    fun toHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        val digits = "0123456789abcdef"
        bytes.forEachIndexed { i, b ->
            val v = b.toInt() and 0xff
            chars[i * 2] = digits[v ushr 4]
            chars[i * 2 + 1] = digits[v and 0x0f]
        }
        return String(chars)
    }

    fun fromHex(text: String): ByteArray {
        require(text.length % 2 == 0 && text.all { Character.digit(it, 16) >= 0 }) { "Data rahasia rusak" }
        return ByteArray(text.length / 2) { i ->
            ((Character.digit(text[i * 2], 16) shl 4) or Character.digit(text[i * 2 + 1], 16)).toByte()
        }
    }
}
