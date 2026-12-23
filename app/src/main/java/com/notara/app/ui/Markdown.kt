package com.notara.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.notara.app.data.LineKind
import com.notara.app.data.RichStyle
import com.notara.app.data.RichText

/**
 * Pratinjau isi catatan di kartu "Lanjutkan": beberapa baris pertama yang sudah jadi
 * (v2.8: dulu tampil dengan simbol markdown mentah). Halaman catatannya sendiri memakai
 * [RichEditText].
 */
fun previewText(markdown: String, strong: Color, faint: Color, maxLines: Int = 9): AnnotatedString {
    val rich = RichText.parse(markdown.lineSequence().filter { it.isNotBlank() }.take(maxLines).joinToString("\n").take(400))
    return buildAnnotatedString {
        val starts = rich.starts()
        rich.lines.forEachIndexed { l, attr ->
            if (l > 0) append('\n')
            val from = starts[l]
            val to = if (l + 1 < starts.size) starts[l + 1] - 1 else rich.text.length
            when (attr.kind) {
                LineKind.BULLET -> append("•  ")
                LineKind.NUMBER -> append("${rich.numbers[l]}.  ")
                LineKind.DIVIDER -> withStyle(SpanStyle(color = faint)) { append("―――") }
                LineKind.CHECK -> withStyle(SpanStyle(color = faint)) { append("○  ") }
                LineKind.DONE -> withStyle(SpanStyle(color = faint)) { append("●  ") }
                else -> Unit
            }
            val line = when {
                attr.kind.isHeading -> SpanStyle(fontWeight = FontWeight.SemiBold, color = strong)
                attr.kind == LineKind.DONE -> SpanStyle(textDecoration = TextDecoration.LineThrough, color = faint)
                attr.kind == LineKind.QUOTE -> SpanStyle(fontStyle = FontStyle.Italic)
                else -> SpanStyle()
            }
            withStyle(line) {
                var i = from
                while (i < to) {
                    val st = rich.styles[i]
                    var j = i + 1
                    while (j < to && rich.styles[j] == st) j++
                    withStyle(
                        SpanStyle(
                            fontWeight = if (st and RichStyle.BOLD != 0) FontWeight.Bold else null,
                            fontStyle = if (st and RichStyle.ITALIC != 0) FontStyle.Italic else null,
                            textDecoration = if (st and RichStyle.STRIKE != 0) TextDecoration.LineThrough else null
                        )
                    ) { append(rich.text.substring(i, j)) }
                    i = j
                }
            }
        }
    }
}
