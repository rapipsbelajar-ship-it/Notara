package com.notara.app.sync

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * v2.0: pasangan laptop <-> HP. Kode 6 angka tampil di HP; laptop yang
 * memasukkan kode benar mendapat token acak (hanya di memori, hilang saat
 * sinkron berhenti). 5 kali salah = kode diganti dan jeda 30 detik.
 * Murni (tanpa Android), dicek unit test.
 */
class SyncAuth(private val clock: () -> Long = System::currentTimeMillis) {

    private val random = SecureRandom()
    private val tokens = HashSet<String>()
    private var failures = 0
    private var blockedUntil = 0L

    @Volatile
    var code: String = newCode()
        private set

    sealed class PairResult {
        data class Ok(val token: String) : PairResult()
        object Wrong : PairResult()
        data class Blocked(val untilMillis: Long) : PairResult()
    }

    private fun newCode(): String = (0 until 6).map { random.nextInt(10) }.joinToString("")

    @Synchronized
    fun pair(attempt: String): PairResult =
        pairWith { current -> MessageDigest.isEqual(attempt.trim().toByteArray(), current.toByteArray()) }

    /**
     * v2.4: pasangan dengan bukti (laptop tidak mengirim kodenya, hanya bukti HMAC yang
     * dibuat dari kode + hasil tukar kunci). [check] menerima kode sekarang.
     */
    @Synchronized
    fun pairWith(check: (String) -> Boolean): PairResult {
        val now = clock()
        if (now < blockedUntil) return PairResult.Blocked(blockedUntil)
        val ok = check(code)
        if (!ok) {
            failures++
            if (failures >= MAX_FAILURES) {
                failures = 0
                blockedUntil = now + BLOCK_MS
                code = newCode()
                return PairResult.Blocked(blockedUntil)
            }
            return PairResult.Wrong
        }
        failures = 0
        // Kode sekali pakai: laptop berikutnya perlu kode baru.
        code = newCode()
        val bytes = ByteArray(32).also { random.nextBytes(it) }
        val token = bytes.joinToString("") { "%02x".format(it) }
        if (tokens.size >= MAX_TOKENS) tokens.remove(tokens.first())
        tokens += token
        return PairResult.Ok(token)
    }

    @Synchronized
    fun isValid(token: String?): Boolean {
        if (token.isNullOrEmpty()) return false
        return tokens.any { MessageDigest.isEqual(it.toByteArray(), token.toByteArray()) }
    }

    @Synchronized
    fun pairedCount(): Int = tokens.size

    @Synchronized
    fun revokeAll() {
        tokens.clear()
        code = newCode()
    }

    companion object {
        const val MAX_FAILURES = 5
        const val BLOCK_MS = 30_000L
        const val MAX_TOKENS = 4
    }
}
