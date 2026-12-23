package com.notara.app.ui

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.notara.app.data.InkTool
import com.notara.app.ui.kit.NotaraColors
import kotlin.math.pow

val InkColorNames = listOf("Tinta", "Merah", "Oranye", "Kuning", "Hijau", "Biru", "Ungu", "Merah muda")

/** Warna coretan mengikuti tema: "Tinta" = warna tulisan, jadi tetap terbaca di gelap & terang. */
fun inkColor(c: NotaraColors, index: Int): Color = when (index) {
    1 -> c.red
    2 -> c.orange
    3 -> c.yellow
    4 -> c.green
    5 -> c.blue
    6 -> c.purple
    7 -> c.pink
    else -> c.label
}

/**
 * Alat yang dipilih di bilah coret. Warna & tebal diingat per alat, juga setelah aplikasi ditutup
 * (v2.9), jadi mencoret berikutnya langsung dengan alat yang biasa dipakai.
 */
@Stable
class InkBrush(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("notara_ink", Context.MODE_PRIVATE)

    var active by mutableStateOf(false)
    /** Null = penghapus. */
    var tool by mutableStateOf<InkTool?>(InkTool.entries.firstOrNull { it.code == prefs.getString("tool", null) } ?: InkTool.PEN)
        private set

    private val colors = mutableStateMapOf<InkTool, Int>().apply {
        InkTool.entries.forEach { put(it, prefs.getInt("color_${it.code}", DefaultColor.getValue(it)).coerceIn(InkColorNames.indices)) }
    }
    private val levels = mutableStateMapOf<InkTool?, Float>().apply {
        (InkTool.entries + null).forEach {
            put(it, prefs.getFloat("level_${it?.code}", if (it == null || it == InkTool.HIGHLIGHT) 0.5f else 0.35f).coerceIn(0f, 1f))
        }
    }

    fun use(next: InkTool?) {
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

    /** Tebal 0..1 dalam rentang alatnya. */
    var level: Float
        get() = levels[tool] ?: 0.35f
        set(v) { levels[tool] = v.coerceIn(0f, 1f) }

    fun keepLevel() = prefs.edit().putFloat("level_${tool?.code}", level).apply()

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
        val DefaultColor = mapOf(InkTool.PEN to 0, InkTool.MARKER to 1, InkTool.HIGHLIGHT to 3)
        val Range = mapOf<InkTool?, Pair<Float, Float>>(
            InkTool.PEN to (1f to 7f), InkTool.MARKER to (3f to 20f), InkTool.HIGHLIGHT to (10f to 40f), null to (6f to 44f)
        )
    }
}
