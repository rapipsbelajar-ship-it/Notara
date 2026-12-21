package com.notara.app.sync

import org.json.JSONObject

/**
 * v2.4: saluran terenkripsi end-to-end antara HP dan browser laptop.
 *
 * 1. hello: laptop mengirim kunci publik X25519 sementara; HP membalas kunci publiknya
 *    sendiri + id sesi. Hasil tukar kunci tidak pernah lewat jaringan.
 * 2. pair: kunci diturunkan dengan HKDF dari (hasil tukar kunci + kode 6 angka di layar HP).
 *    Laptop mengirim bukti HMAC, bukan kodenya. Orang yang mengintip Wi-Fi tidak bisa
 *    menebak kode karena tidak punya hasil tukar kunci.
 * 3. x: setiap permintaan & jawaban dienkripsi ChaCha20-Poly1305 dengan nonce berurutan
 *    (permintaan lama yang diputar ulang ditolak).
 *
 * Murni (tanpa Android) supaya bisa diuji unit test bersama vektor dari halaman laptop.
 */
class SyncChannel(private val auth: SyncAuth, private val clock: () -> Long = System::currentTimeMillis) {

    private class Pending(val shared: ByteArray, val laptopPub: ByteArray, val phonePub: ByteArray, val at: Long)

    private class Session(val key: ByteArray) {
        var maxSeq = 0L
        val seen = HashSet<Long>()
        var lastUsed = 0L
    }

    private val pending = LinkedHashMap<String, Pending>()
    private val sessions = LinkedHashMap<String, Session>()

    sealed class Result {
        data class Ok(val json: JSONObject) : Result()
        data class Fail(val status: Int, val message: String) : Result()
    }

    @Synchronized
    fun hello(body: JSONObject): Result {
        val laptopPub = SyncCrypto.unb64(body.optString("pub"))
        if (laptopPub == null || laptopPub.size != 32) return Result.Fail(400, "Kunci laptop tidak sah")
        val now = clock()
        pending.entries.removeAll { now - it.value.at > PENDING_MS }
        while (pending.size >= MAX_PENDING) pending.remove(pending.keys.first())
        val priv = SyncCrypto.random(32)
        val phonePub = SyncCrypto.x25519Base(priv)
        val shared = SyncCrypto.x25519(priv, laptopPub)
        // Titik kunci lemah (hasil nol) ditolak.
        if (shared.all { it.toInt() == 0 }) return Result.Fail(400, "Kunci laptop tidak sah")
        val sid = hex(SyncCrypto.random(16))
        pending[sid] = Pending(shared, laptopPub, phonePub, now)
        return Result.Ok(JSONObject().put("sid", sid).put("pub", SyncCrypto.b64(phonePub)))
    }

    @Synchronized
    fun pair(body: JSONObject): Result {
        val sid = body.optString("sid")
        val p = pending[sid] ?: return Result.Fail(410, "Sesi kedaluwarsa. Muat ulang halaman.")
        val proof = SyncCrypto.unb64(body.optString("proof")) ?: return Result.Fail(400, "Bukti tidak sah")
        var keys: Keys? = null
        val result = auth.pairWith { code ->
            val k = deriveKeys(p.shared, code, p.laptopPub, p.phonePub)
            val ok = SyncCrypto.equal(proof, SyncCrypto.hmac(k.auth, LAPTOP_LABEL))
            if (ok) keys = k
            ok
        }
        return when (result) {
            is SyncAuth.PairResult.Ok -> {
                val k = keys!!
                pending.remove(sid)
                while (sessions.size >= SyncAuth.MAX_TOKENS) sessions.remove(sessions.keys.first())
                sessions[sid] = Session(k.enc).also { it.lastUsed = clock() }
                Result.Ok(JSONObject().put("ok", true).put("proof", SyncCrypto.b64(SyncCrypto.hmac(k.auth, PHONE_LABEL))))
            }
            is SyncAuth.PairResult.Wrong -> Result.Fail(401, "Kode salah")
            is SyncAuth.PairResult.Blocked -> {
                pending.clear()
                Result.Fail(429, "Terlalu banyak salah. Lihat kode baru di HP dan coba lagi sebentar lagi.")
            }
        }
    }

    /** Permintaan terenkripsi yang sudah dibuka. */
    class Opened(val sid: String, val seq: Long, val plaintext: ByteArray)

    @Synchronized
    fun open(body: JSONObject): Opened? {
        val sid = body.optString("sid")
        val s = sessions[sid] ?: return null
        val seq = body.optLong("n", -1L)
        if (seq <= 0L || seq <= s.maxSeq - WINDOW || seq in s.seen) return null
        val sealed = SyncCrypto.unb64(body.optString("c")) ?: return null
        val plain = SyncCrypto.open(s.key, SyncCrypto.nonce(DIR_LAPTOP, seq), sid.toByteArray(Charsets.UTF_8), sealed) ?: return null
        s.seen += seq
        if (seq > s.maxSeq) s.maxSeq = seq
        s.seen.removeAll { it <= s.maxSeq - WINDOW }
        s.lastUsed = clock()
        return Opened(sid, seq, plain)
    }

    @Synchronized
    fun seal(opened: Opened, plaintext: ByteArray): String? {
        val s = sessions[opened.sid] ?: return null
        return SyncCrypto.b64(SyncCrypto.seal(s.key, SyncCrypto.nonce(DIR_PHONE, opened.seq), opened.sid.toByteArray(Charsets.UTF_8), plaintext))
    }

    @Synchronized
    fun hasSession(sid: String): Boolean = sid in sessions

    @Synchronized
    fun count(): Int = sessions.size

    @Synchronized
    fun revokeAll() {
        sessions.clear()
        pending.clear()
        auth.revokeAll()
    }

    class Keys(val auth: ByteArray, val enc: ByteArray)

    companion object {
        const val DIR_LAPTOP = 1
        const val DIR_PHONE = 2
        private const val WINDOW = 256L
        private const val MAX_PENDING = 16
        private const val PENDING_MS = 5 * 60_000L
        val INFO = "notara-sync-v2".toByteArray(Charsets.UTF_8)
        val LAPTOP_LABEL = "laptop".toByteArray(Charsets.UTF_8)
        val PHONE_LABEL = "hp".toByteArray(Charsets.UTF_8)

        /** Kunci = HKDF-SHA256(garam = pubLaptop||pubHP, ikm = hasil tukar kunci || kode). */
        fun deriveKeys(shared: ByteArray, code: String, laptopPub: ByteArray, phonePub: ByteArray): Keys {
            val okm = SyncCrypto.hkdf(laptopPub + phonePub, shared + code.trim().toByteArray(Charsets.US_ASCII), INFO, 64)
            return Keys(okm.copyOfRange(0, 32), okm.copyOfRange(32, 64))
        }

        private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    }
}
