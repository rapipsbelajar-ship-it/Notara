package com.notara.app.ui

import com.notara.app.ui.kit.Nt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.notara.app.data.Event
import com.notara.app.data.FinanceTx
import com.notara.app.data.GlobalSearch
import com.notara.app.data.Money
import com.notara.app.data.Reminder
import com.notara.app.data.TxType
import com.notara.app.ui.kit.BarTextButton
import com.notara.app.ui.kit.EmptyState
import com.notara.app.ui.kit.Hairline
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.SectionHeader
import com.notara.app.ui.kit.groupedCell
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * v1.8: satu kolom cari untuk catatan, pengingat, acara kalender, dan transaksi.
 * Pencarian berjalan di HP (data sudah ada di memori), hasil dikelompokkan per jenis.
 */
@Composable
fun GlobalSearchScreen(
    notesVm: NotesViewModel,
    remindersVm: RemindersViewModel,
    calendarVm: CalendarViewModel,
    financeVm: FinanceViewModel,
    onClose: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenReminder: (Reminder) -> Unit,
    onOpenEvent: (Event) -> Unit,
    onOpenTx: (FinanceTx) -> Unit
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    val focusManager = LocalFocusManager.current
    val notes by notesVm.allNotes.collectAsStateWithLifecycle()
    val reminders by remindersVm.reminders.collectAsStateWithLifecycle()
    val events by calendarVm.events.collectAsStateWithLifecycle()
    val txs by financeVm.transactions.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(250) // tunggu animasi masuk agar keyboard tidak tersendat
        runCatching { focusRequester.requestFocus() }
    }

    val results by produceState(GlobalSearch.EMPTY, query, notes, reminders, events, txs) {
        if (query.isNotBlank()) delay(120)
        value = withContext(Dispatchers.Default) {
            GlobalSearch.search(query, notes.orEmpty(), reminders.orEmpty(), events, txs.orEmpty())
        }
    }

    Column(Modifier.fillMaxSize().background(c.groupedBackground)) {
        Column(Modifier.background(c.bar).statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(Nt.shape.small)
                        .background(c.fill)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("Cari catatan, acara, transaksi", color = c.secondaryLabel, fontSize = Nt.size.body, maxLines = 1)
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = c.label, fontSize = Nt.size.body),
                            cursorBrush = SolidColor(c.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Cancel,
                            contentDescription = "Hapus pencarian",
                            tint = c.tertiaryLabel,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(Nt.shape.small)
                                .bounceClick { query = "" }
                        )
                    }
                }
                BarTextButton("Tutup", onClick = {
                    focusManager.clearFocus()
                    onClose()
                })
            }
            Hairline()
        }

        Box(Modifier.weight(1f).fillMaxWidth().imePadding()) {
            when {
                query.isBlank() -> EmptyState(
                    "Cari di semua data",
                    "Catatan, pengingat, acara kalender, dan transaksi. Nominal bisa dicari, mis. 25000.",
                    Modifier.align(Alignment.Center)
                )
                results.isEmpty -> EmptyState(
                    "Tidak ditemukan",
                    "Coba kata lain atau lebih sedikit kata.",
                    Modifier.align(Alignment.Center)
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    hits(
                        title = "Catatan",
                        items = results.notes,
                        icon = Icons.Rounded.EditNote,
                        subtitle = { it.snippet.ifBlank { Fmt.noteDate(it.time) } },
                        onClick = { haptics.tick(); onOpenNote(it.id) }
                    )
                    hits(
                        title = "Pengingat",
                        items = results.reminders,
                        icon = Icons.Rounded.Checklist,
                        subtitle = { listOf(Fmt.reminderTime(it.time), it.snippet).filter { s -> s.isNotBlank() }.joinToString(" · ") },
                        onClick = { hit -> reminders.orEmpty().firstOrNull { it.id == hit.id }?.let { haptics.tick(); onOpenReminder(it) } }
                    )
                    hits(
                        title = "Acara",
                        items = results.events,
                        icon = Icons.Rounded.CalendarMonth,
                        subtitle = { hit ->
                            val e = hit.event
                            val time = if (e?.allDay == true) Fmt.mediumDate(hit.time) else "${Fmt.mediumDate(hit.time)} · ${Fmt.time(hit.time)}"
                            listOf(time, hit.snippet).filter { it.isNotBlank() }.joinToString(" · ")
                        },
                        onClick = { hit -> hit.event?.let { haptics.tick(); onOpenEvent(it) } }
                    )
                    hits(
                        title = "Transaksi",
                        items = results.transactions,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        subtitle = { hit ->
                            val tx = hit.tx
                            buildString {
                                if (tx?.pending == true) append("Perlu dicek · ")
                                append(hit.snippet.ifBlank { tx?.txType?.label.orEmpty() })
                                append(" · ").append(Fmt.relativeDay(hit.time)).append(' ').append(Fmt.time(hit.time))
                            }
                        },
                        amount = { it.tx },
                        onClick = { hit -> hit.tx?.let { haptics.tick(); onOpenTx(it) } }
                    )
                }
            }
        }
    }
}

private fun LazyListScope.hits(
    title: String,
    items: List<GlobalSearch.Hit>,
    icon: ImageVector,
    subtitle: (GlobalSearch.Hit) -> String,
    amount: (GlobalSearch.Hit) -> FinanceTx? = { null },
    onClick: (GlobalSearch.Hit) -> Unit
) {
    if (items.isEmpty()) return
    item(key = "h-$title") { SectionHeader("$title · ${items.size}") }
    itemsIndexed(items, key = { _, hit -> "${hit.kind}-${hit.id}" }) { index, hit ->
        val c = Nt.colors
        val iconColor = when (hit.kind) {
            GlobalSearch.Kind.NOTE -> c.orange
            GlobalSearch.Kind.REMINDER -> c.blue
            GlobalSearch.Kind.EVENT -> c.red
            GlobalSearch.Kind.TRANSACTION -> c.green
        }
        val tx = amount(hit)
        val trailing: (@Composable () -> Unit)? = if (tx == null) null else {
            {
                Text(
                    when (tx.txType) {
                        TxType.INCOME -> Money.format(tx.amount, withSign = true)
                        TxType.EXPENSE -> "-" + Money.format(tx.amount)
                        TxType.TRANSFER -> Money.format(tx.amount)
                    },
                    fontSize = Nt.size.body,
                    color = if (tx.txType == TxType.INCOME) c.green else c.label
                )
            }
        }
        NtRow(
            title = hit.title,
            subtitle = subtitle(hit),
            icon = icon,
            iconColor = iconColor,
            trailing = trailing,
            modifier = Modifier.groupedCell(index, items.size, dividerInset = 59.dp),
            onClick = { onClick(hit) }
        )
    }
}
