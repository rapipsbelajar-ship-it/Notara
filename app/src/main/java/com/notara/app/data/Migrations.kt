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

    /**
     * v3 (Notara 1.5) -> v4 (Notara 1.6): tambah tabel anggaran, transaksi
     * rutin, dan lampiran foto catatan. Tabel lama tidak disentuh, jadi semua
     * data 1.5 tetap utuh. SQL harus sama dengan schema Room 4.json.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `budgets` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`category` TEXT NOT NULL, " +
                    "`monthlyLimit` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_category` ON `budgets` (`category`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `recurring_tx` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`type` TEXT NOT NULL, " +
                    "`amount` INTEGER NOT NULL, " +
                    "`category` TEXT NOT NULL, " +
                    "`wallet` TEXT NOT NULL, " +
                    "`toWallet` TEXT NOT NULL, " +
                    "`repeat` TEXT NOT NULL, " +
                    "`anchorAt` INTEGER NOT NULL, " +
                    "`nextDueAt` INTEGER NOT NULL, " +
                    "`remindDaysBefore` INTEGER NOT NULL, " +
                    "`remindedForDue` INTEGER NOT NULL, " +
                    "`dueNotifiedFor` INTEGER NOT NULL, " +
                    "`autoLog` INTEGER NOT NULL, " +
                    "`enabled` INTEGER NOT NULL, " +
                    "`lastLoggedAt` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_recurring_tx_nextDueAt` ON `recurring_tx` (`nextDueAt`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `note_attachments` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`noteId` INTEGER NOT NULL, " +
                    "`fileName` TEXT NOT NULL, " +
                    "`mimeType` TEXT NOT NULL, " +
                    "`width` INTEGER NOT NULL, " +
                    "`height` INTEGER NOT NULL, " +
                    "`sizeBytes` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_note_attachments_noteId` ON `note_attachments` (`noteId`)"
            )
        }
    }

    /**
     * v4 (Notara 1.6–1.8) -> v5 (Notara 1.9): tambah target tabungan (+ setoran) dan
     * utang piutang (+ pembayaran). Hanya CREATE TABLE; tabel lama tidak disentuh.
     * SQL harus sama dengan schema Room 5.json (dicek MigrationSchemaTest di CI).
     */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `savings_goals` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`targetAmount` INTEGER NOT NULL, " +
                    "`deadline` INTEGER NOT NULL, " +
                    "`iconIndex` INTEGER NOT NULL, " +
                    "`remindRepeat` TEXT NOT NULL, " +
                    "`remindAt` INTEGER NOT NULL, " +
                    "`remindAmount` INTEGER NOT NULL, " +
                    "`reminderId` INTEGER, " +
                    "`archived` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`reminderId`) REFERENCES `reminders`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_savings_goals_reminderId` ON `savings_goals` (`reminderId`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `savings_deposits` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`goalId` INTEGER NOT NULL, " +
                    "`amount` INTEGER NOT NULL, " +
                    "`note` TEXT NOT NULL, " +
                    "`occurredAt` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`goalId`) REFERENCES `savings_goals`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_savings_deposits_goalId` ON `savings_deposits` (`goalId`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `debts` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`direction` TEXT NOT NULL, " +
                    "`person` TEXT NOT NULL, " +
                    "`amount` INTEGER NOT NULL, " +
                    "`note` TEXT NOT NULL, " +
                    "`startedAt` INTEGER NOT NULL, " +
                    "`dueAt` INTEGER NOT NULL, " +
                    "`remindDaysBefore` INTEGER NOT NULL, " +
                    "`reminderId` INTEGER, " +
                    "`settledAt` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`reminderId`) REFERENCES `reminders`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_debts_reminderId` ON `debts` (`reminderId`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `debt_payments` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`debtId` INTEGER NOT NULL, " +
                    "`amount` INTEGER NOT NULL, " +
                    "`note` TEXT NOT NULL, " +
                    "`paidAt` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_debt_payments_debtId` ON `debt_payments` (`debtId`)"
            )
        }
    }

    /**
     * v2.0: versi 5 -> 6. Hanya tabel baru (jurnal, kebiasaan, catatan rahasia,
     * rekaman suara); tabel lama tidak disentuh, jadi data 1.9 tetap utuh.
     */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `journal_entries` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`dayKey` INTEGER NOT NULL, " +
                    "`mood` INTEGER NOT NULL, " +
                    "`text` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_journal_entries_dayKey` ON `journal_entries` (`dayKey`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `habits` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`iconIndex` INTEGER NOT NULL, " +
                    "`remindMinutes` INTEGER NOT NULL, " +
                    "`reminderId` INTEGER, " +
                    "`archived` INTEGER NOT NULL, " +
                    "`sortOrder` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`reminderId`) REFERENCES `reminders`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_habits_reminderId` ON `habits` (`reminderId`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `habit_checks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`habitId` INTEGER NOT NULL, " +
                    "`dayKey` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_checks_habitId_dayKey` ON `habit_checks` (`habitId`, `dayKey`)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `secret_notes` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`payload` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `voice_notes` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`noteId` INTEGER NOT NULL, " +
                    "`fileName` TEXT NOT NULL, " +
                    "`durationMs` INTEGER NOT NULL, " +
                    "`sizeBytes` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_voice_notes_noteId` ON `voice_notes` (`noteId`)"
            )
        }
    }

    /**
     * v2.1: versi 6 -> 7. Tabel baru (mata pelajaran, jadwal, tugas, sesi fokus,
     * hari bersih, teks Diri) + kolom suara pengingat. Data lama tidak disentuh.
     */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `reminders` ADD COLUMN `soundUri` TEXT")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `subjects` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`colorIndex` INTEGER NOT NULL, " +
                    "`teacher` TEXT NOT NULL, " +
                    "`sortOrder` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `class_slots` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`subjectId` INTEGER NOT NULL, " +
                    "`dayOfWeek` INTEGER NOT NULL, " +
                    "`startMinute` INTEGER NOT NULL, " +
                    "`endMinute` INTEGER NOT NULL, " +
                    "`room` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_class_slots_subjectId` ON `class_slots` (`subjectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_class_slots_dayOfWeek` ON `class_slots` (`dayOfWeek`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `school_tasks` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`subjectId` INTEGER, " +
                    "`title` TEXT NOT NULL, " +
                    "`notes` TEXT NOT NULL, " +
                    "`dueAt` INTEGER NOT NULL, " +
                    "`remindBefore` INTEGER NOT NULL, " +
                    "`reminderId` INTEGER, " +
                    "`done` INTEGER NOT NULL, " +
                    "`doneAt` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`reminderId`) REFERENCES `reminders`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_school_tasks_subjectId` ON `school_tasks` (`subjectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_school_tasks_reminderId` ON `school_tasks` (`reminderId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_school_tasks_dueAt` ON `school_tasks` (`dueAt`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `focus_sessions` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`subjectId` INTEGER, " +
                    "`startedAt` INTEGER NOT NULL, " +
                    "`plannedMinutes` INTEGER NOT NULL, " +
                    "`endedAt` INTEGER NOT NULL, " +
                    "`actualMinutes` INTEGER NOT NULL, " +
                    "`completed` INTEGER NOT NULL, " +
                    "`endedBy` TEXT NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_focus_sessions_startedAt` ON `focus_sessions` (`startedAt`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `clean_events` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`at` INTEGER NOT NULL, " +
                    "`kind` TEXT NOT NULL, " +
                    "`note` TEXT NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_clean_events_at` ON `clean_events` (`at`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `self_texts` (" +
                    "`key` TEXT NOT NULL, " +
                    "`text` TEXT NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`key`))"
            )
        }
    }

    /** v2.4: mode alarm per pengingat (kolom baru, data lama = pengingat biasa). */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `reminders` ADD COLUMN `alarm` INTEGER NOT NULL DEFAULT 0")
        }
    }

    /**
     * v2.6: titik awal pengulangan pengingat. Baris lama = 0 (tanggal aslinya tidak tersimpan,
     * jadi tidak ditebak), kecuali pengingat setoran tabungan: tanggal aslinya ada di targetnya.
     */
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `reminders` ADD COLUMN `anchorAt` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "UPDATE `reminders` SET `anchorAt` = " +
                    "(SELECT g.`remindAt` FROM `savings_goals` g WHERE g.`reminderId` = `reminders`.`id`) " +
                    "WHERE `repeat` <> 'NONE' AND EXISTS " +
                    "(SELECT 1 FROM `savings_goals` g WHERE g.`reminderId` = `reminders`.`id` AND g.`remindAt` > 0)"
            )
        }
    }

    /**
     * v2.8: tempat sampah (deletedAt di catatan & catatan rahasia, 0 = aktif), coretan, dan
     * stiker. Hanya menambah kolom & tabel; isi catatan lama tidak disentuh.
     */
    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `notes` ADD COLUMN `deletedAt` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `secret_notes` ADD COLUMN `deletedAt` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `note_ink` (" +
                    "`noteId` INTEGER NOT NULL, " +
                    "`data` BLOB NOT NULL, " +
                    "`strokes` INTEGER NOT NULL, " +
                    "`stickerKeys` TEXT NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`noteId`), " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `stickers` (" +
                    "`key` TEXT NOT NULL, " +
                    "`mimeType` TEXT NOT NULL, " +
                    "`width` INTEGER NOT NULL, " +
                    "`height` INTEGER NOT NULL, " +
                    "`sizeBytes` INTEGER NOT NULL, " +
                    "`animated` INTEGER NOT NULL, " +
                    "`starred` INTEGER NOT NULL, " +
                    "`usedAt` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`key`))"
            )
        }
    }

    /**
     * v3.0: hanya tabel baru (huruf & kertas catatan, versi, template, tautan tugas, teks foto, kartu
     * hafalan, PDF, profil, memori, hitungan pemakaian, dan huruf pribadi). Tabel lama tidak diubah.
     */
    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `note_meta` (`noteId` INTEGER NOT NULL, `format` TEXT NOT NULL, `favorite` INTEGER NOT NULL, " +
                    "`locked` INTEGER NOT NULL, `subjectId` INTEGER, `searchText` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`noteId`), " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_meta_subjectId` ON `note_meta` (`subjectId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `note_versions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `noteId` INTEGER NOT NULL, " +
                    "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `format` TEXT NOT NULL, `ink` BLOB, `createdAt` INTEGER NOT NULL, " +
                    "`reason` TEXT NOT NULL, FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_versions_noteId` ON `note_versions` (`noteId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `note_templates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                    "`content` TEXT NOT NULL, `format` TEXT NOT NULL, `ink` BLOB, `createdAt` INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `note_links` (`noteId` INTEGER NOT NULL, `taskId` INTEGER NOT NULL, PRIMARY KEY(`noteId`, `taskId`), " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`taskId`) REFERENCES `school_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_links_taskId` ON `note_links` (`taskId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `photo_texts` (`attachmentId` INTEGER NOT NULL, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`attachmentId`), " +
                    "FOREIGN KEY(`attachmentId`) REFERENCES `note_attachments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `flashcards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `noteId` INTEGER, `subjectId` INTEGER, " +
                    "`front` TEXT NOT NULL, `back` TEXT NOT NULL, `box` INTEGER NOT NULL, `dueAt` INTEGER NOT NULL, `lastAt` INTEGER NOT NULL, " +
                    "`reviews` INTEGER NOT NULL, `lapses` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_noteId` ON `flashcards` (`noteId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_subjectId` ON `flashcards` (`subjectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_dueAt` ON `flashcards` (`dueAt`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `pdf_docs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                    "`fileName` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `pages` INTEGER NOT NULL, `noteId` INTEGER, `subjectId` INTEGER, " +
                    "`lastPage` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `openedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_docs_noteId` ON `pdf_docs` (`noteId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_pdf_docs_subjectId` ON `pdf_docs` (`subjectId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `pdf_ink` (`docId` INTEGER NOT NULL, `page` INTEGER NOT NULL, `data` BLOB NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`docId`, `page`), " +
                    "FOREIGN KEY(`docId`) REFERENCES `pdf_docs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `personal` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `memories` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                    "`enabled` INTEGER NOT NULL, `since` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `usage_stats` (`kind` TEXT NOT NULL, `dayKey` INTEGER NOT NULL, `hour` INTEGER NOT NULL, " +
                    "`count` INTEGER NOT NULL, PRIMARY KEY(`kind`, `dayKey`, `hour`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `fonts` (`key` TEXT NOT NULL, `name` TEXT NOT NULL, `fileName` TEXT NOT NULL, " +
                    "`sizeBytes` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`key`))"
            )
        }
    }

    /**
     * v3.1: jurnal banyak halaman. Hanya tabel baru; isi jurnal lama dipindah utuh oleh [JournalMove] di transaksi yang
     * sama, dan dibatalkan seluruhnya bila ada satu hari saja yang tidak sampai.
     */
    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `journal_pages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dayKey` INTEGER NOT NULL, `at` INTEGER NOT NULL, " +
                    "`offsetMin` INTEGER NOT NULL, `title` TEXT NOT NULL, `text` TEXT NOT NULL, `format` TEXT NOT NULL, `mood` INTEGER NOT NULL, `emotions` TEXT NOT NULL, " +
                    "`causes` TEXT NOT NULL, `selfNote` TEXT NOT NULL, `template` TEXT NOT NULL, `favorite` INTEGER NOT NULL, `locked` INTEGER NOT NULL, `recall` INTEGER NOT NULL, " +
                    "`deletedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_pages_dayKey` ON `journal_pages` (`dayKey`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_pages_deletedAt` ON `journal_pages` (`deletedAt`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `mood_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dayKey` INTEGER NOT NULL, `at` INTEGER NOT NULL, " +
                    "`offsetMin` INTEGER NOT NULL, `mood` INTEGER NOT NULL, `emotions` TEXT NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_mood_logs_dayKey` ON `mood_logs` (`dayKey`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `journal_media` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pageId` INTEGER NOT NULL, `voice` INTEGER NOT NULL, " +
                    "`fileName` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`pageId`) REFERENCES `journal_pages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_journal_media_pageId` ON `journal_media` (`pageId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `future_letters` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                    "`openDay` INTEGER NOT NULL, `openedAt` INTEGER NOT NULL, `reminderId` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
            )
            JournalMove.run(db)
        }
    }

    /** v3.2: nilai dan rencana ujian. Hanya tabel baru, isi yang sudah ada tidak disentuh. */
    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `exams` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `subjectId` INTEGER, `title` TEXT NOT NULL, `at` INTEGER NOT NULL, " +
                    "`days` INTEGER NOT NULL, `remind` INTEGER NOT NULL, `eventId` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                    "FOREIGN KEY(`eventId`) REFERENCES `events`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exams_subjectId` ON `exams` (`subjectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exams_eventId` ON `exams` (`eventId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `exam_topics` (`taskId` INTEGER NOT NULL, `examId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `review` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`taskId`), " +
                    "FOREIGN KEY(`taskId`) REFERENCES `school_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`examId`) REFERENCES `exams`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_exam_topics_examId` ON `exam_topics` (`examId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `grades` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `subjectId` INTEGER NOT NULL, `title` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                    "`score` REAL NOT NULL, `maxScore` REAL NOT NULL, `at` INTEGER NOT NULL, `examId` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                    "FOREIGN KEY(`examId`) REFERENCES `exams`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_grades_subjectId` ON `grades` (`subjectId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_grades_examId` ON `grades` (`examId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `grade_plans` (`subjectId` INTEGER NOT NULL, `target` REAL NOT NULL, `weights` TEXT NOT NULL, `upcoming` TEXT NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`subjectId`), " +
                    "FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
}
