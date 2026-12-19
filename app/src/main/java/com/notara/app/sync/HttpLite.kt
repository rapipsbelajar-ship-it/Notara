package com.notara.app.sync

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder

/**
 * v2.0: pengurai HTTP/1.1 kecil untuk sinkron laptop (tanpa library luar).
 * Satu permintaan per koneksi (Connection: close). Batas ukuran ketat agar
 * permintaan aneh tidak menghabiskan memori HP.
 */
object HttpLite {

    const val MAX_HEADER_BYTES = 16 * 1024
    const val MAX_BODY_BYTES = 2 * 1024 * 1024

    class Request(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val headers: Map<String, String>,
        val body: ByteArray
    ) {
        fun header(name: String): String? = headers[name.lowercase()]
        val bodyText: String get() = String(body, Charsets.UTF_8)
    }

    class Response(
        val status: Int,
        val contentType: String,
        val body: ByteArray,
        val extraHeaders: Map<String, String> = emptyMap()
    ) {
        companion object {
            fun json(status: Int, text: String) = Response(status, "application/json; charset=utf-8", text.toByteArray(Charsets.UTF_8))
            fun text(status: Int, text: String) = Response(status, "text/plain; charset=utf-8", text.toByteArray(Charsets.UTF_8))
        }
    }

    class BadRequest(message: String, val status: Int = 400) : Exception(message)

    fun read(input: InputStream): Request {
        val stream = if (input is BufferedInputStream) input else BufferedInputStream(input, 8192)
        val head = ByteArrayOutputStream()
        // Baca sampai \r\n\r\n.
        var matched = 0
        while (true) {
            val b = stream.read()
            if (b < 0) throw BadRequest("Koneksi tertutup")
            head.write(b)
            if (head.size() > MAX_HEADER_BYTES) throw BadRequest("Header terlalu besar", 431)
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) break
        }
        val lines = String(head.toByteArray(), Charsets.ISO_8859_1).split("\r\n")
        val requestLine = lines.firstOrNull()?.split(" ") ?: throw BadRequest("Permintaan kosong")
        if (requestLine.size < 3 || !requestLine[2].startsWith("HTTP/1.")) throw BadRequest("Bukan HTTP")
        val method = requestLine[0].uppercase()
        val target = requestLine[1]
        val headers = HashMap<String, String>()
        lines.drop(1).forEach { line ->
            val i = line.indexOf(':')
            if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
        }
        if (headers["transfer-encoding"] != null) throw BadRequest("Transfer-Encoding tidak didukung", 501)
        val length = headers["content-length"]?.toLongOrNull() ?: 0L
        if (length < 0 || length > MAX_BODY_BYTES) throw BadRequest("Isi terlalu besar", 413)
        val body = ByteArray(length.toInt())
        var read = 0
        while (read < body.size) {
            val n = stream.read(body, read, body.size - read)
            if (n < 0) throw BadRequest("Isi terpotong")
            read += n
        }
        val q = target.indexOf('?')
        val rawPath = if (q >= 0) target.substring(0, q) else target
        val query = if (q >= 0) parseQuery(target.substring(q + 1)) else emptyMap()
        val path = runCatching { URLDecoder.decode(rawPath, "UTF-8") }.getOrDefault(rawPath)
        if (!path.startsWith("/") || path.contains("..")) throw BadRequest("Alamat tidak valid")
        return Request(method, path, query, headers, body)
    }

    fun parseQuery(text: String): Map<String, String> = text.split('&').filter { it.isNotEmpty() }.associate { part ->
        val i = part.indexOf('=')
        val k = if (i >= 0) part.substring(0, i) else part
        val v = if (i >= 0) part.substring(i + 1) else ""
        decode(k) to decode(v)
    }

    private fun decode(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    fun write(output: OutputStream, response: Response) {
        val reason = when (response.status) {
            200 -> "OK"; 204 -> "No Content"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 403 -> "Forbidden"
            404 -> "Not Found"; 405 -> "Method Not Allowed"; 413 -> "Payload Too Large"; 429 -> "Too Many Requests"
            431 -> "Request Header Fields Too Large"; 501 -> "Not Implemented"; else -> "Error"
        }
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(response.status).append(' ').append(reason).append("\r\n")
        sb.append("Content-Type: ").append(response.contentType).append("\r\n")
        sb.append("Content-Length: ").append(response.body.size).append("\r\n")
        sb.append("Connection: close\r\n")
        sb.append("Cache-Control: no-store\r\n")
        sb.append("X-Content-Type-Options: nosniff\r\n")
        sb.append("X-Frame-Options: DENY\r\n")
        sb.append("Referrer-Policy: no-referrer\r\n")
        response.extraHeaders.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("\r\n")
        output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        output.write(response.body)
        output.flush()
    }
}
