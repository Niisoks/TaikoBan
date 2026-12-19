package com.example.taikoban

import androidx.test.platform.app.InstrumentationRegistry
import com.example.taikoban.data.Catalogue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shipped song catalogue, not a sample: everything in it has to hang together. */
class CatalogueAssetTest {
    private val catalogue = Catalogue.load(InstrumentationRegistry.getInstrumentation().targetContext.assets)

    @Test
    fun itHoldsThousandsOfSongsAndNoneAreSkippedAsBroken() {
        assertTrue("only ${catalogue.songs.size} songs", catalogue.songs.size > 2500)
        assertTrue("only ${catalogue.games.size} games", catalogue.games.size > 60)
    }

    @Test
    fun everySongHangsTogether() {
        val games = catalogue.games.map { it.id }.toSet()
        assertEquals("duplicate ids", catalogue.songs.size, catalogue.songs.map { it.uid }.toSet().size)
        for (song in catalogue.songs) {
            assertTrue("${song.uid} has no title", song.enName.isNotBlank())
            assertTrue("${song.uid} has no games", song.games.isNotEmpty())
            assertEquals("${song.uid}: game must be the first of games", song.games.first(), song.game)
            assertTrue("${song.uid} names a game that isn't listed", song.games.all { it in games })
            val d = song.difficultyRating
            assertTrue("${song.uid} stars", listOf(d.easy, d.medium, d.hard, d.extreme).all { it in 1..10 })
        }
    }

    @Test
    fun everyGameIsInUse() {
        val used = catalogue.songs.flatMap { it.games }.toSet()
        assertEquals(emptyList<String>(), catalogue.games.map { it.id }.filter { it !in used })
    }
}
