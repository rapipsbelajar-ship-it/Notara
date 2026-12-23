package com.notara.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notara.app.data.FinanceCatalog
import com.notara.app.data.Money
import com.notara.app.data.QuickParser
import com.notara.app.data.RepeatType
import com.notara.app.data.TxType
import com.notara.app.ui.kit.InSheet
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.NtChip
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.bounceClick
import com.notara.app.ui.kit.rememberHaptics

/** Kolom "ketik bebas": satu kalimat, Notara yang memilah jadi transaksi, acara, pengingat, atau catatan. */
@Composable
fun QuickCapture(vm: TodayViewModel, modifier: Modifier = Modifier) {
    val c = Nt.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<QuickParser.Result?>(null) }
    fun submit() {
        if (text.isBlank()) return
        focus.clearFocus()
        haptics.tap()
        preview = vm.parse(text.trim())
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = Nt.space.sheet).clip(Nt.shape.large).background(c.fill).heightIn(min = 52.dp).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text("Kopi 25rb, atau rapat besok jam 3", fontSize = Nt.size.body, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = text, onValueChange = { text = it.take(500) }, maxLines = 3,
                textStyle = TextStyle(fontFamily = Nt.font.sans, fontSize = Nt.size.body, color = c.label), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Ketik cepat" }
            )
        }
        AnimatedVisibility(text.isNotBlank(), enter = fadeIn() + scaleIn(initialScale = 0.7f), exit = fadeOut() + scaleOut(targetScale = 0.7f)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(c.accent).bounceClick { submit() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.ArrowUpward, "Proses", tint = c.onTint, modifier = Modifier.size(20.dp))
            }
        }
    }
    preview?.let { draft ->
        QuickPreviewSheet(draft, onDismiss = { preview = null }) { result ->
            preview = null
            text = ""
            haptics.success()
            vm.saveQuick(result) { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
        }
    }
}

/** Lembar pratinjau hasil ketik bebas: jenis bisa diganti, isi bisa dikoreksi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickPreviewSheet(
    initial: QuickParser.Result,
    onDismiss: () -> Unit,
    onSave: (QuickParser.Result) -> Unit
) {
    val c = Nt.colors
    var kind by rememberSaveable { mutableStateOf(initial.kind) }
    var title by rememberSaveable { mutableStateOf(initial.title) }
    var amountText by rememberSaveable { mutableStateOf(initial.amount?.let { Money.group(it) } ?: "") }
    var at by rememberSaveable { mutableLongStateOf(initial.at ?: (((System.currentTimeMillis() / 3_600_000L) + 1) * 3_600_000L)) }
    var allDay by rememberSaveable { mutableStateOf(initial.allDay) }
    var repeat by rememberSaveable { mutableStateOf(initial.repeat) }
    var category by rememberSaveable { mutableStateOf(initial.category) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isMoney = kind == QuickParser.Kind.EXPENSE || kind == QuickParser.Kind.INCOME
    val amount = Money.parseInput(amountText)
    val txType = if (kind == QuickParser.Kind.INCOME) TxType.INCOME else TxType.EXPENSE
    val categories = FinanceCatalog.categoriesFor(txType)
    val validCategory = if (category in categories) category else FinanceCatalog.defaultCategory(txType)
    val canSave = title.isNotBlank() && (!isMoney || (amount != null && amount > 0))

    NtSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        InSheet {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 32.dp)
            ) {
                SheetHeader(
                    title = "Cek dulu",
                    confirmText = "Simpan",
                    confirmEnabled = canSave,
                    onCancel = onDismiss,
                    onConfirm = {
                        onSave(
                            initial.copy(
                                kind = kind,
                                title = title.trim(),
                                amount = if (isMoney) amount else null,
                                at = if (kind == QuickParser.Kind.NOTE) null else at,
                                hasTime = !(kind == QuickParser.Kind.EVENT && allDay),
                                repeat = if (isMoney || kind == QuickParser.Kind.NOTE) RepeatType.NONE else repeat,
                                category = if (isMoney) validCategory else "",
                                input = if (kind == QuickParser.Kind.NOTE) title.trim() else initial.input
                            )
                        )
                    }
                )
                Text(
                    "\u201C${initial.input}\u201D",
                    fontSize = Nt.size.small, color = c.secondaryLabel,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickParser.Kind.entries.forEach { k ->
                        NtChip(k.label, selected = kind == k, onClick = { kind = k })
                    }
                }
                NtSection {
                    CellTextField(title, { title = it }, if (kind == QuickParser.Kind.NOTE) "Isi catatan" else "Judul", big = true, singleLine = kind != QuickParser.Kind.NOTE)
                    if (isMoney) {
                        SectionDivider()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Rp", fontSize = Nt.size.heading, color = c.secondaryLabel)
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f)) {
                                if (amountText.isEmpty()) Text("0", fontSize = Nt.size.heading, color = c.tertiaryLabel)
                                BasicTextField(
                                    value = amountText,
                                    onValueChange = { raw ->
                                        val v = Money.parseInput(raw)
                                        amountText = if (v == null) "" else Money.group(v)
                                    },
                                    textStyle = TextStyle(fontSize = Nt.size.heading, color = c.label, fontWeight = FontWeight.SemiBold),
                                    cursorBrush = SolidColor(c.accent),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
                if (kind != QuickParser.Kind.NOTE) {
                    NtSection {
                        if (kind == QuickParser.Kind.EVENT) {
                            NtRow(
                                title = "Sepanjang hari",
                                icon = Icons.Filled.Today,
                                iconColor = c.red,
                                trailing = { NtSwitch(allDay, { allDay = it }) }
                            )
                            SectionDivider(56.dp)
                        }
                        DateTimeRows(
                            label = if (isMoney) "Waktu" else if (kind == QuickParser.Kind.EVENT) "Mulai" else "Ingatkan",
                            millis = at,
                            onChange = { at = it },
                            showTime = !(kind == QuickParser.Kind.EVENT && allDay),
                            icon = Icons.Filled.CalendarMonth
                        )
                        if (!isMoney) {
                            SectionDivider(56.dp)
                            MenuPickerRow(
                                title = "Ulangi",
                                value = repeatLabel(repeat),
                                options = RepeatOptions,
                                onPick = { repeat = it },
                                icon = Icons.Filled.Repeat,
                                iconColor = c.gray
                            )
                        } else {
                            SectionDivider(56.dp)
                            MenuPickerRow(
                                title = "Kategori",
                                value = validCategory,
                                options = categories.map { it to it },
                                onPick = { category = it },
                                icon = Icons.Filled.Category,
                                iconColor = c.orange
                            )
                        }
                    }
                }
                val hint = when (kind) {
                    QuickParser.Kind.EXPENSE, QuickParser.Kind.INCOME -> "Dicatat di Keuangan dengan dompet Tunai. Bisa diubah nanti di tab Keuangan."
                    QuickParser.Kind.EVENT -> if (allDay) "Ditambahkan ke Kalender." else "Ditambahkan ke Kalender dengan peringatan 15 menit sebelumnya."
                    QuickParser.Kind.REMINDER -> "Pengingat berbunyi di waktu itu."
                    QuickParser.Kind.NOTE -> "Disimpan sebagai catatan baru."
                }
                Text(hint, fontSize = Nt.size.footnote, color = c.secondaryLabel, modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp))
            }
        }
    }
}
