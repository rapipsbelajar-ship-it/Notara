package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchTest {
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private val notes = listOf(
        Note(id = 1, title = "Belanja bulanan", content = "- [ ] Beras 5 kg\n- [x] Minyak goreng", updatedAt = now - day),
        Note(id = 2, title = "Ide liburan", content = "Ke Yogyakarta naik kereta, cari hotel dekat Malioboro", tags = "liburan,keluarga", updatedAt = now),
        Note(id = 3, title = "Résumé", content = "Café favorit", updatedAt = now - 2 * day)
    )
    private val events = listOf(
        Event(id = 10, title = "Rapat proyek", location = "Kantor Bandung", startAt = now + day, reminderId = 99),
        Event(id = 11, title = "Rapat bulanan", startAt = now - 3 * day),
        Event(id = 12, title = "Rapat tahunan", startAt = now + 5 * day)
    )
    private val reminders = listOf(
        Reminder(id = 99, title = "Rapat proyek", triggerAt = now + day - 900_000),
        Reminder(id = 20, title = "Bayar listrik", triggerAt = now + 2 * day)
    )
    private val txs = listOf(
        FinanceTx(id = 30, type = TxType.EXPENSE.name, amount = 25_000, category = "Belanja", wallet = "GoPay", note = "Indomaret", occurredAt = now - day),
        FinanceTx(id = 31, type = TxType.EXPENSE.name, amount = 150_000, category = "Tagihan", wallet = "Bank", note = "Listrik PLN", occurredAt = now)
    )

    private fun run(q: String) = GlobalSearch.search(q, notes, reminders, events, txs, now)

    @Test
    fun allTermsMustMatchInAnyOrder() {
        assertEquals(listOf(2L), run("kereta yogyakarta").notes.map { it.id })
        assertTrue(run("kereta bali").isEmpty)
    }

    @Test
    fun caseAndAccentInsensitive() {
        assertEquals(listOf(3L), run("RESUME cafe").notes.map { it.id })
    }

    @Test
    fun searchesAcrossKinds() {
        val r = run("listrik")
        assertEquals(listOf(20L), r.reminders.map { it.id })
        assertEquals(listOf(31L), r.transactions.map { it.id })
        assertEquals(2, r.total)
    }

    @Test
    fun amountWithOrWithoutDots() {
        assertEquals(listOf(30L), run("25000").transactions.map { it.id })
        assertEquals(listOf(30L), run("25.000").transactions.map { it.id })
        assertEquals(listOf(30L), run("25,000").transactions.map { it.id })
    }

    @Test
    fun eventsUpcomingFirstAndReminderOfEventHidden() {
        val r = run("rapat")
        assertEquals(listOf(10L, 12L, 11L), r.events.map { it.id })
        assertTrue(r.reminders.isEmpty())
    }

    @Test
    fun snippetDropsChecklistMarks() {
        val hit = run("minyak").notes.single()
        assertTrue(hit.snippet, hit.snippet.contains("Minyak goreng"))
        assertTrue(!hit.snippet.contains("[x]"))
    }

    @Test
    fun blankQueryIsEmpty() {
        assertTrue(run("   ").isEmpty)
    }
}
