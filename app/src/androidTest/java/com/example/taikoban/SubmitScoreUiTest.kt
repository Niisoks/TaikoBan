package com.example.taikoban

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SubmitScoreUiTest {

    // These expect the default name.
    @get:Rule(order = 0)
    val keepLocalData = FreshLocalDataRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun openFormAndPickGurenge() {
        rule.onNodeWithContentDescription("Submit score").performClick()
        rule.onNodeWithTag("songSearch").performTextInput("guren")
        assertEquals(1, rule.onAllNodesWithTag("songResult").fetchSemanticsNodes().size)
        rule.onAllNodesWithTag("songResult").onFirst().performClick()
        // The first tap on a difficulty card straight after picking is sometimes lost (on main too),
        // and waitForIdle doesn't cover it. Root cause unknown; a pause makes it reliable.
        Thread.sleep(SETTLE_MS)
    }

    private companion object {
        const val SETTLE_MS = 1500L
    }

    private fun type(tag: String, text: String) {
        rule.onNodeWithTag(tag).performScrollTo().performTextInput(text)
    }

    @Test
    fun pickingSongFillsAndLocksDetails() {
        openFormAndPickGurenge()
        rule.onNodeWithTag("artistField").assertTextContains("LiSA").assertIsNotEnabled()
        rule.onNodeWithTag("genreField").assertTextContains("Anime").assertIsNotEnabled()
        rule.onNodeWithTag("seriesField").assertIsNotEnabled()
        // Gurenge has Extreme+, so all five difficulties are offered.
        rule.onNodeWithTag("difficulty_EXTRA_EXTREME").assertExists()
        rule.onNodeWithTag("submitButton").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun invalidCrownBlocksSubmitWithMessage() {
        openFormAndPickGurenge()
        rule.onNodeWithTag("difficulty_EXTREME").performScrollTo().performClick()
        rule.onNodeWithTag("crown_DONDER_FULL_COMBO").performScrollTo().performClick()
        type("pointsField", "900000")
        type("goodField", "500")
        type("okField", "20")
        type("badField", "0")
        type("comboField", "520")
        type("drumRollField", "10")
        rule.onNodeWithText("A Donderful Combo can't have any Ok or Bad notes").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("submitButton").assertIsNotEnabled()
    }

    @Test
    fun submittedScoreShowsOnLeaderboard() {
        openFormAndPickGurenge()
        rule.onNodeWithTag("difficulty_EXTREME").performScrollTo().performClick()
        rule.onNodeWithTag("crown_FULL_COMBO").performScrollTo().performClick()
        rule.onNodeWithTag("peripheral_DRUM").performScrollTo().performClick()
        type("pointsField", "987654")
        type("goodField", "500")
        type("okField", "20")
        type("badField", "0")
        type("comboField", "520")
        type("drumRollField", "33")

        rule.onNodeWithTag("submitButton").performScrollTo().assertIsEnabled().performClick()

        // Back on the song list: open Gurenge's leaderboard and find the new entry.
        rule.onNodeWithTag("songList").performScrollToNode(hasText("Gurenge"))
        // The song's own card has picked up the crown.
        rule.onAllNodes(hasContentDescription("Your best: Full Combo", substring = true)).onFirst().assertExists()
        rule.onAllNodesWithText("Gurenge").onFirst().performClick()
        rule.onNodeWithTag("leaderboard").performScrollToNode(hasTestTag("standing_local"))
        rule.onNodeWithTag("standing_local").assertIsDisplayed()
        rule.onAllNodesWithText("987654", useUnmergedTree = true).onFirst().assertExists()
        rule.onAllNodesWithText("You", useUnmergedTree = true).onFirst().assertExists()
    }
}
