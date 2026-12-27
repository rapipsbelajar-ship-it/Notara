package com.notara.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.notara.app.MainActivity

/** Halaman yang menutupi tab. Urutannya = urutan tumpukan (yang belakangan di atas). */
enum class Layer { SHELF, LETTERS, PROFILE, SETTINGS, STUDY, PDF, VAULT, SYNC, TRASH, SEARCH }

/** v3.1: halaman curhatan yang terbuka. [id] 0 = curhatan baru di hari [dayKey]; [seq] membedakan satu halaman baru dari berikutnya. */
data class DiaryAsk(val seq: Int, val id: Long, val dayKey: Int = 0, val mood: Int = 0, val emotions: String = "", val template: String = "")

/** Posisi pengguna di dalam aplikasi: tab, halaman di atasnya, dan catatan yang terbuka. */
@Stable
class RootNav(tab: Int = MainActivity.SCREEN_TODAY, schedule: Int = MainActivity.SCREEN_REMINDERS, layers: Set<Layer> = emptySet(), note: Long? = null, doc: Long = 0L, beside: Long = 0L, diary: DiaryAsk? = null) {
    /** Nomor layar (MainActivity.SCREEN_*); nilainya dipakai juga oleh notifikasi dan widget. */
    var tab by mutableIntStateOf(tab)
        private set
    /** Bagian Jadwal yang terakhir dibuka (Pengingat atau Kalender). */
    private var schedule by mutableIntStateOf(schedule)
    private var layers by mutableStateOf(layers)

    /** null = tidak ada; 0 = catatan baru; selain itu id catatan. */
    var note by mutableStateOf(note)
        private set
    /** Tetap diingat selama halaman catatan bergeser keluar. */
    var lastNote by mutableStateOf(note ?: 0L)
        private set

    /** Dokumen PDF yang terbuka, dan catatan di sebelahnya (0 = tidak ada). */
    var doc by mutableStateOf(doc)
        private set
    var beside by mutableStateOf(beside)
    fun openDoc(id: Long, note: Long = 0L) { doc = id; beside = note; this.note = null; open(Layer.PDF) }

    /** Halaman curhatan yang terbuka, atau null. */
    var diary by mutableStateOf(diary)
        private set
    /** Tetap diingat selama halamannya bergeser keluar. */
    var lastDiary by mutableStateOf(diary)
        private set
    fun writeDiary(dayKey: Int, mood: Int = 0, emotions: String = "", template: String = "") = enterDiary(DiaryAsk(nextSeq(), 0L, dayKey, mood, emotions, template))
    fun openDiary(id: Long) = enterDiary(DiaryAsk(nextSeq(), id))
    fun closeDiary() { diary = null }
    private fun nextSeq() = (lastDiary?.seq ?: 0) + 1
    private fun enterDiary(ask: DiaryAsk) { lastDiary = ask; diary = ask }

    fun isOpen(layer: Layer) = layer in layers
    fun open(layer: Layer) { layers = layers + layer }
    fun close(layer: Layer) { layers = layers - layer }
    /** Catatan yang ditinggalkan saat mengikuti tautan, untuk kembali satu per satu. */
    private var trail = emptyList<Long>()

    fun openNote(id: Long) { trail = emptyList(); enter(id) }
    /** Ikuti tautan dari catatan [from] ke [to]; tombol kembali membawa ke catatan asalnya. */
    fun followNote(from: Long, to: Long) { if (from != 0L) trail = (trail + from).takeLast(20); enter(to) }
    fun closeNote() {
        val back = trail.lastOrNull()
        trail = trail.dropLast(1)
        if (back != null) enter(back) else note = null
    }
    private fun enter(id: Long) { lastNote = id; note = id }
    val covered get() = note != null || diary != null || layers.isNotEmpty()
    /** Halaman [layer] sedang tertutup halaman lain di atasnya. */
    fun isBehind(layer: Layer) = note != null || diary != null || layers.any { it > layer }

    /** Ke tab [screen], menutup semua yang ada di atasnya. */
    fun go(screen: Int) {
        layers = emptySet()
        note = null
        diary = null
        trail = emptyList()
        show(screen)
    }

    /** Ganti tab tanpa menyentuh halaman di atasnya. */
    fun show(screen: Int) {
        tab = screen
        if (screen in SCHEDULE) schedule = screen
    }

    val tabIndex get() = indexOf(tab)
    /** Ketuk menu bawah. Jadwal kembali ke bagian yang terakhir dibuka. */
    fun select(index: Int) = show(if (TABS[index] in SCHEDULE) (if (tab in SCHEDULE) tab else schedule) else TABS[index])

    companion object {
        /** Layar utama tiap tab, dari kiri. */
        val TABS = listOf(MainActivity.SCREEN_TODAY, MainActivity.SCREEN_NOTES, MainActivity.SCREEN_REMINDERS, MainActivity.SCREEN_FINANCE, MainActivity.SCREEN_SELF)
        private val SCHEDULE = setOf(MainActivity.SCREEN_REMINDERS, MainActivity.SCREEN_CALENDAR)
        fun indexOf(screen: Int) = TABS.indexOf(if (screen in SCHEDULE) MainActivity.SCREEN_REMINDERS else screen).coerceAtLeast(0)
        fun isTab(screen: Int) = screen in TABS || screen in SCHEDULE

        val Saver = listSaver<RootNav, Any>(
            save = { listOf(it.tab, it.schedule, it.layers.joinToString(",") { l -> l.name }, it.note ?: -1L, it.doc, it.beside) + (it.diary?.let { d -> listOf(d.seq, d.id, d.dayKey, d.mood, d.emotions, d.template) } ?: emptyList()) },
            restore = { s ->
                val names = (s[2] as String).split(',')
                RootNav(s[0] as Int, s[1] as Int, Layer.entries.filter { it.name in names }.toSet(), (s[3] as Long).takeIf { it >= 0 }, s[4] as Long, s[5] as Long, if (s.size > 6) DiaryAsk(s[6] as Int, s[7] as Long, s[8] as Int, s[9] as Int, s[10] as String, s[11] as String) else null)
            }
        )
    }
}

@Composable
fun rememberRootNav(): RootNav = rememberSaveable(saver = RootNav.Saver) { RootNav() }
