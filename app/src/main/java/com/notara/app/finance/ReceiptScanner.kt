package com.notara.app.finance

import android.content.Context
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.notara.app.data.ReceiptParser
import com.notara.app.media.AttachmentStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * v1.8: baca teks foto struk di HP dengan ML Kit Text Recognition (model ikut
 * terpasang di aplikasi, tanpa internet dan tanpa Google Play Services), lalu
 * ambil total, toko, dan tanggalnya dengan [ReceiptParser]. Fotonya tidak disimpan.
 */
object ReceiptScanner {

    /** Sisi terpanjang foto yang dibaca; cukup tajam untuk struk, hemat memori. */
    private const val MAX_SIDE = 2000

    suspend fun scan(context: Context, file: File): ReceiptParser.Result {
        val bitmap = withContext(Dispatchers.IO) { AttachmentStore.decodeUpright(file, MAX_SIDE) }
        try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                val text = suspendCancellableCoroutine { cont ->
                    recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                        .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
                }
                val lines = text.textBlocks.flatMap { block ->
                    block.lines.map { line ->
                        val box = line.boundingBox
                        ReceiptParser.OcrLine(
                            text = line.text,
                            top = box?.top ?: 0,
                            bottom = box?.bottom ?: 0,
                            left = box?.left ?: 0,
                            right = box?.right ?: 0
                        )
                    }
                }
                return withContext(Dispatchers.Default) { ReceiptParser.parse(lines) }
            } finally {
                runCatching { recognizer.close() }
            }
        } finally {
            bitmap.recycle()
        }
    }
}
