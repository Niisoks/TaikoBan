package com.example.taikoban

import com.example.taikoban.data.SavedScore
import com.example.taikoban.data.ScoreStore
import com.example.taikoban.data.toEntity
import com.example.taikoban.data.toSaved
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.PeripheralType
import com.example.taikoban.objects.Score
import com.example.taikoban.objects.ScoreRank
import com.example.taikoban.viewModels.LocalScoreBoardViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SavedScoresTest {

    /** Saves straight away, like the database does once it's written. */
    private class FakeStore(vararg already: SavedScore) : ScoreStore {
        val rows = MutableStateFlow(already.toList())
        override fun saved() = rows
        override suspend fun add(score: SavedScore) = rows.update { list ->
            if (list.any { it.id == score.id }) list else list + score
        }
    }

    // Unconfined runs the store's work right away on this thread, so there's nothing to wait for.
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    private val score = Score(
        812, 24, 0, 1_004_320, 836, 57, 0.75f,
        PassStatus.FULL_COMBO, DifficultyLevel.EXTREME, ScoreRank.KIWAMI, 1_230,
    )

    private fun saved(id: String, songUid: String = "gurenge") =
        SavedScore(id, songUid, score, PeripheralType.DRUM, 1_700_000_000_000)

    private fun LocalScoreBoardViewModel.yourPlays() =
        scoreBoard.value.flatMap { board -> board.scoreBoardEntries.filter { it.user.uid == localUser.uid } }

    @Test
    fun aScoreSurvivesTheDatabaseRow() {
        assertEquals(saved("a"), saved("a").toEntity().toSaved())
        val bare = saved("b").copy(score = score.copy(scoreRank = null, bestScoreIncrease = null))
        assertEquals(bare, bare.toEntity().toSaved())
    }

    @Test
    fun verificationSurvivesTheRowAndDefaultsToUnverified() {
        assertEquals(com.example.taikoban.objects.Verification.UNVERIFIED, saved("a").verification)
        val pending = saved("a").copy(verification = com.example.taikoban.objects.Verification.PENDING)
        assertEquals(pending, pending.toEntity().toSaved())
        assertEquals(com.example.taikoban.objects.Verification.UNVERIFIED, saved("a").toEntity().copy(verification = "LATER").toSaved()!!.verification)
    }

    @Test
    fun rowsFromANewerVersionAreSkippedOrFallBack() {
        assertNull(saved("a").toEntity().copy(crown = "PLATINUM").toSaved())
        assertNull(saved("a").toEntity().copy(difficulty = "URA_URA").toSaved())
        val odd = saved("a").toEntity().copy(peripheral = "BONGOS", rank = "SUPER").toSaved()!!
        assertEquals(PeripheralType.UNKNOWN, odd.peripheral)
        assertNull(odd.score.scoreRank)
    }

    @Test
    fun savedScoresShowOnTheirSong() {
        val vm = LocalScoreBoardViewModel()
        vm.useScoreStore(FakeStore(saved("a", "gurenge")), scope)

        val board = vm.scoreBoard.value.single { it.song.uid == "gurenge" }
        val yours = board.scoreBoardEntries.single { it.user.uid == vm.localUser.uid }
        assertEquals(score, yours.score)
        assertEquals(1, vm.yourPlays().size)
    }

    @Test
    fun submittingSavesOnceAndShowsOnce() {
        val store = FakeStore()
        val vm = LocalScoreBoardViewModel()
        vm.useScoreStore(store, scope)

        vm.submitScore("gurenge", score, PeripheralType.DRUM)

        assertEquals(1, store.rows.value.size)
        assertEquals(1, vm.yourPlays().size)
        assertEquals("gurenge", store.rows.value.single().songUid)
    }

    @Test
    fun scoresSubmittedBeforeTheStoreArriveAreSavedToIt() {
        val vm = LocalScoreBoardViewModel()
        vm.submitScore("gurenge", score, PeripheralType.DRUM)
        val store = FakeStore(saved("older", "senbonzakura"))

        vm.useScoreStore(store, scope)

        assertEquals(2, store.rows.value.size)
        assertEquals(2, vm.yourPlays().size)
    }

    @Test
    fun onlyTheFirstStoreCounts() {
        val first = FakeStore()
        val vm = LocalScoreBoardViewModel()
        vm.useScoreStore(first, scope)
        vm.useScoreStore(FakeStore(saved("x")), scope)

        vm.submitScore("gurenge", score, PeripheralType.DRUM)

        assertEquals(1, first.rows.value.size)
        assertEquals(1, vm.yourPlays().size)
    }

    /** Like Room: saving returns before the new list is sent out. */
    private class SlowStore : ScoreStore {
        val rows = MutableStateFlow(emptyList<SavedScore>())
        val written = mutableListOf<SavedScore>()
        override fun saved() = rows
        override suspend fun add(score: SavedScore) {
            written += score
        }
        fun publish() {
            rows.value = written.toList()
        }
    }

    @Test
    fun aScoreDoesntVanishBetweenSavingAndTheStoreCatchingUp() {
        val store = SlowStore()
        val vm = LocalScoreBoardViewModel()
        vm.useScoreStore(store, scope)

        vm.submitScore("gurenge", score, PeripheralType.DRUM)
        assertEquals(1, store.written.size)
        assertEquals(1, vm.yourPlays().size) // saved, but the store hasn't said so yet

        store.publish()
        assertEquals(1, vm.yourPlays().size)
    }

    @Test
    fun songIdsAreFixed() {
        // Saved scores point at these, so changing one would orphan them.
        val ids = LocalScoreBoardViewModel().scoreBoard.value.map { it.song.uid }
        assertEquals(ids.size, ids.toSet().size)
        assert("gurenge" in ids && "senbonzakura" in ids)
    }
}
