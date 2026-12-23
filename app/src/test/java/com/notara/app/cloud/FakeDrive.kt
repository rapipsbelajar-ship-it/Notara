package com.notara.app.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import kotlin.concurrent.thread

/** Google Drive tiruan di localhost: cukup untuk daftar, unggah bertahap, unduh, dan hapus. */
class FakeDrive : AutoCloseable {
    class Stored(val id: String, val name: String, val props: JSONObject, val bytes: ByteArray, val at: String)
    private class Session(val name: String, val props: JSONObject, val total: Int, val got: ByteArrayOutputStream = ByteArrayOutputStream())

    private val server = ServerSocket(0, 20, java.net.InetAddress.getLoopbackAddress())
    val base = "http://127.0.0.1:${server.localPort}"
    val files = mutableListOf<Stored>()
    val log = mutableListOf<String>()
    private val sessions = mutableMapOf<String, Session>()
    private var next = 1
    var validToken = "baik"

    /** Gangguan: dipanggil per permintaan, mengembalikan status galat, -1 (putus), atau 0 (normal). */
    var trouble: (method: String, path: String, count: Int) -> Int = { _, _, _ -> 0 }
    /** Hanya sebagian potongan yang diterima (byte), sekali. */
    var acceptOnly = -1
    var corrupt = false
    private var count = 0

    init { thread(isDaemon = true) { while (!server.isClosed) runCatching { val s = server.accept(); thread(isDaemon = true) { runCatching { serve(s) }; runCatching { s.close() } } } } }

    override fun close() = server.close()

    fun seed(n: Int) { repeat(n) { files += Stored("lama${it + 1}", "Notara-backup-$it", JSONObject().put("counts", "$it catatan"), ByteArray(10) { b -> b.toByte() }, "2026-12-${"%02d".format(it + 1)}T03:00:00.000Z") } }

    private fun line(input: InputStream): String {
        val out = StringBuilder()
        while (true) { val b = input.read(); if (b < 0 || b == '\n'.code) break; if (b != '\r'.code) out.append(b.toChar()) }
        return out.toString()
    }

    private fun serve(s: Socket) {
        val input = s.getInputStream().buffered()
        val (method, path) = line(input).split(' ')
        val headers = generateSequence { line(input).ifEmpty { null } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val n = synchronized(this) { log += "$method ${path.substringBefore('?')}"; ++count }
        val fail = trouble(method, path, n)
        val length = headers["content-length"]?.toInt() ?: 0
        if (fail == -1) { repeat(length / 2) { input.read() }; s.setSoLinger(true, 0); return }
        val body = ByteArray(length).also { b -> var o = 0; while (o < length) { val r = input.read(b, o, length - o); if (r < 0) break; o += r } }
        fun answer(code: Int, text: String = "", extra: Map<String, String> = emptyMap(), bytes: ByteArray = text.toByteArray()) {
            val out = s.getOutputStream()
            out.write(("HTTP/1.1 $code X\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n" + extra.entries.joinToString("") { "${it.key}: ${it.value}\r\n" } + "\r\n").toByteArray())
            out.write(bytes); out.flush()
        }
        fun error(code: Int, reason: String) = answer(code, """{"error":{"code":$code,"message":"$reason","errors":[{"reason":"$reason"}]}}""")
        if (headers["authorization"] != "Bearer $validToken") return error(401, "authError")
        if (fail > 0) return error(fail, if (fail == 403) "storageQuotaExceeded" else "backendError")
        synchronized(this) {
            when {
                method == "GET" && path.startsWith("/drive/v3/files?") -> {
                    if ("spaces=appDataFolder" !in path) return error(400, "invalid")
                    answer(200, JSONObject().put("files", JSONArray(files.map { json(it) })).toString())
                }
                method == "GET" && path.startsWith("/drive/v3/about") -> answer(200, """{"storageQuota":{"usage":"1000","limit":"5000"}}""")
                method == "GET" -> {
                    val f = files.first { path.startsWith("/drive/v3/files/${it.id}?") }
                    val from = headers["range"]?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                    val part = f.bytes.copyOfRange(from, f.bytes.size)
                    answer(if (from > 0) 206 else 200, bytes = part)
                }
                method == "DELETE" -> { files.removeAll { path.endsWith("/" + it.id) }; answer(204) }
                method == "POST" -> {
                    val o = JSONObject(body.toString(Charsets.UTF_8))
                    if (o.getJSONArray("parents").getString(0) != "appDataFolder") return error(400, "invalid")
                    val key = "sesi${sessions.size + 1}"
                    sessions[key] = Session(o.getString("name"), o.getJSONObject("appProperties"), headers["x-upload-content-length"]!!.toInt())
                    answer(200, extra = mapOf("Location" to "$base/unggah/$key"))
                }
                method == "PUT" -> {
                    val x = sessions[path.substringAfterLast('/')] ?: return error(404, "notFound")
                    val range = headers["content-range"]!!
                    if ('*' !in range.substringBefore('/')) {
                        val from = range.removePrefix("bytes ").substringBefore('-').toInt()
                        if (from != x.got.size()) return error(400, "salah urutan $from, seharusnya ${x.got.size()}")
                        val take = if (acceptOnly >= 0) acceptOnly.also { acceptOnly = -1 } else length
                        x.got.write(body, 0, take)
                    }
                    if (x.got.size() < x.total) return answer(308, extra = if (x.got.size() == 0) emptyMap() else mapOf("Range" to "bytes=0-${x.got.size() - 1}"))
                    val bytes = x.got.toByteArray().also { if (corrupt) it[0] = (it[0] + 1).toByte() }
                    val f = Stored("baru${next++}", x.name, x.props, bytes, "2026-12-23T04:00:0${next}.000Z")
                    files += f
                    answer(200, json(f).toString())
                }
                else -> error(405, "method")
            }
        }
    }

    private fun json(f: Stored) = JSONObject().put("id", f.id).put("name", f.name).put("size", "${f.bytes.size}").put("createdTime", f.at).put("appProperties", f.props)
        .put("md5Checksum", MessageDigest.getInstance("MD5").digest(f.bytes).joinToString("") { "%02x".format(it) })
}
