package com.notara.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.notara.app.data.Subject
import com.notara.app.ui.kit.Nt
import com.notara.app.ui.kit.SectionDivider

/** Pilihan di menu pelajaran selain id-nya. */
const val NO_SUBJECT = 0L
const val NEW_SUBJECT = -1L

/** Pilih mata pelajaran, atau tulis nama mapel baru di tempat. [value] = id, [NO_SUBJECT], atau [NEW_SUBJECT]. */
@Composable
fun SubjectField(subjects: List<Subject>, value: Long, name: String, required: Boolean, onPick: (Long) -> Unit, onName: (String) -> Unit) {
    MenuPickerRow(
        title = "Pelajaran",
        value = when (value) { NEW_SUBJECT -> "Mapel baru"; NO_SUBJECT -> if (required) "Pilih" else "Tidak ada"; else -> subjects.firstOrNull { it.id == value }?.name ?: "Pilih" },
        options = (if (required) emptyList() else listOf(NO_SUBJECT to "Tidak ada")) + subjects.map { it.id to it.name } + (NEW_SUBJECT to "Mapel baru"),
        onPick = onPick
    )
    if (value == NEW_SUBJECT) {
        SectionDivider()
        CellTextField(name, { onName(it.take(40)) }, "Nama mapel, mis. Matematika")
    }
}

/** Mapel yang dipilih jadi id sungguhan: nama yang sudah ada dipakai lagi, yang baru dibuat dulu. */
fun StudyViewModel.withSubject(subjects: List<Subject>, value: Long, name: String, action: (Long?) -> Unit) {
    val clean = name.trim()
    when {
        value == NO_SUBJECT -> action(null)
        value != NEW_SUBJECT -> action(value)
        else -> subjects.firstOrNull { it.name.equals(clean, true) }?.let { action(it.id) }
            ?: saveSubject(Subject(name = clean, colorIndex = subjects.size % 8)) { action(it) }
    }
}

fun subjectReady(value: Long, name: String, required: Boolean): Boolean = when (value) { NEW_SUBJECT -> name.isNotBlank(); NO_SUBJECT -> !required; else -> true }

/** Baris angka: nama di kiri, kolom kecil di kanan. */
@Composable
fun NumberRow(label: String, value: String, onChange: (String) -> Unit, placeholder: String = "0", decimal: Boolean = true, suffix: String = "") {
    val c = Nt.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = Nt.size.body, color = c.label, modifier = Modifier.weight(1f))
        Box(Modifier.width(84.dp).clip(Nt.shape.small).background(c.fill).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.CenterEnd) {
            if (value.isEmpty()) Text(placeholder, fontSize = Nt.size.body, color = c.tertiaryLabel)
            BasicTextField(
                value, { onChange(it.filter { ch -> ch.isDigit() || decimal && (ch == ',' || ch == '.') }.take(6)) }, Modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = true,
                textStyle = TextStyle(fontSize = Nt.size.body, color = c.label, fontFamily = Nt.font.sans, textAlign = TextAlign.End, fontFeatureSettings = "tnum"), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number)
            )
        }
        if (suffix.isNotEmpty()) Text(suffix, fontSize = Nt.size.body, color = c.secondaryLabel, modifier = Modifier.padding(start = 8.dp))
    }
}
