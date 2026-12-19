package com.example.taikoban

import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.matching
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongSearchTest {
    private fun board(en: String, jp: String, artist: String = "", series: String = "") =
        ScoreBoardSong(Song(en.lowercase(), en, jp, Difficulty(1, 2, 3, 4, 5), artist, series, Genre.POP), mutableListOf())

    private val songs = listOf(
        board("Snow Halation", "スノーハレーション", "μ's", "Love Live!"),
        board("Gurenge", "紅蓮華", "LiSA", "Demon Slayer"),
        board("Senbonzakura", "千本桜", "Kurousa-P ft. Hatsune Miku"),
    )

    private fun names(query: String) = songs.matching(query).map { it.song.enName }

    @Test
    fun aBlankSearchKeepsEverything() {
        assertEquals(3, names("").size)
        assertEquals(3, names("   ").size)
    }

    @Test
    fun matchesTitlesIgnoringCaseAndSpaces() {
        assertEquals(listOf("Snow Halation"), names("snow hal"))
        assertEquals(listOf("Snow Halation"), names("SNOWHALATION"))
        assertEquals(listOf("Gurenge"), names("gur"))
    }

    @Test
    fun matchesTheJapaneseTitleArtistAndSeries() {
        assertEquals(listOf("Gurenge"), names("紅蓮"))
        assertEquals(listOf("Gurenge"), names("lisa"))
        assertEquals(listOf("Gurenge"), names("demon slayer"))
        assertEquals(listOf("Senbonzakura"), names("miku"))
    }

    @Test
    fun noMatchGivesNothing() {
        assertTrue(names("zzzz").isEmpty())
    }

    @Test
    fun theViewModelFiltersTheListAndClosingBringsItBack() {
        val vm = LocalScoreBoardViewModel()
        val everything = vm.filteredScoreBoard.value.size
        assertTrue(everything > 10)

        vm.openSearch()
        vm.search("gurenge")
        assertEquals(listOf("Gurenge"), vm.filteredScoreBoard.value.map { it.song.enName })
        // The full board underneath is untouched: only what the list shows is narrowed.
        assertEquals(everything, vm.scoreBoard.value.size)

        vm.closeSearch()
        assertEquals(everything, vm.filteredScoreBoard.value.size)
        assertEquals("", vm.searchQuery)
        assertTrue(!vm.searchOpen)
    }
}
