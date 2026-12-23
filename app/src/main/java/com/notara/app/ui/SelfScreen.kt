package com.notara.app.ui

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.CalendarMath
import com.notara.app.ui.kit.BarIconButton
import com.notara.app.ui.kit.LargeTitleScreen
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtSegmented

/**
 * Diri: jurnal dan mood, kebiasaan harian, dan jaga diri. [createRequest] naik saat tombol + ditekan;
 * artinya mengikuti bagian yang sedang dibuka. v3.1: di Jurnal, tombol + langsung membuka halaman curhatan (NotaraRoot).
 */
@Composable
fun SelfScreen(
    vm: SelfViewModel,
    bottomPadding: Dp,
    onOpenSettings: () -> Unit,
    onOpenStudy: () -> Unit = {},
    journal: JournalViewModel,
    /** Seluruh jurnal terkunci dan belum dibuka di kunjungan ini. */
    closed: Boolean, doors: JournalDoors,
    createRequest: Int = 0,
    onCreateHandled: () -> Unit = {}
) {
    val section by vm.section.collectAsStateWithLifecycle()
    var todayKey by remember { mutableIntStateOf(CalendarMath.dayKey(System.currentTimeMillis())) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { todayKey = CalendarMath.dayKey(System.currentTimeMillis()) }
    val listState = rememberLazyListState()

    LargeTitleScreen(
        title = "Diri", modifier = Modifier.imePadding(), listState = listState, bottomPadding = bottomPadding, trailingSpace = 60.dp,
        trailing = { BarIconButton(Icons.Rounded.Settings, "Pengaturan", onClick = onOpenSettings) }
    ) {
        item(key = "segment") {
            NtSegmented(listOf("Jurnal", "Kebiasaan", "Jaga diri"), section, { vm.section.value = it }, Modifier.padding(horizontal = Nt.space.sheet, vertical = 6.dp))
        }
        when (section) {
            0 -> item(key = "journal") { JournalSection(journal, todayKey, closed, doors) }
            1 -> item(key = "habits") { HabitsSection(vm, todayKey, createRequest, onCreateHandled) }
            else -> item(key = "guard") { SelfGuardSection(onOpenStudy, createRequest, onCreateHandled) }
        }
    }
}
