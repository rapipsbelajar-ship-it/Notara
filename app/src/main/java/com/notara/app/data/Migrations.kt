package com.notara.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migrasi schema Room. Data pengguna TIDAK boleh hilang saat update, jadi
 * setiap kenaikan versi database wajib punya migrasi di sini
 * (fallbackToDestructiveMigration sengaja tidak pernah dipakai).
 *
 * Schema tiap versi diekspor ke app/schemas/ saat build.
 */
object Migrations {

    /** v1 (Notara 1.0–1.3) -> v2 (Notara 1.4): tambah tabel acara kalender. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`notes` TEXT NOT NULL, " +
                    "`location` TEXT NOT NULL, " +
                    "`startAt` INTEGER NOT NULL, " +
                    "`endAt` INTEGER, " +
                    "`allDay` INTEGER NOT NULL, " +
                    "`repeat` TEXT NOT NULL, " +
                    "`alertMinutes` INTEGER NOT NULL, " +
                    "`colorIndex` INTEGER NOT NULL, " +
                    "`reminderId` INTEGER, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`reminderId`) REFERENCES `reminders`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_events_reminderId` ON `events` (`reminderId`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_events_startAt` ON `events` (`startAt`)"
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
