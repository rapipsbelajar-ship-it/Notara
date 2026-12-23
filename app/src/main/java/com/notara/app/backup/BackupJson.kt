package com.notara.app.backup

import com.notara.app.data.BackupCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.Reader

/**
 * v2.9: pembaca JSON backup satu arah. Seluruh teks tidak pernah ada di memori: tiap isi daftar
 * dibaca satu per satu, dan foto/suara/stiker (base64 di kunci "data") langsung dialirkan ke
 * [onMedia] dan diganti dengan nama yang dikembalikannya.
 */
internal class BackupJson(
    private val input: Reader,
    private val onMedia: (kind: MediaKind, content: InputStream) -> String
) {
    private val buf = CharArray(32 * 1024)
    private var pos = 0
    private var end = 0

    fun read(): JSONObject {
        val root = JSONObject()
        if (skipSpace() == 0xFEFF) next()
        if (skipSpace() != '{'.code) throw NotBackupException()
        next()
        if (skipSpace() == '}'.code) throw NotBackupException()
        while (true) {
            skipSpace()
            val name = string()
            expect(':')
            when (skipSpace()) {
                '['.code -> root.put(name, array(MediaKind.of(name)))
                '{'.code -> root.put(name, JSONObject(value(null)))
                '"'.code -> root.put(name, string())
                else -> root.put(name, JSONObject("{\"v\":${value(null)}}").get("v"))
            }
            when (next(skip = true)) {
                ','.code -> Unit
                '}'.code -> break
                else -> bad()
            }
        }
        // Sisa file dibaca sampai habis: tag enkripsi baru dicek di ujung aliran.
        if (skipSpace() >= 0) bad()
        return root
    }

    private fun array(kind: MediaKind?): JSONArray {
        val out = JSONArray()
        next()
        if (skipSpace() == ']'.code) { next(); return out }
        while (true) {
            val text = if (skipSpace() == '{'.code) value(kind) else null
            if (text != null) out.put(JSONObject(text)) else out.put(JSONObject("{\"v\":${value(null)}}").get("v"))
            when (next(skip = true)) {
                ','.code -> Unit
                ']'.code -> return out
                else -> bad()
            }
        }
    }

    /** Teks mentah satu nilai JSON. Bila [kind] diisi, "data" di tingkat pertama dialirkan keluar. */
    private fun value(kind: MediaKind?): String {
        val out = StringBuilder()
        var depth = 0
        while (true) {
            val c = peek()
            when {
                c < 0 -> bad()
                c == '"'.code -> {
                    val from = out.length
                    rawString(out)
                    if (kind != null && depth == 1 && out.length - from == DATA_KEY.length && out.endsWith(DATA_KEY) && skipSpace() == ':'.code) {
                        next()
                        out.append(':')
                        if (skipSpace() != '"'.code) continue
                        next()
                        val media = Base64Input()
                        val name = onMedia(kind, media)
                        media.finish()
                        out.append(JSONObject.quote(name))
                    }
                }
                c == '{'.code || c == '['.code -> { depth++; out.append(next().toChar()) }
                c == '}'.code || c == ']'.code -> {
                    if (depth == 0) return out.toString()
                    out.append(next().toChar())
                    if (--depth == 0) return out.toString()
                }
                c == ','.code && depth == 0 -> return out.toString()
                else -> out.append(next().toChar())
            }
        }
    }

    private fun string(): String {
        if (peek() != '"'.code) bad()
        val sb = StringBuilder()
        rawString(sb)
        return JSONObject("{\"v\":$sb}").getString("v")
    }

    private fun rawString(out: StringBuilder) {
        out.append(next().toChar())
        while (true) {
            if (pos >= end && !fill()) bad()
            // Salin sekaligus sampai tanda kutip atau garis miring terbalik berikutnya.
            var p = pos
            while (p < end && buf[p] != '"' && buf[p] != '\\') p++
            out.append(buf, pos, p - pos)
            pos = p
            if (p >= end) continue
            val c = next().toChar()
            out.append(c)
            if (c == '"') return
            val esc = next()
            if (esc < 0) bad()
            out.append(esc.toChar())
        }
    }

    /** Isi string base64 dibaca sebagai byte, sampai tanda kutip penutup. */
    private inner class Base64Input : InputStream() {
        private var bits = 0
        private var count = 0
        private var closed = false
        private val one = ByteArray(1)

        override fun read(): Int = if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            var made = 0
            while (made < len && !closed) {
                val v = symbol()
                if (v < 0) { closed = true; break }
                bits = (bits shl 6) or v
                count += 6
                if (count >= 8) {
                    count -= 8
                    b[off + made++] = (bits ushr count).toByte()
                }
            }
            return if (made == 0) -1 else made
        }

        private fun symbol(): Int {
            while (true) {
                var c = next()
                if (c < 0) bad()
                if (c == '"'.code) return -1
                if (c == '\\'.code) {
                    c = next()
                    if (c == 'u'.code) {
                        var hex = 0
                        repeat(4) { hex = hex * 16 + Character.digit(next(), 16).also { d -> if (d < 0) bad() } }
                        c = hex
                    } else if (c == 'n'.code || c == 'r'.code || c == 't'.code) continue
                }
                return when (c) {
                    in 'A'.code..'Z'.code -> c - 'A'.code
                    in 'a'.code..'z'.code -> c - 'a'.code + 26
                    in '0'.code..'9'.code -> c - '0'.code + 52
                    '+'.code, '-'.code -> 62
                    '/'.code, '_'.code -> 63
                    '='.code, ' '.code -> continue
                    else -> bad()
                }
            }
        }

        fun finish() { val b = ByteArray(8192); while (read(b, 0, b.size) >= 0) Unit }
    }

    private fun fill(): Boolean {
        val n = input.read(buf, 0, buf.size)
        pos = 0
        end = maxOf(n, 0)
        return n > 0
    }
    private fun peek(): Int = if (pos < end || fill()) buf[pos].code else -1
    private fun next(): Int = if (pos < end || fill()) buf[pos++].code else -1
    private fun next(skip: Boolean): Int { if (skip) skipSpace(); return next() }
    private fun skipSpace(): Int {
        while (true) {
            val c = peek()
            if (c == ' '.code || c == '\n'.code || c == '\r'.code || c == '\t'.code) pos++ else return c
        }
    }
    private fun expect(c: Char) { if (next(skip = true) != c.code) bad() }
    private fun bad(): Nothing = throw BackupCrypto.DamagedException("Isi backup terpotong atau bukan JSON yang utuh")

    private companion object { const val DATA_KEY = "\"data\"" }
}

/** File yang dipilih memang bukan backup Notara. */
class NotBackupException(message: String = "File itu bukan backup Notara") : IOException(message)
