package com.example.taikoban

import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreBoardEntry
import com.example.taikoban.objects.User
import com.example.taikoban.ui.common.getHighestScores
import com.example.taikoban.ui.common.getHighestScoresOf
import org.junit.Assert.assertEquals
import org.junit.Test

class HighestScoresTest {

    private fun entry(status: PassStatus, level: DifficultyLevel) = ScoreBoardEntry(
        score = Score(0, 0, 0, 0, 0, 0, 0f, status, level),
        user = User("u", "u", null)
    )

    @Test
    fun bestCrownWinsRegardlessOfOrder() {
        val entries = mutableListOf(
            entry(PassStatus.FAIL, DifficultyLevel.HARD),
            entry(PassStatus.FULL_COMBO, DifficultyLevel.HARD),
            entry(PassStatus.PASS, DifficultyLevel.HARD),
        )
        assertEquals(PassStatus.FULL_COMBO, getHighestScores(entries).hard)
        assertEquals(PassStatus.FULL_COMBO, getHighestScores(entries.asReversed().toMutableList()).hard)
    }

    @Test
    fun donderFullComboBeatsEverything() {
        val entries = mutableListOf(
            entry(PassStatus.PASS, DifficultyLevel.EXTREME),
            entry(PassStatus.DONDER_FULL_COMBO, DifficultyLevel.EXTREME),
            entry(PassStatus.FULL_COMBO, DifficultyLevel.EXTREME),
        )
        assertEquals(PassStatus.DONDER_FULL_COMBO, getHighestScores(entries).extreme)
    }

    @Test
    fun yourCrownsIgnoreEveryoneElsesPlays() {
        val you = User("you", "You", null)
        val entries = mutableListOf(
            entry(PassStatus.DONDER_FULL_COMBO, DifficultyLevel.EXTREME),
            entry(PassStatus.PASS, DifficultyLevel.EXTREME).copy(user = you),
            entry(PassStatus.FULL_COMBO, DifficultyLevel.HARD),
        )
        val yours = getHighestScoresOf(entries, you)
        assertEquals(PassStatus.PASS, yours.extreme)
        assertEquals(PassStatus.FAIL, yours.hard)
    }

    @Test
    fun eachDifficultyCanBeLookedUp() {
        for (level in DifficultyLevel.values()) {
            val result = getHighestScores(mutableListOf(entry(PassStatus.FULL_COMBO, level)))
            for (other in DifficultyLevel.values()) {
                assertEquals(if (other == level) PassStatus.FULL_COMBO else PassStatus.FAIL, result[other])
            }
        }
    }

    @Test
    fun difficultiesAreTrackedSeparately() {
        val entries = mutableListOf(
            entry(PassStatus.DONDER_FULL_COMBO, DifficultyLevel.EASY),
            entry(PassStatus.PASS, DifficultyLevel.EXTRA_EXTREME),
        )
        val result = getHighestScores(entries)
        assertEquals(PassStatus.DONDER_FULL_COMBO, result.easy)
        assertEquals(PassStatus.PASS, result.extraExtreme)
        assertEquals(PassStatus.FAIL, result.medium) // no entries -> empty crown
    }
}
