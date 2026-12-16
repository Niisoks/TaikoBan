package com.example.taikoban

import com.example.taikoban.data.ProfileStore
import com.example.taikoban.data.profileFrom
import com.example.taikoban.data.toValues
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.GenreProgress
import com.example.taikoban.objects.MAX_NAME_LENGTH
import com.example.taikoban.objects.MochiColour
import com.example.taikoban.objects.MochiFace
import com.example.taikoban.objects.MochiHat
import com.example.taikoban.objects.MochiLook
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Profile
import com.example.taikoban.objects.ProfileAvatar
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.ScoreBoardSong
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.User
import com.example.taikoban.objects.profileStats
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {

    private class FakeStore(var saved: Profile = Profile()) : ProfileStore {
        override fun load() = saved
        override fun save(profile: Profile) {
            saved = profile
        }
    }

    private val you = User("local", "You", null)
    private val rival = User("rival", "Rival", null)

    private fun song(uid: String, genre: Genre) = Song(uid, uid, uid, Difficulty(1, 2, 3, 4, 5), "", "", genre)

    private fun play(
        user: User,
        points: Int,
        level: DifficultyLevel = DifficultyLevel.EXTREME,
        crown: PassStatus = PassStatus.PASS,
        rank: ScoreRank? = null,
        type: PeripheralType = PeripheralType.DRUM,
        at: Long = 0,
    ) = ScoreBoardEntry(Score(90, 10, 0, points, 100, 0, 1f, crown, level, rank), user, type, at)

    private fun board(song: Song, vararg plays: ScoreBoardEntry) = ScoreBoardSong(song, plays.toMutableList())

    @Test
    fun profileSurvivesSaving() {
        for (avatar in ProfileAvatar.values()) for (colour in MochiColour.values())
            for (face in MochiFace.values()) for (hat in MochiHat.values()) {
                val profile = Profile("Cole", avatar, MochiLook(colour, face, hat))
                val values = profile.toValues()
                assertEquals(profile, profileFrom { values[it] })
            }
    }

    @Test
    fun nothingSavedGivesTheDefault() {
        assertEquals(Profile(), profileFrom { null })
    }

    @Test
    fun savedProfileIsUsedOnStartAndChangesAreSaved() {
        val store = FakeStore(Profile("Cole"))
        val vm = LocalScoreBoardViewModel()
        vm.useProfileStore(store)
        assertEquals("Cole", vm.localUser.name)

        vm.setName("Taro")
        assertEquals(Profile("Taro"), store.saved)
    }

    @Test
    fun thereAreTwentyColoursTenFacesAndFiveHats() {
        assertEquals(20, MochiColour.values().map { it.argb }.toSet().size)
        assertEquals(10, MochiFace.values().size)
        assertEquals(5, MochiHat.values().mapNotNull { it.genre }.toSet().size)
    }

    @Test
    fun unknownSavedValuesFallBackToTheDefault() {
        val profile = profileFrom { "SOMETHING_NEWER" }
        assertEquals(ProfileAvatar.DON_CHAN, profile.avatar)
        assertEquals(MochiLook(), profile.mochi)
    }

    @Test
    fun mochiOnlyShowsWhenPickedAndIsKeptWhileNot() {
        val vm = LocalScoreBoardViewModel()
        val look = MochiLook(MochiColour.SKY, MochiFace.WINK, MochiHat.TOP_HAT)
        vm.setMochi(look)
        assertNull(vm.localUser.mochi)
        vm.setAvatar(ProfileAvatar.MOCHI)
        assertEquals(look, vm.localUser.mochi)
        vm.setAvatar(ProfileAvatar.DON_CHAN)
        assertNull(vm.localUser.mochi)
        assertEquals(look, vm.profile.value.mochi)
    }

    @Test
    fun blankNameShowsAsYouAndLongNamesAreCut() {
        val vm = LocalScoreBoardViewModel()
        vm.setName("   ")
        assertEquals("You", vm.localUser.name)
        vm.setName("x".repeat(50))
        assertEquals(MAX_NAME_LENGTH, vm.localUser.name.length)
    }

    @Test
    fun changingTheProfileUpdatesScoresAlreadySubmitted() {
        val vm = LocalScoreBoardViewModel()
        val song = vm.scoreBoard.value.first().song
        val others = vm.scoreBoard.value.first().scoreBoardEntries.toList()
        vm.submitScore(song.uid, play(you, 1000).score, PeripheralType.DRUM)

        vm.setName("Cole")
        vm.setAvatar(ProfileAvatar.MOCHI)

        val entries = vm.scoreBoard.value.first().scoreBoardEntries
        assertEquals("Cole", entries.last().user.name)
        assertEquals(MochiLook(), entries.last().user.mochi)
        assertEquals(others, entries.dropLast(1))
        assertEquals(vm.scoreBoard.value, vm.filteredScoreBoard.value)
    }

    @Test
    fun emptyProfileHasNoStats() {
        val stats = listOf(board(song("a", Genre.POP), play(rival, 500))).profileStats(you)
        assertEquals(0, stats.plays)
        assertEquals(0, stats.firstPlaces)
        assertNull(stats.averageAccuracy)
        assertNull(stats.mainController)
        assertTrue(stats.bestPlacements.isEmpty())
        assertEquals(GenreProgress(0, 1), stats.genres[Genre.POP])
    }

    @Test
    fun statsCountEachChartOnceByItsBest() {
        val stats = listOf(
            board(
                song("a", Genre.ANIME),
                play(you, 900, crown = PassStatus.PASS, rank = ScoreRank.MIYABI_GOLD),
                play(you, 800, crown = PassStatus.FULL_COMBO, rank = ScoreRank.KIWAMI),
                play(rival, 850),
            ),
            board(song("b", Genre.POP), play(you, 100, level = DifficultyLevel.HARD), play(rival, 700, level = DifficultyLevel.HARD)),
            board(song("c", Genre.ANIME)),
        ).profileStats(you)

        assertEquals(2, stats.songsPlayed)
        assertEquals(3, stats.totalSongs)
        assertEquals(3, stats.plays)
        assertEquals(1, stats.firstPlaces)
        assertEquals(1000L, stats.totalScore)
        assertEquals(mapOf(PassStatus.FULL_COMBO to 1), stats.crowns[DifficultyLevel.EXTREME])
        assertEquals(mapOf(PassStatus.PASS to 1), stats.crowns[DifficultyLevel.HARD])
        assertEquals(mapOf(ScoreRank.KIWAMI to 1), stats.ranks)
        assertEquals(GenreProgress(1, 2), stats.genres[Genre.ANIME])
        assertEquals(Genre.ANIME, stats.favouriteGenre)
        assertEquals(listOf(1, 2), stats.bestPlacements.map { it.standing.position })
    }

    @Test
    fun recentPlaysAreNewestFirstAndUnknownIsNeverTheMainController() {
        val stats = listOf(
            board(
                song("a", Genre.POP),
                play(you, 1, at = 10, type = PeripheralType.UNKNOWN),
                play(you, 2, at = 30, type = PeripheralType.UNKNOWN),
                play(you, 3, at = 20, type = PeripheralType.TOUCH_SCREEN),
            ),
        ).profileStats(you)
        assertEquals(listOf(30L, 20L, 10L), stats.recentPlays.map { it.entry.submittedAt })
        assertEquals(PeripheralType.TOUCH_SCREEN, stats.mainController)
    }
}
