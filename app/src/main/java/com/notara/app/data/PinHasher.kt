package com.notara.app.data

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Hash PIN Notara.
 *
 * v1.4 memakai PBKDF2-HMAC-SHA256 dengan [ITERATIONS] putaran dan salt acak.
 * Diimplementasikan sendiri di atas `Mac("HmacSHA256")` karena
 * `SecretKeyFactory("PBKDF2WithHmacSHA256")` baru ada sejak Android 8.0,
 * sedangkan minSdk Notara 24. Hasilnya sama dengan PBKDF2 standar (RFC 8018),
 * dicek unit test dengan vektor uji resmi.
 *
 * Versi lama (1.0–1.3) memakai SHA-256 satu kali; [legacySha256] hanya untuk
 * memeriksa PIN lama sekali, lalu PIN langsung di-hash ulang dengan PBKDF2.
 */
object PinHasher {

    const val ITERATIONS = 120_000
    const val KEY_LENGTH_BYTES = 32

    fun pbkdf2(pin: String, salt: ByteArray, iterations: Int = ITERATIONS,
               keyLengthBytes: Int = KEY_LENGTH_BYTES): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(pin.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val hLen = mac.macLength
        val blocks = (keyLengthBytes + hLen - 1) / hLen
        val out = ByteArray(blocks * hLen)
        val u = ByteArray(hLen)
        for (block in 1..blocks) {
            mac.update(salt)
            mac.update(
                byteArrayOf(
                    (block ushr 24).toByte(), (block ushr 16).toByte(),
                    (block ushr 8).toByte(), block.toByte()
                )
            )
            mac.doFinal(u, 0)
            val t = u.copyOf()
            for (i in 2..iterations) {
                mac.update(u)
                mac.doFinal(u, 0)
                for (j in t.indices) t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
            }
            System.arraycopy(t, 0, out, (block - 1) * hLen, hLen)
        }
        return out.copyOf(keyLengthBytes)
    }

    /** Hash lama v1.0–v1.3: SHA-256(salt + pin). */
    fun legacySha256(pin: String, salt: ByteArray): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        return digest.digest(pin.toByteArray(Charsets.UTF_8))
    }

    /** Perbandingan constant-time agar tidak bocor lewat timing. */
    fun matches(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)
}
