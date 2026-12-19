package com.example.taikoban

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.example.taikoban.ui.taiko.TaikoColors
import com.example.taikoban.ui.taiko.darker
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LeaderboardUiTest {

    @get:Rule(order = 0)
    val keepLocalData = FreshLocalDataRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun openGurenge() {
        rule.onNodeWithTag("songList").performScrollToNode(hasText("Gurenge"))
        rule.onAllNodesWithText("Gurenge").onFirst().performClick()
        rule.onNodeWithTag("leaderboard").assertIsDisplayed()
    }

    private fun scrollBoardTo(matcher: SemanticsMatcher) {
        rule.onNodeWithTag("leaderboard").performScrollToNode(matcher)
    }

    @Test
    fun songOpensItsOwnScreenAndBackReturns() {
        openGurenge()
        rule.onNodeWithTag("artistField").assertTextContains("LiSA")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithTag("songList").assertIsDisplayed()
    }

    @Test
    fun statusBarMatchesTheBannerAcrossNavigation() {
        fun statusBar(): Int {
            var color = 0
            rule.runOnUiThread { color = rule.activity.window.statusBarColor }
            return color
        }
        rule.waitForIdle()
        val banner = TaikoColors.Don.darker(0.55f).toArgb()
        assertEquals(banner, statusBar())
        openGurenge()
        scrollBoardTo(hasTestTag("submitForSong"))
        rule.onNodeWithTag("submitForSong").performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        assertEquals(banner, statusBar())
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        assertEquals(banner, statusBar())
    }

    @Test
    fun boardCarriesTheGenresPatternButSubmittingDoesNot() {
        openGurenge()
        rule.onNodeWithTag("leaderboardBackground_ANIME").assertExists()
        scrollBoardTo(hasTestTag("submitForSong"))
        rule.onNodeWithTag("submitForSong").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("leaderboardBackground_ANIME").assertDoesNotExist()
    }

    @Test
    fun controllerFilterCanBeSelected() {
        openGurenge()
        scrollBoardTo(hasTestTag("filter_DRUM"))
        rule.onNodeWithTag("filter_DRUM").performClick().assertIsSelected()
    }

    @Test
    fun submittingFromTheBoardComesBackToItWithTheScore() {
        openGurenge()
        rule.onNodeWithTag("difficulty_HARD").assertContentDescriptionContains("Your best: No crown")
        scrollBoardTo(hasTestTag("submitForSong"))
        rule.onNodeWithTag("submitForSong").performClick()

        // The song and difficulty came along, so only the score needs filling in.
        rule.onNodeWithTag("artistField").assertTextContains("LiSA")
        // A different difficulty from the board it was opened on: the board should follow the score.
        rule.onNodeWithTag("difficulty_HARD").performScrollTo().performClick()
        rule.onNodeWithTag("crown_PASS").performScrollTo().performClick()
        for ((tag, value) in listOf(
            "pointsField" to "912340", "goodField" to "500", "okField" to "20",
            "badField" to "3", "drumRollField" to "10", "comboField" to "300",
        )) {
            rule.onNodeWithTag(tag).performScrollTo().performTextInput(value)
        }
        rule.onNodeWithTag("submitButton").performScrollTo().performClick()

        scrollBoardTo(hasTestTag("standing_local"))
        rule.onNodeWithTag("standing_local").assertIsDisplayed()
        rule.onAllNodesWithText("912340", useUnmergedTree = true).onFirst().assertExists()

        scrollBoardTo(hasTestTag("difficulty_HARD"))
        rule.onNodeWithTag("difficulty_HARD").assertContentDescriptionContains("Your best: Clear")
        rule.onNodeWithTag("difficulty_EXTREME").assertContentDescriptionContains("Your best: No crown")

        // And it's all still there after a rotation.
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        scrollBoardTo(hasTestTag("standing_local"))
        rule.onNodeWithTag("standing_local").assertIsDisplayed().performClick()
        scrollBoardTo(hasTestTag("playDetails"))
    }
}
