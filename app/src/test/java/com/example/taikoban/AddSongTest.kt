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
import com.example.taikoban.ocr.NewSongPhoto
import com.example.taikoban.ocr.cleanTitle
import com.example.taikoban.viewModels.AddSongViewModel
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
        val all = LocalScoreBoardViewModel().scoreBoard.value.flatMap { it.scoreBoardEntries }
        val unverified = all.count { !it.verification.isVerified }
        assertTrue(unverified in 1 until all.size)
        // Worked out from each play, so it's the same every time.
        assertEquals(unverified, LocalScoreBoardViewModel().scoreBoard.value.flatMap { it.scoreBoardEntries }.count { !it.verification.isVerified })
    }

    @Test
    fun anAddedSongSurvivesTheDatabaseRow() {
        val song = complete.withStars(DifficultyLevel.EXTRA_EXTREME, "10").toSong("added-1", existing)!!
        assertEquals(song, song.toEntity(addedAt = 5).toSong())
        assertNull(song.toEntity(5).copy(genre = "POLKA").toSong())
        assertEquals(Verification.UNVERIFIED, song.toEntity(5).copy(verification = "SOMETHING_NEW").toSong()!!.verification)
    }

    @Test
    fun aTitleFromThePhotoFillsOnlyWhatWasntTyped() {
        val vm = AddSongViewModel()
        val photo = NewSongPhoto.Recognised("Nijiiro", null)
        vm.applyPhoto(photo, "魔導幻想曲")
        assertEquals("魔導幻想曲", vm.form.jpName)
        assertTrue(vm.jpNameFromPhoto)

        // A newer photo with no title clears the old photo's guess.
        vm.applyPhoto(photo, null)
        assertEquals("", vm.form.jpName)
        assertFalse(vm.jpNameFromPhoto)

        // What the player typed stays.
        vm.setJpName("千本桜")
        vm.applyPhoto(photo, "魔導幻想曲")
        assertEquals("千本桜", vm.form.jpName)
        assertFalse(vm.jpNameFromPhoto)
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
