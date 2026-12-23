package com.notara.app.data

import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * v2.9: AES-256-GCM yang benar-benar bertahap.
 *
 * Cipher GCM bawaan Android menahan seluruh isi di memori sampai selesai, jadi rekaman atau
 * backup ratusan MB membuat aplikasi kehabisan memori. Di sini AES-CTR dari sistem dipakai
 * untuk isinya dan GHASH dihitung sambil jalan. Hasilnya sama persis dengan GCM biasa
 * (IV 12 byte | isi | tag 16 byte), jadi file lama dan baru saling terbaca.
 */
object StreamGcm {
    const val IV_BYTES = 12
    const val TAG_BYTES = 16
    private const val BUFFER = 64 * 1024

    class BadTagException : IOException("Isi terenkripsi rusak atau kuncinya salah")

    /** Yang ditulis ke hasil fungsi ini dienkripsi ke [out]. Menutupnya menulis tag dan menutup [out]. */
    fun encrypting(out: OutputStream, key: ByteArray): OutputStream {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        out.write(iv)
        val core = Core(key, iv, ByteArray(0), Cipher.ENCRYPT_MODE)
        return object : FilterOutputStream(out) {
            private val buf = ByteArray(BUFFER + 16)
            private var closed = false
            private val one = ByteArray(1)
            override fun write(b: Int) { one[0] = b.toByte(); write(one, 0, 1) }
            override fun write(b: ByteArray, off: Int, len: Int) {
                var done = 0
                while (done < len) {
                    val n = minOf(BUFFER, len - done)
                    val made = core.cipher.update(b, off + done, n, buf, 0)
                    core.hash.update(buf, 0, made)
                    out.write(buf, 0, made)
                    done += n
                }
            }
            override fun close() {
                if (closed) return
                closed = true
                try { out.write(core.tag()) } finally { out.close() }
            }
        }
    }

    /**
     * Aliran isi asli dari [input] yang posisinya tepat setelah IV. Tag dicek saat aliran habis:
     * bila salah, [BadTagException]. Jadi isinya baru boleh dipercaya setelah dibaca sampai habis.
     */
    fun decrypting(input: InputStream, key: ByteArray, iv: ByteArray, aad: ByteArray = ByteArray(0)): InputStream =
        Decrypting(input, Core(key, iv, aad, Cipher.DECRYPT_MODE))

    /** Buka file media Notara (IV di depan) sebagai aliran. */
    fun open(file: File, key: ByteArray): InputStream {
        if (file.length() < IV_BYTES + TAG_BYTES) throw BadTagException()
        val raw = file.inputStream()
        try {
            val iv = ByteArray(IV_BYTES)
            readFully(raw, iv, IV_BYTES)
            return decrypting(raw, key, iv)
        } catch (e: Throwable) {
            raw.close()
            throw e
        }
    }

    /** Baca [file] sampai habis untuk memastikan tag-nya cocok. */
    fun verify(file: File, key: ByteArray): Boolean = try {
        open(file, key).use { s -> val b = ByteArray(BUFFER); while (s.read(b) >= 0) Unit }
        true
    } catch (e: IOException) {
        false
    }

    internal fun readFully(input: InputStream, into: ByteArray, count: Int): Int {
        var got = 0
        while (got < count) {
            val n = input.read(into, got, count - got)
            if (n < 0) break
            got += n
        }
        return got
    }

    private class Core(key: ByteArray, iv: ByteArray, private val aad: ByteArray, mode: Int) {
        val hash: Ghash
        val cipher: Cipher
        private val mask: ByteArray

        init {
            val k = SecretKeySpec(key, "AES")
            // H = AES(0) dan topeng tag = AES(J0), lewat CTR dengan pencacah yang sama.
            val h = Cipher.getInstance("AES/CTR/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, IvParameterSpec(ByteArray(16))) }.doFinal(ByteArray(16))
            hash = Ghash(h)
            hash.update(aad, 0, aad.size)
            hash.pad()
            cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(mode, k, IvParameterSpec(iv.copyOf(16).also { it[15] = 1 }))
            // Blok pertama aliran = topeng tag; isi mulai dari pencacah 2.
            mask = cipher.update(ByteArray(16))
        }

        fun tag(): ByteArray {
            val t = hash.finish(aad.size.toLong())
            for (i in t.indices) t[i] = (t[i].toInt() xor mask[i].toInt()).toByte()
            return t
        }
    }

    private class Decrypting(private val input: InputStream, private val core: Core) : InputStream() {
        private val raw = ByteArray(BUFFER + TAG_BYTES)
        private var held = 0 // byte di raw yang belum diproses (termasuk calon tag)
        private val plain = ByteArray(BUFFER + 16)
        private var pos = 0
        private var end = 0
        private var finished = false
        /** GZIPInputStream menelan galat saat mencari sambungan file, jadi tag yang salah terus diingat. */
        private var bad = false

        private fun fill(): Boolean {
            while (pos >= end) {
                if (bad) throw BadTagException()
                if (finished) return false
                val n = input.read(raw, held, raw.size - held)
                if (n < 0) {
                    finished = true
                    bad = held != TAG_BYTES || !MessageDigest.isEqual(core.tag(), raw.copyOf(TAG_BYTES))
                    continue
                }
                held += n
                val ready = held - TAG_BYTES
                if (ready <= 0) continue
                core.hash.update(raw, 0, ready)
                pos = 0
                end = core.cipher.update(raw, 0, ready, plain, 0)
                System.arraycopy(raw, ready, raw, 0, TAG_BYTES)
                held = TAG_BYTES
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

    /** GHASH (NIST SP 800-38D) dengan tabel 4-bit; dihitung sambil data lewat. */
    internal class Ghash(h: ByteArray) {
        private val hh = LongArray(16)
        private val hl = LongArray(16)
        private var zh = 0L
        private var zl = 0L
        private val block = ByteArray(16)
        private var fill = 0
        private var bytes = 0L

        init {
            var vh = long(h, 0)
            var vl = long(h, 8)
            hh[8] = vh; hl[8] = vl
            var i = 4
            while (i > 0) {
                val t = if (vl and 1L != 0L) 0xe1000000L shl 32 else 0L
                vl = (vh shl 63) or (vl ushr 1)
                vh = (vh ushr 1) xor t
                hh[i] = vh; hl[i] = vl
                i = i shr 1
            }
            i = 2
            while (i <= 8) {
                for (j in 1 until i) { hh[i + j] = hh[i] xor hh[j]; hl[i + j] = hl[i] xor hl[j] }
                i = i shl 1
            }
        }

        fun update(b: ByteArray, off: Int, len: Int) {
            bytes += len
            var p = off
            val stop = off + len
            if (fill > 0) {
                while (fill < 16 && p < stop) block[fill++] = b[p++]
                if (fill < 16) return
                mult(long(block, 0), long(block, 8)); fill = 0
            }
            while (stop - p >= 16) { mult(long(b, p), long(b, p + 8)); p += 16 }
            while (p < stop) block[fill++] = b[p++]
        }

        /** Akhiri bagian AAD: genapkan blok dengan nol, lalu hitung panjang isi dari awal. */
        fun pad() {
            if (fill > 0) { while (fill < 16) block[fill++] = 0; mult(long(block, 0), long(block, 8)); fill = 0 }
            bytes = 0
        }

        fun finish(aadBytes: Long): ByteArray {
            val body = bytes
            pad()
            mult(aadBytes * 8, body * 8)
            val out = ByteArray(16)
            for (i in 0 until 8) { out[i] = (zh ushr (56 - 8 * i)).toByte(); out[8 + i] = (zl ushr (56 - 8 * i)).toByte() }
            return out
        }

        private fun mult(xh: Long, xl: Long) {
            val sh = zh xor xh
            val sl = zl xor xl
            var h = 0L
            var l = 0L
            var word = sl
            for (part in 0 until 2) {
                for (n in 0 until 16) {
                    val rem = (l and 0xf).toInt()
                    l = (h shl 60) or (l ushr 4)
                    h = (h ushr 4) xor REDUCE[rem]
                    val nib = (word and 0xf).toInt()
                    h = h xor hh[nib]
                    l = l xor hl[nib]
                    word = word ushr 4
                }
                word = sh
            }
            zh = h; zl = l
        }

        private companion object {
            val REDUCE = longArrayOf(
                0x0000, 0x1c20, 0x3840, 0x2460, 0x7080, 0x6ca0, 0x48c0, 0x54e0,
                0xe100, 0xfd20, 0xd940, 0xc560, 0x9180, 0x8da0, 0xa9c0, 0xb5e0
            ).also { for (i in it.indices) it[i] = it[i] shl 48 }

            fun long(b: ByteArray, o: Int): Long =
                (b[o].toLong() and 0xFF shl 56) or (b[o + 1].toLong() and 0xFF shl 48) or
                    (b[o + 2].toLong() and 0xFF shl 40) or (b[o + 3].toLong() and 0xFF shl 32) or
                    (b[o + 4].toLong() and 0xFF shl 24) or (b[o + 5].toLong() and 0xFF shl 16) or
                    (b[o + 6].toLong() and 0xFF shl 8) or (b[o + 7].toLong() and 0xFF)
        }
    }
}
