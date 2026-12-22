package com.notara.app.data

/**
 * v2.8: riwayat urungkan/ulangi. Yang disimpan adalah keadaan utuh sebelum tiap perubahan
 * ([RichText] dan [InkDoc] tidak bisa diubah, jadi murah disimpan). Ketikan beruntun
 * digabung per kata supaya sekali urungkan tidak cuma menghapus satu huruf.
 */
class EditHistory<T>(private val limit: Int = 200, private val weight: (T) -> Int = { 1 }, private val maxWeight: Int = 6_000_000) {
    private val undo = ArrayDeque<T>()
    private val redo = ArrayDeque<T>()
    private var group: String? = null
    private var groupAt = 0L

    val canUndo: Boolean get() = undo.isNotEmpty()
    val canRedo: Boolean get() = redo.isNotEmpty()

    /** Catat keadaan [before] sebelum berubah. [group] sama dan beruntun = satu langkah. */
    fun record(before: T, group: String?, now: Long) {
        val joined = group != null && group == this.group && now - groupAt < GAP_MS && undo.isNotEmpty()
        this.group = group
        groupAt = now
        redo.clear()
        if (joined) return
        undo.addLast(before)
        while (undo.size > limit || (undo.size > 1 && undo.sumOf { weight(it) } > maxWeight)) undo.removeFirst()
    }

    /** Ketikan berikutnya mulai langkah baru. */
    fun breakGroup() { group = null }

    fun undo(current: T): T? {
        val state = undo.removeLastOrNull() ?: return null
        redo.addLast(current)
        group = null
        return state
    }

    fun redo(current: T): T? {
        val state = redo.removeLastOrNull() ?: return null
        undo.addLast(current)
        group = null
        return state
    }

    fun clear() { undo.clear(); redo.clear(); group = null }

    companion object {
        private const val GAP_MS = 2_000L
    }
}
