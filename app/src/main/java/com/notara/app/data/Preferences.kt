package com.notara.app.data

import android.content.Context
import android.util.Base64
import java.security.SecureRandom

/** Pilihan tema aplikasi. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Pengaturan ringan (tema, warna aksen, kunci PIN) di SharedPreferences.
 *
 * PIN tidak pernah disimpan apa adanya. v1.4: hash PBKDF2-HMAC-SHA256
 * ([PinHasher.ITERATIONS] putaran) + salt acak. PIN lama (SHA-256 v1.0–1.3)
 * otomatis di-hash ulang dengan PBKDF2 saat pertama kali berhasil dibuka.
 *
 * Fungsi PIN berat (ratusan ms), jadi panggil dari thread latar.
 */
class Preferences(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("notara_prefs", Context.MODE_PRIVATE)

    var themeMode: ThemeMode
        // Bawaan sejak v1.3: gelap. Pilihan terang/gelap/sistem tetap ada.
        get() = runCatching { ThemeMode.valueOf(prefs.getString(KEY_THEME, null) ?: "") }
            .getOrDefault(ThemeMode.DARK)
        set(value) = prefs.edit().putString(KEY_THEME, value.name).apply()

    /** v3.3: gaya tampilan. Yang belum pernah memilih, juga yang datang dari 3.2, mendapat gaya baru. */
    var look: Look
        get() = Look.entries.firstOrNull { it.name == prefs.getString(KEY_LOOK, null) } ?: Look.AURORA
        set(value) = prefs.edit().putString(KEY_LOOK, value.name).apply()

    /** v3.3: warna cahaya di gaya Cahaya (lihat Glows di UI). Terpisah dari [accentIndex] milik gaya Daun. */
    var glowIndex: Int
        get() = prefs.getInt(KEY_GLOW, 0)
        set(value) = prefs.edit().putInt(KEY_GLOW, value).apply()

    /** v3.3: latar gaya Cahaya bergerak pelan. */
    var movingLight: Boolean
        get() = prefs.getBoolean(KEY_MOVING_LIGHT, true)
        set(value) = prefs.edit().putBoolean(KEY_MOVING_LIGHT, value).apply()

    /** v1.4: indeks warna aksen (lihat AccentChoices di UI). */
    var accentIndex: Int
        // Yang belum pernah memilih mendapat warna khas Notara (Hutan).
        get() = prefs.getInt(KEY_ACCENT, 7)
        set(value) = prefs.edit().putInt(KEY_ACCENT, value).apply()

    /**
     * v1.7: efek kaca (blur isi di belakang menu bawah). Hanya berpengaruh di
     * Android 12+; bisa dimatikan bila HP terasa berat.
     */
    var glassBlur: Boolean
        // v2.9: mati sampai dinyalakan; blur tiap gambar cukup berat untuk HP menengah.
        get() = prefs.getBoolean(KEY_GLASS_BLUR, false)
        set(value) = prefs.edit().putBoolean(KEY_GLASS_BLUR, value).apply()

    /** v2.9: urutan dan bagian tersembunyi di Hari ini. */
    var todayLayout: TodayLayout
        get() = TodayLayout.parse(prefs.getString(KEY_TODAY, null))
        set(value) = prefs.edit().putString(KEY_TODAY, value.encode()).putLong(KEY_TODAY_AT, System.currentTimeMillis()).apply()

    /** v3.0: kapan susunan terakhir diatur sendiri (0 = belum pernah). Susunan dari 2.9 dianggap baru diatur saat pertama dibaca. */
    val todayArrangedAt: Long
        get() = when {
            prefs.contains(KEY_TODAY_AT) -> prefs.getLong(KEY_TODAY_AT, 0L)
            prefs.contains(KEY_TODAY) -> System.currentTimeMillis().also { prefs.edit().putLong(KEY_TODAY_AT, it).apply() }
            else -> 0L
        }

    /** v3.0: perkenalan. null = belum pernah diperiksa. */
    var setup: Setup?
        get() = Setup.entries.firstOrNull { it.name == prefs.getString(KEY_SETUP, null) }
        set(value) = prefs.edit().putString(KEY_SETUP, value?.name).apply()

    /** v2.9: apa yang boleh menggambar di catatan. */
    var drawInput: DrawInput
        get() = DrawInput.entries.firstOrNull { it.name == prefs.getString(KEY_DRAW_INPUT, null) } ?: DrawInput.AUTO
        set(value) = prefs.edit().putString(KEY_DRAW_INPUT, value.name).apply()

    /** True bila kunci PIN aktif. */
    val hasPin: Boolean get() = prefs.contains(KEY_PIN_HASH)

    /**
     * Panjang PIN (untuk titik indikator & buka otomatis di keypad).
     * 0 = belum diketahui (PIN dari versi lama, sebelum dibuka sekali).
     */
    val pinLength: Int get() = prefs.getInt(KEY_PIN_LENGTH, 0)

    /** True bila pengguna mengaktifkan buka kunci dengan biometrik. */
    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, false)
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC, value).apply()

    /**
     * v1.5: catat otomatis transaksi dari notifikasi e-wallet. Mati sampai
     * pengguna menyalakannya sendiri (selain izin akses notifikasi sistem).
     */
    var autoLogEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_LOG, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_LOG, value).apply()

    /** v1.5: id aplikasi e-wallet yang notifikasinya boleh dibaca (lihat WalletNotificationParser.SOURCES). */
    var autoLogSources: Set<String>
        get() = prefs.getStringSet(KEY_AUTO_LOG_SOURCES, null)?.toSet()
            ?: WalletNotificationParser.SOURCES.map { it.id }.toSet()
        set(value) = prefs.edit().putStringSet(KEY_AUTO_LOG_SOURCES, value.toSet()).apply()

    /** Simpan PIN baru (PBKDF2 + salt baru). Berat: panggil dari thread latar. */
    fun setPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = PinHasher.pbkdf2(pin, salt, PinHasher.ITERATIONS)
        prefs.edit()
            .putString(KEY_PIN_SALT, b64(salt))
            .putString(KEY_PIN_HASH, b64(hash))
            .putString(KEY_PIN_ALGO, ALGO_PBKDF2)
            .putInt(KEY_PIN_ITER, PinHasher.ITERATIONS)
            .putInt(KEY_PIN_LENGTH, pin.length)
            .remove(KEY_FAILED)
            .remove(KEY_LOCKED_UNTIL)
            .commit()
    }

    /** Hapus PIN (dan matikan biometrik, karena biometrik hanya pendamping PIN). */
    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_ALGO)
            .remove(KEY_PIN_ITER)
            .remove(KEY_PIN_LENGTH)
            .remove(KEY_FAILED)
            .remove(KEY_LOCKED_UNTIL)
            .putBoolean(KEY_BIOMETRIC, false)
            .commit()
    }

    /**
     * Periksa PIN. Berat: panggil dari thread latar.
     * Bila PIN masih memakai hash lama (SHA-256) dan benar, langsung
     * di-hash ulang dengan PBKDF2.
     */
    fun checkPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null)?.let { unb64(it) } ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null)?.let { unb64(it) } ?: return false
        val algo = prefs.getString(KEY_PIN_ALGO, null)
        return if (algo == ALGO_PBKDF2) {
            val iterations = prefs.getInt(KEY_PIN_ITER, PinHasher.ITERATIONS)
            PinHasher.matches(PinHasher.pbkdf2(pin, salt, iterations), expected)
        } else {
            val ok = PinHasher.matches(PinHasher.legacySha256(pin, salt), expected)
            if (ok) setPin(pin) // migrasi otomatis ke PBKDF2
            ok
        }
    }

    /** True bila PIN masih memakai hash lama (belum pernah dibuka di v1.4). */
    val pinNeedsUpgrade: Boolean
        get() = hasPin && prefs.getString(KEY_PIN_ALGO, null) != ALGO_PBKDF2

    // --- Batas salah PIN: 5x salah -> jeda 30 detik, naik bertahap. ---

    /** Waktu (epoch ms) sampai kapan PIN tidak boleh dicoba; 0 = bebas. */
    val lockedUntil: Long get() = prefs.getLong(KEY_LOCKED_UNTIL, 0L)

    fun recordFailedAttempt() {
        val failed = prefs.getInt(KEY_FAILED, 0) + 1
        val editor = prefs.edit().putInt(KEY_FAILED, failed)
        if (failed >= 5) {
            // 30 dtk, 60 dtk, 120 dtk, ... maks 15 menit.
            val step = (failed - 5).coerceAtMost(5)
            val wait = (30_000L shl step).coerceAtMost(15 * 60_000L)
            editor.putLong(KEY_LOCKED_UNTIL, System.currentTimeMillis() + wait)
        }
        editor.apply()
    }

    fun resetFailedAttempts() {
        prefs.edit().remove(KEY_FAILED).remove(KEY_LOCKED_UNTIL).apply()
    }

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(text: String) = runCatching { Base64.decode(text, Base64.NO_WRAP) }.getOrNull()

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_ACCENT = "accent_index"
        const val KEY_GLASS_BLUR = "glass_blur"
        private const val KEY_LOOK = "look"
        private const val KEY_GLOW = "glow_index"
        private const val KEY_MOVING_LIGHT = "moving_light"
        private const val KEY_TODAY = "today_layout"
        private const val KEY_TODAY_AT = "today_layout_at"
        private const val KEY_SETUP = "setup_state"
        private const val KEY_DRAW_INPUT = "draw_input"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_ALGO = "pin_algo"
        const val KEY_PIN_ITER = "pin_iterations"
        const val KEY_PIN_LENGTH = "pin_length"
        const val KEY_BIOMETRIC = "biometric_enabled"
        const val KEY_FAILED = "pin_failed_attempts"
        const val KEY_LOCKED_UNTIL = "pin_locked_until"
        const val ALGO_PBKDF2 = "pbkdf2-sha256"
        const val KEY_AUTO_LOG = "finance_auto_log"
        const val KEY_AUTO_LOG_SOURCES = "finance_auto_log_sources"
    }
}

/** v3.0: NEW = pemasangan baru, tampilkan perkenalan. OFFER = pengguna lama, cukup ditawari. DONE = sudah atau tidak mau. */
enum class Setup { NEW, OFFER, DONE }

/** Siapa yang menggambar saat kanvas aktif; yang lain menggulir. */
enum class DrawInput(val label: String, val hint: String) {
    AUTO("Otomatis", "Jari menggambar sampai stylus dipakai. Setelah itu jari hanya menggulir."),
    STYLUS("Hanya stylus", "Jari selalu menggulir. Tangan yang menempel di layar tidak menggores."),
    ANY("Jari dan stylus", "Satu jari atau stylus menggambar, dua jari menggulir.")
}
