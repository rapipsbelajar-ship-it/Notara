package com.notara.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.notara.app.CrashReporter
import net.zetetic.database.DatabaseErrorHandler
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.DataInputStream
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Enkripsi database Notara (v1.4) dengan SQLCipher.
 *
 * Kunci database: 32 byte acak (ditulis sebagai 64 karakter hex) yang hanya
 * disimpan dalam bentuk terbungkus (AES-GCM) oleh kunci Android Keystore yang
 * tidak bisa diekspor dari perangkat.
 *
 * Migrasi sekali jalan, dibuat fail-safe:
 * 1. Database lama `notara.db` (polos) diekspor ke file sementara terenkripsi.
 * 2. File sementara dibuka ulang dengan kunci, dicek integrity_check, versi
 *    schema, dan jumlah baris SETIAP tabel harus sama persis dengan aslinya.
 * 3. Baru setelah lolos, file sementara di-rename jadi `notara-secure.db`
 *    dan file polos dihapus.
 * Bila langkah mana pun gagal: file sementara dibuang, database lama tetap
 * dipakai apa adanya (tidak ada data yang hilang), kegagalan dicatat ke log
 * diagnostik, dan migrasi dicoba lagi saat aplikasi dibuka berikutnya.
 *
 * Buka cepat (v3.2): berkas database TIDAK pernah diubah untuk ini. Kunci jadi
 * (lihat [RawKeyMath]) dihitung di latar setelah pembukaan biasa, dicoba dulu
 * membuka berkasnya, baru disimpan terbungkus kunci Keystore yang sama. Setiap
 * kali dibuka, kunci jadi dicoba lagi dalam mode baca saja. Bila ragu sedikit
 * pun, kunci jadi dibuang dan database dibuka dengan cara lama.
 */
object DatabaseEncryption {

    /** Sudah ada database Notara di HP ini, dari versi mana pun. */
    fun exists(context: Context): Boolean = context.getDatabasePath(SECURE_NAME).exists() || context.getDatabasePath(PLAIN_NAME).exists()

    const val PLAIN_NAME = "notara.db"
    const val SECURE_NAME = "notara-secure.db"
    private const val TMP_NAME = "notara-secure.tmp"

    private const val PREFS = "notara_secure"
    private const val PREF_WRAPPED = "db_key_wrapped"
    private const val PREF_IV = "db_key_iv"
    private const val PREF_MIGRATED_AT = "plain_migrated_at"
    private const val PREF_RAW = "db_raw_wrapped"
    private const val PREF_RAW_IV = "db_raw_iv"
    private const val PREF_RAW_SALT = "db_raw_salt"

    /** Halaman pertama SQLCipher 4. Berkas yang lebih pendek belum berisi apa-apa. */
    private const val FIRST_PAGE = 4096L
    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "notara_db_kek"

    /**
     * Database yang harus dibuka Room: nama file + passphrase (null = polos).
     * [learn] = hitung kunci jadi di latar supaya pembukaan berikutnya cepat.
     */
    class Target(val fileName: String, val passphrase: ByteArray?, val quick: Boolean = false, val learn: (() -> Unit)? = null)

    @Volatile
    private var nativeLoaded = false

    fun prepare(app: Context): Target {
        val secureFile = app.getDatabasePath(SECURE_NAME)
        val plainFile = app.getDatabasePath(PLAIN_NAME)

        quickKey(app, secureFile)?.let { key ->
            if (plainFile.exists()) deletePlain(app)
            return Target(SECURE_NAME, key, quick = true)
        }

        val passphrase: String? = try {
            loadNative()
            getOrCreatePassphrase(app, allowCreate = !secureFile.exists())
        } catch (e: Throwable) {
            if (secureFile.exists()) {
                // Database terenkripsi sudah ada tapi kuncinya tidak bisa dibuka.
                // JANGAN diam-diam pindah ke database polos: data akan terlihat
                // hilang dan bisa tertimpa. Biarkan muncul di layar laporan error.
                throw IllegalStateException(
                    "Kunci database Notara tidak bisa dibuka dari Android Keystore. " +
                        "Data terenkripsi masih ada di perangkat tapi tidak bisa dibaca. " +
                        "Pulihkan dari backup JSON bila ada.",
                    e
                )
            }
            CrashReporter.logError(app, "Enkripsi database tidak tersedia, memakai database polos", e)
            null
        }
        if (passphrase == null) return Target(PLAIN_NAME, null)

        if (secureFile.exists()) {
            // File aman hanya ada setelah salinannya lolos verifikasi, jadi
            // sisa file polos (mis. proses terhenti sebelum sempat menghapus)
            // aman dibersihkan sekarang.
            if (plainFile.exists()) deletePlain(app)
            // Garam dibaca di sini, sebelum ada sambungan ke berkas ini: menutup
            // berkas yang sedang dibuka SQLite akan melepas gemboknya.
            val salt = saltOf(secureFile)
            val learn: (() -> Unit)? = if (salt == null) null else ({ learnQuickKey(app, secureFile, passphrase, salt) })
            return Target(SECURE_NAME, passphrase.toByteArray(Charsets.US_ASCII), learn = learn)
        }

        if (plainFile.exists()) {
            val migrated = migrate(app, plainFile, secureFile, passphrase)
            if (!migrated) return Target(PLAIN_NAME, null)
            deletePlain(app)
        }
        return Target(SECURE_NAME, passphrase.toByteArray(Charsets.US_ASCII))
    }

    /** Waktu migrasi enkripsi berhasil (0 bila belum pernah / install baru). */
    fun migratedAt(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(PREF_MIGRATED_AT, 0L)

    // ------------------------------------------------------------------
    // Buka cepat dengan kunci jadi (v3.2)
    // ------------------------------------------------------------------

    /**
     * Kunci jadi yang sudah terbukti membuka berkas ini barusan, atau null.
     * Tidak pernah melempar dan tidak pernah menulis ke berkas database.
     */
    private fun quickKey(app: Context, file: File): ByteArray? {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(PREF_RAW, null) ?: return null
        return try {
            val salt = checkNotNull(saltOf(file)) { "berkas database belum ada isinya" }
            check(Base64.encodeToString(salt, Base64.NO_WRAP) == prefs.getString(PREF_RAW_SALT, null)) { "berkas database berbeda" }
            loadNative()
            val key = checkNotNull(existingKey()) { "kunci Keystore tidak ada" }
            val literal = unwrap(key, wrapped, checkNotNull(prefs.getString(PREF_RAW_IV, null))).toByteArray(Charsets.US_ASCII)
            check(opens(file, literal)) { "tidak bisa membuka berkas" }
            literal
        } catch (e: Throwable) {
            CrashReporter.log(app, "Kunci cepat database dibuang, memakai cara lama: ${e.message}")
            runCatching { forgetQuickKey(app) }
            null
        }
    }

    /** Hitung, buktikan bisa membuka berkas, baru simpan. Boleh terhenti kapan saja. */
    private fun learnQuickKey(app: Context, file: File, passphrase: String, salt: ByteArray) {
        try {
            val literal = RawKeyMath.literal(RawKeyMath.derive(passphrase.toByteArray(Charsets.US_ASCII), salt))
            check(opens(file, literal)) { "kunci jadi tidak cocok" }
            val key = checkNotNull(existingKey()) { "kunci Keystore tidak ada" }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val wrapped = Base64.encodeToString(cipher.doFinal(literal), Base64.NO_WRAP)
            val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            check(unwrap(key, wrapped, iv) == String(literal, Charsets.US_ASCII)) { "uji bungkus kunci gagal" }
            // Satu commit: ketiganya tersimpan bersama atau tidak sama sekali.
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(PREF_RAW, wrapped)
                .putString(PREF_RAW_IV, iv)
                .putString(PREF_RAW_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                .commit()
            CrashReporter.log(app, "Kunci cepat database siap dipakai")
        } catch (e: Throwable) {
            CrashReporter.log(app, "Kunci cepat database belum bisa dibuat: ${e.message}")
        }
    }

    private fun forgetQuickKey(app: Context) {
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(PREF_RAW).remove(PREF_RAW_IV).remove(PREF_RAW_SALT).commit()
    }

    /** Hanya membaca: true bila [key] bisa membaca daftar tabel di [file]. */
    private fun opens(file: File, key: ByteArray): Boolean {
        val db = runCatching {
            SQLiteDatabase.openDatabase(file.path, key, null, SQLiteDatabase.OPEN_READONLY, KEEP_FILE, null)
        }.getOrNull() ?: return false
        return try {
            db.rawQuery("SELECT COUNT(*) FROM sqlite_master", arrayOf<String>()).use { it.moveToFirst() && it.getLong(0) > 0 }
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { db.close() }
        }
    }

    /** Berkas yang tidak terbaca dibiarkan apa adanya, tidak pernah dihapus. */
    private val KEEP_FILE = DatabaseErrorHandler { _, _ -> }

    private fun saltOf(file: File): ByteArray? {
        if (!file.exists() || file.length() < FIRST_PAGE) return null
        val salt = ByteArray(RawKeyMath.SALT_SIZE)
        return runCatching { DataInputStream(file.inputStream()).use { it.readFully(salt) }; salt }.getOrNull()
    }

    // ------------------------------------------------------------------
    // Migrasi polos -> terenkripsi
    // ------------------------------------------------------------------

    private fun migrate(app: Context, plain: File, secure: File, passphrase: String): Boolean {
        val tmp = app.getDatabasePath(TMP_NAME)
        deleteWithSidecars(tmp)
        return try {
            CrashReporter.log(app, "Mulai migrasi enkripsi database (${plain.length()} byte)")
            val sourceCounts: Map<String, Long>
            val version: Int
            val source = SQLiteDatabase.openDatabase(
                plain.path, "", null, SQLiteDatabase.OPEN_READWRITE, null, null
            )
            try {
                version = source.version
                sourceCounts = tableCounts(source)
                source.execSQL(
                    "ATTACH DATABASE '${sqlString(tmp.path)}' AS encrypted KEY '$passphrase'"
                )
                source.rawQuery("SELECT sqlcipher_export('encrypted')", arrayOf<String>())
                    .use { it.moveToFirst() }
                source.execSQL("PRAGMA encrypted.user_version = $version")
                source.execSQL("DETACH DATABASE encrypted")
            } finally {
                source.close()
            }

            // Verifikasi salinan terenkripsi sebelum file lama disentuh.
            val copy = SQLiteDatabase.openDatabase(
                tmp.path, passphrase, null, SQLiteDatabase.OPEN_READONLY, null, null
            )
            try {
                val integrity = copy.rawQuery("PRAGMA integrity_check", arrayOf<String>())
                    .use { c -> if (c.moveToFirst()) c.getString(0) else null }
                check(integrity.equals("ok", ignoreCase = true)) {
                    "integrity_check gagal: $integrity"
                }
                check(copy.version == version) {
                    "Versi schema berbeda: ${copy.version} vs $version"
                }
                val copiedCounts = tableCounts(copy)
                check(copiedCounts == sourceCounts) {
                    "Jumlah baris berbeda: $copiedCounts vs $sourceCounts"
                }
            } finally {
                copy.close()
            }

            check(tmp.renameTo(secure)) { "Gagal mengganti nama file database terenkripsi" }
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong(PREF_MIGRATED_AT, System.currentTimeMillis())
                .commit()
            CrashReporter.log(app, "Migrasi enkripsi berhasil: $sourceCounts")
            true
        } catch (e: Throwable) {
            CrashReporter.logError(app, "Migrasi enkripsi gagal; database lama tetap dipakai", e)
            deleteWithSidecars(tmp)
            false
        }
    }

    /** Jumlah baris tiap tabel data (tanpa tabel internal SQLite/Android). */
    private fun tableCounts(db: SQLiteDatabase): Map<String, Long> {
        val tables = mutableListOf<String>()
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' " +
                "AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata'",
            arrayOf<String>()
        ).use { c -> while (c.moveToNext()) tables += c.getString(0) }
        return tables.sorted().associateWith { table ->
            db.rawQuery("SELECT COUNT(*) FROM `${table.replace("`", "")}`", arrayOf<String>())
                .use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
        }
    }

    private fun deletePlain(app: Context) {
        // deleteDatabase juga menghapus -journal, -wal, dan -shm.
        val ok = runCatching { app.deleteDatabase(PLAIN_NAME) }.getOrDefault(false)
        CrashReporter.log(app, "Hapus database polos lama: " + if (ok) "berhasil" else "gagal")
    }

    private fun deleteWithSidecars(file: File) {
        listOf("", "-journal", "-wal", "-shm").forEach { suffix ->
            runCatching { File(file.path + suffix).delete() }
        }
    }

    private fun sqlString(value: String) = value.replace("'", "''")

    private fun loadNative() {
        if (nativeLoaded) return
        synchronized(this) {
            if (!nativeLoaded) {
                System.loadLibrary("sqlcipher")
                nativeLoaded = true
            }
        }
    }

    // ------------------------------------------------------------------
    // Kunci database dibungkus Android Keystore
    // ------------------------------------------------------------------

    private fun getOrCreatePassphrase(app: Context, allowCreate: Boolean): String {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wrapped = prefs.getString(PREF_WRAPPED, null)
        val iv = prefs.getString(PREF_IV, null)
        if (wrapped != null && iv != null) {
            val key = existingKey() ?: error("Kunci Keystore Notara tidak ditemukan")
            return unwrap(key, wrapped, iv)
        }
        check(allowCreate) { "Kunci database terbungkus tidak ditemukan" }

        val random = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val passphrase = toHex(random)
        random.fill(0)
        val key = existingKey() ?: generateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val newWrapped = Base64.encodeToString(
            cipher.doFinal(passphrase.toByteArray(Charsets.US_ASCII)), Base64.NO_WRAP
        )
        val newIv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        // Pastikan bisa dibuka lagi sebelum dipakai untuk database apa pun.
        check(unwrap(key, newWrapped, newIv) == passphrase) { "Uji bungkus kunci gagal" }
        check(prefs.edit().putString(PREF_WRAPPED, newWrapped).putString(PREF_IV, newIv).commit()) {
            "Gagal menyimpan kunci database"
        }
        return passphrase
    }

    private fun unwrap(key: SecretKey, wrapped: String, iv: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE, key,
            GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP))
        )
        return String(cipher.doFinal(Base64.decode(wrapped, Base64.NO_WRAP)), Charsets.US_ASCII)
    }

    private fun existingKey(): SecretKey? {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        return (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    private fun generateKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun toHex(bytes: ByteArray): String {
        val digits = "0123456789abcdef"
        val out = StringBuilder(bytes.size * 2)
        bytes.forEach { b ->
            val v = b.toInt() and 0xFF
            out.append(digits[v ushr 4]).append(digits[v and 0x0F])
        }
        return out.toString()
    }
}
