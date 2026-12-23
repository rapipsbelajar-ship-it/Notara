package com.notara.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Title
import androidx.compose.ui.graphics.vector.ImageVector
import com.notara.app.data.LineKind
import com.notara.app.data.NoteFormat
import com.notara.app.data.NoteSheet
import com.notara.app.data.PersonalKeys
import com.notara.app.data.RichStyle
import com.notara.app.data.RichText

/** Alat yang bisa ditaruh di bilah cepat editor. */
enum class EditorTool(val key: String, val label: String, val icon: ImageVector) {
    BOLD("bold", "Tebal", Icons.Rounded.FormatBold),
    ITALIC("italic", "Miring", Icons.Rounded.FormatItalic),
    UNDERLINE("under", "Garis bawah", Icons.Rounded.FormatUnderlined),
    STRIKE("strike", "Coret teks", Icons.Rounded.FormatStrikethrough),
    MARK("mark", "Stabilo teks", Icons.Rounded.BorderColor),
    COLOR("color", "Warna teks", Icons.Rounded.FormatColorText),
    HEADING("heading", "Judul", Icons.Rounded.Title),
    CHECK("check", "Daftar centang", Icons.Rounded.CheckCircleOutline),
    BULLET("bullet", "Daftar", Icons.AutoMirrored.Rounded.FormatListBulleted),
    NUMBER("number", "Daftar bernomor", Icons.Rounded.FormatListNumbered),
    INDENT("in", "Masukkan ke dalam", Icons.AutoMirrored.Rounded.FormatIndentIncrease),
    OUTDENT("out", "Keluarkan", Icons.AutoMirrored.Rounded.FormatIndentDecrease),
    QUOTE("quote", "Kutipan", Icons.Rounded.FormatQuote),
    CODE("code", "Kode", Icons.Rounded.Code),
    BLOCK("block", "Blok kode", Icons.Rounded.Terminal),
    LINK("link", "Tautan", Icons.Rounded.Link),
    NOTE("note", "Tautan ke catatan", Icons.Rounded.NoteAlt),
    DIVIDER("line", "Garis pemisah", Icons.Rounded.HorizontalRule),
    PHOTO("photo", "Foto", Icons.Rounded.AddPhotoAlternate),
    VOICE("voice", "Rekam suara", Icons.Rounded.Mic),
    DICTATE("dictate", "Ngomong jadi tulisan", Icons.Rounded.RecordVoiceOver),
    STICKER("sticker", "Stiker", Icons.Rounded.EmojiEmotions),
    TABLE("table", "Tabel", Icons.Rounded.TableChart),
    MATH("math", "Rumus", Icons.Rounded.Functions),
    FIND("find", "Cari dan ganti", Icons.Rounded.Search),
    CLEAR("clear", "Hapus format", Icons.Rounded.FormatClear);

    companion object {
        val DEFAULT = listOf(CHECK, PHOTO, DICTATE, MARK, BULLET, STICKER, VOICE)
        const val MAX = 12
    }
}

/** Pilihan editor yang diingat: huruf favorit, huruf terakhir, alat di bilah, dan bawaan catatan baru. */
class EditorChoices(
    private val values: Map<String, String>,
    /** v3.1: curhatan punya bawaan huruf dan kertas sendiri. */
    private val sheetKey: String = PersonalKeys.NOTE_DEFAULT, private val start: NoteSheet = NoteSheet.NONE, val what: String = "catatan",
    private val put: (String, String) -> Unit
) {
    private fun list(key: String) = values[key].orEmpty().split('\n').filter { it.isNotEmpty() }.map { if (it == "-") "" else it }
    private fun store(key: String, items: List<String>) = put(key, items.joinToString("\n") { it.ifEmpty { "-" } })

    val favorites: List<String> get() = list(PersonalKeys.FONT_FAVORITES)
    val recent: List<String> get() = list(PersonalKeys.FONT_RECENT)
    fun toggleFavorite(key: String) = store(PersonalKeys.FONT_FAVORITES, if (key in favorites) favorites - key else favorites + key)
    fun used(key: String) { if (recent.firstOrNull() != key) store(PersonalKeys.FONT_RECENT, (listOf(key) + (recent - key)).take(6)) }

    val tools: List<EditorTool>
        get() = values[PersonalKeys.TOOLS]?.split(' ')?.mapNotNull { k -> EditorTool.entries.firstOrNull { it.key == k } }?.distinct() ?: EditorTool.DEFAULT
    fun setTools(next: List<EditorTool>) = put(PersonalKeys.TOOLS, next.take(EditorTool.MAX).joinToString(" ") { it.key }.ifEmpty { "-" })

    val sheet: NoteSheet get() = values[sheetKey]?.let { NoteFormat.decode(it, RichText.EMPTY).second } ?: start
    fun setSheet(next: NoteSheet) = put(sheetKey, NoteFormat.encode(RichText.EMPTY, next))

    companion object { val NONE = EditorChoices(emptyMap()) { _, _ -> } }
}

/** Yang dibuka alat di luar kotak tulis. */
class EditorCommands(
    val photo: () -> Unit = {}, val voice: () -> Unit = {}, val dictate: () -> Unit = {}, val sticker: () -> Unit = {}, val table: () -> Unit = {}, val math: () -> Unit = {},
    val link: () -> Unit = {}, val note: () -> Unit = {}, val find: () -> Unit = {}, val colors: () -> Unit = {}
)

/** Warna stabilo yang dipakai tombol cepat. */
private const val QUICK_MARK = 3

/** Alat ini sedang menyala di kursor. */
fun EditorTool.isOn(e: NoteEditorState): Boolean {
    val style = e.activeStyle
    val kind = e.activeKind
    return when (this) {
        EditorTool.BOLD -> style and RichStyle.BOLD != 0
        EditorTool.ITALIC -> style and RichStyle.ITALIC != 0
        EditorTool.UNDERLINE -> style and RichStyle.UNDERLINE != 0
        EditorTool.STRIKE -> style and RichStyle.STRIKE != 0
        EditorTool.CODE -> style and RichStyle.CODE != 0
        EditorTool.MARK -> (e.activeLook { it.mark } ?: 0) != 0
        EditorTool.COLOR -> (e.activeLook { it.color } ?: 0) != 0
        EditorTool.LINK -> e.activeLink.isNotEmpty()
        EditorTool.HEADING -> kind.isHeading
        EditorTool.CHECK -> kind.isCheck
        EditorTool.BULLET -> kind == LineKind.BULLET
        EditorTool.NUMBER -> kind == LineKind.NUMBER
        EditorTool.QUOTE -> kind == LineKind.QUOTE
        EditorTool.BLOCK -> kind == LineKind.CODE
        else -> false
    }
}

fun EditorTool.use(e: NoteEditorState, open: EditorCommands) {
    when (this) {
        EditorTool.BOLD -> e.toggleStyle(RichStyle.BOLD)
        EditorTool.ITALIC -> e.toggleStyle(RichStyle.ITALIC)
        EditorTool.UNDERLINE -> e.toggleStyle(RichStyle.UNDERLINE)
        EditorTool.STRIKE -> e.toggleStyle(RichStyle.STRIKE)
        EditorTool.CODE -> e.toggleStyle(RichStyle.CODE)
        EditorTool.MARK -> { val on = isOn(e); e.setLook { it.copy(mark = if (on) 0 else QUICK_MARK) } }
        EditorTool.COLOR -> open.colors()
        EditorTool.HEADING -> e.cycleHeading()
        EditorTool.CHECK -> e.toggleKind(LineKind.CHECK)
        EditorTool.BULLET -> e.toggleKind(LineKind.BULLET)
        EditorTool.NUMBER -> e.toggleKind(LineKind.NUMBER)
        EditorTool.INDENT -> e.indent(2)
        EditorTool.OUTDENT -> e.indent(-2)
        EditorTool.QUOTE -> e.toggleKind(LineKind.QUOTE)
        EditorTool.BLOCK -> e.toggleKind(LineKind.CODE)
        EditorTool.LINK -> open.link()
        EditorTool.NOTE -> open.note()
        EditorTool.DIVIDER -> e.insertDivider()
        EditorTool.PHOTO -> open.photo()
        EditorTool.VOICE -> open.voice()
        EditorTool.DICTATE -> open.dictate()
        EditorTool.STICKER -> open.sticker()
        EditorTool.TABLE -> open.table()
        EditorTool.MATH -> open.math()
        EditorTool.FIND -> open.find()
        EditorTool.CLEAR -> e.clearFormat()
    }
}
