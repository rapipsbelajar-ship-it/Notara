package com.notara.app.data

import com.notara.app.backup.BackupArchive
import com.notara.app.backup.BackupContents
import com.notara.app.backup.BackupReader
import com.notara.app.backup.MediaKind
import com.notara.app.backup.MissingMedia
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Alat bantu tes backup: menulis dan membaca di memori dengan jalur yang sama seperti aplikasi. */
internal const val TEST_ITERATIONS = 2_000

internal fun Backup.toJson(
    notes: List<Note> = emptyList(), reminders: List<Reminder> = emptyList(), events: List<Event> = emptyList(),
    finance: List<FinanceTx> = emptyList(), budgets: List<Budget> = emptyList(), recurring: List<RecurringTx> = emptyList(),
    goals: List<SavingsGoal> = emptyList(), deposits: List<SavingsDeposit> = emptyList(),
    debts: List<Debt> = emptyList(), payments: List<DebtPayment> = emptyList(),
    extras: Backup20.Extras = Backup20.Extras()
): String = jsonOf(Backup.Content(notes, reminders, events, finance, budgets, recurring, goals, deposits, debts, payments, extras))

internal fun jsonOf(content: Backup.Content, media: (MediaKind, String) -> ByteArray? = { _, _ -> null }): String {
    val out = java.io.StringWriter()
    Backup.writeJson(out, content) { kind, id -> media(kind, id)?.let { ByteArrayInputStream(it) } }
    return out.toString()
}

/** Media yang dibaca disimpan di sini; nama tampungannya = nomor urut. */
internal class Staged {
    val files = mutableListOf<ByteArray>()
    val stage: (MediaKind, java.io.InputStream) -> String = { _, input -> files += input.readBytes(); (files.size - 1).toString() }
    fun text(name: String) = String(files[name.toInt()])
}

internal fun read(file: ByteArray, password: String? = null, staged: Staged = Staged()): BackupContents? =
    BackupReader.read(ByteArrayInputStream(file), { salt, n -> password?.let { BackupCrypto.deriveKey(it, salt, n) } }, staged.stage)

internal fun sealed(
    content: Backup.Content, password: String, missing: MutableList<MissingMedia> = mutableListOf(),
    media: (MediaKind, String) -> ByteArray? = { _, _ -> null }
): ByteArray {
    val salt = BackupCrypto.newSalt()
    val out = ByteArrayOutputStream()
    BackupCrypto.sealing(out, BackupCrypto.deriveKey(password, salt, TEST_ITERATIONS), salt, TEST_ITERATIONS).use { s ->
        missing += BackupArchive.write(s, content, { kind, id -> media(kind, id)?.let { ByteArrayInputStream(it) } })
    }
    return out.toByteArray()
}

/** File .ntbak persis buatan Notara 1.6 sampai 2.8 (satu GCM untuk seluruh JSON + GZIP). */
internal fun oldSealed(json: String, password: String): ByteArray {
    val salt = BackupCrypto.newSalt()
    val key = BackupCrypto.deriveKey(password, salt, TEST_ITERATIONS)
    val iv = ByteArray(12) { (it * 7 + 1).toByte() }
    val header = ByteBuffer.allocate(8 + 4 + 1 + salt.size + 12)
        .put("NTRBAK01".toByteArray()).putInt(TEST_ITERATIONS).put(salt.size.toByte()).put(salt).put(iv).array()
    val zipped = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(json.toByteArray()) } }.toByteArray()
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
    cipher.updateAAD(header)
    return header + cipher.doFinal(zipped)
}
