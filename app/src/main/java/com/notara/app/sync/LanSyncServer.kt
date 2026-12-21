package com.notara.app.sync

import android.content.Context
import com.notara.app.CrashReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

/**
 * v2.0: "Sinkron ke laptop". Server web kecil di HP yang HANYA:
 * - menyala saat pengguna menyalakannya di layar Sinkron (mati bawaan),
 * - mendengarkan di alamat Wi-Fi HP (jaringan lokal), menolak alamat luar,
 * - melayani laptop yang sudah memasukkan kode 6 angka dari layar HP,
 * - berhenti sendiri saat layar Sinkron ditinggal, aplikasi ke latar/terkunci,
 *   atau 10 menit tanpa aktivitas.
 * Data tidak keluar ke server mana pun; laptop membaca langsung dari HP.
 */
object LanSyncServer {

    const val PORT = 8686
    const val IDLE_LIMIT_MS = 10 * 60_000L

    data class State(
        val running: Boolean = false,
        val url: String? = null,
        val code: String = "",
        val paired: Int = 0,
        val error: String? = null,
        val lastActivity: Long = 0L,
        val stoppedReason: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var socket: ServerSocket? = null
    private var auth: SyncAuth? = null
    /** v2.4: saluran terenkripsi end-to-end (lihat [SyncChannel]). */
    private var channel: SyncChannel? = null
    private var api: SyncApi? = null
    @Volatile private var lastActivity = 0L
    private var hostHeader: String = ""

    /** Alamat IPv4 Wi-Fi / hotspot HP. Null bila HP tidak tersambung ke jaringan lokal. */
    fun localAddress(): Inet4Address? = runCatching {
        val candidates = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false) }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name.lowercase() to it } }
            .filter { (_, a) -> a.isSiteLocalAddress }
        // Utamakan Wi-Fi (wlan) / hotspot (ap, swlan), bukan data seluler (rmnet).
        candidates.sortedBy { (name, _) ->
            when {
                name.startsWith("wlan") -> 0
                name.startsWith("swlan") || name.startsWith("ap") -> 1
                name.startsWith("eth") -> 2
                name.startsWith("rmnet") || name.startsWith("ccmni") -> 9
                else -> 5
            }
        }.firstOrNull()?.second
    }.getOrNull()

    /** Satu antrean latar untuk menyalakan/mematikan (operasi jaringan tidak boleh di thread utama). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val control = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    fun start(context: Context) {
        val app = context.applicationContext
        control.launch { startNow(app) }
    }

    fun stop(reason: String? = null) {
        // Status langsung "mati" di layar; soket ditutup di latar.
        if (_state.value.running) _state.value = State(stoppedReason = reason)
        control.launch { stopNow(reason) }
    }

    @Synchronized
    private fun startNow(app: Context) {
        if (_state.value.running || socket != null) return
        val address = localAddress()
        if (address == null) {
            _state.value = State(error = "HP belum tersambung ke Wi-Fi. Sambungkan HP dan laptop ke Wi-Fi yang sama dulu.")
            return
        }
        val server = runCatching {
            var bound: ServerSocket? = null
            for (port in PORT until PORT + 10) {
                val s = ServerSocket()
                s.reuseAddress = true
                val ok = runCatching { s.bind(InetSocketAddress(address, port), 16) }.isSuccess
                if (ok) { bound = s; break } else runCatching { s.close() }
            }
            bound ?: error("Port sibuk")
        }.getOrElse {
            CrashReporter.logError(app, "Sinkron laptop gagal dimulai", it)
            _state.value = State(error = "Sinkron tidak bisa dimulai: ${it.message ?: "galat jaringan"}")
            return
        }
        val newAuth = SyncAuth()
        auth = newAuth
        channel = SyncChannel(newAuth)
        api = SyncApi(app)
        socket = server
        hostHeader = "${address.hostAddress}:${server.localPort}"
        lastActivity = System.currentTimeMillis()
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope
        _state.value = State(
            running = true,
            url = "http://$hostHeader",
            code = newAuth.code,
            lastActivity = lastActivity
        )
        CrashReporter.log(app, "Sinkron laptop menyala di port ${server.localPort}")
        val gate = Semaphore(6)
        newScope.launch {
            while (isActive) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                newScope.launch { gate.withPermit { handle(app, client) } }
            }
        }
        newScope.launch {
            while (isActive) {
                delay(5_000)
                if (System.currentTimeMillis() - lastActivity > IDLE_LIMIT_MS) {
                    LanSyncServer.stop("Berhenti otomatis: 10 menit tanpa aktivitas")
                    break
                }
            }
        }
    }

    @Synchronized
    private fun stopNow(reason: String?) {
        val wasRunning = socket != null
        runCatching { socket?.close() }
        socket = null
        channel?.revokeAll()
        channel = null
        auth?.revokeAll()
        auth = null
        api = null
        scope?.cancel()
        scope = null
        if (wasRunning || _state.value.running) _state.value = State(stoppedReason = reason ?: _state.value.stoppedReason)
    }

    private fun touch() {
        lastActivity = System.currentTimeMillis()
        val a = auth ?: return
        _state.value = _state.value.copy(lastActivity = lastActivity, paired = channel?.count() ?: 0, code = a.code)
    }

    private fun isLocal(address: InetAddress?): Boolean =
        address != null && (address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress)

    private fun handle(context: Context, client: Socket) {
        client.use { s ->
            runCatching {
                s.soTimeout = 15_000
                if (!isLocal(s.inetAddress)) return
                val response = try {
                    val request = HttpLite.read(s.getInputStream())
                    route(request)
                } catch (e: HttpLite.BadRequest) {
                    HttpLite.Response.text(e.status, e.message ?: "Permintaan salah")
                }
                HttpLite.write(s.getOutputStream(), response)
            }.onFailure {
                if (it !is java.net.SocketTimeoutException && it !is java.net.SocketException) {
                    CrashReporter.logError(context, "Sinkron laptop: permintaan gagal", it)
                }
            }
        }
    }

    private fun route(request: HttpLite.Request): HttpLite.Response {
        val a = auth ?: return HttpLite.Response.text(503, "Sinkron berhenti")
        val handler = api ?: return HttpLite.Response.text(503, "Sinkron berhenti")
        // Cegah situs lain di browser laptop (DNS rebinding / CSRF) memakai server ini.
        val host = request.header("host")
        if (host != hostHeader) return HttpLite.Response.text(403, "Host tidak dikenal")
        val origin = request.header("origin")
        if (origin != null && origin != "http://$hostHeader") return HttpLite.Response.text(403, "Asal tidak dikenal")

        if (request.method == "GET" && (request.path == "/" || request.path == "/index.html")) {
            touch()
            return handler.page()
        }
        if (request.path == "/favicon.ico") return HttpLite.Response(204, "text/plain", ByteArray(0))
        if (!request.path.startsWith("/api/")) return HttpLite.Response.text(404, "Tidak ada")
        if (request.method != "GET" && request.header("content-type")?.startsWith("application/json") != true) {
            return HttpLite.Response.text(415, "Harus JSON")
        }
        val ch = channel ?: return HttpLite.Response.text(503, "Sinkron berhenti")
        if (request.method != "POST") return HttpLite.Response.json(405, "{\"error\":\"Harus POST\"}")
        val body = runCatching { org.json.JSONObject(request.bodyText) }.getOrNull()
            ?: return HttpLite.Response.json(400, "{\"error\":\"JSON tidak sah\"}")
        // v2.4: semua isi data lewat saluran terenkripsi end-to-end. Alamat lama (tanpa enkripsi) ditolak.
        return when (request.path) {
            "/api/hello" -> { touch(); reply(ch.hello(body)) }
            "/api/pair" -> { val r = ch.pair(body); touch(); reply(r) }
            "/api/x" -> {
                val opened = ch.open(body) ?: return HttpLite.Response.json(401, "{\"error\":\"Belum dipasangkan\"}")
                touch()
                val inner = runCatching { innerRequest(opened.plaintext) }.getOrElse {
                    return sealedReply(ch, opened, 400, org.json.JSONObject().put("error", "Permintaan tidak sah").toString())
                }
                val response = runCatching { runBlocking { handler.handle(inner) } }
                    .getOrElse { HttpLite.Response.json(500, org.json.JSONObject().put("error", "Galat di HP").toString()) }
                sealedReply(ch, opened, response.status, String(response.body, Charsets.UTF_8))
            }
            else -> HttpLite.Response.json(426, "{\"error\":\"Halaman lama. Muat ulang halaman Notara di laptop.\"}")
        }
    }

    private fun reply(r: SyncChannel.Result): HttpLite.Response = when (r) {
        is SyncChannel.Result.Ok -> HttpLite.Response.json(200, r.json.toString())
        is SyncChannel.Result.Fail -> HttpLite.Response.json(r.status, org.json.JSONObject().put("error", r.message).toString())
    }

    private fun sealedReply(ch: SyncChannel, opened: SyncChannel.Opened, status: Int, body: String): HttpLite.Response {
        val plain = org.json.JSONObject().put("s", status).put("b", body).toString().toByteArray(Charsets.UTF_8)
        val sealed = ch.seal(opened, plain) ?: return HttpLite.Response.json(401, "{\"error\":\"Belum dipasangkan\"}")
        return HttpLite.Response.json(200, org.json.JSONObject().put("c", sealed).toString())
    }

    /** Isi permintaan terenkripsi: {"m": metode, "p": "notes?q=..", "b": isi JSON atau null}. */
    private fun innerRequest(plain: ByteArray): HttpLite.Request {
        val o = org.json.JSONObject(String(plain, Charsets.UTF_8))
        val method = o.optString("m", "GET").uppercase()
        require(method in setOf("GET", "POST", "DELETE", "PUT")) { "Metode" }
        val target = o.optString("p").trimStart('/')
        val q = target.indexOf('?')
        val rawPath = "/api/" + (if (q >= 0) target.substring(0, q) else target)
        val path = java.net.URLDecoder.decode(rawPath, "UTF-8")
        require(!path.contains("..")) { "Alamat" }
        val query = if (q >= 0) HttpLite.parseQuery(target.substring(q + 1)) else emptyMap()
        val body = if (o.isNull("b")) ByteArray(0) else o.optString("b").toByteArray(Charsets.UTF_8)
        return HttpLite.Request(method, path, query, mapOf("content-type" to "application/json"), body)
    }
}
