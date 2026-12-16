package com.example.taikoban

import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.FormProblem
import com.example.taikoban.objects.Genre
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.ScoreForm
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.problems
import com.example.taikoban.objects.toScore
import com.example.taikoban.ui.common.getHighestScores
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.SubmitScoreViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreFormTest {

    private val song = Song("s1", "Test Song", "テスト", Difficulty(1, 2, 3, 4, null), "Artist", "", Genre.POP)

    private val valid = ScoreForm(
        song = song,
        difficulty = DifficultyLevel.EXTREME,
        passStatus = PassStatus.PASS,
        points = "1000000", good = "500", ok = "40", bad = "10", combo = "300", drumRoll = "25",
    )

    @Test
    fun emptyFormListsEverythingMissing() {
        assertEquals(
            listOf(FormProblem.NO_SONG, FormProblem.NO_DIFFICULTY, FormProblem.NO_CROWN, FormProblem.MISSING_NUMBERS),
            ScoreForm().problems()
        )
    }

    @Test
    fun validFormBuildsScore() {
        assertTrue(valid.problems().isEmpty())
        val score = valid.toScore()!!
        assertEquals(1000000, score.points)
        assertEquals(DifficultyLevel.EXTREME, score.difficultyLevel)
    }

    @Test
    fun oneBlankNumberBlocksSubmit() {
        val form = valid.copy(drumRoll = "")
        assertEquals(listOf(FormProblem.MISSING_NUMBERS), form.problems())
        assertNull(form.toScore())
    }

    @Test
    fun donderFullComboMustHaveNoOkOrBad() {
        val form = valid.copy(passStatus = PassStatus.DONDER_FULL_COMBO)
        assertTrue(FormProblem.DONDER_FULL_COMBO_WITH_OK_OR_BAD in form.problems())
        assertTrue(form.copy(ok = "0", bad = "0").problems().isEmpty())
    }

    @Test
    fun fullComboMustHaveNoBad() {
        val form = valid.copy(passStatus = PassStatus.FULL_COMBO)
        assertTrue(FormProblem.FULL_COMBO_WITH_BAD in form.problems())
        assertTrue(form.copy(bad = "0").problems().isEmpty())
    }

    @Test
    fun comboCannotExceedGoodPlusOk() {
        assertEquals(listOf(FormProblem.COMBO_TOO_HIGH), valid.copy(combo = "541").problems())
        assertTrue(valid.copy(combo = "540").problems().isEmpty())
    }

    @Test
    fun switchingSongDropsDifficultyItDoesNotHave() {
        val vm = SubmitScoreViewModel()
        val withOniPlus = song.copy(uid = "s2", difficultyRating = Difficulty(1, 2, 3, 4, 5))
        vm.selectSong(withOniPlus)
        vm.update { it.copy(difficulty = DifficultyLevel.EXTRA_EXTREME) }
        vm.selectSong(song) // has no Extreme+
        assertNull(vm.form.difficulty)
        assertEquals("Test Song", vm.query)
    }

    @Test
    fun searchMatchesEnglishAndJapaneseNames() {
        val vm = SubmitScoreViewModel()
        val songs = listOf(song, song.copy(uid = "s2", enName = "Gurenge", jpName = "紅蓮華"))
        vm.query = "guren"
        assertEquals(listOf("Gurenge"), vm.searchResults(songs).map { it.enName })
        vm.query = "紅蓮"
        assertEquals(listOf("Gurenge"), vm.searchResults(songs).map { it.enName })
        vm.query = "  "
        assertTrue(vm.searchResults(songs).isEmpty())
    }

    @Test
    fun submittedScoreIsAddedToTheRightSongAndCountsForCrowns() {
        val vm = LocalScoreBoardViewModel()
        val target = vm.scoreBoard.value.first()
        val before = target.scoreBoardEntries.size
        val score = valid.copy(
            song = target.song,
            difficulty = DifficultyLevel.HARD,
            passStatus = PassStatus.DONDER_FULL_COMBO,
            ok = "0", bad = "0",
        ).toScore()
        assertNotNull(score)

        vm.submitScore(target.song.uid, score!!, PeripheralType.DRUM)

        val after = vm.scoreBoard.value.first { it.song.uid == target.song.uid }
        assertEquals(before + 1, after.scoreBoardEntries.size)
        val added = after.scoreBoardEntries.last()
        assertEquals("You", added.user.name)
        assertEquals(PeripheralType.DRUM, added.type)
        assertEquals(PassStatus.DONDER_FULL_COMBO, getHighestScores(after.scoreBoardEntries).hard)
        // Other songs untouched, and the list the UI reads is updated too.
        assertEquals(vm.scoreBoard.value, vm.filteredScoreBoard.value)
    }
}
