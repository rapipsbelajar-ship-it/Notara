package com.notara.app.ui

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.notara.app.data.InkTool
import com.notara.app.ui.kit.NotaraColors
import kotlin.math.pow

val InkColorNames = listOf("Tinta", "Merah", "Oranye", "Kuning", "Hijau", "Biru", "Ungu", "Merah muda")

/** Warna coretan mengikuti tema: "Tinta" = warna tulisan, jadi tetap terbaca di gelap & terang. */
fun inkColor(c: NotaraColors, index: Int): Color = when (index) {
    0 -> c.label
    1 -> c.red
    2 -> c.orange
    3 -> c.yellow
    4 -> c.green
    5 -> c.blue
    6 -> c.purple
    7 -> c.pink
    // v3.0: warna pilihan sendiri, disimpan sebagai ARGB.
    else -> Color(index or 0xFF000000.toInt())
}

private val MarkLight = listOf(0xFF000000, 0xFFE8604A, 0xFFF08A24, 0xFFF5BE00, 0xFF45AF63, 0xFF3A93E0, 0xFFA565C6, 0xFFE8598F).map { Color(it) }

/**
 * Warna stabilo. Di kertas terang warna tulisan terlalu tua untuk ditembuspandangkan: kuningnya jadi cokelat
 * dan hurufnya kusam. Jadi nomornya sama, tetapi rupanya cerah seperti stabilo asli.
 */
fun markColor(c: NotaraColors, index: Int): Color = if (index in 1..7 && c.label.luminance() < 0.5f) MarkLight[index] else inkColor(c, index)

fun toolColor(c: NotaraColors, tool: InkTool, index: Int): Color = if (tool == InkTool.HIGHLIGHT) markColor(c, index) else inkColor(c, index)

/**
 * Alat yang dipilih di bilah coret. Warna & tebal diingat per alat, juga setelah aplikasi ditutup
 * (v2.9), jadi mencoret berikutnya langsung dengan alat yang biasa dipakai.
 */
@Stable
class InkBrush(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("notara_ink", Context.MODE_PRIVATE)

    var active by mutableStateOf(false)
    /** v3.0: memilih goresan dengan melingkarinya. */
    var lasso by mutableStateOf(false)
        private set
    /** Null = penghapus. */
    var tool by mutableStateOf<InkTool?>(InkTool.entries.firstOrNull { it.code == prefs.getString("tool", null) } ?: InkTool.PEN)
        private set

    private val colors = mutableStateMapOf<InkTool, Int>().apply {
        InkTool.entries.forEach { put(it, prefs.getInt("color_${it.code}", DefaultColor.getValue(it))) }
    }
    private val levels = mutableStateMapOf<InkTool?, Float>().apply {
        (InkTool.entries + null).forEach {
            put(it, prefs.getFloat("level_${it?.code}", if (it == null || it == InkTool.HIGHLIGHT) 0.5f else 0.35f).coerceIn(0f, 1f))
        }
    }
    private val opacities = mutableStateMapOf<InkTool, Int>().apply {
        InkTool.entries.forEach { put(it, prefs.getInt("opacity_${it.code}", 100).coerceIn(10, 100)) }
    }

    /** Rapikan setiap goresan jadi bentuk; tanpa ini, bentuk dirapikan bila ujung goresannya ditahan. */
    var shapes by mutableStateOf(prefs.getBoolean("shapes", false))
        private set
    fun useShapes(on: Boolean) { shapes = on; prefs.edit().putBoolean("shapes", on).apply() }

    /** Penghapus mengambil satu goresan utuh, bukan sebagian. */
    var wholeStroke by mutableStateOf(prefs.getBoolean("whole", false))
        private set
    fun eraseWhole(on: Boolean) { wholeStroke = on; prefs.edit().putBoolean("whole", on).apply() }

    fun useLasso() { lasso = true }

    fun use(next: InkTool?) {
        lasso = false
        tool = next
        if (next != null) prefs.edit().putString("tool", next.code).apply()
    }

    fun colorOf(t: InkTool): Int = colors[t] ?: 0
    var color: Int
        get() = tool?.let { colorOf(it) } ?: 0
        set(v) {
            val t = tool ?: return
            colors[t] = v
            prefs.edit().putInt("color_${t.code}", v).apply()
        }

    fun opacityOf(t: InkTool): Int = opacities[t] ?: 100
    /** Kepekatan 10..100. */
    var opacity: Int
        get() = tool?.let { opacityOf(it) } ?: 100
        set(v) {
            val t = tool ?: return
            opacities[t] = v.coerceIn(10, 100)
        }

    /** Warna terakhir yang dibuat sendiri. */
    var customs by mutableStateOf(prefs.getString("customs", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() })
        private set
    fun addCustom(argb: Int) {
        customs = (listOf(argb) + customs.filter { it != argb }).take(6)
        prefs.edit().putString("customs", customs.joinToString(",")).apply()
        color = argb
    }

    /** Alat favorit: jenis, warna, tebal, dan kepekatan sekaligus. */
    data class Preset(val tool: InkTool, val color: Int, val level: Float, val opacity: Int)

    var presets by mutableStateOf(prefs.getString("presets", "").orEmpty().split(';').mapNotNull { p ->
        runCatching { p.split(' ').let { Preset(InkTool.of(it[0]), it[1].toInt(), it[2].toFloat(), it[3].toInt()) } }.getOrNull()
    })
        private set
    val asPreset: Preset? get() = tool?.let { Preset(it, colorOf(it), level, opacityOf(it)) }
    fun togglePreset() {
        val p = asPreset ?: return
        presets = if (p in presets) presets - p else (presets + p).takeLast(8)
        prefs.edit().putString("presets", presets.joinToString(";") { "${it.tool.code} ${it.color} ${it.level} ${it.opacity}" }).apply()
    }
    fun apply(p: Preset) {
        use(p.tool)
        color = p.color
        level = p.level
        opacity = p.opacity
        keepLevel()
    }

    /** Tebal 0..1 dalam rentang alatnya. */
    var level: Float
        get() = levels[tool] ?: 0.35f
        set(v) { levels[tool] = v.coerceIn(0f, 1f) }

    fun keepLevel() = prefs.edit().putFloat("level_${tool?.code}", level).apply { tool?.let { putInt("opacity_${it.code}", opacityOf(it)) } }.apply()

    /** Tebal goresan (dp). Naiknya makin cepat ke ujung tebal, supaya ukuran tipis mudah diatur. */
    val width: Float
        get() {
            val (thin, thick) = Range.getValue(tool)
            return thin + (thick - thin) * level.pow(1.6f)
        }

    /** Stylus pernah dipakai di HP ini: pilihan Otomatis lalu menganggap jari hanya untuk menggulir. */
    var stylusSeen: Boolean
        get() = prefs.getBoolean("stylus", false)
        set(v) { if (v != stylusSeen) prefs.edit().putBoolean("stylus", v).apply() }

    /** Petunjuk cara menggulir cukup sampai goresan pertama. */
    var hint by mutableStateOf(!prefs.getBoolean("known", false))
        private set

    fun drew() {
        if (!hint) return
        hint = false
        prefs.edit().putBoolean("known", true).apply()
    }

    private companion object {
        val DefaultColor = mapOf(InkTool.PEN to 0, InkTool.FOUNTAIN to 5, InkTool.PENCIL to 0, InkTool.MARKER to 1, InkTool.HIGHLIGHT to 3)
        val Range = mapOf<InkTool?, Pair<Float, Float>>(
            InkTool.PEN to (1f to 7f), InkTool.FOUNTAIN to (1.5f to 12f), InkTool.PENCIL to (1.2f to 12f), InkTool.MARKER to (3f to 20f), InkTool.HIGHLIGHT to (10f to 40f), null to (6f to 44f)
        )
    }
}
