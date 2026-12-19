package com.example.taikoban

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test

class AddSongUiTest {
    @get:Rule(order = 0)
    val keepLocalData = FreshLocalDataRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun hasTagStartingWith(prefix: String) = SemanticsMatcher("test tag starts with $prefix") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    private fun type(tag: String, text: String) {
        rule.onNodeWithTag(tag).performScrollTo().performTextInput(text)
    }

    private fun openAddSongFromSearch(query: String) {
        rule.onNodeWithContentDescription("Submit score").performClick()
        rule.onNodeWithTag("songSearch").performTextInput(query)
        // The results list fills in a beat after the typing and moves the button, so a click straight away can miss
        // (same race as the sleep in SubmitScoreUiTest).
        Thread.sleep(1000)
        rule.onNodeWithTag("addSong").performScrollTo().performClick()
    }

    private fun fillTheRest() {
        type("jpNameField", "ナイト・オブ・ナイツ")
        type("artistInput", "COOL&CREATE")
        rule.onNodeWithTag("genre_VARIETY").performScrollTo().performClick()
        for ((level, stars) in listOf("EASY" to "3", "MEDIUM" to "5", "HARD" to "7", "EXTREME" to "9")) {
            type("stars_$level", stars)
        }
    }

    @Test
    fun anAddedSongIsPickedAndShowsUnverifiedEverywhere() {
        openAddSongFromSearch("Night of Nights")
        // What was searched for is the English title already.
        rule.onNodeWithTag("enNameField").assertTextContains("Night of Nights")
        rule.onNodeWithTag("addSongButton").performScrollTo().assertIsNotEnabled()
        fillTheRest()
        rule.onNodeWithTag("addSongButton").performScrollTo().assertIsEnabled().performClick()

        // Back on the submit form with the new song picked.
        rule.onNodeWithTag("artistField").assertTextContains("COOL&CREATE")
        rule.onNodeWithTag("songUnverified").assertExists()
        Thread.sleep(1500) // see SubmitScoreUiTest: the first difficulty tap after picking can be lost
        rule.onNodeWithTag("difficulty_EXTREME").performScrollTo().performClick()
        rule.onNodeWithTag("crown_PASS").performScrollTo().performClick()
        for ((tag, value) in listOf(
            "pointsField" to "812340", "goodField" to "500", "okField" to "20",
            "badField" to "3", "drumRollField" to "10", "comboField" to "300",
        )) {
            type(tag, value)
        }
        rule.onNodeWithTag("submitButton").performScrollTo().assertIsEnabled().performClick()

        // Its card on the song list has the "?".
        rule.onNodeWithTag("songList").performScrollToNode(hasText("Night of Nights"))
        rule.onNode(hasTagStartingWith("songUnverified_added-")).assertIsDisplayed()
        // Built-in songs don't.
        rule.onNodeWithTag("songUnverified_gurenge").assertDoesNotExist()

        // Its leaderboard says it's unverified, and so is your score on it.
        rule.onAllNodesWithText("Night of Nights").onFirst().performClick()
        rule.onNodeWithTag("songUnverified").assertExists()
        rule.onNodeWithTag("leaderboard").performScrollToNode(hasTestTag("standing_local"))
        // On the podium, in your best and in the rankings.
        rule.onAllNodes(hasTestTag("unverified_local"), useUnmergedTree = true).onFirst().assertExists()
    }

    @Test
    fun aSongAlreadyInTheListCantBeAdded() {
        openAddSongFromSearch("Gurenge")
        fillTheRest()
        // The message follows the typing by a beat, and on a cold start (the first run after an install) a long one.
        rule.waitUntil(timeoutMillis = 10_000) { rule.onAllNodesWithText("Gurenge is already in the list").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Gurenge is already in the list").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("addSongButton").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun unverifiedScoresOnABuiltInSongHaveAQuestionMark() {
        rule.onNodeWithTag("songList").performScrollToNode(hasText("Gurenge"))
        rule.onAllNodesWithText("Gurenge").onFirst().performClick()
        rule.onNodeWithTag("songUnverified").assertDoesNotExist()
        // Unverified scores are left out until asked for.
        rule.onAllNodes(hasTagStartingWith("unverified_player"), useUnmergedTree = true).assertCountEquals(0)
        rule.onNodeWithTag("filter_unverified").performScrollTo().performClick()
        // Rows merge their parts, so look for the mark's description rather than its tag.
        rule.onNodeWithTag("leaderboard").performScrollToNode(hasContentDescription("Unverified", substring = true))
        rule.onAllNodes(hasTagStartingWith("unverified_player"), useUnmergedTree = true).onFirst().assertExists()
    }
}
