package com.notara.app.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat

/**
 * v1.6.2: galeri di dalam Notara yang membaca foto langsung dari penyimpanan
 * internal HP (MediaStore) dengan izin foto Android. Dipakai karena pemilih
 * foto/galeri bawaan sebagian HP mengembalikan foto yang tidak bisa dibuka
 * aplikasi lain. Notara hanya MEMBACA foto yang kamu pilih; foto aslinya tidak
 * diubah atau dihapus.
 */
object DeviceGallery {

    data class Photo(val id: Long, val uri: Uri, val dateAdded: Long, val bucket: String)

    /** Izin yang diminta, sesuai versi Android. */
    fun permissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Akses penuh ke semua foto. */
    fun hasFullAccess(context: Context): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> granted(context, Manifest.permission.READ_MEDIA_IMAGES)
        else -> granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /** Android 14+: hanya foto pilihan yang diizinkan ("Pilih foto"). */
    fun hasPartialAccess(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 34 && !hasFullAccess(context) &&
            granted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    fun hasAnyAccess(context: Context): Boolean = hasFullAccess(context) || hasPartialAccess(context)

    /** Foto terbaru di HP (maks [limit]). Berat: thread latar. */
    fun query(context: Context, limit: Int = 600): List<Photo> {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        val out = ArrayList<Photo>()
        context.contentResolver.query(
            collection, projection, null, null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dateCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val bucketCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            while (c.moveToNext() && out.size < limit) {
                val id = c.getLong(idCol)
                out += Photo(
                    id = id,
                    uri = ContentUris.withAppendedId(collection, id),
                    dateAdded = c.getLong(dateCol),
                    bucket = if (bucketCol >= 0) c.getString(bucketCol).orEmpty() else ""
                )
            }
        }
        return out
    }

    /** v3.0: lepaskan gambar yang disimpan di memori; dibaca lagi dari berkasnya bila perlu. */
    fun forget() = thumbs.evictAll()

    private val thumbs = object : LruCache<Long, ImageBitmap>(
        (Runtime.getRuntime().maxMemory() / 16).coerceAtMost(32L * 1024 * 1024).toInt()
    ) {
        override fun sizeOf(key: Long, value: ImageBitmap): Int = (value.width * value.height * 4).coerceAtLeast(1)
    }

    fun cachedThumb(id: Long): ImageBitmap? = thumbs.get(id)

    /** Gambar kecil untuk grid. Berat: thread latar. */
    fun thumbnail(context: Context, photo: Photo): ImageBitmap? {
        thumbs.get(photo.id)?.let { return it }
        val bmp = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(photo.uri, Size(240, 240), null)
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Thumbnails.getThumbnail(
                    context.contentResolver, photo.id, MediaStore.Images.Thumbnails.MINI_KIND, null
                )
            }
        }.getOrNull() ?: return null
        return bmp.asImageBitmap().also { thumbs.put(photo.id, it) }
    }
}
