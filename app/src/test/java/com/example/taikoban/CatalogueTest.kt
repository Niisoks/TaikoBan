package com.example.taikoban

import com.example.taikoban.data.Catalogue
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.Game
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.matching
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueTest {
    private val json = """
        {"version":1,"games":[{"id":"taiko-2","name":"Taiko no Tatsujin 2"},{"id":"green","name":"Taiko no Tatsujin Green Ver."}],
         "songs":[
          {"id":"gurenge","en":"Gurenge","jp":"紅蓮華","artist":"LiSA","series":"","genre":"ANIME","stars":[2,2,3,6,8],"game":"green","games":["green"],"builtin":true},
          {"id":"new-song","en":"A New Song","jp":"","artist":"","series":"Some Show","genre":"POP","stars":[1,2,3,4,null],"game":"taiko-2","games":["taiko-2","green"],"builtin":false},
          {"id":"jp-only","en":"","jp":"ぼくのうた","artist":"","series":"","genre":"VARIETY","stars":[1,1,2,3,null],"game":"green","games":["green"],"builtin":false},
          {"id":"broken","en":"x","jp":"","artist":"","series":"","genre":"NOT_A_GENRE","stars":[1,1,1,1,null],"game":"green","games":["green"]}
         ]}"""

    private val catalogue = Catalogue.parse(JSONObject(json))

    @Test
    fun songsAndGamesAreRead() {
        assertEquals(listOf(Game("taiko-2", "Taiko no Tatsujin 2"), Game("green", "Taiko no Tatsujin Green Ver.")), catalogue.games)
        // The entry with a genre nobody knows is skipped, not fatal.
        assertEquals(listOf("gurenge", "new-song", "jp-only"), catalogue.songs.map { it.uid })
        val song = catalogue.find("new-song")!!
        assertEquals(Difficulty(1, 2, 3, 4, null), song.difficultyRating)
        assertEquals("taiko-2", song.game)
        assertEquals(listOf("taiko-2", "green"), song.games)
        assertEquals("Some Show", song.fromSeries)
        assertEquals(Genre.POP, song.genre)
        // No English title: the Japanese one stands in, so the list never shows a blank card.
        assertEquals("ぼくのうた", catalogue.find("jp-only")!!.enName)
    }

    @Test
    fun theCatalogueAddsSongsAndGivesTheHandMadeOnesTheirGames() {
        val vm = LocalScoreBoardViewModel()
        val before = vm.scoreBoard.value.size
        val playsBefore = vm.scoreBoard.value.first { it.song.uid == "gurenge" }.scoreBoardEntries.size
        vm.useCatalogue(catalogue)

        val boards = vm.scoreBoard.value
        // gurenge is already in the app by hand: not listed twice, but it gains its games.
        assertEquals(1, boards.count { it.song.uid == "gurenge" })
        val gurenge = boards.first { it.song.uid == "gurenge" }
        assertEquals(listOf("green"), gurenge.song.games)
        assertEquals("green", gurenge.song.game)
        assertEquals("the hand-made songs keep exactly their placeholder plays", playsBefore, gurenge.scoreBoardEntries.size)
        assertTrue(playsBefore > 0)
        // The other two are new, with nobody's scores on them.
        assertEquals(before + 2, boards.size)
        assertTrue(boards.first { it.song.uid == "new-song" }.scoreBoardEntries.isEmpty())
        assertEquals(2, vm.games.size)
    }

    @Test
    fun theCatalogueOnlyCountsOnce() {
        val vm = LocalScoreBoardViewModel()
        vm.useCatalogue(catalogue)
        val size = vm.scoreBoard.value.size
        vm.useCatalogue(Catalogue(emptyList(), emptyList()))
        assertEquals(size, vm.scoreBoard.value.size)
    }

    @Test
    fun catalogueSongsCanBeSearchedAndCantBeAddedAgain() {
        val vm = LocalScoreBoardViewModel()
        vm.useCatalogue(catalogue)
        assertEquals(listOf("A New Song"), vm.scoreBoard.value.matching("new song").map { it.song.enName })
        assertEquals(listOf("ぼくのうた"), vm.scoreBoard.value.matching("ぼくの").map { it.song.enName })
        assertTrue(vm.songs.any { it.uid == "new-song" })
    }

    @Test
    fun songsPlayersAddHaveNoGameYet() {
        val added = Song("added-1", "Mine", "", Difficulty(1, 2, 3, 4, null), "", "", Genre.POP)
        assertEquals("", added.game)
        assertTrue(added.games.isEmpty())
        assertNull(catalogue.find("added-1"))
    }
}
