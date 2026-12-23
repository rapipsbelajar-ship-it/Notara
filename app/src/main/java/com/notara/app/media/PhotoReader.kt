package com.notara.app.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * v3.0: baca teks cetak di satu foto catatan dengan ML Kit yang sudah dipakai pembaca struk (modelnya ikut
 * terpasang, tanpa internet). Hanya berjalan saat diminta; tidak ada foto yang dibaca diam-diam.
 */
object PhotoReader {
    suspend fun read(context: Context, fileName: String): String {
        val bitmap = withContext(Dispatchers.IO) {
            val bytes = AttachmentStore.decrypt(context, AttachmentStore.file(context, fileName).readBytes())
            requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) { "Foto tidak terbaca" }
        }
        try { return read(bitmap) } finally { bitmap.recycle() }
    }

    suspend fun read(bitmap: Bitmap): String {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val text = suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
            }
            return text.textBlocks.sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 })).joinToString("\n") { it.text }.trim()
        } finally {
            runCatching { recognizer.close() }
        }
    }
}
