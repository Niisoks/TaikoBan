package com.example.taikoban

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import com.example.taikoban.data.PreferencesProfileStore
import com.example.taikoban.data.Catalogue
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Game
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.MochiColour
import com.example.taikoban.objects.MochiFace
import com.example.taikoban.objects.MochiHat
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Profile
import com.example.taikoban.objects.ProfileAvatar
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.ui.mochi.color
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileUiTest {

    @get:Rule(order = 0)
    val keepLocalData = FreshLocalDataRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val saved get() = PreferencesProfileStore(rule.activity as Context).load()

    private fun openProfile() {
        rule.onNodeWithTag("profileButton").performClick()
        rule.onNodeWithTag("profilePortrait").assertIsDisplayed()
    }

    private fun openMochiEditor() {
        openProfile()
        rule.onNodeWithTag("profilePortrait").performClick()
        pick("avatar_MOCHI")
    }

    private fun pick(tag: String) {
        rule.onNodeWithTag(tag).performScrollTo().performClick().assertIsSelected()
    }

    @Test
    fun everyColourChangesTheMochiItself() {
        openMochiEditor()
        for (colour in MochiColour.values()) {
            pick("colour_$colour")
            val preview = rule.onNodeWithTag("avatarPreview").captureToImage().toPixelMap()
            val forehead = preview[preview.width / 2, (preview.height * 0.3f).toInt()]
            assertEquals("$colour", colour.color.toArgb(), forehead.toArgb())
        }
    }

    @Test
    fun everyFaceAndHatCanBePickedAndIsSaved() {
        openMochiEditor()
        MochiFace.values().forEach { pick("face_$it") }
        MochiHat.values().forEach { pick("hat_$it") }
        assertEquals(ProfileAvatar.MOCHI, saved.avatar)
        assertEquals(MochiFace.values().last(), saved.mochi.face)
        assertEquals(MochiHat.values().last(), saved.mochi.hat)
    }

    @Test
    fun mochiSurvivesRecreatingAndSwitchingToTheDrumAndBack() {
        openMochiEditor()
        pick("colour_SKY")
        pick("hat_TOP_HAT")
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        rule.onNodeWithTag("colour_SKY").assertIsSelected()
        pick("avatar_DRUM")
        rule.onNodeWithTag("colour_SKY").assertDoesNotExist()
        pick("avatar_MOCHI")
        rule.onNodeWithTag("colour_SKY").assertIsSelected()
        rule.onNodeWithTag("hat_TOP_HAT").assertIsSelected()
    }

    @Test
    fun customiseButtonOpensTheEditorAndBackReturns() {
        openProfile()
        rule.onNodeWithTag("customise").performClick()
        rule.onNodeWithTag("avatar_DRUM").assertIsSelected()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithTag("profilePortrait").assertIsDisplayed()
    }

    @Test
    fun nameSurvivesRecreating() {
        openProfile()
        rule.onNodeWithTag("nameField").performScrollTo().performTextInput("Taro")
        rule.activityRule.scenario.recreate()
        rule.waitForIdle()
        rule.onAllNodesWithText("Taro").onFirst().assertExists()
    }

    @Test
    fun nameIsSavedAndUsedOnTheProfile() {
        openProfile()
        rule.onNodeWithTag("nameField").performScrollTo().performTextInput("Taro")
        assertEquals(Profile(name = "Taro"), saved)
        rule.onAllNodesWithText("Taro").onFirst().assertExists()
    }

    @Test
    fun backGoesToTheSongList() {
        openProfile()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithTag("songList").assertIsDisplayed()
    }

    @Test
    fun anEmptyProfileSaysSo() {
        openProfile()
        rule.onAllNodes(hasText("Submit a score", substring = true)).onFirst().performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aPlayShowsOnTheProfileAndOpensItsLeaderboard() {
        rule.runOnUiThread {
            val viewModel = ViewModelProvider(rule.activity)[LocalScoreBoardViewModel::class.java]
            val score = Score(
                812, 24, 0, 1_004_320, 836, 57, 1f,
                PassStatus.FULL_COMBO, DifficultyLevel.EXTREME, ScoreRank.KIWAMI,
            )
            viewModel.submitScore(viewModel.scoreBoard.value.first().song.uid, score, PeripheralType.DRUM)
        }
        openProfile()
        rule.onNodeWithTag("placement").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("recentPlay").performScrollTo().performClick()
        rule.onNodeWithTag("profilePortrait").assertDoesNotExist()
    }

    private val catalogue = Catalogue(
        listOf(Game("g-old", "Old Game"), Game("g-new", "New Game")),
        listOf(
            Song("old-song", "Old Song", "", Difficulty(1, 2, 3, 4, null), "", "", Genre.POP, game = "g-old", games = listOf("g-old")),
            Song("new-song", "New Song", "", Difficulty(1, 2, 3, 4, null), "", "", Genre.POP, game = "g-new", games = listOf("g-new")),
        ),
    )

    @Test
    fun pickingTheGamesYouOwnLimitsTheSongList() {
        val vm = ViewModelProvider(rule.activity)[LocalScoreBoardViewModel::class.java]
        // The song catalogue isn't loaded in tests (it's 2,800 songs), so give it two games.
        rule.runOnUiThread { vm.useCatalogue(catalogue) }
        fun listed() = vm.filteredScoreBoard.value.map { it.song.uid }

        // Nothing picked yet: no filter button, every song.
        rule.onNodeWithTag("gameFilterButton").assertDoesNotExist()
        assertTrue("old-song" in listed() && "new-song" in listed())

        openProfile()
        rule.onNodeWithTag("gamesPanel").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("gamesToggle").performScrollTo().performClick()
        rule.onNodeWithTag("game_g-new").performScrollTo().performClick().assertIsSelected()
        rule.onNodeWithTag("game_g-old").assertIsNotSelected()
        rule.onNodeWithText("1 of 2 games picked").assertIsDisplayed()
        assertEquals(setOf("g-new"), saved.ownedGames)

        // The song list now only has songs from the game you own, and a button to turn that off.
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithTag("gameFilterButton").assertIsDisplayed()
        rule.waitUntil(timeoutMillis = 5_000) { "old-song" !in listed() }
        assertTrue("new-song" in listed())

        rule.onNodeWithTag("gameFilterButton").performClick()
        rule.waitUntil(timeoutMillis = 5_000) { "old-song" in listed() }
    }

    @Test
    fun selectAllAndClearPickEveryGameOrNone() {
        val vm = ViewModelProvider(rule.activity)[LocalScoreBoardViewModel::class.java]
        rule.runOnUiThread { vm.useCatalogue(catalogue) }
        openProfile()
        rule.onNodeWithTag("gamesAll").performScrollTo().performClick()
        rule.onNodeWithText("2 of 2 games picked").assertIsDisplayed()
        assertEquals(setOf("g-old", "g-new"), saved.ownedGames)
        rule.onNodeWithTag("gamesNone").performScrollTo().performClick()
        rule.onNodeWithText("0 of 2 games picked").assertIsDisplayed()
        assertTrue(saved.ownedGames.isEmpty())
    }

    @Test
    fun theOwnedGamesFilterIsOnAgainEachTimeTheListOpens() {
        val vm = ViewModelProvider(rule.activity)[LocalScoreBoardViewModel::class.java]
        rule.runOnUiThread {
            vm.useCatalogue(catalogue)
            vm.setGameOwned("g-new", true)
            vm.limitToMyGames(false)
        }
        // Going to the profile and back opens the list afresh.
        openProfile()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.waitUntil(timeoutMillis = 5_000) { vm.onlyMyGames }
        assertFalse("old-song" in vm.filteredScoreBoard.value.map { it.song.uid })
    }
}
