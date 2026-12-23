package com.notara.app.media

import android.content.Context
import com.notara.app.data.LocalKeys
import com.notara.app.data.StreamGcm
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * v2.9: baca/tulis file media terenkripsi secara bertahap, dipakai rekaman suara, backup, dan
 * pemulihan. Bentuk filenya sama dengan sejak v1.6 (IV 12 byte | isi | tag 16 byte).
 */
object MediaFiles {
    /** Sampai ukuran ini lebih cepat sekaligus lewat GCM bawaan (dipercepat perangkat keras). */
    private const val IN_MEMORY = 4L * 1024 * 1024

    /**
     * Isi asli [file] yang sudah dipastikan utuh, atau null bila tidak ada atau rusak.
     * File besar dibaca dua kali (cek dulu, baru dialirkan) supaya tidak pernah menumpuk di memori.
     */
    fun open(context: Context, file: File): InputStream? {
        if (!file.exists()) return null
        if (file.length() <= IN_MEMORY) {
            return runCatching { ByteArrayInputStream(AttachmentStore.decrypt(context, file.readBytes())) }.getOrNull()
        }
        val key = LocalKeys.attachmentKey(context)
        return if (StreamGcm.verify(file, key)) StreamGcm.open(file, key) else null
    }

    /** Simpan ke [target] lewat file sementara, jadi tidak pernah ada file setengah jadi dengan nama aslinya. */
    fun write(context: Context, target: File, fill: (OutputStream) -> Unit) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            StreamGcm.encrypting(tmp.outputStream().buffered(64 * 1024), LocalKeys.attachmentKey(context)).use(fill)
            check(tmp.renameTo(target)) { "File gagal disimpan" }
        } finally {
            tmp.delete()
        }
    }
}
