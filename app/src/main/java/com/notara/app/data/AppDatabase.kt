package com.notara.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.notara.app.CrashReporter
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * Database Room Notara. File-nya tersimpan lokal di penyimpanan aplikasi.
 *
 * v1.4:
 * - Versi 2 (tabel acara kalender) dengan migrasi dari versi 1, schema diekspor.
 * - Database dienkripsi SQLCipher dengan kunci acak yang dibungkus Android
 *   Keystore. Database lama yang belum terenkripsi (notara.db) dipindah SEKALI
 *   ke database terenkripsi (notara-secure.db) oleh [DatabaseEncryption];
 *   file lama baru dihapus setelah salinannya terbukti utuh.
 */
@Database(
    entities = [Note::class, Reminder::class, Event::class],
    version = 2,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun reminderDao(): ReminderDao
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** True bila database yang sedang dipakai terenkripsi. */
        @Volatile
        var isEncrypted: Boolean = false
            private set

        /**
         * Singleton agar Activity, receiver, worker, dan widget memakai
         * database yang sama. Panggilan pertama bisa melakukan migrasi
         * enkripsi (operasi file), jadi sebaiknya dari thread latar.
         */
        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: open(context.applicationContext).also { instance = it }
            }

        private fun open(app: Context): AppDatabase {
            val target = DatabaseEncryption.prepare(app)
            val builder = Room.databaseBuilder(app, AppDatabase::class.java, target.fileName)
                .addMigrations(*Migrations.ALL)
            if (target.passphrase != null) {
                builder.openHelperFactory(SupportOpenHelperFactory(target.passphrase))
            }
            isEncrypted = target.passphrase != null
            CrashReporter.log(
                app,
                "Database dibuka: ${target.fileName} (" +
                    (if (isEncrypted) "terenkripsi" else "TIDAK terenkripsi") + ")"
            )
            return builder.build()
        }
    }
}
