package com.notara.app.data

import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * File backup terenkripsi (.ntbak). Kuncinya diturunkan dari kata sandi backup (PBKDF2-HMAC-SHA256,
 * salt acak), bukan dari Keystore HP, jadi file bisa dipulihkan di HP lain.
 *
 * NTRBAK02 (v2.9): isi dipotong per [CHUNK] byte dan tiap potong dienkripsi AES-256-GCM sendiri.
 * Backup sebesar apa pun ditulis dan dibaca tanpa ditahan di memori, dan setiap potong sudah
 * terbukti utuh sebelum dipakai. Potongan terakhir diberi tanda, jadi file terpotong ketahuan.
 *   magic 8 | putaran 4 | panjang salt 1 | salt | salt file 16 | cek kunci 8 | potongan...
 *
 * NTRBAK01 (v1.6-2.8): satu GCM untuk seluruh file, isinya JSON + GZIP. Hanya dibaca.
 *   magic 8 | putaran 4 | panjang salt 1 | salt | IV 12 | isi + tag 16
 */
object BackupCrypto {
    private val MAGIC1 = "NTRBAK01".toByteArray(Charsets.US_ASCII)
    private val MAGIC2 = "NTRBAK02".toByteArray(Charsets.US_ASCII)
    const val MAGIC_BYTES = 8
    const val ITERATIONS = 150_000
    const val SALT_BYTES = 16
    const val FILE_EXTENSION = "ntbak"
    internal const val CHUNK = 64 * 1024
    private const val FILE_SALT = 16
    private const val CHECK = 8

    class WrongPasswordException : Exception("Kata sandi backup salah")

    /** Isi file rusak, terpotong, atau diubah. */
    class DamagedException(message: String = "File backup rusak atau terpotong", cause: Throwable? = null) : IOException(message, cause)

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    /** Kunci 256-bit dari kata sandi (berat, ratusan ms: panggil dari thread latar). */
    fun deriveKey(password: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray =
        PinHasher.pbkdf2(password, salt, iterations, 32)

    fun isEncryptedBackup(head: ByteArray): Boolean = isV1(head) || isV2(head)
    private fun isV1(h: ByteArray) = h.size >= MAGIC_BYTES && h.copyOf(MAGIC_BYTES).contentEquals(MAGIC1)
    private fun isV2(h: ByteArray) = h.size >= MAGIC_BYTES && h.copyOf(MAGIC_BYTES).contentEquals(MAGIC2)

    /** Yang ditulis ke hasil fungsi ini dienkripsi ke [out]. Menutupnya menuntaskan file dan menutup [out]. */
    fun sealing(out: OutputStream, key: ByteArray, salt: ByteArray, iterations: Int = ITERATIONS): OutputStream {
        val fileSalt = ByteArray(FILE_SALT).also { SecureRandom().nextBytes(it) }
        val head = ByteBuffer.allocate(MAGIC_BYTES + 5 + salt.size + FILE_SALT)
            .put(MAGIC2).putInt(iterations).put(salt.size.toByte()).put(salt).put(fileSalt).array()
        out.write(head)
        out.write(keyCheck(key, head))
        return SealingStream(out, SecretKeySpec(hmac(key, "notara-backup-isi", head), "AES"))
    }

    /**
     * Buka aliran isi asli dari [input] (posisi di awal file). [keyFor] diberi salt & jumlah putaran
     * dan mengembalikan kunci, atau null bila tidak punya kunci yang cocok (hasil fungsi ini null).
     * NTRBAK01: keutuhan baru terbukti setelah aliran dibaca sampai habis.
     */
    fun opening(input: InputStream, keyFor: (salt: ByteArray, iterations: Int) -> ByteArray?): InputStream? {
        val data = DataInputStream(input)
        try {
            val magic = ByteArray(MAGIC_BYTES).also { data.readFully(it) }
            require(isEncryptedBackup(magic)) { "Bukan file backup terenkripsi Notara" }
            val iterations = data.readInt()
            val saltLen = data.readUnsignedByte()
            if (iterations !in 1_000..10_000_000 || saltLen !in 8..64) throw DamagedException("Kepala file backup rusak")
            val salt = ByteArray(saltLen).also { data.readFully(it) }
            val tail = ByteArray(if (isV1(magic)) StreamGcm.IV_BYTES else FILE_SALT).also { data.readFully(it) }
            val head = ByteBuffer.allocate(MAGIC_BYTES + 5 + saltLen + tail.size)
                .put(magic).putInt(iterations).put(saltLen.toByte()).put(salt).put(tail).array()
            val check = if (isV2(magic)) ByteArray(CHECK).also { data.readFully(it) } else null
            val key = keyFor(salt, iterations) ?: return null
            if (check != null) {
                if (!MessageDigest.isEqual(check, keyCheck(key, head))) throw WrongPasswordException()
                return OpeningStream(input, SecretKeySpec(hmac(key, "notara-backup-isi", head), "AES"))
            }
            // Kata sandi salah menghasilkan byte acak, yang langsung ditolak sebagai GZIP.
            val body = StreamGcm.decrypting(input, key, tail, head)
            val text = try { GZIPInputStream(body, CHUNK) } catch (e: IOException) { throw WrongPasswordException() }
            return object : java.io.FilterInputStream(text) {
                override fun read(): Int = super.read().also { if (it < 0) drain() }
                override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it < 0) drain() }
                /** GZIP berhenti sebelum tag; baca sisanya supaya tag benar-benar dicek. */
                private fun drain() { val b = ByteArray(1024); while (body.read(b) >= 0) Unit }
            }
        } catch (e: EOFException) {
            throw DamagedException(cause = e)
        }
    }

    private fun keyCheck(key: ByteArray, head: ByteArray) = hmac(key, "notara-backup-cek", head).copyOf(CHECK)

    private fun hmac(key: ByteArray, label: String, head: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); update(label.toByteArray(Charsets.US_ASCII)); doFinal(head) }

    /** Nomor potongan + tanda "terakhir": potongan tidak bisa ditukar, diulang, atau dibuang diam-diam. */
    private fun iv(index: Int, last: Boolean): GCMParameterSpec =
        GCMParameterSpec(128, ByteBuffer.allocate(12).putInt(7, index).put(11, if (last) 1 else 0).array())

    private class SealingStream(private val out: OutputStream, private val key: SecretKeySpec) : OutputStream() {
        private val buf = ByteArray(CHUNK)
        private val sealed = ByteArray(CHUNK + 16)
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private var size = 0
        private var index = 0
        private var closed = false

        override fun write(b: Int) { if (size == CHUNK) flushChunk(false); buf[size++] = b.toByte() }
        override fun write(b: ByteArray, off: Int, len: Int) {
            var p = off
            while (p < off + len) {
                if (size == CHUNK) flushChunk(false)
                val n = minOf(CHUNK - size, off + len - p)
                System.arraycopy(b, p, buf, size, n)
                size += n; p += n
            }
        }
        private fun flushChunk(last: Boolean) {
            cipher.init(Cipher.ENCRYPT_MODE, key, iv(index, last))
            val n = cipher.doFinal(buf, 0, size, sealed, 0)
            out.write(sealed, 0, n)
            size = 0
            index = Math.addExact(index, 1)
        }
        override fun flush() = out.flush()
        override fun close() {
            if (closed) return
            closed = true
            try { flushChunk(true); out.flush() } finally { out.close() }
        }
    }

    private class OpeningStream(private val input: InputStream, private val key: SecretKeySpec) : InputStream() {
        private var ahead = ByteArray(CHUNK + 16)
        private var aheadSize = -1
        private var now = ByteArray(CHUNK + 16)
        private val plain = ByteArray(CHUNK + 16)
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private var pos = 0
        private var end = 0
        private var index = 0
        private var done = false

        private fun fill(): Boolean {
            while (pos >= end) {
                if (done) return false
                if (aheadSize < 0) aheadSize = StreamGcm.readFully(input, ahead, ahead.size)
                val t = now; now = ahead; ahead = t
                val size = aheadSize
                aheadSize = if (size == now.size) StreamGcm.readFully(input, ahead, ahead.size) else 0
                val last = aheadSize == 0
                if (size < 16) throw DamagedException()
                end = try {
                    cipher.init(Cipher.DECRYPT_MODE, key, iv(index, last))
                    cipher.doFinal(now, 0, size, plain, 0)
                } catch (e: GeneralSecurityException) {
                    throw DamagedException(cause = e)
                }
                pos = 0
                index++
                done = last
            }
            return true
        }

        override fun read(): Int = if (fill()) plain[pos++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (!fill()) return -1
            val n = minOf(len, end - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }
        override fun close() = input.close()
    }
}
