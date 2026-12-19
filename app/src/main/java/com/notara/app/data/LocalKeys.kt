package com.notara.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * v1.6: kunci kecil yang dibungkus kunci Android Keystore (tidak bisa
 * diambil dari HP), sama seperti kunci database:
 * - kunci file foto catatan (acak, 256-bit), dan
 * - kunci backup otomatis (turunan kata sandi backup), agar backup terjadwal
 *   bisa jalan tanpa menanyakan kata sandi setiap kali.
 * Disimpan di SharedPreferences "notara_keys" dalam bentuk terbungkus saja.
 */
object LocalKeys {

    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "notara_local_kek"
    private const val PREFS = "notara_keys"
    private const val ATTACHMENT = "attachment"
    private const val BACKUP = "backup"

    @Volatile
    private var attachmentKeyCache: ByteArray? = null

    /** Kunci file foto (dibuat sekali saat pertama dibutuhkan). */
    @Synchronized
    fun attachmentKey(context: Context): ByteArray {
        attachmentKeyCache?.let { return it }
        val existing = load(context, ATTACHMENT)
        val key = existing ?: ByteArray(32).also { SecureRandom().nextBytes(it) }.also {
            check(store(context, ATTACHMENT, it)) { "Gagal menyimpan kunci foto" }
        }
        attachmentKeyCache = key
        return key
    }

    fun saveBackupKey(context: Context, key: ByteArray): Boolean = store(context, BACKUP, key)
    fun backupKey(context: Context): ByteArray? = runCatching { load(context, BACKUP) }.getOrNull()
    fun clearBackupKey(context: Context) {
        prefs(context).edit().remove("$BACKUP.data").remove("$BACKUP.iv").apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun store(context: Context, name: String, value: ByteArray): Boolean {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: generateKey())
        val wrapped = cipher.doFinal(value)
        val ok = prefs(context).edit()
            .putString("$name.data", Base64.encodeToString(wrapped, Base64.NO_WRAP))
            .putString("$name.iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()
        // Pastikan bisa dibuka lagi sebelum dipakai.
        return ok && load(context, name)?.contentEquals(value) == true
    }

    private fun load(context: Context, name: String): ByteArray? {
        val p = prefs(context)
        val data = p.getString("$name.data", null) ?: return null
        val iv = p.getString("$name.iv", null) ?: return null
        val key = existingKey() ?: error("Kunci Keystore Notara (lokal) hilang")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return cipher.doFinal(Base64.decode(data, Base64.NO_WRAP))
    }

    private fun existingKey(): SecretKey? {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
