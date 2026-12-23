package com.notara.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Causes
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.SectionDivider

private const val WIPE_WORD = "hapus"

/** v3.1: siapa yang boleh melihat jurnal, apa yang boleh muncul lagi, dan cara menghapusnya. */
@Composable
internal fun JournalPrivacyPage(vm: AppViewModel, journal: JournalViewModel, backupVm: BackupViewModel, onUnlock: () -> Unit) {
    val c = Nt.colors
    val settings by journal.settings.collectAsStateWithLifecycle()
    val hasPin by vm.hasPin.collectAsStateWithLifecycle()
    val own by journal.ownCauses.collectAsStateWithLifecycle()
    val trash by journal.trash.collectAsStateWithLifecycle()
    val backup by backupVm.state.collectAsStateWithLifecycle()
    var needPin by remember { mutableStateOf(false) }
    var bin by remember { mutableStateOf(false) }
    var wipe by remember { mutableStateOf(false) }
    val s = settings ?: return
    // Pilihan di sini bisa membuka jurnal, jadi ikut dijaga kuncinya.
    if (s.lockAll && hasPin && !journal.opened) { EmptyState("Jurnalmu terkunci", "Buka dulu untuk mengubah pilihannya.", action = "Buka jurnal", onAction = onUnlock); return }

    fun lockAll(on: Boolean) = journal.saveSettings { it.copy(lockAll = on) }.also { journal.opened = true }
    Column {
    NtSection(header = "Yang bisa melihat", footer = "Semua jurnal disimpan terenkripsi di HP ini. Tidak ada yang dikirim ke AI, iklan, atau pelacak, dan notifikasinya tidak pernah menyebut isi.") {
        NtRow(
            "Kunci seluruh jurnal", subtitle = if (hasPin) "Halaman Jurnal minta PIN atau sidik jari tiap Notara dibuka lagi" else "Pasang PIN Notara dulu untuk memakainya", icon = Icons.Rounded.Lock,
            trailing = { NtSwitch(s.lockAll && hasPin, { on -> if (on && !hasPin) needPin = true else lockAll(on) }) }
        )
        SectionDivider(56.dp)
        NtRow(
            "Sembunyikan di aplikasi terakhir", subtitle = "Pratinjau Notara kosong selama Jurnal terbuka" + if (android.os.Build.VERSION.SDK_INT < 33) ". Di versi Android ini, layarnya juga jadi tidak bisa difoto" else "", icon = Icons.Rounded.VisibilityOff,
            trailing = { NtSwitch(s.hideRecents, { on -> journal.saveSettings { it.copy(hideRecents = on) } }) }
        )
        SectionDivider(56.dp)
        NtRow(
            "Ikut dicari", subtitle = if (s.inSearch) "Curhatan muncul di Cari semua data, kecuali yang terkunci" else "Curhatan tidak muncul di Cari semua data", icon = Icons.Rounded.Search,
            trailing = { NtSwitch(s.inSearch, { on -> journal.saveSettings { it.copy(inSearch = on) } }) }
        )
    }
    NtSection(header = "Backup", footer = "Berlaku untuk backup otomatis dan Google Drive, dan jadi pilihan awal saat membuat file sendiri. Backup di Google Drive selalu terenkripsi.") {
        NtRow("Sertakan jurnal", icon = Icons.Rounded.Backup, subtitle = if (backup.includeJournal) "Ikut dipulihkan kalau ganti HP" else "Jurnal hanya ada di HP ini", trailing = { NtSwitch(backup.includeJournal, backupVm::setIncludeJournal) })
    }
    NtSection(header = "Halaman Jurnal") {
        NtRow(
            "Kenangan", subtitle = "Curhatan seminggu, sebulan, dan setahun lalu, serta favoritmu", icon = Icons.Rounded.HistoryEdu,
            trailing = { NtSwitch(s.recall, { on -> journal.saveSettings { it.copy(recall = on) } }) }
        )
        SectionDivider(56.dp)
        NtRow(
            "Kenangan dari hari yang berat", subtitle = "Kalau dinyalakan, isinya tetap tertutup sampai kamu ketuk", icon = Icons.Rounded.WaterDrop, enabled = s.recall,
            trailing = { NtSwitch(s.recall && s.recallHeavy, { on -> journal.saveSettings { it.copy(recallHeavy = on) } }, enabled = s.recall) }
        )
        SectionDivider(56.dp)
        NtRow(
            "Pemandangan ikut jam", subtitle = "Pagi, siang, sore, dan malam. Geraknya berhenti kalau animasi HP dimatikan", icon = Icons.Rounded.Landscape,
            trailing = { NtSwitch(s.sceneHours, { on -> journal.saveSettings { it.copy(sceneHours = on) } }) }
        )
    }
    if (own.isNotEmpty()) NtSection(header = "Kategori buatanmu", footer = "Menghapus kategori tidak mengubah curhatan yang sudah memakainya.") {
        own.forEachIndexed { i, k ->
            if (i > 0) SectionDivider()
            NtRow(Causes.label(k), trailing = { BarIconButton(Icons.Rounded.Close, "Hapus kategori ${Causes.label(k)}", tint = c.secondaryLabel) { journal.removeCause(k) } })
        }
    }
    NtSection {
        NtRow("Baru dihapus", icon = Icons.Rounded.DeleteOutline, value = if (trash.isEmpty()) "Kosong" else "${trash.size}", chevron = true) { bin = true }
        SectionDivider(56.dp)
        NtRow("Hapus semua jurnal", subtitle = "Curhatan, suasana hati, foto, rekaman, dan surat", icon = Icons.Rounded.DeleteForever, iconColor = c.red, titleColor = c.red) { wipe = true }
    }
    }

    if (needPin) PinFlowSheet(PinFlow.SET, vm) { message -> needPin = false; if (message != null) { journal.say(message); lockAll(true) } }
    if (bin) DiaryBin(trash, journal) { bin = false }
    if (wipe) {
        var typed by remember { mutableStateOf("") }
        val sure = typed.trim().equals(WIPE_WORD, ignoreCase = true)
        NtDialog("Hapus semua jurnal?", { wipe = false }, buttons = {
            BarTextButton("Batal", color = c.secondaryLabel) { wipe = false }
            BarTextButton("Hapus selamanya", bold = true, enabled = sure, color = c.red) { if (sure) { wipe = false; journal.wipe { journal.say("Semua jurnal sudah dihapus dari HP ini") } } }
        }) {
            Text(
                "Semua curhatan, catatan suasana hati, foto, rekaman, dan surat di HP ini hilang selamanya, termasuk yang ada di Baru dihapus. Jurnal di file backup lama tidak ikut terhapus.",
                fontSize = Nt.size.callout, color = c.secondaryLabel
            )
            Text("Ketik \"$WIPE_WORD\" kalau sudah yakin.", fontSize = Nt.size.callout, color = c.label, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
            SoftField(typed, { typed = it }, WIPE_WORD, min = 48.dp, limit = 12, serif = false)
        }
    }
}
