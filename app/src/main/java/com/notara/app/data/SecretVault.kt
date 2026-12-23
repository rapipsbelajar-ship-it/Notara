package com.notara.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * v2.0: brankas catatan rahasia. PIN rahasia TERPISAH dari PIN aplikasi.
 * Yang disimpan di HP hanya salt + penanda cek kunci ([SecretCrypto.makeVerifier]);
 * kunci turunan PIN hanya hidup di memori selama brankas terbuka dan dibuang
 * saat brankas ditutup, aplikasi terkunci, atau masuk latar.
 */
object SecretVault {

    private const val PREFS = "notara_vault"
    private const val KEY_SALT = "salt"
    private const val KEY_VERIFIER = "verifier"
    private const val KEY_ITER = "iterations"
    private const val KEY_FAILED = "failed"
    private const val KEY_LOCKED_UNTIL = "locked_until"
    private const val KEY_SHORTCUT = "show_shortcut"
    private const val KEY_PENDING = "restore_rows"
    private const val OLD = "old_"

    @Volatile
    private var sessionKey: ByteArray? = null

    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isSetUp(context: Context): Boolean = prefs(context).contains(KEY_VERIFIER)

    fun meta(context: Context): Backup20.VaultMeta? {
        val p = prefs(context)
        val salt = p.getString(KEY_SALT, null) ?: return null
        val verifier = p.getString(KEY_VERIFIER, null) ?: return null
        return Backup20.VaultMeta(salt, verifier, p.getInt(KEY_ITER, SecretCrypto.ITERATIONS))
    }

    /**
     * v2.9: pemulihan mengganti dua hal sekaligus: baris catatan rahasia (database) dan kunci
     * brankas (di sini). Kunci lama disimpan dulu sampai database selesai, supaya aplikasi yang
     * mati di tengah jalan tidak meninggalkan catatan yang tidak bisa dibuka.
     */
    fun beginRestore(context: Context, new: Backup20.VaultMeta, newRows: String) {
        val p = prefs(context)
        val old = meta(context)
        p.edit().putString(KEY_PENDING, newRows)
            .putString(OLD + KEY_SALT, old?.saltHex).putString(OLD + KEY_VERIFIER, old?.verifier)
            .putInt(OLD + KEY_ITER, old?.iterations ?: 0)
            .putString(KEY_SALT, new.saltHex).putString(KEY_VERIFIER, new.verifier).putInt(KEY_ITER, new.iterations)
            .commit()
        close()
    }

    /** [rows] = sidik baris catatan rahasia yang sekarang ada di database. */
    fun finishRestore(context: Context, rows: String) {
        val p = prefs(context)
        val wanted = p.getString(KEY_PENDING, null) ?: return
        val edit = p.edit()
        if (rows != wanted) {
            edit.putString(KEY_SALT, p.getString(OLD + KEY_SALT, null)).putString(KEY_VERIFIER, p.getString(OLD + KEY_VERIFIER, null))
                .putInt(KEY_ITER, p.getInt(OLD + KEY_ITER, SecretCrypto.ITERATIONS))
            close()
        }
        edit.remove(KEY_PENDING).remove(OLD + KEY_SALT).remove(OLD + KEY_VERIFIER).remove(OLD + KEY_ITER).commit()
    }

    fun rowsId(rows: List<SecretNote>): String = SecretCrypto.toHex(
        java.security.MessageDigest.getInstance("SHA-256").digest(rows.sortedBy { it.id }.joinToString("|") { "${it.id}:${it.payload}" }.toByteArray())
    )

    /** Pintasan "Rahasia" di daftar Catatan (bawaan: tersembunyi). */
    fun showShortcut(context: Context): Boolean = prefs(context).getBoolean(KEY_SHORTCUT, false)
    fun setShowShortcut(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHORTCUT, show).apply()
    }

    fun lockedUntil(context: Context): Long = prefs(context).getLong(KEY_LOCKED_UNTIL, 0L)

    /** Kunci baru dari [pin] yang belum disimpan (untuk ganti PIN tanpa risiko). */
    class Prepared(val salt: ByteArray, val key: ByteArray, val verifier: String)

    /** Berat (PBKDF2): panggil di thread latar. */
    fun prepare(pin: String): Prepared {
        val salt = SecretCrypto.newSalt()
        val key = SecretCrypto.deriveKey(pin, salt)
        return Prepared(salt, key, SecretCrypto.makeVerifier(key))
    }

    /** Pakai kunci baru: simpan salt + penanda, brankas terbuka dengan kunci itu. */
    fun commit(context: Context, prepared: Prepared) {
        prefs(context).edit()
            .putString(KEY_SALT, SecretCrypto.toHex(prepared.salt))
            .putString(KEY_VERIFIER, prepared.verifier)
            .putInt(KEY_ITER, SecretCrypto.ITERATIONS)
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_LOCKED_UNTIL, 0L)
            .commit()
        sessionKey = prepared.key
        _open.value = true
    }

    /** Buat brankas baru dengan [pin]. Berat (PBKDF2): panggil di thread latar. */
    fun setUp(context: Context, pin: String): ByteArray {
        val prepared = prepare(pin)
        commit(context, prepared)
        return prepared.key
    }

    /** Coba buka dengan [pin]. Berat (PBKDF2): panggil di thread latar. */
    fun unlock(context: Context, pin: String): Boolean {
        val m = meta(context) ?: return false
        if (System.currentTimeMillis() < lockedUntil(context)) return false
        val key = runCatching { SecretCrypto.deriveKey(pin, SecretCrypto.fromHex(m.saltHex), m.iterations) }.getOrNull()
        val ok = key != null && SecretCrypto.checkKey(key, m.verifier)
        val p = prefs(context)
        if (ok) {
            p.edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCKED_UNTIL, 0L).apply()
            sessionKey = key
            _open.value = true
        } else {
            val failed = p.getInt(KEY_FAILED, 0) + 1
            val editor = p.edit().putInt(KEY_FAILED, failed)
            if (failed >= 5) {
                val step = (failed - 5).coerceAtMost(5)
                editor.putLong(KEY_LOCKED_UNTIL, System.currentTimeMillis() + (30_000L shl step).coerceAtMost(15 * 60_000L))
            }
            editor.apply()
        }
        return ok
    }

    /** Kunci aktif (null bila brankas tertutup). */
    fun key(): ByteArray? = sessionKey

    fun close() {
        sessionKey?.fill(0)
        sessionKey = null
        _open.value = false
    }

    /** Lupa PIN rahasia: hapus brankas (catatan rahasia dihapus oleh pemanggil). */
    fun reset(context: Context) {
        close()
        prefs(context).edit().clear().commit()
    }
}
