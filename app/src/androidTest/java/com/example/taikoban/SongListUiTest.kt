package com.example.taikoban

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.example.taikoban.objects.Genre
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SongListUiTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun tapGenre(genre: Genre) {
        rule.onNodeWithTag("genre_$genre").performClick()
        rule.waitForIdle()
    }

    private fun assertCurrent(genre: Genre) {
        rule.onNodeWithTag("genre_$genre").assertIsSelected()
        rule.onNodeWithTag("background_$genre").assertExists()
        for (other in Genre.values().filter { it != genre }) rule.onNodeWithTag("background_$other").assertDoesNotExist()
    }

    @Test
    fun everyGenreTabShowsThatGenresBackground() {
        // Both directions, as the short genres at either end are the easy ones to skip.
        for (genre in Genre.values().toList() + Genre.values().reversed()) {
            tapGenre(genre)
            assertCurrent(genre)
        }
    }

    private fun tabHeight(genre: Genre) =
        rule.onNodeWithTag("genre_$genre").getUnclippedBoundsInRoot().let { it.bottom - it.top }

    private fun assertOnlyCurrentIsOut(current: Genre) {
        for (genre in Genre.values()) {
            if (genre == current) assertTrue("$genre is hidden", tabHeight(genre) >= 40.dp)
            else assertTrue("$genre is out", tabHeight(genre) <= 14.dp)
        }
    }

    @Test
    fun onlyTheCurrentTabIsOutToBeginWith() {
        rule.waitForIdle()
        assertOnlyCurrentIsOut(Genre.POP)
    }

    @Test
    fun scrollingUpRevealsTheTabsAndScrollingDownHidesThem() {
        val list = rule.onNodeWithTag("songList")
        list.performTouchInput { swipeUp(durationMillis = 400) }
        rule.waitForIdle()
        // Including after the snap has settled, which can move backwards.
        assertTrue(Genre.values().count { tabHeight(it) > 14.dp } == 1)

        list.performTouchInput { swipeDown(startY = centerY, endY = bottom - 10, durationMillis = 400) }
        rule.waitForIdle()
        for (genre in Genre.values()) assertTrue("$genre didn't come out", tabHeight(genre) >= 38.dp)

        list.performTouchInput { swipeUp(durationMillis = 400) }
        rule.waitForIdle()
        assertTrue(Genre.values().count { tabHeight(it) > 14.dp } == 1)
    }

    @Test
    fun pickingAGenreTucksTheTabsAwayAgain() {
        rule.onNodeWithTag("songList").performTouchInput { swipeDown() }
        rule.waitForIdle()
        tapGenre(Genre.CLASSICAL)
        assertOnlyCurrentIsOut(Genre.CLASSICAL)
    }

    @Test
    fun songsUnderTheTuckedAwayTabsCanStillBeTouched() {
        tapGenre(Genre.ANIME)
        // In the band the current tab hangs into, but off to the side of it and below the slivers.
        rule.onNodeWithTag("songList").performTouchInput {
            swipe(Offset(width * 0.9f, 28.dp.toPx()), Offset(width * 0.9f, bottom - 20), 400)
        }
        rule.waitForIdle()
        assertCurrent(Genre.POP)
    }

    @Test
    fun scrollingToTheEndReachesTheLastGenre() {
        repeat(14) {
            rule.onNodeWithTag("songList").performTouchInput { swipeUp(durationMillis = 120) }
            rule.waitForIdle()
        }
        assertCurrent(Genre.NAMCO_ORIGINAL)
    }

    @Test
    fun backgroundIsKeptWhenComingBackFromALeaderboard() {
        tapGenre(Genre.ANIME)
        rule.onNodeWithTag("songList").performScrollToNode(hasText("Gurenge"))
        rule.waitForIdle()
        rule.onAllNodesWithText("Gurenge").onFirst().performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitForIdle()
        assertCurrent(Genre.ANIME)
    }

    @Test
    fun searchingNarrowsTheListAndClosingBringsItBack() {
        rule.onNodeWithTag("searchButton").performClick()
        rule.onNodeWithTag("songListSearch").performTextInput("gurenge")
        // What the list is built from narrows to the one song. (The test's semantics tree keeps the old rows
        // around for a while after a filter, so this checks the list itself, and the screen is checked below.)
        val vm = ViewModelProvider(rule.activity)[LocalScoreBoardViewModel::class.java]
        rule.waitUntil(timeoutMillis = 5_000) { vm.filteredScoreBoard.value.map { it.song.enName } == listOf("Gurenge") }
        rule.onAllNodesWithText("Gurenge").onFirst().assertIsDisplayed()
        // The genre tabs make way for the search bar, and the add button stays.
        rule.onNodeWithTag("genre_POP").assertDoesNotExist()

        rule.onNodeWithTag("closeSearch").performClick()
        rule.onNodeWithTag("songListSearch").assertDoesNotExist()
        rule.onNodeWithTag("songList").performScrollToNode(hasText("Rolling Star"))
        rule.onNodeWithTag("genre_POP").assertExists()
    }

    @Test
    fun aSearchWithNothingInItSaysSo() {
        rule.onNodeWithTag("searchButton").performClick()
        rule.onNodeWithTag("songListSearch").performTextInput("zzzzzz")
        rule.onNodeWithTag("noSongsMatch").assertIsDisplayed()
    }

    @Test
    fun backClosesTheSearchBeforeLeaving() {
        rule.onNodeWithTag("searchButton").performClick()
        rule.onNodeWithTag("songListSearch").performTextInput("gurenge")
        rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag("songListSearch").assertDoesNotExist()
        rule.onNodeWithTag("songList").assertIsDisplayed()
    }
}
