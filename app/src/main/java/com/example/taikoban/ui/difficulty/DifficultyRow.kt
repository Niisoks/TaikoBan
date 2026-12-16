package com.example.taikoban.ui.difficulty

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.SongDifficultyStatus
import com.example.taikoban.objects.ratingFor
import com.example.taikoban.ui.taiko.TaikoDifficultyCards

// See if you can find a way to make this only display as many will fit on screen
// Google does this on the play store... surely it cant be that hard... right?
/** The song list's difficulties: the same cards as the leaderboard's, but only the hardest couple. */
@Preview
@Composable
fun DifficultyCardRow(
    modifier: Modifier = Modifier,
    difficulty: Difficulty = Difficulty(2, 4,  8, 9, 100),
    songDifficultyStatus: SongDifficultyStatus = SongDifficultyStatus(PassStatus.DONDER_FULL_COMBO, PassStatus.FULL_COMBO, PassStatus.PASS, PassStatus.DONDER_FULL_COMBO, PassStatus.FULL_COMBO),
    /** The player's own crowns, shown beside the best of anyone's in [songDifficultyStatus]. */
    yourDifficultyStatus: SongDifficultyStatus = SongDifficultyStatus(),
    displayAll: Boolean = false,
    onSelect: (DifficultyLevel) -> Unit = {}
){
    val levels = DifficultyLevel.values().filter { level ->
        difficulty.ratingFor(level) != null && when (level) {
            DifficultyLevel.EASY, DifficultyLevel.MEDIUM -> displayAll
            DifficultyLevel.HARD -> displayAll || difficulty.extraExtreme == null
            DifficultyLevel.EXTREME, DifficultyLevel.EXTRA_EXTREME -> true
        }
    }
    TaikoDifficultyCards(
        difficulty = difficulty,
        levels = levels,
        selected = null,
        onSelect = onSelect,
        // Starts at the hard end. It's clamped to the real end once measured.
        scroll = rememberScrollState(Int.MAX_VALUE),
        modifier = modifier,
        crownFor = { songDifficultyStatus[it] },
        yourCrownFor = { yourDifficultyStatus[it] },
    )
}
@Preview(device = "spec:parent=pixel_5,orientation=landscape")
@Composable
private fun preview(){
    DifficultyCardRow(
        displayAll = true
    )
}
