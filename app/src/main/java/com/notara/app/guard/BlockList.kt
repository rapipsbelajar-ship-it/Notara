package com.notara.app.guard

import android.content.Context
import com.notara.app.CrashReporter
import com.notara.app.data.BlockMatcher
import java.util.zip.GZIPInputStream

/**
 * v2.1: daftar blokir yang dipakai pemblokir: daftar bawaan di kode, daftar tambahan
 * di aset (assets/blocklist/, bila ada saat build), dan situs/kata tambahan pengguna.
 * Dibuat sekali lalu disimpan; dibangun ulang bila daftar pengguna berubah.
 */
object BlockList {

    @Volatile private var base: Set<String>? = null
    @Volatile private var hashed: LongArray? = null
    @Volatile private var cached: BlockMatcher? = null
    @Volatile private var cachedKey: String = ""

    fun matcher(context: Context): BlockMatcher {
        val sites = GuardPrefs.extraSites(context)
        val words = GuardPrefs.extraWords(context)
        val key = sites.sorted().joinToString(",") + "|" + words.sorted().joinToString(",")
        cached?.let { if (key == cachedKey) return it }
        val domains = HashSet(baseDomains(context))
        sites.forEach { BlockMatcher.normalizeHost(it)?.let(domains::add) }
        val allWords = BlockMatcher.DefaultWords + words.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        return BlockMatcher(domains, allWords, hashedDomains = hashedDomains(context)).also {
            cached = it
            cachedKey = key
        }
    }

    /** Jumlah domain di daftar (untuk ditampilkan). */
    fun size(context: Context): Int = baseDomains(context).size + hashedDomains(context).size + GuardPrefs.extraSites(context).size

    /** v2.4: daftar besar (hash) dari aset assets/blocklist/domains.bin, bila ada saat build. */
    private fun hashedDomains(context: Context): LongArray {
        hashed?.let { return it }
        synchronized(this) {
            hashed?.let { return it }
            val loaded = runCatching {
                context.assets.open("blocklist/domains.bin").use { BlockMatcher.readHashed(it) }
            }.onFailure {
                if (it !is java.io.FileNotFoundException) CrashReporter.logError(context, "Daftar blokir besar gagal dibaca", it)
            }.getOrDefault(LongArray(0))
            hashed = loaded
            return loaded
        }
    }

    private fun baseDomains(context: Context): Set<String> {
        base?.let { return it }
        synchronized(this) {
            base?.let { return it }
            val set = HashSet<String>(BlockMatcher.DefaultDomains)
            runCatching {
                val assets = context.assets
                assets.list("blocklist")?.filter { it.endsWith(".txt") || it.endsWith(".txt.gz") }?.forEach { name ->
                    val stream = assets.open("blocklist/$name")
                    val input = if (name.endsWith(".gz")) GZIPInputStream(stream) else stream
                    input.bufferedReader().use { BlockMatcher.parseList(it.readText(), set) }
                }
            }.onFailure { CrashReporter.logError(context, "Daftar blokir di aset gagal dibaca", it) }
            base = set
            return set
        }
    }
}
