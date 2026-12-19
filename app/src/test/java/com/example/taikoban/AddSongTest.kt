package com.example.taikoban

import com.example.taikoban.data.SongStore
import com.example.taikoban.data.toEntity
import com.example.taikoban.data.toSong
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.SongForm
import com.example.taikoban.objects.SongProblem
import com.example.taikoban.objects.Verification
import com.example.taikoban.objects.problems
import com.example.taikoban.objects.toSong
import com.example.taikoban.ocr.SongField
import com.example.taikoban.ocr.SongPhotoOutcome
import com.example.taikoban.ocr.SongPhotoValues
import com.example.taikoban.ocr.cleanTitle
import com.example.taikoban.viewModels.AddSongViewModel
import com.example.taikoban.viewModels.SongPhotoStatus
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddSongTest {

    private class FakeSongStore(vararg already: Song) : SongStore {
        val rows = MutableStateFlow(already.toList())
        override fun saved() = rows
        override suspend fun add(song: Song) = rows.update { list -> if (list.any { it.uid == song.uid }) list else list + song }
    }

    private val scope = CoroutineScope(Dispatchers.Unconfined)

    private val complete = SongForm(
        enName = "Night of Nights",
        jpName = "ナイト・オブ・ナイツ",
        artist = "COOL&CREATE",
        genre = Genre.VARIETY,
        stars = mapOf(
            DifficultyLevel.EASY to "3",
            DifficultyLevel.MEDIUM to "5",
            DifficultyLevel.HARD to "7",
            DifficultyLevel.EXTREME to "9",
        ),
    )

    private val existing = listOf(
        Song("gurenge", "Gurenge", "紅蓮華", Difficulty(1, 3, 4, 5, 5), "LiSA", "", Genre.ANIME),
    )

    @Test
    fun anEmptyFormSaysWhatsMissing() {
        assertEquals(
            listOf(SongProblem.NO_TITLE, SongProblem.NO_GENRE, SongProblem.MISSING_STARS),
            SongForm().problems(existing),
        )
    }

    @Test
    fun aCompleteFormHasNoProblemsAndExtremePlusIsOptional() {
        assertEquals(emptyList<SongProblem>(), complete.problems(existing))
        val song = complete.toSong("added-1", existing)!!
        assertEquals(Difficulty(3, 5, 7, 9, null), song.difficultyRating)
        assertEquals(Verification.UNVERIFIED, song.verification)
        val withUra = complete.withStars(DifficultyLevel.EXTRA_EXTREME, "10").toSong("added-2", existing)!!
        assertEquals(10, withUra.difficultyRating.extraExtreme)
    }

    @Test
    fun starsMustBeOneToTen() {
        assertTrue(SongProblem.STARS_OUT_OF_RANGE in complete.withStars(DifficultyLevel.EASY, "0").problems(existing))
        assertTrue(SongProblem.STARS_OUT_OF_RANGE in complete.withStars(DifficultyLevel.HARD, "11").problems(existing))
        assertTrue(SongProblem.STARS_OUT_OF_RANGE in complete.withStars(DifficultyLevel.EXTRA_EXTREME, "12").problems(existing))
        assertNull(complete.withStars(DifficultyLevel.EASY, "0").toSong("x", existing))
    }

    @Test
    fun songsAlreadyInTheListCantBeAddedAgain() {
        // Either title matches, ignoring case and spaces.
        assertTrue(SongProblem.ALREADY_ADDED in complete.copy(enName = " gu renge ").problems(existing))
        assertTrue(SongProblem.ALREADY_ADDED in complete.copy(jpName = "紅蓮華").problems(existing))
        assertFalse(SongProblem.ALREADY_ADDED in complete.copy(jpName = "").problems(existing))
    }

    @Test
    fun anAddedSongShowsUnverifiedInItsGenreWithNoPlays() {
        val vm = LocalScoreBoardViewModel()
        val song = vm.addSong(complete)!!

        val board = vm.scoreBoard.value.single { it.song.uid == song.uid }
        assertTrue(song.uid.startsWith("added-"))
        assertEquals(Verification.UNVERIFIED, board.song.verification)
        assertTrue(board.scoreBoardEntries.isEmpty())
        // After the built-in songs of its genre, before the next genre.
        val genres = vm.scoreBoard.value.map { it.song.genre }
        assertEquals(genres.sorted(), genres)
        assertEquals(vm.scoreBoard.value.last { it.song.genre == Genre.VARIETY }.song.uid, song.uid)
    }

    @Test
    fun theSameSongCantBeAddedTwice() {
        val vm = LocalScoreBoardViewModel()
        assertNotNull(vm.addSong(complete))
        assertNull(vm.addSong(complete))
        assertEquals(1, vm.songs.count { it.enName == complete.enName })
    }

    @Test
    fun addedSongsAreSavedAndComeBackFromTheStore() {
        val store = FakeSongStore()
        val vm = LocalScoreBoardViewModel()
        vm.useSongStore(store, scope)
        val song = vm.addSong(complete)!!
        assertEquals(listOf(song), store.rows.value)

        // A fresh start shows it from the store.
        val again = LocalScoreBoardViewModel()
        again.useSongStore(FakeSongStore(song), scope)
        assertTrue(again.songs.any { it.uid == song.uid })
    }

    @Test
    fun yourScoresAreUnverifiedAndCanGoOnAnAddedSong() {
        val vm = LocalScoreBoardViewModel()
        val song = vm.addSong(complete)!!
        val score = Score(500, 20, 0, 900_000, 520, 33, 1f, PassStatus.FULL_COMBO, DifficultyLevel.EXTREME)
        vm.submitScore(song.uid, score, PeripheralType.DRUM)

        val entry = vm.scoreBoard.value.single { it.song.uid == song.uid }.scoreBoardEntries.single()
        assertEquals(Verification.UNVERIFIED, entry.verification)
    }

    @Test
    fun placeholderPlaysAreAMixOfVerifiedAndNot() {
        // Verified only until the "include unverified" toggle is on.
        fun plays(vm: LocalScoreBoardViewModel) = vm.scoreBoard.value.flatMap { it.scoreBoardEntries }
        val vm = LocalScoreBoardViewModel()
        assertTrue(plays(vm).all { it.verification.isVerified })
        vm.showUnverified(true)
        val all = plays(vm)
        val unverified = all.count { !it.verification.isVerified }
        assertTrue(unverified in 1 until all.size)
        // Worked out from each play, so it's the same every time.
        val again = LocalScoreBoardViewModel().also { it.showUnverified(true) }
        assertEquals(unverified, plays(again).count { !it.verification.isVerified })
    }

    @Test
    fun anAddedSongSurvivesTheDatabaseRow() {
        val song = complete.withStars(DifficultyLevel.EXTRA_EXTREME, "10").toSong("added-1", existing)!!
        assertEquals(song, song.toEntity(addedAt = 5).toSong())
        assertNull(song.toEntity(5).copy(genre = "POLKA").toSong())
        assertEquals(Verification.UNVERIFIED, song.toEntity(5).copy(verification = "SOMETHING_NEW").toSong()!!.verification)
    }

    private val results = SongPhotoOutcome.Results("Nijiiro", readTitle = true)
    private val songSelect = SongPhotoOutcome.SongSelect("Nijiiro")

    @Test
    fun aTitleFromAResultsPhotoFillsOnlyWhatWasntTyped() {
        val vm = AddSongViewModel()
        vm.applyPhoto(results, SongPhotoValues(text = mapOf(SongField.JP_NAME to "魔導幻想曲")))
        assertEquals("魔導幻想曲", vm.form.jpName)
        assertEquals(setOf(SongField.JP_NAME), vm.fromPhoto)

        // A newer photo with no title clears the old photo's guess.
        vm.applyPhoto(SongPhotoOutcome.Results("Nijiiro", readTitle = false), SongPhotoValues())
        assertEquals("", vm.form.jpName)
        assertEquals(emptySet<SongField>(), vm.fromPhoto)

        // What the player typed stays.
        vm.setJpName("千本桜")
        vm.applyPhoto(results, SongPhotoValues(text = mapOf(SongField.JP_NAME to "魔導幻想曲")))
        assertEquals("千本桜", vm.form.jpName)
        assertEquals(emptySet<SongField>(), vm.fromPhoto)
    }

    @Test
    fun aSongSelectPhotoFillsTheFormAndHighlightsIt() {
        val vm = AddSongViewModel()
        vm.prefill("windmil") // what was searched for: a photo may replace it
        vm.setArtist("Someone") // typed: a photo may not
        val read = SongPhotoValues(
            text = mapOf(SongField.EN_NAME to "The Windmill Song", SongField.SERIES to "Klonoa", SongField.ARTIST to "Wrong"),
            genre = Genre.GAME_MUSIC,
            stars = mapOf(DifficultyLevel.EASY to 4, DifficultyLevel.MEDIUM to 6, DifficultyLevel.HARD to 6),
        )
        vm.applyPhoto(songSelect, read)

        assertEquals("The Windmill Song", vm.form.enName)
        assertEquals("Klonoa", vm.form.series)
        assertEquals("Someone", vm.form.artist)
        assertEquals(Genre.GAME_MUSIC, vm.form.genre)
        assertEquals("6", vm.form.starsFor(DifficultyLevel.HARD))
        assertEquals(setOf(SongField.EN_NAME, SongField.SERIES), vm.fromPhoto)
        assertTrue(vm.genreFromPhoto)
        assertEquals(setOf(DifficultyLevel.EASY, DifficultyLevel.MEDIUM, DifficultyLevel.HARD), vm.starsFromPhoto)
        assertEquals(SongPhotoStatus.Done(songSelect, 6), vm.photoStatus)

        // Editing a value drops its highlight; a newer photo clears what the old one filled.
        vm.setStars(DifficultyLevel.HARD, "7")
        vm.applyPhoto(songSelect, SongPhotoValues(stars = mapOf(DifficultyLevel.EXTREME to 9)))
        assertEquals("", vm.form.enName)
        assertEquals(null, vm.form.genre)
        assertEquals("", vm.form.starsFor(DifficultyLevel.EASY))
        assertEquals("7", vm.form.starsFor(DifficultyLevel.HARD))
        assertEquals("9", vm.form.starsFor(DifficultyLevel.EXTREME))
        assertEquals(setOf(DifficultyLevel.EXTREME), vm.starsFromPhoto)
    }

    @Test
    fun theSearchBecomesTheTitleAndStarsAreDigitsOnly() {
        val vm = AddSongViewModel()
        vm.prefill("  Night of Nights ")
        vm.prefill("ignored")
        assertEquals("Night of Nights", vm.form.enName)
        vm.setStars(DifficultyLevel.EASY, "1a23")
        assertEquals("12", vm.form.starsFor(DifficultyLevel.EASY))
    }

    @Test
    fun readTextIsJoinedIntoOneLine() {
        assertEquals("who are you? who are you?", cleanTitle(" who are you?\n who are you? \n"))
        assertNull(cleanTitle(" \n "))
    }
}
