package com.example.taikoban

import com.example.taikoban.data.Catalogue
import com.example.taikoban.data.profileFrom
import com.example.taikoban.data.toValues
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.Game
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Profile
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.inGames
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameFilterTest {
    private fun song(id: String, vararg games: String) =
        Song(id, id, "", Difficulty(1, 2, 3, 4, null), "", "", Genre.POP, game = games.firstOrNull().orEmpty(), games = games.toList())

    private fun board(s: Song) = ScoreBoardSong(s, mutableListOf())

    private val boards = listOf(board(song("a", "old")), board(song("b", "old", "new")), board(song("c", "new")), board(song("mine")))

    private fun ids(list: List<ScoreBoardSong>) = list.map { it.song.uid }

    @Test
    fun owningNothingFiltersNothing() {
        assertEquals(listOf("a", "b", "c", "mine"), ids(boards.inGames(emptySet())))
    }

    @Test
    fun onlySongsFromOwnedGamesRemainAndSongsWithoutGamesStay() {
        assertEquals(listOf("a", "b", "mine"), ids(boards.inGames(setOf("old"))))
        assertEquals(listOf("b", "c", "mine"), ids(boards.inGames(setOf("new"))))
        assertEquals(listOf("a", "b", "c", "mine"), ids(boards.inGames(setOf("old", "new"))))
        // A game nobody has songs from just leaves the songs players added.
        assertEquals(listOf("mine"), ids(boards.inGames(setOf("nope"))))
    }

    @Test
    fun ownedGamesAreSavedWithTheProfileAndReadBack() {
        val profile = Profile(name = "Kumo", ownedGames = setOf("taiko-no-tatsujin-green-ver", "rhythm-festival"))
        assertEquals(profile, profileFrom(profile.toValues()::get))
        assertEquals(emptySet<String>(), profileFrom { null }.ownedGames)
        assertEquals(emptySet<String>(), profileFrom(Profile().toValues()::get).ownedGames)
    }

    private val catalogue = Catalogue(
        listOf(Game("old", "Old Game"), Game("new", "New Game")),
        listOf(song("only-old", "old"), song("both", "old", "new"), song("only-new", "new")),
    )

    private fun shown(vm: LocalScoreBoardViewModel) = vm.filteredScoreBoard.value.map { it.song.uid }.toSet()

    @Test
    fun theSongListIsLimitedToOwnedGamesUntilSwitchedOff() {
        val vm = LocalScoreBoardViewModel()
        vm.useCatalogue(catalogue)
        // Nothing picked yet: everything shows.
        assertTrue(shown(vm).containsAll(listOf("only-old", "both", "only-new", "gurenge")))

        vm.setGameOwned("new", true)
        assertEquals(setOf("new"), vm.profile.value.ownedGames)
        assertTrue(shown(vm).containsAll(listOf("both", "only-new")))
        assertFalse("only-old" in shown(vm))
        // The hand-made songs the catalogue doesn't list have no games on record: they stay.
        assertTrue("gurenge" in shown(vm))

        vm.limitToMyGames(false)
        assertTrue("only-old" in shown(vm))
        // Opening the list again turns it back on.
        vm.resetGameFilter()
        assertFalse("only-old" in shown(vm))
        assertTrue(vm.onlyMyGames)
    }

    @Test
    fun searchAndTheGameFilterWorkTogether() {
        val vm = LocalScoreBoardViewModel()
        vm.useCatalogue(catalogue)
        vm.setGameOwned("old", true)
        vm.search("only")
        assertEquals(setOf("only-old"), shown(vm))
        vm.limitToMyGames(false)
        assertEquals(setOf("only-old", "only-new"), shown(vm))
    }

    @Test
    fun selectAllAndClear() {
        val vm = LocalScoreBoardViewModel()
        vm.useCatalogue(catalogue)
        vm.setAllGamesOwned(true)
        assertEquals(setOf("old", "new"), vm.profile.value.ownedGames)
        vm.setAllGamesOwned(false)
        assertTrue(vm.profile.value.ownedGames.isEmpty())
    }

    @Test
    fun theWholeBoardStaysIntactUnderneath() {
        val vm = LocalScoreBoardViewModel()
        vm.useCatalogue(catalogue)
        val all = vm.scoreBoard.value.size
        vm.setGameOwned("old", true)
        assertEquals(all, vm.scoreBoard.value.size)
        assertTrue(vm.filteredScoreBoard.value.size < all)
    }
}
