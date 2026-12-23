package com.notara.app.data

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * v3.2: kunci jadi database, dihitung persis seperti SQLCipher 4 menghitungnya
 * dari kata kunci dan garam di 16 byte pertama berkas.
 *
 * SQLCipher mengulang hitungan ini (256.000 putaran) untuk SETIAP sambungan ke
 * database. Dengan kunci jadi, hitungannya cukup sekali seumur berkas.
 */
object RawKeyMath {
    const val SALT_SIZE = 16
    const val ROUNDS = 256_000
    private const val KEY_SIZE = 32

    /** PBKDF2-HMAC-SHA512, satu blok (cukup, karena 32 byte lebih pendek dari 64). */
    fun derive(passphrase: ByteArray, salt: ByteArray, rounds: Int = ROUNDS): ByteArray {
        require(salt.size == SALT_SIZE) { "Garam harus $SALT_SIZE byte" }
        val mac = Mac.getInstance("HmacSHA512").apply { init(SecretKeySpec(passphrase, "HmacSHA512")) }
        mac.update(salt)
        var last = mac.doFinal(byteArrayOf(0, 0, 0, 1))
        val sum = last.copyOf()
        for (i in 1 until rounds) {
            last = mac.doFinal(last)
            for (b in sum.indices) sum[b] = (sum[b].toInt() xor last[b].toInt()).toByte()
        }
        return sum.copyOf(KEY_SIZE)
    }

    /** Bentuk yang dibaca SQLCipher sebagai kunci jadi: x'<64 huruf hex>'. */
    fun literal(key: ByteArray): ByteArray {
        require(key.size == KEY_SIZE) { "Kunci harus $KEY_SIZE byte" }
        return ("x'" + key.joinToString("") { "%02x".format(it.toInt() and 0xFF) } + "'").toByteArray(Charsets.US_ASCII)
    }
}
