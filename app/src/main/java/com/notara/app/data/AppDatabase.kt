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
 *
 * v1.5: versi 3 (tabel catatan keuangan `finance_tx`) dengan migrasi 2 -> 3,
 * jadi data 1.4 tetap utuh saat aplikasi diinstall menimpa.
 *
 * v1.6: versi 4 (anggaran, transaksi rutin, lampiran foto) dengan migrasi 3 -> 4.
 * v1.9: versi 5 (target tabungan, utang piutang) dengan migrasi 4 -> 5.
 * v2.0: versi 6 (jurnal, kebiasaan, catatan rahasia, rekaman suara) dengan migrasi 5 -> 6.
 * v2.1: versi 7 (pelajaran, jadwal, tugas, sesi fokus, hari bersih, suara pengingat) dengan migrasi 6 -> 7.
 * v2.4: versi 8 (mode alarm di pengingat) dengan migrasi 7 -> 8.
 * v2.6: versi 9 (titik awal pengulangan pengingat) dengan migrasi 8 -> 9.
 * v2.8: versi 10 (tempat sampah, coretan, stiker) dengan migrasi 9 -> 10.
 * v3.0: versi 11 (tabel baru saja, lihat Entities30) dengan migrasi 10 -> 11.
 * v3.1: versi 12 (jurnal banyak halaman, lihat Entities31) dengan migrasi 11 -> 12.
 * v3.2: versi 13 (nilai dan rencana ujian, lihat Entities32) dengan migrasi 12 -> 13.
 */
@Database(
    entities = [
        Note::class, Reminder::class, Event::class, FinanceTx::class,
        Budget::class, RecurringTx::class, NoteAttachment::class,
        // v1.9
        SavingsGoal::class, SavingsDeposit::class, Debt::class, DebtPayment::class,
        // v2.0
        JournalEntry::class, Habit::class, HabitCheck::class, SecretNote::class, VoiceNote::class,
        // v2.1
        Subject::class, ClassSlot::class, SchoolTask::class, FocusSession::class, CleanEvent::class, SelfText::class,
        // v2.8
        NoteInk::class, Sticker::class,
        // v3.0
        NoteMeta::class, NoteVersion::class, UserTemplate::class, NoteLink::class, PhotoText::class, Flashcard::class,
        PdfDoc::class, PdfInk::class, PersonalValue::class, Memory::class, UsageStat::class, UserFont::class,
        // v3.1 (JournalEntry tetap ada sebagai tabel asal pindahan, isinya kosong sesudah migrasi)
        JournalPage::class, MoodLog::class, JournalMedia::class, FutureLetter::class,
        // v3.2
        Grade::class, GradePlan::class, Exam::class, ExamTopic::class
    ],
    version = 13,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun reminderDao(): ReminderDao
    abstract fun eventDao(): EventDao
    abstract fun financeDao(): FinanceDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun savingsDao(): SavingsDao
    abstract fun debtDao(): DebtDao
    abstract fun diaryDao(): DiaryDao
    abstract fun habitDao(): HabitDao
    abstract fun secretDao(): SecretDao
    abstract fun voiceDao(): VoiceDao
    abstract fun studyDao(): StudyDao
    abstract fun focusDao(): FocusDao
    abstract fun cleanDao(): CleanDao
    abstract fun inkDao(): InkDao
    abstract fun stickerDao(): StickerDao
    abstract fun metaDao(): NoteMetaDao
    abstract fun learnDao(): LearnDao
    abstract fun personalDao(): PersonalDao
    abstract fun fontDao(): FontDao
    abstract fun schoolDao(): SchoolDao

    companion object {
        private const val LEARN_DELAY_MS = 5_000L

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

        /**
         * v2.3: hanya untuk tes JVM (gambar layar di CI): pakai database di memori.
         * Tidak pernah dipanggil oleh aplikasi.
         */
        @androidx.annotation.VisibleForTesting
        fun useForTests(db: AppDatabase) {
            synchronized(this) {
                instance = db
                isEncrypted = false
            }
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
                    (if (isEncrypted) "terenkripsi" else "TIDAK terenkripsi") + (if (target.quick) ", kunci cepat" else "") + ")"
            )
            target.learn?.let { learn ->
                // Menunggu sebentar supaya tidak berebut prosesor dengan layar pertama.
                Thread({ Thread.sleep(LEARN_DELAY_MS); learn() }, "kunci-cepat")
                    .apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
            }
            return builder.build()
        }
    }
}
