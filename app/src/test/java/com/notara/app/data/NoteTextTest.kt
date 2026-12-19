package com.notara.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NoteTextTest {

    private val list = "Belanja\n- [x] Susu\n- [ ] Roti\n- [X] Telur\n- [ ] Kopi\n\nCatatan lain\n- [x] Satu\n- [ ] Dua"

    @Test
    fun progressCountsChecklistOnly() {
        assertEquals(3 to 6, NoteText.checklistProgress(list))
        assertEquals(0 to 0, NoteText.checklistProgress("tanpa checklist\n- daftar biasa"))
        assertEquals(0 to 1, NoteText.checklistProgress("- [ ]"))
    }

    @Test
    fun uncheckAllKeepsText() {
        assertEquals(
            "Belanja\n- [ ] Susu\n- [ ] Roti\n- [ ] Telur\n- [ ] Kopi\n\nCatatan lain\n- [ ] Satu\n- [ ] Dua",
            NoteText.uncheckAll(list)
        )
        assertEquals("  - [ ] Menjorok", NoteText.uncheckAll("  - [x] Menjorok"))
    }

    @Test
    fun moveCheckedToBottomPerGroup() {
        assertEquals(
            "Belanja\n- [ ] Roti\n- [ ] Kopi\n- [x] Susu\n- [X] Telur\n\nCatatan lain\n- [ ] Dua\n- [x] Satu",
            NoteText.moveCheckedToBottom(list)
        )
    }

    @Test
    fun tagsAreCleaned() {
        assertEquals(listOf("belanja", "Urgent", "kerja"), NoteText.parseTags(" #belanja, Urgent,,urgent , kerja "))
        assertEquals("a,b", NoteText.joinTags(listOf("a", "#b", "A")))
    }
}
