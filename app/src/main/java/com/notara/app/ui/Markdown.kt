package com.notara.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * Renderer markdown sederhana buatan sendiri (v1.4: checklist berupa
 * lingkaran centang ala iOS) (tanpa library eksternal,
 * agar build andal dan aplikasi tetap ringan).
 * Mendukung:
 * - Judul: "# Judul", "## Subjudul", "### Kecil"
 * - Tebal **teks**, miring *teks*, coret ~~teks~~, kode `teks`
 * - Daftar: "- item" atau "* item"
 * - Checklist: "- [ ] belum" dan "- [x] selesai" (bisa diketuk untuk toggle)
 * - Kutipan: "> teks"
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    onToggleChecklist: ((lineIndex: Int, checked: Boolean) -> Unit)? = null
) {
    Column(modifier = modifier) {
        markdown.lines().forEachIndexed { index, rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(8.dp))

                line.startsWith("### ") -> Text(
                    inlineMarkdown(line.removePrefix("### ")),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                line.startsWith("## ") -> Text(
                    inlineMarkdown(line.removePrefix("## ")),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 3.dp)
                )

                line.startsWith("# ") -> Text(
                    inlineMarkdown(line.removePrefix("# ")),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                isChecklistLine(line) -> {
                    val checked = line.trimStart().startsWith("- [x]", ignoreCase = true)
                    val text = line.trimStart()
                        .removePrefix("- [ ]").removePrefix("- [x]").removePrefix("- [X]")
                        .trim()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        com.notara.app.ui.ios.CheckCircle(
                            checked = checked,
                            onToggle = onToggleChecklist?.let { toggle -> { toggle(index, !checked) } },
                            size = 22.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            inlineMarkdown(text),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                textDecoration = if (checked) {
                                    TextDecoration.LineThrough
                                } else {
                                    TextDecoration.None
                                }
                            ),
                            color = if (checked) Ios.colors.secondaryLabel else Ios.colors.label
                        )
                    }
                }

                line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                        Text("•  ", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            inlineMarkdown(line.trimStart().substring(2)),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                line.trimStart().startsWith("> ") -> Text(
                    inlineMarkdown(line.trimStart().removePrefix("> ")),
                    style = MaterialTheme.typography.bodyLarge,
                    fontStyle = FontStyle.Italic,
                    color = Ios.colors.secondaryLabel,
                    modifier = Modifier.padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
                )

                else -> Text(
                    inlineMarkdown(line),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }
        }
    }
}

private fun isChecklistLine(line: String): Boolean {
    val t = line.trimStart()
    return t.startsWith("- [ ]") || t.startsWith("- [x]", ignoreCase = true)
}

/** Balik status checklist pada baris tertentu, kembalikan markdown baru. */
fun toggleChecklistLine(markdown: String, lineIndex: Int, checked: Boolean): String {
    val lines = markdown.lines().toMutableList()
    if (lineIndex !in lines.indices) return markdown
    val line = lines[lineIndex]
    lines[lineIndex] = if (checked) {
        line.replaceFirst("- [ ]", "- [x]")
    } else {
        line.replaceFirst(Regex("- \\[[xX]]"), "- [ ]")
    }
    return lines.joinToString("\n")
}

/** Parse gaya inline: **tebal**, *miring*, ~~coret~~, `kode`. */
fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(inlineMarkdown(text.substring(i + 2, end)))
                    }
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }

            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i]); i++
                }
            }

            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }

            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Medium,
                            background = androidx.compose.ui.graphics.Color.Gray.copy(alpha = 0.2f)
                        )
                    ) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i]); i++
                }
            }

            else -> {
                append(text[i]); i++
            }
        }
    }
}
