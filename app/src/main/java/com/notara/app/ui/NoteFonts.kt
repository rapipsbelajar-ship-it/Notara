package com.notara.app.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import com.notara.app.R
import com.notara.app.data.NoteFontList
import com.notara.app.media.FontStore

/**
 * v3.0: pembuka huruf catatan. Berkasnya baru dibaca saat dipakai dan disimpan sebentar di memori,
 * jadi sepuluh pilihan huruf tidak memperlambat catatan yang hanya memakai satu.
 */
object NoteFonts {
    /** Judul di catatan yang memakai huruf bawaan Notara. */
    const val HEADING = "caladea"

    private var app: Context? = null
    private val cache = LruCache<String, Typeface>(40)

    fun init(context: Context) { if (app == null) app = context.applicationContext }

    /** Huruf [key] setebal [weight]. Yang tidak bisa dibuka diganti huruf bawaan HP. */
    fun get(key: String, weight: Int, italic: Boolean): Typeface {
        val id = "$key/$weight/$italic"
        cache.get(id)?.let { return it }
        val made = runCatching { load(key, weight).let { if (italic) Typeface.create(it, Typeface.ITALIC or it.style) else it } }
            .getOrElse { Typeface.create(Typeface.DEFAULT, (if (weight >= 600) Typeface.BOLD else 0) or (if (italic) Typeface.ITALIC else 0)) }
        // Sebelum [init], hurufnya belum bisa dibuka: jangan sampai pengganti sementaranya terpakai terus.
        if (app != null) cache.put(id, made)
        return made
    }

    fun family(key: String, weight: Int = 400): FontFamily = FontFamily(get(key, weight, false))

    /** Huruf pribadi dihapus atau diganti. */
    fun forget() = cache.evictAll()

    private fun load(key: String, weight: Int): Typeface {
        val c = app ?: return Typeface.DEFAULT
        fun res(id: Int) = ResourcesCompat.getFont(c, id)!!
        return when (key) {
            "", "inter" -> res(if (weight >= 550) R.font.inter_semibold else if (weight >= 450) R.font.inter_medium else R.font.inter_regular)
            HEADING -> res(R.font.caladea_bold)
            "system" -> if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, weight, false)
                else Typeface.create(if (weight < 350) "sans-serif-light" else if (weight in 450..599) "sans-serif-medium" else "sans-serif", if (weight >= 600) Typeface.BOLD else 0)
            "poppins" -> Typeface.createFromAsset(c.assets, "fonts/poppins-${if (weight >= 600) 700 else if (weight >= 450) 500 else 400}.ttf")
            else -> if (key.startsWith(NoteFontList.USER)) {
                val file = Typeface.createFromFile(FontStore.file(c, key.removePrefix(NoteFontList.USER)))
                if (weight >= 600) Typeface.create(file, Typeface.BOLD) else file
            } else variable(c, "fonts/$key.ttf", weight)
        }
    }

    /** Satu berkas berisi semua ketebalan. Sebelum Android 8 hanya ketebalan dasarnya yang bisa dipakai. */
    private fun variable(c: Context, path: String, weight: Int): Typeface {
        if (Build.VERSION.SDK_INT >= 26) {
            Typeface.Builder(c.assets, path).setFontVariationSettings("'wght' $weight").setWeight(weight).build()?.let { return it }
        }
        val base = Typeface.createFromAsset(c.assets, path)
        return if (weight >= 600) Typeface.create(base, Typeface.BOLD) else base
    }
}
