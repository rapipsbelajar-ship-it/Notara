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

    /**
     * v2 (Notara 1.4) -> v3 (Notara 1.5): tambah tabel catatan keuangan.
     * SQL ini harus sama persis dengan yang dibuat Room untuk [FinanceTx]
     * (lihat app/schemas/.../3.json) karena Room memvalidasi tabel setelah migrasi.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `finance_tx` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`type` TEXT NOT NULL, " +
                    "`amount` INTEGER NOT NULL, " +
                    "`category` TEXT NOT NULL, " +
                    "`wallet` TEXT NOT NULL, " +
                    "`toWallet` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL, " +
                    "`occurredAt` INTEGER NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`pending` INTEGER NOT NULL, " +
                    "`rawText` TEXT NOT NULL, " +
                    "`dedupKey` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_finance_tx_occurredAt` ON `finance_tx` (`occurredAt`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_finance_tx_dedupKey` ON `finance_tx` (`dedupKey`)"
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
