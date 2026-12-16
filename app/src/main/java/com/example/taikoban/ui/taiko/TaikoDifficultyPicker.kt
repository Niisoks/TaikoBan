package com.example.taikoban.ui.taiko

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.taikoban.objects.Difficulty
import com.example.taikoban.objects.DifficultyLevel
import com.example.taikoban.objects.PassStatus
import com.example.taikoban.objects.Song
import com.example.taikoban.objects.ratingFor
import com.example.taikoban.ui.difficulty.DifficultyButton

private val CardGlow = RoundedCornerShape(16.dp)

/**
 * The song's difficulty cards, one selectable. [crownFor] is the crown drawn on each card. With
 * [yourCrownFor] as well, each card shows both: the player's own and the best of anyone.
 */
@Composable
fun TaikoDifficultyPicker(
    song: Song,
    selected: DifficultyLevel?,
    onSelect: (DifficultyLevel) -> Unit,
    modifier: Modifier = Modifier,
    crownFor: (DifficultyLevel) -> PassStatus = { PassStatus.FAIL },
    yourCrownFor: ((DifficultyLevel) -> PassStatus)? = null,
) {
    val levels = DifficultyLevel.values().filter { song.difficultyRating.ratingFor(it) != null }
    val scroll = rememberScrollState()
    // The harder ones start off screen, so bring whichever is chosen into view.
    LaunchedEffect(selected, scroll.maxValue) {
        val index = levels.indexOf(selected)
        if (index >= 0 && levels.size > 1 && scroll.maxValue in 1 until Int.MAX_VALUE) {
            scroll.animateScrollTo(scroll.maxValue * index / (levels.size - 1))
        }
    }
    TaikoDifficultyCards(song.difficultyRating, levels, selected, onSelect, scroll, modifier, crownFor, yourCrownFor)
}

/** A row of difficulty cards for [levels]. With nothing [selected], none of them glow or step back. */
@Composable
fun TaikoDifficultyCards(
    difficulty: Difficulty,
    levels: List<DifficultyLevel>,
    selected: DifficultyLevel?,
    onSelect: (DifficultyLevel) -> Unit,
    scroll: ScrollState,
    modifier: Modifier = Modifier,
    crownFor: (DifficultyLevel) -> PassStatus = { PassStatus.FAIL },
    yourCrownFor: ((DifficultyLevel) -> PassStatus)? = null,
) {
    Row(modifier.horizontalScroll(scroll)) {
        levels.forEach { level ->
            val isSelected = level == selected
            Box(Modifier.taikoGlow(isSelected, CardGlow)) {
                DifficultyButton(
                    modifier = Modifier
                        .alpha(if (selected == null || isSelected) 1f else 0.5f)
                        .testTag("difficulty_$level"),
                    difficulty = difficulty.ratingFor(level)!!,
                    difficultyLevel = level,
                    passStatus = crownFor(level),
                    yourPassStatus = yourCrownFor?.invoke(level),
                    selected = isSelected,
                    onClick = { onSelect(level) },
                )
            }
        }
    }
}
