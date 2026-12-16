package com.example.taikoban

import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.User
import com.example.taikoban.objects.accuracy
import com.example.taikoban.objects.leaderboard
import com.example.taikoban.objects.ratingFor
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import com.example.taikoban.viewModels.SubmitScoreViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LeaderboardTest {

    private fun play(
        who: String,
        points: Int,
        at: Long? = null,
        level: DifficultyLevel = DifficultyLevel.EXTREME,
        type: PeripheralType = PeripheralType.DRUM,
        crown: PassStatus = PassStatus.PASS,
    ) = ScoreBoardEntry(Score(1, 1, 1, points, 1, 0, 1f, crown, level), User(who, who, null), type, at)

    @Test
    fun eachPlayerAppearsOnceWithTheirBestScore() {
        val board = listOf(play("a", 500), play("a", 900), play("b", 700)).leaderboard(DifficultyLevel.EXTREME)
        assertEquals(listOf("a", "b"), board.standings.map { it.user.uid })
        assertEquals(900, board.topScore)
        assertEquals(2, board.standings[0].plays)
        assertEquals(3, board.plays)
    }

    @Test
    fun tiesShareAPositionAndTheEarlierPlayIsListedFirst() {
        val board = listOf(play("late", 900, at = 20), play("early", 900, at = 10), play("third", 800))
            .leaderboard(DifficultyLevel.EXTREME)
        assertEquals(listOf("early", "late", "third"), board.standings.map { it.user.uid })
        assertEquals(listOf(1, 1, 3), board.standings.map { it.position })
    }

    @Test
    fun nextAboveSkipsPlayersOnTheSameScore() {
        val board = listOf(play("top", 900), play("a", 800, at = 1), play("b", 800, at = 2))
            .leaderboard(DifficultyLevel.EXTREME)
        assertEquals("top", board.nextAbove(board.standings[2])?.user?.uid)
        assertNull(board.nextAbove(board.standings[0]))
    }

    @Test
    fun difficultiesAreSeparateBoards() {
        val plays = listOf(play("a", 900), play("b", 999, level = DifficultyLevel.EASY))
        assertEquals(listOf("a"), plays.leaderboard(DifficultyLevel.EXTREME).standings.map { it.user.uid })
    }

    @Test
    fun controllerFilterUsesTheBestScoreOnThatController() {
        val plays = listOf(play("a", 900, type = PeripheralType.TOUCH_SCREEN), play("a", 600), play("b", 700))
        val board = plays.leaderboard(DifficultyLevel.EXTREME, PeripheralType.DRUM)
        assertEquals(listOf("b", "a"), board.standings.map { it.user.uid })
        assertEquals(600, board.standings[1].score.points)
    }

    @Test
    fun crownCountsUseEachPlayersBestCrown() {
        val board = listOf(
            play("a", 900, crown = PassStatus.PASS),
            play("a", 800, crown = PassStatus.FULL_COMBO),
            play("b", 100, crown = PassStatus.FAIL),
        ).leaderboard(DifficultyLevel.EXTREME)
        assertEquals(1, board.crownCount(PassStatus.FULL_COMBO))
        assertEquals(0, board.crownCount(PassStatus.PASS))
        assertEquals(50, board.clearRate)
    }

    @Test
    fun emptyBoardHasNoRecords() {
        val board = emptyList<ScoreBoardEntry>().leaderboard(DifficultyLevel.HARD)
        assertEquals(0, board.players)
        assertNull(board.topScore)
        assertNull(board.clearRate)
    }

    @Test
    fun accuracyOnlyShowsPerfectForAPerfectPlay() {
        fun accuracyOf(good: Int, ok: Int, bad: Int) =
            Score(good, ok, bad, 0, 0, 0, 0f, PassStatus.PASS, DifficultyLevel.HARD).accuracy
        assertEquals(100.0, accuracyOf(2000, 0, 0)!!, 0.0)
        assertEquals(99.9, accuracyOf(1999, 1, 0)!!, 0.0)
        assertEquals(75.0, accuracyOf(5, 5, 0)!!, 0.0)
        assertNull(accuracyOf(0, 0, 0))
    }

    @Test
    fun songIdsAreStableAndUnique() {
        val first = LocalScoreBoardViewModel().scoreBoard.value.map { it.song.uid }
        assertEquals(first, LocalScoreBoardViewModel().scoreBoard.value.map { it.song.uid })
        assertEquals(first.size, first.toSet().size)
    }

    @Test
    fun generatedPlaysArePossible() {
        for (board in LocalScoreBoardViewModel().scoreBoard.value) {
            for (entry in board.scoreBoardEntries) {
                val s = entry.score
                val notes = s.good + s.ok + s.bad
                assertTrue("rating: $s", board.song.difficultyRating.ratingFor(s.difficultyLevel) != null)
                assertTrue("negative: $s", s.good >= 0 && s.ok >= 0 && s.bad >= 0)
                assertTrue("combo: $s", s.combo in 1..(s.good + s.ok))
                assertTrue("points: $s", s.points in 0..1_100_000 && s.points % 10 == 0)
                when (s.passStatus) {
                    PassStatus.DONDER_FULL_COMBO -> assertTrue("dfc: $s", s.ok == 0 && s.bad == 0 && s.combo == notes)
                    PassStatus.FULL_COMBO -> assertTrue("fc: $s", s.ok > 0 && s.bad == 0 && s.combo == notes)
                    PassStatus.PASS -> assertTrue("pass: $s", s.bad > 0 && s.tamaashiGauge >= 0.8f)
                    PassStatus.FAIL -> assertTrue("fail: $s", s.bad > 0 && s.tamaashiGauge < 0.6f)
                }
            }
        }
    }

    @Test
    fun prefillOnlyAppliesOnce() {
        val (first, second) = LocalScoreBoardViewModel().scoreBoard.value.map { it.song }
        val form = SubmitScoreViewModel()
        form.prefill(first, DifficultyLevel.HARD)
        assertEquals(first, form.form.song)
        assertEquals(DifficultyLevel.HARD, form.form.difficulty)
        form.selectSong(second)
        form.prefill(first, DifficultyLevel.EASY) // e.g. again after rotating
        assertEquals(second, form.form.song)
        assertEquals(DifficultyLevel.HARD, form.form.difficulty)
    }
}
