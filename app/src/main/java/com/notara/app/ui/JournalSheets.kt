package com.notara.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.notara.app.data.CalendarMath
import com.notara.app.data.Causes
import com.notara.app.data.Guide
import com.notara.app.data.Guides
import com.notara.app.data.JournalPage
import com.notara.app.data.JournalVoice
import com.notara.app.ui.kit.NtDialog
import com.notara.app.ui.kit.NtFilledButton
import com.notara.app.ui.kit.NtRow
import com.notara.app.ui.kit.NtSection
import com.notara.app.ui.kit.NtSheet
import com.notara.app.ui.kit.NtSwitch
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.SectionDivider
import com.notara.app.ui.kit.SheetHeader
import com.notara.app.ui.kit.SheetTitle
import com.notara.app.ui.kit.Sprout
import com.notara.app.ui.kit.cellColor
import com.notara.app.ui.kit.rememberHaptics
import kotlinx.coroutines.delay

/** Tanggal dan jam curhatan. Hari yang belum datang ditolak. */
@Composable
internal fun WhenSheet(at: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var picked by rememberSaveable { mutableLongStateOf(at) }
    NtSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetHeader("Kapan terjadinya", onCancel = onDismiss, onConfirm = { onPick(picked.coerceAtMost(System.currentTimeMillis())); onDismiss() })
            NtSection(footer = "Curhatan ini akan masuk ke hari yang kamu pilih.") { DateTimeRows("Waktu", picked, { picked = it }, icon = null) }
        }
    }
}

/** Sepuluh cara memulai. Semuanya hanya bertanya; tidak ada yang harus dijawab. */
@Composable
internal fun GuideSheet(current: String, onDismiss: () -> Unit, onPick: (Guide) -> Unit) {
    NtSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            SheetTitle("Mau dibantu mulai?", "Pilih arahnya. Pertanyaannya muncul satu per satu, dan boleh dilewati kapan saja.")
            NtSection {
                Guides.All.forEachIndexed { i, g ->
                    if (i > 0) SectionDivider()
                    NtRow(g.label, subtitle = g.about, value = if (g.key == current && g.questions.isNotEmpty()) "Dipakai" else null, chevron = g.questions.isNotEmpty()) { onPick(g) }
                }
            }
        }
    }
}

/** Kotak tulis pendek di dalam lembar. */
@Composable
internal fun SoftField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, min: Dp = 84.dp, limit: Int = 2_000, serif: Boolean = true) {
    val c = Nt.colors
    val style = if (serif) Nt.text.own.copy(fontWeight = FontWeight.Normal, fontSize = Nt.size.body, color = c.label) else TextStyle(fontFamily = Nt.font.sans, fontSize = Nt.size.body, color = c.label)
    Box(modifier.fillMaxWidth().clip(Nt.shape.medium).background(cellColor()).heightIn(min = min).padding(horizontal = 16.dp, vertical = 13.dp)) {
        if (value.isEmpty()) Text(placeholder, style = style, color = c.tertiaryLabel)
        BasicTextField(
            value, { onChange(it.take(limit)) }, textStyle = style, cursorBrush = SolidColor(c.accent), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder }
        )
    }
}

private enum class FinishStep { CHOOSE, REFLECT, NOTE, DONE }

/**
 * Setelah menekan Selesai: simpan saja, menjawab tiga pertanyaan ringan, atau meninggalkan pesan untuk diri sendiri.
 * Tulisannya sudah tersimpan sebelum lembar ini muncul, jadi menutupnya tidak menghilangkan apa pun.
 */
@Composable
internal fun FinishSheet(
    session: DiarySession, vm: JournalViewModel, locked: Boolean, onLock: (Boolean) -> Unit, onAnswers: (List<Pair<String, String>>) -> Unit, onDismiss: () -> Unit, onClose: () -> Unit
) {
    val c = Nt.colors
    val haptics = rememberHaptics()
    var step by rememberSaveable { mutableStateOf(FinishStep.CHOOSE) }
    val turn = remember { (session.createdAt / 1000 % 7).toInt() }
    val questions = remember { Guides.reflection(turn) }
    val answers = remember { mutableStateListOf(*Array(questions.size) { "" }) }
    var message by rememberSaveable { mutableStateOf(session.selfNote) }
    fun done() { haptics.success(); step = FinishStep.DONE }
    LaunchedEffect(step) { if (step == FinishStep.DONE) { delay(1_700); onClose() } }

    NtSheet(onDismissRequest = { if (step == FinishStep.DONE) onClose() else onDismiss() }) {
        AnimatedContent(step, transitionSpec = { fadeIn(Nt.motion.move()) togetherWith fadeOut(Nt.motion.quick()) }, label = "selesai") { s ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
                when (s) {
                    FinishStep.CHOOSE -> {
                        SheetTitle("Cukup untuk sekarang?", "Tulisanmu sudah aman. Yang lain hanya kalau kamu mau.")
                        NtFilledButton("Simpan curhatan", Modifier.padding(horizontal = Nt.space.sheet, vertical = 10.dp).fillMaxWidth()) { vm.save(session); done() }
                        NtSection {
                            NtRow("Refleksi diri", subtitle = "Tiga pertanyaan ringan tentang yang baru kamu tulis", icon = Icons.Rounded.QuestionAnswer, chevron = true) { step = FinishStep.REFLECT }
                            SectionDivider(56.dp)
                            NtRow("Tulis pesan untuk diri sendiri", subtitle = session.selfNote.ifBlank { "Satu dua kalimat yang ingin kamu dengar" }, icon = Icons.Rounded.MailOutline, chevron = true) { step = FinishStep.NOTE }
                            SectionDivider(56.dp)
                            NtRow("Kunci curhatan ini", subtitle = "Isinya baru terbuka dengan PIN atau sidik jari", icon = Icons.Rounded.Lock, trailing = { NtSwitch(locked, onLock) })
                        }
                    }
                    FinishStep.REFLECT -> {
                        SheetTitle("Refleksi diri", "Jawab yang ingin kamu jawab saja.")
                        questions.forEachIndexed { i, q ->
                            Text(q, fontSize = Nt.size.callout, fontWeight = FontWeight.Medium, color = c.label, modifier = Modifier.padding(horizontal = Nt.space.page).padding(top = 14.dp, bottom = 7.dp))
                            SoftField(answers[i], { answers[i] = it }, "Jawabanmu", Modifier.padding(horizontal = Nt.space.sheet), min = 72.dp)
                        }
                        NtFilledButton(if (answers.any { it.isNotBlank() }) "Tambahkan ke curhatan" else "Lewati", Modifier.padding(horizontal = Nt.space.sheet, vertical = 16.dp).fillMaxWidth(), quiet = answers.none { it.isNotBlank() }) {
                            onAnswers(questions.zip(answers))
                            step = FinishStep.CHOOSE
                        }
                    }
                    FinishStep.NOTE -> {
                        SheetTitle("Pesan untuk diri sendiri", "Tulis seperti kamu bicara ke teman dekat.")
                        Spacer(Modifier.height(8.dp))
                        SoftField(message, { message = it }, "Untuk diriku...", Modifier.padding(horizontal = Nt.space.sheet), min = 132.dp, limit = 1_000)
                        NtFilledButton("Simpan pesan", Modifier.padding(horizontal = Nt.space.sheet, vertical = 16.dp).fillMaxWidth()) { session.selfNote = message.trim(); vm.save(session); step = FinishStep.CHOOSE }
                    }
                    FinishStep.DONE -> Column(Modifier.fillMaxWidth().padding(horizontal = Nt.space.page).padding(top = 18.dp, bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Sprout(size = 104.dp)
                        Text(
                            remember { JournalVoice.saved(session.mood, session.dayKey, turn) }, style = Nt.text.own, fontSize = Nt.size.title, fontWeight = FontWeight.Normal, color = c.label, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 14.dp)
                        )
                        if (session.dayKey == CalendarMath.dayKey(System.currentTimeMillis())) Text(
                            "Tanamanmu ikut disiram hari ini.", fontSize = Nt.size.callout, color = c.secondaryLabel, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiaryMenuSheet(
    page: JournalPage?, unsaved: Boolean, onDismiss: () -> Unit, onFavorite: () -> Unit, onLock: () -> Unit, onRecall: () -> Unit, onWhen: () -> Unit, onGuide: () -> Unit, onFocus: () -> Unit, onSelfNote: () -> Unit,
    onDelete: () -> Unit
) {
    val favorite = page?.favorite == true
    val locked = page?.locked == true
    val recall = page?.recall != false
    NtSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) {
            NtSection {
                NtRow(if (favorite) "Hapus dari favorit" else "Jadikan favorit", icon = if (favorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder) { onFavorite() }
                SectionDivider(56.dp)
                NtRow(if (locked) "Buka kunci" else "Kunci curhatan", subtitle = if (locked) null else "Isinya baru terbuka dengan PIN atau sidik jari", icon = if (locked) Icons.Rounded.LockOpen else Icons.Rounded.Lock) { onLock() }
                SectionDivider(56.dp)
                NtRow(
                    if (recall) "Jangan munculkan sebagai kenangan" else "Boleh muncul sebagai kenangan", icon = if (recall) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility
                ) { onRecall() }
            }
            NtSection {
                NtRow("Ubah tanggal dan jam", icon = Icons.Rounded.Schedule) { onWhen() }
                SectionDivider(56.dp)
                NtRow("Bantu menulis", icon = Icons.Rounded.AutoStories) { onGuide() }
                SectionDivider(56.dp)
                NtRow("Refleksi dan pesan untuk diri", icon = Icons.Rounded.CheckCircleOutline) { onSelfNote() }
                SectionDivider(56.dp)
                NtRow("Mode fokus", icon = Icons.Rounded.CenterFocusWeak) { onFocus() }
            }
            NtSection { NtRow(if (unsaved) "Batalkan curhatan" else "Hapus curhatan", icon = Icons.Rounded.Delete, iconColor = Nt.colors.red, titleColor = Nt.colors.red) { onDelete() } }
        }
    }
}

@Composable
internal fun CauseDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    NtDialog("Kategori sendiri", onDismiss, confirmText = "Tambah", confirmEnabled = text.isNotBlank(), onConfirm = { onAdd(text) }) {
        Text("Misalnya nama kegiatan, tempat, atau orang. Tekan lama untuk menghapusnya nanti.", fontSize = Nt.size.callout, color = Nt.colors.secondaryLabel)
        Spacer(Modifier.height(12.dp))
        SoftField(text, { text = it.replace("\n", " ") }, "Nama kategori", min = 48.dp, limit = Causes.MAX_LABEL, serif = false)
    }
}
