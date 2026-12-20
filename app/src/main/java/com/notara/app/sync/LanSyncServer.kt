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
        val fingerprint: String = "",
        val paired: Int = 0,
        val error: String? = null,
        val lastActivity: Long = 0L,
        val stoppedReason: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var scope: CoroutineScope? = null
    private var socket: ServerSocket? = null
    @Volatile private var auth: SyncAuth? = null
    private var api: SyncApi? = null
    @Volatile private var lastActivity = 0L
    private var hostHeader: String = ""

    /** Alamat IPv4 Wi-Fi / hotspot HP. Null bila HP tidak tersambung ke jaringan lokal. */
    fun localAddress(): Inet4Address? = runCatching {
        val candidates = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false) }
            .flatMap { nif -> nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { nif.name.lowercase() to it } }
            .filter { (name, a) ->
                a.isSiteLocalAddress && listOf("wlan", "swlan", "ap", "eth", "wifi", "softap").any { name.startsWith(it) }
            }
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
        val tls = runCatching { SyncTls.load() }.getOrElse {
            CrashReporter.logError(app, "Sertifikat sinkron gagal", it)
            _state.value = State(error = "HTTPS belum bisa dimulai. Buka kunci HP dan coba lagi.")
            return
        }
        val server = runCatching {
            var bound: ServerSocket? = null
            for (port in PORT until PORT + 10) {
                val s = tls.socket()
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
        api = SyncApi(app)
        socket = server
        hostHeader = "${address.hostAddress}:${server.localPort}"
        lastActivity = System.currentTimeMillis()
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = newScope
        _state.value = State(
            running = true,
            url = "https://$hostHeader",
            code = newAuth.code,
            fingerprint = tls.fingerprint,
            lastActivity = lastActivity
        )
        CrashReporter.log(app, "Sinkron laptop menyala di port ${server.localPort}")
        val gate = Semaphore(6)
        newScope.launch {
            while (isActive) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                if (!gate.tryAcquire()) {
                    runCatching { client.close() }
                    continue
                }
                newScope.launch { handle(app, client, newAuth) }.invokeOnCompletion {
                    runCatching { client.close() }
                    gate.release()
                }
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
        _state.value = _state.value.copy(lastActivity = lastActivity, paired = a.pairedCount(), code = a.code)
    }

    private fun isLocal(address: InetAddress?): Boolean =
        address != null && (address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress)

    private fun handle(context: Context, client: Socket, session: SyncAuth) {
        client.use { s ->
            runCatching {
                s.soTimeout = 15_000
                if (!isLocal(s.inetAddress)) return
                val response = try {
                    val request = HttpLite.read(s.getInputStream())
                    if (session !== auth || !_state.value.running) return
                    route(request, session)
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

    private fun route(request: HttpLite.Request, a: SyncAuth): HttpLite.Response {
        val handler = api ?: return HttpLite.Response.text(503, "Sinkron berhenti")
        // Cegah situs lain di browser laptop (DNS rebinding / CSRF) memakai server ini.
        val host = request.header("host")
        if (host != hostHeader) return HttpLite.Response.text(403, "Host tidak dikenal")
        val origin = request.header("origin")
        if (origin != null && origin != "https://$hostHeader") return HttpLite.Response.text(403, "Asal tidak dikenal")

        if (request.method == "GET" && (request.path == "/" || request.path == "/index.html")) {
            return handler.page()
        }
        if (request.path == "/favicon.ico") return HttpLite.Response(204, "text/plain", ByteArray(0))
        if (!request.path.startsWith("/api/")) return HttpLite.Response.text(404, "Tidak ada")
        if (request.method != "GET" && request.header("content-type")?.startsWith("application/json") != true) {
            return HttpLite.Response.text(415, "Harus JSON")
        }
        if (request.path == "/api/pair" && request.method == "POST") {
            val code = runCatching { org.json.JSONObject(request.bodyText).optString("code") }.getOrDefault("")
            val result = a.pair(code)
            if (a === auth) {
                if (result is SyncAuth.PairResult.Ok) touch()
                else _state.value = _state.value.copy(code = a.code)
            }
            return when (result) {
                is SyncAuth.PairResult.Ok -> HttpLite.Response.json(200, org.json.JSONObject().put("token", result.token).toString())
                is SyncAuth.PairResult.Wrong -> HttpLite.Response.json(401, "{\"error\":\"Kode salah\"}")
                is SyncAuth.PairResult.Blocked -> HttpLite.Response.json(429, "{\"error\":\"Terlalu banyak salah. Lihat kode baru di HP dan coba lagi sebentar lagi.\"}")
            }
        }
        val token = request.header("authorization")?.removePrefix("Bearer ")?.trim()
        if (!a.isValid(token)) return HttpLite.Response.json(401, "{\"error\":\"Belum dipasangkan\"}")
        if (a !== auth || !_state.value.running) return HttpLite.Response.text(503, "Sesi ditutup")
        touch()
        return runBlocking { handler.handle(request) }
    }
}
