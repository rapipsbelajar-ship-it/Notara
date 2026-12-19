package com.notara.app.data

import android.content.Context
import com.notara.app.reminder.ReminderScheduler
import com.notara.app.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.notara.app.CrashReporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import androidx.room.withTransaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Satu pintu ke data Notara untuk semua ViewModel (v1.4).
 * Database dibuka malas di thread IO (pembukaan pertama bisa memigrasi
 * enkripsi), jadi UI tidak pernah membuka database di main thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class NotaraRepository private constructor(private val app: Context) {

    private fun db(): AppDatabase = AppDatabase.get(app)

    /**
     * Pesan galat database yang perlu ditampilkan (mis. kunci enkripsi
     * tidak bisa dibuka). Null = normal.
     */
    val dbError = MutableStateFlow<String?>(null)

    /** Pesan singkat untuk Toast (simpan gagal, dsb). */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private fun <T> dbFlow(default: T, block: (AppDatabase) -> Flow<T>): Flow<T> =
        flow { emitAll(block(db())) }
            .catch { error ->
                CrashReporter.logError(app, "Gagal membaca database", error)
                dbError.value = error.message ?: error.javaClass.simpleName
                emit(default)
            }
            .flowOn(Dispatchers.IO)

    val notes: Flow<List<Note>> = dbFlow(emptyList()) { it.noteDao().observeAll() }
    val reminders: Flow<List<Reminder>> = dbFlow(emptyList()) { it.reminderDao().observeAll() }
    val events: Flow<List<Event>> = dbFlow(emptyList()) { it.eventDao().observeAll() }

    fun searchNotes(query: String): Flow<List<Note>> =
        if (query.isBlank()) notes else dbFlow(emptyList()) { it.noteDao().search(query.trim()) }

    /** Status enkripsi untuk layar Tentang (membuka database bila belum). */
    suspend fun encryptionStatus(): Boolean = withContext(Dispatchers.IO) {
        runCatching { db(); AppDatabase.isEncrypted }.getOrDefault(false)
    }

    // ---------------- Catatan ----------------

    /** Simpan catatan; kembalikan id-nya (id baru untuk catatan baru). */
    suspend fun saveNote(note: Note): Long = withContext(Dispatchers.IO) {
        val dao = db().noteDao()
        if (note.id == 0L) dao.insert(note) else {
            dao.update(note); note.id
        }
    }

    suspend fun deleteNote(note: Note) = withContext(Dispatchers.IO) {
        db().noteDao().delete(note)
        WidgetUpdater.updateAll(app)
    }

    // ---------------- Pengingat ----------------

    suspend fun saveReminder(reminder: Reminder): Long = withContext(Dispatchers.IO) {
        val dao = db().reminderDao()
        val saved = if (reminder.id == 0L) {
            reminder.copy(id = dao.insert(reminder))
        } else {
            dao.update(reminder); reminder
        }
        ReminderScheduler.schedule(app, saved)
        WidgetUpdater.updateAll(app)
        saved.id
    }

    suspend fun deleteReminder(reminder: Reminder) = withContext(Dispatchers.IO) {
        ReminderScheduler.cancel(app, reminder.id)
        db().reminderDao().delete(reminder)
        WidgetUpdater.updateAll(app)
    }

    /**
     * Tandai selesai (ala daftar tugas): pengingat sekali jadi nonaktif;
     * pengingat berulang maju ke kemunculan berikutnya.
     */
    suspend fun completeReminder(reminder: Reminder) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val updated = if (reminder.repeatType == RepeatType.NONE) {
            reminder.copy(enabled = false)
        } else {
            val from = maxOf(now, reminder.triggerAt) + 1
            val next = ReminderScheduler.nextTriggerFrom(reminder, from)
            if (next == null) reminder.copy(enabled = false) else reminder.copy(triggerAt = next)
        }
        saveReminder(updated)
    }

    // ---------------- Acara kalender ----------------

    /**
     * Simpan acara dan sinkronkan peringatannya: bila [Event.alertMinutes]
     * >= 0, acara punya satu baris [Reminder] terkait yang dijadwalkan lewat
     * AlarmManager yang sama (notifikasi bersuara + snooze + jadwal ulang
     * setelah reboot).
     */
    suspend fun saveEvent(event: Event): Long = withContext(Dispatchers.IO) {
        val database = db()
        val eventDao = database.eventDao()
        val reminderDao = database.reminderDao()
        val now = System.currentTimeMillis()

        var saved = event.copy(updatedAt = now)
        val id = if (saved.id == 0L) eventDao.insert(saved) else {
            eventDao.update(saved); saved.id
        }
        saved = saved.copy(id = id)

        val linked = saved.reminderId?.let { reminderDao.getById(it) }
        if (saved.alertMinutes >= 0) {
            val nextAlert = CalendarMath.nextAlertTime(saved, now)
            val base = linked ?: Reminder(title = "", triggerAt = 0L)
            val reminder = base.copy(
                title = saved.title.ifBlank { "Acara" },
                description = alertDescription(saved),
                triggerAt = nextAlert ?: (saved.startAt - saved.alertMinutes * 60_000L),
                repeat = saved.repeat,
                enabled = nextAlert != null
            )
            val reminderId = if (linked == null) reminderDao.insert(reminder) else {
                reminderDao.update(reminder); reminder.id
            }
            if (saved.reminderId != reminderId) {
                saved = saved.copy(reminderId = reminderId)
                eventDao.update(saved)
            }
            ReminderScheduler.schedule(app, reminder.copy(id = reminderId))
        } else if (linked != null) {
            ReminderScheduler.cancel(app, linked.id)
            reminderDao.delete(linked)
            saved = saved.copy(reminderId = null)
            eventDao.update(saved)
        }
        WidgetUpdater.updateAll(app)
        saved.id
    }

    suspend fun deleteEvent(event: Event) = withContext(Dispatchers.IO) {
        val database = db()
        event.reminderId?.let { rid ->
            ReminderScheduler.cancel(app, rid)
            database.reminderDao().getById(rid)?.let { database.reminderDao().delete(it) }
        }
        database.eventDao().delete(event)
        WidgetUpdater.updateAll(app)
    }

    // ---------------- Backup ----------------

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val database = db()
        Backup.toJson(
            database.noteDao().getAll(),
            database.reminderDao().getAll(),
            database.eventDao().getAll()
        )
    }

    /** Ganti SEMUA data dengan isi backup. Mengembalikan ringkasan. */
    suspend fun importJson(text: String): Backup.Parsed = withContext(Dispatchers.IO) {
        val parsed = Backup.fromJson(text)
        val database = db()
        database.reminderDao().getAll().forEach { ReminderScheduler.cancel(app, it.id) }
        database.withTransaction {
            // Urutan hapus mengikuti kaitan: acara -> pengingat -> catatan.
            database.eventDao().deleteAll()
            database.reminderDao().deleteAll()
            database.noteDao().deleteAll()
            parsed.notes.forEach { database.noteDao().insert(it) }
            parsed.reminders.forEach { database.reminderDao().insert(it) }
            parsed.events.forEach { database.eventDao().insert(it) }
        }
        ReminderScheduler.rescheduleAll(app)
        WidgetUpdater.updateAll(app)
        parsed
    }

    private fun alertDescription(event: Event): String {
        val locale = Locale("id", "ID")
        val time = if (event.allDay) "Sepanjang hari" else
            SimpleDateFormat("HH.mm", locale).format(Date(event.startAt))
        return buildString {
            append("Acara kalender · ").append(time)
            if (event.location.isNotBlank()) append(" · ").append(event.location.trim())
        }
    }

    companion object {
        @Volatile
        private var instance: NotaraRepository? = null

        fun get(context: Context): NotaraRepository =
            instance ?: synchronized(this) {
                instance ?: NotaraRepository(context.applicationContext).also { instance = it }
            }
    }
}
