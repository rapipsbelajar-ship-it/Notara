package com.notara.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DayOverviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun shortcutsReachTheCorrectDestination() {
        var selected = ""
        compose.setContent {
            NotaraTheme {
                DayOverview(2, 3, 1, 4, { selected = "focus" }, { selected = "habits" })
            }
        }
        compose.onNodeWithText("2 acara · 3 pengingat").assertIsDisplayed()
        compose.onNodeWithText("Sesi fokus").performClick()
        compose.runOnIdle { assertEquals("focus", selected) }
        compose.onNodeWithText("Kebiasaan  1/4").performClick()
        compose.runOnIdle { assertEquals("habits", selected) }
    }

    @Test fun emptyDayStillOffersActions() {
        compose.setContent { NotaraTheme { DayOverview(0, 0, 0, 0, {}, {}) } }
        compose.onNodeWithText("Agenda hari ini masih kosong").assertIsDisplayed()
        compose.onNodeWithText("Atur kebiasaan").assertIsDisplayed()
    }
}
